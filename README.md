# iOSgram — 33e-focused recovery workspace

This is the private build workspace for reconstructing an installable iOSgram build with 33e as the functional baseline, applying the confirmed security/build-checklist fixes, and building it in GitHub Actions.

## Source status

- Upstream target: Telegram Android 13.4.0, commit `378037ad3c81fe838d8e16fbf3af0b4b58e9f0df`.
- `overlay/` is currently the later 33h8 overlay used as the recovery donor and local compile base. It is **not yet an exact 33e source tree**.
- `recovery-33e-partial/` contains APK-decompilation evidence, 19 later-source donors, and the verified 9-tab/launcher-alias recovery material. Donor files are references, not proven byte-for-byte 33e sources.
- The 33e APK and 32d source archive remain local inputs and are not committed to this repository.

A build from the current overlay must not be labelled an exact 33e rebuild. The 33e-specific upstream and Mini App/music deltas are still being reconciled against the APK before the Actions artifact is treated as the target build.

## Confirmed fixes in the working overlay

- SOCKS credentials are only returned for a SOCKS proxy challenge from the configured host and port; they are never returned to an HTTP server challenge.
- External HTTP under an MTProto-only proxy is blocked by default. Direct requests require explicit opt-in with a warning.
- Quick Look disables JavaScript for user-supplied local HTML and only installs native JavaScript bridges for app-generated pages that need them.
- The updater requires HTTPS, an HTTPS JSON manifest with a SHA-256 digest, and a signing identity compatible with the installed app before exposing an APK to the installer.
- APK resource/class/DEX gates use Android SDK paths from the environment, distinguish known non-resource constants and disabled/query-only manifest entries, and propagate checker failures instead of masking them through `head`.

## Build pipeline

`.github/workflows/build-android.yml` provisions JDK 17, Android SDK 36, NDK 27.2, CMake 3.22.1, and Go 1.25; it fetches the pinned Telegram base, applies the overlay, builds native code in Release mode, runs R8 full mode, checks the APK, and uploads the signed arm64 APK as a private Actions artifact. Vosk is pinned to 0.3.75 with JNA 5.18.1 so its native library supports 16-KB pages; the APK gate checks every packaged ELF `PT_LOAD` segment for 16-KB alignment.

The workflow requires these repository Actions Secrets; Firebase build configuration and signing material are deliberately excluded from Git:

- `IOSGRAM_GOOGLE_SERVICES_JSON_B64`
- `IOSGRAM_OLD_KEYSTORE_B64`
- `IOSGRAM_RELEASE_KEYSTORE_B64`
- `IOSGRAM_RELEASE_KEY_PASSWORD_B64`
- `IOSGRAM_SIGNING_LINEAGE_B64`

## Version-code constraint

Android's normal package installer does not provide a universal “allow downgrade” switch for ordinary app updates. To install a 33e-behavior build over a newer installed iOSgram while preserving app data, the rebuilt APK must retain the compatible signing lineage and use a `versionCode` higher than the installed build. The candidate is configured as `versionName=13.4.0`, arm64 `versionCode=73899` (base code `7389` plus the flavor digit), above 33h8's `73889`. A lower `versionCode` requires uninstall/ADB or privileged installation paths and may lose local data; this pipeline will not claim otherwise.
