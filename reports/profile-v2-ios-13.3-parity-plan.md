# Profile V2 — Telegram iOS 13.3 parity plan

## Baseline and rule of evidence

- **Behavioral reference:** `TelegramMessenger/Telegram-iOS@d10d99b3fb847555e6b4c05e274a28e31204ca73` (2026-11-20; `versions.json` = `13.3`). Its `ProfileModel`, `ProfileMotion`, `ProfileMusicAnalysis`, and `ProfileScreen` sources are the authority for this pass.
- **Android reference:** `Telegram-Android@378037ad3c81fe838d8e16fbf3af0b4b58e9f0df` (13.4.0), plus overlay patches `0001`–`0030` (`0029` taps decoded PCM16 from `VideoPlayer`; `0030` generalizes the Gifts/story panes in `SharedMediaLayout`).
- **Not authoritative:** the donor/decompiled APK, later iOS 13.5 sources, and avatar-derived cover colors from older Profile V2 experiments. Commit `9992761f321d` confirms that upstream 13.3 shipped Profile V2 **off by default**. Android keeps its explicit `profile_v2_33f` preference (default on for this product), but when enabled it must use the 13.3 model, not the old cover.
- Unit/source tests establish equations and wiring only. They are not evidence of rendering fidelity, gesture correctness, audio synchronization, or device performance.

## Parity contract

| Area | 13.3 contract | Android change |
|---|---|---|
| Header geometry | 120 dp avatar centered at row-center +50; title +135 (28/34, max two lines); status +165 (17); 54 dp action circles at status-center +27, exact 3/4/5-button spacing; card top = buttons-top +99, 16 dp side/card spacing and 24 dp content spacing. Own profile removes the 79 dp action band. | Replace all 100 dp avatar/old-cover offsets and measured-layout constants with one pure layout result shared by measurement, drawing, and hit testing. |
| Backdrop and cards | Plain theme background when no profile/collectible color exists. Colorful stops at screen y=0/306/437; profile-color look maps secondary→center and main→edge. Colorful headers remain colorful when tabs pin (except the chat-wallpaper panes). | Remove avatar bitmap color synthesis and the unconditional collapse-to-plain fade. Implement the 13.3 gradient/pattern and profile card fills from `ProfileCardStyle`/`ProfileBackdrop`. |
| Pull, photo, suction, snap | Resistance `0.55*d/(1+d/600)`; expand at +120, collapse at −50; fling projection +320/−160; growth `x+0.8x(1−x)`; 135 dp suction, `(1−p)^0.85`, neck table from 13.3; projected-velocity snap over 0.45 s and 0.42 s stretch return. Expanded avatar pages the real avatar photo/video list and has a reflection. | Port the pure equations and use `ProfileGalleryView` for the expanded pager, decoupled from a RecyclerView parent; replace direct pull→ease-out mapping and the fake visible suction pill. |
| Music island | Current playing track in this peer's saved-music session, otherwise the peer's first/full-user track. Tap toggles the displayed track; long press lists up to 10 tracks, checkmark/artist/selection, separator, Show Playlist. Seek only on release. Rest bars are 12/8/4. 30 Hz bar spring. | Bind a peer-scoped session and track identity, implement the track menu and release-only seeking, and remove the synthetic random equalizer. |
| Decoded-audio pulse | 2048-sample Hann FFT, 512 hop; bass 30–160 Hz and full band to 9 kHz; log spectral flux; 24 s history; 10 s tempo fit each second (70–180 BPM); playback/output-latency compensation. Club activates only once analysis covers playback. | Feed `VideoPlayer`'s existing decoded `AudioVisualizerDelegate` into a real analyzer. No `Visualize`r/mic capture and no second player. Synthetic pulse remains only an explicit diagnostic option, never production behavior. |
| Ordinary-gift orbit fallback (Android product rule) | Pinned, model-bearing, non-hidden NFTs (excluding the gift worn as emoji status) orbit in iOS pin order. **Only when no eligible NFT exists**, up to `min(limit, 4)` distinct ordinary gifts orbit instead: pinned first, then recent, deduplicated by regular gift id, model required, neutral glass tint `0xFFE9EFF8`. Ordinary gifts never pad an NFT orbit; an empty/ineligible candidate set renders no orbit. | `IosgramProfileV2Orbit.selectIds` implements the rule in pure Java with vector tests; `IosgramProfileV2OrbitController` supplies the neutral tint and never mixes regular gifts with NFTs. |
| Gift orbits | Exact three-ring model `(96,30°,14°,30)`, `(138,26°,−10°,26)`, `(176,22°,6°,22)`, order `[1,0,2]`, common 0.35 rad/s cruise, formation/crowd/perspective/presence springs, tether/drag/spin/throw, collisions, jelly/pull/pop, suction/scatter/melt. | Port `ProfileOrbit.swift` deterministically (no random initial placement or independent ring speeds), route real gestures, and render liquid body/sticker/front with 13.3 drop equations and orbit light on the avatar/buttons. |
| Panes and navigation | Profile content and peer tabs—including Gifts—use one nested scroller; requested `open_gifts` opens Gifts; main-tab selection works; story albums and gift collections remain interactive. | Enable a `BaseFragment`-compatible gifts container in `SharedMediaLayout`, enable story albums for Profile V2, remove the `open_gifts` interception exclusion, and keep collapse/touch ownership consistent across pane changes. |
| Header actions and data | 13.3 action list (none on own profile), avatar tap/long-press/add actions, badges/emoji/scam/fake/verified/premium, business/bot/channel/group fields and leading cards use real peer state. | Replace the extra own-profile button row and avatar-only gallery shortcut with the 13.3 action/avatar handlers; audit every card/action against the real Android peer APIs. |
| Lifecycle/accessibility | Pausing/hiding stops frame and audio work; static accessibility modes suppress nonessential motion/transparency; content descriptions and 48+ dp touch targets remain usable. | Tie Choreographer/analyzer/pager subscriptions to attach/resume/visibility and add runtime kill/fallback paths that leave navigation and panes functional. |

