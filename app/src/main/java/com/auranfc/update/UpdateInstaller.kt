package com.auranfc.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Downloads an update, checks its SHA-256 and hands it to the system installer. */
object UpdateInstaller {

    sealed interface Status {
        data object Idle : Status
        data class Downloading(val percent: Int) : Status
        /** Handed to the system installer; waiting for its answer. */
        data object Installing : Status
        /** [reinstall]: the installed copy has a different signature and can't be updated in place. */
        data class Failed(val message: String, val reinstall: Boolean = false) : Status
    }

    const val RELEASES_PAGE = "https://github.com/ttttima/AuraNFC/releases/latest"
    const val REINSTALL_MESSAGE = "This copy can't be updated. Uninstall it once, then install the new version."

    private const val TIMEOUT_MS = 10_000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()

    /** Deletes downloaded APKs. Call on app start and after the app was updated. */
    fun cleanUp(context: Context) {
        File(context.cacheDir, "updates").deleteRecursively()
    }

    /** Back to the plain offer (after "Later"), unless a download is running. */
    fun reset() {
        if (_status.value !is Status.Downloading) _status.value = Status.Idle
    }

    /** The system installer reported a failure. */
    fun onInstallFailed(message: String, reinstall: Boolean) {
        _status.value = Status.Failed(if (reinstall) REINSTALL_MESSAGE else message, reinstall)
    }

    /** Starts the download and install of [release], unless one is already running. */
    fun start(context: Context, release: Release) {
        if (_status.value is Status.Downloading || _status.value is Status.Installing) return
        val app = context.applicationContext
        if (!app.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(app, "Allow AuraNFC to install updates, then tap Update again", Toast.LENGTH_LONG).show()
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        _status.value = Status.Downloading(0)
        scope.launch {
            val file = try {
                download(app, release)
            } catch (e: Exception) {
                null
            }
            if (file == null) {
                _status.value = Status.Failed("Download failed. Try again.")
                return@launch
            }
            try {
                _status.value = Status.Installing
                install(app, file)
            } catch (e: Exception) {
                file.delete()
                _status.value = Status.Failed(e.message ?: "Update failed")
            }
        }
    }

    /** Downloads the APK and returns it if its SHA-256 matches SHA256SUMS.txt, otherwise null. */
    private suspend fun download(context: Context, release: Release): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, File(release.apkName).name)
        val connection = URL(release.apkUrl).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            var done = 0L
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (total > 0) _status.value = Status.Downloading((done * 100 / total).toInt().coerceIn(0, 100))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }

        val expected = fetchText(release.sumsUrl)?.let { UpdateChecker.expectedHash(it, release.apkName) }
        if (expected == null || sha256Hex(file) != expected) {
            file.delete()
            return@withContext null
        }
        file
    }

    private fun fetchText(url: String): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Lower-case hex SHA-256 of [file]. */
    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Writes [file] into a PackageInstaller session and commits it. The result goes to [UpdateResultReceiver]. */
    private fun install(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            file.inputStream().use { input ->
                session.openWrite("update.apk", 0, file.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            // Mutable so the system can add the status extras to the result intent.
            val pending = PendingIntent.getBroadcast(
                context,
                sessionId,
                Intent(context, UpdateResultReceiver::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(pending.intentSender)
        }
    }
}
