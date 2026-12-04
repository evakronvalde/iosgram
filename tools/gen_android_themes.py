#!/usr/bin/env python3
"""
Generate Android built-in themes from the extracted iOS presentation-theme tokens.

Inputs
  research/ios-theme-tokens/{dayClassic,day,night,nightTinted}.json   (tools/extract_ios_theme.py)
  <android repo>/TMessagesProj/src/main/assets/*.attheme               (Android base values for unmapped keys)
  <android repo>/.../ActionBar/ThemeColors.java                        (Android defaults)

Outputs (into the overlay `files/` tree and research/design-system/)
  assets/ios_dayclassic.attheme, ios_day.attheme, ios_night.attheme, ios_nighttinted.attheme
  java/org/telegram/ui/ios/IosThemeData.java    accent palettes + wallpapers per theme (generated)
  java/org/telegram/ui/ios/IosColorTokens.java  every iOS token for the four themes, addressable by name (generated)
  research/design-system/theme-mapping.md       Android key -> iOS token table (generated)

Theme correspondence (also the server mapping in Theme.getBaseThemeKey):
  Android "Blue"      <- iOS .dayClassic  (TL_baseThemeClassic)  default day theme on both platforms
  Android "Day"       <- iOS .day         (TL_baseThemeDay)
  Android "Night"     <- iOS .night       (TL_baseThemeNight)    default auto-night theme on iOS
  Android "Dark Blue" <- iOS .nightAccent (TL_baseThemeTinted)
"""
import colorsys, json, os, re, sys

ROOT = os.path.expanduser("~/tg-ios2android")
TOK = os.path.join(ROOT, "research/ios-theme-tokens")
REPO = os.path.expanduser(sys.argv[1] if len(sys.argv) > 1 else "~/.cache/repos/android")
_ovl_cand = os.path.join(ROOT, "android-overlay/files/TMessagesProj/src/main")
OVL = _ovl_cand if os.path.isdir(os.path.join(ROOT, "android-overlay")) else os.path.join(REPO, "TMessagesProj/src/main")
ASSETS_SRC = os.path.join(REPO, "TMessagesProj/src/main/assets")
TC = os.path.join(REPO, "TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ThemeColors.java")
THEME_JAVA = os.path.join(REPO, "TMessagesProj/src/main/java/org/telegram/ui/ActionBar/Theme.java")

# ----------------------------------------------------------------------------------------------- colour helpers
def u32(c): return c & 0xFFFFFFFF
def A(c): return (c >> 24) & 255
def R(c): return (c >> 16) & 255
def G(c): return (c >> 8) & 255
def B(c): return c & 255
def argb(a, r, g, b): return (int(a) << 24) | (int(r) << 16) | (int(g) << 8) | int(b)
def with_alpha(c, a): return argb(round(a * 255) if isinstance(a, float) else a, R(c), G(c), B(c))
def mul_alpha(c, f): return argb(round(A(c) * f), R(c), G(c), B(c))

def blend(over, under):
    """Source-over composite, result opaque if `under` is opaque."""
    a = A(over) / 255.0
    ua = A(under) / 255.0
    oa = a + ua * (1 - a)
    if oa == 0: return 0
    ch = lambda o, u: round((o * a + u * ua * (1 - a)) / oa)
    return argb(round(oa * 255), ch(R(over), R(under)), ch(G(over), G(under)), ch(B(over), B(under)))

def overlay_between(bg, target):
    """Translucent black/white overlay that turns opaque `bg` into `target` (Android selectors are overlays,
    iOS highlights are replacement fills)."""
    lb = (R(bg) + G(bg) + B(bg)) / 3.0
    lt = (R(target) + G(target) + B(target)) / 3.0
    if lt < lb:   # darken with black
        a = (lb - lt) / max(lb, 1)
        return with_alpha(0x000000, max(0.0, min(1.0, a)))
    a = (lt - lb) / max(255 - lb, 1)
    return with_alpha(0xFFFFFF, max(0.0, min(1.0, a)))

def _rel_lum(c):
    def ch(v):
        x = v / 255.0
        return x / 12.92 if x <= 0.03928 else ((x + 0.055) / 1.055) ** 2.4
    return 0.2126 * ch(R(c)) + 0.7152 * ch(G(c)) + 0.0722 * ch(B(c))

def _contrast(c1, c2):
    l1, l2 = _rel_lum(c1), _rel_lum(c2)
    if l1 < l2:
        l1, l2 = l2, l1
    return (l1 + 0.05) / (l2 + 0.05)

def ensure_contrast(fg, bg, min_ratio=3.5):
    """Ensure flattened contrast of `fg` over opaque `bg` meets `min_ratio` (UIB-45)."""
    bg_op = bg | 0xFF000000
    flat = blend(fg, bg_op) | 0xFF000000
    if _contrast(flat, bg_op) >= min_ratio:
        return fg
    target_dark = _rel_lum(bg_op) > 0.42
    pole = 0xFF000000 if target_dark else 0xFFFFFFFF
    for step in range(1, 21):
        f = step / 20.0
        cand = argb(255,
                    round(R(flat) + (R(pole) - R(flat)) * f),
                    round(G(flat) + (G(pole) - G(flat)) * f),
                    round(B(flat) + (B(pole) - B(flat)) * f))
        if _contrast(cand, bg_op) >= min_ratio:
            return cand
    return pole

def hsb(c):
    return colorsys.rgb_to_hsv(R(c) / 255.0, G(c) / 255.0, B(c) / 255.0)

def from_hsb(h, s, v, a=255):
    r, g, b = colorsys.hsv_to_rgb(h % 1.0, max(0, min(1, s)), max(0, min(1, v)))
    return argb(a, int(r * 255), int(g * 255), int(b * 255))   # UIKitUtils truncates

def with_multiplied(c, h, s, b):
    hh, ss, bb = hsb(c)
    return from_hsb(hh * h, ss * s, bb * b, A(c))

def lightness(c):  # UIKitUtils: Rec.709 luma
    return 0.2126 * R(c) / 255 + 0.7152 * G(c) / 255 + 0.0722 * B(c) / 255

def parse_hex(v):
    if isinstance(v, list): v = v[0]
    if not isinstance(v, str) or not v.startswith("#"): return None
    return int(v[1:], 16)

def jhex(c): return "0x%08X" % u32(c)

# ----------------------------------------------------------------------------------------------- inputs
def load_tokens(name):
    with open(os.path.join(TOK, name + ".json")) as f:
        return json.load(f)

def load_attheme(path):
    d = {}
    if not os.path.exists(path): return d
    with open(path, encoding="utf-8", errors="ignore") as f:
        for line in f:
            if line.startswith("WPS"): break
            line = line.strip()
            if "=" not in line: continue
            k, v = line.split("=", 1)
            try:
                d[k] = u32(int(v))
            except ValueError:
                try: d[k] = u32(int(v.lstrip("#"), 16))
                except ValueError: pass
    return d

def load_android_keys():
    src = open(THEME_JAVA).read()
    keys = re.findall(r"public static final int key_(\w+) = colorsCount\+\+;", src)
    return keys

def load_defaults():
    src = open(TC).read()
    consts = dict(re.findall(r"(DEFAULT_\w+) = (0x[0-9a-fA-F]+);", src))
    out = {}
    for k, v in re.findall(r"defaultColors\[key_(\w+)\] = ([^;]+);", src):
        v = consts.get(v.strip(), v.strip())
        if v.startswith("0x"):
            out[k] = u32(int(v, 16))
    return out

