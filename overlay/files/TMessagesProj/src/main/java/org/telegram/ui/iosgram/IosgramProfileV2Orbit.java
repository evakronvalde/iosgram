package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java port of Telegram iOS 13.3 ProfileOrbit.swift, ProfileGiftDropPlacement.swift,
 * ProfileGiftDropSurface.swift, ProfileOrbitPresenceSpring.swift, ProfileGiftSparkles.swift and the
 * orbit half of ProfileGiftOrbits.swift. All geometry is in points (dp); the Android view scales by density.
 */
public final class IosgramProfileV2Orbit {
    private IosgramProfileV2Orbit() {}

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** A saved gift as the orbit selection sees it (profileOrbitGifts + the regular-gift fallback). */
    public static final class Candidate {
        public final String id;
        public final boolean pinned;
        public final boolean hidden;
        public final Long uniqueId;
        public final Long regularGiftId;
        public final boolean hasModel;

        public Candidate(String id, boolean pinned, boolean hidden, Long uniqueId, Long regularGiftId, boolean hasModel) {
            this.id = id;
            this.pinned = pinned;
            this.hidden = hidden;
            this.uniqueId = uniqueId;
            this.regularGiftId = regularGiftId;
            this.hasModel = hasModel;
        }
    }

    /** Up to four distinct regular gifts when (and only when) no collectible can orbit. */
    public static final int REGULAR_FALLBACK_LIMIT = 4;

    public static List<String> selectIds(List<Candidate> candidates, Long wornGiftId, int limit) {
        ArrayList<String> result = new ArrayList<>();
        if (candidates == null || limit <= 0) return result;
        for (Candidate c : candidates) {
            if (!c.pinned || c.hidden || c.uniqueId == null || !c.hasModel) continue;
            if (wornGiftId != null && c.uniqueId.longValue() == wornGiftId.longValue()) continue;
            if (result.contains(c.id)) continue;
            result.add(c.id);
            if (result.size() >= limit) return result;
        }
        if (!result.isEmpty()) return result;
        // Product rule (Android): without NFTs, ordinary gifts orbit — distinct models, never the whole list.
        HashMap<Long, String> seenModels = new HashMap<>();
        // First pass keeps the sender's pinned order; the second takes the most recent saved gifts.
        for (int pass = 0; pass < 2; pass++) {
            for (Candidate c : candidates) {
                if (c.hidden || c.uniqueId != null || c.regularGiftId == null || !c.hasModel) continue;
                if ((pass == 0) != c.pinned) continue;
                if (seenModels.containsKey(c.regularGiftId)) continue;
                if (result.contains(c.id)) continue;
                seenModels.put(c.regularGiftId, c.id);
                result.add(c.id);
                if (result.size() >= Math.min(limit, REGULAR_FALLBACK_LIMIT)) return result;
            }
        }
        return result;
    }

    public static final class Vec {
        public double dx, dy;
        public Vec() {}
        public Vec(double dx, double dy) { this.dx = dx; this.dy = dy; }
        public void set(double x, double y) { dx = x; dy = y; }
        public void zero() { dx = 0; dy = 0; }
        public double length() { return Math.hypot(dx, dy); }
    }

    public static final class Pt {
        public double x, y, z;
        public Pt() {}
        public Pt(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
        public Pt(Pt o) { this(o.x, o.y, o.z); }
        public void set(Pt o) { x = o.x; y = o.y; z = o.z; }
        public void zero() { x = 0; y = 0; z = 0; }
        public double length() { return Math.sqrt(x * x + y * y + z * z); }
    }

    public static final class Ring {
        public final double radius, tilt, roll, size;
        public Ring(double radius, double tilt, double roll, double size) {
            this.radius = radius; this.tilt = tilt; this.roll = roll; this.size = size;
        }

        public static final Ring[] ALL = {
                new Ring(96.0, 30.0, 14.0, 30.0),
                new Ring(138.0, 26.0, -10.0, 26.0),
                new Ring(176.0, 22.0, 6.0, 22.0)
        };
        private static final int[] ORDER = {1, 0, 2};

        public static int ringIndexForGift(int index) { return ORDER[index % 3]; }
        public static Ring forGift(int index) { return ALL[ringIndexForGift(index)]; }

        public Pt point(double angle, double cx, double cy, Pt out) {
            double t = Math.toRadians(tilt), r = Math.toRadians(roll);
            double x = Math.cos(angle) * radius;
            double y = Math.sin(angle) * radius * Math.sin(t);
            double z = Math.sin(angle) * radius * Math.cos(t);
            out.x = cx + x * Math.cos(r) - y * Math.sin(r);
            out.y = cy + x * Math.sin(r) + y * Math.cos(r);
            out.z = z;
            return out;
        }

        public double nearestFront(double px, double py, double cx, double cy) {
            double best = Math.PI / 2.0, bestDistance = Double.POSITIVE_INFINITY;
            Pt q = new Pt();
            for (int step = 0; step <= 72; step++) {
                double a = Math.PI * (0.08 + 0.84 * step / 72.0);
                point(a, cx, cy, q);
                double distance = Math.hypot(q.x - px, q.y - py);
                if (distance < bestDistance) { bestDistance = distance; best = a; }
            }
            return best;
        }

        public Vec tangent(double angle, double cx, double cy, Vec out) {
            Pt ahead = point(angle + 0.001, cx, cy, new Pt());
            Pt behind = point(angle - 0.001, cx, cy, new Pt());
            out.dx = (ahead.x - behind.x) / 0.002;
            out.dy = (ahead.y - behind.y) / 0.002;
            return out;
        }
    }

    public static final class Hit {
        public double since, accent;
        public Hit(double since, double accent) { this.since = since; this.accent = accent; }
    }

    public static final class Pulse {
        public double on, beat, bass, energy;
        public final ArrayList<Hit> recent = new ArrayList<>();
        public static final Pulse SILENCE = new Pulse();

        public Pulse withoutBeats() {
            Pulse p = new Pulse();
            p.on = on; p.energy = energy;
            return p;
        }

        public double ripple(double delay) {
            double sum = 0.0;
            for (Hit hit : recent) {
                double lag = hit.since - delay;
                if (lag <= 0.0 || lag >= 3.0) continue;
                sum += Math.exp(-lag / 0.32) * Math.sin(lag * 13.0) * hit.accent;
            }
            return sum * on;
        }
    }

