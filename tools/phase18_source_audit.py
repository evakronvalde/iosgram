#!/usr/bin/env python3
"""
Phase 18 structural & security audit gate for:
  1) Bug #1: Built-in photo crop -> send pipeline (PhotoViewer, StoryEntry, ImageLoader,
     MediaController, AndroidUtilities, ChatActivity, ChatAttachAlertDocumentLayout, SendMessagesHelper).
  2) Feature #2: Redesigned Year in Review (IosgramWrappedTopics, IosgramWrappedMusic,
     IosgramWrappedEngine, IosgramWrappedStore, IosgramWrappedWinterView, IosgramWrappedSheet).
"""
import os
import sys

REPO = os.environ.get("IOSGRAM_ANDROID_DIR") or os.environ.get("REPO") or os.path.expanduser("~/.cache/repos/android")
PROJECT = os.environ.get("IOSGRAM_PROJECT_DIR") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def read_text(rel_path: str) -> str:
    full = os.path.join(REPO, rel_path)
    if not os.path.isfile(full):
        raise AssertionError(f"Missing expected source file: {full}")
    with open(full, "r", encoding="utf-8", errors="replace") as f:
        return f.read()


def require_contains(src: str, needle: str, label: str) -> None:
    if needle not in src:
        raise AssertionError(f"[FAIL] {label}: missing '{needle}'")


def main() -> int:
    # --- Bug #1: Crop -> Send pipeline checks ---
    au = read_text("TMessagesProj/src/main/java/org/telegram/messenger/AndroidUtilities.java")
    require_contains(au, "public static boolean isAllowedInternalGeneratedMedia(String path)", "AndroidUtilities cache media guard")
    require_contains(au, "Utilities.readlink(path)", "AndroidUtilities symlink rejection")
    require_contains(au, "file.length() <= 0", "AndroidUtilities 0-byte rejection")

    se = read_text("TMessagesProj/src/main/java/org/telegram/ui/Stories/recorder/StoryEntry.java")
    require_contains(se, "Bitmap.Config.HARDWARE", "StoryEntry.getScaledBitmap HARDWARE guard")
    require_contains(se, "scaledOk = Utilities.libyuvARGBSaleBitmap(", "StoryEntry libyuv return check")

    il = read_text("TMessagesProj/src/main/java/org/telegram/messenger/ImageLoader.java")
    require_contains(il, "public static String resolveSavedPhotoSizePath(", "ImageLoader.resolveSavedPhotoSizePath")

    mc = read_text("TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java")
    require_contains(mc, "public void rebuildPhoto(int account, boolean highQuality)", "MediaController.PhotoEntry.rebuildPhoto(account, highQuality)")
    require_contains(mc, "ImageLoader.resolveSavedPhotoSizePath(account, size, compressFormat)", "MediaController non-destructive rebuildPhoto")

    pv = read_text("TMessagesProj/src/main/java/org/telegram/ui/PhotoViewer.java")
    require_contains(pv, "if (currentEditMode != EDIT_MODE_NONE)", "PhotoViewer.sendPressed auto-apply active crop/filter")
    require_contains(pv, "decodeRawSourceForCrop(", "PhotoViewer raw unrotated crop decode fallback")
    require_contains(pv, "ImageLoader.resolveSavedPhotoSizePath(currentAccount, size", "PhotoViewer verified crop output path")

    ca = read_text("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
    require_contains(ca, "info.allowInternalEditedMedia = true;", "ChatActivity edited media flag")

    cad = read_text("TMessagesProj/src/main/java/org/telegram/ui/Components/ChatAttachAlertDocumentLayout.java")
    require_contains(cad, "info.allowInternalEditedMedia = true;", "ChatAttachAlertDocumentLayout edited media flag")

    smh = read_text("TMessagesProj/src/main/java/org/telegram/messenger/SendMessagesHelper.java")
    require_contains(smh, "public boolean allowInternalEditedMedia;", "SendingMediaInfo.allowInternalEditedMedia")
    require_contains(smh, "AndroidUtilities.isAllowedInternalGeneratedMedia(", "SendMessagesHelper document guard")
    require_contains(smh, "ApplicationLoader.applicationContext.getContentResolver().getType(uri)", "SendMessagesHelper MIME fallback before txt")
    require_contains(smh, "sendAsDocumentsAllowInternal", "SendMessagesHelper sendAsDocuments internal propagation")

    # --- Feature #2: Wrapped & Music subsystem checks ---
    for fn in (
        "IosgramWrappedTopics.java",
        "IosgramWrappedMusic.java",
        "IosgramWrappedEngine.java",
        "IosgramWrappedStore.java",
        "IosgramWrappedWinterView.java",
        "IosgramWrappedSheet.java",
    ):
        txt = read_text(f"TMessagesProj/src/main/java/org/telegram/ui/iosgram/{fn}")
        assert len(txt) > 1000, f"{fn} unexpectedly short"

    files_manifest = open(os.path.join(PROJECT, "overlay/FILES.txt"), "r", encoding="utf-8").read()
    for fn in ("IosgramWrappedEngine.java", "IosgramWrappedMusic.java", "IosgramWrappedTopics.java"):
        require_contains(files_manifest, f"TMessagesProj/src/main/java/org/telegram/ui/iosgram/{fn}", "overlay/FILES.txt registration")

    # --- Phase 23: iOS 13.3 Profile V2 (APP_VERSION_CODE=7412) ---
    for fn in (
        "IosgramProfileV2Activity.java",
        "IosgramProfileV2Effects.java",
        "IosgramProfileV2MusicEngine.java",
        "IosgramProfileV2PhotoView.java",
    ):
        txt = read_text(f"TMessagesProj/src/main/java/org/telegram/ui/iosgram/{fn}")
        assert len(txt) > 1000, f"{fn} unexpectedly short"

    for rel in (
        "TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramProfileV2Activity.java",
        "TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramProfileV2Effects.java",
        "TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramProfileV2MusicEngine.java",
        "TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramProfileV2PhotoView.java",
        "TMessagesProj/src/main/res/raw/ios_profile_gift_drop.agsl",
    ):
        require_contains(files_manifest, rel, "overlay/FILES.txt registration")

    require_contains(read_text("TMessagesProj/src/main/java/org/telegram/ui/Components/SharedMediaLayout.java"),
        "fragment instanceof org.telegram.ui.iosgram.IosgramProfileV2Activity", "SharedMediaLayout Profile V2 host wiring")
    require_contains(read_text("TMessagesProj/src/main/java/org/telegram/ui/Gifts/ProfileGiftsContainer.java"),
        "IosgramProfileV2Activity", "ProfileGiftsContainer Profile V2 host wiring")
    require_contains(read_text("gradle.properties"), "APP_VERSION_CODE=7412", "APP_VERSION_CODE=7412 bump")

    print("✓ Phase 18 source & security contract checks passed (Bug #1 + Feature #2 + Phase 23)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
