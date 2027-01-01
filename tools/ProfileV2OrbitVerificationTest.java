package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Mirrors Telegram iOS 13.3 ProfileOrbitTests, ProfileGiftDropPlacementTests, ProfileGiftDropSurfaceTests,
 *  ProfileGiftSparklesTests and ProfileOrbitPresenceSpringTests without JUnit or Android dependencies. */
public final class ProfileV2OrbitVerificationTest {
    private static int checks;

    private static void ok(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static void eq(double actual, double expected, double tolerance, String message) {
        checks++;
        if (Double.isNaN(actual) || Math.abs(actual - expected) > tolerance) {
            throw new AssertionError(message + ": expected " + expected + " but was " + actual);
        }
    }

    private static IosgramProfileV2Orbit.Orbit makeOrbit(int count) {
        ArrayList<String> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) ids.add("g" + i);
        IosgramProfileV2Orbit.Orbit orbit = new IosgramProfileV2Orbit.Orbit(ids);
        orbit.centerX = 201.0; orbit.centerY = 136.0;
        orbit.avatarRadius = 60.0;
        orbit.minX = 0; orbit.minY = 0; orbit.maxX = 402.0; orbit.maxY = 874.0;
        return orbit;
    }

    private static double now;
    private static List<IosgramProfileV2Orbit.Moment> run(IosgramProfileV2Orbit.Orbit orbit, double seconds) {
        double step = 1.0 / 60.0, elapsed = 0.0;
        List<IosgramProfileV2Orbit.Moment> moments = Collections.emptyList();
        while (elapsed < seconds - 1e-9) {
            now += step;
            elapsed += step;
            moments = orbit.step(step, now, IosgramProfileV2Orbit.Pulse.SILENCE);
        }
        return moments;
    }

    private static double wrap(double a) {
        double x = a % (2.0 * Math.PI);
        if (x < 0.0) x += 2.0 * Math.PI;
        return x;
    }

    private static IosgramProfileV2Orbit.Moment frontMost(List<IosgramProfileV2Orbit.Moment> moments) {
        IosgramProfileV2Orbit.Moment best = moments.get(0);
        for (IosgramProfileV2Orbit.Moment m : moments) if (m.z > best.z) best = m;
        return best;
    }

    public static void main(String[] args) {
        ringsAndFormation();
        touches();
        lifecycleAndReduceMotion();
        selection();
        placement();
        surfacesAndLens();
        sparklesAndPresence();
        pulse();
        System.out.println("ProfileV2OrbitVerificationTest: " + checks + " checks passed");
    }