    /** profileGiftLiveBeat: glow, liquid, radiusFactor. */
    public static double[] liveBeat(Pulse pulse, double distanceFromCenter, double[] out) {
        double glow = Math.min(0.25 * pulse.on * pulse.bass + 0.55 * pulse.on * pulse.beat, 1.0);
        double liquid = Math.min(1.0 + 0.4 * pulse.on * pulse.bass, 1.5);
        double ripple = pulse.on > 0.001 ? pulse.ripple(delaySafe(distanceFromCenter)) : 0.0;
        out[0] = glow;
        out[1] = liquid;
        out[2] = 1.0 + 0.12 * ripple + 0.02 * pulse.on * pulse.bass;
        return out;
    }

    private static double delaySafe(double d) { return d / 650.0; }

    public static double crowdScale(int count) {
        return count <= 3 ? 1.0 : Math.max(0.5, 0.92 - 0.06 * (count - 4));
    }

    /** Jelly.tether: half at first, then a lag of about 55 pt. */
    public static Vec tether(double width, double height, Vec out) {
        double length = Math.hypot(width, height);
        if (length <= 0.01) { out.zero(); return out; }
        double k = (length - 55.0 * Math.tanh(length / 110.0)) / length;
        out.set(width * k, height * k);
        return out;
    }

    public static double damping(double k) { return 2.2 * Math.sqrt(k); }

    public static final class Satellite {
        public final String id;
        public int index;
        public final Ring ring;
        public final int ringIndex;
        public double angle, speed;
        public final Pt offset = new Pt();
        public final Pt offsetVelocity = new Pt();
        public double grow, growVelocity;
        public Double pop;
        public final Vec pull = new Vec(), pullVelocity = new Vec(), velocity = new Vec();
        public boolean hasLastPosition;
        public double lastX, lastY;
        public final Vec squash = new Vec();
        public double jelly, jellyVelocity;
        public final Pt position = new Pt();
        public double radius;
        public boolean held, landing, launched, leaving;
        public double presence, presenceVelocity;

        Satellite(String id, int index, double angle, double cruise) {
            this.id = id;
            this.index = index;
            this.ringIndex = Ring.ringIndexForGift(index);
            this.ring = Ring.ALL[this.ringIndex];
            this.angle = angle;
            this.speed = cruise;
        }
    }

    public static final class Moment {
        public String id;
        public double x, y, z, radius;
        public double pullWidth, pullHeight, squashWidth, squashHeight;
        public double pop, grow, glow, liquid, beat, presence;
        public boolean isPlaying, held;
        public int ringIndex;
    }

    public static final class TouchEvent {
        public static final int GRABBED = 1, SPIN_STARTED = 2, RELEASED = 3, TAPPED = 4, SPIN_RELEASED = 5;
        public final int kind;
        public final String id;
        public final boolean fast;
        TouchEvent(int kind, String id, boolean fast) { this.kind = kind; this.id = id; this.fast = fast; }
    }

    /** Closed-form arrival spring (stiffness 160, damping 9.5, mass 1). */
    public static final class PresenceSpring {
        public static final double STIFFNESS = 160.0, DAMPING = 9.5;
        private static final double OMEGA0 = Math.sqrt(STIFFNESS);
        private static final double DECAY = DAMPING * 0.5;
        private static final double OMEGAD = Math.sqrt(OMEGA0 * OMEGA0 - DECAY * DECAY);

        public static double value(double t) {
            t = Math.max(0.0, t);
            return 1.0 - Math.exp(-DECAY * t) * (Math.cos(OMEGAD * t) + DECAY / OMEGAD * Math.sin(OMEGAD * t));
        }

        public static double velocity(double t) {
            t = Math.max(0.0, t);
            return Math.exp(-DECAY * t) * OMEGA0 * OMEGA0 / OMEGAD * Math.sin(OMEGAD * t);
        }

        public static double settleTime(double tolerance) {
            double amplitude = Math.sqrt(1.0 + (DECAY / OMEGAD) * (DECAY / OMEGAD));
            return Math.max(0.0, Math.log(amplitude / tolerance) / DECAY);
        }
    }

    public static final class Orbit {
        public double centerX = 201.0, centerY = 136.0;
        public double avatarRadius = 60.0;
        private double cruiseValue = 0.35;
        public double minX = 0.0, minY = 0.0, maxX = 402.0, maxY = 402.0;
        public boolean reduceMotion;
        public final boolean keepsHeldGiftCentered;
        private double direction = 1.0;
        private static final double MAX_SPEED = 8.0;
        private static final double REFERENCE = 138.0;
        public static final double REACH = 1.1;
        public static final double TAP_DURATION = 0.5;

        public final ArrayList<Satellite> satellites = new ArrayList<>();
        public double crowd = 1.0;
        private double groove, throb;

        private static final int TOUCH_NONE = 0, TOUCH_SPIN = 1, TOUCH_HOLD = 2;
        private int touch = TOUCH_NONE;
        private Satellite heldSatellite;
        private double holdSince;
        private boolean hasHoldOrigin;
        private double holdOriginX, holdOriginY;
        private double translationW, translationH, lastTranslationW, lastTranslationH;
        private final HashMap<Satellite, Double> lagScratch = new HashMap<>();
        private final ArrayList<Satellite> orderScratch = new ArrayList<>();

        public Orbit(List<String> ids) { this(ids, false); }

        public Orbit(List<String> ids, boolean keepsHeldGiftCentered) {
            this.keepsHeldGiftCentered = keepsHeldGiftCentered;
            setIds(ids);
            for (Satellite s : satellites) s.presence = 1.0;
        }

        public double getCruise() { return cruiseValue; }
        public void setCruise(double value) {
            cruiseValue = value;
            for (Satellite s : satellites) s.speed = cruiseValue * direction;
        }

        public void setPresence(double value, double velocity) {
            for (Satellite s : satellites) {
                if (!s.leaving) { s.presence = value; s.presenceVelocity = velocity; }
            }
        }

