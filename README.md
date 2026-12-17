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
- **Side-key support** through an optional "Aura Toggle" launcher entry (see below).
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
| `com.auranfc.action.ACTIVATE` | `url` (String, optional): set URL first · `duration` (seconds, optional; `0` = indefinite) |
| `com.auranfc.action.DEACTIVATE` | none |
| `com.auranfc.action.TOGGLE` | `duration` (optional) |
| `com.auranfc.action.SET_URL` | `url` (String) |

AuraNFC broadcasts `com.auranfc.action.STATE_CHANGED` with boolean extra `active` after every change.
`duration` accepts Int, Long or String (`"30"`, `"30s"`, `"indefinite"`). Without it, the duration from settings applies.
External control can be switched off in Settings › Automation.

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

Android does not allow any third-party app to intercept the side (power) key's press-and-hold without root. On One UI it is reserved for Bixby or the power menu. The closest supported options:

1. In AuraNFC › Settings › Side key, turn on **Aura Toggle shortcut**. This adds a tiny "Aura Toggle" app that flips the tag on/off instantly without opening any UI.
2. Then pick one:
   - **Double press** (built in): Settings › Advanced features › Side key › Double press › **Open app** › *Aura Toggle*.
   - **Press and hold** (Good Lock): install *Good Lock* from Galaxy Store › **RegiStar** › *Side key press and hold action* › Open app › *Aura Toggle*.
   - **Quick Settings tile**: swipe down, tap *Aura NFC*.
   - **Modes and Routines**: add an action "Open app › Aura Toggle", or send the intent via Tasker.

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