    private static void ringsAndFormation() {
        double[] radii = {96, 138, 176}, tilts = {30, 26, 22}, rolls = {14, -10, 6}, sizes = {30, 26, 22};
        int[] expectedRing = {1, 0, 2, 1, 0, 2};
        for (int i = 0; i < 3; i++) {
            IosgramProfileV2Orbit.Ring ring = IosgramProfileV2Orbit.Ring.ALL[i];
            eq(ring.radius, radii[i], 0, "ring radius");
            eq(ring.tilt, tilts[i], 0, "ring tilt");
            eq(ring.roll, rolls[i], 0, "ring roll");
            eq(ring.size, sizes[i], 0, "ring size");
            IosgramProfileV2Orbit.Pt near = ring.point(Math.PI / 2, 201, 136, new IosgramProfileV2Orbit.Pt());
            IosgramProfileV2Orbit.Pt far = ring.point(-Math.PI / 2, 201, 136, new IosgramProfileV2Orbit.Pt());
            ok(near.z > 0 && far.z < 0, "near/far depth");
            ok(near.y > 136 && far.y < 136, "near below, far above");
            for (int step = 0; step < 36; step++) {
                ok(ring.point(step * Math.PI / 18.0, 201, 136, new IosgramProfileV2Orbit.Pt()).z <= near.z + 1e-9,
                        "half pi is nearest");
            }
        }
        for (int i = 0; i < 6; i++) {
            eq(IosgramProfileV2Orbit.Ring.forGift(i).radius, radii[expectedRing[i]], 0, "gift ring assignment");
        }

        IosgramProfileV2Orbit.Orbit six = makeOrbit(6);
        for (int i = 0; i < 3; i++) {
            eq(wrap(six.satellite("g" + (i + 3)).angle - six.satellite("g" + i).angle), Math.PI, 1e-9, "partners opposite");
        }

        eq(IosgramProfileV2Orbit.crowdScale(1), 1.0, 0, "crowd 1");
        eq(IosgramProfileV2Orbit.crowdScale(3), 1.0, 0, "crowd 3");
        eq(IosgramProfileV2Orbit.crowdScale(4), 0.92, 1e-9, "crowd 4");
        eq(IosgramProfileV2Orbit.crowdScale(5), 0.86, 1e-9, "crowd 5");
        eq(IosgramProfileV2Orbit.crowdScale(6), 0.8, 1e-9, "crowd 6");
        eq(IosgramProfileV2Orbit.crowdScale(7), 0.74, 1e-9, "crowd 7");
        eq(IosgramProfileV2Orbit.crowdScale(20), 0.5, 1e-9, "crowd 20");

        now = 0.0;
        IosgramProfileV2Orbit.Orbit orbit = makeOrbit(3);
        orbit.setAngle("g0", 0.0); orbit.setAngle("g1", 0.2); orbit.setAngle("g2", 0.4);
        run(orbit, 60.0);
        double[] angles = {wrap(orbit.satellites.get(0).angle), wrap(orbit.satellites.get(1).angle),
                wrap(orbit.satellites.get(2).angle)};
        Arrays.sort(angles);
        double[] gaps = {angles[1] - angles[0], angles[2] - angles[1], 2 * Math.PI - angles[2] + angles[0]};
        for (double gap : gaps) eq(gap, 2 * Math.PI / 3, 0.05, "formation spreads evenly");

        now = 0.0;
        IosgramProfileV2Orbit.Orbit one = makeOrbit(1);
        double start = one.satellites.get(0).angle;
        run(one, 1.0);
        eq(one.satellites.get(0).angle - start, 0.35, 0.01, "common cruise 0.35 rad/s");

        now = 0.0;
        IosgramProfileV2Orbit.Orbit still = makeOrbit(1);
        still.setCruise(0.0);
        double stillStart = still.satellites.get(0).angle;
        run(still, 1.0);
        eq(still.satellites.get(0).angle - stillStart, 0.0, 1e-9, "zero cruise stays still");
    }