        public void settleCrowd() {
            int members = 0;
            for (Satellite s : satellites) if (!s.leaving) members++;
            crowd = crowdScale(Math.max(members, 1));
        }

        public void setIds(List<String> ids) {
            HashMap<String, Integer> indices = new HashMap<>();
            for (int i = 0; i < ids.size(); i++) {
                String id = ids.get(i);
                if (!indices.containsKey(id)) indices.put(id, i);
            }
            for (Satellite s : satellites) {
                Integer index = indices.get(s.id);
                if (index != null) { s.index = index; s.leaving = false; }
                else s.leaving = true;
            }
            Double base = null;
            for (Satellite s : satellites) {
                if (!s.leaving && s.index == 0) { base = s.angle; break; }
            }
            if (base == null) {
                for (Satellite s : satellites) if (!s.leaving) { base = s.angle; break; }
            }
            double baseAngle = base == null ? 0.6 : base;
            for (int index = 0; index < ids.size(); index++) {
                String id = ids.get(index);
                Integer first = indices.get(id);
                if (first == null || first != index || containsId(id)) continue;
                double angle;
                Satellite partner = null;
                for (Satellite s : satellites) {
                    if (!s.leaving && s.index == index - 3) { partner = s; break; }
                }
                if (partner != null) angle = partner.angle + Math.PI;
                else angle = baseAngle + 2.0 * Math.PI / 3.0 * (index % 3);
                satellites.add(new Satellite(id, index, angle, cruiseValue * direction));
            }
            if (touch == TOUCH_HOLD && heldSatellite != null && heldSatellite.leaving) touch = TOUCH_NONE;
            Collections.sort(satellites, new Comparator<Satellite>() {
                @Override public int compare(Satellite a, Satellite b) {
                    if (a.leaving != b.leaving) return a.leaving ? 1 : -1;
                    return Integer.compare(a.index, b.index);
                }
            });
        }

        private boolean containsId(String id) {
            for (Satellite s : satellites) if (s.id.equals(id)) return true;
            return false;
        }

        public void setAngle(String id, double angle) {
            for (Satellite s : satellites) if (s.id.equals(id)) s.angle = angle;
        }

        public Satellite satellite(String id) {
            for (Satellite s : satellites) if (s.id.equals(id)) return s;
            return null;
        }

