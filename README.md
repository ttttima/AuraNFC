# AuraNFC

Turn your phone into an NFC URL tag. Tap another phone against yours and it opens your website, with no app needed on the other side.

AuraNFC uses Android **Host Card Emulation** to present a standards-compliant **NFC Forum Type 4 Tag** holding a single **NDEF URI record**. iPhones (XS and newer) and Android phones read it like any physical NFC sticker. No root needed.

Built for the Samsung Galaxy S25 Ultra (One UI, Android 15 and later); works on any Android 10+ phone with NFC card emulation.

## Features

- **Real NFC tag emulation**: T4T v2.0 NDEF application (AID `D2760000850101`), Capability Container, chunked READ BINARY, read-only access. Inactive = invisible to readers.
- **Minimal OLED UI**: pure black, one URL field, one glowing activation orb, plus a settings screen.
- **Floating aura**: a cyan/blue glowing capsule at the top center of the screen, drawn over other apps, when the tag turns on, when a reader takes the URL ("Sent"), and when it turns off.
- **Activation duration**: 10 s, 30 s, 60 s or indefinite. The expiry is enforced inside the NFC service itself, so it is exact even if Android kills the app.
- **Quick Settings tile**: one tap on/off. Long-press opens settings.
- **Intent API** for Tasker, MacroDroid, Bixby Routines, adb.
- **App shortcuts** (long-press the icon): Activate / Deactivate.
- **Hold volume down to share**: on only while the key is held (see below).
- **Side-key support**: press and hold toggles the tag over any app (see below).
- **Persistent URL**, survives restarts.
- While AuraNFC is open (Android 15+), the phone's own NFC *reader* is paused so it acts purely as a tag. This makes phone-to-phone taps more reliable.

## Install

1. On your phone, open the [latest release](../../releases/latest) and download `AuraNFC-vX.Y.Z.apk`.
2. Open the file. If asked, allow your browser or file manager to **install unknown apps**.
3. Open AuraNFC, enter a URL, tap the orb.

Recommended one-time setup (Settings in AuraNFC):

- **Display over other apps**: needed for the floating aura outside AuraNFC, and lets the tile and automations show it.
- **Notifications**: shows a countdown with a Stop button while active.
- Phone **NFC** on (Settings › Connections › NFC and contactless payments).

## Updates

AuraNFC checks GitHub for a newer release every time you open it. If there is one, it asks "Update available: vX.Y.Z" with **Update** and **Later** (Later asks again on the next open). Update downloads the APK, verifies its SHA-256 against `SHA256SUMS.txt` and installs it over the old version, keeping your link and settings (Android may show its own Install dialog, and asks once to allow installs from AuraNFC).

If it says "This copy can't be updated", your installed copy was signed with an old throwaway key: uninstall it once and install the new version from the release page.