# ----------------------------------------------------------------------------------------------- theme context
class T:
    def __init__(self, name, tokens, with_wallpaper, wallpaper_avg):
        self.name = name
        self.t = tokens
        self.ww = with_wallpaper
        self.wallpaper_avg = wallpaper_avg
        self.used = set()

    def __call__(self, path, idx=0):
        p = path.replace("{W}", "withWallpaper" if self.ww else "withoutWallpaper")
        if p not in self.t:
            raise KeyError("%s: missing iOS token %s" % (self.name, p))
        self.used.add(p)
        v = self.t[p]
        if isinstance(v, list):
            v = v[idx if idx >= 0 else len(v) + idx]
        c = parse_hex(v)
        if c is None:
            raise KeyError("%s: token %s is not a colour (%r)" % (self.name, p, v))
        return c

    def has(self, path):
        p = path.replace("{W}", "withWallpaper" if self.ww else "withoutWallpaper")
        return p in self.t

    def list(self, path):
        p = path.replace("{W}", "withWallpaper" if self.ww else "withoutWallpaper")
        self.used.add(p)
        v = self.t[p]
        return [parse_hex(x) for x in (v if isinstance(v, list) else [v])]

    # derived tokens (PresentationTheme.swift computed properties)
    @property
    def dark(self): return self.t.get("overallDarkAppearance") in (True, "True", "true")
    def accent(self): return self("list.itemAccentColor")
    def plain_bg(self): return self("list.plainBackgroundColor")
    def opaque(self, c, under=None):
        return blend(c, under if under is not None else self.plain_bg()) | 0xFF000000
    def glass_fg(self):
        p = self("rootController.navigationBar.primaryTextColor")
        return with_alpha(p, 0.8) if lightness(p) > 0.8 else with_alpha(p, 0.57)
    def glass_bg(self):
        o = self("rootController.navigationBar.opaqueBackgroundColor")
        p = self("rootController.navigationBar.primaryTextColor")
        mixed = argb(255, *(round(a * 0.9 + b * 0.1) for a, b in zip((R(o), G(o), B(o)), (R(p), G(p), B(p)))))
        return with_alpha(mixed, 0.85)
    def bubble_in(self):
        c = self("chat.message.incoming.bubble.{W}.fill")
        if A(c) < 255:
            # iOS draws a translucent incoming bubble over the *clean* (pattern-less) wallpaper gradient.
            # Android has no such backdrop: composite over the average wallpaper colour (documented mismatch).
            under = self.wallpaper_avg if self.wallpaper_avg is not None else self.plain_bg()
            c = blend(c, under | 0xFF000000)
        return c

# ----------------------------------------------------------------------------------------------- mapping
# Each entry: android key -> function(T) -> colour.  Grouped like Theme.java.
M = {}
def m(keys, fn, note=""):
    for k in keys.split():
        M[k] = (fn, note)

ACC = lambda t: t.accent()
PRI = lambda t: t("list.itemPrimaryTextColor")
SEC = lambda t: t("list.itemSecondaryTextColor")

# --- window / lists (Settings-style grouped lists use itemBlocks*, plain lists use plain*)
m("windowBackgroundWhite", lambda t: t("list.itemBlocksBackgroundColor"), "grouped cell background; plain lists override per screen via IosColors")
m("windowBackgroundGray graySection", lambda t: t("list.blocksBackgroundColor"))
m("windowBackgroundWhiteBlackText", PRI)
m("windowBackgroundWhiteGrayText windowBackgroundWhiteGrayText2 windowBackgroundWhiteGrayText3 windowBackgroundWhiteGrayText4 windowBackgroundWhiteGrayText6 windowBackgroundWhiteGrayText8", SEC)
m("windowBackgroundWhiteGrayText5", lambda t: t("list.itemDisabledTextColor"))
m("windowBackgroundWhiteGrayText7", lambda t: t("list.itemPlaceholderTextColor"))
m("windowBackgroundWhiteHintText", lambda t: ensure_contrast(t("list.itemPlaceholderTextColor"), t("list.itemBlocksBackgroundColor"), 3.2))
m("windowBackgroundWhiteGrayIcon", lambda t: t("list.freeMonoIconColor"))
m("windowBackgroundWhiteValueText", SEC, "iOS detail values are secondary gray, not accent")
m("windowBackgroundWhiteBlueText windowBackgroundWhiteBlueText2 windowBackgroundWhiteBlueText3 windowBackgroundWhiteBlueText4 windowBackgroundWhiteBlueText5 windowBackgroundWhiteBlueText6 windowBackgroundWhiteBlueText7 windowBackgroundWhiteBlueButton windowBackgroundWhiteBlueIcon windowBackgroundWhiteLinkText windowBackgroundWhiteInputFieldActivated windowBackgroundChecked", ACC)
m("windowBackgroundWhiteLinkSelection", lambda t: mul_alpha(t.accent(), 0.2), "itemSearchHighlightColor")
m("windowBackgroundWhiteBlueHeader", lambda t: t("list.sectionHeaderTextColor"))
m("windowBackgroundWhiteGreenText windowBackgroundWhiteGreenText2", lambda t: t("list.freeTextSuccessColor"))
m("windowBackgroundWhiteInputField divider", lambda t: t("list.itemPlainSeparatorColor"))
m("listSelectorSDK21", lambda t: overlay_between(t("list.itemBlocksBackgroundColor"), t("list.itemHighlightedBackgroundColor")))
m("progressCircle fastScrollActive", ACC)
m("fastScrollInactive", lambda t: t("list.scrollIndicatorColor"))
m("switchTrack switchTrackBlue switch2Track", lambda t: t("list.itemSwitchColors.frameColor"))
m("switchTrackChecked switchTrackBlueChecked switch2TrackChecked", lambda t: t("list.itemSwitchColors.contentColor"))
m("switchTrackBlueThumb switchTrackBlueThumbChecked", lambda t: t("list.itemSwitchColors.handleColor"))
m("checkboxSquareBackground checkbox radioBackgroundChecked", lambda t: t("list.itemCheckColors.fillColor"))
m("checkboxSquareCheck checkboxCheck", lambda t: t("list.itemCheckColors.foregroundColor"))
m("checkboxSquareUnchecked radioBackground", lambda t: t("list.itemCheckColors.strokeColor"))
m("checkboxSquareDisabled checkboxDisabled", lambda t: t("list.itemDisabledTextColor"))
m("text_RedRegular text_RedBold", lambda t: t("list.itemDestructiveColor"))

# --- alerts / sheets (iOS actionSheet + alert tokens)
m("dialogBackground", lambda t: t("actionSheet.opaqueItemBackgroundColor"))
m("dialogBackgroundGray", lambda t: t("list.modalBlocksBackgroundColor"))
m("dialogTextBlack dialogIcon", lambda t: t("actionSheet.primaryTextColor"))
m("dialogTextLink dialogInputFieldActivated dialogCheckboxSquareBackground dialogRoundCheckBox dialogRadioBackgroundChecked dialogLineProgress dialogFloatingButton", lambda t: t("actionSheet.controlAccentColor"))
m("dialogLinkSelection", lambda t: mul_alpha(t("actionSheet.controlAccentColor"), 0.2))
m("dialogTextBlue dialogTextBlue2 dialogTextBlue4 dialogButton", lambda t: t("actionSheet.standardActionTextColor"))
m("dialogTextGray dialogTextGray2 dialogTextGray3 dialogTextGray4 dialogEmptyText dialogEmptyImage", lambda t: t("actionSheet.secondaryTextColor"))
m("dialogTextHint", lambda t: ensure_contrast(t("actionSheet.inputPlaceholderColor"), t("actionSheet.opaqueItemBackgroundColor"), 3.2))
m("dialogInputField", lambda t: t("actionSheet.inputBorderColor"))
m("dialogCheckboxSquareCheck dialogRoundCheckBoxCheck dialogFloatingIcon", lambda t: t("list.itemCheckColors.foregroundColor"))
m("dialogCheckboxSquareUnchecked dialogRadioBackground", lambda t: t("list.itemCheckColors.strokeColor"))
m("dialogCheckboxSquareDisabled", lambda t: t("actionSheet.disabledActionTextColor"))
m("dialogLineProgressBackground", lambda t: mul_alpha(t("actionSheet.controlAccentColor"), 0.2))
m("dialogButtonSelector", lambda t: overlay_between(t("actionSheet.opaqueItemBackgroundColor"), t("actionSheet.opaqueItemHighlightedBackgroundColor")))
m("dialogGrayLine", lambda t: t("actionSheet.opaqueItemSeparatorColor"))
m("dialogSearchBackground", lambda t: t.opaque(t("rootController.navigationSearchBar.inputFillColor"), t("actionSheet.opaqueItemBackgroundColor")))
m("dialogSearchHint", lambda t: ensure_contrast(t("rootController.navigationSearchBar.inputPlaceholderTextColor"), t.opaque(t("rootController.navigationSearchBar.inputFillColor"), t("actionSheet.opaqueItemBackgroundColor")), 3.2))
m("dialogSearchIcon", lambda t: t("rootController.navigationSearchBar.inputIconColor"))
m("dialogSearchText", lambda t: t("rootController.navigationSearchBar.inputTextColor"))
m("dialogSwipeRemove", lambda t: t("list.itemDestructiveColor"))