    private static void touches() {
        now = 0.0;
        IosgramProfileV2Orbit.Orbit orbit = makeOrbit(2);
        orbit.setAngle("g0", Math.PI / 2); orbit.setAngle("g1", Math.PI / 2);
        List<IosgramProfileV2Orbit.Moment> moments = run(orbit, 1.0 / 60.0);
        IosgramProfileV2Orbit.Moment near = frontMost(moments);
        IosgramProfileV2Orbit.TouchEvent event = orbit.drag(0, 0, near.x, near.y, now);
        ok(event != null && event.kind == IosgramProfileV2Orbit.TouchEvent.GRABBED && near.id.equals(event.id),
                "grab nearest by depth");
        eq(orbit.satellite(near.id).speed, 0.0, 0, "grabbed stops along ring");

        now = 0.0;
        IosgramProfileV2Orbit.Orbit spin = makeOrbit(1);
        run(spin, 1.0 / 60.0);
        event = spin.drag(0, 0, 5, 860, now);
        ok(event != null && event.kind == IosgramProfileV2Orbit.TouchEvent.SPIN_STARTED, "empty space spins");

        // A short, still touch opens the gift; a dragged hold does not.
        now = 0.0;
        IosgramProfileV2Orbit.Orbit tap = makeOrbit(1);
        moments = run(tap, 1.0 / 60.0);
        IosgramProfileV2Orbit.Moment m = moments.get(0);
        ok(tap.drag(0, 0, m.x, m.y, now).kind == IosgramProfileV2Orbit.TouchEvent.GRABBED, "tap grab");
        event = tap.release(2, 1, 0, 0, now + 0.1, false);
        ok(event.kind == IosgramProfileV2Orbit.TouchEvent.TAPPED && m.id.equals(event.id), "short still release taps");
        ok(tap.satellite(m.id).pop != null, "tap pops");
        List<IosgramProfileV2Orbit.Moment> after = tap.step(1.0 / 60.0, now + 0.2, IosgramProfileV2Orbit.Pulse.SILENCE);
        ok(Math.abs(after.get(0).pop) > 0.0, "pop is a damped bounce");

        now = 0.0;
        IosgramProfileV2Orbit.Orbit drag = makeOrbit(1);
        moments = run(drag, 1.0 / 60.0);
        m = moments.get(0);
        drag.drag(0, 0, m.x, m.y, now);
        for (int i = 1; i <= 30; i++) {
            now += 1.0 / 60.0;
            drag.drag(i * 4.0, i * 1.0, m.x, m.y, now);
            drag.step(1.0 / 60.0, now, IosgramProfileV2Orbit.Pulse.SILENCE);
        }
        IosgramProfileV2Orbit.Moment held = drag.step(0, now, IosgramProfileV2Orbit.Pulse.SILENCE).get(0);
        ok(held.held && held.isPlaying && held.z >= 500.0, "held drop plays in front of everything");
        ok(held.grow > 0.5, "held drop grows");
        event = drag.release(120, 30, 400, 0, now, true);
        ok(event.kind == IosgramProfileV2Orbit.TouchEvent.RELEASED, "dragged release is not a tap");
        ok(drag.satellite(m.id).launched, "thrown drop is launched");
        double angle = wrap(drag.satellite(m.id).angle);
        ok(angle > 0 && angle < Math.PI, "released drop rehomes to the near half");
        for (int i = 0; i < 600; i++) {
            now += 1.0 / 60.0;
            drag.step(1.0 / 60.0, now, IosgramProfileV2Orbit.Pulse.SILENCE);
        }
        ok(!drag.satellite(m.id).launched, "thrown drop settles back onto its ring");

        // Reach 1.1 radii and the avatar occluding far drops.
        now = 0.0;
        IosgramProfileV2Orbit.Orbit reach = makeOrbit(1);
        m = run(reach, 1.0 / 60.0).get(0);
        ok(reach.hit(m.x + m.radius * 1.3, m.y) == null, "1.3 radii does not grab");
        ok(reach.hit(m.x + m.radius * 1.0, m.y) != null, "1.0 radius grabs");

        now = 0.0;
        IosgramProfileV2Orbit.Orbit occluded = makeOrbit(1);
        occluded.setAngle("g0", -Math.PI / 2 + 0.2);
        m = run(occluded, 1.0 / 60.0).get(0);
        ok(m.z < 0, "far half");
        double dx = 201 - m.x, dy = 136 - m.y, d = Math.hypot(dx, dy);
        double ix = m.x + dx / d * m.radius * 0.9, iy = m.y + dy / d * m.radius * 0.9;
        ok(Math.hypot(ix - 201, iy - 136) < occluded.avatarRadius, "point inside avatar");
        ok(occluded.hit(ix, iy) == null, "avatar blocks far drop");
        double ox = m.x - dx / d * m.radius * 0.5, oy = m.y - dy / d * m.radius * 0.5;
        ok(Math.hypot(ox - 201, oy - 136) > occluded.avatarRadius, "point outside avatar");
        ok(occluded.hit(ox, oy) != null, "same drop grabbed outside avatar");

        now = 0.0;
        IosgramProfileV2Orbit.Orbit cancel = makeOrbit(1);
        cancel.setAngle("g0", -Math.PI / 2 + 0.6);
        m = run(cancel, 1.0 / 60.0).get(0);
        cancel.drag(0, 0, m.x, m.y, now);
        run(cancel, 0.5);
        cancel.cancelTouch();
        angle = wrap(cancel.satellites.get(0).angle);
        ok(angle > 0 && angle < Math.PI && !cancel.hasTouch(), "cancel rehomes held drop");
    }

