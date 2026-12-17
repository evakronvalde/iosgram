package org.telegram.ui.iosgram;

/** Pure-Java checks mirrored from Telegram iOS 13.3 ProfileModel tests. No Android runtime required. */
public final class ProfileV2ModelVerificationTest {
    private static int checks;

    private static void eq(double actual, double expected, double tolerance, String label) {
        checks++;
        if (!(Math.abs(actual - expected) <= tolerance)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private static void yes(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError(label);
    }

    private static IosgramProfileV2Model.HeaderInput headerInput() {
        IosgramProfileV2Model.HeaderInput i = new IosgramProfileV2Model.HeaderInput();
        i.width = 402;
        i.rowCenterY = 86;
        i.nameLineCount = 1;
        i.hasLevel = true;
        i.buttonCount = 4;
        i.cardRowHeights = new double[]{64, 64, 64, 64};
        i.statusWidth = 150;
        return i;
    }

    private static IosgramProfileV2Model.CollapseInput collapseInput(double scroll) {
        IosgramProfileV2Model.HeaderInput h = headerInput();
        IosgramProfileV2Model.HeaderLayout header = IosgramProfileV2Model.headerLayout(h);
        IosgramProfileV2Model.CollapseInput i = new IosgramProfileV2Model.CollapseInput();
        i.scroll = scroll;
        i.rowCenterY = 86;
        i.header = header;
        i.nameRestCenter = new IosgramProfileV2Model.Point(201, header.nameCenterY);
        i.island = new IosgramProfileV2Model.Frame(153.7, 14.0, 94.7, 36.7);
        i.nameWidth = 200;
        i.titleNameWidth = 120;
        i.statusWidth = 150;
        i.titleStatusWidth = 97;
        i.titleMaxWidth = 180;
        i.titleRoomWidth = 266;
        return i;
    }

    private static void header() {
        IosgramProfileV2Model.HeaderInput i = headerInput();
        IosgramProfileV2Model.HeaderLayout l = IosgramProfileV2Model.headerLayout(i);
        eq(l.avatarFrame.x, 141, 0, "avatar x");
        eq(l.avatarFrame.y, 76, 0, "avatar y");
        eq(l.avatarFrame.width, 120, 0, "avatar size");
        eq(l.nameCenterY, 221, 0, "name center");
        eq(l.nameMaxWidth, 354, 0, "name width");
        eq(l.statusCenterY, 251, 0, "status center");
        eq(l.statusShiftX, 14, 0, "level shift");
        eq(l.buttonFrames[0].x, 48, 0, "four-button margin");
        eq(l.buttonFrames[0].y, 278, 0, "buttons top");
        eq(l.buttonFrames[1].x, 132, 0, "four-button pitch");
        eq(l.buttonFrames[3].maxX(), 354, 0, "four-button end");
        eq(l.cardFrame.y, 377, 0, "card top");
        eq(l.contentBottom, 657, 0, "content bottom");

        i.nameLineCount = 2;
        l = IosgramProfileV2Model.headerLayout(i);
        eq(l.nameCenterY, 238, 0, "two-line name");
        eq(l.statusCenterY, 285, 0, "two-line status");
        eq(l.cardFrame.y, 411, 0, "two-line card");

        i = headerInput();
        i.buttonCount = 3;
        eq(IosgramProfileV2Model.headerLayout(i).buttonFrames[0].x, 78, 0, "three-button margin");
        i.buttonCount = 5;
        l = IosgramProfileV2Model.headerLayout(i);
        eq(l.buttonFrames[0].x, 24, 0, "five-button margin");
        eq(l.buttonFrames[4].maxX(), 378, 0, "five-button end");

        for (int width = 300; width <= 402; width++) {
            for (int count = 3; count <= 5; count++) {
                i = headerInput();
                i.width = width;
                i.buttonCount = count;
                l = IosgramProfileV2Model.headerLayout(i);
                double half = l.buttonColumnWidth * 0.5;
                for (int n = 1; n < count; n++) {
                    yes(l.buttonFrames[n - 1].midX() + half <= l.buttonFrames[n].midX() - half + .001,
                            "non-overlapping action columns");
                }
            }
        }

        i = headerInput();
        i.musicIslandWidth = 300;
        i.balancePillSize = new IosgramProfileV2Model.Size(150, 20);
        l = IosgramProfileV2Model.headerLayout(i);
        eq(l.musicIslandFrame.x, 16, 0, "music gives way x");
        eq(l.musicIslandFrame.width, 212, 0, "music gives way width");
        eq(l.balancePillFrame.maxX(), 386, 0, "balance end");
        eq(l.cardFrame.y, 417, 0, "music row push");

        i = headerInput();
        i.buttonCount = 0;
        i.reservesButtonsBand = false;
        eq(IosgramProfileV2Model.headerLayout(i).cardFrame.y, 298, 0, "own profile removes button band");
    }

    private static void collapse() {
        IosgramProfileV2Model.Collapse c = IosgramProfileV2Model.collapse(collapseInput(0));
        eq(c.avatarCenter.x, 201, 0, "rest avatar x");
        eq(c.avatarCenter.y, 136, 0, "rest avatar y");
        eq(c.avatarRadius, 60, 0, "rest radius");
        eq(c.statusCenter.x, 215, 0, "rest level-centered status");
        eq(c.collapsedScroll, 166, .001, "collapsed stop");
        eq(c.hiddenScroll, 265, .001, "hidden stop");

        c = IosgramProfileV2Model.collapse(collapseInput(67.5));
        eq(c.suction, .5, .0001, "half suction");
        eq(c.avatarCenter.x, 201.025, .001, "half avatar x");
        eq(c.avatarCenter.y, 84.175, .001, "half avatar y");
        eq(c.avatarRadius, 33.287, .01, "suction exponent");
        eq(c.darkening, .15625, .0001, "darkening ramp");

        c = IosgramProfileV2Model.collapse(collapseInput(123.8));
        eq(c.titleFraction, .5, .0001, "title halfway");
        eq(c.nameCenter.y, 97.2, .001, "title y");
        eq(c.nameScale, .8, .0001, "title scale");
        eq(c.statusScale, 123.5 / 150.0, .0001, "status scale");

        c = IosgramProfileV2Model.collapse(collapseInput(-60));
        eq(c.avatarCenter.y, 172, 0, "stretch follow");
        eq(c.avatarRadius, 72, .0001, "stretch growth");
        eq(c.nameCenter.y, 281, 0, "stretch title");

        IosgramProfileV2Model.Frame island = IosgramProfileV2Model.islandRect(null, 54, true, 0, 402);
        eq(island.y, -54, 0, "fallback island stays offscreen");
        eq(island.width, 126, 0, "fallback island width");
    }

    private static void pullAndPhoto() {
        eq(IosgramProfileV2Model.pullResistance(120), 55, .0001, "resistance 120");
        eq(IosgramProfileV2Model.pullResistance(600), 165, .0001, "resistance 600");
        eq(IosgramProfileV2Model.pullDistance(IosgramProfileV2Model.pullResistance(100)), 100, .0001, "inverse resistance");

        IosgramProfileV2Model.Pull p = new IosgramProfileV2Model.Pull(0, 400, false);
        yes(p.moveTranslation(121, false).toggle == IosgramProfileV2Model.PhotoToggle.EXPAND, "expand at 120 pull");
        eq(p.moveTranslation(150, true).offset, -IosgramProfileV2Model.pullResistance(150), .0001, "expanded stretch");
        yes(p.moveTranslation(-51, true).toggle == IosgramProfileV2Model.PhotoToggle.COLLAPSE, "collapse at -50");
        eq(p.moveTranslation(-52, false).offset, 1, .0001, "continuous scroll after collapse");
        eq(p.moveTranslation(-251, false).offset, 200, .0001, "one-pan scroll");
        eq(p.moveTranslation(-600, false).offset, 400, .0001, "pinned clamp");

        p = new IosgramProfileV2Model.Pull(0, 1000, true);
        IosgramProfileV2Model.PullStep s = p.moveTranslation(60, false);
        yes(p.end(60, 1400, s.offset, false) == IosgramProfileV2Model.PhotoToggle.EXPAND, "projected fling expands");

        IosgramProfileV2Model.PhotoInput pi = new IosgramProfileV2Model.PhotoInput();
        pi.expand = .5;
        pi.restAvatarFrame = new IosgramProfileV2Model.Frame(141, 76, 120, 120);
        pi.bandWidth = 402;
        pi.screenCornerRadius = 62;
        pi.restStatusCenterY = 251;
        IosgramProfileV2Model.PhotoPose pose = IosgramProfileV2Model.photo(pi);
        eq(pose.photoGrowth, .7, .0001, "leading photo growth");
        eq(pose.photoRect.x, 42.3, .001, "photo x");
        eq(pose.photoRect.y, 22.8, .001, "photo y");
        eq(pose.photoRect.width, 317.4, .001, "photo side");
        eq(pose.tail, .972, .0001, "photo tail");
        eq(pose.contentShift, 85, .001, "photo shift");
        pi.expand = 1;
        eq(IosgramProfileV2Model.photo(pi).contentShift, 170, .001, "expanded shift");
        yes(IosgramProfileV2Model.photoExpansionFits(402, 874, 402), "portrait expansion fits");
        yes(!IosgramProfileV2Model.photoExpansionFits(540, 620, 540), "short screen declines expansion");
    }

    private static void springsAndRelease() {
        IosgramProfileV2Model.Spring one = new IosgramProfileV2Model.Spring(.45, 0);
        IosgramProfileV2Model.Spring many = new IosgramProfileV2Model.Spring(.45, 0);
        one.animateTo(1, 2.0);
        many.animateTo(1, 2.0);
        one.step(.05, .0005, false);
        for (int i = 0; i < 5; i++) many.step(.01, .0005, false);
        eq(one.value, many.value, 1e-10, "spring is frame-split independent");
        eq(one.velocity, many.velocity, 1e-10, "spring velocity is frame-split independent");

        IosgramProfileV2Model.Release r = IosgramProfileV2Model.pageRelease(
                40, 500, 180, 600, false, false, true, 166, 265, 500.0, true);
        yes(r.kind == IosgramProfileV2Model.ReleaseKind.SETTLE, "header release settles");
        eq(r.target, 265, 0, "projected release chooses hidden stop");
        r = IosgramProfileV2Model.pageRelease(
                480, 0, 490, 600, false, false, true, 166, 265, 500.0, true);
        yes(r.kind == IosgramProfileV2Model.ReleaseKind.DECELERATE, "near-pin release glides");
        eq(r.target, 500, 0, "pin target");
    }

    private static void appearanceAndMusic() {
        IosgramProfileV2Model.Rgb edge = IosgramProfileV2Model.Rgb.rgb24(0x9662D4);
        IosgramProfileV2Model.CardStyle style = IosgramProfileV2Model.cardStyle(edge);
        eq(style.darken, .12, 1e-9, "card overlay");
        eq(style.shade, .06, 1e-9, "card shade");
        yes(style.label.contrast(style.card) >= 3.5, "card label contrast");
        yes(style.label.saturation() <= .3 + 1e-9, "card label saturation");
        eq(IosgramProfileV2Model.WHITE.contrast(IosgramProfileV2Model.BLACK), 21, 1e-6, "WCAG contrast");
        IosgramProfileV2Model.Gradient g = new IosgramProfileV2Model.Gradient(
                IosgramProfileV2Model.Rgb.rgb24(0xCA70C6), edge);
        eq(g.atY(0).r, g.top.r, 0, "top stop");
        eq(g.atY(306).g, g.mid.g, 1e-10, "middle stop");
        eq(g.atY(900).b, g.bottom.b, 0, "edge continuation");
        yes(!IosgramProfileV2Model.pageIsPlain(true, true), "color stays while pinned");
        yes(!IosgramProfileV2Model.shownLookIsColorful(true, true, true), "chat tab reveals wallpaper");

        double[] bars = IosgramProfileV2Model.musicBarTargets(false, 1, 1, 1, 0);
        eq(bars[0], 12, 0, "rest play triangle 1");
        eq(bars[1], 8, 0, "rest play triangle 2");
        eq(bars[2], 4, 0, "rest play triangle 3");
        eq(IosgramProfileV2Model.musicSeek(.5, 50, 200, 180), 135, .0001, "release seek mapping");

        double[] neck = new double[4];
        IosgramProfileV2Model.suctionNeck(.5, neck);
        eq(neck[0], 1.442, 1e-9, "13.3 suction neck spread");
        eq(neck[1], 1.134, 1e-9, "13.3 suction neck angle");
    }

    private static void extraSwiftVectors() {
        // ProfileCollapseTests: two-line name and Balance pill collapsed stops.
        IosgramProfileV2Model.CollapseInput twoLines = collapseInput(0);
        IosgramProfileV2Model.HeaderInput h = headerInput();
        h.nameLineCount = 2;
        twoLines.header = IosgramProfileV2Model.headerLayout(h);
        twoLines.nameLineCount = 2;
        twoLines.nameRestCenter = new IosgramProfileV2Model.Point(201, twoLines.header.nameCenterY);
        eq(IosgramProfileV2Model.collapse(twoLines).collapsedScroll, 200.0, .001, "two-line collapsed stop");

        IosgramProfileV2Model.CollapseInput balance = collapseInput(0);
        h = headerInput();
        h.balancePillSize = new IosgramProfileV2Model.Size(120, 24);
        balance.header = IosgramProfileV2Model.headerLayout(h);
        eq(IosgramProfileV2Model.collapse(balance).collapsedScroll, 206.0, .001, "balance pill collapsed stop");

        // First eight LokiRng pattern icon scales, verified against the compiled Swift generator.
        float[] scales = IosgramProfileV2Model.patternIconScales();
        double[] expected = {0.959378898, 0.719917476, 0.953793287, 0.750404119,
                0.968893051, 0.875341058, 0.797602057, 0.781135499};
        yes(scales.length == 30, "thirty pattern icons");
        for (int i = 0; i < expected.length; i++) eq(scales[i], expected[i], 1e-6, "Loki scale " + i);

        // ProfileMusicIslandTests
        eq(IosgramProfileV2Model.musicSeek(0.25, 50, 200, 120), 60.0, 1e-9, "seek middle");
        eq(IosgramProfileV2Model.musicSeek(0.9, 100, 200, 120), 120.0, 1e-9, "seek clamped end");
        eq(IosgramProfileV2Model.musicSeek(0.1, -100, 200, 120), 0.0, 1e-9, "seek clamped start");
        eq(IosgramProfileV2Model.musicSeek(0.5, 10, 0, 120), 60.0, 1e-9, "seek zero width");
        double[] rest = IosgramProfileV2Model.musicBarTargets(false, 1, 1, 1, 0);
        eq(rest[0], 12, 0, "rest bar 0"); eq(rest[1], 8, 0, "rest bar 1"); eq(rest[2], 4, 0, "rest bar 2");
        double[] quiet = IosgramProfileV2Model.musicBarTargets(true, 0, 0, 0, 0);
        for (double v : quiet) eq(v, 4, 1e-9, "quiet bar");
        double[] loud = IosgramProfileV2Model.musicBarTargets(true, 1, 1, 1, 0.5);
        for (double v : loud) eq(v, 12, 1e-9, "loud bar");
        eq(IosgramProfileV2Model.musicTapAction(true, true, false), IosgramProfileV2Model.MUSIC_TAP_TOGGLE, 0, "tap toggle");
        eq(IosgramProfileV2Model.musicTapAction(false, false, false), IosgramProfileV2Model.MUSIC_TAP_START, 0, "tap start");
        eq(IosgramProfileV2Model.musicTapAction(true, false, false), IosgramProfileV2Model.MUSIC_TAP_START, 0, "tap other peer");
        eq(IosgramProfileV2Model.musicTapAction(true, true, true), IosgramProfileV2Model.MUSIC_TAP_NONE, 0, "tap after scrub");
        eq(IosgramProfileV2Model.musicFraction(30, true, 100, 1, 120, 110), 40.0 / 120.0, 1e-4, "fraction playing");
        eq(IosgramProfileV2Model.musicFraction(30, true, 100, 2, 120, 110), 50.0 / 120.0, 1e-4, "fraction rate 2");
        eq(IosgramProfileV2Model.musicFraction(30, false, 100, 1, 120, 110), 30.0 / 120.0, 1e-4, "fraction paused");
        eq(IosgramProfileV2Model.musicFraction(115, true, 0, 1, 120, 60), 1.0, 0, "fraction clamp high");
        eq(IosgramProfileV2Model.musicFraction(-5, false, 0, 1, 120, 0), 0.0, 0, "fraction clamp low");
        eq(IosgramProfileV2Model.musicFraction(10, true, 0, 1, 0, 5), 0.0, 0, "fraction zero duration");
        eq(IosgramProfileV2Model.musicFraction(10, true, 0, 1, Double.POSITIVE_INFINITY, 5), 0.0, 0, "fraction inf duration");
        eq(IosgramProfileV2Model.musicFraction(Double.NaN, false, 0, 1, 120, 5), 0.0, 0, "fraction NaN");
        yes("1:02".equals(IosgramProfileV2Model.musicPositionText(0.5, 125)), "position 1:02");
        yes("0:00".equals(IosgramProfileV2Model.musicPositionText(0.0, 125)), "position 0:00");
        yes("60:00".equals(IosgramProfileV2Model.musicPositionText(1.0, 3600)), "position 60:00");
        yes(IosgramProfileV2Model.musicPositionText(0.5, 0) == null, "no position without duration");
        yes(IosgramProfileV2Model.musicPositionText(0.5, Double.NaN) == null, "no position for NaN duration");
    }

    private static void ios135HeaderColorAndClub() {
        eq(IosgramProfileV2Model.erfc(0.0), 1.0, 1e-6, "erfc(0)");
        eq(IosgramProfileV2Model.erfc(1.0), 0.1572992, 1e-5, "erfc(1)");
        eq(IosgramProfileV2Model.erfc(-1.0), 2.0 - 0.1572992, 1e-5, "erfc(-1)");

        double cardY = 400.0;
        double middleY = cardY + 24.0;
        eq(IosgramProfileV2Model.headerColorFadeAlpha(middleY - 72.0, cardY), 1.0, 0.0, "fade top");
        eq(IosgramProfileV2Model.headerColorFadeAlpha(middleY, cardY), 0.5, 1e-5, "fade midpoint");
        eq(IosgramProfileV2Model.headerColorFadeAlpha(middleY + 72.0, cardY), 0.0, 0.0, "fade bottom");
        float[] stops = IosgramProfileV2Model.headerColorFadeStops(13);
        eq(stops.length, 13, 0.0, "13 fade stops");
        eq(stops[0], 1.0, 0.0, "first stop 1");
        eq(stops[6], 0.5, 1e-5, "middle stop 0.5");
        eq(stops[12], 0.0, 0.0, "last stop 0");

        eq(IosgramProfileV2Model.headerColorPresence(0.0), 1.0, 0.0, "presence at rest");
        eq(IosgramProfileV2Model.headerColorPresence(0.4), 1.0, 0.0, "presence at 0.4");
        eq(IosgramProfileV2Model.headerColorPresence(0.65), 0.5, 1e-6, "presence at 0.65");
        eq(IosgramProfileV2Model.headerColorPresence(0.9), 0.0, 0.0, "presence at 0.9");

        IosgramProfileV2Model.HeaderColorLatch latch = new IosgramProfileV2Model.HeaderColorLatch();
        yes(!latch.hasLeft(), "latch starts colored");
        yes(!latch.update(0.55), "latch stays colored above 0.50");
        yes(latch.update(0.50), "latch leaves at 0.50");
        yes(latch.update(0.60), "latch stays left below 0.62");
        yes(!latch.update(0.63), "latch returns above 0.62");
        latch.reset();
        yes(!latch.hasLeft(), "latch reset");

        IosgramProfileV2Model.PaneSetLatch pane = new IosgramProfileV2Model.PaneSetLatch();
        yes(!pane.isExpanded(), "pane latch starts collapsed");
        yes(!pane.update(0.9), "pane latch waits for 1.0");
        yes(pane.update(1.0), "pane latch enters at 1.0");
        yes(pane.update(0.5), "pane latch holds at 0.5");
        yes(!pane.update(0.49), "pane latch leaves below 0.5");

        eq(IosgramProfileV2Model.clubDuration(true), 0.9, 0.0, "club in 0.9s");
        eq(IosgramProfileV2Model.clubDuration(false), 0.6, 0.0, "club out 0.6s");
        eq(IosgramProfileV2Model.clubNeonGlow(1.0, 1.0), 2.55, 1e-9, "club neon glow");
        yes(IosgramProfileV2Model.showsGiftOrbits(true, false, false, false, false, false, false), "user orbits");
        yes(IosgramProfileV2Model.showsGiftOrbits(true, false, true, false, false, false, false), "self orbits");
        yes(IosgramProfileV2Model.showsGiftOrbits(false, false, false, true, false, false, false), "channel orbits");
        yes(!IosgramProfileV2Model.showsGiftOrbits(true, false, false, false, true, false, false), "bot no orbits");
        yes(!IosgramProfileV2Model.showsGiftOrbits(false, false, false, false, false, true, false), "group no orbits");
        yes(!IosgramProfileV2Model.showsGiftOrbits(true, false, true, false, false, false, true), "saved no orbits");
    }

    public static void main(String[] args) {
        header();
        extraSwiftVectors();
        collapse();
        pullAndPhoto();
        springsAndRelease();
        appearanceAndMusic();
        ios135HeaderColorAndClub();
        System.out.println("ProfileV2ModelVerificationTest: " + checks + " checks passed");
    }
}
