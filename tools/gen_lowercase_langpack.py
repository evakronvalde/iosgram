#!/usr/bin/env python3
"""
Генерирует XML-файлы локализации со строчными буквами и полным набором iOS-строк:
  - telegram-ios-ru-lowercase-first.xml  — Русский (iOS, строчные)
  - telegram-ios-ru-lowercase-all.xml    — русский (iOS, все строчные)
  - telegram-ios-en-lowercase-first.xml  — English (iOS, lowercase)
  - telegram-ios-en-lowercase-all.xml    — english (iOS, all lowercase)

База: живой пакет Telegram Android + все plural-формы (#zero..#other -> _zero.._other)
    + базовые ключи strings.xml (для en, чтобы ни один ключ не откатывался на заглавные из APK)
    + актуальные переопределения Telegram for iOS (assets/ios_strings/{ru,en}.txt).
Метка IosLowercase=first|all говорит порту (IosStrings / LocaleController) опускать также @-ключи и серверные/динамические надписи.
"""
import json, os, re, sys, xml.etree.ElementTree as ET

REPO = os.environ.get('ANDROID_REPO', os.path.expanduser('~/.cache/repos/android'))
IOS_ASSETS = os.path.join(REPO, 'TMessagesProj/src/main/assets/ios_strings')
STRINGS_XML = os.path.join(REPO, 'TMessagesProj/src/main/res/values/strings.xml')

SKIP_KEYS = {
    'LanguageCode', 'PluralCode', 'LanguageName', 'LanguageNameInEnglish', 'IosLowercase',
    'chatDate', 'chatFullDate', 'formatterMonth', 'formatterMonthYear', 'formatterYear',
    'formatterYearMax', 'formatterStats', 'formatterDay12H', 'formatterDay24H', 'formatterWeek',
    'formatterWeekLong', 'formatterScheduleDay', 'formatterScheduleYear', 'formatterBoostExpired',
    'formatDateAtTime', 'AppName', 'AppNameBeta',
}

# Токены, которые нельзя менять: плейсхолдеры (%1$s, %d, un1), HTML-теги (<b>, <a href="…">), markdown (**…**, […](…)), URL
TOKEN_RE = re.compile(
    r'(<[^>]+>|'                          # HTML-тег целиком
    r'https?://\S+|'                      # ссылка
    r'%\d*\$?[-+#0 (]*\d*(?:\.\d+)?[sdfegxoc%]|'  # printf-плейсхолдер
    r'\bun\d+\b|'                         # un1, un2 в сервисных строках
    r'\[[^\]]*\]\([^)]*\))',              # markdown-ссылка (сам URL не трогаем)
    re.IGNORECASE
)

WORD_RE = re.compile(r'[^\W\d_]+', re.UNICODE)


EN_PROPER_NOUNS = {
    'Telegram', 'iOS', 'iOSgram', 'iPhone', 'iPad', 'Mac', 'macOS', 'Apple', 'Watch',
    'AirPlay', 'FaceTime', 'Siri', 'iCloud', 'Android', 'Google', 'Chrome', 'Firefox',
    'Safari', 'YouTube', 'SoundCloud', 'Audius', 'Bandcamp', 'Instagram', 'Twitter', 'WhatsApp', 'TikTok', 'Spotify',
    'Yandex', 'VK', 'Bluetooth', 'Premium', 'TON', 'Fragment', 'BotFather',
    'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday',
    'January', 'February', 'March', 'April', 'May', 'June', 'July', 'August',
    'September', 'October', 'November', 'December',
}


def is_acronym(word: str) -> bool:
    """Аббревиатура: ≥2 букв и все заглавные (Вкл -> нет, PIN/VPN/QR/SMS/GIF/ID/URL/FAQ/AI/HD/ОК -> да)."""
    letters = [ch for ch in word if ch.isalpha()]
    return len(letters) >= 2 and all(ch.isupper() for ch in letters)


