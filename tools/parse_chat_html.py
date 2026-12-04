#!/usr/bin/env python3
"""Разбор сохранённой (SingleFile, с раскрытыми блоками) страницы чата Arena в JSONL событий.

События: user / text / bash / edit / write / read, в порядке документа.
  bash : {"cmd", "stdout", "stderr"}   (переносы строк в командах UI склеивает пробелами!)
  edit : {"path", "old":[строки], "new":[строки]}  — точные строки диффа old_text/new_text
  write: {"path", "lines":[строки]}  — если содержимое раскрыто
Использование: parse_chat_html.py page.html out.jsonl
"""
import json, re, sys
from lxml import html as LH

src, out = sys.argv[1], sys.argv[2]
raw = open(src, encoding='utf-8').read()
raw = re.sub(r'data:[a-z/+.-]+;base64,[A-Za-z0-9+/=]+', 'DATA', raw)
doc = LH.fromstring(raw)

def txt(e):
    return e.text_content() if e is not None else ''

events = []
msgs = doc.xpath('//div[starts-with(@id,"chat-message-")]')
for m in msgs:
    mid = m.get('id')[len('chat-message-'):]
    is_agent = m.get('data-agent-transcript-message') == 'true'
    if not is_agent:
        events.append({'type': 'user', 'mid': mid, 'text': re.sub(r'\s+', ' ', txt(m)).strip()})
        continue
    pending = None  # last bash event to attach stdout/stderr
    for e in m.iter():
        if not isinstance(e.tag, str):
            continue
        cls = e.get('class') or ''
        t = (e.text or '').strip()
        if e.tag == 'span' and 'uppercase' in cls and t in ('command', 'stdout', 'stderr', 'output', 'result'):
            # header of a box; the content pre is in the next sibling div of the header div
            box = e.getparent().getparent()
            pres = box.xpath('.//pre')
            content = txt(pres[0]) if pres else ''
            if t == 'command':
                c = content[2:] if content.startswith('$ ') else content
                pending = {'type': 'bash', 'mid': mid, 'cmd': c, 'stdout': '', 'stderr': ''}
                events.append(pending)
            elif pending is not None:
                pending[t if t in ('stdout', 'stderr') else 'stdout'] += content
        elif e.tag == 'span' and t in ('Edit', 'Wrote', 'Read', 'Write') and 'text-text-secondary' in cls:
            row = e.getparent()
            btn = row.xpath('.//button[contains(@class,"font-mono")]') or row.xpath('.//button[@title]')
            path = (btn[0].get('title') or txt(btn[0])).strip() if btn else ''
            if not path:
                continue
            nxt = row.getnext()
            if t == 'Edit':
                # one card may group several edits ("×N"): every <pre> is a separate edit_file call
                pres = nxt.xpath('.//pre') if nxt is not None else []
                if not pres:
                    events.append({'type': 'edit', 'mid': mid, 'path': path, 'old': [], 'new': [], 'ctx': [], 'seq': []})
                for pre in pres:
                    ttl = pre.xpath('preceding::span[@title][1]')
                    p2 = ttl[0].get('title').strip() if ttl and ttl[0].get('title') else path
                    ev = {'type': 'edit', 'mid': mid, 'path': p2 or path, 'old': [], 'new': [], 'ctx': [], 'seq': []}
                    # header "+N −M" of this sub-edit (to detect diffs the UI truncated)
                    box = pre.xpath('ancestor::div[contains(@class,"rounded border")][1]')
                    hdr = box[0].xpath('.//span[contains(@class,"text-green-700")]') if box else []
                    hdr2 = box[0].xpath('.//span[contains(@class,"text-red-700")]') if box else []
                    try:
                        ev['plus'] = int(hdr[0].text_content().strip().lstrip('+')) if hdr else None
                        ev['minus'] = int(hdr2[0].text_content().strip().lstrip('−-')) if hdr2 else None
                    except ValueError:
                        ev['plus'] = ev['minus'] = None
                    for line in pre.xpath('./div'):
                        spans = line.xpath('./span')
                        if len(spans) >= 3:
                            mark = txt(spans[1]).strip()
                            body = txt(spans[2])
                            ev['seq'].append(['-' if mark in ('−','-') else ('+' if mark == '+' else ' '), body])
                            if mark == '−' or mark == '-':
                                ev['old'].append(body)
                            elif mark == '+':
                                ev['new'].append(body)
                            else:
                                ev['ctx'].append(body)
                    events.append(ev)
            elif t in ('Wrote', 'Write'):
                ev = {'type': 'write', 'mid': mid, 'path': path, 'lines': None}
                if nxt is not None:
                    pres = nxt.xpath('.//pre')
                    if pres:
                        divs = pres[0].xpath('./div')
                        if divs:
                            ev['lines'] = [txt(d.xpath('./span')[-1]) if d.xpath('./span') else txt(d) for d in divs]
                        else:
                            ev['lines'] = txt(pres[0]).split('\n')
                events.append(ev)
            else:
                events.append({'type': 'read', 'mid': mid, 'path': path})
        elif e.tag == 'div' and 'prose' in cls and 'prose' not in (e.getparent().get('class') or ''):
            s = txt(e).strip()
            if s:
                events.append({'type': 'text', 'mid': mid, 'text': s})

with open(out, 'w', encoding='utf-8') as f:
    for ev in events:
        f.write(json.dumps(ev, ensure_ascii=False) + '\n')
from collections import Counter
print(Counter(ev['type'] for ev in events))