    private static void lifecycleAndReduceMotion() {
        ArrayList<String> ids = new ArrayList<>(Arrays.asList("a", "b", "c"));
        IosgramProfileV2Orbit.Orbit orbit;
        now = 0.0;
        orbit = new IosgramProfileV2Orbit.Orbit(ids);
        orbit.centerX = 201; orbit.centerY = 136;
        run(orbit, 1.0 / 60.0);
        double angleB = orbit.satellite("b").angle, angleC = orbit.satellite("c").angle;
        orbit.setIds(Arrays.asList("b", "c", "d"));
        eq(orbit.satellite("b").angle, angleB, 0, "kept id keeps its angle");
        eq(orbit.satellite("c").angle, angleC, 0, "kept id keeps its angle 2");
        eq(orbit.satellite("d").presence, 0.0, 0, "new id starts absent");
        List<IosgramProfileV2Orbit.Moment> moments = run(orbit, 2.0);
        Set<String> seen = new HashSet<>();
        for (IosgramProfileV2Orbit.Moment m : moments) seen.add(m.id);
        ok(seen.equals(new HashSet<>(Arrays.asList("b", "c", "d"))), "removed id shrinks out");
        for (IosgramProfileV2Orbit.Moment m : moments) {
            if (m.id.equals("d")) eq(m.presence, 1.0, 0.02, "new id springs in");
        }

        now = 0.0;
        IosgramProfileV2Orbit.Orbit heldOrbit = makeOrbit(2);
        IosgramProfileV2Orbit.Moment held = frontMost(run(heldOrbit, 1.0 / 60.0));
        heldOrbit.drag(0, 0, held.x, held.y, now);
        ok(heldOrbit.hasTouch(), "holding");
        ArrayList<String> remaining = new ArrayList<>();
        for (IosgramProfileV2Orbit.Satellite s : heldOrbit.satellites) if (!s.id.equals(held.id)) remaining.add(s.id);
        heldOrbit.setIds(remaining);
        ok(!heldOrbit.hasTouch(), "removing held drop ends the touch");

        IosgramProfileV2Orbit.Orbit rm = new IosgramProfileV2Orbit.Orbit(Collections.<String>emptyList());
        rm.centerX = 201; rm.centerY = 136; rm.reduceMotion = true;
        rm.setIds(Collections.singletonList("a"));
        double t = 0.0, maxPresence = 0.0;
        for (int i = 0; i < 180; i++) {
            t += 1.0 / 60.0;
            maxPresence = Math.max(maxPresence, rm.step(1.0 / 60.0, t, IosgramProfileV2Orbit.Pulse.SILENCE).get(0).presence);
        }
        ok(maxPresence <= 1.0 + 1e-6, "reduce motion arrival never overshoots");
        IosgramProfileV2Orbit.Moment m = rm.step(1.0 / 60.0, t, IosgramProfileV2Orbit.Pulse.SILENCE).get(0);
        rm.drag(0, 0, m.x, m.y, t);
        double maxGrow = 0.0;
        for (int i = 0; i < 120; i++) {
            t += 1.0 / 60.0;
            maxGrow = Math.max(maxGrow, rm.step(1.0 / 60.0, t, IosgramProfileV2Orbit.Pulse.SILENCE).get(0).grow);
        }
        ok(maxGrow <= 1.0 + 1e-6, "reduce motion grow never overshoots");
        ok(rm.release(0, 0, 0, 0, t + 0.1, false).kind == IosgramProfileV2Orbit.TouchEvent.RELEASED,
                "reduce motion held release");

        IosgramProfileV2Orbit.Orbit tapRm = new IosgramProfileV2Orbit.Orbit(Collections.singletonList("b"));
        tapRm.reduceMotion = true;
        m = tapRm.step(1.0 / 60.0, 1.0, IosgramProfileV2Orbit.Pulse.SILENCE).get(0);
        tapRm.drag(0, 0, m.x, m.y, 1.0);
        ok(tapRm.release(0, 0, 0, 0, 1.05, false).kind == IosgramProfileV2Orbit.TouchEvent.TAPPED, "rm tap");
        eq(tapRm.step(1.0 / 60.0, 1.08, IosgramProfileV2Orbit.Pulse.SILENCE).get(0).pop, 0.0, 0, "rm tap no bounce");
    }

    private static IosgramProfileV2Orbit.Candidate nft(String id, boolean pinned, long uniqueId) {
        return new IosgramProfileV2Orbit.Candidate(id, pinned, false, uniqueId, null, true);
    }

    private static IosgramProfileV2Orbit.Candidate regular(String id, boolean pinned, long giftId) {
        return new IosgramProfileV2Orbit.Candidate(id, pinned, false, null, giftId, true);
    }