        public List<Moment> step(double rawDt, double now, Pulse pulse) {
            double dt = clamp(rawDt, 0.0, 1.0 / 30.0);
            Satellite held = touch == TOUCH_HOLD ? heldSatellite : null;
            formation(lagScratch);
            int members = 0;
            for (Satellite s : satellites) if (!s.leaving) members++;
            double tightness = crowdScale(Math.max(members, 1));
            crowd += (tightness - crowd) * (1.0 - Math.exp(-dt / 0.4));
            double grooveTarget = cruiseValue * direction * pulse.on * 0.35 * pulse.energy;
            groove += (grooveTarget - groove) * (1.0 - Math.exp(-dt / 0.4));
            throb += (pulse.on * pulse.beat - throb) * (1.0 - Math.exp(-dt / 0.08));

            Pt home = new Pt();
            for (Satellite s : satellites) {
                s.held = s == held;
                if (!s.held && !s.landing) {
                    if (touch != TOUCH_SPIN) {
                        Double l = lagScratch.get(s);
                        double correction = clamp(-0.6 * (l == null ? 0.0 : l), -0.55, 0.55);
                        double target = cruiseValue * direction * (1.0 + correction * (cruiseValue > 0.0 ? 1.0 : 0.0));
                        s.speed += (target - s.speed) * (1.0 - Math.exp(-dt / 0.9));
                    }
                    s.speed = clamp(s.speed, -MAX_SPEED, MAX_SPEED);
                    s.angle += (s.speed + groove) * dt;
                }

                boolean rm = reduceMotion;
                s.growVelocity += (200.0 * ((s.held ? 1.0 : 0.0) - s.grow)
                        - (rm ? damping(200.0) : 15.0) * s.growVelocity) * dt;
                s.grow += s.growVelocity * dt;
                s.presenceVelocity += (PresenceSpring.STIFFNESS * ((s.leaving ? 0.0 : 1.0) - s.presence)
                        - (rm ? damping(PresenceSpring.STIFFNESS)
                              : (s.leaving ? 14.0 : PresenceSpring.DAMPING)) * s.presenceVelocity) * dt;
                s.presence += s.presenceVelocity * dt;
                if (s.leaving) s.presence = Math.max(s.presence, 0.0);
                double lift = clamp(s.grow, 0.0, 1.0);

                s.ring.point(s.angle, centerX, centerY, home);
                double tx = 0.0, ty = 0.0, tz = 0.0;
                if (s.held) {
                    double margin = s.radius * 0.45;
                    double px, py;
                    if (hasHoldOrigin) {
                        px = holdOriginX + translationW;
                        py = holdOriginY + translationH;
                        double[] softened = soften(px, py, margin, true, holdOriginX, holdOriginY);
                        px = softened[0]; py = softened[1];
                    } else {
                        Vec reach = tether(translationW, translationH, new Vec());
                        double[] softened = soften(home.x + reach.dx - 34.0 * lift,
                                home.y + reach.dy - 46.0 * lift, margin, false, 0, 0);
                        px = softened[0]; py = softened[1];
                    }
                    tx = px - home.x;
                    ty = py - home.y;
                    tz = Math.max(0.0, 40.0 - home.z);
                }
                double k = s.held ? 260.0 : 90.0;
                double c = s.held ? (rm ? damping(260.0) : 26.0) : (rm ? damping(90.0) : 9.0);
                s.offsetVelocity.x += ((tx - s.offset.x) * k - s.offsetVelocity.x * c) * dt;
                s.offsetVelocity.y += ((ty - s.offset.y) * k - s.offsetVelocity.y * c) * dt;
                s.offsetVelocity.z += ((tz - s.offset.z) * k - s.offsetVelocity.z * c) * dt;
                s.offset.x += s.offsetVelocity.x * dt;
                s.offset.y += s.offsetVelocity.y * dt;
                s.offset.z += s.offsetVelocity.z * dt;
                s.position.x = home.x + s.offset.x;
                s.position.y = home.y + s.offset.y;
                s.position.z = home.z + s.offset.z;

                double beatPulse = 0.0;
                if (!s.held && pulse.on > 0.001) {
                    beatPulse = pulse.ripple(Math.hypot(home.x - centerX, home.y - centerY) / 650.0);
                }
                double stiffness = 170.0 - 35.0 * s.ringIndex;
                s.jellyVelocity += (stiffness * (throb - s.jelly)
                        - (rm ? damping(stiffness) : 12.0) * s.jellyVelocity) * dt;
                s.jelly += s.jellyVelocity * dt;
                if (s.launched && s.offset.length() < 3.0 && s.offsetVelocity.length() < 30.0) s.launched = false;
                if (s.landing && Math.abs(s.grow) < 0.025 && Math.abs(s.growVelocity) < 0.3
                        && s.offset.length() < 3.0 && s.offsetVelocity.length() < 30.0) s.landing = false;

                double depth = home.z / s.ring.radius;
                double perspective = 1.0 + 0.32 * depth * (1.0 - lift);
                s.radius = s.ring.size * crowd * (1.0 + 2.0 * lift) * perspective * Math.max(s.presence, 0.0)
                        * (1.0 + 0.12 * beatPulse + 0.02 * pulse.on * pulse.bass);
            }
            for (int i = satellites.size() - 1; i >= 0; i--) {
                Satellite s = satellites.get(i);
                if (s.leaving && s.presence < 0.02) satellites.remove(i);
            }

            strike(dt);

            ArrayList<Moment> moments = new ArrayList<>(satellites.size());
            for (Satellite s : satellites) {
                double px = s.position.x, py = s.position.y;
                if (s.hasLastPosition && dt > 0.0) {
                    double rawX = (px - s.lastX) / dt, rawY = (py - s.lastY) / dt;
                    double kv = 1.0 - Math.exp(-dt / 0.05);
                    s.velocity.dx += (rawX - s.velocity.dx) * kv;
                    s.velocity.dy += (rawY - s.velocity.dy) * kv;
                }
                s.lastX = px; s.lastY = py; s.hasLastPosition = true;

                double lagX = -s.velocity.dx * 0.03, lagY = -s.velocity.dy * 0.03;
                if (s.held) {
                    double away = Math.hypot(s.offset.x, s.offset.y);
                    if (away > 1.0) {
                        double tension = Math.min(away / 220.0, 1.0) * s.radius * 0.4;
                        lagX -= s.offset.x / away * tension;
                        lagY -= s.offset.y / away * tension;
                    }
                }
                double pullDamping = reduceMotion ? damping(170.0) : 9.0;
                s.pullVelocity.dx += (170.0 * (lagX - s.pull.dx) - pullDamping * s.pullVelocity.dx) * dt;
                s.pullVelocity.dy += (170.0 * (lagY - s.pull.dy) - pullDamping * s.pullVelocity.dy) * dt;
                s.pull.dx += s.pullVelocity.dx * dt;
                s.pull.dy += s.pullVelocity.dy * dt;

                double bounce = 0.0;
                if (s.pop != null) {
                    double t = now - s.pop;
                    if (!Double.isFinite(t) || t < -0.05 || t > 1.5) {
                        s.pop = null;
                    } else {
                        double ct = Math.max(0.0, t);
                        bounce = Math.exp(-6.0 * ct) * Math.sin(16.0 * ct);
                    }
                }

                Moment m = new Moment();
                m.id = s.id;
                m.x = px; m.y = py;
                m.z = s.position.z + (s.held || s.landing ? 500.0 : 0.0);
                m.radius = s.radius * (1.0 + 0.1 * bounce);
                m.pullWidth = s.pull.dx; m.pullHeight = s.pull.dy;
                m.squashWidth = s.squash.dx; m.squashHeight = s.squash.dy;
                m.pop = bounce;
                m.isPlaying = s.held;
                m.grow = s.grow;
                m.held = s.held;
                m.glow = Math.min(0.25 * pulse.on * pulse.bass + 0.55 * throb, 1.0);
                m.liquid = Math.min(1.0 + 0.4 * pulse.on * pulse.bass + 0.5 * Math.abs(s.jelly), 1.5);
                m.beat = throb;
                m.presence = s.presence;
                m.ringIndex = s.ringIndex;
                moments.add(m);
            }
            Collections.sort(moments, new Comparator<Moment>() {
                @Override public int compare(Moment a, Moment b) { return Double.compare(a.z, b.z); }
            });
            return moments;
        }

        public boolean isMoving() {
            if (touch != TOUCH_NONE) return true;
            if (cruiseValue != 0.0) return !satellites.isEmpty();
            for (Satellite s : satellites) {
                if (Math.abs(s.speed) > 1e-3 || s.offset.length() > 0.05 || s.offsetVelocity.length() > 0.5
                        || Math.abs(s.grow) > 1e-3 || Math.abs(s.growVelocity) > 1e-2
                        || Math.abs(s.presence - (s.leaving ? 0.0 : 1.0)) > 1e-3 || Math.abs(s.presenceVelocity) > 1e-2
                        || s.pull.length() > 0.05 || s.pullVelocity.length() > 0.5 || s.pop != null
                        || Math.abs(s.jelly) > 1e-3 || s.squash.length() > 1e-3) return true;
            }
            return false;
        }

        private double[] soften(double px, double py, double margin, boolean includeOrigin, double ox, double oy) {
            double loX = minX + margin, hiX = maxX - margin, loY = minY + margin, hiY = maxY - margin;
            if (includeOrigin) {
                loX = Math.min(loX, ox); hiX = Math.max(hiX, ox);
                loY = Math.min(loY, oy); hiY = Math.max(hiY, oy);
            }
            return new double[]{softAxis(px, loX, hiX), softAxis(py, loY, hiY)};
        }

        private static double softAxis(double v, double lo, double hi) {
            if (v < lo) return lo - 16.0 * Math.tanh((lo - v) / 16.0);
            if (v > hi) return hi + 16.0 * Math.tanh((v - hi) / 16.0);
            return v;
        }

        private static double wrapAngle(double a) {
            double x = a % (2.0 * Math.PI);
            if (x > Math.PI) x -= 2.0 * Math.PI;
            if (x <= -Math.PI) x += 2.0 * Math.PI;
            return x;
        }