# --- navigation bar (Android ActionBar).  iOS 13.x bar buttons are glass circles with glassBarButtonForegroundColor.
NAV = "rootController.navigationBar."
m("actionBarDefault actionBarActionModeDefault actionBarDefaultArchived actionBarBrowser", lambda t: t(NAV + "opaqueBackgroundColor"))
m("actionBarDefaultIcon actionBarDefaultArchivedIcon", lambda t: t.opaque(t.glass_fg(), t(NAV + "opaqueBackgroundColor")), "glassBarButtonForegroundColor flattened")
m("actionBarActionModeDefaultIcon", lambda t: t(NAV + "buttonColor"))
m("actionBarDefaultTitle actionBarDefaultArchivedTitle", lambda t: t(NAV + "primaryTextColor"))
m("actionBarDefaultSubtitle", lambda t: t(NAV + "secondaryTextColor"))
m("actionBarDefaultSelector actionBarWhiteSelector actionBarActionModeDefaultSelector actionBarTabSelector actionBarDefaultArchivedSelector", lambda t: with_alpha(t(NAV + "primaryTextColor"), 0.1))
m("actionBarDefaultSearch actionBarDefaultArchivedSearch", lambda t: t("rootController.navigationSearchBar.inputTextColor"))
m("actionBarDefaultSearchPlaceholder", lambda t: ensure_contrast(t("rootController.navigationSearchBar.inputPlaceholderTextColor"), t(NAV + "opaqueBackgroundColor"), 3.2))
m("actionBarDefaultSubmenuBackground", lambda t: t.opaque(t("contextMenu.backgroundColor")), "contextMenu.backgroundColor is a blur tint; flattened over the plain background")
m("actionBarDefaultSubmenuItem actionBarDefaultSubmenuItemIcon", lambda t: t("contextMenu.primaryColor"))
m("actionBarDefaultSubmenuSeparator", lambda t: t.opaque(t("contextMenu.sectionSeparatorColor"), t.opaque(t("contextMenu.backgroundColor"))))
m("actionBarTabActiveText actionBarTabLine", lambda t: t(NAV + "accentTextColor"))
m("actionBarTabUnactiveText", lambda t: t(NAV + "secondaryTextColor"))

# --- glass (Android 13.2 already has glass bars; feed them the iOS tokens)
m("glass_defaultIcon glass_defaultText", lambda t: t.glass_fg())
m("glass_tabSelected", lambda t: t("rootController.tabBar.selectedIconColor"))
m("glass_tabSelectedText", lambda t: t("rootController.tabBar.selectedTextColor"))
m("glass_tabUnselected", lambda t: t.opaque(t("rootController.tabBar.iconColor")))
m("glass_targetMainTabs", lambda t: t.opaque(t("rootController.tabBar.backgroundColor")))
m("glass_targetMainTopPanel", lambda t: t.opaque(t(NAV + "blurredBackgroundColor")))

# --- chat list
CL = "chatList."
m("chats_name chats_nameArchived", lambda t: t(CL + "titleColor"))
m("chats_message chats_message_threeLines chats_messageArchived chats_attachMessage chats_actionMessage", lambda t: t(CL + "messageTextColor"))
m("chats_nameMessage chats_nameMessage_threeLines chats_nameMessageArchived chats_nameMessageArchived_threeLines", lambda t: t(CL + "authorNameColor"))
m("chats_draft", lambda t: t(CL + "messageDraftTextColor"))
m("chats_date chats_date_bold", lambda t: t(CL + "dateTextColor"))
m("chats_unreadCounter chats_tabUnreadActiveBackground", lambda t: t(CL + "unreadBadgeActiveBackgroundColor"))
m("chats_unreadCounterMuted chats_tabUnreadUnactiveBackground", lambda t: t(CL + "unreadBadgeInactiveBackgroundColor"))
m("chats_unreadCounterText chats_mentionIcon", lambda t: t(CL + "unreadBadgeActiveTextColor"))
m("chats_pinnedIcon", lambda t: t(CL + "pinnedBadgeColor"))
m("chats_pinnedOverlay", lambda t: overlay_between(t(CL + "itemBackgroundColor"), t(CL + "pinnedItemBackgroundColor")))
m("chats_tabletSelectedOverlay", lambda t: overlay_between(t(CL + "itemBackgroundColor"), t(CL + "itemSelectedBackgroundColor")))
m("chats_sentCheck chats_sentReadCheck", lambda t: t(CL + "checkmarkColor"))
m("chats_sentClock", lambda t: t(CL + "pendingIndicatorColor"))
m("chats_sentError", lambda t: t(CL + "failedFillColor"))
m("chats_sentErrorIcon", lambda t: t(CL + "failedForegroundColor"))
m("chats_verifiedBackground", lambda t: t(CL + "verifiedIconFillColor"))
m("chats_verifiedCheck", lambda t: t(CL + "verifiedIconForegroundColor"))
m("chats_muteIcon", lambda t: t(CL + "muteIconColor"))
m("chats_secretName", lambda t: t(CL + "secretTitleColor"))
m("chats_secretIcon", lambda t: t(CL + "secretIconColor"))
m("chats_onlineCircle", lambda t: t(CL + "onlineDotColor"))
m("chats_archiveBackground chats_archivePullDownBackgroundActive", lambda t: t(CL + "pinnedArchiveAvatarColor.backgroundColors.bottomColor"))
m("chats_archivePinBackground chats_archivePullDownBackground", lambda t: t(CL + "unpinnedArchiveAvatarColor.backgroundColors.bottomColor"))
m("chats_archiveIcon chats_archiveText", lambda t: t(CL + "pinnedArchiveAvatarColor.foregroundColor"))
m("chats_menuBackground", lambda t: t("list.plainBackgroundColor"))
m("chats_menuItemText", PRI)
m("chats_menuItemIcon", lambda t: t("list.freeMonoIconColor"))
m("chats_actionBackground", ACC)
m("chats_actionPressedBackground", lambda t: with_multiplied(t.accent(), 1.0, 1.0, 0.9))
m("chats_actionIcon", lambda t: t("list.itemCheckColors.foregroundColor"))
m("telegram_color telegram_color_text", ACC)
m("telegram_color_dialogsLogo", lambda t: t(CL + "titleColor"), "iOS large title 'Chats' is primary text")

# --- profile
m("profile_title", PRI)
m("profile_status", SEC)
m("profile_verifiedBackground profile_creatorIcon profile_tabSelectedText profile_tabSelectedLine", ACC)
m("profile_tabText", SEC)
m("profile_actionIcon", ACC)
m("profile_actionBackground", lambda t: t("list.itemBlocksBackgroundColor"))
m("profile_actionPressedBackground", lambda t: t("list.itemHighlightedBackgroundColor"))

