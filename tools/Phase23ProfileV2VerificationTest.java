/*
 * Phase 23 (Profile v2) source audit: asserts the iOS profile port is wired the way Telegram-iOS release-13.5
 * behaves — the shared-media host contract, the zero-permission beat tap, the exact header gradient/pattern
 * numbers, the liquid-glass orbit physics and the AGSL club light. Runs on sources only, no Android runtime.
 */
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class Phase23ProfileV2VerificationTest {

    private static final List<String> FAILED = new ArrayList<>();
    private static int checks;

    private static String read(Path p) throws IOException {
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    private static void check(boolean cond, String name) {
        checks++;
        if (!cond) {
            FAILED.add(name);
        }
    }

    private static void contains(String haystack, String needle, String name) {
        check(haystack.contains(needle), name + " [missing: " + needle + "]");
    }

    public static void main(String[] args) throws Exception {
        final Path project = Paths.get(args.length > 0 ? args[0] : ".");
        final Path android = Paths.get(args.length > 1 ? args[1] : System.getProperty("user.home") + "/.cache/repos/android");
        final Path src = android.resolve("TMessagesProj/src/main/java/org/telegram");
        final Path overlay = project.resolve("overlay/files/TMessagesProj/src/main");
        final Path overlaySrc = overlay.resolve("java/org/telegram");

        // --- 1. Shared-media host contract, both sides -----------------------------
        final String sharedMedia = read(src.resolve("ui/Components/SharedMediaLayout.java"));
        contains(sharedMedia, "public interface ProfileSharedMediaHost", "SharedMediaLayout declares the host interface");
        contains(sharedMedia, "getDialogId()", "host exposes getDialogId");
        contains(sharedMedia, "getTopicId()", "host exposes getTopicId");
        contains(sharedMedia, "isOpenGiftsUpgradable()", "host exposes isOpenGiftsUpgradable");
        contains(sharedMedia, "getUndoView()", "host exposes getUndoView");
        contains(sharedMedia, "prepareBlurBitmap()", "host exposes prepareBlurBitmap");
        check(sharedMedia.contains("instanceof ProfileActivity") && sharedMedia.contains("ProfileSharedMediaHost"),
            "SharedMediaLayout accepts ProfileActivity OR the new host");

        final String gifts = read(src.resolve("ui/Gifts/ProfileGiftsContainer.java"));
        contains(gifts, "import org.telegram.ui.Components.SharedMediaLayout;", "ProfileGiftsContainer imports SharedMediaLayout");
        contains(gifts, "onGiftsOrderChanged()", "gifts notify the host on reorder");
        check(gifts.split("scrollToSharedMedia", -1).length - 1 >= 6, "gifts scroll the host to shared media");
        check(gifts.split("ProfileSharedMediaHost", -1).length - 1 >= 6, "gifts route through the host at every call site");

        // --- 2. Zero-permission beat analysis ---------------------------------------
        final String videoPlayer = read(src.resolve("ui/Components/VideoPlayer.java"));
        contains(videoPlayer, "void onBeatAnalysis(boolean playing, float bass, float energy, float flux)",
            "VideoPlayer declares onBeatAnalysis");
        contains(videoPlayer, "boolean needBeatAnalysis()", "VideoPlayer declares needBeatAnalysis");
        contains(videoPlayer, "final boolean needVis = audioVisualizerDelegate.needUpdate();",
            "visualizer and beat consumers are polled independently");
        check(videoPlayer.contains("i >= 1 && i <= 14"), "low-band RMS window is taken from FFT bins");
        check(videoPlayer.contains("rawFlux = Math.max(0f, bassClamped - prevBassEnergy)"),
            "spectral flux is the positive low-band delta");
        check(!videoPlayer.contains("postDelayed(() -> {\n                    audioUpdateHandler.removeCallbacksAndMessages(null);\n                    audioVisualizerDelegate.onBeatAnalysis"),
            "the beat frame is not delayed behind the visualizer's 130ms gate");

        final String mediaController = read(src.resolve("messenger/MediaController.java"));
        contains(mediaController, "public interface AudioBeatListener", "MediaController exposes AudioBeatListener");
        contains(mediaController, "public void addAudioBeatListener(AudioBeatListener listener)", "beat listeners can register");
        contains(mediaController, "public void removeAudioBeatListener(AudioBeatListener listener)", "beat listeners can unregister");
        contains(mediaController, "audioBeatListeners.get(i).onAudioBeatFrame(playing, bass, energy, flux)",
            "beat frames fan out to listeners");
        contains(mediaController, "public boolean needBeatAnalysis()", "the tap is only armed while someone listens");
        // The beat tap only reads buffers ExoPlayer already decodes: assert the new block itself is capture-free.
        final int beatBlock = mediaController.indexOf("public interface AudioBeatListener");
        check(beatBlock >= 0 && !mediaController.substring(beatBlock, Math.min(mediaController.length(), beatBlock + 900))
                .contains("AudioRecord"),
            "the AudioBeatListener API is free of system-audio capture");
        check(mediaController.contains("void onBeatAnalysis(boolean playing, float bass, float energy, float flux)"),
            "MediaController forwards the decoder's own analysis frames");

        // --- 3. Exact iOS header gradient, glow and pattern -------------------------
        final String effects = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Effects.java"));
        contains(effects, "0.915f", "ProfileGradient top stop dims the centre colour by 0.915");
        contains(effects, "dpf2(306", "ProfileGradient mid stop sits at 306dp");
        contains(effects, "dpf2(437f)", "ProfileGradient bottom stop sits at 437dp");
        contains(effects, "blendARGB(top, edgeColor, 0.75f)", "mid stop mixes 0.75 toward the edge colour");
        contains(effects, "PROFILE_GLOW_RADIUS_DP = 300.0f", "profileColor glow radius is 300dp");
        contains(effects, "class ProfileHeaderColorLatch", "header colour uses the 0.50/0.62 latch");
        contains(effects, "LEAVE = 0.50f", "latch leave threshold");
        contains(effects, "RETURN = 0.62f", "latch return threshold");
        contains(effects, "class LokiRng", "header pattern uses the LokiRng port");
        contains(effects, "1099087573", "LokiRng keeps the iOS mixing constant");
        contains(effects, "2.3283064365387e-10f", "LokiRng keeps the iOS float scale");
        contains(effects, "PATTERN_RINGS = 5", "pattern has 5 rings");
        contains(effects, "PATTERN_ICONS_PER_RING = 6", "pattern has 6 icons per ring");
        contains(effects, "PATTERN_FIRST_GAP_DP = 22.0f", "first ring gap is 22dp");
        contains(effects, "PATTERN_STEP_DP = 28.0f", "ring distance is 28dp");
        contains(effects, "PATTERN_ICON_SIZE_DP = 26.0f", "pattern icons are 26dp");
        contains(effects, "PATTERN_ICON_ALPHA = 0.8f", "pattern icons draw at 0.8");
        contains(effects, "PATTERN_FADE_ALPHA = 0.6f", "pattern fade peaks at 0.6");
        contains(effects, "PATTERN_ELLIPSE_W_DP = 380.0f", "pattern fade is 380dp wide");
        contains(effects, "? 327.0f : 254.0f", "fade is 254dp, 327dp for a collectible with buttons");
        contains(effects, "PATTERN_COLLAPSED_DISTANCE_DP = 20.0f", "rings close in to 20dp");
        contains(effects, "suction * 1.6f", "closing runs over suction * 1.6");
        contains(effects, "cubicBezier0604", "closing easing is cubic-bezier(0.6, 0, 0.4, 1)");
        contains(effects, "<= 0.5f ? 0.0f : 2.0f * r - 1.0f", "profileColor pattern uses the overlay blend");
        contains(effects, "blackOverlayColor(int color)", "the black overlay is applied per channel");
        contains(effects, "erfcApprox", "the header fades into the page through the erfc envelope");
        check(effects.indexOf("PATTERN_ICON_SCALES") > 0, "pattern icon scales are the seeded 30-value table");
        check(effects.contains("0.9594f") && effects.contains("0.8747f"), "icon scale table starts and ends correctly");

        // --- 4. Liquid-glass orbits, drops and club light ---------------------------
        contains(effects, "MAX_ORBIT_GIFTS = 12", "up to 12 pinned gifts orbit the avatar");
        contains(effects, "RING_RADIUS_PT = {96.0f, 138.0f, 176.0f}", "ring radii 96/138/176dp");
        contains(effects, "RING_TILT_DEG = {30.0f, 26.0f, 22.0f}", "ring tilts 30/26/22");
        contains(effects, "RING_ROLL_DEG = {14.0f, -10.0f, 6.0f}", "ring rolls 14/-10/6");
        contains(effects, "RING_SIZE_PT = {30.0f, 26.0f, 22.0f}", "ring sizes 30/26/22dp");
        contains(effects, "RING_ORDER = {1, 0, 2}", "gifts index rings as [1, 0, 2]");
        contains(effects, "0.32f * zNorm * (1.0f - lift)", "perspective is 1 + 0.32 * (z/R) * (1 - lift)");
        contains(effects, "GRAB_SPRING_K = 260.0f", "grab spring stiffness is 260");
        contains(effects, "GRAB_DAMPING = 90.0f", "grab damping is 90");
        contains(effects, "RING_RADIUS_PT[2]) * 1.1f", "a held gift reaches 1.1 rings out");
        contains(effects, "AndroidUtilities.dpf2(4.0f);", "strike gap adds the 4pt cushion");
        contains(effects, "260.0f * overlap", "collision force scales the overlap");
        contains(effects, "avatarBounceVel", "gifts bounce the avatar when they strike it");
        contains(effects, "Math.exp(-dt / 0.08f)", "squash dents relax over tau = 0.08s");
        contains(effects, "class GiftSparkles", "each drop is a snow globe with drifting stars");
        contains(effects, "6364136223846793005L", "sparkles reuse the iOS seeded LCG");
        contains(effects, "new GiftSparkles(16,", "16 sparkles per drop");
        contains(effects, "class GiftDropPlacement", "drop placement spread/scatter/suck is ported");
        contains(effects, "0.45f + 0.12f * ring", "spreadTarget = max(stretch,0) * (0.45 + 0.12 * ring)");
        contains(effects, "0.3f + 0.03f * ring", "scatter out lasts 0.3 + 0.03 * ring");
        contains(effects, "0.6f + 0.07f * ring", "scatter back lasts 0.6 + 0.07 * ring");
        contains(effects, "1.3f * eased", "the suck spiral turns 1.3 times");
        contains(effects, "(1.0f - 0.7f * UtilitiesClamp01(sucked))", "sucked drops shrink to 0.3 radius");
        contains(effects, "0.18f + 0.18f * slot.drawGlow", "gift halo is (0.18 + 0.18 * glow)");
        contains(effects, "r * 0.42f, cy - r * 0.55f", "specular sits at (-0.42, -0.55)");
        contains(effects, "0.52f", "the bounce highlight sits at (0.42, 0.52)");
        contains(effects, "0.2f + 0.5f * UtilitiesClamp01(suction)", "the soft neck copy runs 0.2..0.7");
        contains(effects, "SHADE_DP = 36.0f", "the suction island shade is 36dp");
        contains(effects, "Path.FillType.EVEN_ODD", "the avatar is punched out of the neck as an EVEN_ODD hole");
        contains(effects, "addAudioBeatListener", "the club light reads the real PCM beat");
        contains(effects, "dpf2(320.0f)", "a flick opens the photo past pull + 0.2v = 320dp");
        contains(effects, "dpf2(120.0f)", "the photo opens at a 120dp pull");
        contains(effects, "-AndroidUtilities.dpf2(50.0f)", "it collapses at -50dp");
        contains(effects, "dpf2(32.0f)", "the gallery strip opens at 32dp");
        contains(effects, "0.8f * t * (1.0f - t)", "profilePhotoGrowth is x + 0.8x(1-x)");
        contains(effects, "offset + 0.2f * velocity", "profilePageRelease projects offset + 0.2 * velocity");
        check(!effects.contains("Visualizer(") && !effects.contains("AudioEffect"),
            "no system visualizer or audio effect is used");

        // --- 5. AGSL club light matches ProfileClubLight.metal ----------------------
        final String agsl = read(overlay.resolve("res/raw/ios_profile_club.agsl"));
        contains(agsl, "0.50 - 0.14 * bass", "dim is club * (0.5 - 0.14 * bass)");
        contains(agsl, "pr.z * 2.6", "each pool reaches 2.6 radii");
        contains(agsl, "0.10 + 0.32 * clamp(pr.w, 0.0, 1.0)", "pool brightness is 0.1 + 0.32 * glow");
        contains(agsl, "distance(fragCoord, uCenter) / avR", "flash radius is normalised by the avatar radius");
        contains(agsl, "r < 8.0", "the beat flash is culled beyond 8 avatar radii");
        contains(agsl, "exp(-r * r * 0.20) * (0.22 * beat)", "flash is exp(-r^2 * 0.2) * 0.22 * beat");
        contains(agsl, "half4(half3(premul), half(clamp(dim, 0.0, 0.85)))", "output stays premultiplied");
        contains(agsl, "uDropPos[12]", "the shader carries 12 drops");

        // --- 6. Profile v2 routing and the iOS view metrics -------------------------
        final String activity = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Activity.java"));
        contains(activity, "SharedMediaLayout.ProfileSharedMediaHost", "the V2 page implements the host contract");
        contains(activity, "public void scrollToSharedMedia(boolean animated)", "host scroll is implemented");
        contains(activity, "public org.telegram.ui.Components.UndoView getUndoView()", "undo banner is provided to the cells");
        check(!activity.contains("arguments.getBoolean(\"open_gifts\", false) ||"),
            "open_gifts is no longer forced back to the classic profile");
        check(!activity.contains("arguments.getLong(\"topic_id\", 0L) != 0)"),
            "forum topics are no longer forced back to the classic profile");
        contains(activity, "island.setBeatTracking(true)", "the music island subscribes to the beat while resumed");
        contains(activity, "shouldExpandPhoto(pull, velocity)", "expand settles on iOS distance + velocity");
        contains(activity, "setPatternSource(", "the pattern source distinguishes collectible from profile colour");
        contains(activity, "TON_CAPSULE_MIN_NANOGRAMS = 100_000_000L", "the wallet capsule leads with TON from 0.1");
        contains(activity, "presentFragment(new StarsIntroActivity())",
            "the wallet capsule routes to the stars/TON balance page");
        contains(activity, "+ \" TON\"", "the capsule suffixes the TON balance");
        contains(activity, "starGiftAttributePattern", "the collectible pattern id feeds the header pattern");

        final String views = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Views.java"));
        contains(views, "{12.0f, 8.0f, 4.0f}", "music island bars rest at [12, 8, 4]dp");
        contains(views, "eqPath.moveTo(px, py);", "the paused island shows a play triangle");
        contains(views, "MediaController.getInstance().addAudioBeatListener(this.beatListener)",
            "the equalizer reads the same zero-permission tap");
        contains(views, "AndroidUtilities.dpf2(54.0f)", "action circles are 54dp");
        contains(views, "return 42;", "3 actions sit 42dp apart");
        contains(views, "return 30;", "4 actions sit 30dp apart");
        contains(views, "return 21;", "5 actions sit 21dp apart");
        contains(views, "AndroidUtilities.dp(74.0f), AndroidUtilities.dp(74.0f)", "action columns are 74dp wide");
        contains(views, "toLowerCase(Locale.ROOT)", "action labels are lowercased");
        contains(views, "dpf2(6.0f) - this.labelPaint.ascent()", "labels sit 6dp under the circle");

        // --- 7. Version bump (monotonic floor >= 7412) ------------------------------
        final String gradle = read(android.resolve("gradle.properties"));
        int appVersionCode = -1;
        final java.util.regex.Matcher vm = java.util.regex.Pattern.compile("APP_VERSION_CODE=(\\d+)").matcher(gradle);
        if (vm.find()) {
            appVersionCode = Integer.parseInt(vm.group(1));
        }
        check(appVersionCode >= 7412, "APP_VERSION_CODE must be >= 7412 (found " + appVersionCode + ")");
        check(!gradle.contains("APP_VERSION_CODE=7411"), "the Phase 22 code is no longer in gradle.properties");

        System.out.println("Phase23ProfileV2VerificationTest: " + (checks - FAILED.size()) + "/" + checks + " checks passed");
        if (!FAILED.isEmpty()) {
            for (String f : FAILED) {
                System.out.println("  ✗ " + f);
            }
            System.exit(1);
        }
        System.out.println("✓ Phase 23 profile v2 source audit OK");
    }
}