    private static void selection() {
        List<IosgramProfileV2Orbit.Candidate> list = Arrays.asList(
                nft("n1", true, 1001L), regular("r1", true, 7L), nft("n2", true, 1002L),
                regular("r2", false, 8L), nft("worn", true, 1003L), nft("unpinned", false, 1004L));
        ok(IosgramProfileV2Orbit.selectIds(list, 1003L, 6).equals(Arrays.asList("n1", "n2")),
                "NFTs keep iOS pin order and drop the worn status gift");
        ok(IosgramProfileV2Orbit.selectIds(list, null, 1).equals(Collections.singletonList("n1")), "limit respected");
        ok(IosgramProfileV2Orbit.selectIds(list, null, 0).isEmpty(), "zero limit shows nothing");

        List<IosgramProfileV2Orbit.Candidate> regulars = Arrays.asList(
                regular("new1", false, 11L), regular("new2", false, 12L), regular("dup", false, 11L),
                regular("pin1", true, 13L), regular("pin2", true, 14L),
                new IosgramProfileV2Orbit.Candidate("hidden", true, true, null, 15L, true),
                new IosgramProfileV2Orbit.Candidate("nomodel", false, false, null, 16L, false),
                regular("new3", false, 17L), regular("new4", false, 18L));
        ok(IosgramProfileV2Orbit.selectIds(regulars, null, 6).equals(
                Arrays.asList("pin1", "pin2", "new1", "new2")),
                "no NFTs: pinned first, then recent, distinct models, at most four");
        // Any eligible NFT disables the ordinary-gift fallback entirely.
        List<IosgramProfileV2Orbit.Candidate> mixed = Arrays.asList(regular("r", true, 1L), nft("n", true, 2L));
        ok(IosgramProfileV2Orbit.selectIds(mixed, null, 6).equals(Collections.singletonList("n")),
                "ordinary gifts never pad an NFT orbit");
        ok(IosgramProfileV2Orbit.selectIds(Collections.<IosgramProfileV2Orbit.Candidate>emptyList(), null, 6).isEmpty(),
                "no candidates means no orbit");
        ok(IosgramProfileV2Orbit.selectIds(null, null, 6).isEmpty(), "null candidate list is empty");
        ok(IosgramProfileV2Orbit.selectIds(Arrays.asList(
                new IosgramProfileV2Orbit.Candidate("hiddenNft", true, true, 5L, null, true),
                new IosgramProfileV2Orbit.Candidate("nomodel", true, false, null, 6L, false),
                new IosgramProfileV2Orbit.Candidate("hiddenRegular", false, true, null, 7L, true)), null, 6).isEmpty(),
                "hidden gifts and missing models never orbit");
        // A peer whose only NFT is worn as its status has no orbiting NFT, so regulars step in.
        ok(IosgramProfileV2Orbit.selectIds(Arrays.asList(nft("worn", true, 9L), regular("r", false, 3L)),
                9L, 6).equals(Collections.singletonList("r")), "worn-only NFT falls back to ordinary gifts");
    }

    private static IosgramProfileV2Orbit.Moment moment(double x, double y, double z, double radius, int ring) {
        IosgramProfileV2Orbit.Moment m = new IosgramProfileV2Orbit.Moment();
        m.id = "g"; m.x = x; m.y = y; m.z = z; m.radius = radius; m.liquid = 1.0; m.presence = 1.0; m.ringIndex = ring;
        return m;
    }

    private static IosgramProfileV2Orbit.PlacementInputs restInputs() {
        IosgramProfileV2Orbit.PlacementInputs in = new IosgramProfileV2Orbit.PlacementInputs();
        in.centerX = 200; in.centerY = 136; in.suckCenterX = 200; in.suckCenterY = 136;
        in.gates = new IosgramProfileV2Orbit.Gates();
        in.gates.shown = 1.0; in.gates.isInteractive = true;
        in.shownFade = 1.0;
        return in;
    }