# --- chat: bubbles
IN = "chat.message.incoming."
OUT = "chat.message.outgoing."
m("chat_inBubble", lambda t: t.bubble_in())
m("chat_inBubbleSelected", lambda t: blend(t(IN + "bubble.{W}.highlightedFill"), t.bubble_in()) | 0xFF000000)
m("chat_outBubble", lambda t: t(OUT + "bubble.{W}.fill", -1), "bottom stop (Android draws gradient1..3 above it)")
m("chat_outBubbleGradient1", lambda t: (t.list(OUT + "bubble.{W}.fill")[-2] if len(t.list(OUT + "bubble.{W}.fill")) > 1 else 0))
m("chat_outBubbleGradient2", lambda t: (t.list(OUT + "bubble.{W}.fill")[-3] if len(t.list(OUT + "bubble.{W}.fill")) > 2 else 0))
m("chat_outBubbleSelected", lambda t: blend(t(OUT + "bubble.{W}.highlightedFill"), t(OUT + "bubble.{W}.fill", -1) | 0xFF000000) | 0xFF000000)
m("chat_messageTextIn chat_inReplyMessageText chat_inContactNameText", lambda t: t(IN + "primaryTextColor"))
m("chat_messageTextOut chat_outReplyMessageText chat_outContactNameText chat_outAudioTitleText", lambda t: t(OUT + "primaryTextColor"))
m("chat_messageLinkIn", lambda t: t(IN + "linkTextColor"))
m("chat_messageLinkOut", lambda t: t(OUT + "linkTextColor"))
m("chat_linkSelectBackground", lambda t: t(IN + "linkHighlightColor"))
m("chat_outLinkSelectBackground", lambda t: t(OUT + "linkHighlightColor"))
m("chat_textSelectBackground chat_inTextSelectionHighlight", lambda t: t(IN + "textSelectionColor"))
m("chat_outTextSelectionHighlight", lambda t: t(OUT + "textSelectionColor"))
m("chat_TextSelectionCursor", lambda t: t(IN + "textSelectionKnobColor"))
m("chat_outTextSelectionCursor", lambda t: t(OUT + "textSelectionKnobColor"))
m("chat_inTimeText chat_inTimeSelectedText chat_inViews chat_inViewsSelected chat_inSentClock chat_inSentClockSelected chat_inMenu chat_inMenuSelected chat_inReplyMediaMessageText chat_inReplyMediaMessageSelectedText chat_inContactPhoneText chat_inContactPhoneSelectedText chat_inVenueInfoText chat_inVenueInfoSelectedText chat_adminText chat_adminSelectedText", lambda t: t(IN + "secondaryTextColor"))
m("chat_outTimeText chat_outTimeSelectedText chat_outViews chat_outViewsSelected chat_outMenu chat_outMenuSelected chat_outReplyMediaMessageText chat_outReplyMediaMessageSelectedText chat_outContactPhoneText chat_outContactPhoneSelectedText chat_outVenueInfoText chat_outVenueInfoSelectedText chat_outAdminText chat_outAdminSelectedText", lambda t: ensure_contrast(t(OUT + "secondaryTextColor"), t(OUT + "bubble.{W}.fill", -1), 3.6))
m("chat_outSentCheck chat_outSentCheckSelected chat_outSentCheckRead chat_outSentCheckReadSelected", lambda t: t("chat.message.outgoingCheckColor"))
m("chat_outSentClock chat_outSentClockSelected", lambda t: t(OUT + "pendingActivityColor"))
m("chat_inForwardedNameText chat_inViaBotNameText chat_inReplyNameText chat_inReplyLine chat_inPreviewLine chat_inSiteNameText chat_inQuote chat_inInstant chat_inInstantSelected chat_inPreviewInstantText chat_inPsaNameText", lambda t: t(IN + "accentTextColor"))
m("chat_outForwardedNameText chat_outViaBotNameText chat_outReplyNameText chat_outReplyLine chat_outPreviewLine chat_outSiteNameText chat_outQuote chat_outInstant chat_outInstantSelected chat_outPreviewInstantText chat_outPsaNameText", lambda t: t(OUT + "accentTextColor"))
m("chat_inFileNameText chat_inAudioTitleText", lambda t: t(IN + "fileTitleColor"))
m("chat_outFileNameText", lambda t: t(OUT + "fileTitleColor"))
m("chat_inFileInfoText chat_inFileInfoSelectedText", lambda t: t(IN + "fileDescriptionColor"))
m("chat_outFileInfoText chat_outFileInfoSelectedText", lambda t: t(OUT + "fileDescriptionColor"))
m("chat_inAudioDurationText chat_inAudioDurationSelectedText", lambda t: t(IN + "fileDurationColor"))
m("chat_outAudioDurationText chat_outAudioDurationSelectedText", lambda t: t(OUT + "fileDurationColor"))
m("chat_inAudioSeekbarFill chat_inVoiceSeekbarFill chat_inLoader chat_inLoaderSelected chat_inContactBackground", lambda t: t(IN + "mediaActiveControlColor"))
m("chat_outAudioSeekbarFill chat_outVoiceSeekbarFill chat_outLoader chat_outLoaderSelected chat_outContactBackground", lambda t: t(OUT + "mediaActiveControlColor"))
m("chat_inAudioSeekbar chat_inVoiceSeekbar chat_inAudioSeekbarSelected chat_inVoiceSeekbarSelected chat_inAudioCacheSeekbar", lambda t: t(IN + "mediaInactiveControlColor"))
m("chat_outAudioSeekbar chat_outVoiceSeekbar chat_outAudioSeekbarSelected chat_outVoiceSeekbarSelected chat_outAudioCacheSeekbar", lambda t: t(OUT + "mediaInactiveControlColor"))
m("chat_inMediaIcon chat_inMediaIconSelected chat_inAudioProgress chat_inAudioSelectedProgress chat_inFileProgress chat_inFileProgressSelected chat_inContactIcon", lambda t: t(IN + "mediaControlInnerBackgroundColor"))
m("chat_outMediaIcon chat_outMediaIconSelected chat_outAudioProgress chat_outAudioSelectedProgress chat_outFileProgress chat_outFileProgressSelected chat_outContactIcon", lambda t: t(OUT + "mediaControlInnerBackgroundColor"))
m("chat_inFileBackground chat_inFileBackgroundSelected chat_inLocationBackground", lambda t: t(IN + "mediaPlaceholderColor"))
m("chat_outFileBackground chat_outFileBackgroundSelected", lambda t: t(OUT + "mediaPlaceholderColor"))
m("chat_inPollCorrectAnswer", lambda t: t(IN + "polls.barPositive"))
m("chat_inPollWrongAnswer", lambda t: t(IN + "polls.barNegative"))
m("chat_outPollCorrectAnswer", lambda t: t(OUT + "polls.barPositive"))
m("chat_outPollWrongAnswer", lambda t: t(OUT + "polls.barNegative"))
m("chat_inReactionButtonBackground", lambda t: t(IN + "bubble.{W}.reactionActiveBackground"))
m("chat_inReactionButtonText", lambda t: t(IN + "bubble.{W}.reactionInactiveForeground"))
m("chat_inReactionButtonTextSelected", lambda t: (t.bubble_in() if A(t(IN + "bubble.{W}.reactionActiveForeground")) == 0 else t(IN + "bubble.{W}.reactionActiveForeground")), "iOS .clear = knock-out to bubble colour")
m("chat_outReactionButtonBackground", lambda t: t(OUT + "bubble.{W}.reactionActiveBackground"))
m("chat_outReactionButtonText", lambda t: t(OUT + "bubble.{W}.reactionInactiveForeground"))
m("chat_outReactionButtonTextSelected", lambda t: (t(OUT + "bubble.{W}.fill", -1) if A(t(OUT + "bubble.{W}.reactionActiveForeground")) == 0 else t(OUT + "bubble.{W}.reactionActiveForeground")))
m("chat_reactionServiceButtonBackgroundSelected", lambda t: t("chat.message.freeform.{W}.reactionActiveBackground"))
m("chat_mediaTimeBackground", lambda t: t("chat.message.mediaDateAndStatusFillColor"))
m("chat_mediaTimeText chat_mediaViews chat_mediaSentCheck chat_mediaSentClock chat_mediaInfoText", lambda t: t("chat.message.mediaDateAndStatusTextColor"))
m("chat_mediaLoaderPhoto chat_mediaLoaderPhotoSelected", lambda t: t("chat.message.mediaOverlayControlColors.fillColor"))
m("chat_mediaLoaderPhotoIcon chat_mediaLoaderPhotoIconSelected chat_mediaProgress chat_mediaMenu", lambda t: t("chat.message.mediaOverlayControlColors.foregroundColor"))
m("chat_sentError", lambda t: t("chat.message.deliveryFailedColors.fillColor"))
m("chat_sentErrorIcon", lambda t: t("chat.message.deliveryFailedColors.foregroundColor"))
m("chat_serviceText chat_serviceLink chat_serviceIcon chat_stickerNameText chat_stickerReplyNameText chat_stickerReplyMessageText chat_stickerViaBotNameText chat_stickerReplyLine chat_botButtonText", lambda t: t("chat.serviceMessage.components.withDefaultWallpaper.primaryText"))
m("chat_unreadMessagesStartBackground", lambda t: t.opaque(t("chat.serviceMessage.unreadBarFillColor"), t.wallpaper_avg if t.wallpaper_avg else t.plain_bg()))
m("chat_unreadMessagesStartText chat_unreadMessagesStartArrowIcon", lambda t: t("chat.serviceMessage.unreadBarTextColor"))
m("chat_status", lambda t: t(NAV + "accentTextColor"))
m("chat_selectedBackground", lambda t: mul_alpha(t("chat.message.selectionControlColors.fillColor"), 0.2))