## Implementation order

1. **Pure 13.3 model + deterministic tests.** Port header geometry, curves/springs, pull/photo/scroll snap/suction, backdrop/pattern, card style, and orbit state into small readable Java classes. Test boundary conditions, finite values, deterministic stepping, and zero/allocation-free frame paths.
2. **Views and photo.** Rebuild the three existing Profile V2 classes around the shared layout result; replace synthetic cover/avatar code; integrate `ProfileGalleryView` photo/video paging, center/side gestures, reflection, and fallback single-photo viewer.
3. **Music.** Implement peer-scoped track/session/menu/seeking first, then a real PCM FFT/flux/tempo analyzer connected to `VideoPlayer`'s decoder tee. Drive island bars, club light, avatar, and drops from timestamp-compensated analysis; no clock-only beat animation.
4. **Gift motion and liquid surfaces.** Port orbit stepping and gesture state machines, deterministic gift ordering/tints, and body/sticker/front layers with an AGSL/API fallback. Ensure fixed-size shader surfaces, bounded DPR, no per-frame bitmap/document allocations, and dormant offscreen/hidden clocks.
5. **Content and actions.** Generalize gifts/story panes without casting Profile V2 to `ProfileActivity`; honor `open_gifts` and `main_tab`; complete avatar menus, badges, and action/card gaps.
6. **Verification.** Run the pure-model/orbit/music harnesses and source/performance audits locally, type-check the Android sources against the API 33 platform, then build and sign through `build-android.yml` and verify the artifact. Emulator/device interaction, lifecycle, frame-time, and screenshot comparisons against an iOS 13.3 device remain a separate runtime pass; source inspection is not claimed as visual proof.

## Completion gates

- Clean compilation against the pinned Android tree; no speculative Telegram APIs.
- All Profile V2 geometry and motion constants trace to the 13.3 snapshot above; no old-cover color sampler, random orbit placement, or synthetic production equalizer remains.
- Photo/video avatar paging, peer music selection/menu/seek, Gifts navigation/tab, and own-profile action behavior pass runtime tests.
- Backgrounding/hiding halts visual and analysis loops; no player/session/listener leaks; low-end/Reduced Motion/Reduced Transparency fallbacks remain navigable.
- Visual claims are backed by captured Android frames plus explicit residual differences where iOS rendering cannot be reproduced exactly on Android Canvas/AGSL.

## Status in the 33e recovery

Implemented on top of the preserved Phase 19–22 work (`profile_v2_33f` stays default-on; rejected Phase 23 and post-13.3 behavior are not restored):

- `IosgramProfileV2Model` is the single source for header/collapse/photo/pull/suction geometry, springs, and `ProfileMusicIsland` metrics/bar targets/seek/position text. `ProfileV2RootView` consumes it for measure/layout/draw/hit-testing, spring-driven expansion, and nested scrolling/fling.
- `IosgramProfileV2MusicAnalysis` (whole-track FFT grid + `LiveAnalysis` lock-free `Snapshot`), `IosgramMusicPcmTap` (`0029`), and the refcounted `IosgramProfileMusicEngine` provide real decoded-audio bass/beat/energy. `MusicIslandCapsuleView` and the club backdrop consume timestamp-compensated pulses; synthetic club/equalizer/disco paths were removed.
- `IosgramProfileV2Orbit` + `IosgramProfileV2OrbitController` + `ios_profile_gift_drop.agsl` / `ios_profile_gift_light.agsl` / `ios_profile_club.agsl` implement the 13.3 three-ring motion, liquid drop body/sticker/front passes, star atlas, and drop light on the avatar, with non-AGSL fallbacks below API 33.
- Collectible `center/edge/pattern/text` colors and pattern documents drive `HeaderBackdropView`; `open_gifts`, `main_tab`, Gifts collections, and story albums work inside Profile V2 through `0030` instead of bouncing to the classic profile.

Verification performed locally (no Android device/emulator in the sandbox):

- Pure-Java ECJ harnesses: model + Swift vectors, orbit + selection/fallback vectors, and music analysis + iOS `ProfileMusicAnalysisTests` vectors.
- Clean-worktree `tools/apply_overlay.sh` run applying all patches `0001`–`0030` with `git apply`.
- ECJ type-check of the Profile V2 Android sources against `android-33/android.jar` (real Telegram 13.4.0 tree, minimal AndroidX stubs) with zero errors in the iosgram sources.
- `tools/phase18_source_audit.py` and `tools/perf_audit_check.sh` on the reconstructed tree.

Residual runtime risks to check on device: AGSL driver compilation/precision (RuntimeShader is constructed lazily and falls back to Canvas gradients on failure), PCM timestamp alignment across seek/rate changes, and gesture/scroll feel versus iOS.