    private static void placement() {
        IosgramProfileV2Orbit.PlacementInputs rest = restInputs();
        IosgramProfileV2Orbit.Flight[] holder = {null};
        IosgramProfileV2Orbit.Placement p = IosgramProfileV2Orbit.place(
                moment(260, 150, 20, 26, 1), holder, rest, 0.0, false, null);
        eq(p.x, 260, 1e-9, "rest x"); eq(p.y, 150, 1e-9, "rest y");
        eq(p.radius, 26, 1e-9, "rest radius"); eq(p.alpha, 1.0, 1e-9, "rest alpha");
        ok(p.isFront, "rest front");

        IosgramProfileV2Orbit.PlacementInputs suck = restInputs();
        suck.gates.suck = 1.0; suck.suckCenterY = 40;
        holder[0] = null;
        p = IosgramProfileV2Orbit.place(moment(260, 150, -20, 26, 1), holder, suck, 0.0, false, null);
        eq(p.x, 200, 1e-6, "sucked x"); eq(p.y, 40, 1e-6, "sucked y");
        eq(p.alpha, 0.0, 1e-9, "sucked alpha"); eq(p.radius, 26 * 0.3, 1e-6, "sucked radius");
        ok(!p.isFront, "sucked stays back");

        IosgramProfileV2Orbit.PlacementInputs far = restInputs();
        far.gates.suck = 0.3;
        holder[0] = null;
        p = IosgramProfileV2Orbit.place(moment(450, 136, 0, 22, 2), holder, far, 0.0, false, null);
        eq(p.x, 450, 1e-6, "far drop waits"); eq(p.sucked, 0.0, 1e-9, "far delay 0.3");

        IosgramProfileV2Orbit.PlacementInputs pull = restInputs();
        pull.stretch = 100.0;
        holder[0] = null;
        p = IosgramProfileV2Orbit.place(moment(300, 136, 0, 30, 0), holder, pull, 0.0, false, null);
        eq(p.x, 345, 1e-6, "pull spread 0.45r"); eq(p.y, 136, 1e-6, "pull: the stretch moves centerY (avatarCenter), not a constant offset");

        holder[0] = new IosgramProfileV2Orbit.Flight(0.0, 0.0);
        p = IosgramProfileV2Orbit.place(moment(300, 136, 0, 30, 0), holder, pull, 1.0 / 60.0, true, null);
        ok(holder[0].spread > 0.0 && holder[0].spread < 45.0, "spread spring advances with clock");
        eq(holder[0].spreadTarget, 45.0, 1e-6, "spread target");

        IosgramProfileV2Orbit.PlacementInputs scatter = restInputs();
        scatter.gates.scatterTarget = 1.0;
        holder[0] = null;
        p = IosgramProfileV2Orbit.place(moment(300, 136, 0, 30, 0), holder, scatter, 0.0, false, null);
        eq(p.out, 1.0, 1e-9, "scattered"); eq(p.alpha, 0.0, 1e-9, "melted"); eq(p.radius, 24.0, 1e-6, "scatter radius");

        // Gates: interactive at rest, gone at 0.72 of the suction run.
        IosgramProfileV2Orbit.Gates g = IosgramProfileV2Orbit.gates(false, false, false, 0, false, 0, 0, null);
        ok(g.isInteractive && !g.isGone && g.shown == 1.0, "rest gates");
        g = IosgramProfileV2Orbit.gates(false, false, false, 0, false, 0.5, IosgramProfileV2Orbit.goneScroll(), null);
        ok(g.isGone && !g.isInteractive, "gone gates");
        eq(IosgramProfileV2Orbit.goneScroll(), 97.2, 1e-9, "gone scroll 97.2");
        g = IosgramProfileV2Orbit.gates(true, false, false, 0, false, 0, 0, null);
        ok(g.shown == 0.0 && !g.isInteractive, "editing hides drops");
    }

