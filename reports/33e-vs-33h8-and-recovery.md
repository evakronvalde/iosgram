# iOSgram 33e ↔ 33h8 comparison and recovery status

## Verified APK/source differences

| Item | 33e APK | 33h8 APK/source | Interpretation |
|---|---|---|---|
| Package | `org.telegram.messenger.iosui` | `org.telegram.messenger.iosui` | Same package identity |
| Version | `13.4.0`, code `73809` | `13.4.0-ios33h8`, code `73889` | 33e behavior must be rebuilt with an increasing code to update 33h8 safely |
| DEX files | 9 | 4 | 33h8 R8 full-mode shrinking/optimization changes the layout; DEX/class-count differences alone do not prove lost functionality |
| Main tabs | 9 tabs; Feed 6, Saved 7, Mini App 8 | 9-tab source; launcher alias set matches 33e | The 9-tab/navigation work is part of the 33e baseline |
| Launcher aliases | 80 in APK (73 curated iOSgram + 7 stock) | Same 80-name set | 32d's 386 aliases are not the 33e target |
| iOSgram class inventory | 19 top-level classes absent from 32d are present | 33h8 has donors for those classes | Donor source is useful for restoration, but is not proven byte-for-byte identical to 33e |
| Later-only classes | No `IosgramBotTerminalView` or `IosgramMusicTitles` | Both appear in later source/DEX | They are not missing 33e functionality. The active Mini App fallback was changed back to the 33e message state rather than opening the later terminal |

The 19 new 33e top-level classes identified against 32d are: `IosgramAdBlock`, `IosgramComposerQuickPopup`, `IosgramDeletedFilterActivity`, `IosgramMiniAppTabFragment`, `IosgramMiniAppTabSheet`, `IosgramMusicSourcesActivity`, `IosgramPhoneCountry`, `IosgramProfileV2Activity`, `IosgramProfileV2Effects`, `IosgramProfileV2Views`, `IosgramSafetyGuard`, `IosgramSavedTabFragment`, `IosgramScreenshotSheet`, `IosgramSearchTags`, `IosgramSharedMediaFilters`, `IosgramTabGlyph`, `IosgramVpnProxyGuard`, `IosgramWalReadPool`, and `IosgramWrappedSheet`. All 19 are present in the 33e DEX; the available readable donors are from 33h8 and therefore still need method-level validation.

The 33e stage report also records its 12 fixes over 33d: profile V2 layout/heat reduction, font tracking, music-bot search, news-feed UI, Mini App direct WebView opening, capsule controls, phone-country context action, converter parsing, search crash/padding, screenshot export, round-video upload, and immediate unblur after photo download.

### Method-level findings reviewed

- **Mini App:** the 33e APK decomp uses `TL_inputPeerSelf` for app/main WebView requests, a direct `WebView` with `TelegramWebviewProxy`, and a setup/message card when a bot has no WebApp. The later source adds `BotWebViewContainer`, `IosgramBotTerminalView`, a terminal-to-WebApp overlay, and bot-peer requests. The candidate restores the 33e request peer and active direct-WebView/no-WebApp path. The final R8 DEX check confirmed that `IosgramBotTerminalView` is absent from the built APK.
- **Music titles:** the 33e DEX has no `IosgramMusicTitles` class; later source centralizes title selection there and preserves numeric-only track titles. This is a later behavior fix, not a 33e feature that was missing. It remains in the donor source and is not being counted as 33e parity.
- **Chats header:** 33h8 changes the header blur/fade values. This is a visual refinement, not a new 33e function; it is tracked separately from feature restoration.
- **R8/Dex:** 33e's nine-Dex layout and 33h8's four-Dex layout are not directly comparable method-for-method. Inline, merge, and tree-shake changes explain many signature/class differences; the decompiler also fails on some methods. For that reason, the reviewed delta treats explicit APK behavior/class inventory as evidence and does not classify every raw method-token delta as a lost feature.


## Security/build checklist fixes in the working overlay

- **Proxy credentials:** the global authenticator now responds only to a SOCKS proxy challenge whose protocol, host, and port match the configured proxy. It never returns proxy credentials for an HTTP `SERVER` challenge.
- **MTProto HTTP leakage:** direct cover/lyrics requests while only an MTProto proxy is configured are blocked by default. Direct requests require an explicit opt-in whose label warns that the external service may see the device IP.
- **Quick Look:** user-supplied local HTML runs without JavaScript. `Ql`/`Pdf` bridges are installed only for app-generated pages that need them; file-to-file and universal file access remain disabled.
- **Updater:** source and redirects must use HTTPS; downloads require an HTTPS JSON manifest with a 64-hex SHA-256; the downloaded APK must match the app package and have a signing identity compatible with the installed app, including forward signer-lineage rotation.
- **Build gates:** checker exit codes are no longer masked by `head`. Resource checking ignores only the two identified non-resource constants (a reCAPTCHA mixing constant and an MTProto constructor ID). Manifest class checking excludes query-only declarations and explicitly disabled components, while still failing for missing enabled components.
- **R8/native:** the overlay enables R8 full mode and its optimizer. The pipeline builds C/C++ in Release mode (`-O2`, `-DNDEBUG`, no LTO/debug symbols), strips native symbols, and aligns native libraries for 16-KB pages. The original Vosk 0.3.47 AAR carried a 4-KB `libvosk.so`; it was upgraded to Vosk 0.3.75/JNA 5.18.1, and the final artifact passes a new ELF `PT_LOAD` alignment gate for all eight packaged arm64 libraries.

## Current validation state

- The updated Java/resource compile phase passed locally (`BUILD SUCCESSFUL`). This includes the proxy, Quick Look, updater, and 33e-style Mini App flow changes.
- GitHub Actions run `47449955135` completed successfully in 23m35s; `:TMessagesProj_App:minifyAfatDebugWithR8` ran and the APK gates completed with `GATES_OK`.
- APK: `iOSgram-33e-arm64.apk`, 79,288,131 bytes, SHA-256 `b788491eef36e34898355d3f6c8f5138006339420b563f985cfd14ad060fb772`. Manifest: package `org.telegram.messenger.iosui`, versionName `13.4.0`, arm64 versionCode `73899`.
- APK checks passed: ZIP integrity; 16-KB `zipalign`; `apksigner` v1/v2/v3; `testOnly=false`; 12,099 string resources; zero unresolved resource IDs (two documented non-resource constants ignored); zero DEX undefined-register reads; 100 enabled manifest classes with none missing; and all eight packaged arm64 `.so` libraries have at least 16-KB `PT_LOAD` alignment. The signer SHA-256 matches the 33e APK's iOSgram certificate. `IosgramBotTerminalView` is absent from the final DEX.
- No phone/emulator is attached, so runtime, UI, and feature acceptance remain unverified.
- **Scope caveat:** this is a 33e-focused candidate, not a byte-for-byte 33e rebuild. The original 33e source is unavailable; the overlay uses later 33h8 donors and decompiler references. The verified comparison separates known later-only behavior from the 33e baseline, but some method-level source deltas still cannot be proven from the APK alone.

## Install/update version policy

The target version name will return to `13.4.0`, while the arm64 version code will be `73899` (base code `7389` plus the flavor digit). That is higher than 33h8's `73889`, so Android can accept it as an update with the matching signing lineage. A lower version code such as 33e's original `73809` cannot be made universally installable over a newer version by an ordinary APK flag; forcing a true downgrade requires device/ADB or privileged paths and may risk local data. The build will not claim otherwise.