        private void formation(HashMap<Satellite, Double> out) {
            out.clear();
            orderScratch.clear();
            for (Satellite s : satellites) if (!s.leaving) orderScratch.add(s);
            int n = orderScratch.size();
            if (n <= 1) return;
            double share = 2.0 * Math.PI / n;
            Collections.sort(orderScratch, new Comparator<Satellite>() {
                @Override public int compare(Satellite a, Satellite b) {
                    return Double.compare(wrapAngle(a.angle), wrapAngle(b.angle));
                }
            });
            double sx = 0.0, sy = 0.0;
            for (int k = 0; k < n; k++) {
                Satellite s = orderScratch.get(k);
                sx += Math.cos(s.angle - share * k);
                sy += Math.sin(s.angle - share * k);
            }
            double phase = Math.atan2(sy, sx);
            for (int k = 0; k < n; k++) {
                Satellite s = orderScratch.get(k);
                out.put(s, wrapAngle(s.angle - phase - share * k) * direction);
            }
        }

        private void strike(double dt) {
            if (dt <= 0.0) return;
            HashMap<Satellite, Vec> dents = new HashMap<>();
            Vec tangent = new Vec();
            for (Satellite a : satellites) {
                if (!a.launched || a.held) continue;
                for (Satellite b : satellites) {
                    if (b == a || b.held) continue;
                    double gap = a.radius + b.radius + 4.0;
                    double depth = 1.0 - Math.min(Math.abs(a.position.z - b.position.z) / (gap * 1.5), 1.0);
                    if (depth <= 0.0) continue;
                    double dx = b.position.x - a.position.x, dy = b.position.y - a.position.y;
                    double distance = Math.hypot(dx, dy);
                    if (distance < 0.01) { dx = 1.0; dy = 0.0; distance = 0.01; }
                    double overlap = gap - distance;
                    if (overlap <= 0.0) continue;
                    double nx = dx / distance, ny = dy / distance;
                    double relX = b.offsetVelocity.x - a.offsetVelocity.x;
                    double relY = b.offsetVelocity.y - a.offsetVelocity.y;
                    double closing = relX * nx + relY * ny;
                    double force = (260.0 * overlap - 40.0 * Math.min(closing, 0.0)) * depth;
                    push(a, -nx * force * 0.5, -ny * force * 0.5, dt, tangent);
                    push(b, nx * force * 0.5, ny * force * 0.5, dt, tangent);
                    double dent = Math.min(overlap / Math.max(Math.min(a.radius, b.radius), 1.0), 0.3);
                    Vec da = dents.get(a);
                    if (da == null) { da = new Vec(); dents.put(a, da); }
                    da.dx += nx * dent; da.dy += ny * dent;
                    Vec db = dents.get(b);
                    if (db == null) { db = new Vec(); dents.put(b, db); }
                    db.dx -= nx * dent; db.dy -= ny * dent;
                }
                if (Math.abs(a.position.z) >= avatarRadius) continue;
                double dx = a.position.x - centerX, dy = a.position.y - centerY;
                double distance = Math.max(Math.hypot(dx, dy), 0.01);
                double overlap = avatarRadius + a.radius * 0.7 - distance;
                if (overlap > 0.0) {
                    double nx = dx / distance, ny = dy / distance;
                    double closing = a.offsetVelocity.x * nx + a.offsetVelocity.y * ny;
                    double force = 260.0 * overlap - 40.0 * Math.min(closing, 0.0);
                    push(a, nx * force, ny * force, dt, tangent);
                }
            }
            double k = 1.0 - Math.exp(-dt / 0.08);
            for (Satellite s : satellites) {
                Vec target = dents.get(s);
                double tx = target == null ? 0.0 : target.dx, ty = target == null ? 0.0 : target.dy;
                s.squash.dx += (tx - s.squash.dx) * k;
                s.squash.dy += (ty - s.squash.dy) * k;
            }
        }

        private void push(Satellite s, double fx, double fy, double dt, Vec rate) {
            s.ring.tangent(s.angle, centerX, centerY, rate);
            double length = Math.max(Math.hypot(rate.dx, rate.dy), 1.0);
            double tx = rate.dx / length, ty = rate.dy / length;
            double along = fx * tx + fy * ty;
            s.speed += along / length * 0.5 * dt;
            s.offsetVelocity.x += (fx - tx * along * 0.5) * dt;
            s.offsetVelocity.y += (fy - ty * along * 0.5) * dt;
        }

        public Satellite hit(double px, double py) {
            boolean onAvatar = Math.hypot(px - centerX, py - centerY) < avatarRadius;
            Satellite best = null;
            for (Satellite s : satellites) {
                if (s.leaving || s.presence <= 0.5 || (onAvatar && s.position.z < 0.0)) continue;
                if (Math.hypot(px - s.position.x, py - s.position.y) >= s.radius * REACH) continue;
                if (best == null || s.position.z > best.position.z) best = s;
            }
            return best;
        }

        public TouchEvent drag(double tw, double th, double startX, double startY, double now) {
            TouchEvent event = null;
            if (touch == TOUCH_NONE) {
                Satellite hit = hit(startX, startY);
                if (hit != null) {
                    touch = TOUCH_HOLD;
                    heldSatellite = hit;
                    holdSince = now;
                    hasHoldOrigin = keepsHeldGiftCentered;
                    if (hasHoldOrigin) {
                        holdOriginX = hit.position.x; holdOriginY = hit.position.y;
                        hit.offsetVelocity.zero();
                    }
                    hit.speed = 0.0;
                    hit.launched = false;
                    hit.landing = false;
                    event = new TouchEvent(TouchEvent.GRABBED, hit.id, false);
                } else {
                    touch = TOUCH_SPIN;
                    for (Satellite s : satellites) { s.speed = 0.0; s.landing = false; }
                    event = new TouchEvent(TouchEvent.SPIN_STARTED, null, false);
                }
                lastTranslationW = 0.0; lastTranslationH = 0.0;
            }
            translationW = tw; translationH = th;
            if (touch == TOUCH_SPIN) {
                double turn = (tw - lastTranslationW) / REFERENCE;
                for (Satellite s : satellites) s.angle -= turn;
            }
            lastTranslationW = tw; lastTranslationH = th;
            return event;
        }