Alternatively, [Obtainium](https://github.com/ImranR98/Obtainium) can update it in the background: add `https://github.com/ttttima/AuraNFC` as an app.

## Use

1. Enter a URL (`example.com` becomes `https://example.com`).
2. Tap the orb. It glows while the tag is live, with a countdown.
3. Hold the **top back** of the other phone against the **middle back** of yours (on the S25 Ultra the NFC antenna sits roughly in the center, below the cameras).
4. The other phone shows a notification or opens the URL directly.

**Your screen must be on** (it can be locked): Android only routes NFC card emulation while the screen is on.
Changing the URL while active takes effect on the next tap.

## Intent API

Send a **broadcast** to package `com.auranfc` (or start an activity with the same action):

| Action | Extras |
|---|---|
| `com.auranfc.action.ACTIVATE` | `url` (String, optional): set URL first, **needs the switch below** · `duration` (seconds, optional; `0` = indefinite) |
| `com.auranfc.action.DEACTIVATE` | none |
| `com.auranfc.action.TOGGLE` | `duration` (optional) |
| `com.auranfc.action.SET_URL` | `url` (String), **needs the switch below** |

The `url` extra only works when **Let other apps change the link** (the small switch at the bottom of the main screen) is on. It is off by default, because any installed app can send these intents. While it is off, `url` on `ACTIVATE` is ignored (the saved link is used) and `SET_URL` is refused with "Changing the link from other apps is off". `ACTIVATE`, `DEACTIVATE` and `TOGGLE` without `url` always work.

AuraNFC broadcasts `com.auranfc.action.STATE_CHANGED` with boolean extra `active` after every change.
`duration` accepts Int, Long or String (`"30"`, `"30s"`, `"indefinite"`). Without it, the duration saved in the app applies.

**adb**

```sh
adb shell am broadcast -a com.auranfc.action.ACTIVATE -p com.auranfc --es url "https://example.com" --ei duration 30
adb shell am broadcast -a com.auranfc.action.DEACTIVATE -p com.auranfc
```

**Tasker**: Action › System › Send Intent
- Action: `com.auranfc.action.TOGGLE`
- Extra: `duration:60`
- Package: `com.auranfc`
- Target: Broadcast Receiver

**MacroDroid**: Action › Connectivity › Send Intent
- Target: Broadcast
- Action: `com.auranfc.action.ACTIVATE`
- Package: `com.auranfc`
- Extra: `url` = `https://example.com`

## Samsung side key

Press and hold the side key to turn the tag on or off, **over any app, without leaving it**. AuraNFC is a digital assistant that draws nothing: it toggles the tag, you feel a click (one when on, two when off), and the app you were in stays in front.

One-time setup:
1. Settings › Apps › Choose default apps › **Digital assistant app** › **AuraNFC**. (If you picked AuraNFC there before v1.0.9, pick it again.)
2. Settings › Advanced features › Side key › *Press and hold* › **Wake Digital assistant**.

This replaces Gemini/Bixby on that gesture. Side key + volume down still opens the power menu.

Also available: the Quick Settings tile (it never opens another screen, it only shows a short message if the link is missing or NFC is off), and Modes and Routines / Tasker via the intent API.

## Hold volume down to share

Share only while you hold a key: hold **volume down** and the tag is on, let go and it's off.

1. Turn on **Hold to share** on the main screen.
2. Tap **Open** under it and turn on **AuraNFC** in Accessibility (Installed apps). If it's greyed out: App info › ⋮ › **Allow restricted settings**, then try again.

Works anywhere (home screen, any app, the lock screen with the screen on). Holding volume down for 0.3 s turns the tag on, with no time limit and a tick. It stays on for exactly as long as you hold the key, however long that is, and turns off the moment you release it (another tick). A short press still lowers the volume. If the tag was already on from **Start** before you held the key, letting go leaves it as it was. With Hold to share off, the volume keys work normally. AuraNFC's accessibility service only filters key events; it can't read the screen and never opens an app.

The side key can't do this: Android never tells apps when the side key is released, so it can only toggle (see above).

## How it works

```
Reader phone                          AuraNFC (HCE)
SELECT AID D2760000850101       ──▶  9000 (only while active)
SELECT FILE E103 (CC)           ──▶  9000
READ BINARY 0..15               ──▶  CC: v2.0, MLe 246, NDEF file E104, read-only
SELECT FILE E104 (NDEF)         ──▶  9000
READ BINARY 0..2                ──▶  NLEN
READ BINARY 2..n (chunks)       ──▶  D1 01 xx 55 <prefix> <url>   → browser opens
```

- `nfc/Type4Tag.kt`: APDU state machine (pure Kotlin, unit-tested)
- `nfc/NdefUri.kt`: NDEF URI record encoder with RTD-URI prefix compression
- `nfc/AuraHceService.kt`: `HostApduService` that hosts the tag
- `core/AuraController.kt`: activation, expiry, notification, tile, aura
- `overlay/`: the floating aura (`TYPE_APPLICATION_OVERLAY` + Compose)
- `api/`: intent receiver, trampoline activity, shortcuts
- `assist/`: the side-key digital assistant (toggles the tag, draws nothing)
- `hold/`: hold volume down to share (accessibility service + pure state machine)

## Build

Requirements: JDK 17, Android SDK (platform 35).

```sh
./gradlew testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

### Releases (GitHub Actions)

- Every push to `main` runs unit tests and lint, and uploads a debug APK as a workflow artifact.
- Pushing a tag `vX.Y.Z` builds a release APK and publishes it on the Releases page.

Release signing uses repository secrets. **No keystore is ever committed.**

| Secret | Value |
|---|---|
| `AURANFC_KEYSTORE_BASE64` | `base64` of your `.jks` file |
| `AURANFC_KEYSTORE_PASSWORD` | keystore password |
| `AURANFC_KEY_ALIAS` | key alias |
| `AURANFC_KEY_PASSWORD` | key password |

Create a keystore with:

```sh
keytool -genkeypair -v -keystore auranfc-release.jks -alias auranfc -keyalg RSA -keysize 4096 -validity 10000
```

If the secrets are missing, the release is signed with a throwaway debug key and labeled as such. It installs fine, but a later properly signed build will require uninstalling first.

For local release builds, put the same values in an untracked `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).

## Troubleshooting

- **Nothing happens on tap**: make sure your screen is on, NFC is on, and the orb glows. Try holding the phones back-to-back for a second, moving slowly.
- **Reader phone opens the wrong thing / both phones react**: open AuraNFC on your phone while tapping (it pauses its own reader on Android 15+).
- **"NFC card emulation isn't available"**: the phone lacks HCE support.
- **No aura over other apps**: grant *Display over other apps* in AuraNFC settings.
- **Another app also emulates an NDEF tag**: Android may ask which app to use; pick AuraNFC.
