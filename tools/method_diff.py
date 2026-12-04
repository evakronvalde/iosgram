#!/usr/bin/env python3
"""method_diff.py [subdir...] — per class: declared method/field names in 33e jadx missing from our source (own iOS classes)."""
import os, re, sys
J = os.path.expanduser('~/.cache/jadx33e/sources'); O = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main/java')
DECL = re.compile(r'^\s+(?:(?:public|private|protected|static|final|synchronized|abstract|native)\s+)*[\w<>\[\],.? ]+?\s+(\w+)\s*\(', re.M)
FLD = re.compile(r'^\s+(?:(?:public|private|protected|static|final|volatile|transient)\s+)+[\w<>\[\],.? ]+?\s+(\w+)\s*[=;]', re.M)
subs = sys.argv[1:] or ['org/telegram/ui/iosgram', 'org/telegram/ui/ios']
rows = []
NOISE = re.compile(r'^(?:str|arrayList|hashSet|hashMap|iArr|zArr|jArr|bArr|fArr|strArr|objArr|map|runnable|alertDialog|editText|textView|linearLayout|frameLayout|imageView|bottomSheet|countDownLatch|atomic|file|messageObject|messagesController|messagesStorage|connectionsManager|notificationCenter|recyclerListView|layoutParams|decorView|gradientDrawable|bitmap|avatarDrawable|sharedPreferences|parentActivity|launchActivity|mediaController|fileLoader|document|inputPeer|clientUserId|currentAccount|string|width|height|data|test|end|match|duration|on[A-Z]|run$|compare$|iosgram[A-Z]\w*\d*$|Unsupported|AnonymousClass|alertDialogArr|bottomSheetArr|popupWindowArr|notificationCenterDelegate|actionBarMenuItem|buttonWithCounter|textPaint|paint|spring|capsule\d|scrollView|linearLayoutManager|photoArr|bArr|zIs|zContains|zEnabled|zDark|zMt|iMax|fMin|fMax|iMult|iIntValue|jLast|iMy|messages_messages|forDocument|forPhoto|textViewText|textViewHero|editTextMake|starGift|imageView|savedReport|messageObjectMo|playingMessageObject|resultFinish|lastFragment|simpleName|constructor|readParams|serializeToStream|deserialize|didReceivedNotification|dispatchTouchEvent|size\d|defaultUncaught|lookCapture|didSelectDate|wrappedData|activityFind|bitmapCreate|bitmapDecode|bitmapLoad|arrayListRemove|fileFileFor|matchFind|diagnosticsDiagnose|iCurrent|iInBubble|iArrCurrent|dispatchQueue|pageUnknown|bottomSheetCreate|alertDialogCreate|tagDef|runnable\d)')
for sub in subs:
    for root, _, files in os.walk(os.path.join(J, sub)):
        for f in files:
            if not f.endswith('.java') or '$' in f: continue
            rel = os.path.relpath(os.path.join(root, f), J); op = os.path.join(O, rel)
            js = open(os.path.join(root, f), encoding='utf-8', errors='replace').read()
            if not os.path.exists(op): rows.append((999, rel, ['<MISSING FILE>'])); continue
            os_ = open(op, encoding='utf-8', errors='replace').read()
            names = (set(DECL.findall(js)) | set(FLD.findall(js))) - {'if', 'for', 'while', 'switch', 'catch', 'synchronized', 'return', 'new'}
            names = {n for n in names if not n.startswith(('lambda$', 'access$', '$')) and not re.match(r'^(m|r|z|i|j|f|str|obj)\d*$', n)}
            miss = sorted(n for n in (n for n in names if not re.search(r'\b' + re.escape(n) + r'\b', os_)) if not NOISE.match(n))
            if miss: rows.append((len(miss), rel, miss))
rows.sort(reverse=True)
for n, rel, miss in rows: print(f'{n:4d} {rel}: {" ".join(miss)[:400]}')
print('classes', len(rows), 'total', sum(r[0] for r in rows if r[0] < 999))