# --- chat: input panel / panels
IP = "chat.inputPanel."
m("chat_messagePanelBackground chat_topPanelBackground chat_goDownButton", lambda t: t.opaque(t(IP + "panelBackgroundColor"), t.wallpaper_avg if t.wallpaper_avg else t.plain_bg()), "blur tint flattened")
m("chat_messagePanelText chat_searchPanelText", lambda t: t(IP + "inputTextColor"))
m("chat_messagePanelHint", lambda t: t(IP + "inputPlaceholderColor"))
m("chat_messagePanelIcons chat_replyPanelClose chat_messagePanelVoiceDelete chat_topPanelClose chat_messagePanelCancelInlineBot", lambda t: t(IP + "panelControlColor"))
m("chat_messagePanelSend chat_replyPanelIcons chat_replyPanelName chat_recordVoiceCancel chat_topPanelTitle chat_topPanelLine chat_searchPanelIcons chat_fieldOverlayText chat_botSwitchToInlineText chat_attachActiveTab chat_attachCheckBoxBackground chat_editMediaButton chat_addContact chat_inlineResultIcon", lambda t: t(IP + "panelControlAccentColor"))
m("chat_messagePanelCursor", ACC)
m("chat_topPanelMessage", lambda t: t(IP + "secondaryTextColor"))
m("chat_replyPanelLine", lambda t: t(IP + "panelSeparatorColor"))
m("chat_messagePanelVoiceBackground chat_recordedVoiceBackground", lambda t: t(IP + "mediaRecordingControl.buttonColor"))
m("chat_messagePanelVoicePressed chat_messagePanelVoiceDuration chat_recordedVoicePlayPause", lambda t: t(IP + "mediaRecordingControl.activeIconColor"))
m("chat_recordedVoiceDot", lambda t: t(IP + "mediaRecordingDotColor"))
m("chat_recordTime", lambda t: t(IP + "primaryTextColor"))
m("chat_attachUnactiveTab", lambda t: t.opaque(t("rootController.tabBar.iconColor")))
m("chat_goDownButtonCounterBackground", lambda t: t("chat.historyNavigation.badgeBackgroundColor"))
m("chat_goDownButtonCounter", lambda t: t("chat.historyNavigation.badgeTextColor"))

# --- emoji / stickers panel
MP = "chat.inputMediaPanel."
m("chat_emojiPanelBackground", lambda t: t.opaque(t(MP + "stickersBackgroundColor")), "translucent in night (blur)")
m("chat_emojiPanelIcon chat_emojiPanelBackspace chat_emojiBottomPanelIcon stickers_menu", lambda t: t(MP + "panelIconColor"))
m("chat_emojiPanelIconSelected", lambda t: t(MP + "panelHighlightedIconColor"))
m("chat_emojiPanelStickerPackSelector", lambda t: t(MP + "panelHighlightedIconBackgroundColor"))
m("chat_emojiPanelShadowLine", lambda t: t(MP + "panelSeparatorColor"))
m("chat_emojiPanelEmptyText chat_emojiPanelStickerSetName chat_emojiPanelTrendingDescription chat_emojiPanelStickerSetNameIcon", lambda t: t(MP + "stickersSectionTextColor"))
m("chat_emojiPanelTrendingTitle", PRI)
m("chat_emojiSearchBackground", lambda t: t(MP + "stickersSearchBackgroundColor"))
m("chat_emojiSearchIcon", lambda t: t(MP + "stickersSearchControlColor"))
m("chat_emojiPanelStickerPackSelectorLine chat_emojiPanelNewTrending chat_emojiPanelStickerSetNameHighlight featuredStickers_addButton featuredStickers_addedIcon featuredStickers_unread", ACC)
m("chat_botKeyboardButtonText", lambda t: t("chat.inputButtonPanel.buttonTextColor"))
m("chat_botKeyboardButtonBackground", lambda t: t("chat.inputButtonPanel.buttonFillColor"))
m("chat_botKeyboardButtonBackgroundPressed", lambda t: t("chat.inputButtonPanel.buttonHighlightedFillColor"))

# --- misc
m("picker_enabledButton picker_badge player_progress player_buttonActive inappPlayerPlayPause sharedMedia_startStopLoadIcon contextProgressOuter1 iv_ab_progress undo_cancelColor", ACC)
m("player_background inappPlayerBackground", lambda t: t(NAV + "opaqueBackgroundColor"))
m("player_actionBarTitle inappPlayerPerformer player_button", PRI)
m("player_time player_actionBarSubtitle inappPlayerTitle inappPlayerClose", SEC)
m("returnToCallBackground", lambda t: t("list.itemDisclosureActions.constructive.fillColor"))
m("iv_background", lambda t: t("list.plainBackgroundColor"))
m("iv_backgroundGray", lambda t: t("list.blocksBackgroundColor"))
m("iv_navigationBackground", lambda t: t(NAV + "opaqueBackgroundColor"))
m("iv_ab_back location_sendLocationBackground", ACC)
m("location_sendLiveLocationBackground", lambda t: t("list.itemDisclosureActions.constructive.fillColor"))
m("statisticChartBackZoomColor", ACC)
# 32d IOS-P2.1: secondary screens (Polls, Location, Admin/Groups, IV, Statistics, Passport, Stickers, Code, Calls)
m("pollCreateIcons files_folderIcon location_actionActiveIcon location_liveLocationProgress dialog_liveLocationProgress "
  "passport_authorizeBackground contacts_inviteBackground topics_unreadCounter profile_verifiedCheck chat_tagAdmin chat_tagCreator "
  "groupcreate_cursor share_linkText botKeyboard_button_primary wallet_inputCurrency", ACC)
m("topics_unreadCounterMuted", lambda t: t("chatList.unreadBadgeInactiveBackgroundColor"))
m("passport_authorizeBackgroundSelected featuredStickers_addButtonPressed", lambda t: with_multiplied(t("list.itemAccentColor"), 1.0, 1.0, 0.86))
m("passport_authorizeText featuredStickers_buttonText picker_badgeText location_sendLocationIcon location_sendLocationText "
  "location_sendLiveLocationIcon location_sendLiveLocationText contacts_inviteText files_iconText returnToCallText", lambda t: t("list.itemCheckColors.foregroundColor"))
