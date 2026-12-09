package org.telegram.ui.iosgram;

import android.graphics.RectF;

/**
 * Profile V2 (Telegram iOS 13.3, {@code ProfileScreen}) geometry.
 *
 * <p>A line-for-line port of the iOS model, so the Android page reproduces the prototype's numbers instead of
 * approximating them:
 * <ul>
 *   <li>{@code PeerInfo/ProfileModel/Sources/ProfileHeaderLayout.swift} — {@link #headerLayout} and
 *       {@link HeaderMetrics}: everything is an offset from the navigation bar's button row centre (86 on 402×874);
 *       the avatar is 120 pt at +50, the name's first line at +135, the status at +165, the 54 pt glass circles 27 pt
 *       under the status, the card 99 pt under them, all centred in the content band.</li>
 *   <li>{@code ProfileCollapse.swift} — {@link #collapse} and {@link CollapseMetrics}: from the first point of scroll
 *       the avatar melts into the navigation bar's cutout island (135 pt run, radius {@code (1−p)^0.85}), the name
 *       rides the page and locks as the 17 pt title over the last 36 pt, the content's top snapping at the collapsed
 *       header's bottom (row + 26) and at its hidden stop (+99).</li>
 *   <li>{@code ProfilePhoto.swift} — {@link #photo} and {@link PhotoMetrics}: the avatar circle grows into the
 *       band-wide square that holds the name, status and buttons, leading its spring by {@code x + 0.8x(1−x)}, with
 *       the 120 pt reflection tail under it.</li>
 *   <li>{@code ProfileBackdrop.swift} — {@link Gradient}: the coloured look's three stops (top = centre × 0.915,
 *       middle at 306 pt, edge at 437 pt).</li>
 * </ul>
 *
 * <p>Numbers are in pt, as iOS; the drawing code converts with {@code AndroidUtilities.dpf2}.
 */
public final class ProfileV2Geometry {

    private ProfileV2Geometry() {}

    // --- ProfileCurve ---------------------------------------------------------------------------------------------

    /** clamp((x − a) / (b − a), 0, 1). */
    public static float ramp(float x, float a, float b) {
        if (b == a) {
            return x < a ? 0f : 1f;
        }
        return Math.min(1f, Math.max(0f, (x - a) / (b - a)));
    }

    /** Smoothstep x²(3 − 2x) on x clamped to 0…1. */
    public static float smooth(float x) {
        final float t = Math.min(1f, Math.max(0f, x));
        return t * t * (3f - 2f * t);
    }

    public static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** The name block (two layouts) trading places: {@code title} fades 0.5…0.7, {@code block} fills 0.3…0.5. */
    public static float crossfadeTitle(float t) {
        return 1f - smooth(ramp(t, 0.5f, 0.7f));
    }

    public static float crossfadeBlock(float t) {
        return smooth(ramp(t, 0.3f, 0.5f));
    }

    // --- ProfileHeaderMetrics (ProfileHeaderLayout.swift:74-131) --------------------------------------------------

    public static final class HeaderMetrics {
        private HeaderMetrics() {}

        /** Avatar circle diameter (ProfileMorph.swift:39). */
        public static final float AVATAR_SIZE = 120f;
        /** Avatar centre below the bar's button row centre: 136 on 402×874 (ProfileMorph.swift:40). */
        public static final float AVATAR_CENTER_OFFSET = 50f;
        /** Name, first line centre: 221 (ProfileMorph.swift:41). */
        public static final float NAME_CENTER_OFFSET = 135f;
        /** The name's line height; a second line pushes everything below it down by this. */
        public static final float NAME_LINE_HEIGHT = 34f;
        /** The name's maximum width is the band less this: 354 at 402. */
        public static final float NAME_HORIZONTAL_INSET = 48f;
        /** "last seen" centre: 251 (ProfileMorph.swift:42). */
        public static final float STATUS_CENTER_OFFSET = 165f;
        /** Level badge side and its gap to the status. */
        public static final float LEVEL_SIZE = 24f;
        public static final float LEVEL_GAP = 4f;
        /** The status shifts right by half the badge and its gap, so the pair is centred: (24 + 4) / 2. */
        public static final float LEVEL_SHIFT = (LEVEL_SIZE + LEVEL_GAP) / 2f;
        /** Buttons' top below the status centre: 278 (Actions.swift:43). */
        public static final float BUTTONS_BELOW_STATUS = 27f;
        /** Glass circle diameter (Actions.swift:5-7). */
        public static final float BUTTON_SIZE = 54f;
        /** Gap between circles for 3 / 4 / 5 buttons: side margins 78 / 48 / 24 at 402. */
        public static final float BUTTON_GAP_THREE = 42f;
        public static final float BUTTON_GAP_FOUR = 30f;
        public static final float BUTTON_GAP_FIVE = 21f;
        /** Label: 6 pt under the circle, 13 pt tall (Actions.swift:31). */
        public static final float BUTTON_LABEL_GAP = 6f;
        public static final float BUTTON_COLUMN_WIDTH = 74f;
        public static final float BUTTON_LABEL_HEIGHT = 13f;
        /** Card top below the buttons' top: 377 (Info.swift:16-20). */
        public static final float CARD_BELOW_BUTTONS_TOP = 99f;
        /** The buttons' band today's header adds under the status on every page but Settings and My Profile. */
        public static final float BUTTONS_BAND = 79f;
        /** Card side margin in the band: 370 wide at 402. */
        public static final float CARD_HORIZONTAL_INSET = 16f;
        /** Space under the card (or the buttons) before the tabs. */
        public static final float CONTENT_BOTTOM_SPACING = 24f;
        /** Between two cards. */
        public static final float CARD_SPACING = 16f;
        /** Between the status and the "when?" pill. */
        public static final float STATUS_BADGE_GAP = 7f;
        /** Between the music island and the Balance pill in their row. */
        public static final float MUSIC_ROW_GAP = 8f;

