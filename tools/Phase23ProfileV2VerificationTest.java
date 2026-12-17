/*
 * Phase 23/27 (Profile v2) source contract verification:
 * Verifies the SharedMediaLayout.ProfileSharedMediaHost contract, zero-permission decoded-PCM tap,
 * pure-Java Telegram-iOS 13.5 model/orbit/music ports, AGSL shaders, and version floor.
 */
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    private static void notContains(String haystack, String needle, String name) {
        check(!haystack.contains(needle), name + " [unexpected: " + needle + "]");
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
            "SharedMediaLayout accepts ProfileActivity OR ProfileSharedMediaHost");

        final String gifts = read(src.resolve("ui/Gifts/ProfileGiftsContainer.java"));
        contains(gifts, "import org.telegram.ui.Components.SharedMediaLayout;", "ProfileGiftsContainer imports SharedMediaLayout");
        contains(gifts, "onGiftsOrderChanged()", "gifts notify the host on reorder");
        check(gifts.split("scrollToSharedMedia", -1).length - 1 >= 4, "gifts scroll the host to shared media");
        check(gifts.split("ProfileSharedMediaHost", -1).length - 1 >= 6, "gifts route through the host at every call site");

        // --- 2. Zero-permission renderer-thread-safe PCM tap -----------------------
        final String videoPlayer = read(src.resolve("ui/Components/VideoPlayer.java"));
        contains(videoPlayer, "private volatile boolean mixedPlayWhenReady;", "mixedPlayWhenReady is volatile");
        contains(videoPlayer, "private volatile long pcmPositionMs;", "pcmPositionMs is volatile");
        contains(videoPlayer, "IosgramMusicPcmTap.dispatch(", "VideoPlayer dispatches decoded PCM to IosgramMusicPcmTap");
        contains(videoPlayer, "IosgramMusicPcmTap.reset(", "VideoPlayer resets IosgramMusicPcmTap on flush/release");
        notContains(videoPlayer, "audioVisualizerDelegate != null || IosgramMusicPcmTap.hasSink()",
            "autoplay video players must not hijack the music PCM tap");

        final String pcmTap = read(overlaySrc.resolve("ui/iosgram/IosgramMusicPcmTap.java"));
        final String musicEngine = read(overlaySrc.resolve("ui/iosgram/IosgramProfileMusicEngine.java"));
        contains(pcmTap, "buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)", "PCM tap reads without consuming buffer");
        contains(musicEngine, "setOnAnalysisListener(", "music engine exposes onAnalysis wake callback");
        notContains(musicEngine, "AudioRecord", "music engine uses zero microphone capture");
        notContains(musicEngine, "Visualizer(", "music engine does not use system Visualizer");

        // --- 3. Pure-Java Telegram-iOS 13.5 model, orbit, music ports --------------
        final String model = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Model.java"));
        contains(model, "0.915", "ProfileGradient top stop dims centre colour by 0.915");
        contains(model, "306.0", "ProfileGradient mid stop sits at 306dp");
        contains(model, "437.0", "ProfileGradient bottom stop sits at 437dp");
        contains(model, "HEADER_BOTTOM_OFFSET = 26.0", "collapsed header bottom offset is 26dp");
        contains(model, "HEADER_COLOR_FADE_SIGMA = 24.0", "iOS 13.5 erfc fade sigma is 24dp");
        contains(model, "public static double erfc(double x)", "erfc helper is present");
        contains(model, "class HeaderColorLatch", "header colour latch (0.50/0.62) is present");
        contains(model, "class PaneSetLatch", "pane action set latch (1.0/0.5) is present");
        contains(model, "showsGiftOrbits(", "peer-kind orbit filter is present");

        final String effects = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Effects.java"));
        contains(effects, "headerColorFadeStops(", "backdrop applies iOS 13.5 erfc fade stops");
        contains(effects, "headerColorLatch", "backdrop latches header chrome polarity");
        contains(effects, "getHeaderColorAtY(", "backdrop exposes gradient tint sampling");
        notContains(effects, "Visualizer(", "no system visualizer in effects");
        notContains(effects, "AudioEffect", "no AudioEffect in effects");
        notContains(effects, "LiteMode.isEnabled(4112)", "no magic LiteMode bitmask");

        // --- 4. AGSL shaders (Metal -> AGSL ports) ---------------------------------
        final String clubAgsl = read(overlay.resolve("res/raw/ios_profile_club.agsl"));
        final String dropAgsl = read(overlay.resolve("res/raw/ios_profile_gift_drop.agsl"));
        final String lightAgsl = read(overlay.resolve("res/raw/ios_profile_gift_light.agsl"));
        contains(clubAgsl, "0.14", "club shader matches 0.5 - 0.14 * bass dim");
        contains(clubAgsl, "2.6", "club shader drop pools reach 2.6 radii");
        contains(dropAgsl, "fbm(", "gift drop shader implements fbm smoke");
        contains(dropAgsl, "edgeWave(", "gift drop shader implements breathing edge");
        check(lightAgsl.length() > 100, "gift light shader is present");
        for (String bad : new String[]{"fwidth", "dFdx", "dFdy", "texture2d"}) {
            notContains(dropAgsl, bad, "gift drop AGSL has no unsupported Metal token " + bad);
            notContains(clubAgsl, bad, "club AGSL has no unsupported Metal token " + bad);
            notContains(lightAgsl, bad, "gift light AGSL has no unsupported Metal token " + bad);
        }

        // --- 5. Profile v2 Activity & Views host contract --------------------------
        final String activity = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Activity.java"));
        contains(activity, "SharedMediaLayout.ProfileSharedMediaHost", "Activity implements ProfileSharedMediaHost");
        contains(activity, "public void scrollToSharedMedia(boolean animated)", "host scrollToSharedMedia is implemented");
        contains(activity, "public org.telegram.ui.Components.UndoView getUndoView()", "host getUndoView is implemented");
        contains(activity, "public void onGiftsOrderChanged()", "host onGiftsOrderChanged is implemented");
        contains(activity, "public boolean isMyProfile()", "host isMyProfile is implemented");
        contains(activity, "public boolean isOpenGiftsUpgradable()", "host isOpenGiftsUpgradable is implemented");
        contains(activity, "IosgramConfig.t(\"Изм.\", \"Edit\")", "Edit pill uses official iOS Russian label 'Изм.'");
        notContains(activity, "\"Изменить\"", "long 'Изменить' label is absent");

        // --- 6. Version bump (monotonic floor >= 7419) -----------------------------
        final String gradle = read(android.resolve("gradle.properties"));
        int appVersionCode = -1;
        final Matcher gv = Pattern.compile("APP_VERSION_CODE=(\\d+)").matcher(gradle);
        if (gv.find()) {
            appVersionCode = Integer.parseInt(gv.group(1));
        }
        check(appVersionCode >= 7419, "APP_VERSION_CODE must be >= 7419 (found " + appVersionCode + ")");

        System.out.println("Phase23ProfileV2VerificationTest: " + (checks - FAILED.size()) + "/" + checks + " checks passed");
        if (!FAILED.isEmpty()) {
            for (String f : FAILED) {
                System.out.println("  FAIL: " + f);
            }
            System.exit(1);
        }
        System.out.println("Phase 23/27 profile v2 source audit OK");
    }
}