m("featuredStickers_removeButtonText fill_RedNormal botKeyboard_button_danger calls_callReceivedRedIcon", lambda t: t("list.itemDestructiveColor"))
m("fill_RedDark", lambda t: with_multiplied(t("list.itemDestructiveColor"), 1.0, 1.0, 0.82))
m("calls_callReceivedGreenIcon botKeyboard_button_success", lambda t: t("list.itemDisclosureActions.constructive.fillColor"))
m("location_actionIcon player_actionBarItems share_icon", PRI)
m("location_actionBackground table_background groupcreate_spanBackground share_linkBackground files_folderIconBackground", lambda t: t("list.itemBlocksBackgroundColor"))
m("location_actionPressedBackground", lambda t: t("list.itemHighlightedBackgroundColor"))
m("table_border chat_inTableBorder chat_outTableBorder chat_inDivider chat_outDivider", lambda t: t("list.itemBlocksSeparatorColor"))
m("groupcreate_hintText groupcreate_sectionText graySectionText emptyListPlaceholder statisticChartSignature statisticChartSignatureAlpha picker_disabledButton", SEC)
m("groupcreate_spanText", PRI)
m("groupcreate_spanDelete", SEC)
m("sheet_scrollUp sheet_other statisticChartHintLine statisticChartLineEmpty player_progressBackground", lambda t: mul_alpha(t("list.itemSecondaryTextColor"), 0.32))
m("player_progressCachedBackground", lambda t: mul_alpha(t("list.itemAccentColor"), 0.24))
m("statisticChartActiveLine", lambda t: mul_alpha(t("list.itemPrimaryTextColor"), 0.5))
m("statisticChartChevronColor", SEC)
m("undo_background", lambda t: argb(232, 28, 28, 30) if lightness(t.plain_bg()) > 0.5 else argb(235, 44, 44, 46))
m("undo_infoColor", lambda t: 0xFFFFFFFF)
m("color_blue statisticChartLine_blue", lambda t: 0xFF007AFF if lightness(t.plain_bg()) > 0.5 else 0xFF0A84FF)
m("color_lightblue statisticChartLine_lightblue", lambda t: 0xFF5AC8FA if lightness(t.plain_bg()) > 0.5 else 0xFF64D2FF)
m("color_green statisticChartLine_green", lambda t: 0xFF34C759 if lightness(t.plain_bg()) > 0.5 else 0xFF30D158)
m("color_lightgreen statisticChartLine_lightgreen", lambda t: 0xFF63DA38)
m("color_red statisticChartLine_red", lambda t: 0xFFFF3B30 if lightness(t.plain_bg()) > 0.5 else 0xFFFF453A)
m("color_orange statisticChartLine_orange", lambda t: 0xFFFF9500 if lightness(t.plain_bg()) > 0.5 else 0xFFFF9F0A)
m("color_yellow statisticChartLine_golden", lambda t: 0xFFFFCC00 if lightness(t.plain_bg()) > 0.5 else 0xFFFFD60A)
m("color_purple statisticChartLine_purple", lambda t: 0xFFAF52DE if lightness(t.plain_bg()) > 0.5 else 0xFFBF5AF2)
m("statisticChartLine_indigo", lambda t: 0xFF5856D6 if lightness(t.plain_bg()) > 0.5 else 0xFF5E5CE6)
m("color_cyan statisticChartLine_cyan", lambda t: 0xFF32ADE6 if lightness(t.plain_bg()) > 0.5 else 0xFF5AC8FA)
m("code_keyword", lambda t: 0xFFAD3DA4 if lightness(t.plain_bg()) > 0.5 else 0xFFFF7AB2)
m("code_function", lambda t: 0xFF326D74 if lightness(t.plain_bg()) > 0.5 else 0xFF6BDFFF)
m("code_string", lambda t: 0xFFD12F1B if lightness(t.plain_bg()) > 0.5 else 0xFFFF8170)
m("code_number code_constant", lambda t: 0xFF272AD8 if lightness(t.plain_bg()) > 0.5 else 0xFFD9C97C)
m("code_comment", lambda t: 0xFF707F8C if lightness(t.plain_bg()) > 0.5 else 0xFF7F8C98)
m("code_operator", PRI)
m("chat_inCodeBackground chat_inTableBackground chat_inArticleCodeBackground", lambda t: mul_alpha(t("list.itemAccentColor"), 0.10))
m("chat_outCodeBackground chat_outTableBackground chat_outArticleCodeBackground", lambda t: mul_alpha(t(OUT + "primaryTextColor"), 0.10))
m("chat_inBubbleShadow chat_outBubbleShadow", lambda t: t(IN + "bubble.{W}.stroke") if A(t(IN + "bubble.{W}.stroke")) else 0x00000000, "iOS draws a hairline stroke instead of a shadow")

# Keys the accent engine (ThemeAccent.fillAccentColors) recomputes; for the default iOS accent they are restored
# from the theme file so the iOS values survive (see IosThemes.LOCKED_KEYS / Theme.java patch).
LOCKED = ["chat_linkSelectBackground", "chat_outLinkSelectBackground", "chat_inTextSelectionHighlight",
          "chat_outTextSelectionHighlight", "chat_outTextSelectionCursor", "actionBarDefaultSubmenuSeparator",
          "chat_inBubbleSelected", "chat_outBubbleSelected"]

# ----------------------------------------------------------------------------------------------- accents / wallpapers
DEFAULT_SLUG = "fqv01SQemVIBAAAApND8LDRUhRU"
VARIANT_SLUG = {1: "RlZs2PJkSFADAAAAElGaGwgJBgU", 2: "9LW_RcoOSVACAAAAFTk3DTyXN-M", 3: "CJNyxPMgSVAEAAAAvW9sMwc51cw",
                4: "BQqgrGnjSFABAAAA8mQDBXQcARE", 5: "MIo6r0qGSFAFAAAAtL8TsDzNX60", 6: "9iklpvIPQVABAAAAORQXKur_Eyc",
                7: "H6rz6geXUFIMAAAAuUs7m6cXbcc", 8: "kO4jyq55SFABAAAA0WEpcLfahXk", 9: "mP3FG_iwSFAFAAAA2AklJO978pA",
                10: "Ujx2TFcJSVACAAAARJ4vLa50MkM", 11: "RepJ5uE_SVABAAAAr4d0YhgB850"}
BASE = [("blue", 0x0088ff), ("cyan", 0x00c2ed), ("green", 0x29b327), ("pink", 0xeb6ca4), ("orange", 0xf08200),
        ("purple", 0x9472ee), ("red", 0xd33213), ("yellow", 0xedb400), ("gray", 0x6d839e)]
DAY_GRADIENT = [0xdbddbb, 0x6ba587, 0xd5d88d, 0x88b884]           # defaultBuiltinWallpaperGradientColors
DARK_GRADIENT = [0x598bf6, 0x7a5eef, 0xd67cff, 0xf38b58]          # defaultDarkWallpaperGradientColors (-34)
TINTED_GRADIENT = [0x1b2836, 0x121a22, 0x1b2836, 0x121a22]        # makeDefaultDarkTintedPresentationTheme
DARK_COLOR_WALLPAPER = {  # DefaultDarkPresentationTheme.swift PresentationThemeBaseColor.colorWallpaper
    "cyan": (5, -30, [0xa4dbff, 0x009fdd, 0x527bdd]), "green": (3, -20, [0x7fa381, 0xfff5c5, 0x336f55, 0xfbe37d]),
    "pink": (9, -35, [0xe4b2ea, 0x8376c2, 0xeab9d9, 0xb493e6]), "orange": (2, -40, [0xfec496, 0xdd6cb9, 0x962fbf, 0x4f5bd5]),
    "purple": (6, -30, [0x8adbf2, 0x888dec, 0xe39fea, 0x679ced]), "red": (4, -35, [0xe4b2ea, 0x8376c2, 0xeab9d9, 0xb493e6]),
    "yellow": (1, -30, [0xeaa36e, 0xf0e486, 0xf29ebf, 0xe8c06e])}
TINTED_COLOR_WALLPAPER = {}  # filled from DefaultDarkTintedPresentationTheme.swift below when available