        public static float buttonGap(int count) {
            if (count <= 3) {
                return BUTTON_GAP_THREE;
            } else if (count == 4) {
                return BUTTON_GAP_FOUR;
            }
            return BUTTON_GAP_FIVE;
        }
    }

    /** The header's geometry at rest, in the screen's coordinates (pt). */
    public static final class HeaderLayout {
        public final RectF avatarFrame = new RectF();
        /** The centre of the name block ({@code nameLineCount} lines of {@link HeaderMetrics#NAME_LINE_HEIGHT}). */
        public float nameCenterY;
        public float nameMaxWidth;
        public float statusCenterY;
        /** How far the status text sits right of the band centre: +14 when a level badge sits left of it. */
        public float statusShiftX;
        /** The 24 pt level badge, or null. */
        public RectF levelFrame;
        /** The 54 pt circles. */
        public RectF[] buttonFrames = new RectF[0];
        public float buttonLabelCenterY;
        /** Each button's column width, centred on its circle: 74 pt, or the circles' pitch when that is less. */
        public float buttonColumnWidth = HeaderMetrics.BUTTON_COLUMN_WIDTH;
        /** The "when?" pill, 7 pt after the status; null without it. */
        public RectF statusBadgeFrame;
        /** The Balance pill and the music island's row, centred under the status; null without them. */
        public RectF balancePillFrame;
        public RectF musicIslandFrame;
        /** Where the tabs begin. */
        public float contentBottom;
    }

    /** Inputs of {@link #headerLayout}: the band, the line count, the level, the buttons and the card's rows. */
    public static final class HeaderInput {
        public float width;
        public float rowCenterY;
        public float sideInsetLeft;
        public float sideInsetRight;
        /** 1 or 2: the name takes at most two lines. */
        public int nameLineCount = 1;
        public boolean hasLevel;
        public int buttonCount;
        /** 64 each for one-line rows; empty for no card. */
        public float[] cardRowHeights = new float[0];
        /** The status text's width, to place the level badge left of it. 0 until measured. */
        public float statusWidth;
        /** The "when?" pill after the status; width 0 for none. */
        public float statusBadgeWidth;
        public float statusBadgeHeight;
        /** The Balance pill under the status; width 0 for none. */
        public float balancePillWidth;
        /** The music island's measured width; 0 for none. */
        public float musicIslandWidth;
        /** The buttons' band under the status, buttons or not. */
        public boolean reservesButtonsBand = true;
    }

