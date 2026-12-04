#!/usr/bin/env python3
"""#55 (29g): assets/ios_strings/plurals_<lang>.txt — plural forms of the cloud Android pack (Key_one … Key_other)
used by IosStrings.missingFallback when the active language file lacks them. Input: /tmp/lp_android_<lang>.json
(research/strings/langpacks.tar.xz)."""
import glob, json, os, re
REPO = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main')
QS = ('zero', 'one', 'two', 'few', 'many', 'other')
def esc(v):
    return v.replace('\\', '\\\\').replace('\n', '\\n').replace('\t', ' ')
# keys the cloud pack itself lacks (strings.xml-only plurals) — written by hand
MANUAL = {'ru': {
    'IncomingCallsCount_one': '%1$d входящий звонок', 'IncomingCallsCount_few': '%1$d входящих звонка',
    'IncomingCallsCount_many': '%1$d входящих звонков', 'IncomingCallsCount_other': '%1$d входящих звонков',
    'OutgoingCallsCount_one': '%1$d исходящий звонок', 'OutgoingCallsCount_few': '%1$d исходящих звонка',
    'OutgoingCallsCount_many': '%1$d исходящих звонков', 'OutgoingCallsCount_other': '%1$d исходящих звонков',
    'Reactions_one': '%d реакция', 'Reactions_few': '%d реакции', 'Reactions_many': '%d реакций', 'Reactions_other': '%d реакций',
    'AreTyping': 'печатают...',
}}
for path in sorted(glob.glob('/tmp/lp_android_*.json')):
    lang = os.path.basename(path)[len('lp_android_'):-5]
    if lang == 'en':
        continue
    d = json.load(open(path, encoding='utf-8'))
    out = []
    for k, v in sorted(d.items()):
        if not isinstance(v, str) or not v.strip() or '#' not in k:
            continue
        base, q = k.rsplit('#', 1)
        if q not in QS:
            continue
        out.append(f'{base}_{q}\t{esc(v)}')
    for k, v in MANUAL.get(lang, {}).items():
        out.append(f'{k}\t{esc(v)}')
    open(f'{REPO}/assets/ios_strings/plurals_{lang}.txt', 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    print(lang, len(out))
