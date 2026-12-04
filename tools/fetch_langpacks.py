#!/usr/bin/env python3
"""Скачивает последние официальные iOS и Android langpack'и с серверов Telegram (включая plural-формы)."""
import asyncio, json
from telethon import TelegramClient
from telethon.sessions import MemorySession
from telethon.tl.functions.langpack import GetLangPackRequest

LANGS = ['ru','en','uk','be','de','es','it','fr','pt-br','tr','uz','kk','pl','id','nl','ko','ar','fa','ms']

async def main():
    c = TelegramClient(MemorySession(), 4, "014b35b6184100b085b0d0572f9b5103")
    await c.connect()
    for lang in LANGS:
        for pack in ['ios', 'android']:
            try:
                r = await c(GetLangPackRequest(lang_pack=pack, lang_code=lang))
            except Exception as e:
                print(pack, lang, 'ERR', e)
                continue
            d = {}
            for s in r.strings:
                tn = type(s).__name__
                if tn == 'LangPackString':
                    d[s.key] = s.value
                elif tn == 'LangPackStringPluralized':
                    for q in ('zero', 'one', 'two', 'few', 'many', 'other'):
                        val = getattr(s, f'{q}_value', None)
                        if val is not None:
                            d[f'{s.key}#{q}'] = val
            json.dump(d, open(f"/tmp/lp_{pack}_{lang}.json", "w", encoding="utf-8"), ensure_ascii=False)
            print(f"{pack}/{lang}: version={r.version}, entries={len(d)}")
    await c.disconnect()

asyncio.run(main())
