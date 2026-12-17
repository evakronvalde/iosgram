package org.telegram.ui.iosgram;

/**
 * Platform-independent Telegram iOS 13.3 Profile V2 model.
 *
 * Source of truth: Telegram-iOS d10d99b3fb847555e6b4c05e274a28e31204ca73,
 * ProfileModel/Sources and Display/Source/NavigationTransitionSpring.swift.
 * All distances passed to this class are dp (iOS points), never pixels.
 */
public final class IosgramProfileV2Model {
    private IosgramProfileV2Model() {}

    public static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }

    public static double clamp01(double value) {
        return clamp(value, 0.0, 1.0);
    }

    public static double ramp(double x, double a, double b) {
        return clamp01((x - a) / (b - a));
    }

    public static double smooth(double x) {
        double t = clamp01(x);
        return t * t * (3.0 - 2.0 * t);
    }

    public static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    public static final class Frame {
        public static final Frame ZERO = new Frame(0, 0, 0, 0);
        public final double x, y, width, height;

        public Frame(double x, double y, double width, double height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public double midX() { return x + width * 0.5; }
        public double midY() { return y + height * 0.5; }
        public double maxX() { return x + width; }
        public double maxY() { return y + height; }
    }

    public static final class Point {
        public final double x, y;
        public Point(double x, double y) { this.x = x; this.y = y; }
    }

    public static final class Size {
        public final double width, height;
        public Size(double width, double height) { this.width = width; this.height = height; }
    }

    // ProfileHeaderLayout.swift / ProfileMusicIsland.swift
    public static final double AVATAR_SIZE = 120.0;
    public static final double AVATAR_CENTER_OFFSET = 50.0;
    public static final double NAME_CENTER_OFFSET = 135.0;
    public static final double NAME_LINE_HEIGHT = 34.0;
    public static final double NAME_HORIZONTAL_INSET = 48.0;
    public static final double STATUS_CENTER_OFFSET = 165.0;
    public static final double LEVEL_SIZE = 24.0;
    public static final double LEVEL_GAP = 4.0;
    public static final double LEVEL_SHIFT = (LEVEL_SIZE + LEVEL_GAP) * 0.5;
    public static final double BUTTONS_BELOW_STATUS = 27.0;
    public static final double BUTTON_SIZE = 54.0;
    public static final double BUTTON_LABEL_GAP = 6.0;
    public static final double BUTTON_LABEL_HEIGHT = 13.0;
    public static final double BUTTON_COLUMN_WIDTH = 74.0;
    public static final double CARD_BELOW_BUTTONS_TOP = 99.0;
    public static final double BUTTONS_BAND = 79.0;
    public static final double CARD_HORIZONTAL_INSET = 16.0;
    public static final double CONTENT_BOTTOM_SPACING = 24.0;
    public static final double CARD_SPACING = 16.0;
    public static final double STATUS_BADGE_GAP = 7.0;
    public static final double MUSIC_ROW_GAP = 8.0;
    public static final double MUSIC_HEIGHT = 24.0;
    public static final double MUSIC_BELOW_STATUS = 27.0;
    public static final double MUSIC_PUSH = 40.0;

    public static double buttonGap(int count) {
        if (count <= 3) return 42.0;
        if (count == 4) return 30.0;
        return 21.0;
    }

    public static double rowCenterFallback(double navigationHeight, double barHeight) {
        return navigationHeight - barHeight + 32.0;
    }

    public static double contentBandInset(double width, double safeInset) {
        double base = width >= 320.0 ? Math.max(16.0, Math.floor((width - 674.0) * 0.5)) : 0.0;
        return Math.max(safeInset, base - CARD_HORIZONTAL_INSET);
    }

    public static final class HeaderInput {
        public double width;
        public double rowCenterY;
        public double sideInsetLeft;
        public double sideInsetRight;
        public int nameLineCount = 1;
        public boolean hasLevel;
        public int buttonCount;
        public double[] cardRowHeights = new double[0];
        public double statusWidth;
        public double[] leadingCardHeights = new double[0];
        public Size statusBadgeSize = new Size(0, 0);
        public Size balancePillSize = new Size(0, 0);
        public boolean reservesButtonsBand = true;
        public double musicIslandWidth;
    }

    public static final class HeaderLayout {
        public Frame avatarFrame;
        public double nameCenterY;
        public double nameMaxWidth;
        public double statusCenterY;
        public double statusShiftX;
        public Frame levelFrame;
        public Frame[] buttonFrames = new Frame[0];
        public double buttonLabelCenterY;
        public double buttonColumnWidth = BUTTON_COLUMN_WIDTH;
        public double buttonsTop;
        public Frame statusBadgeFrame;
        public Frame balancePillFrame;
        public Frame musicIslandFrame;
        public Frame[] leadingCardFrames = new Frame[0];
        public Frame cardFrame;
        public double contentBottom;
        public double bandMinX;
        public double bandWidth;
    }

    public static HeaderLayout headerLayout(HeaderInput in) {
        double bandLeft = in.sideInsetLeft;
        double bandWidth = Math.max(0.0, in.width - in.sideInsetLeft - in.sideInsetRight);
        double cx = bandLeft + bandWidth * 0.5;
        double row = in.rowCenterY;
        double below = Math.max(0, Math.min(2, in.nameLineCount) - 1) * NAME_LINE_HEIGHT;

        HeaderLayout out = new HeaderLayout();
        out.bandMinX = bandLeft;
        out.bandWidth = bandWidth;
        out.avatarFrame = new Frame(cx - AVATAR_SIZE * 0.5,
                row + AVATAR_CENTER_OFFSET - AVATAR_SIZE * 0.5, AVATAR_SIZE, AVATAR_SIZE);
        out.nameCenterY = row + NAME_CENTER_OFFSET + below * 0.5;
        out.nameMaxWidth = Math.max(0.0, bandWidth - NAME_HORIZONTAL_INSET);
        out.statusCenterY = row + STATUS_CENTER_OFFSET + below;

        boolean hasStatusBadge = in.statusBadgeSize != null && in.statusBadgeSize.width > 0.0;
        out.statusShiftX = in.hasLevel ? LEVEL_SHIFT : 0.0;
        if (hasStatusBadge) {
            out.statusShiftX -= (in.statusBadgeSize.width + STATUS_BADGE_GAP) * 0.5;
        }
        if (in.hasLevel) {
            double statusMinX = cx + out.statusShiftX - in.statusWidth * 0.5;
            out.levelFrame = new Frame(statusMinX - LEVEL_GAP - LEVEL_SIZE,
                    out.statusCenterY - LEVEL_SIZE * 0.5, LEVEL_SIZE, LEVEL_SIZE);
        }
        if (hasStatusBadge) {
            double statusMaxX = cx + out.statusShiftX + in.statusWidth * 0.5;
            out.statusBadgeFrame = new Frame(statusMaxX + STATUS_BADGE_GAP,
                    out.statusCenterY - in.statusBadgeSize.height * 0.5,
                    in.statusBadgeSize.width, in.statusBadgeSize.height);
        }

        boolean hasIsland = in.musicIslandWidth > 0.0;
        boolean hasBalance = in.balancePillSize != null && in.balancePillSize.width > 0.0;
        double rowInset = 0.0;
        if (hasIsland || hasBalance) {
            double available = Math.max(0.0, bandWidth - 2.0 * CARD_HORIZONTAL_INSET);
            double rowY = out.statusCenterY + MUSIC_BELOW_STATUS;
            double balanceWidth = hasBalance ? Math.min(in.balancePillSize.width, available) : 0.0;
            double gap = hasIsland && hasBalance ? MUSIC_ROW_GAP : 0.0;
            double islandWidth = hasIsland ? Math.min(in.musicIslandWidth,
                    Math.max(0.0, available - balanceWidth - gap)) : 0.0;
            double x = cx - (islandWidth + gap + balanceWidth) * 0.5;
            if (hasIsland) {
                out.musicIslandFrame = new Frame(x, rowY, islandWidth, MUSIC_HEIGHT);
                x += islandWidth + gap;
            }
            if (hasBalance) {
                out.balancePillFrame = new Frame(x, rowY, balanceWidth, MUSIC_HEIGHT);
            }
            rowInset = MUSIC_PUSH;
        }

        out.buttonsTop = out.statusCenterY + BUTTONS_BELOW_STATUS + rowInset;
        int count = Math.max(0, in.buttonCount);
        out.buttonFrames = new Frame[count];
        if (count > 0) {
            double gap = buttonGap(count);
            double available = bandWidth - 2.0 * CARD_HORIZONTAL_INSET;
            double circles = count * BUTTON_SIZE;
            if (count > 1 && circles + (count - 1) * gap > available) {
                gap = Math.max(0.0, (available - circles) / (count - 1));
            }
            if (count > 1) out.buttonColumnWidth = Math.min(BUTTON_COLUMN_WIDTH, BUTTON_SIZE + gap);
            double rowWidth = circles + (count - 1) * gap;
            double x = cx - rowWidth * 0.5;
            for (int i = 0; i < count; i++) {
                out.buttonFrames[i] = new Frame(x, out.buttonsTop, BUTTON_SIZE, BUTTON_SIZE);
                x += BUTTON_SIZE + gap;
            }
        }
        out.buttonLabelCenterY = out.buttonsTop + BUTTON_SIZE + BUTTON_LABEL_GAP + BUTTON_LABEL_HEIGHT * 0.5;

        double cardX = bandLeft + CARD_HORIZONTAL_INSET;
        double cardWidth = Math.max(0.0, bandWidth - 2.0 * CARD_HORIZONTAL_INSET);
        double bandRemoval = in.reservesButtonsBand ? 0.0 : BUTTONS_BAND;
        double cardTop = out.buttonsTop + CARD_BELOW_BUTTONS_TOP - bandRemoval;
        Double lastCardBottom = null;
        if (in.leadingCardHeights != null && in.leadingCardHeights.length > 0) {
            out.leadingCardFrames = new Frame[in.leadingCardHeights.length];
            for (int i = 0; i < in.leadingCardHeights.length; i++) {
                Frame frame = new Frame(cardX, cardTop, cardWidth, in.leadingCardHeights[i]);
                out.leadingCardFrames[i] = frame;
                lastCardBottom = frame.maxY();
                cardTop = frame.maxY() + CARD_SPACING;
            }
        }
        if (in.cardRowHeights != null && in.cardRowHeights.length > 0) {
            double height = 0.0;
            for (double rowHeight : in.cardRowHeights) height += rowHeight;
            out.cardFrame = new Frame(cardX, cardTop, cardWidth, height);
            lastCardBottom = out.cardFrame.maxY();
        }
        out.contentBottom = lastCardBottom != null
                ? lastCardBottom + CONTENT_BOTTOM_SPACING
                : out.buttonsTop + BUTTON_SIZE + CONTENT_BOTTOM_SPACING - bandRemoval;
        return out;
    }

    // ProfileCollapse.swift
    public static final double SUCTION_START = 0.0;
    public static final double SUCTION_END = 135.0;
    public static final double RADIUS_EXPONENT = 0.85;
    public static final double TITLE_NAME_OFFSET = -6.8;
    public static final double TITLE_STATUS_OFFSET = 9.9;
    public static final double TITLE_MORPH = 36.0;
    public static final double HEADER_BOTTOM_OFFSET = 26.0;
    public static final double TITLE_MAX_WIDTH_LIMIT = 180.0;

    public static final class CollapseInput {
        public double scroll;
        public double rowCenterY;
        public HeaderLayout header;
        public int nameLineCount = 1;
        public Point nameRestCenter;
        public Frame island;
        public double nameWidth;
        public double titleNameWidth;
        public double statusWidth;
        public double titleStatusWidth;
        public double titleMaxWidth;
        public double titleRoomWidth;
        public Double titleRoomInsetLeft;
        public Double titleRoomInsetRight;
    }

    public static final class Collapse {
        public double suction;
        public Point avatarCenter;
        public double avatarRadius;
        public Frame avatarFrame;
        public double bridgeSoftness;
        public double darkening;
        public double islandShade;
        public double softCopyAlpha;
        public double suctionAlpha;
        public double titleFraction;
        public Point nameCenter;
        public double nameScale;
        public double nameBlockAlpha = 1.0;
        public double titleLineAlpha;
        public double titleLineScale = 1.0;
        public Point statusCenter;
        public double statusScale;
        public double titleShift;
        public double levelFraction;
        public double pillsAlpha;
        public boolean isLevelTappable;
        public double collapsedScroll;
        public double hiddenScroll;
        public double pocketAlpha;
        public boolean usesTitleLine;
    }

    public static double titleScroll(double scroll, double photoShift) {
        return scroll - photoShift;
    }

    public static Collapse collapse(CollapseInput in) {
        HeaderLayout header = in.header;
        double scroll = in.scroll;
        double bandMidX = header.bandMinX + header.bandWidth * 0.5;
        Collapse out = new Collapse();
        Frame rest = header.avatarFrame;
        double restRadius = rest.width * 0.5;
        Point avatarCenter = new Point(rest.midX(), rest.midY() - scroll);
        double avatarRadius = restRadius;
        if (in.island != null) {
            out.suction = ramp(scroll, SUCTION_START, SUCTION_END);
            if (scroll >= 0.0) {
                avatarCenter = new Point(mix(rest.midX(), in.island.midX(), out.suction),
                        mix(rest.midY(), in.island.midY(), out.suction));
            }
            avatarRadius = restRadius * Math.pow(Math.max(0.0, 1.0 - out.suction), RADIUS_EXPONENT);
            out.suctionAlpha = smooth(ramp(scroll, 0.5, 8.0))
                    * (1.0 - smooth(ramp(out.suction, 0.96, 1.0)));
        }
        if (scroll < 0.0) {
            double stretch = -scroll;
            avatarCenter = new Point(rest.midX(), rest.midY() + 0.6 * stretch);
            avatarRadius = restRadius * (1.0 + stretch / 300.0);
        }
        out.avatarCenter = avatarCenter;
        out.avatarRadius = avatarRadius;
        out.avatarFrame = new Frame(avatarCenter.x - avatarRadius, avatarCenter.y - avatarRadius,
                avatarRadius * 2.0, avatarRadius * 2.0);
        out.bridgeSoftness = mix(4.0, 24.0, smooth(ramp(out.suction, 0.05, 0.4)))
                * (1.0 - 0.85 * smooth(ramp(out.suction, 0.7, 1.0)));
        out.darkening = smooth(ramp(out.suction, 0.35, 0.95));
        out.islandShade = smooth(ramp(out.suction, 0.0, 0.3));
        out.softCopyAlpha = smooth(ramp(out.suction, 0.2, 0.7));

        Point nameRest = in.nameRestCenter != null ? in.nameRestCenter
                : new Point(bandMidX, header.nameCenterY);
        double lockY = in.rowCenterY + TITLE_NAME_OFFSET;
        double nameCollapse = nameRest.y - lockY;
        out.titleFraction = smooth(ramp(scroll, nameCollapse - TITLE_MORPH, nameCollapse));
        double t = 1.0 - out.titleFraction;
        double fontRatio = 17.0 / 28.0;
        double scaledWindow = Math.min(in.nameWidth, header.nameMaxWidth) * fontRatio;
        out.usesTitleLine = in.nameLineCount > 1 || scaledWindow > in.titleRoomWidth;
        if (out.usesTitleLine || in.nameWidth <= 0.0) {
            out.nameScale = mix(fontRatio, 1.0, t);
        } else {
            out.nameScale = mix(in.titleNameWidth, in.nameWidth, t) / in.nameWidth;
        }
        double nameX = bandMidX + (nameRest.x - bandMidX) * out.nameScale;
        double nameY = Math.max(nameRest.y - scroll, lockY);
        if (out.usesTitleLine) {
            out.titleLineAlpha = 1.0 - smooth(ramp(t, 0.5, 0.7));
            out.nameBlockAlpha = smooth(ramp(t, 0.3, 0.5));
            out.titleLineScale = out.nameScale / fontRatio;
        }

        double roomMinX;
        double roomMaxX;
        if (in.titleRoomInsetLeft != null && in.titleRoomInsetRight != null) {
            roomMinX = header.bandMinX + in.titleRoomInsetLeft;
            roomMaxX = header.bandMinX + header.bandWidth - in.titleRoomInsetRight;
        } else {
            roomMinX = bandMidX - in.titleRoomWidth * 0.5;
            roomMaxX = bandMidX + in.titleRoomWidth * 0.5;
        }
        double roomWidth = Math.max(0.0, roomMaxX - roomMinX);
        double dockedMarksWidth = 2.0 * Math.abs(bandMidX - nameRest.x) * fontRatio;
        double dockedNameWidth = out.usesTitleLine
                ? Math.min(in.titleNameWidth, in.titleMaxWidth)
                : in.titleNameWidth + dockedMarksWidth;
        double dockedStatusWidth = Math.min(in.titleStatusWidth, roomWidth);
        double dockedHalf = Math.max(dockedNameWidth, dockedStatusWidth) * 0.5;
        double dockedCenterX = roomWidth >= dockedHalf * 2.0
                ? clamp(bandMidX, roomMinX + dockedHalf, roomMaxX - dockedHalf)
                : (roomMinX + roomMaxX) * 0.5;
        out.titleShift = (dockedCenterX - bandMidX) * out.titleFraction;
        out.nameCenter = new Point(nameX + out.titleShift, nameY);

        out.statusScale = in.statusWidth > 0.0
                ? mix(dockedStatusWidth, in.statusWidth, t) / in.statusWidth
                : mix(11.0 / 17.0, 1.0, t);
        boolean hasLevel = header.levelFrame != null;
        out.levelFraction = hasLevel ? smooth(ramp(t, 0.45, 0.95)) : 0.0;
        out.pillsAlpha = t;
        double levelShift = hasLevel ? LEVEL_SHIFT : 0.0;
        double pillShift = header.statusShiftX - levelShift;
        double statusGap = mix(header.statusCenterY - nameRest.y,
                TITLE_STATUS_OFFSET - TITLE_NAME_OFFSET, out.titleFraction);
        out.statusCenter = new Point(bandMidX + out.titleShift + levelShift * out.levelFraction
                + pillShift * out.pillsAlpha, out.nameCenter.y + statusGap);

        // ProfileCollapse.swift:284 keys the shared row's 40 pt push off the Balance pill alone.
        double pillInset = header.balancePillFrame != null ? MUSIC_PUSH : 0.0;
        double contentTop = header.statusCenterY + BUTTONS_BELOW_STATUS + pillInset;
        out.collapsedScroll = Math.max(nameCollapse, contentTop - (in.rowCenterY + HEADER_BOTTOM_OFFSET));
        out.hiddenScroll = header.buttonFrames.length == 0 ? out.collapsedScroll
                : Math.max(out.collapsedScroll, contentTop + CARD_BELOW_BUTTONS_TOP
                        - (in.rowCenterY + HEADER_BOTTOM_OFFSET));
        out.pocketAlpha = smooth(ramp(scroll, out.collapsedScroll, out.collapsedScroll + 20.0));
        out.isLevelTappable = scroll < 30.0;
        return out;
    }

    public static Frame islandRect(Frame cutout, double statusBarHeight, boolean reachesScreenTop,
                                   double bandMinX, double bandWidth) {
        if (!reachesScreenTop || statusBarHeight <= 0.0) return null;
        if (cutout != null) return cutout;
        return new Frame(bandMinX + bandWidth * 0.5 - 63.0, -statusBarHeight, 126.0, statusBarHeight);
    }

    public static double titleRoomWidth(double bandWidth, int rowButtonCount) {
        double reserve = 16.0 + 44.0 + 52.0 * (Math.max(1, rowButtonCount) - 1.0) + 8.0;
        return Math.max(0.0, bandWidth - 2.0 * reserve);
    }

    // ProfileMusicIsland.swift
    public static final double MUSIC_INSET = 14.0;
    public static final double MUSIC_BARS_WIDTH = 8.0;
    public static final double MUSIC_BARS_GAP = 8.0;
    public static final double MUSIC_FONT_SIZE = 12.0;
    public static final int MUSIC_TAP_NONE = 0, MUSIC_TAP_TOGGLE = 1, MUSIC_TAP_START = 2;

    public static int musicTapAction(boolean hasSession, boolean isThisPeer, boolean justScrubbed) {
        if (justScrubbed) return MUSIC_TAP_NONE;
        return hasSession && isThisPeer ? MUSIC_TAP_TOGGLE : MUSIC_TAP_START;
    }

    public static double musicFraction(double timestamp, boolean isPlaying, double generationTimestamp,
                                       double baseRate, double duration, double now) {
        if (!(duration > 0.0) || !Double.isFinite(duration)) return 0.0;
        double position = timestamp;
        if (isPlaying) position += (now - generationTimestamp) * baseRate;
        if (!Double.isFinite(position)) return 0.0;
        return clamp01(position / duration);
    }

    public static String musicPositionText(double fraction, double duration) {
        if (!(duration > 0.0) || !Double.isFinite(duration) || !Double.isFinite(fraction)) return null;
        int seconds = (int) (clamp01(fraction) * duration);
        return (seconds / 60) + ":" + (seconds % 60 < 10 ? "0" : "") + (seconds % 60);
    }

    // ProfilePull.swift
    public static double pullResistance(double distance) {
        double d = Math.max(0.0, distance);
        return 0.55 * d / (1.0 + d / 600.0);
    }

    public static double pullDistance(double stretch) {
        double s = Math.max(0.0, stretch);
        return s / Math.max(0.55 - s / 600.0, 0.000001);
    }

    public enum PhotoToggle { NONE, EXPAND, COLLAPSE }

    public static final class PullStep {
        public final double offset;
        public final PhotoToggle toggle;
        PullStep(double offset, PhotoToggle toggle) { this.offset = offset; this.toggle = toggle; }
    }

    public static final class Pull {
        public static final double EXPAND_DISTANCE = 120.0;
        public static final double COLLAPSE_DISTANCE = -50.0;
        public static final double MAX_START_OVERSCROLL = 300.0;
        private final double start;
        private final double maxOffset;
        private final boolean rubberBandsAtEnd;
        private double top;
        private boolean didToggle;

        public Pull(double startOffset, double maxOffset, boolean rubberBandsAtEnd) {
            this.maxOffset = Math.max(0.0, maxOffset);
            this.rubberBandsAtEnd = rubberBandsAtEnd;
            if (startOffset < 0.0) {
                this.start = -pullDistance(-startOffset);
            } else if (startOffset > maxOffset) {
                this.start = maxOffset + pullDistance(Math.min(startOffset - maxOffset, MAX_START_OVERSCROLL));
            } else {
                this.start = startOffset;
            }
        }

        public double offsetForRaw(double raw, boolean expanded) {
            double scroll = raw - top;
            if (scroll > 0.0) {
                if (expanded) return 0.0;
                if (scroll > maxOffset) {
                    return rubberBandsAtEnd ? maxOffset + pullResistance(scroll - maxOffset) : maxOffset;
                }
                return scroll;
            }
            return -pullResistance(-scroll);
        }

        public PullStep moveTranslation(double translation, boolean expanded) {
            return moveRaw(start - translation, expanded);
        }

        public PullStep moveRaw(double raw, boolean expanded) {
            double offset = offsetForRaw(raw, expanded);
            double pull = -(raw - top);
            PhotoToggle toggle = PhotoToggle.NONE;
            if (!expanded && pull > EXPAND_DISTANCE) {
                toggle = PhotoToggle.EXPAND;
            } else if (expanded && pull < COLLAPSE_DISTANCE) {
                toggle = PhotoToggle.COLLAPSE;
                top = raw;
            }
            if (toggle != PhotoToggle.NONE) didToggle = true;
            return new PullStep(offset, toggle);
        }

        /** velocity is finger velocity in dp/s, positive downward. */
        public PhotoToggle end(double translation, double velocity, double offset, boolean expanded) {
            if (didToggle || (offset > 0.5 && !expanded)) return PhotoToggle.NONE;
            double predicted = (translation - start) + 0.2 * velocity;
            PhotoToggle toggle = PhotoToggle.NONE;
            if (!expanded && predicted > 320.0) toggle = PhotoToggle.EXPAND;
            else if (expanded && predicted < -160.0) toggle = PhotoToggle.COLLAPSE;
            if (toggle != PhotoToggle.NONE) didToggle = true;
            return toggle;
        }
    }

    // ProfilePhoto.swift
    public static double photoGrowth(double expand) {
        double x = Math.max(expand, 0.0);
        return x + 0.8 * x * (1.0 - x) + Math.min(expand, 0.0) * 0.8;
    }

    public static final class PhotoInput {
        public double expand;
        public double scroll;
        public Frame restAvatarFrame;
        public Frame scrolledAvatarFrame;
        public double bandMinX;
        public double bandWidth;
        public double screenCornerRadius;
        public double restStatusCenterY;
        public double cornerFraction = 0.5;
    }

    public static final class PhotoPose {
        public double photoGrowth;
        public Frame photoRect;
        public double topRadius;
        public double bottomRadius;
        public double tail;
        public double overPhoto;
        public double contentShift;
        public boolean isShown;
    }

    public static PhotoPose photo(PhotoInput in) {
        PhotoPose out = new PhotoPose();
        double expand = in.expand;
        double clamped = clamp01(expand);
        double stretch = Math.max(0.0, -in.scroll);
        boolean scrolledOn = in.scroll > 0.0 && in.scrolledAvatarFrame != null;
        out.photoGrowth = scrolledOn ? Math.max(0.0, photoGrowth(expand)) : photoGrowth(expand);
        Frame rest = in.restAvatarFrame;
        double diameter = rest.width * (1.0 + stretch / 300.0);
        double circleCenterY = rest.midY() + 0.6 * stretch;
        Frame circle = new Frame(rest.midX() - diameter * 0.5, circleCenterY - diameter * 0.5,
                diameter, diameter);
        double scrolled = Math.max(0.0, in.scroll);
        if (scrolled > 0.0 && in.scrolledAvatarFrame != null) circle = in.scrolledAvatarFrame;
        double side = in.bandWidth + stretch;
        Frame square = new Frame(in.bandMinX - stretch * 0.5, -scrolled, side, side);
        double width = mix(circle.width, square.width, out.photoGrowth);
        out.photoRect = new Frame(mix(circle.x, square.x, out.photoGrowth),
                mix(circle.y, square.y, out.photoGrowth), width, width);
        double radius = width * clamp(in.cornerFraction, 0.0, 0.5);
        out.bottomRadius = radius * (1.0 - clamped);
        out.topRadius = mix(radius, Math.min(radius, in.screenCornerRadius), clamped);
        out.tail = smooth(ramp(clamped, 0.05, 0.55));
        out.overPhoto = smooth(ramp(out.photoGrowth, 0.72, 0.98));
        out.contentShift = ((in.bandWidth + 19.0) - in.restStatusCenterY) * expand;
        out.isShown = Math.abs(expand) > 0.0005;
        return out;
    }

    public static boolean photoExpansionFits(double width, double height, double bandWidth) {
        return width <= height && height - (bandWidth + 119.0) >= 44.0;
    }

    public static double suctionVisibility(double growth, boolean photoShown) {
        return photoShown ? 1.0 - smooth(ramp(growth, 0.0, 0.25)) : 1.0;
    }

    // NavigationTransitionSpring.swift: exact damped-oscillator solution, mass 1.
    public static final class Spring {
        public final double response;
        public final double dampingRatio;
        public double value;
        public double velocity;
        public double target;
        public boolean running;

        public Spring(double response, double bounce) {
            this.response = response;
            this.dampingRatio = bounce >= 0.0 ? (bounce == 0.0 ? 1.0 : 1.0 - bounce) : 1.0 / (1.0 + bounce);
        }

        public void set(double value) {
            this.value = this.target = value;
            this.velocity = 0.0;
            this.running = false;
        }

        public void animateTo(double target) {
            this.target = target;
            this.running = true;
        }

        public void animateTo(double target, double velocity) {
            this.velocity = velocity;
            animateTo(target);
        }

        /** Advances by at most 0.05 s, like ProfileMotion.maximumStep. */
        public boolean step(double dt, double epsilon, boolean reduceMotion) {
            if (!running) return false;
            double time = clamp(dt, 0.0, 0.05);
            double zeta = reduceMotion ? 1.0 : dampingRatio;
            double omega = 2.0 * Math.PI / response;
            double x0 = value - target;
            if (zeta < 1.0) {
                double omegaD = omega * Math.sqrt(1.0 - zeta * zeta);
                double decay = Math.exp(-zeta * omega * time);
                double a = x0;
                double b = (velocity + zeta * omega * x0) / omegaD;
                double cosine = Math.cos(omegaD * time);
                double sine = Math.sin(omegaD * time);
                double x = decay * (a * cosine + b * sine);
                velocity = decay * ((b * omegaD - zeta * omega * a) * cosine
                        - (a * omegaD + zeta * omega * b) * sine);
                value = target + x;
            } else {
                double decay = Math.exp(-omega * time);
                double a = x0;
                double b = velocity + omega * x0;
                value = target + (a + b * time) * decay;
                velocity = (b - omega * (a + b * time)) * decay;
            }
            if (Math.abs(value - target) < epsilon && Math.abs(velocity) < epsilon * 20.0) {
                set(target);
            }
            return true;
        }
    }

    /** NavigationTransitionSpring.advance without a dt clamp or rest snapping: returns {value, velocity}. */
    public static double[] advanceSpring(double value, double velocity, double target,
                                         double duration, double bounce, double dt) {
        double zeta = bounce >= 0.0 ? (bounce == 0.0 ? 1.0 : 1.0 - bounce) : 1.0 / (1.0 + bounce);
        double omega = 2.0 * Math.PI / duration;
        double x0 = value - target;
        if (zeta < 1.0) {
            double omegaD = omega * Math.sqrt(1.0 - zeta * zeta);
            double decay = Math.exp(-zeta * omega * dt);
            double a = x0;
            double b = (velocity + zeta * omega * x0) / omegaD;
            double cosine = Math.cos(omegaD * dt), sine = Math.sin(omegaD * dt);
            double x = decay * (a * cosine + b * sine);
            double v = decay * ((b * omegaD - zeta * omega * a) * cosine
                    - (a * omegaD + zeta * omega * b) * sine);
            return new double[]{target + x, v};
        }
        double decay = Math.exp(-omega * dt);
        double a = x0;
        double b = velocity + omega * x0;
        return new double[]{target + (a + b * dt) * decay, (b - omega * (a + b * dt)) * decay};
    }

    // ProfileScrollSnap.swift / ProfilePageRelease.swift
    public enum ReleaseKind { FREE, STOP, RETURN_TO_TOP, RETURN_TO_END, SETTLE, DECELERATE }

    public static final class Release {
        public final ReleaseKind kind;
        public final double target;
        Release(ReleaseKind kind, double target) { this.kind = kind; this.target = target; }
    }

    public static Release scrollSnap(double offset, double velocity, double proposedTarget,
                                     double collapsedScroll, double hiddenScroll,
                                     Double pinnedOffset, double maxOffset, boolean settles) {
        double max = Math.max(0.0, maxOffset);
        double position = clamp(settles ? offset + 0.2 * velocity : proposedTarget, 0.0, max);
        if (settles && pinnedOffset != null && pinnedOffset < hiddenScroll
                && offset < pinnedOffset && position >= pinnedOffset) {
            return new Release(ReleaseKind.DECELERATE, Math.min(pinnedOffset, max));
        }
        Release result = snapAt(position, settles, collapsedScroll, hiddenScroll, pinnedOffset, max);
        if (result == null && settles) {
            result = snapAt(clamp(proposedTarget, 0.0, max), true,
                    collapsedScroll, hiddenScroll, pinnedOffset, max);
        }
        return result;
    }

    private static Release snapAt(double position, boolean settles, double collapsedScroll,
                                  double hiddenScroll, Double pinnedOffset, double maxOffset) {
        if (position < hiddenScroll) {
            double target = position < collapsedScroll * 0.5 ? 0.0 : Math.min(hiddenScroll, maxOffset);
            return new Release(settles ? ReleaseKind.SETTLE : ReleaseKind.DECELERATE, target);
        }
        if (pinnedOffset != null && Math.abs(position - pinnedOffset) < 32.0) {
            return new Release(ReleaseKind.DECELERATE, pinnedOffset);
        }
        return null;
    }

    public static Release pageRelease(double offset, double velocity, double projectedRest,
                                      double maxOffset, boolean held, boolean photoExpanded,
                                      boolean snaps, double collapsedScroll, double hiddenScroll,
                                      Double pinnedOffset, boolean scrollsPastEnd) {
        double max = Math.max(0.0, maxOffset);
        boolean plain = offset >= 0.0 && (offset <= max + 0.5 || scrollsPastEnd) && !photoExpanded;
        if (held && !plain) {
            if (offset < -0.5) return new Release(ReleaseKind.RETURN_TO_TOP, 0.0);
            if (offset > max + 0.5) return new Release(ReleaseKind.RETURN_TO_END, max);
            return new Release(ReleaseKind.STOP, offset);
        }
        if (!snaps) return new Release(ReleaseKind.FREE, projectedRest);
        if (scrollsPastEnd) {
            if (projectedRest > max + 0.5) return new Release(ReleaseKind.FREE, projectedRest);
            if (offset > max + 0.5) {
                if (projectedRest >= max - 0.5) return new Release(ReleaseKind.FREE, projectedRest);
                offset = max;
            }
        }
        Release snap = scrollSnap(offset, velocity, projectedRest, collapsedScroll,
                hiddenScroll, pinnedOffset, max, offset < hiddenScroll);
        return snap != null ? snap : new Release(ReleaseKind.FREE, projectedRest);
    }

    // ProfileBackdrop.swift / ProfileCardStyle.swift
    public static final class Rgb {
        public final double r, g, b;
        public Rgb(double r, double g, double b) { this.r = r; this.g = g; this.b = b; }
        public static Rgb rgb24(int color) {
            return new Rgb(((color >> 16) & 255) / 255.0, ((color >> 8) & 255) / 255.0, (color & 255) / 255.0);
        }
        public Rgb mix(Rgb other, double t) {
            return new Rgb(IosgramProfileV2Model.mix(r, other.r, t),
                    IosgramProfileV2Model.mix(g, other.g, t),
                    IosgramProfileV2Model.mix(b, other.b, t));
        }
        public Rgb overlay(Rgb source, double amount) {
            return new Rgb(overlayChannel(r, source.r, amount), overlayChannel(g, source.g, amount),
                    overlayChannel(b, source.b, amount));
        }
        private static double overlayChannel(double base, double source, double amount) {
            double overlaid = base < 0.5 ? 2.0 * base * source : 1.0 - 2.0 * (1.0 - base) * (1.0 - source);
            return base + (overlaid - base) * amount;
        }
        public double luminance() {
            return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b);
        }
        private static double linear(double c) {
            return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
        public double lightness() {
            double y = luminance();
            return y > 0.008856 ? 116.0 * Math.pow(y, 1.0 / 3.0) - 16.0 : 903.3 * y;
        }
        public double saturation() {
            double high = Math.max(r, Math.max(g, b));
            double low = Math.min(r, Math.min(g, b));
            return high > 0.0 ? (high - low) / high : 0.0;
        }
        public double contrast(Rgb other) {
            double a = luminance(), b = other.luminance();
            return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
        }
        public int toArgb(double alpha) {
            return ((int) Math.round(clamp01(alpha) * 255.0) << 24)
                    | ((int) Math.round(clamp01(r) * 255.0) << 16)
                    | ((int) Math.round(clamp01(g) * 255.0) << 8)
                    | (int) Math.round(clamp01(b) * 255.0);
        }
    }

    public static final Rgb WHITE = new Rgb(1, 1, 1);
    public static final Rgb BLACK = new Rgb(0, 0, 0);

    public static final class Gradient {
        public final Rgb top, mid, bottom;
        public Gradient(Rgb center, Rgb edge) {
            top = new Rgb(center.r * 0.915, center.g * 0.915, center.b * 0.915);
            mid = top.mix(edge, 0.75);
            bottom = edge;
        }
        public Rgb atY(double y) {
            if (y <= 0.0) return top;
            if (y <= 306.0) return top.mix(mid, y / 306.0);
            if (y <= 437.0) return mid.mix(bottom, (y - 306.0) / 131.0);
            return bottom;
        }
    }

    public static final class CardStyle {
        public final double darken, shade, lift, separatorAlpha;
        public final Rgb label, value, card;
        CardStyle(double darken, double shade, double lift, Rgb label, Rgb card) {
            this.darken = darken;
            this.shade = shade;
            this.lift = lift;
            this.label = label;
            this.value = WHITE;
            this.separatorAlpha = 0.15;
            this.card = card;
        }
        private static Rgb cardColor(Rgb background, double darken, double shade, double lift) {
            return background.overlay(BLACK, darken).mix(BLACK, shade).mix(WHITE, lift);
        }
    }

    public static CardStyle cardStyle(Rgb edge) {
        double lightness = edge.lightness();
        double darken, shade, lift;
        if (lightness < 26.0) {
            darken = shade = 0.0;
            lift = 0.06;
        } else {
            double x = clamp01((lightness - 52.0) / 14.0);
            double t = x * x * (3.0 - 2.0 * x);
            darken = 0.12;
            shade = (0.1 + 0.08 * t) * 0.6;
            lift = 0.0;
        }
        Rgb card = CardStyle.cardColor(edge, darken, shade, lift);
        Rgb soft = card.overlay(WHITE, 1.0).overlay(WHITE, 0.5);
        Rgb label = soft;
        for (double k = 0.0; (label.saturation() > 0.3 || label.contrast(card) < 3.5) && k < 0.7;) {
            k += 0.02;
            label = soft.mix(WHITE, k);
        }
        return new CardStyle(darken, shade, lift, label, card);
    }

    public static boolean pageIsPlain(boolean colorful, boolean tabsPinned) {
        return !colorful && tabsPinned;
    }

    public static boolean shownLookIsColorful(boolean colorful, boolean tabsPinned, boolean onChatTab) {
        return colorful && !(tabsPinned && onChatTab);
    }

    public static double chatWallpaperReveal(boolean tabsPinned, boolean onChatTab,
                                             double swipeFraction, boolean neighbourIsChat) {
        if (!tabsPinned) return 0.0;
        return mix(onChatTab ? 1.0 : 0.0, neighbourIsChat ? 1.0 : 0.0, clamp01(swipeFraction));
    }

    // ProfileMusicIsland.swift / ProfileMusicClub.swift
    public static double[] musicBarTargets(boolean playing, double bass, double beat,
                                           double energy, double step) {
        if (!playing) return new double[]{12.0, 8.0, 4.0};
        return new double[]{
                clamp(4.0 + 8.0 * bass, 2.0, 12.0),
                clamp(4.0 + 8.0 * Math.min(0.35 * energy + 0.8 * beat, 1.0), 2.0, 12.0),
                clamp(4.0 + 8.0 * energy * (0.55 + 0.45 * Math.sin(Math.PI * step)), 2.0, 12.0)
        };
    }

    public static double musicSeek(double startFraction, double translation, double islandWidth, double duration) {
        double fraction = islandWidth > 0.0 ? startFraction + translation / islandWidth : startFraction;
        return clamp01(fraction) * Math.max(0.0, duration);
    }

    public static double giftOrbitsGoneScroll() { return 0.72 * SUCTION_END; }

    public static double musicGroove(double club, double shown, double expand, double scroll) {
        double photo = smooth(ramp(clamp01(expand), 0.05, 0.6));
        double gone = giftOrbitsGoneScroll();
        double scrolled = smooth(ramp(scroll, gone * 0.5, gone));
        return Math.max(0.0, club) * clamp01(shown) * (1.0 - photo) * (1.0 - scrolled);
    }

    public static double avatarPulseScale(double ripple, double groove, boolean reduceMotion) {
        return reduceMotion || groove <= 0.001 ? 1.0 : 1.0 + 0.05 * ripple * groove;
    }

    // ProfileSuctionShape.swift: suction, islandSpread, avatarAngle, islandHandle, avatarHandle.
    private static final double[][] SUCTION_NECK = {
            {0.0, 0, 0, 0, 0}, {0.298, 0, 0, 0, 0},
            {0.299, .699, .525, .925, .600}, {0.304, .703, .551, .725, .575},
            {0.309, .707, .576, .650, .525}, {0.319, .739, .623, .450, .600},
            {0.35, .977, .747, .350, .725}, {0.4, 1.218, .892, .425, .700},
            {0.45, 1.357, 1.008, .450, .675}, {0.5, 1.442, 1.134, .425, .650},
            {0.55, 1.511, 1.274, .400, .625}, {0.6, 1.683, 1.434, .425, .675},
            {0.65, 1.844, 1.627, .500, .775}, {0.7, 1.994, 1.877, .575, .950},
            {0.75, 2.076, 2.160, .825, 1.225}, {0.8, 2.117, 2.478, .975, 1.100},
            {0.85, 2.173, 3.142, 1.200, 1.075}, {1.0, 2.173, 3.142, 1.200, 1.075}
    };

    /** Returns {islandSpread, avatarAngle, islandHandle, avatarHandle}; out.length must be 4. */
    public static void suctionNeck(double suction, double[] out) {
        double s = clamp01(suction);
        int upper = 0;
        while (upper < SUCTION_NECK.length && SUCTION_NECK[upper][0] < s) upper++;
        if (upper <= 0) {
            System.arraycopy(SUCTION_NECK[0], 1, out, 0, 4);
            return;
        }
        if (upper >= SUCTION_NECK.length) upper = SUCTION_NECK.length - 1;
        double[] lo = SUCTION_NECK[upper - 1], hi = SUCTION_NECK[upper];
        double t = (s - lo[0]) / Math.max(0.0001, hi[0] - lo[0]);
        for (int i = 0; i < 4; i++) out[i] = mix(lo[i + 1], hi[i + 1], t);
    }

    /** LokiRng(123, 0, 0), used by the 13.3 five-by-six header pattern. */
    public static float[] patternIconScales() {
        float[] scales = new float[30];
        int seed = 123 * 1099087573;
        int z1 = taus(seed, 13, 19, 12, 0x19999999);
        int z2 = taus(seed, 2, 25, 4, 0xfffffff8);
        int z3 = taus(seed, 3, 11, 17, 0x199997d8);
        int r1 = z1 ^ z2 ^ z3 ^ (1664525 * seed + 1013904223);
        for (int round = 0; round < 2; round++) {
            z1 = taus(r1, 13, 19, 12, 0x19999999);
            z2 = taus(r1, 2, 25, 4, 0xfffffff8);
            z3 = taus(r1, 3, 11, 17, 0x199997d8);
            r1 = z1 ^ z2 ^ z3 ^ (1664525 * r1 + 1013904223);
        }
        float state = ((float) (r1 & 0xffffffffL)) * 2.3283064365387e-10f;
        for (int i = 0; i < scales.length; i++) {
            scales[i] = 0.7f + state * 0.3f;
            int hashed = (int) ((long) (state * 1099087573.0f) & 0xffffffffL);
            z1 = taus(hashed, 13, 19, 12, 0x19999999);
            z2 = taus(hashed, 2, 25, 4, 0xfffffff8);
            z3 = taus(hashed, 3, 11, 17, 0x199997d8);
            int bits = z1 ^ z2 ^ z3 ^ (1664525 * hashed + 1013904223);
            state = ((float) (bits & 0xffffffffL)) * 2.3283064365387e-10f;
        }
        return scales;
    }

    private static int taus(int z, int s1, int s2, int s3, int mask) {
        int b = ((z << s1) ^ z) >>> s2;
        return ((z & mask) << s3) ^ b;
    }

    public static double contentOffsetAfterRelayout(double offset, Double previousPinned,
                                                     Double pinned, double maxOffset) {
        if (previousPinned != null && pinned != null && offset >= previousPinned - 0.5) return pinned;
        return clamp(offset, 0.0, Math.max(0.0, maxOffset));
    }

    // -------------------------------------------------------------------------
    // Telegram-iOS 13.5 (4334a02) ProfileBackdrop / ProfileHeaderColorFade
    // -------------------------------------------------------------------------
    public static final double BAR_TEXT_KEY_INSET = 12.0;
    public static final double BAR_SECTION_SPACING = 12.0;
    public static final double HEADER_COLOR_FADE_SIGMA = 24.0;
    public static final double HEADER_COLOR_FADE_MIDDLE_BELOW = 24.0;
    public static final int HEADER_COLOR_FADE_STOP_COUNT = 13;

    /** Complementary error function (Abramowitz & Stegun 7.1.26, |err| < 1.5e-7). */
    public static double erfc(double x) {
        double z = Math.abs(x);
        double t = 1.0 / (1.0 + 0.5 * z);
        double poly = -z * z - 1.26551223
                + t * (1.00002368
                + t * (0.37409196
                + t * (0.09678418
                + t * (-0.18628806
                + t * (0.27886807
                + t * (-1.13520398
                + t * (1.48851587
                + t * (-0.82215223
                + t * 0.17087277))))))));
        double ans = t * Math.exp(poly);
        return x >= 0.0 ? ans : 2.0 - ans;
    }

    /** iOS 13.5 ProfileHeaderColorFade alpha at y (dp) for a header fading into the page. */
    public static double headerColorFadeAlpha(double y, double firstCardMinY) {
        double middleY = firstCardMinY + HEADER_COLOR_FADE_MIDDLE_BELOW;
        double startY = middleY - 3.0 * HEADER_COLOR_FADE_SIGMA;
        double endY = middleY + 3.0 * HEADER_COLOR_FADE_SIGMA;
        if (y <= startY) return 1.0;
        if (y >= endY) return 0.0;
        double u = (y - middleY) / (HEADER_COLOR_FADE_SIGMA * Math.sqrt(2.0));
        return clamp01(0.5 * erfc(u));
    }

    /** Normalized [0..1] alpha stops over [middleY - 3*sigma, middleY + 3*sigma] (endpoints forced 1 and 0). */
    public static float[] headerColorFadeStops(int count) {
        int n = Math.max(2, count);
        float[] alphas = new float[n];
        double half = 3.0 * HEADER_COLOR_FADE_SIGMA;
        double inv = 1.0 / (HEADER_COLOR_FADE_SIGMA * Math.sqrt(2.0));
        for (int i = 0; i < n; i++) {
            double t = (double) i / (double) (n - 1);
            if (i == 0) alphas[i] = 1.0f;
            else if (i == n - 1) alphas[i] = 0.0f;
            else {
                double offset = -half + 2.0 * half * t;
                alphas[i] = (float) clamp01(0.5 * erfc(offset * inv));
            }
        }
        return alphas;
    }

    /** iOS 13.5 profileHeaderColorPresence(collapseProgress): 1 up to 0.4, smooths to 0 by 0.9. */
    public static double headerColorPresence(double collapseProgress) {
        return 1.0 - smooth(clamp01((collapseProgress - 0.4) / 0.5));
    }

    /** Hysteresis latch switching header chrome from coloured to standard (0.50 leave / 0.62 return). */
    public static final class HeaderColorLatch {
        public static final double LEAVE = 0.50;
        public static final double RETURN = 0.62;
        private boolean left;

        public boolean hasLeft() { return left; }

        public boolean update(double presence) {
            if (!left && presence <= LEAVE) left = true;
            else if (left && presence > RETURN) left = false;
            return left;
        }

        public void reset() { left = false; }
    }

    /** Peer-kind pane action button set latch (1.0 enter / 0.5 leave). */
    public static final class PaneSetLatch {
        public static final double ENTER = 1.0;
        public static final double LEAVE = 0.5;
        private boolean expanded;

        public boolean isExpanded() { return expanded; }

        public boolean update(double progress) {
            if (!expanded && progress >= ENTER - 1e-4) expanded = true;
            else if (expanded && progress < LEAVE) expanded = false;
            return expanded;
        }

        public void reset() { expanded = false; }
    }

    public static Rgb clubDimmed(Rgb color, double night) {
        return color.mix(BLACK, 0.5 * clamp01(night));
    }

    public static double clubNeonGlow(double glow, double night) {
        double n = clamp01(night);
        return glow * (1.0 + 1.3 * n) + 0.25 * n;
    }

    public static double clubDuration(boolean isOn) {
        return isOn ? 0.9 : 0.6;
    }

    /** ProfileGiftOrbits.swift profileShowsGiftOrbits: user, secretChat, myProfile, channel only. */
    public static boolean showsGiftOrbits(boolean isUser, boolean isSecretChat, boolean isMyProfile,
                                          boolean isChannel, boolean isBot, boolean isGroup,
                                          boolean isSavedMessages) {
        if (isSavedMessages || isBot || isGroup) return false;
        return isMyProfile || isSecretChat || isChannel || isUser;
    }
}
