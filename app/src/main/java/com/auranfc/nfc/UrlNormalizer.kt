package com.auranfc.nfc

/** Turns user input such as "example.com/page" into a URL a reader phone can open. */
object UrlNormalizer {

    /** Longest URL accepted; keeps the NDEF message small enough for fast, reliable taps. */
    const val MAX_LENGTH = 2048

    private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*:")

    /** Returns the normalized URL, or null when the input cannot be published. */
    fun normalize(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
        val withScheme = when {
            SCHEME.containsMatchIn(trimmed) && !looksLikeHostPort(trimmed) -> trimmed
            else -> "https://$trimmed"
        }
        if (withScheme.length > MAX_LENGTH) return null
        if (withScheme.startsWith("http://", true) || withScheme.startsWith("https://", true)) {
            val host = withScheme.substringAfter("://").substringBefore('/').substringBefore('?')
                .substringBefore('#').substringAfterLast('@').substringBefore(':')
            if (host.isEmpty() || (!host.contains('.') && !host.equals("localhost", true))) return null
        }
        return withScheme
    }

    /** "example.com:8080/x" parses as scheme "example.com:"; treat it as a host instead. */
    private fun looksLikeHostPort(s: String): Boolean {
        val afterColon = s.substringAfter(':')
        return s.substringBefore(':').contains('.') && afterColon.takeWhile { it.isDigit() }.isNotEmpty()
    }
}