        public TouchEvent release(double tw, double th, double vx, double vy, double now, boolean wasDragged) {
            int ended = touch;
            Satellite s = heldSatellite;
            double since = holdSince;
            boolean centered = hasHoldOrigin;
            touch = TOUCH_NONE;
            heldSatellite = null;
            hasHoldOrigin = false;
            if (ended == TOUCH_HOLD && s != null) {
                boolean tapSized = Math.hypot(tw, th) < 8.0;
                if (centered && !wasDragged && tapSized) {
                    s.offsetVelocity.x = 0.0;
                    s.offsetVelocity.y = reduceMotion ? 0.0 : 240.0;
                    s.offsetVelocity.z = 0.0;
                    s.landing = true;
                } else {
                    Pt position = new Pt(s.position);
                    s.angle = s.ring.nearestFront(position.x, position.y, centerX, centerY);
                    Pt home = s.ring.point(s.angle, centerX, centerY, new Pt());
                    s.offset.x = position.x - home.x;
                    s.offset.y = position.y - home.y;
                    s.offset.z = position.z - home.z;
                    Vec tangent = s.ring.tangent(s.angle, centerX, centerY, new Vec());
                    double along = (vx * tangent.dx + vy * tangent.dy)
                            / Math.max(tangent.dx * tangent.dx + tangent.dy * tangent.dy, 1.0);
                    s.speed = clamp(along, -MAX_SPEED, MAX_SPEED);
                    double restX = vx - tangent.dx * along, restY = vy - tangent.dy * along;
                    double restSpeed = Math.hypot(restX, restY);
                    if (restSpeed > 1500.0) { restX *= 1500.0 / restSpeed; restY *= 1500.0 / restSpeed; }
                    s.offsetVelocity.x = restX;
                    s.offsetVelocity.y = restY;
                    s.offsetVelocity.z = 0.0;
                    s.launched = true;
                }
                if (now - since < TAP_DURATION && tapSized && (centered || !wasDragged)) {
                    if (!reduceMotion) s.pop = now;
                    return new TouchEvent(TouchEvent.TAPPED, s.id, false);
                }
                return new TouchEvent(TouchEvent.RELEASED, s.id, false);
            }
            if (ended == TOUCH_SPIN) {
                double speed = clamp(-vx / REFERENCE, -MAX_SPEED, MAX_SPEED);
                for (Satellite sat : satellites) sat.speed = speed;
                if (Math.abs(speed) > 0.25) direction = speed > 0.0 ? 1.0 : -1.0;
                return new TouchEvent(TouchEvent.SPIN_RELEASED, null, Math.abs(vx) > 300.0);
            }
            return null;
        }

        public void cancelTouch() {
            if (touch == TOUCH_HOLD && heldSatellite != null) {
                Satellite s = heldSatellite;
                Pt position = new Pt(s.position);
                s.angle = s.ring.nearestFront(position.x, position.y, centerX, centerY);
                Pt home = s.ring.point(s.angle, centerX, centerY, new Pt());
                s.offset.x = position.x - home.x;
                s.offset.y = position.y - home.y;
                s.offset.z = position.z - home.z;
                s.offsetVelocity.zero();
                s.speed = 0.0;
            }
            touch = TOUCH_NONE;
            heldSatellite = null;
            hasHoldOrigin = false;
        }

        public boolean hasTouch() { return touch != TOUCH_NONE; }
    }

    // MARK: - Gates, lens and flight (ProfileGiftOrbits.swift / ProfileGiftDropPlacement.swift)

    public static double goneScroll() {
        return IosgramProfileV2Model.SUCTION_START
                + 0.72 * (IosgramProfileV2Model.SUCTION_END - IosgramProfileV2Model.SUCTION_START);
    }

    public static final class Gates {
        public double shown, scatterTarget, suck;
        public boolean isInteractive, isGone;
    }