    private static void surfacesAndLens() {
        for (int ring = 0; ring < 3; ring++) {
            IosgramProfileV2Orbit.Surface s = IosgramProfileV2Orbit.surface(ring);
            eq(s.radius, IosgramProfileV2Orbit.Ring.ALL[ring].size * 1.32, 1e-9, "surface radius");
            double reach = s.radius * 2.28 + 48.0 + s.radius * 1.1;
            eq(s.side % 16.0, 0.0, 0, "side in 16pt steps");
            ok(s.side >= reach && s.side < reach + 16.0, "side holds beat, pull and halo");
        }
        IosgramProfileV2Orbit.Vec shown = IosgramProfileV2Orbit.surfacePull(12, -5, 40, 40, new IosgramProfileV2Orbit.Vec());
        IosgramProfileV2Orbit.Vec half = IosgramProfileV2Orbit.surfacePull(12, -5, 20, 40, new IosgramProfileV2Orbit.Vec());
        double length = Math.hypot(12, 5), limit = 20 * 0.55;
        double rubber = limit * Math.tanh(length / limit) / length;
        eq(half.dx, 12 * rubber * 2.0, 1e-9, "rubber band x");
        eq(half.dy, -5 * rubber * 2.0, 1e-9, "rubber band y");
        ok(shown.length() < length, "pull is attenuated");
        IosgramProfileV2Orbit.Vec huge = IosgramProfileV2Orbit.surfacePull(900, 0, 3, 40, new IosgramProfileV2Orbit.Vec());
        ok(huge.dx <= 40 * 0.55 + 1e-9, "pull never passes its band");
        eq(IosgramProfileV2Orbit.surfacePull(10, 4, 0, 40, new IosgramProfileV2Orbit.Vec()).length(), 0, 0, "zero radius");
        eq(IosgramProfileV2Orbit.surfacePull(0, 0, 20, 40, new IosgramProfileV2Orbit.Vec()).length(), 0, 0, "zero pull");

        eq(IosgramProfileV2Orbit.LENS_MAGNIFICATION, 0.7, 1e-12, "lens magnification clamp");
        eq(IosgramProfileV2Orbit.LENS_RIM_PULL, 1.47, 1e-12, "lens rim pull");
        eq(IosgramProfileV2Orbit.lensProfile(0.0), 0.3, 1e-12, "lens center 0.3");
        eq(IosgramProfileV2Orbit.lensProfile(1.0), 2.47, 1e-12, "lens rim 2.47");
    }

    private static void sparklesAndPresence() {
        IosgramProfileV2Orbit.Sparkles a = new IosgramProfileV2Orbit.Sparkles();
        IosgramProfileV2Orbit.Sparkles b = new IosgramProfileV2Orbit.Sparkles();
        eq(a.stars.size(), 16, 0, "16 stars");
        int back = 0, keep = 0;
        for (int i = 0; i < 16; i++) {
            IosgramProfileV2Orbit.Sparkles.Star s = a.stars.get(i);
            eq(s.x, b.stars.get(i).x, 0, "seeded x"); eq(s.y, b.stars.get(i).y, 0, "seeded y");
            if (!s.front) back++;
            if (s.keep) keep++;
            double r = Math.hypot(s.x, s.y);
            ok(r >= 0.15 - 1e-9 && r <= 0.77 + 1e-9, "seed radius");
        }
        eq(back, 6, 0, "six stars behind the gift");
        eq(keep, 8, 0, "eight kept while held");

        IosgramProfileV2Orbit.Sparkles globe = new IosgramProfileV2Orbit.Sparkles();
        double cx = 100, cy = 100;
        globe.step(1.0 / 60.0, cx, cy, 30, 0, 0);
        for (int i = 0; i < 30; i++) {
            cx = 100 + (i % 2 == 0 ? 25 : -25);
            globe.step(1.0 / 60.0, cx, cy, 30, 0, 0);
        }
        ok(globe.stir > 0.1, "shaking stirs the globe");
        for (int i = 0; i < 600; i++) globe.step(1.0 / 60.0, cx, cy, 30, 0, 0);
        ok(globe.stir < 0.01, "globe settles");

        globe = new IosgramProfileV2Orbit.Sparkles();
        for (int i = 0; i < 240; i++) {
            globe.step(1.0 / 60.0, 100 + 60 * Math.sin(i * 0.7), 100 + 60 * Math.cos(i * 0.9), 30, 0, 0);
        }
        for (IosgramProfileV2Orbit.Sparkles.Star s : globe.stars) {
            ok(Math.hypot(s.x, s.y) <= 0.88 + 1e-6, "stars never pass the glass");
        }
        eq(globe.packed(30, 0, 0, 0).length, 16 * 8, 0, "packed 16 stars");
        eq(globe.packed(30, 0, 1, 0).length, 8 * 8, 0, "packed held keeps half");
        float[] packed = globe.packed(30, 0, 0, 0);
        for (int i = 0; i < packed.length; i += 8) ok(packed[i + 7] == 0.0f || packed[i + 7] == 1.0f, "front flag");

        eq(IosgramProfileV2Orbit.PresenceSpring.value(0), 0.0, 1e-12, "presence starts at 0");
        eq(IosgramProfileV2Orbit.PresenceSpring.velocity(0), 0.0, 1e-12, "presence starts at rest");
        double settle = IosgramProfileV2Orbit.PresenceSpring.settleTime(0.001);
        ok(Math.abs(IosgramProfileV2Orbit.PresenceSpring.value(settle) - 1.0) <= 0.0011, "presence settles");
        // Closed form matches a high-accuracy RK4 integration of x'' = 160(1 - x) - 9.5 x'.
        double value = 0.0, velocity = 0.0, dt = 1.0 / 2000.0;
        for (int i = 1; i <= 2000; i++) {
            double[] next = rk4Presence(value, velocity, dt);
            value = next[0]; velocity = next[1];
            if (i % 200 == 0) {
                double t = i * dt;
                eq(value, IosgramProfileV2Orbit.PresenceSpring.value(t), 1e-9, "presence closed form value");
                eq(velocity, IosgramProfileV2Orbit.PresenceSpring.velocity(t), 1e-9, "presence closed form velocity");
            }
        }
    }