    /** Port of {@code profileHeaderLayout} (ProfileHeaderLayout.swift:133-283). */
    public static HeaderLayout headerLayout(HeaderInput input) {
        final HeaderLayout out = new HeaderLayout();
        final float bandLeft = input.sideInsetLeft;
        final float bandWidth = Math.max(0f, input.width - input.sideInsetLeft - input.sideInsetRight);
        final float cx = bandLeft + bandWidth / 2f;
        final float row = input.rowCenterY;
        final float extraLines = Math.max(0, Math.min(2, input.nameLineCount) - 1);
        final float below = extraLines * HeaderMetrics.NAME_LINE_HEIGHT;

        out.avatarFrame.set(cx - HeaderMetrics.AVATAR_SIZE / 2f, row + HeaderMetrics.AVATAR_CENTER_OFFSET - HeaderMetrics.AVATAR_SIZE / 2f,
                cx + HeaderMetrics.AVATAR_SIZE / 2f, row + HeaderMetrics.AVATAR_CENTER_OFFSET + HeaderMetrics.AVATAR_SIZE / 2f);
        out.nameCenterY = row + HeaderMetrics.NAME_CENTER_OFFSET + below / 2f;
        out.nameMaxWidth = Math.max(0f, bandWidth - HeaderMetrics.NAME_HORIZONTAL_INSET);
        out.statusCenterY = row + HeaderMetrics.STATUS_CENTER_OFFSET + below;

        final boolean hasStatusBadge = input.statusBadgeWidth > 0f;
        float statusShiftX = input.hasLevel ? HeaderMetrics.LEVEL_SHIFT : 0f;
        if (hasStatusBadge) {
            statusShiftX -= (input.statusBadgeWidth + HeaderMetrics.STATUS_BADGE_GAP) / 2f;
        }
        out.statusShiftX = statusShiftX;
        if (input.hasLevel) {
            final float statusMinX = cx + statusShiftX - input.statusWidth / 2f;
            out.levelFrame = new RectF(statusMinX - HeaderMetrics.LEVEL_GAP - HeaderMetrics.LEVEL_SIZE,
                    out.statusCenterY - HeaderMetrics.LEVEL_SIZE / 2f,
                    statusMinX - HeaderMetrics.LEVEL_GAP,
                    out.statusCenterY + HeaderMetrics.LEVEL_SIZE / 2f);
        }
        if (hasStatusBadge) {
            final float statusMaxX = cx + statusShiftX + input.statusWidth / 2f;
            out.statusBadgeFrame = new RectF(statusMaxX + HeaderMetrics.STATUS_BADGE_GAP,
                    out.statusCenterY - input.statusBadgeHeight / 2f,
                    statusMaxX + HeaderMetrics.STATUS_BADGE_GAP + input.statusBadgeWidth,
                    out.statusCenterY + input.statusBadgeHeight / 2f);
        }

        // The music island and the Balance pill share one row 27 pt under the status's centre; the island gives way to
        // the pill on a narrow band. The row pushes everything below it down 40 (F §2.7).
        float rowInset = 0f;
        final boolean hasIsland = input.musicIslandWidth > 0f;
        final boolean hasBalance = input.balancePillWidth > 0f;
        if (hasIsland || hasBalance) {
            final float available = Math.max(0f, bandWidth - 2f * HeaderMetrics.CARD_HORIZONTAL_INSET);
            final float rowY = out.statusCenterY + ProfileMusicIslandMetrics.BELOW_STATUS;
            final float rowHeight = ProfileMusicIslandMetrics.HEIGHT;
            final float balanceWidth = hasBalance ? Math.min(input.balancePillWidth, available) : 0f;
            final float gap = hasIsland && hasBalance ? HeaderMetrics.MUSIC_ROW_GAP : 0f;
            final float islandWidth = hasIsland ? Math.min(input.musicIslandWidth, Math.max(0f, available - balanceWidth - gap)) : 0f;
            float x = cx - (islandWidth + gap + balanceWidth) / 2f;
            if (hasIsland) {
                out.musicIslandFrame = new RectF(x, rowY, x + islandWidth, rowY + rowHeight);
                x += islandWidth + gap;
            }
            if (hasBalance) {
                out.balancePillFrame = new RectF(x, rowY, x + balanceWidth, rowY + rowHeight);
            }
            rowInset = ProfileMusicIslandMetrics.PUSH;
        }

        final float buttonsTop = out.statusCenterY + HeaderMetrics.BUTTONS_BELOW_STATUS + rowInset;
        final int count = Math.max(0, input.buttonCount);
        if (count > 0) {
            float gap = HeaderMetrics.buttonGap(count);
            final float available = bandWidth - 2f * HeaderMetrics.CARD_HORIZONTAL_INSET;
            final float circles = count * HeaderMetrics.BUTTON_SIZE;
            if (count > 1 && circles + (count - 1) * gap > available) {
                gap = Math.max(0f, (available - circles) / (count - 1));
            }
            if (count > 1) {
                out.buttonColumnWidth = Math.min(HeaderMetrics.BUTTON_COLUMN_WIDTH, HeaderMetrics.BUTTON_SIZE + gap);
            }
            final float rowWidth = circles + (count - 1) * gap;
            float x = cx - rowWidth / 2f;
            out.buttonFrames = new RectF[count];
            for (int i = 0; i < count; i++) {
                out.buttonFrames[i] = new RectF(x, buttonsTop, x + HeaderMetrics.BUTTON_SIZE, buttonsTop + HeaderMetrics.BUTTON_SIZE);
                x += HeaderMetrics.BUTTON_SIZE + gap;
            }
        }
        out.buttonLabelCenterY = buttonsTop + HeaderMetrics.BUTTON_SIZE + HeaderMetrics.BUTTON_LABEL_GAP + HeaderMetrics.BUTTON_LABEL_HEIGHT / 2f;

        final float bandRemoval = input.reservesButtonsBand ? 0f : HeaderMetrics.BUTTONS_BAND;
        float cardTop = buttonsTop + HeaderMetrics.CARD_BELOW_BUTTONS_TOP - bandRemoval;
        float lastCardBottom = Float.NaN;
        float cardHeight = 0f;
        for (float h : input.cardRowHeights) {
            cardHeight += h;
        }
        if (input.cardRowHeights.length > 0) {
            lastCardBottom = cardTop + cardHeight;
        }
        if (Float.isNaN(lastCardBottom)) {
            out.contentBottom = buttonsTop + HeaderMetrics.BUTTON_SIZE + HeaderMetrics.CONTENT_BOTTOM_SPACING - bandRemoval;
        } else {
            out.contentBottom = lastCardBottom + HeaderMetrics.CONTENT_BOTTOM_SPACING;
        }
        return out;
    }

    // --- ProfileInfoCardView (ProfileInfoCardView.swift:144-155) ------------------------------------------------

    /** The 26 pt card of rows (F §2.9): 64 pt one-line rows, an 0.66 pt separator, 16 pt side inset. */
    public static final class InfoCardMetrics {
        private InfoCardMetrics() {}