    public static Gates gates(boolean isEditing, boolean isSearching, boolean isSelecting,
                              double expand, boolean expandIsRising, double suction, double scroll, Gates out) {
        if (out == null) out = new Gates();
        out.scatterTarget = expandIsRising
                ? IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(expand, 0.02, 0.25))
                : IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(expand, 0.05, 0.6));
        out.suck = IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(suction, 0.0, 0.7));
        out.shown = (isEditing || isSearching || isSelecting) ? 0.0 : 1.0;
        out.isGone = scroll >= goneScroll() || expand >= 0.999;
        out.isInteractive = out.shown > 0.0 && expand < 0.02 && out.suck < 0.05;
        return out;
    }

    public static final double LENS_STRENGTH = 3.5;
    public static final double LENS_MAGNIFICATION = Math.min(0.34 * LENS_STRENGTH, 0.7);
    public static final double LENS_RIM_PULL = 0.42 * LENS_STRENGTH;

    public static double lensProfile(double rho) {
        return 1.0 - LENS_MAGNIFICATION * (1.0 - rho * rho) + LENS_RIM_PULL * Math.pow(rho, 4.0);
    }

    public static double lensAmount(double radius) { return radius * (LENS_RIM_PULL + 0.02) * 1.1; }

    public static double lensNextAmount(double radius, double current) {
        double needed = lensAmount(radius);
        if (current >= needed && current <= needed * 1.3) return current;
        return Math.ceil(needed * 1.15 / 2.0) * 2.0;
    }

    /** x, y, side of the lens capture in points. */
    public static double[] lensFrame(double cx, double cy, double radius, double amount, double[] out) {
        double side = Math.max(32.0, Math.ceil((radius + amount + 2.0) * 2.0 / 32.0) * 32.0);
        out[0] = Math.round(cx - side * 0.5);
        out[1] = Math.round(cy - side * 0.5);
        out[2] = side;
        return out;
    }

    public static final class Surface {
        public final double radius, side;
        Surface(double radius, double side) { this.radius = radius; this.side = side; }
    }

    public static Surface surface(int ringIndex) {
        double radius = Ring.ALL[ringIndex].size * 1.32;
        double reach = radius * 2.0 * 1.14 + 48.0 + radius * 0.55 * 2.0;
        return new Surface(radius, Math.ceil(reach / 16.0) * 16.0);
    }

    public static Vec surfacePull(double pullW, double pullH, double radius, double renderRadius, Vec out) {
        double length = Math.hypot(pullW, pullH);
        if (length <= 0.01 || radius <= 0.0) { out.zero(); return out; }
        double limit = radius * 0.55;
        double k = limit * Math.tanh(length / limit) / length * (renderRadius / radius);
        out.set(pullW * k, pullH * k);
        return out;
    }

    public static final class Flight {
        public double spread, spreadVelocity, scatter, scatterVelocity, vanish, fading, spreadTarget, scatterTarget;
        public Flight(double spread, double scatter) {
            this.spread = spread; this.scatter = scatter;
            this.spreadTarget = spread; this.scatterTarget = scatter;
        }
    }

    public static final class PlacementInputs {
        public double centerX, centerY, suckCenterX, suckCenterY;
        public double stretch, expand;
        public boolean expandIsRising;
        public Gates gates;
        public double shownFade = 1.0;
        public boolean reduceMotion;
    }

    public static final class Placement {
        public double x, y, radius, alpha, out, sucked;
        public boolean isFront;
    }

    /** flightHolder[0] supplies the previous flight (nullable) and receives the updated one. */
    public static Placement place(Moment m, Flight[] flightHolder, PlacementInputs inputs, double dt,
                                  boolean isClockRunning, Placement out) {
        if (out == null) out = new Placement();
        double ring = m.ringIndex;
        Gates gates = inputs.gates;
        double scatterTarget = gates.scatterTarget;
        double spreadTarget = Math.max(inputs.stretch, 0.0) * (0.45 + 0.12 * ring);
        Flight flight = flightHolder[0] != null ? flightHolder[0] : new Flight(spreadTarget, scatterTarget);
        flightHolder[0] = flight;
        if (dt > 0.0) {
            double[] r = IosgramProfileV2Model.advanceSpring(flight.spread, flight.spreadVelocity, spreadTarget,
                    0.34 + 0.04 * ring, inputs.reduceMotion ? 0.0 : 0.18, dt);
            flight.spread = r[0]; flight.spreadVelocity = r[1];
            if (scatterTarget > 0.5) {
                r = IosgramProfileV2Model.advanceSpring(flight.scatter, flight.scatterVelocity, scatterTarget,
                        0.3 + 0.03 * ring, 0.0, dt);
            } else {
                r = IosgramProfileV2Model.advanceSpring(flight.scatter, flight.scatterVelocity, scatterTarget,
                        0.6 + 0.07 * ring, inputs.reduceMotion ? 0.0 : 0.3, dt);
            }
            flight.scatter = r[0]; flight.scatterVelocity = r[1];
        } else if (!isClockRunning) {
            flight.spread = spreadTarget; flight.spreadVelocity = 0.0;
            flight.scatter = scatterTarget; flight.scatterVelocity = 0.0;
        }
        flight.spreadTarget = spreadTarget;
        flight.scatterTarget = scatterTarget;

        double dx = m.x - inputs.centerX, dy = m.y - inputs.centerY;
        double r = Math.max(Math.hypot(dx, dy), 1.0);
        double push = flight.spread + 300.0 * flight.scatter;
        double px = m.x + dx / r * push;
        double py = m.y + dy / r * push;
        double outFraction = clamp(flight.scatter, 0.0, 1.0);
        double sucked = 0.0;
        if (gates.suck > 0.001) {
            double relX = px - inputs.centerX, relY = py - inputs.centerY;
            double delay = 0.3 * Math.min(Math.hypot(relX, relY) / 250.0, 1.0);
            sucked = clamp((gates.suck - delay) / (1.0 - delay), 0.0, 1.0);
            double e = sucked * sucked;
            double turn = 1.3 * e * (relX < 0.0 ? -1.0 : 1.0);
            double c = Math.cos(turn), s = Math.sin(turn);
            // Interpolate the orbit anchor continuously from current avatar center to island center
            // so delayed drops (sucked == 0, e == 0) never snap upward toward the island.
            double anchorX = inputs.centerX + (inputs.suckCenterX - inputs.centerX) * e;
            double anchorY = inputs.centerY + (inputs.suckCenterY - inputs.centerY) * e;
            px = anchorX + (relX * c - relY * s) * (1.0 - e);
            py = anchorY + (relX * s + relY * c) * (1.0 - e);
        }
        double gone = IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(outFraction, 0.25, 0.7));
        double fading = inputs.expandIsRising
                ? Math.max(IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(inputs.expand, 0.02, 0.2)), gone)
                : gone;
        double vanish = Math.max(fading, flight.vanish - dt * 6.0);
        if (dt == 0.0 && !isClockRunning) vanish = fading;
        flight.vanish = vanish;
        flight.fading = fading;
        out.x = px; out.y = py;
        out.alpha = (1.0 - vanish)
                * (1.0 - IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(sucked, 0.8, 1.0)))
                * inputs.shownFade;
        out.radius = m.radius * (1.0 - 0.2 * outFraction) * (1.0 - 0.7 * sucked);
        out.isFront = m.z >= 0.0;
        out.out = outFraction;
        out.sucked = sucked;
        return out;
    }

    // MARK: - Snow globe (ProfileGiftSparkles.swift)

    public static final class Sparkles {
        public static final class Star {
            public double x, y, vx, vy, size, phase, tilt, spin, rate, weight;
            public boolean front, keep;
        }

        public final ArrayList<Star> stars = new ArrayList<>();
        private boolean hasLastCenter;
        private double lastCenterX, lastCenterY, velocityX, velocityY, accelX, accelY;
        public double stir;
        private static final double WALL = 0.78;

        public Sparkles() { this(16, 7L); }

        public Sparkles(int count, long seed) {
            long[] rng = {seed};
            for (int i = 0; i < count; i++) {
                Star s = new Star();
                double angle = random(rng) * 2.0 * Math.PI;
                double r = 0.15 + 0.62 * Math.sqrt(random(rng));
                boolean big = random(rng) < 0.3;
                s.x = Math.cos(angle) * r;
                s.y = Math.sin(angle) * r;
                s.size = big ? 0.085 + 0.03 * random(rng) : 0.055 + 0.025 * random(rng);
                s.phase = random(rng) * 2.0 * Math.PI;
                s.tilt = (random(rng) - 0.5) * 0.9;
                s.spin = (random(rng) - 0.5) * 0.5;
                s.rate = 0.5 + 0.5 * random(rng);
                s.front = i % 3 != 0;
                s.weight = big ? 1.3 : 0.9;
                s.keep = i % 2 == 0;
                stars.add(s);
            }
        }

        private static double random(long[] rng) {
            rng[0] = rng[0] * 6364136223846793005L + 1442695040888963407L;
            return (double) (rng[0] >>> 11) / (double) (1L << 53);
        }

        public void step(double rawDt, double cx, double cy, double radius, double grow, double kick) {
            double dt = clamp(rawDt, 0.0, 1.0 / 30.0);
            if (dt <= 0.0 || !hasLastCenter || radius <= 1.0) {
                lastCenterX = cx; lastCenterY = cy; hasLastCenter = true;
                return;
            }
            double rawX = (cx - lastCenterX) / dt, rawY = (cy - lastCenterY) / dt;
            double prevX = velocityX, prevY = velocityY;
            double kv = 1.0 - Math.exp(-dt / 0.03);
            velocityX += (rawX - velocityX) * kv;
            velocityY += (rawY - velocityY) * kv;
            double ka = 1.0 - Math.exp(-dt / 0.05);
            accelX += ((velocityX - prevX) / dt - accelX) * ka;
            accelY += ((velocityY - prevY) / dt - accelY) * ka;
            lastCenterX = cx; lastCenterY = cy;

            double inertia = 0.9 / radius;
            double pushX = -accelX * inertia, pushY = -accelY * inertia;
            double shake = Math.hypot(accelX, accelY) / radius;
            stir = Math.min(stir + shake * dt * 0.08, 1.0);
            stir = Math.max(stir, 0.22 * kick);
            stir *= Math.exp(-dt / 1.6);

            double big = clamp(grow, 0.0, 1.0);
            double reach = 0.34 + 0.18 * big;
            int n = stars.size();
            double[] spreadX = new double[n], spreadY = new double[n];
            for (int i = 0; i < n; i++) {
                if (!stars.get(i).keep && big >= 0.5) continue;
                for (int j = i + 1; j < n; j++) {
                    if (!stars.get(j).keep && big >= 0.5) continue;
                    double dx = stars.get(i).x - stars.get(j).x, dy = stars.get(i).y - stars.get(j).y;
                    double d = Math.max(Math.hypot(dx, dy), 0.001);
                    if (d >= reach) continue;
                    double f = (reach - d) / reach * 2.4;
                    spreadX[i] += dx / d * f; spreadY[i] += dy / d * f;
                    spreadX[j] -= dx / d * f; spreadY[j] -= dy / d * f;
                }
            }
            for (int i = 0; i < n; i++) {
                Star star = stars.get(i);
                double px = star.x, py = star.y;
                double r = Math.hypot(px, py);
                double swirl = 0.08 + 0.9 * stir;
                double flowX = -py * swirl, flowY = px * swirl;
                if (stir > 0.02) {
                    double eddy = Math.sin(px * 5.0 + star.phase * 3.0) * Math.cos(py * 4.0 - star.phase);
                    flowX += eddy * 1.2 * stir;
                    flowY += Math.cos(px * 4.0 + star.phase) * 1.2 * stir;
                }
                double drag = 3.0 - 1.8 * stir;
                double ax = pushX * star.weight + (flowX - star.vx) * drag;
                double ay = pushY * star.weight + (flowY - star.vy) * drag;
                ay += 0.03 * star.weight * (1.0 - stir);
                ax += spreadX[i]; ay += spreadY[i];
                double gift = 0.36 + 0.06 * big;
                if (r < gift && r > 0.001) {
                    ax += px / r * (gift - r) * 6.0;
                    ay += py / r * (gift - r) * 6.0;
                }
                if (r > WALL) {
                    double over = r - WALL;
                    ax -= px / r * over * 90.0;
                    ay -= py / r * over * 90.0;
                }
                star.vx += ax * dt; star.vy += ay * dt;
                double speed = Math.hypot(star.vx, star.vy);
                if (speed > 5.0) { star.vx *= 5.0 / speed; star.vy *= 5.0 / speed; }
                star.x += star.vx * dt; star.y += star.vy * dt;
                double out = Math.hypot(star.x, star.y);
                if (out > 0.88) { star.x *= 0.88 / out; star.y *= 0.88 / out; }
            }
        }

        /** Eight floats per star: x, y, size, cos, sin, iconAlpha, haloAlpha, front. */
        public float[] packed(double radius, double time, double grow, double beat) {
            double big = clamp(grow, 0.0, 1.0);
            float[] out = new float[stars.size() * 8];
            int count = 0;
            for (Star star : stars) {
                double presence = star.keep ? 1.0 : 1.0 - big;
                if (presence < 0.02) continue;
                double twinkle = Math.min((0.5 + 0.5 * Math.sin(time * star.rate + star.phase))
                        * presence * (1.0 + 0.8 * beat), 1.0);
                double size = star.size * radius * (0.8 + 0.2 * twinkle) * (star.keep ? 1.0 + 2.0 * big : 1.0)
                        * (1.0 + 0.45 * beat);
                double spread = radius * (1.0 + 0.1 * beat);
                double angle = -(star.tilt + star.spin * time);
                int k = count * 8;
                out[k] = (float) (star.x * spread);
                out[k + 1] = (float) (star.y * spread);
                out[k + 2] = (float) size;
                out[k + 3] = (float) Math.cos(angle);
                out[k + 4] = (float) Math.sin(angle);
                out[k + 5] = (float) ((0.35 + 0.55 * twinkle) * presence);
                out[k + 6] = (float) (0.4 * twinkle);
                out[k + 7] = star.front ? 1.0f : 0.0f;
                count++;
            }
            if (count == 0) return new float[]{1e4f, 1e4f, 1.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f};
            if (count == stars.size()) return out;
            float[] trimmed = new float[count * 8];
            System.arraycopy(out, 0, trimmed, 0, trimmed.length);
            return trimmed;
        }
    }
}