def lower_word(word: str, first_only: bool, lang: str = 'ru', is_first_word: bool = False) -> str:
    if is_acronym(word):
        return word
    if first_only:
        if lang == 'en':
            # В английском UI iOS использует Title Case («Chat Wallpaper», «Using Cellular»):
            # опускаем обычные слова целиком, но сохраняем имена собственные (Telegram, Wi-Fi, iPhone, Premium) вне первого слова,
            # а для брендов с внутренней заглавной (iOS, iPhone, YouTube) — всегда.
            if any(ch.isupper() for ch in word[1:]):
                return word
            if not is_first_word and word in EN_PROPER_NOUNS:
                return word
            return word.lower()
        return word[0].lower() + word[1:] if word else word
    return word.lower()


def transform_plain(seg: str, mode: str, state: dict, lang: str = 'ru') -> str:
    """Обрабатывает кусок текста вне тегов/плейсхолдеров. state['done'] — встретили ли уже первое слово."""
    out = []
    pos = 0
    for m in WORD_RE.finditer(seg):
        out.append(seg[pos:m.start()])
        w = m.group(0)
        is_first = not state['done']
        if mode == 'first':
            if lang == 'en':
                # Сохраняем дефисный токен Wi-Fi целиком в режиме first
                if w == 'Wi' and seg[m.end():m.end()+3] == '-Fi':
                    state['done'] = True
                    out.append(w)
                    pos = m.end()
                    continue
                if w == 'Fi' and m.start() >= 3 and seg[m.start()-3:m.start()] == 'Wi-':
                    out.append(w)
                    pos = m.end()
                    continue
                w = lower_word(w, first_only=True, lang='en', is_first_word=is_first)
                state['done'] = True
            else:
                if is_first:
                    w = lower_word(w, first_only=True, lang=lang, is_first_word=True)
                    state['done'] = True
        else:
            w = lower_word(w, first_only=False, lang=lang, is_first_word=is_first)
            state['done'] = True
        out.append(w)
        pos = m.end()
    out.append(seg[pos:])
    return ''.join(out)


def to_lower(s: str, mode: str, lang: str = 'ru') -> str:
    state = {'done': False}
    parts = []
    pos = 0
    for m in TOKEN_RE.finditer(s):
        if m.start() > pos:
            parts.append(transform_plain(s[pos:m.start()], mode, state, lang))
        tok = m.group(0)
        # внутри [текст](url) опускаем видимый текст, URL не трогаем
        if tok.startswith('[') and '](' in tok:
            br = tok.index('](')
            label = transform_plain(tok[1:br], mode, state, lang)
            tok = '[' + label + tok[br:]
        parts.append(tok)
        pos = m.end()
    if pos < len(s):
        parts.append(transform_plain(s[pos:], mode, state, lang))
    return ''.join(parts)


def xml_escape(v: str) -> str:
    v = v.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace('"', '&quot;')
    v = v.replace("'", "\\'").replace('\n', '\\n')
    return v


def load_strings_xml() -> dict[str, str]:
    out = {}
    if not os.path.exists(STRINGS_XML):
        return out
    for el in ET.parse(STRINGS_XML).getroot().findall('string'):
        name = el.attrib.get('name')
        if name and el.text and el.attrib.get('translatable') != 'false':
            # В strings.xml переносы и экранирования могут быть вида \' и \n; нормализуем к реальным символам перед xml_escape
            txt = el.text.replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n')
            out[name] = txt
    return out