        public static final float CORNER_RADIUS = 26f;
        public static final float ONE_LINE_ROW_HEIGHT = 64f;
        public static final float HORIZONTAL_INSET = 16f;
        public static final float QR_TRAILING_INSET = 12f;
        public static final float QR_SIZE = 30f;
        public static final float QR_TOP = 15f;
        /** The info card's label over its value. */
        public static final float TOP_PADDING = 11f;
        public static final float LABEL_VALUE_SPACING = 3f;
        public static final float BOTTOM_PADDING = 10f;
        public static final float LABEL_LINE_HEIGHT = 18f;
        public static final float VALUE_LINE_HEIGHT = 22f;
        public static final float SEPARATOR_HEIGHT = 0.66f;
        /** A filled button under the value (a bot's Open App). */
        public static final float BUTTON_HEIGHT = 52f;
        public static final float BUTTON_TOP_SPACING = 18f;
        public static final float BUTTON_TOP_WITHOUT_TEXT = 23f;
        public static final float BUTTON_BOTTOM_SPACING = 16f;
    }

    // --- ProfileMusicIslandMetrics (ProfileMusicIsland.swift:5-18) ----------------------------------------------

    public static final class ProfileMusicIslandMetrics {
        private ProfileMusicIslandMetrics() {}

        public static final float HEIGHT = 24f;
        /** Its top below the status's centre. */
        public static final float BELOW_STATUS = 27f;
        /** How far it pushes the buttons and the cards down. */
        public static final float PUSH = 40f;
        /** Side insets. */
        public static final float INSET = 14f;
        /** The bars' frame and the gap after it. */
        public static final float BARS_WIDTH = 8f;
        public static final float BARS_GAP = 8f;
        public static final float FONT_SIZE = 12f;
    }

    // --- ProfileColors: the backdrop gradient (ProfileBackdrop.swift:221-256) ------------------------------------

    /** A linear sRGB colour, as the model mixes (no gamma). */
    public static final class Rgb {
        public final float r, g, b;

        public Rgb(float r, float g, float b) {
            this.r = r;
            this.g = g;
            this.b = b;
        }

        /** A 0xRRGGBB colour as the server sends it (gift backdrops are Int32): the top byte is ignored. */
        public static Rgb fromRgb24(int value) {
            final int bits = value & 0xFFFFFF;
            return new Rgb(((bits >> 16) & 0xFF) / 255f, ((bits >> 8) & 0xFF) / 255f, (bits & 0xFF) / 255f);
        }

