#!/usr/bin/env python3
"""Manual fixes for jadx-recovered 33e classes that the automatic cleaner cannot do (synthetic classes outside the
decompiled dex, raw generics, jadx 'final' mistakes). Idempotent: each fix applies only if the 'before' text exists."""
import os
D = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main/java/org/telegram/ui/iosgram/')
FIX = [
 ('IosgramFeaturesActivity.java', """                Objects.requireNonNull(baseFragmentIosgramCurrent);
                AndroidUtilities.runOnUIThread(new DialogsActivity$$ExternalSyntheticLambda113(baseFragmentIosgramCurrent), 380L);""", """                if (baseFragmentIosgramCurrent instanceof MainTabsActivity) {
                    AndroidUtilities.runOnUIThread(((MainTabsActivity) baseFragmentIosgramCurrent)::iosgramStartTabsEditing, 380L);
                }"""),
 ('IosgramMusicLibrary.java', "new VideoPlayer$$ExternalSyntheticLambda1(dispatchQueue)", "dispatchQueue::postRunnable"),
 ('IosgramComposerQuickPopup.java', "ImageLoader$7$$ExternalSyntheticApiModelOutline0.m(context.getContentResolver(), galleryEntry.uri, ", "context.getContentResolver().loadThumbnail(galleryEntry.uri, "),
 ('IosgramUpdates.java', "!ImageLoader$7$$ExternalSyntheticApiModelOutline0.m(activity.getPackageManager())", "!activity.getPackageManager().canRequestPackageInstalls()"),
 ('IosgramBrowser.java', "ChatActivity$$ExternalSyntheticApiModelOutline0.m(windowInsets, WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())", "windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())"),
 ('IosgramBrowser.java', "ChatActivity$$ExternalSyntheticApiModelOutline0.m(insetsM)", "insetsM.top"),
 ('IosgramBrowser.java', "Theme$$ExternalSyntheticApiModelOutline0.m$2(insetsM)", "insetsM.bottom"),
 ('IosgramBrowser.java', "Theme$$ExternalSyntheticApiModelOutline0.m$1(insetsM)", "insetsM.right"),
 ('IosgramBrowser.java', "Theme$$ExternalSyntheticApiModelOutline0.m(insetsM)", "insetsM.left"),
]
EXTRA = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'jadx_manual_fixes_extra.py')
if os.path.exists(EXTRA):
    exec(open(EXTRA).read())
miss = 0
for f, a, b in FIX:
    p = D + f if not f.startswith('/') else f
    s = open(p, encoding='utf-8').read()
    if a in s:
        s = s.replace(a, b); open(p, 'w', encoding='utf-8').write(s)
    elif b not in s:
        print('FIX NOT APPLIED', f, a[:80]); miss += 1
print('manual fixes done, missing', miss)