def parse_tinted_wallpapers():
    p = os.path.expanduser("~/.cache/repos/ios/submodules/TelegramPresentationData/Sources/DefaultDarkTintedPresentationTheme.swift")
    if not os.path.exists(p): return
    src = open(p).read()
    blk = src[src.find("var colorWallpaper"):]
    blk = blk[:blk.find("public func")]
    for name, var, inten, cols in re.findall(r"case \.(\w+):\s*return \(\.variant(\d+), (-?\d+), \[([^\]]*)\]\)", blk):
        TINTED_COLOR_WALLPAPER[name] = (int(var), int(inten), [int(x, 16) for x in re.findall(r"0x([0-9a-fA-F]+)", cols)])

def avg(cols):
    n = len(cols)
    return argb(255, sum(R(c) for c in cols) // n, sum(G(c) for c in cols) // n, sum(B(c) for c in cols) // n)

def accents_for(theme):
    """Returns list of dicts: id, accent, my, myG1, myG2, bg, g1, g2, g3, slug, rot, intensity."""
    out = []
    for i, (name, base) in enumerate(BASE):
        acc = base
        e = dict(name=name, accent=0xFF000000 | acc, my=0, myG1=0, myG2=0, bg=0, g1=0, g2=0, g3=0, slug="", rot=0, intensity=0)
        if theme == "dayClassic":
            e["id"] = 99 if name == "blue" else i - 1      # Blue keeps id 99 as its home accent (Theme.isHome)
            if name != "blue":
                # customizeDefaultDayTheme (dayClassic, accent set): bubble = HSB(h, 0.14, 0.79 + b*0.21),
                # suggestedWallpaper = plain gradient of defaultBuiltinWallpaperGradientColors (no pattern)
                h, s, b = hsb(acc)
                e["my"] = from_hsb(h, 0.14 if (s > 0 and b > 0) else 0.0, 0.79 + b * 0.21)
                e["bg"], e["g1"], e["g2"], e["g3"] = [0xFF000000 | c for c in DAY_GRADIENT]
            # id 99 (no accent on iOS): default builtin pattern = Android bundled "d" background (0x100000000 marker)
        elif theme == "day":
            e["id"] = i
            if name != "blue":   # default accent: gradient [57b2e0, 0088ff] comes from the theme file itself
                top = with_multiplied(0xFF000000 | acc, 0.966, 0.61, 0.98)
                e["my"], e["myG1"] = 0xFF000000 | acc, top
            e["bg"] = 0xFFFFFFFF                            # iOS .day wallpaper = .color(0xffffff)
        elif theme == "night":
            e["id"] = i
            if name == "blue":
                acc = 0x3e88f7                              # PresentationThemeAccentColor.colorFor(.night)
                e["accent"] = 0xFF000000 | acc
                # bubbles [a256bf, 9047ff, 0771ff] come from ios_night.attheme (chat_outBubble*), so the accent
                # engine leaves the default accent untouched
            else:
                top = with_multiplied(0xFF000000 | acc, 0.966, 0.61, 0.98)
                e["my"], e["myG1"] = 0xFF000000 | acc, top
            var, inten, cols = (None, -34, DARK_GRADIENT)
            if name in DARK_COLOR_WALLPAPER:
                var, inten, cols = DARK_COLOR_WALLPAPER[name]
            e["slug"] = VARIANT_SLUG[var] if var else DEFAULT_SLUG
            e["intensity"] = inten
            cols = (cols + [0, 0, 0, 0])[:4]
            e["bg"], e["g1"], e["g2"], e["g3"] = [(0xFF000000 | c) if c else 0 for c in cols]
        elif theme == "nightTinted":
            e["id"] = i
            if name == "blue":
                acc = 0x2ea6ff
                e["accent"] = 0xFF000000 | acc
            if name in TINTED_COLOR_WALLPAPER:
                var, inten, cols = TINTED_COLOR_WALLPAPER[name]
                e["slug"] = VARIANT_SLUG[var]
            else:
                inten, cols = 50, TINTED_GRADIENT
                e["slug"] = DEFAULT_SLUG
            e["intensity"] = inten
            cols = (cols + [0, 0, 0, 0])[:4]
            e["bg"], e["g1"], e["g2"], e["g3"] = [(0xFF000000 | c) if c else 0 for c in cols]
        out.append(e)
    return out

# ----------------------------------------------------------------------------------------------- main
THEMES = [
    # ios name,     android name, base attheme,        out attheme,              withWallpaper, wallpaper avg
    ("dayClassic", "Blue",       "bluebubbles.attheme", "ios_dayclassic.attheme", True,  avg(DAY_GRADIENT)),
    ("day",        "Day",        "day.attheme",         "ios_day.attheme",        False, None),
    ("night",      "Night",      "night.attheme",       "ios_night.attheme",      True,  None),
    ("nightTinted", "Dark Blue", "darkblue.attheme",    "ios_nighttinted.attheme", True, avg(TINTED_GRADIENT)),
]

def main():
    parse_tinted_wallpapers()
    keys = load_android_keys()
    defaults = load_defaults()
    keyset = set(keys)
    bad = [k for k in M if k not in keyset]
    if bad:
        print("WARNING: mapping references unknown Android keys:", bad)
        for k in bad: M.pop(k)
    os.makedirs(os.path.join(OVL, "assets"), exist_ok=True)
    tables = {}
    token_sets = {}
    for ios, andr, base_file, out_file, ww, wavg in THEMES:
        tokens = load_tokens(ios)
        token_sets[ios] = tokens
        if ios == "night":
            # night wallpaper is a dark-inverted pattern: mostly black with the gradient showing through (-34)
            wavg = blend(with_alpha(avg(DARK_GRADIENT), 0.10), 0xFF000000)
        t = T(ios, tokens, ww, wavg)
        base = load_attheme(os.path.join(ASSETS_SRC, base_file))
        values = dict(defaults)
        if ios in ("night", "nightTinted"):
            values.update(load_attheme(os.path.join(ASSETS_SRC, "night.attheme")))
        values.update(base)
        mapped = {}
        for k, (fn, note) in M.items():
            try:
                v = fn(t)
            except KeyError as e:
                print("  skip", k, e)
                continue
            mapped[k] = u32(v)
        values.update(mapped)
        # Android-only flags carried over from the base file (wallpaperFileOffset etc.) are already in `values`.
        with open(os.path.join(OVL, "assets", out_file), "w") as f:
            for k in sorted(values):
                v = values[k]
                if k.startswith("chat_outBubbleGradient") and v == 0:
                    continue
                if k not in keyset and k not in ("wallpaperFileOffset",) and not k.startswith("chat_wallpaper"):
                    continue
                sv = v - (1 << 32) if v & 0x80000000 else v
                f.write("%s=%d\n" % (k, sv))
        tables[ios] = (andr, base, mapped, t)
        print("%-12s -> %-24s mapped %d keys, base %d, total %d, iOS tokens used %d" % (ios, out_file, len(mapped), len(base), len(values), len(t.used)))

    write_theme_data(token_sets)
    write_tokens_java(token_sets)
    write_mapping_doc(tables, defaults, keys)

def java_ident(path):
    s = re.sub(r"[^A-Za-z0-9]+", "_", path)
    return s

def write_tokens_java(token_sets):
    names = ["dayClassic", "day", "night", "nightTinted"]
    allkeys = []
    for k in sorted(token_sets["dayClassic"]):
        if all(parse_hex(token_sets[n].get(k)) is not None for n in names):
            allkeys.append(k)
    lines = []
    lines.append("package org.telegram.ui.ios;\n")
    lines.append("// GENERATED by tools/gen_android_themes.py from research/ios-theme-tokens/*.json — do not edit by hand.")
    lines.append("// Every colour token of the iOS PresentationTheme (Telegram-iOS 13.2 sources) for the four builtin themes.")
    lines.append("// Lists (gradients) expose their first stop; full stops for outgoing bubbles live in IosThemeData.")
    lines.append("public final class IosColorTokens {\n")
    lines.append("    private IosColorTokens() {}\n")
    lines.append("    public static final int THEME_DAY_CLASSIC = 0, THEME_DAY = 1, THEME_NIGHT = 2, THEME_NIGHT_TINTED = 3;\n")
    for i, k in enumerate(allkeys):
        lines.append("    public static final int %s = %d;" % (java_ident(k), i))
    lines.append("\n    public static final int COUNT = %d;\n" % len(allkeys))
    for n, cname in zip(names, ["DAY_CLASSIC", "DAY", "NIGHT", "NIGHT_TINTED"]):
        vals = [jhex(parse_hex(token_sets[n][k])) for k in allkeys]
        lines.append("    static final int[] %s = {" % cname)
        for j in range(0, len(vals), 8):
            lines.append("        " + ", ".join(vals[j:j + 8]) + ",")
        lines.append("    };\n")
    lines.append("    static final int[][] ALL = {DAY_CLASSIC, DAY, NIGHT, NIGHT_TINTED};")
    lines.append("}")
    p = os.path.join(OVL, "java/org/telegram/ui/ios/IosColorTokens.java")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as f: f.write("\n".join(lines) + "\n")
    print("IosColorTokens.java: %d tokens" % len(allkeys))

def write_theme_data(token_sets):
    L = ["package org.telegram.ui.ios;\n",
         "// GENERATED by tools/gen_android_themes.py — accent palettes and wallpapers of the iOS builtin themes.",
         "// Sources: TelegramUIPreferences PresentationThemeBaseColor.color, PresentationThemeAccentColor.colorFor,",
         "// DefaultDay/Dark/DarkTintedPresentationTheme.swift (customize*, colorWallpaper), BuiltinWallpaperData slugs.",
         "final class IosThemeData {\n",
         "    private IosThemeData() {}\n",
         "    static final class Palette {",
         "        final String asset; final int baseAccent; final int previewBg, previewIn, previewOut;",
         "        final int[] accent, my, myG1, myG2, bg, g1, g2, g3, ids, rot, intensity; final String[] slug;",
         "        Palette(String asset, int baseAccent, int previewBg, int previewIn, int previewOut, int[] accent, int[] my, int[] myG1, int[] myG2,",
         "                int[] bg, int[] g1, int[] g2, int[] g3, int[] ids, String[] slug, int[] rot, int[] intensity) {",
         "            this.asset = asset; this.baseAccent = baseAccent; this.previewBg = previewBg; this.previewIn = previewIn; this.previewOut = previewOut;",
         "            this.accent = accent; this.my = my; this.myG1 = myG1; this.myG2 = myG2; this.bg = bg; this.g1 = g1; this.g2 = g2; this.g3 = g3;",
         "            this.ids = ids; this.slug = slug; this.rot = rot; this.intensity = intensity;",
         "        }",
         "    }\n"]
    for ios, andr, base_file, out_file, ww, wavg in THEMES:
        acc = accents_for(ios)
        tk = token_sets[ios]
        t = T(ios, tk, ww, wavg)
        base_accent = acc[0]["accent"]
        prev_bg = (acc[0]["bg"] or 0xFF000000 | DAY_GRADIENT[0]) if ios != "dayClassic" else 0xFF000000 | avg(DAY_GRADIENT)
        prev_in = t.bubble_in() | 0xFF000000
        prev_out = t(OUT + "bubble.{W}.fill", -1) | 0xFF000000
        arr = lambda f: "new int[]{" + ", ".join(jhex(e[f]) if f not in ("ids", "rot", "intensity") else str(e[f]) for e in acc) + "}"
        ids = "new int[]{" + ", ".join(str(e["id"]) for e in acc) + "}"
        rot = "new int[]{" + ", ".join(str(e["rot"]) for e in acc) + "}"
        inten = "new int[]{" + ", ".join(str(e["intensity"]) for e in acc) + "}"
        slugs = "new String[]{" + ", ".join('"%s"' % e["slug"] for e in acc) + "}"
        const = {"dayClassic": "DAY_CLASSIC", "day": "DAY", "night": "NIGHT", "nightTinted": "NIGHT_TINTED"}[ios]
        L.append("    // %s -> Android \"%s\"  (accents: %s)" % (ios, andr, ", ".join(e["name"] for e in acc)))
        L.append("    static final Palette %s = new Palette(\"%s\", %s, %s, %s, %s," % (const, out_file, jhex(base_accent), jhex(prev_bg), jhex(prev_in), jhex(prev_out)))
        L.append("            %s," % arr("accent"))
        L.append("            %s, %s, %s," % (arr("my"), arr("myG1"), arr("myG2")))
        L.append("            %s, %s, %s, %s," % (arr("bg"), arr("g1"), arr("g2"), arr("g3")))
        L.append("            %s, %s, %s, %s);\n" % (ids, slugs, rot, inten))
    L.append("    static final String[] LOCKED_KEYS = {" + ", ".join('"%s"' % k for k in LOCKED) + "};")
    L.append("}")
    p = os.path.join(OVL, "java/org/telegram/ui/ios/IosThemeData.java")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as f: f.write("\n".join(L) + "\n")
    print("IosThemeData.java written")

def write_mapping_doc(tables, defaults, keys):
    p = os.path.join(ROOT, "research/design-system/theme-mapping.md")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    rows = []
    for k in keys:
        if k not in M: continue
        fn, note = M[k]
        vals = []
        for ios in ("dayClassic", "night"):
            andr, base, mapped, t = tables[ios]
            vals.append("`#%08X`" % mapped[k] if k in mapped else "—")
        import inspect
        src = inspect.getsource(fn).strip()
        mt = re.findall(r'"([A-Za-z.{}]+)"', src)
        expr = ", ".join(x for x in mt if "." in x or x[0].islower()) or src[src.find("lambda"):][:60]
        if "NAV +" in src: expr = "rootController.navigationBar." + expr
        if "CL +" in src: expr = "chatList." + expr
        if "IN +" in src: expr = "chat.message.incoming." + expr
        if "OUT +" in src: expr = "chat.message.outgoing." + expr
        if "IP +" in src: expr = "chat.inputPanel." + expr
        if "MP +" in src: expr = "chat.inputMediaPanel." + expr
        if fn is ACC: expr = "list.itemAccentColor"
        if fn is PRI: expr = "list.itemPrimaryTextColor"
        if fn is SEC: expr = "list.itemSecondaryTextColor"
        rows.append("| `%s` | %s | %s | %s | %s |" % (k, expr.replace("|", "\\|"), vals[0], vals[1], note))
    unm = [k for k in keys if k not in M]
    with open(p, "w") as f:
        f.write("# Android theme keys ← iOS presentation-theme tokens\n\n")
        f.write("Generated by `tools/gen_android_themes.py` (do not edit). Values shown for iOS **dayClassic** (Android \"Blue\", default day) "
                "and iOS **night** (Android \"Night\", default auto-night). `{W}` = `withWallpaper` for themes that have a wallpaper "
                "(dayClassic, night, nightTinted) and `withoutWallpaper` for iOS .day (white colour wallpaper).\n\n")
        f.write("Mapped: **%d** of %d Android keys. Unmapped keys keep the values of the Android base theme file "
                "(bluebubbles / day / night / darkblue .attheme) or ThemeColors defaults — they belong to screens that are "
                "re-skinned in later stages (calls, premium, statistics, compact mode, avatars, IV, code highlighting…).\n\n" % (len(rows), len(keys)))
        f.write("| Android key | iOS token / rule | dayClassic | night | note |\n|---|---|---|---|---|\n")
        f.write("\n".join(rows) + "\n\n")
        f.write("## Unmapped Android keys (%d)\n\n" % len(unm))
        f.write(", ".join("`%s`" % k for k in unm) + "\n")
    print("theme-mapping.md: %d rows, %d unmapped" % (len(rows), len(unm)))

if __name__ == "__main__":
    main()