def load_txt_kv(path: str, skip_at: bool = True) -> dict[str, str]:
    out = {}
    if not os.path.exists(path):
        return out
    for line in open(path, encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or '\t' not in line:
            continue
        if skip_at and line.startswith('@'):
            continue
        k, v = line.split('\t', 1)
        out[k] = v.replace('\\n', '\n').replace('\\\\', '\\')
    return out


def build_base_for_lang(lang: str) -> dict[str, str]:
    base: dict[str, str] = {}
    if lang == 'en':
        # Для английского берём все ключи встроенного strings.xml как фундамент,
        # чтобы ни один редкий или plural-ключ не откатывался к заглавным строкам из APK.
        base.update(load_strings_xml())

    lp_path = f'/tmp/lp_android_{lang}.json'
    if not os.path.exists(lp_path):
        alt = os.path.expanduser(f'/tmp/old_lp/lp_android_{lang}.json')
        lp_path = alt if os.path.exists(alt) else lp_path
    if os.path.exists(lp_path):
        raw = json.load(open(lp_path, encoding='utf-8'))
        for k, v in raw.items():
            if not v:
                continue
            if '#' in k:
                # Plural: Key#one -> Key_one
                pk, q = k.split('#', 1)
                base[f'{pk}_{q}'] = v
            else:
                base[k] = v

    # Подмешиваем plural-фолбэки (если есть plurals_<lang>.txt)
    base.update(load_txt_kv(os.path.join(IOS_ASSETS, f'plurals_{lang}.txt'), skip_at=True))
    # Поверх — официальные строки Telegram for iOS
    base.update(load_txt_kv(os.path.join(IOS_ASSETS, f'{lang}.txt'), skip_at=True))
    # Подмешиваем строковые ресурсы музыкального движка iOSgram (res/values[-ru]/iosgram_music_strings.xml)
    music_res_dir = 'values-ru' if lang == 'ru' else 'values'
    music_xml = os.path.join(REPO, f'TMessagesProj/src/main/res/{music_res_dir}/iosgram_music_strings.xml')
    if os.path.exists(music_xml):
        for el in ET.parse(music_xml).getroot().findall('string'):
            name = el.attrib.get('name')
            if name and el.text and el.attrib.get('translatable') != 'false':
                base[name] = el.text.replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n')
    return base


PACK_SPECS = [
    ('ru', 'first', 'Русский (iOS, строчные)',       'Russian (iOS, lowercase)'),
    ('ru', 'all',   'русский (iOS, все строчные)',   'Russian (iOS, all lowercase)'),
    ('en', 'first', 'English (iOS, lowercase)',      'English (iOS, lowercase)'),
    ('en', 'all',   'english (iOS, all lowercase)',  'English (iOS, all lowercase)'),
]


def main():
    outdir = sys.argv[1] if len(sys.argv) > 1 else os.path.expanduser('~/tg-ios2android/langpacks')
    os.makedirs(outdir, exist_ok=True)

    bases = {
        'ru': build_base_for_lang('ru'),
        'en': build_base_for_lang('en'),
    }

    for lang, mode, title, title_en in PACK_SPECS:
        base = bases[lang]
        lines = [
            '<?xml version="1.0" encoding="utf-8"?>',
            '<resources>',
            f'    <string name="LanguageName">{title}</string>',
            f'    <string name="LanguageNameInEnglish">{title_en}</string>',
            f'    <string name="LanguageCode">{lang}</string>',
            f'    <string name="PluralCode">{lang}</string>',
            f'    <string name="IosLowercase">{mode}</string>',
        ]
        for k in sorted(base.keys()):
            if k in SKIP_KEYS or not k or not re.match(r'^[A-Za-z0-9_]+$', k):
                continue
            v = base[k]
            if not v:
                continue
            if k not in SKIP_KEYS and not k.startswith('formatter'):
                v = to_lower(v, mode, lang)
            lines.append(f'    <string name="{k}">{xml_escape(v)}</string>')
        lines.append('</resources>')
        path = os.path.join(outdir, f'telegram-ios-{lang}-lowercase-{mode}.xml')
        with open(path, 'w', encoding='utf-8') as f:
            f.write('\n'.join(lines) + '\n')
        print(f'{path}: {len(lines) - 8} strings ({os.path.getsize(path) // 1024} KB)')


if __name__ == '__main__':
    main()
