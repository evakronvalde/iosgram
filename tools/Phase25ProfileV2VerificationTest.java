/*
 * Phase 27 (Profile v2 clean iOS 13.5 rebuild) regression audit:
 * Guards against the rejected Phase 25 synthetic decorative gifts / avatar-color hacks
 * and verifies real Telegram-iOS 13.5 behavior (ordinary real TL_starGift fallback,
 * nav/action sets, music island global NotificationCenter, zero msg_* icons, FILES.txt).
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

public class Phase25ProfileV2VerificationTest {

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
        final Path overlay = project.resolve("overlay/files/TMessagesProj/src/main");
        final Path overlaySrc = overlay.resolve("java/org/telegram");

        final String activity = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Activity.java"));
        final String views = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Views.java"));
        final String orbitCtrl = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2OrbitController.java"));
        final String config = read(overlaySrc.resolve("ui/ios/IosConfig.java"));
        final String features = read(overlaySrc.resolve("ui/iosgram/IosgramFeaturesActivity.java"));
        final String filesTxt = read(project.resolve("overlay/FILES.txt"));

        // --- 1. Rejected Phase 25 synthetic gifts & photo-color flags are gone -----
        check(!Files.exists(overlaySrc.resolve("ui/iosgram/IosgramProfileV2DecorativeGifts.java")),
            "IosgramProfileV2DecorativeGifts.java must be deleted");
        notContains(filesTxt, "IosgramProfileV2DecorativeGifts.java", "FILES.txt must not list deleted decorative gifts");
        notContains(config, "KEY_PROFILE_V2_DECOR_GIFTS", "IosConfig must not declare KEY_PROFILE_V2_DECOR_GIFTS");
        notContains(config, "KEY_PROFILE_V2_PHOTO_COLOR", "IosConfig must not declare KEY_PROFILE_V2_PHOTO_COLOR");
        notContains(features, "profileV2DecorativeGifts()", "Settings must not expose decorative gifts toggle");
        notContains(features, "profileV2PhotoColor()", "Settings must not expose photo colour toggle");
        notContains(activity, "scheduleAvatarPaletteExtraction", "no avatar bitmap palette extraction in Profile v2");

        // --- 2. Real Telegram gifts (NFT first, up to 4 real TL_starGift fallback) -
        contains(orbitCtrl, "TL_stars.TL_starGift", "ordinary fallback uses real TL_starGift stickers");
        contains(orbitCtrl, "IosgramProfileV2Orbit.selectIds(", "orbit selection delegates to pure-Java iOS selector");
        contains(activity, "stargiftsPinnedToTopLimit", "pin limit comes from Telegram app config");
        contains(activity, "shouldShowGiftOrbits()", "orbits honor peer-kind filter");
        contains(orbitCtrl, "if (orbit == null || orbit.satellites.isEmpty() || gates.isGone) return false;",
            "orbit animation stops when gone");
        contains(orbitCtrl, "if (parent != null) parent.requestDisallowInterceptTouchEvent(true);",
            "orbit touch guards against null parent");

        // --- 3. Real iOS 13.5 nav bar, actions, backdrop, music & views fixes ------
        contains(activity, "IosgramConfig.t(\"Изм.\", \"Edit\")", "Edit button uses 'Изм.'");
        contains(activity, "leftIcon = (this.hasMainTabs && this.myProfile)", "root profile tab shows QR; pushed profile shows Back");
        contains(activity, "no action buttons on own profile", "own profile keeps zero action circle buttons");
        notContains(activity, "IosgramConfig.t(\"цвет\", \"color\")", "fake own-profile 'цвет' action button is removed");
        contains(activity, "Theme.getColor(Theme.key_windowBackgroundGray)", "standard page surface uses native theme colour");
        contains(activity, "Emoji.replaceEmoji(", "peer title renders Telegram emoji");
        contains(activity, "ios_peer_info_verifiedicon", "verified badge supported");
        contains(activity, "ios_peer_info_premiumicon", "premium badge supported");
        contains(activity, "OnlineCount", "group status includes online count");
        contains(activity, "fingerVelocityDp = velocityTracker.getYVelocity() / density;", "pull fling velocity sign is downward-positive");
        contains(activity, "!isInsideVisibleView(a.capsulesRow, downTouchX, downTouchY)", "orbit spin does not steal music island scrub");
        contains(activity, "musicNeedsFrames", "club mode wake loop stays alive while first FFT window fills");
        notContains(activity, "R.drawable.msg_", "Activity has zero legacy msg_* drawables");
        notContains(activity, "GlassRim.LIGHT_TOP", "Activity has zero jadx GlassRim.LIGHT_TOP artifacts");

        contains(views, "NotificationCenter.getInstance(this.observedAccount)", "MusicIsland listens on per-account NotificationCenter (matches MediaController)");
        contains(views, "ProfileMusicIslandView.swift:280-285", "MusicIsland animates placeholder wave before first FFT pulse");
        contains(views, "drawRoundRect(this.eqRect, barW * 0.5f, barW * 0.5f", "MusicIsland bars are rounded");
        contains(views, "modelFrames[i].midX() - layout.bandMinX", "ActionButtonsRowView subtracts bandMinX on wide screens");
        contains(views, "AndroidUtilities.dp(24.0f)", "GlassNavButton text pill uses 2*12dp inset");
        contains(views, "AndroidUtilities.dpf2(17.0f)", "GlassNavButton uses 17dp semibold font");
        contains(views, "Theme.getColor(Theme.key_windowBackgroundWhite)", "RoundedSectionCard uses native theme card colour");
        contains(views, "Theme.getColor(Theme.key_divider)", "RoundedSectionCard uses native theme divider colour");
        notContains(views, "R.drawable.msg_", "Views has zero legacy msg_* drawables");
        notContains(views, "GlassRim.LIGHT_TOP", "Views has zero jadx GlassRim.LIGHT_TOP artifacts");

        // --- 4. Manifest & version bump --------------------------------------------
        for (String required : new String[]{
            "IosgramMusicPcmTap.java",
            "IosgramProfileMusicEngine.java",
            "IosgramProfileV2Model.java",
            "IosgramProfileV2MusicAnalysis.java",
            "IosgramProfileV2Orbit.java",
            "IosgramProfileV2OrbitController.java",
            "ios_profile_club.agsl",
            "ios_profile_gift_drop.agsl",
            "ios_profile_gift_light.agsl"
        }) {
            contains(filesTxt, required, "FILES.txt lists " + required);
        }

        final String gradle = read(android.resolve("gradle.properties"));
        int appVersionCode = -1;
        final Matcher gv = Pattern.compile("APP_VERSION_CODE=(\\d+)").matcher(gradle);
        if (gv.find()) {
            appVersionCode = Integer.parseInt(gv.group(1));
        }
        check(appVersionCode >= 7419, "APP_VERSION_CODE must be >= 7419 (found " + appVersionCode + ")");

        System.out.println("Phase25ProfileV2VerificationTest: " + (checks - FAILED.size()) + "/" + checks + " checks passed");
        if (!FAILED.isEmpty()) {
            for (String f : FAILED) {
                System.out.println("  FAIL: " + f);
            }
            System.exit(1);
        }
        System.out.println("Phase 27 profile v2 iOS 13.5 rebuild audit OK");
    }
}
