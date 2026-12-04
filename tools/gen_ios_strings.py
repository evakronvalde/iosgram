#!/usr/bin/env python3
"""Генерирует TMessagesProj/src/main/assets/ios_strings/<lang>.txt из ios_key_map.tsv и скачанных паков."""
import json, os, re, xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REPO = os.environ.get('ANDROID_REPO', os.path.expanduser('~/.cache/repos/android'))
MAP = os.path.join(ROOT, 'research/strings/ios_key_map.tsv')
if not os.path.exists(MAP):
    MAP = os.path.expanduser('~/.cache/ws-offload/zip-extra/research/strings/ios_key_map.tsv')
OUT = os.path.join(REPO, 'TMessagesProj/src/main/assets/ios_strings')
STRINGS_XML = os.path.join(REPO, 'TMessagesProj/src/main/res/values/strings.xml')

LANGS = ['ru','en','uk','be','de','es','it','fr','pt-br','tr','uz','kk','pl','id','nl','ko','ar','fa','ms']

sxml = {}
if os.path.exists(STRINGS_XML):
    for el in ET.parse(STRINGS_XML).getroot().findall('string'):
        name = el.attrib.get('name')
        if name and el.text:
            sxml[name] = el.text

pairs, ios_only = [], []
seen_a, seen_io = set(), set()
for line in open(MAP, encoding='utf-8'):
    line = line.split('#')[0].strip()
    if not line:
        continue
    if line.startswith('@'):
        ik = line[1:].strip()
        if ik not in seen_io:
            ios_only.append(ik)
            seen_io.add(ik)
    elif '\t' in line:
        a, i = [x.strip() for x in line.split('\t')[:2]]
        if a not in seen_a:
            pairs.append((a, i))
            seen_a.add(a)

def conv_fmt(v):
    v = re.sub(r'%(\d+)\$@', r'%\1$s', v)
    v = v.replace('%@', '%s')
    return v

def n_spec(v):
    return len(re.findall(r'%(?:\d+\$)?[sd]', v))

os.makedirs(OUT, exist_ok=True)
andr_en = json.load(open('/tmp/lp_android_en.json', encoding='utf-8'))

for lang in LANGS:
    ip = f'/tmp/lp_ios_{lang}.json'
    ap = f'/tmp/lp_android_{lang}.json'
    if not os.path.exists(ip):
        continue
    ios = json.load(open(ip, encoding='utf-8'))
    andr = json.load(open(ap, encoding='utf-8')) if os.path.exists(ap) else {}
    out_lines = []
    for a, i in pairs:
        v = ios.get(i)
        if not v or '**' in v or '](' in v:
            continue
        v = conv_fmt(v)
        ref = andr.get(a) or sxml.get(a) or andr_en.get(a, '')
        if n_spec(v) != n_spec(ref):
            continue
        if lang == 'en':
            # Emit if iOS differs from EITHER built-in strings.xml OR cloud Android pack
            if v.strip() == sxml.get(a, '').strip() and v.strip() == andr.get(a, '').strip():
                continue
        else:
            if andr.get(a, '').strip() == v.strip():
                continue
        v_esc = v.replace('\\', '\\\\').replace('\n', '\\n').replace('\t', ' ')
        out_lines.append(f'{a}\t{v_esc}')
    for i in ios_only:
        v = ios.get(i)
        if not v or '**' in v or '](' in v:
            continue
        v = conv_fmt(v).replace('\\', '\\\\').replace('\n', '\\n').replace('\t', ' ')
        out_lines.append(f'@{i}\t{v}')
    fn = lang.replace('-', '_') + '.txt'
    open(os.path.join(OUT, fn), 'w', encoding='utf-8').write('\n'.join(out_lines) + '\n')
    print(f'{fn}: {len(out_lines)} strings')