        public static Rgb fromColor(int color) {
            return new Rgb(((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f, (color & 0xFF) / 255f);
        }

        public Rgb mix(Rgb other, float t) {
            return new Rgb(r + (other.r - r) * t, g + (other.g - g) * t, b + (other.b - b) * t);
        }

        public Rgb scaled(float k) {
            return new Rgb(r * k, g * k, b * k);
        }

        public int toColor() {
            return 0xFF000000 | (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
        }

        public static final Rgb WHITE = new Rgb(1f, 1f, 1f);
    }

    /** The colours a coloured profile is painted from (ProfileBackdrop.swift:31-45). */
    public static final class BackdropColors {
        public final Rgb center;
        public final Rgb edge;
        /** A collectible's text colour; null for a profile colour. */
        public final Rgb text;

        public BackdropColors(Rgb center, Rgb edge, Rgb text) {
            this.center = center;
            this.edge = edge;
            this.text = text;
        }
    }

    /** The header's vertical gradient (F §2.0, 2.1; ProfileMorph.swift:73, Backdrop.swift:32-37). */
    public static final class Gradient {
        /** The middle stop, in pt from the screen's top (35.016 % of 874). */
        public static final float MID_Y = 306f;
        /** The edge stop, in pt from the screen's top (50 % of 874); the edge colour continues below it. */
        public static final float EDGE_Y = 437f;
        /** The top stop is the centre colour darkened by 8.5 % (Figma #CA70C6 → #B966B6). */
        public static final float TOP_DARKENING = 0.915f;
        /** The middle stop is three quarters of the way from the top to the edge (Figma #9F63CD). */
        public static final float MID_FRACTION = 0.75f;

        public final Rgb top;
        public final Rgb mid;
        public final Rgb bottom;

        public Gradient(BackdropColors backdrop) {
            this.top = backdrop.center.scaled(TOP_DARKENING);
            this.mid = this.top.mix(backdrop.edge, MID_FRACTION);
            this.bottom = backdrop.edge;
        }

        /** The colour at {@code y} pt from the screen's top: linear between the stops, the edge colour below. */
        public Rgb colorAtY(float y) {
            if (y <= 0f) {
                return top;
            } else if (y <= MID_Y) {
                return top.mix(mid, y / MID_Y);
            } else if (y <= EDGE_Y) {
                return mid.mix(bottom, (y - MID_Y) / (EDGE_Y - MID_Y));
            }
            return bottom;
        }
    }

    /** The status line's colour over a coloured header: a collectible's text at 0.75, else white at 0.6. */
    public static int statusColor(BackdropColors backdrop) {
        if (backdrop.text != null) {
            return (0xBF000000 | (backdrop.text.toColor() & 0xFFFFFF));
        }
        return 0x99FFFFFF;
    }

    // --- ProfileCollapseMetrics / ProfileCollapse (ProfileCollapse.swift:25-330) ---------------------------------

    public static final class CollapseMetrics {
        private CollapseMetrics() {}

        /** The avatar is drawn into the island from the first point of scroll to 135. */
        public static final float SUCTION_START = 0f;
        public static final float SUCTION_END = 135f;
        /** The circle's radius falls as (1 − p)^0.85. */
        public static final float RADIUS_EXPONENT = 0.85f;
        /** The suction's layer fades in over these scrolls. */
        public static final float SUCTION_FADE_IN_START = 0.5f;
        public static final float SUCTION_FADE_IN_END = 8f;
        /** The collapsed title's name and status centres. */
        public static final float TITLE_NAME_OFFSET = -6.8f;
        public static final float TITLE_STATUS_OFFSET = 9.9f;
        /** The title morphs over the last 36 pt before it locks. */
        public static final float TITLE_MORPH = 36f;
        /** The collapsed header's bottom: 112 at row 86. */
        public static final float HEADER_BOTTOM_OFFSET = 26f;
        /** The name and status at rest, and as the title (the chat pill's 17 and 11 pt). */
        public static final float NAME_FONT_SIZE = 28f;
        public static final float STATUS_FONT_SIZE = 17f;
        public static final float TITLE_NAME_FONT_SIZE = 17f;
        public static final float TITLE_STATUS_FONT_SIZE = 11f;
        /** The title is never wider than the chat pill's (212 less 16 per side). */
        public static final float TITLE_MAX_WIDTH_LIMIT = 180f;
        /** The soft edge under the header fades in over 20 pt past the collapsed scroll. */
        public static final float POCKET_FADE = 20f;
        /** The level badge stops taking taps here. */
        public static final float LEVEL_TAP_LIMIT = 30f;
        /** Without a cutout, the stand-in pill's width (the prototype's fallback island, 126 pt). */
        public static final float PILL_WIDTH = 126f;
    }

    /** Inputs of {@link #collapse}. */
    public static final class CollapseInput {
        public float scroll;
        public float rowCenterY;
        public HeaderLayout header;
        public float bandMinX;
        public float bandWidth;
        public int nameLineCount = 1;
        /** The name block's centre at rest. */
        public float nameRestX;
        public float nameRestY;
        /** Where the avatar goes (the navigation bar's cutout island); null: it rides the page. */
        public RectF island;
        public float nameWidth;
        public float titleNameWidth;
        public float statusWidth;
        public float titleStatusWidth;
        public float titleMaxWidth;
        public float titleRoomWidth;
        /** Additional horizontal shift of the title's room, when the bar's keys differ left/right. */
        public float titleRoomShift;
    }

    /** The scrolled header at one offset (ProfileCollapse.swift:133-300). Points are in screen coordinates. */
    public static final class Collapse {
        /** 0…1: the avatar drawn into the island. */
        public float suction;
        public float avatarCenterX, avatarCenterY, avatarRadius;
        /** The suction's shading. */
        public float bridgeSoftness;
        public float darkening;
        public float islandShade;
        public float softCopyAlpha;
        public float suctionAlpha;
        /** 0…1: the name has become the title. */
        public float titleFraction;
        public float nameCenterX, nameCenterY, nameScale;
        public float nameBlockAlpha;
        public float titleLineAlpha;
        public float titleLineScale;
        public float statusCenterX, statusCenterY, statusScale;
        /** How far the docked title slides off the band's centre into the room between the keys. */
        public float titleShift;
        public float levelFraction;
        public float pillsAlpha;
        public boolean isLevelTappable;
        /** The scroll at which the content's top reaches the collapsed header's bottom. */
        public float collapsedScroll;
        /** The release's hidden stop: the buttons hidden too. */
        public float hiddenScroll;
        /** The soft edge under the header. */
        public float pocketAlpha;

        public RectF avatarFrame() {
            return new RectF(avatarCenterX - avatarRadius, avatarCenterY - avatarRadius, avatarCenterX + avatarRadius, avatarCenterY + avatarRadius);
        }
    }

    /** Port of {@code profileCollapse} (ProfileCollapse.swift:202-300). */
    public static Collapse collapse(CollapseInput input) {
        final Collapse out = new Collapse();
        final float scroll = input.scroll;
        final HeaderLayout header = input.header;
        final float rowCenterY = input.rowCenterY;
        final float bandMidX = input.bandMinX + input.bandWidth / 2f;

        // The avatar: from the first point of scroll it moves linearly to the island's centre as its circle melts.
        final RectF rest = header.avatarFrame;
        final float restRadius = rest.width() / 2f;
        float suction = 0f;
        float avatarCenterX = rest.centerX();
        float avatarCenterY = rest.centerY() - scroll;
        float avatarRadius = restRadius;
        float suctionAlpha = 0f;
        if (input.island != null) {
            suction = ramp(scroll, CollapseMetrics.SUCTION_START, CollapseMetrics.SUCTION_END);
            if (scroll >= 0f) {
                avatarCenterX = mix(rest.centerX(), input.island.centerX(), suction);
                avatarCenterY = mix(rest.centerY(), input.island.centerY(), suction);
            }
            avatarRadius = restRadius * (float) Math.pow(Math.max(0f, 1f - suction), CollapseMetrics.RADIUS_EXPONENT);
            suctionAlpha = smooth(ramp(scroll, CollapseMetrics.SUCTION_FADE_IN_START, CollapseMetrics.SUCTION_FADE_IN_END))
                    * (1f - smooth(ramp(suction, 0.96f, 1f)));
        }
        if (scroll < 0f) {
            // The pull's stretch: the avatar follows at 0.6 and grows by a 300th of it.
            final float stretch = -scroll;
            avatarCenterY = rest.centerY() + PhotoMetrics.STRETCH_FOLLOW * stretch;
            avatarRadius = restRadius * (1f + stretch * PhotoMetrics.STRETCH_GROWTH);
        }
        out.suction = suction;
        out.avatarCenterX = avatarCenterX;
        out.avatarCenterY = avatarCenterY;
        out.avatarRadius = avatarRadius;
        out.bridgeSoftness = mix(4f, 24f, smooth(ramp(suction, 0.05f, 0.4f))) * (1f - 0.85f * smooth(ramp(suction, 0.7f, 1f)));
        out.darkening = smooth(ramp(suction, 0.35f, 0.95f));
        out.islandShade = smooth(ramp(suction, 0f, 0.3f));
        out.softCopyAlpha = smooth(ramp(suction, 0.2f, 0.7f));
        out.suctionAlpha = suctionAlpha;

        // The title: the name rides the page until it reaches the chat pill's name line, shrinking over the last 36 pt.
        final float nameRestY = input.nameRestY;
        final float lockY = rowCenterY + CollapseMetrics.TITLE_NAME_OFFSET;
        final float collapseAt = nameRestY - lockY;
        final float titleFraction = smooth(ramp(scroll, collapseAt - CollapseMetrics.TITLE_MORPH, collapseAt));
        final float t = 1f - titleFraction;
        final float fontRatio = CollapseMetrics.TITLE_NAME_FONT_SIZE / CollapseMetrics.NAME_FONT_SIZE;
        final float scaledWindow = Math.min(input.nameWidth, header.nameMaxWidth) * fontRatio;
        final boolean usesTitleLine = input.nameLineCount > 1 || scaledWindow > input.titleRoomWidth;
        final float nameScale;
        if (usesTitleLine || input.nameWidth <= 0f) {
            nameScale = mix(fontRatio, 1f, t);
        } else {
            nameScale = mix(input.titleNameWidth, input.nameWidth, t) / input.nameWidth;
        }
        float nameCenterX = bandMidX + (input.nameRestX - bandMidX) * nameScale;
        float nameCenterY = Math.max(nameRestY - scroll, lockY);
        float nameBlockAlpha = 1f;
        float titleLineAlpha = 0f;
        float titleLineScale = 1f;
        if (usesTitleLine) {
            titleLineAlpha = crossfadeTitle(t);
            nameBlockAlpha = crossfadeBlock(t);
            titleLineScale = nameScale / fontRatio;
        }

        final float roomMinX = bandMidX - input.titleRoomWidth / 2f + input.titleRoomShift;
        final float roomMaxX = bandMidX + input.titleRoomWidth / 2f + input.titleRoomShift;
        final float roomWidth = Math.max(0f, roomMaxX - roomMinX);
        final float dockedMarksWidth = 2f * Math.abs(bandMidX - input.nameRestX) * fontRatio;
        final float dockedNameWidth = usesTitleLine ? Math.min(input.titleNameWidth, input.titleMaxWidth)
                : input.titleNameWidth + dockedMarksWidth;
        final float dockedStatusWidth = Math.min(input.titleStatusWidth, roomWidth);
        final float dockedHalf = Math.max(dockedNameWidth, dockedStatusWidth) / 2f;
        final float dockedCenterX = roomWidth >= dockedHalf * 2f
                ? Math.min(Math.max(bandMidX, roomMinX + dockedHalf), roomMaxX - dockedHalf)
                : (roomMinX + roomMaxX) / 2f;
        final float titleShift = (dockedCenterX - bandMidX) * titleFraction;
        nameCenterX += titleShift;

        final float statusScale;
        if (input.statusWidth > 0f) {
            statusScale = mix(dockedStatusWidth, input.statusWidth, t) / input.statusWidth;
        } else {
            statusScale = mix(CollapseMetrics.TITLE_STATUS_FONT_SIZE / CollapseMetrics.STATUS_FONT_SIZE, 1f, t);
        }
        final boolean hasLevel = header.levelFrame != null;
        final float levelFraction = hasLevel ? smooth(ramp(t, 0.45f, 0.95f)) : 0f;
        final float pillsAlpha = t;
        final float levelShift = hasLevel ? HeaderMetrics.LEVEL_SHIFT : 0f;
        final float pillShift = header.statusShiftX - levelShift;
        final float statusGap = mix(header.statusCenterY - nameRestY,
                CollapseMetrics.TITLE_STATUS_OFFSET - CollapseMetrics.TITLE_NAME_OFFSET, titleFraction);

        out.titleFraction = titleFraction;
        out.nameCenterX = nameCenterX;
        out.nameCenterY = nameCenterY;
        out.nameScale = nameScale;
        out.nameBlockAlpha = nameBlockAlpha;
        out.titleLineAlpha = titleLineAlpha;
        out.titleLineScale = titleLineScale;
        out.statusCenterX = bandMidX + titleShift + levelShift * levelFraction + pillShift * pillsAlpha;
        out.statusCenterY = nameCenterY + statusGap;
        out.statusScale = statusScale;
        out.titleShift = titleShift;
        out.levelFraction = levelFraction;
        out.pillsAlpha = pillsAlpha;
        out.isLevelTappable = scroll < CollapseMetrics.LEVEL_TAP_LIMIT;

        // The content's top (the buttons') reaches the collapsed header's bottom.
        final float pillInset = header.balancePillFrame != null || header.musicIslandFrame != null ? ProfileMusicIslandMetrics.PUSH : 0f;
        final float contentTop = header.statusCenterY + HeaderMetrics.BUTTONS_BELOW_STATUS + pillInset;
        out.collapsedScroll = Math.max(collapseAt, contentTop - (rowCenterY + CollapseMetrics.HEADER_BOTTOM_OFFSET));
        out.hiddenScroll = out.buttonFramesEmpty(header)
                ? out.collapsedScroll
                : Math.max(out.collapsedScroll, contentTop + HeaderMetrics.CARD_BELOW_BUTTONS_TOP - (rowCenterY + CollapseMetrics.HEADER_BOTTOM_OFFSET));
        out.pocketAlpha = smooth(ramp(scroll, out.collapsedScroll, out.collapsedScroll + CollapseMetrics.POCKET_FADE));
        return out;
    }

    private static boolean buttonFramesEmpty(HeaderLayout header) {
        return header.buttonFrames == null || header.buttonFrames.length == 0;
    }

    // --- ProfilePhotoMetrics / ProfilePhoto (ProfilePhoto.swift:5-160) -------------------------------------------

    public static final class PhotoMetrics {
        private PhotoMetrics() {}

        public static final float NAME_ABOVE_PHOTO_BOTTOM = 11f;
        public static final float STATUS_BELOW_PHOTO_BOTTOM = 19f;
        public static final float BUTTONS_BELOW_PHOTO_BOTTOM = 46f;
        public static final float LABELS_BELOW_PHOTO_BOTTOM = 119f;
        public static final float MINIMUM_ROOM_BELOW = 44f;
        /** How far the tail (the reflection under the photo and the blur behind the titles) reaches below the photo. */
        public static final float REFLECTION_HEIGHT = 120f;
        /** The prototype's screen width, which the tail's lengths scale from. */
        public static final float REFERENCE_WIDTH = 402f;
        /** The stretch: the avatar follows the pull at 0.6 and grows by a 300th of it. */
        public static final float STRETCH_FOLLOW = 0.6f;
        public static final float STRETCH_GROWTH = 1f / 300f;
    }

    /** Inputs of {@link #photo}. */
    public static final class PhotoInput {
        /** 0 (the avatar) … 1 (the full-width photo); a spring carries it a little past both. */
        public float expand;
        /** The page's offset; negative is the pull's stretch. */
        public float scroll;
        public final RectF restAvatarFrame = new RectF();
        /** The round avatar where a scrolled page draws it, on screen; null at rest and in a stretch. */
        public RectF scrolledAvatarFrame;
        public float bandMinX;
        public float bandWidth;
        public float screenCornerRadius;
        public float restStatusCenterY;
        /** The avatar's corner radius over its side: 0.5 round, 0.25 a forum's rounded square. */
        public float cornerFraction = 0.5f;
    }

    /** The photo at one moment of its expansion (ProfilePhoto.swift:61-80). */
    public static final class PhotoPose {
        /** How far the shape has grown from the circle to the square: it leads the expansion. */
        public float photoGrowth;
        public final RectF photoRect = new RectF();
        public float topRadius;
        public float bottomRadius;
        /** 0…1: the reflection, the blur band and the fade. */
        public float tail;
        /** 0…1: the header's look over the photo. */
        public float overPhoto;
        /** What everything below the name moves by. */
        public float contentShift;
        /** The photo is drawn instead of the round avatar. */
        public boolean isShown;
    }

    /** {@code x + 0.8x(1 − x)}, undershooting on a collapse's overshoot below 0. */
    public static float photoGrowth(float expand) {
        final float x = Math.max(expand, 0f);
        return x + 0.8f * x * (1f - x) + Math.min(expand, 0f) * 0.8f;
    }

    /** Port of {@code profilePhoto} (ProfilePhoto.swift:95-160). */
    public static PhotoPose photo(PhotoInput input) {
        final PhotoPose out = new PhotoPose();
        final float expand = input.expand;
        final float clamped = Math.min(Math.max(expand, 0f), 1f);
        final float stretch = Math.max(0f, -input.scroll);
        final boolean isScrolledOn = input.scroll > 0f && input.scrolledAvatarFrame != null;
        final float growth = isScrolledOn ? Math.max(0f, photoGrowth(expand)) : photoGrowth(expand);

        final RectF rest = input.restAvatarFrame;
        final float diameter = rest.width() * (1f + stretch * PhotoMetrics.STRETCH_GROWTH);
        final float circleCenterX = rest.centerX();
        final float circleCenterY = rest.centerY() + PhotoMetrics.STRETCH_FOLLOW * stretch;
        final RectF circle = new RectF(circleCenterX - diameter / 2f, circleCenterY - diameter / 2f,
                circleCenterX + diameter / 2f, circleCenterY + diameter / 2f);
        float scrolled = Math.max(0f, input.scroll);
        RectF circleFrame = circle;
        if (scrolled > 0f && input.scrolledAvatarFrame != null) {
            circleFrame = input.scrolledAvatarFrame;
        }
        final float side = input.bandWidth + stretch;
        final float squareLeft = input.bandMinX - stretch / 2f;
        final float squareTop = -scrolled;
        final float width = mix(circleFrame.width(), side, growth);
        final float left = mix(circleFrame.left, squareLeft, growth);
        final float top = mix(circleFrame.top, squareTop, growth);
        out.photoRect.set(left, top, left + width, top + width);

        final float radius = width * Math.min(Math.max(input.cornerFraction, 0f), 0.5f);
        out.bottomRadius = radius * (1f - clamped);
        out.topRadius = mix(radius, Math.min(radius, input.screenCornerRadius), clamped);
        out.tail = smooth(ramp(clamped, 0.05f, 0.55f));
        out.overPhoto = smooth(ramp(growth, 0.72f, 0.98f));
        out.contentShift = ((input.bandWidth + PhotoMetrics.STATUS_BELOW_PHOTO_BOTTOM) - input.restStatusCenterY) * expand;
        // The photo is drawn from a small growth: a circle would hide the square behind the round avatar
        out.isShown = clamped > 0.0005f;
        out.photoGrowth = growth;
        return out;
    }

    // --- ProfileGiftOrbits: the gates and the gone scroll (ProfileGiftOrbits.swift:60-135) ----------------------

    /** The page's say over the drops this frame. */
    public static final class GiftGates {
        /** 1 shown, 0 hidden (edit mode, search, selection); the view fades between them over 0.2 s. */
        public float shown;
        /** Where the photo's scatter is heading, 0…1. */
        public float scatterTarget;
        /** The suction's draw behind the avatar, 0…1. */
        public float suck;
        public boolean isInteractive;
        /** Every drop is away: the clock may stop. */
        public boolean isGone;
    }

    /** The scroll at which the drops are drawn in: 0.72 of the suction's run. */
    public static float giftOrbitsGoneScroll() {
        return CollapseMetrics.SUCTION_START + 0.72f * (CollapseMetrics.SUCTION_END - CollapseMetrics.SUCTION_START);
    }

    public static GiftGates giftGates(boolean isEditing, boolean isSearching, boolean isSelecting,
                                      float expand, boolean expandIsRising, float suction, float scroll) {
        final GiftGates out = new GiftGates();
        // The drops leave almost at once as the photo opens, and come back once it is half closed.
        out.scatterTarget = expandIsRising ? smooth(ramp(expand, 0.02f, 0.25f)) : smooth(ramp(expand, 0.05f, 0.6f));
        out.suck = smooth(ramp(suction, 0f, 0.7f));
        out.shown = (isEditing || isSearching || isSelecting) ? 0f : 1f;
        out.isGone = scroll >= giftOrbitsGoneScroll() || expand >= 0.999f;
        out.isInteractive = out.shown > 0f && expand < 0.02f && out.suck < 0.05f;
        return out;
    }

    // --- ProfileMusicClub: the groove and the night (ProfileMusicClub.swift:9-60) -------------------------------

    /** How much the music is "in force": the club channel, the drops' shown, the photo, the scroll. */
    public static float musicGroove(float club, float shown, float expand, float scroll) {
        final float photo = smooth(ramp(Math.min(Math.max(expand, 0f), 1f), 0.05f, 0.6f));
        final float gone = giftOrbitsGoneScroll();
        final float scrolled = smooth(ramp(scroll, gone * 0.5f, gone));
        return Math.max(0f, club) * Math.min(Math.max(shown, 0f), 1f) * (1f - photo) * (1f - scrolled);
    }

    /** The avatar's scale on the beat: 5 % of the ripple at the avatar, times the groove. */
    public static float avatarPulseScale(double ripple, float groove, boolean reduceMotion) {
        if (reduceMotion || groove <= 0.001f) {
            return 1f;
        }
        return 1f + (float) (0.05 * ripple) * groove;
    }

    /** The three bars' heights (Music.swift:705-715), within 2…12 pt. */
    public static float[] musicBarTargets(boolean isPlaying, double bass, double beat, double energy, double step) {
        if (!isPlaying) {
            return new float[]{12f, 8f, 4f};
        }
        final double[] live = {
                4.0 + 8.0 * bass,
                4.0 + 8.0 * Math.min(0.35 * energy + 0.8 * beat, 1.0),
                4.0 + 8.0 * energy * (0.55 + 0.45 * Math.sin(Math.PI * step))
        };
        final float[] out = new float[live.length];
        for (int i = 0; i < live.length; i++) {
            out[i] = (float) Math.min(Math.max(live[i], 2.0), 12.0);
        }
        return out;
    }

    /** The island's fill: the position now as a fraction of the track (ProfileMusicIsland.swift:62-74). */
    public static float musicFraction(double timestamp, boolean isPlaying, double generationTimestamp,
                                      double baseRate, double duration, double now) {
        if (!(duration > 0.0) || Double.isInfinite(duration) || Double.isNaN(duration)) {
            return 0f;
        }
        double position = timestamp;
        if (isPlaying) {
            position += (now - generationTimestamp) * baseRate;
        }
        if (Double.isNaN(position) || Double.isInfinite(position)) {
            return 0f;
        }
        return (float) Math.min(Math.max(position / duration, 0.0), 1.0);
    }
}
