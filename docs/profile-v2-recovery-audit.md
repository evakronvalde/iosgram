# Profile V2 continuation audit

Date: 2026-12-12. This audit records the inherited implementation and the new upstream investigation; it is not a claim that the port is complete.

## Repository / inherited work

The active branch is based on `7f4474e` (the PR #6 merge); the checkout is clean at start and is a grafted single-commit history, so earlier per-agent commits cannot be reconstructed from local `git log`. The Profile V2 implementation is an overlay, not a checked-out Telegram Android source tree: `overlay/files/.../IosgramProfileV2Activity.java`, `IosgramProfileV2Views.java`, and `IosgramProfileV2Effects.java` are injected by the build scripts. The latest overlay addition is `0029-phase23-ios-profile-v2-7412.patch`; it extends shared-media hosting, forwards decoded PCM beat analysis via `MediaController`, and touches `VideoPlayer`, gifts, and the app version. `Phase23ProfileV2VerificationTest.java` is a source-text contract test and requires an external Android checkout; it is not an instrumented or visual integration test. Do not treat its passing string checks as proof of end-to-end parity.

The requested “remove the latest pass” cannot safely mean deleting the Phase 23 patch: it provides contracts the overlay activity implements, and the repository contains no pre-Phase-23 parent commit to restore. The pass was therefore audited and retained, with a concrete correctness fix made to the inherited implementation.

## iOS upstream map

Fetched the current `TelegramMessenger/Telegram-iOS` HEAD (`4334a025cfdfcbf10ed5d98d5f079147e7c19f`) from the official GitHub repository. The iOS implementation is decomposed, not one “Profile V2” class:

- `submodules/TelegramUI/Components/PeerInfo/ProfileScreen` is the screen/controller and page composition (`ProfileScreen/CLAUDE.md`, `Sources/PageCore/*`).
- `ProfileModel` contains deterministic presentation rules: `ProfileBackdrop.swift` (`ProfileGradient`), `ProfileGiftOrbits.swift`, and `ProfileMusicClub.swift`.
- `ProfileMotion` owns gift orbit/drop placement and motion components; associated tests are under `ProfileModel/Tests` and `ProfileMotion/Tests`.
- `ProfilePageCore+Gifts.swift`, `ProfileOrbitGiftsSource.swift`, and `ProfilePageCore+Music.swift` bridge the screen to real gift data and playback.
- `ProfileV2Routing.swift` and `ProfileV2KillswitchTests.swift` establish the experimental routing / killswitch behavior. This is a server/debug gated feature, not simply an unconditional new controller.
- The page reuses peer-info panes and existing gift, avatar/media-editor, and music infrastructure; it is not an isolated visual page.

This verifies that the inherited Android implementation ports selected rendering/motion constants but has not yet demonstrated the complete iOS dependency and routing behavior. In particular, source audit assertions for exact floats cannot establish routing parity, accessibility, interactive menus, or image/video color extraction correctness.

## Change made in this continuation

`patternIconScale(int)` used Java remainder for out-of-range indices. Negative indices remain negative and would throw `ArrayIndexOutOfBoundsException` when asked for an icon scale. Replaced it with `Math.floorMod`, making wraparound well-defined for negative and positive indices without changing valid-index output.

## Verification / known gaps

- No full Android source checkout is included in this workspace; the Phase 23 verifier cannot be executed against its default path here.
- No Android SDK build or device/screenshot validation was run in this turn.
- Next high-value work is a side-by-side audit of `ProfilePageCore+Layout.swift`, `ProfilePageCore+Gifts.swift`, `ProfilePageCore+Music.swift`, and `ProfileV2Routing.swift` against the overlay and the Android caller/factory; then add executable behavioral tests for the pure motion/color math and run the patched Android build.