    private static double[] rk4Presence(double x, double v, double dt) {
        double a1 = 160.0 * (1.0 - x) - 9.5 * v;
        double x2 = x + v * dt * 0.5, v2 = v + a1 * dt * 0.5;
        double a2 = 160.0 * (1.0 - x2) - 9.5 * v2;
        double x3 = x + v2 * dt * 0.5, v3 = v + a2 * dt * 0.5;
        double a3 = 160.0 * (1.0 - x3) - 9.5 * v3;
        double x4 = x + v3 * dt, v4 = v + a3 * dt;
        double a4 = 160.0 * (1.0 - x4) - 9.5 * v4;
        return new double[]{x + dt / 6.0 * (v + 2 * v2 + 2 * v3 + v4),
                v + dt / 6.0 * (a1 + 2 * a2 + 2 * a3 + a4)};
    }

    private static void pulse() {
        IosgramProfileV2Orbit.Pulse p = new IosgramProfileV2Orbit.Pulse();
        p.on = 1.0; p.beat = 1.0; p.bass = 1.0; p.energy = 1.0;
        p.recent.add(new IosgramProfileV2Orbit.Hit(0.3, 1.0));
        double[] beat = IosgramProfileV2Orbit.liveBeat(p, 130.0, new double[3]);
        eq(beat[0], 0.8, 1e-9, "live glow");
        eq(beat[1], 1.4, 1e-9, "live liquid");
        ok(beat[2] != 1.0, "live ripple");
        double[] silence = IosgramProfileV2Orbit.liveBeat(IosgramProfileV2Orbit.Pulse.SILENCE, 120.0, new double[3]);
        eq(silence[0], 0.0, 0, "silent glow"); eq(silence[1], 1.0, 0, "silent liquid"); eq(silence[2], 1.0, 0, "silent radius");
        IosgramProfileV2Orbit.Pulse noBeats = p.withoutBeats();
        ok(noBeats.beat == 0.0 && noBeats.bass == 0.0 && noBeats.on == 1.0 && noBeats.energy == 1.0
                && noBeats.recent.isEmpty(), "withoutBeats keeps only the groove");

        // Music drives the shared groove speed without changing ring formation.
        now = 0.0;
        IosgramProfileV2Orbit.Orbit orbit = makeOrbit(3);
        IosgramProfileV2Orbit.Orbit silent = makeOrbit(3);
        for (int i = 0; i < 240; i++) {
            now += 1.0 / 60.0;
            orbit.step(1.0 / 60.0, now, p);
            silent.step(1.0 / 60.0, now, IosgramProfileV2Orbit.Pulse.SILENCE);
        }
        double extra = orbit.satellites.get(0).angle - silent.satellites.get(0).angle;
        // groove target = 0.35 cruise * on * 0.35 energy = 0.1225 rad/s with a 0.4 s lag over 4 s.
        ok(extra > 0.40 && extra < 0.48, "music groove adds 0.1225 rad/s, was " + extra);
    }
}
