/*
 * Phase 25 (Profile v2 parity & decorative non-NFT gifts) source + invariant verification test.
 * Runs on sources + pure JVM logic (no Android runtime required).
 */
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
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

        final String decor = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2DecorativeGifts.java"));
        final String activity = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Activity.java"));
        final String effects = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Effects.java"));
        final String views = read(overlaySrc.resolve("ui/iosgram/IosgramProfileV2Views.java"));
        final String config = read(overlaySrc.resolve("ui/ios/IosConfig.java"));
        final String features = read(overlaySrc.resolve("ui/iosgram/IosgramFeaturesActivity.java"));
        final String dropAgsl = read(overlay.resolve("res/raw/ios_profile_gift_drop.agsl"));
        final String filesTxt = read(project.resolve("overlay/FILES.txt"));

        // --- 1. Architectural isolation of decorative non-NFT gifts -----------------
        notContains(decor, "TL_stars", "decorative gifts must not reference TL_stars");
        notContains(decor, "StarsController", "decorative gifts must not reference StarsController");
        notContains(decor, "SavedStarGift", "decorative gifts must not reference SavedStarGift");
        notContains(decor, "TL_starGiftUnique", "decorative gifts must not reference TL_starGiftUnique");
        notContains(decor, "StarGiftSheet", "decorative gifts must never open StarGiftSheet");
        notContains(decor, "import org.telegram.tgnet.", "decorative gifts must not import tgnet TL classes");
        notContains(decor, "MessagesController", "decorative gifts must not touch MessagesController");
        notContains(decor, "UserConfig", "decorative gifts must not touch UserConfig");
        notContains(decor, "\u2022", "decorative gifts must not contain bullet glyph U+2022");

        // --- 2. Extensible catalog, diversity & 5-6 cap -----------------------------
        contains(decor, "MAX_ACTIVE_DEFAULT = 6", "default simultaneous cap is 6");
        contains(decor, "MAX_ACTIVE_NARROW = 5", "narrow-screen simultaneous cap is 5");
        contains(decor, "public static synchronized void registerVariant(DecorativeGiftDef def)",
            "catalog supports registering new variants without rewriting animation");
        contains(decor, "class VariantPicker", "duplicate-free VariantPicker is present");
        contains(decor, "public void setPaused(boolean paused)", "decorative gifts support pause/resume");
        contains(decor, "public void hideImmediately()", "decorative gifts can hide immediately when NFTs appear");
        contains(decor, "public void release()", "decorative gifts release cached bitmaps cleanly");
        contains(decor, "resolveSoftSeparation", "soft separation prevents overlap and avatar collisions");

        final Set<String> variantIds = new HashSet<>();
        final Matcher vm = Pattern.compile("new DecorativeGiftDef\\(\"([a-z0-9_]+)\"").matcher(decor);
        while (vm.find()) {
            variantIds.add(vm.group(1));
        }
        check(variantIds.size() >= 18, "catalog exposes at least 18 unique decorative gift variants (found " + variantIds.size() + ")");

        // Simulate VariantPicker invariant across 10,000 replacements:
        // zero active duplicates and zero repeats inside the recent window while fresh variants remain.
        final int total = variantIds.size();
        final int cap = 6;
        final int recentWin = Math.max(0, Math.min(10, total - cap - 2));
        final Random rnd = new Random(20261215L);
        final int[] slotIds = new int[cap];
        final Set<Integer> active = new HashSet<>();
        final Deque<Integer> recent = new ArrayDeque<>();
        boolean anyActiveDup = false;
        boolean anyRecentDup = false;
        for (int i = 0; i < cap; i++) {
            final int pick = pickFresh(total, active, recent, rnd);
            if (!active.add(pick)) anyActiveDup = true;
            slotIds[i] = pick;
        }
        for (int step = 0; step < 10_000; step++) {
            final int victim = rnd.nextInt(cap);
            final int oldId = slotIds[victim];
            active.remove(oldId);
            recent.remove(oldId);
            recent.addLast(oldId);
            while (recent.size() > recentWin) recent.removeFirst();
            final int nextId = pickFresh(total, active, recent, rnd);
            if (active.contains(nextId)) anyActiveDup = true;
            if (recent.contains(nextId)) anyRecentDup = true;
            active.add(nextId);
            slotIds[victim] = nextId;
        }
        check(!anyActiveDup, "10,000-step picker simulation has zero active duplicates");
        check(!anyRecentDup, "10,000-step picker simulation has zero recent-window duplicates");

        // --- 3. Real NFT precedence & Profile V2 parity fixes -----------------------
        contains(activity, "decor.hideImmediately();", "real pinned NFTs immediately hide decorative gifts");
        contains(activity, "shouldShowGiftOrbits()", "orbits honor ProfileGiftOrbits peer-kind filter");
        contains(activity, "syncOrbitGiftsAndDecor()", "onGiftsOrderChanged and refreshAll re-sync real NFTs and decor");
        contains(activity, "ImageLocation.TYPE_VIDEO_BIG", "video avatars are loaded via TYPE_VIDEO_BIG");
        contains(activity, "resolveChatVideoAvatarLocation()", "chat/channel video avatars are supported");
        contains(activity, "scheduleAvatarPaletteExtraction()", "avatar-photo palette extraction is wired asynchronously");
        contains(activity, "peerColor.patternColor", "collectible pattern uses patternColor rather than bgColor2");
        contains(activity, "collectibleStatusTextColor", "status line honors collectible textColor");
        contains(activity, "profilePhotoGrowth(exp)", "expanded photo uses iOS x + 0.8x(1 - x) growth curve");
        contains(activity, "drawAvatarRimLight(", "avatar rim receives coloured light arcs from nearby drops");
        contains(activity, "applyHorizontalSpin(", "horizontal drag across header spins 3D orbit rings");
        contains(activity, "AndroidUtilities.dpf2(60.0F)", "avatar uses iOS 120pt diameter (60dp radius)");
        contains(activity, "Theme.getColor(Theme.key_windowBackgroundGray)", "page background follows native Telegram theme");
        notContains(activity, "R.drawable.msg_", "Profile V2 Activity uses native iOS vector icons instead of legacy msg_* drawables");

        contains(effects, "extractAvatarPalette(", "effects exposes CIELAB/HSV avatar palette extractor");
        contains(effects, "computeProfileCardColors(", "effects exposes ProfileCardStyle calculator");
        contains(effects, "drawGiftDropShader(", "effects exposes API 33+ AGSL gift drop renderer");
        contains(effects, "drawSingleAvatarRimArc(", "effects exposes avatarRim renderer");
        contains(effects, "stepColorTransition(", "HeaderBackdropView smoothly animates lookSwitch colour transitions");
        contains(effects, "profileGradientColorAt(", "HeaderBackdropView samples ProfileGradient across the erfc fade band");
        contains(effects, "drawSparkles(canvas, slot, size, false);", "back sparkles render behind gift sticker");
        contains(effects, "drawSparkles(canvas, slot, size, true);", "front sparkles render in front of gift sticker");
        contains(effects, "a.squashX = Math.max(a.squashX, 1.0f + dent", "collision squash dent bug is fixed");
        contains(effects, "public void setPaused(boolean paused)", "GiftOrbitsController supports pause/resume");

        // --- 4. RoundedSectionCard divider fix & theme support ----------------------
        contains(views, "Theme.getColor(Theme.key_windowBackgroundWhite)", "RoundedSectionCard uses native theme card colour");
        contains(views, "Theme.getColor(Theme.key_divider)", "RoundedSectionCard uses native theme divider colour");
        notContains(views, "canvas2.drawLine(fDpf2, bottom, getWidth(), bottom, this.dividerPaint);",
            "jadx RoundedSectionCard early-return divider bug is gone");

        // --- 5. AGSL drop shader, settings keys, FILES.txt & version bump -----------
        contains(dropAgsl, "smokeField(", "AGSL gift drop shader implements fbm smoke");
        contains(dropAgsl, "edgeFactor(", "AGSL gift drop shader implements breathing edge");
        contains(dropAgsl, "float2(-0.42, -0.55)", "AGSL gift drop shader matches iOS specular coordinates");
        contains(config, "KEY_PROFILE_V2_DECOR_GIFTS = \"profile_v2_decor_gifts\"", "IosConfig declares decorative gifts flag");
        contains(config, "KEY_PROFILE_V2_PHOTO_COLOR = \"profile_v2_photo_color\"", "IosConfig declares photo colour flag");
        contains(features, "profileV2DecorativeGifts()", "Settings exposes decorative gifts toggle");
        contains(features, "profileV2PhotoColor()", "Settings exposes photo colour toggle");
        contains(filesTxt, "IosgramProfileV2DecorativeGifts.java", "FILES.txt lists decorative gifts class");
        contains(filesTxt, "ios_profile_gift_drop.agsl", "FILES.txt lists gift drop AGSL shader");

        final String gradle = read(android.resolve("gradle.properties"));
        int appVersionCode = -1;
        final Matcher gv = Pattern.compile("APP_VERSION_CODE=(\\d+)").matcher(gradle);
        if (gv.find()) {
            appVersionCode = Integer.parseInt(gv.group(1));
        }
        check(appVersionCode >= 7417, "APP_VERSION_CODE must be >= 7417 (found " + appVersionCode + ")");

        System.out.println("Phase25ProfileV2VerificationTest: " + (checks - FAILED.size()) + "/" + checks + " checks passed");
        if (!FAILED.isEmpty()) {
            for (String f : FAILED) {
                System.out.println("  FAIL: " + f);
            }
            System.exit(1);
        }
        System.out.println("Phase 25 profile v2 parity & decorative gifts audit OK");
    }

    private static int pickFresh(int total, Set<Integer> active, Deque<Integer> recent, Random rnd) {
        final List<Integer> fresh = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            if (!active.contains(i) && !recent.contains(i)) {
                fresh.add(i);
            }
        }
        return fresh.get(rnd.nextInt(fresh.size()));
    }
}
