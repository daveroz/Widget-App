package app.currencyexchange.widget;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;

/**
 * The helicopter (2.56): the user's model, "HELICOPTER" by pranav27 on Sketchfab (CC-BY-4.0), cut by tools/heli from
 * 290,000 triangles to under 800 and drawn in 3D (assets/heli.bin): far faces to near, each lit by the sun as the
 * city's buildings are, its glass catching the sky, its skids as lines, its five blades turning over it in a faint
 * disc, and at night its red beacons flashing, a white strobe on its fin and its red and green lights on its tail.
 *
 * It flies as a helicopter does, never bobbing: steady in height (climbing or descending slowly, if at all), its nose
 * down as it flies on, banking into its turns, lifting its nose to slow down and dipping it to speed up. Each city has
 * its own pass, as often as the plane in the distance (every 46 to 80 s, since 2.58): straight across, a long banked
 * curve, or a stop to hover, turn on the spot and fly back the way it came. A pass starts and ends out of sight.
 */
final class Heli {
    private Heli() {}

    static final int PAINT = 0, DARK = 1, MID = 2, GLASS = 3;

    /** The model: metres, its nose to +z, up +y and its left +x. */
    static final class Model {
        float[] v, n;
        int[] f;
        byte[] col;
        float[][] lines;
        byte[] lineCol;
        float[] lineW;
        float hx, hy, hz;
        float[] blades; // azimuth, root, tip, chord, height of the tip over the hub; per blade
        float[] lights;
        byte[] lightKind; // 0 red beacon, 1 white strobe, 2 red (left), 3 green (right)
    }

    private static Model model;
    private static boolean tried;

    /** The model, read once (null if it can't be). */
    static synchronized Model model() {
        if (model != null || tried) return model;
        tried = true;
        try (InputStream in = WorldScene.open("heli.bin")) {
            if (in == null) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int k; (k = in.read(buf)) > 0; ) bo.write(buf, 0, k);
            ByteBuffer b = ByteBuffer.wrap(bo.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
            if (b.get() != 'H' || b.get() != 'E' || b.get() != 'L' || b.get() != '2') return null;
            Model m = new Model();
            int nv = b.getInt();
            m.v = new float[3 * nv];
            for (int i = 0; i < 3 * nv; i++) m.v[i] = b.getShort() / 1000f;
            int nt = b.getInt();
            m.f = new int[3 * nt];
            m.col = new byte[nt];
            for (int i = 0; i < nt; i++) {
                m.f[3 * i] = b.getShort() & 0xFFFF;
                m.f[3 * i + 1] = b.getShort() & 0xFFFF;
                m.f[3 * i + 2] = b.getShort() & 0xFFFF;
                m.col[i] = b.get();
            }
            m.n = new float[3 * nt];
            for (int j = 0; j < nt; j++) {
                int a0 = 3 * m.f[3 * j], a1 = 3 * m.f[3 * j + 1], a2 = 3 * m.f[3 * j + 2];
                float ux = m.v[a1] - m.v[a0], uy = m.v[a1 + 1] - m.v[a0 + 1], uz = m.v[a1 + 2] - m.v[a0 + 2];
                float vx = m.v[a2] - m.v[a0], vy = m.v[a2 + 1] - m.v[a0 + 1], vz = m.v[a2 + 2] - m.v[a0 + 2];
                float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
                float l = (float) Math.sqrt(x * x + y * y + z * z);
                if (l < 1e-9f) l = 1f;
                m.n[3 * j] = x / l;
                m.n[3 * j + 1] = y / l;
                m.n[3 * j + 2] = z / l;
            }
            int nl = b.getInt();
            m.lines = new float[nl][];
            m.lineCol = new byte[nl];
            m.lineW = new float[nl];
            for (int i = 0; i < nl; i++) {
                m.lineCol[i] = b.get();
                m.lineW[i] = b.getFloat();
                int np = b.getInt();
                m.lines[i] = new float[3 * np];
                for (int k = 0; k < 3 * np; k++) m.lines[i][k] = b.getShort() / 1000f;
            }
            m.hx = b.getFloat();
            m.hy = b.getFloat();
            m.hz = b.getFloat();
            b.getFloat();
            b.getFloat();
            b.getFloat(); // the mast's axis: straight up the model
            int nb = b.getInt();
            m.blades = new float[5 * nb];
            for (int i = 0; i < 5 * nb; i++) m.blades[i] = b.getFloat();
            int nlt = b.getInt();
            m.lights = new float[3 * nlt];
            m.lightKind = new byte[nlt];
            for (int i = 0; i < nlt; i++) {
                m.lightKind[i] = b.get();
                m.lights[3 * i] = b.getFloat();
                m.lights[3 * i + 1] = b.getFloat();
                m.lights[3 * i + 2] = b.getFloat();
            }
            model = m;
        } catch (Exception ignored) { }
        return model;
    }

    /** One pass: its kind, its way, how far off, how fast, where on screen. */
    static final class Flight {
        int kind; // 0 straight across, 1 a banked curve, 2 a stop to hover and turn back
        float dir, yaw0, turn, v0, climb, T, D, Y, X0, Z0, tRef, xRef;
        float tDecel, tHover, tTurn, tAccel;
        // 2.58: when it has left the screen (its pass ends only then), and how often it comes (as often as the plane)
        float end, period, phase;
        boolean fade; // still in sight at the longest a pass may last: it fades out instead (no city is like that)
    }

    private static final java.util.HashMap<String, Flight> FLIGHTS = new java.util.HashMap<>();
    private static final float LONGEST = 40f;

    /** The city's pass, worked out once for each size of cell. */
    static Flight flight(long seed, float w, float h, float px) {
        String key = seed + "|" + w + "|" + h + "|" + px;
        synchronized (FLIGHTS) {
            Flight fl = FLIGHTS.get(key);
            if (fl == null) {
                if (FLIGHTS.size() > 64) FLIGHTS.clear();
                fl = plan(seed, w, h, px);
                FLIGHTS.put(key, fl);
            }
            return fl;
        }
    }

    private static final float G = 9.81f, DT = 0.05f;
    private static final float TD = 7f, TA = 7f, HOLD = 1.6f, TURN = 4.6f; // slowing, holding, turning, speeding up (s)

    /** The pass a city's helicopter flies (the same every time for the same city and cell). */
    private static Flight plan(long seed, float w, float h, float px) {
        Random r = new Random(seed ^ 0x4E11CL);
        Flight fl = new Flight();
        boolean right = r.nextBoolean();
        fl.dir = right ? 1 : -1;
        float k = r.nextFloat();
        fl.kind = k < 0.45f ? 0 : k < 0.75f ? 1 : 2;
        float focal = 1.2f * w;
        // some 20 dp long (a light twin 10.2 m long, as far off as that makes it), a little nearer or farther each city
        fl.D = LENGTH * focal / (20f * px) * (0.85f + 0.3f * r.nextFloat());
        float yFrac = 0.25f + 0.12f * r.nextFloat();
        fl.Y = (h * CityScene.HORIZON - h * yFrac) * fl.D / focal; // its height over the eye
        fl.v0 = 11f + 5f * r.nextFloat(); // 40 to 58 km/h: over the city, not in a hurry
        float half = w * 0.5f * fl.D / focal, margin = 9f;
        fl.yaw0 = (right ? 0f : (float) Math.PI) + (float) Math.toRadians((r.nextFloat() - 0.5f) * 24f);
        fl.climb = (r.nextFloat() - 0.5f) * 1.2f;
        if (fl.kind == 0) {
            fl.T = (2f * half + 2f * margin) / fl.v0 * 1.3f;
            fl.tRef = fl.T / 2f;
            fl.xRef = (r.nextFloat() - 0.5f) * 0.2f * half;
        } else if (fl.kind == 1) {
            // mostly turning away into the distance (heading grows to its left: away for one going right)
            fl.turn = (float) Math.toRadians((25f + 20f * r.nextFloat()) * (r.nextFloat() < 0.65f ? fl.dir : -fl.dir));
            fl.T = (2f * half + 2f * margin) / fl.v0 * 1.55f;
            fl.tRef = fl.T / 2f;
            fl.xRef = (r.nextFloat() - 0.5f) * 0.2f * half;
        } else {
            fl.climb = 0f;
            fl.yaw0 = right ? 0f : (float) Math.PI;
            fl.turn = (float) Math.toRadians((160f + 40f * r.nextFloat()) * (r.nextBoolean() ? 1 : -1));
            fl.xRef = -fl.dir * (0.1f + 0.15f * r.nextFloat()) * 2f * half; // where it hovers, on the side it came in
            float run = half + margin + fl.dir * fl.xRef; // from off screen to there
            fl.tDecel = Math.max(0f, (run - fl.v0 * TD / 2f) / fl.v0);
            fl.tHover = fl.tDecel + TD;
            fl.tTurn = fl.tHover + HOLD;
            fl.tAccel = fl.tTurn + TURN + 0.4f;
            fl.tRef = fl.tHover;
            fl.T = fl.tAccel + TA / 2f + (half + margin + Math.abs(fl.xRef)) / fl.v0 + 3f;
        }
        // where it starts, so that at tRef it is at xRef, D ahead; and when it has flown out of sight (2.58: the pass
        // ended at a set time, and a curve away into the distance, slowing on screen as it went, could still be in sight
        // then and vanish). A curve that would take too long to leave turns less.
        for (int tries = 0; ; tries++) {
            float[] s = new float[3];
            integrate(fl, fl.tRef, s);
            fl.X0 = fl.xRef - s[0];
            fl.Z0 = fl.D - s[1];
            fl.end = leaves(fl, w, h);
            if (fl.end > 0f || fl.kind != 1 || tries >= 3) break;
            fl.turn *= 0.6f;
        }
        if (fl.end < 0f) {
            fl.end = LONGEST;
            fl.fade = true;
        }
        // as often as the plane in the distance: every 46 to 80 s (2.58; it was every 95 to 165 s), and never so soon
        // that a pass would start before the last has gone
        Random rt = new Random(seed ^ 0x4E11L);
        fl.period = Math.max(46 + rt.nextInt(34), fl.end + 6f);
        fl.phase = rt.nextFloat() * fl.period;
        return fl;
    }

    /** Whether it is out of the cell at (x, y) on screen, {@code z} metres off: the whole of it, rotor and tail. */
    private static boolean outside(float x, float y, float z, float w, float h) {
        float r = 6.5f * 1.2f * w / z + 2f;
        return x + r < 0f || x - r > w || y + r < 0f || y - r > h;
    }

    /** When, after its middle, it has flown out of the cell; -1 if not within the longest a pass may last. */
    private static float leaves(Flight fl, float w, float h) {
        float focal = 1.2f * w, x = 0f, z = 0f;
        int n = (int) (LONGEST / DT);
        for (int i = 0; i < n; i++) {
            float tm = (i + 0.5f) * DT, v = speed(fl, tm), a = heading(fl, tm);
            x += v * (float) Math.cos(a) * DT;
            z += v * (float) Math.sin(a) * DT;
            float t = (i + 1) * DT;
            if (t <= fl.tRef) continue;
            float X = fl.X0 + x, Z = fl.Z0 + z, Y = fl.Y + rise(fl, t);
            if (Z < 1f) continue;
            if (outside(w / 2f + X * focal / Z, h * CityScene.HORIZON - Y * focal / Z, Z, w, h)) return t + 0.3f;
        }
        return -1f;
    }

    /** Whether it is out of sight {@code tau} seconds into its pass (for checking that passes start and end so). */
    static boolean outOfSight(Flight fl, float tau, float w, float h) {
        float[] o = new float[5];
        at(fl, tau, w, h, o);
        return o[2] < 1f || outside(o[3], o[4], o[2], w, h);
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    /** Its speed at {@code t} (m/s). */
    static float speed(Flight fl, float t) {
        if (fl.kind != 2) return fl.v0;
        if (t < fl.tAccel) return fl.v0 * (1f - smooth(fl.tDecel, fl.tHover, t));
        return fl.v0 * smooth(fl.tAccel, fl.tAccel + TA, t);
    }

    /** Its heading at {@code t} (radians, from screen right towards the distance). */
    static float heading(Flight fl, float t) {
        if (fl.kind == 1) return fl.yaw0 + fl.turn * smooth(fl.T * 0.3f, fl.T * 0.72f, t);
        if (fl.kind == 2) return fl.yaw0 + fl.turn * smooth(fl.tTurn, fl.tTurn + TURN, t);
        return fl.yaw0;
    }

    /** Its height over its start at {@code t}: climbing or descending steadily, or after a hover climbing away. */
    static float rise(Flight fl, float t) {
        if (fl.kind == 2) {
            float a = Math.max(0f, t - fl.tAccel);
            return 1.4f * (a - (TA / 3f) * (1f - (float) Math.exp(-a * 3f / TA)));
        }
        return fl.climb * t;
    }

    /** Where it has flown by {@code t} from its start (x and z, metres), stepped through its speed and heading. */
    private static void integrate(Flight fl, float t, float[] out) {
        float x = 0f, z = 0f;
        int n = (int) (t / DT);
        for (int i = 0; i < n; i++) {
            float tm = (i + 0.5f) * DT, v = speed(fl, tm), a = heading(fl, tm);
            x += v * (float) Math.cos(a) * DT;
            z += v * (float) Math.sin(a) * DT;
        }
        float rest = t - n * DT, tm = n * DT + rest / 2f, v = speed(fl, tm), a = heading(fl, tm);
        out[0] = x + v * (float) Math.cos(a) * rest;
        out[1] = z + v * (float) Math.sin(a) * rest;
    }

    /** Where it is {@code tau} seconds into its pass: x, y, z in the scene (metres from the eye) and x, y on screen. */
    static void at(Flight fl, float tau, float w, float h, float[] out) {
        integrate(fl, tau, out);
        float X = fl.X0 + out[0], Z = fl.Z0 + out[1], Y = fl.Y + rise(fl, tau), focal = 1.2f * w;
        out[0] = X;
        out[1] = Y;
        out[2] = Z;
        out[3] = w / 2f + X * focal / Z;
        out[4] = h * CityScene.HORIZON - Y * focal / Z;
    }

    private static final float LENGTH = 10.2f;
    private static final int CITY_GLOW = 0xFF6E5468; // the city's lights' warm glow on its belly at night
    private static final Path PATH = new Path();
    private static float[] sx = new float[0], sy = new float[0], wx = new float[0], wy = new float[0], wz = new float[0];
    private static long[] keys = new long[0];

    /**
     * The helicopter now, if a pass is under way: at {@code t} seconds in the city's sky ({@code seed} its own), in
     * front of the city. None in fog, rain or under a closed sky.
     */
    static void draw(Canvas c, Sky.Layers L, CityScene.Light l, float t, long seed, float px) {
        if (L.cover > 0.92f || L.fog || (L.rain && L.cover > 0.7f)) return;
        Model m = model();
        if (m == null) return;
        float w = L.w, h = L.h;
        Flight fl = flight(seed, w, h, px);
        float tau = (t + fl.phase) % fl.period;
        if (tau > fl.end) return;
        float alpha = fl.fade ? 1f - smooth(fl.end - 3f, fl.end, tau) : 1f;
        synchronized (Heli.class) {
            int saved = alpha < 1f ? c.saveLayerAlpha(null, Math.round(255 * alpha)) : -1;
            render(c, L, l, m, fl, tau, t, px);
            if (saved >= 0) c.restoreToCount(saved);
        }
    }

    private static void render(Canvas c, Sky.Layers L, CityScene.Light l, Model m, Flight fl, float tau, float t, float px) {
        float w = L.w, h = L.h, focal = 1.2f * w, cx = w / 2f, hy = h * CityScene.HORIZON;
        // where it is and how it sits: its heading, its nose down as it flies on (up as it slows), banked into turns
        float[] s = new float[5];
        at(fl, tau, w, h, s);
        float X = s[0], Yw = s[1], Z = s[2];
        if (Z < 20f) return;
        float e = 0.15f, v = speed(fl, tau);
        float acc = (speed(fl, tau + e) - speed(fl, Math.max(0f, tau - e))) / (tau > e ? 2f * e : e + tau);
        float yawRate = (heading(fl, tau + e) - heading(fl, Math.max(0f, tau - e))) / (tau > e ? 2f * e : e + tau);
        float psi = heading(fl, tau);
        float pitch = (float) Math.toRadians(1.0f - 0.33f * v - 3.2f * acc); // nose up positive
        float bank = -(float) Math.atan(v * yawRate / G); // right wing down positive; heading grows to the left
        // its axes in the scene (x right, y up, z ahead): forward, up and its left
        float fx = (float) Math.cos(psi), fz = (float) Math.sin(psi);
        float lx = -fz, lz = fx;
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float Fx = fx * cp, Fy = sp, Fz = fz * cp;
        float Ux = -fx * sp, Uy = cp, Uz = -fz * sp;
        float cb = (float) Math.cos(bank), sb = (float) Math.sin(bank);
        float Ax = lx * cb + Ux * sb, Ay = Uy * sb, Az = lz * cb + Uz * sb; // its left, the right side dipped
        float Bx = Ux * cb - lx * sb, By = Uy * cb, Bz = Uz * cb - lz * sb; // its up
        Ux = Bx; Uy = By; Uz = Bz;
        float ppm = focal / Z; // pixels a metre, near enough for the whole of it
        float scr = cx + X * focal / Z;
        if (scr < -8f * ppm || scr > w + 8f * ppm) return;

        int nv = m.v.length / 3, nf = m.f.length / 3;
        int segs = 0;
        for (float[] ln : m.lines) segs += ln.length / 3 - 1;
        if (sx.length < nv) {
            sx = new float[nv]; sy = new float[nv]; wx = new float[nv]; wy = new float[nv]; wz = new float[nv];
        }
        if (keys.length < nf + segs) keys = new long[nf + segs];
        for (int i = 0; i < nv; i++) {
            float mx = m.v[3 * i], my = m.v[3 * i + 1], mz = m.v[3 * i + 2];
            float px3 = X + mx * Ax + my * Ux + mz * Fx, py3 = Yw + mx * Ay + my * Uy + mz * Fy, pz3 = Z + mx * Az + my * Uz + mz * Fz;
            wx[i] = px3;
            wy[i] = py3;
            wz[i] = pz3;
            sx[i] = cx + px3 * focal / pz3;
            sy[i] = hy - py3 * focal / pz3;
        }

        // the light: the sun's side, from a little behind the camera (as the buildings' lit faces), less of it under cloud
        float day = Sky.clamp((l.e + 4f) / 14f), soft = l.diffuse;
        // (mostly from the front: the walls facing the camera are the city's lit ones)
        float Lx = (l.sunLeft ? -0.5f : 0.5f), Ly = 0.5f + 0.3f * day, Lz = -0.8f;
        float ll = (float) Math.sqrt(Lx * Lx + Ly * Ly + Lz * Lz);
        Lx /= ll; Ly /= ll; Lz /= ll;
        // its colours are the city's (2.57; it was white with a fifth of the light's colour, so a sunlit white at dawn
        // over a navy and violet city): its white paint lit as the buildings' lit faces are, a little lighter by day for
        // being white, and in shade as theirs are; its trim and mast darker, its glass the shade with the sky in it
        float dayK = Sky.clamp((l.e - 6f) / 14f); // how much of a high sun there is
        int[] lit = new int[4], shade = new int[4];
        lit[PAINT] = Palette.mixLab(l.lit, 0xFFFFFFFF, 0.08f + 0.32f * dayK);
        // white paint in shade still takes a lot of the sky's light: lighter than a wall's shade by day
        shade[PAINT] = Palette.mixLab(Palette.mixLab(l.shade, l.lit, 0.12f + 0.3f * dayK), L.sky[1], 0.2f * dayK);
        lit[DARK] = Palette.mixLab(l.shade, 0xFF000000, 0.3f);
        shade[DARK] = Palette.mixLab(l.shade, 0xFF000000, 0.5f);
        lit[MID] = Palette.mixLab(l.near, l.lit, 0.2f);
        shade[MID] = Palette.mixLab(l.shade, 0xFF000000, 0.15f);
        lit[GLASS] = Palette.mixLab(l.shade, L.sky[1], 0.35f);
        shade[GLASS] = Palette.mixLab(l.shade, 0xFF000000, 0.3f);
        if (soft > 0f) { // under cloud the light comes from all the sky: less between sun and shade, a little veiled
            for (int k = 0; k < 4; k++) {
                lit[k] = Scene.mix(Scene.mix(lit[k], Palette.mixLab(lit[k], shade[k], 0.35f), soft), l.veil, 0.12f * soft);
                shade[k] = Scene.mix(shade[k], l.veil, 0.1f * soft);
            }
        }
        // and a low sun rims what faces it in the city's rim colour, as it does the roofs and the edges of the buildings:
        // the sun in the sky ahead, on its side, low
        float rimK = (1f - dayK) * (1f - soft) * (1f - l.night);
        float Rx = l.sunLeft ? -0.8f : 0.8f, Ry = Math.max(0.12f, (float) Math.sin(Math.toRadians(Math.max(0f, l.e)))), Rz = 0.55f;
        float rl = (float) Math.sqrt(Rx * Rx + Ry * Ry + Rz * Rz);
        Rx /= rl; Ry /= rl; Rz /= rl;

        // the faces turned to the camera and the skids' stretches, far to near
        int nk = 0;
        for (int j = 0; j < nf; j++) {
            int i0 = m.f[3 * j], i1 = m.f[3 * j + 1], i2 = m.f[3 * j + 2];
            float nx = m.n[3 * j], ny = m.n[3 * j + 1], nz = m.n[3 * j + 2];
            float NX = nx * Ax + ny * Ux + nz * Fx, NY = nx * Ay + ny * Uy + nz * Fy, NZ = nx * Az + ny * Uz + nz * Fz;
            float gx = (wx[i0] + wx[i1] + wx[i2]) / 3f, gy = (wy[i0] + wy[i1] + wy[i2]) / 3f, gz = (wz[i0] + wz[i1] + wz[i2]) / 3f;
            if (NX * -gx + NY * -gy + NZ * -gz <= 0f) continue;
            float area = Math.abs((sx[i1] - sx[i0]) * (sy[i2] - sy[i0]) - (sx[i2] - sx[i0]) * (sy[i1] - sy[i0]));
            if (area < 0.02f) continue;
            float dist = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
            if (m.col[j] == GLASS) dist -= 0.3f; // the glass lies on the fuselage: after the paint under it
            keys[nk++] = ((long) Float.floatToIntBits(dist) << 20) | j;
        }
        int seg = 0;
        float[] sp3 = new float[segs * 6], segW = new float[segs];
        for (int li2 = 0; li2 < m.lines.length; li2++) {
            float[] ln = m.lines[li2];
            for (int k = 0; k + 5 < ln.length; k += 3) {
                for (int q = 0; q < 2; q++) {
                    float mx = ln[k + 3 * q], my = ln[k + 3 * q + 1], mz = ln[k + 3 * q + 2];
                    sp3[seg * 6 + 3 * q] = X + mx * Ax + my * Ux + mz * Fx;
                    sp3[seg * 6 + 3 * q + 1] = Yw + mx * Ay + my * Uy + mz * Fy;
                    sp3[seg * 6 + 3 * q + 2] = Z + mx * Az + my * Uz + mz * Fz;
                }
                float gx = (sp3[seg * 6] + sp3[seg * 6 + 3]) / 2f, gy = (sp3[seg * 6 + 1] + sp3[seg * 6 + 4]) / 2f,
                        gz = (sp3[seg * 6 + 2] + sp3[seg * 6 + 5]) / 2f;
                float dist = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
                keys[nk++] = ((long) Float.floatToIntBits(dist) << 20) | (nf + seg);
                segW[seg] = m.lineW[li2];
                seg++;
            }
        }
        Arrays.sort(keys, 0, nk);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // the rotor in the faces' order: under it (looking up at it) it is behind the body, over it in front
        float hubX = X + m.hx * Ax + m.hy * Ux + m.hz * Fx, hubY = Yw + m.hx * Ay + m.hy * Uy + m.hz * Fy,
                hubZ = Z + m.hx * Az + m.hy * Uz + m.hz * Fz;
        boolean below = -hubX * Ux - hubY * Uy - hubZ * Uz < 0f;
        float spin = (float) (t * 2.0 * Math.PI * 1.35); // as a camera catches it: turning steadily, not a blur alone
        int bladeC = Scene.mix(shade[DARK], L.sky[1], 0.15f);
        if (below) rotor(c, p, m, hubX, hubY, hubZ, Ax, Ay, Az, Ux, Uy, Uz, Fx, Fy, Fz, focal, cx, hy, spin, bladeC, ppm);

        p.setStyle(Paint.Style.FILL_AND_STROKE); // a hair larger, so the seams between faces never show
        p.setStrokeWidth(0.3f);
        p.setStrokeJoin(Paint.Join.ROUND);
        for (int kk = nk - 1; kk >= 0; kk--) {
            int j = (int) (keys[kk] & 0xFFFFF);
            if (j >= nf) { // a stretch of a skid
                int sg = j - nf;
                float ax = sp3[sg * 6], ay = sp3[sg * 6 + 1], az = sp3[sg * 6 + 2];
                float bx = sp3[sg * 6 + 3], by = sp3[sg * 6 + 4], bz = sp3[sg * 6 + 5];
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(Math.max(0.7f, segW[sg] * focal / ((az + bz) / 2f)));
                p.setColor(Scene.mix(shade[DARK], lit[DARK], 0.5f));
                c.drawLine(cx + ax * focal / az, hy - ay * focal / az, cx + bx * focal / bz, hy - by * focal / bz, p);
                p.setStyle(Paint.Style.FILL_AND_STROKE);
                p.setStrokeWidth(0.3f);
                continue;
            }
            int i0 = m.f[3 * j], i1 = m.f[3 * j + 1], i2 = m.f[3 * j + 2];
            float nx = m.n[3 * j], ny = m.n[3 * j + 1], nz = m.n[3 * j + 2];
            float NX = nx * Ax + ny * Ux + nz * Fx, NY = nx * Ay + ny * Uy + nz * Fy, NZ = nx * Az + ny * Uz + nz * Fz;
            int k = m.col[j];
            float sun = Math.max(0f, NX * Lx + NY * Ly + NZ * Lz) * (1f - 0.55f * soft);
            float sky = 0.5f + 0.5f * NY;
            float kk2 = Math.min(1f, 0.08f + 0.92f * sun + 0.3f * sky * (0.4f + 0.6f * soft));
            int col = Scene.mix(shade[k], lit[k], kk2);
            if (k == GLASS) col = Scene.mix(col, L.sky[1], 0.12f + 0.2f * Math.max(0f, NY));
            if (rimK > 0f && k != GLASS) {
                float rd = NX * Rx + NY * Ry + NZ * Rz;
                if (rd > 0.25f) col = Scene.mix(col, l.rim, rimK * (k == DARK ? 0.45f : 0.85f) * Math.min(1f, (rd - 0.25f) / 0.55f));
            }
            if (l.night > 0f && NY < 0f) col = Scene.mix(col, CITY_GLOW, 0.35f * l.night * -NY); // the lit city under it
            p.setColor(col);
            PATH.reset();
            PATH.moveTo(sx[i0], sy[i0]);
            PATH.lineTo(sx[i1], sy[i1]);
            PATH.lineTo(sx[i2], sy[i2]);
            PATH.close();
            c.drawPath(PATH, p);
        }
        p.setStyle(Paint.Style.FILL);
        if (!below) rotor(c, p, m, hubX, hubY, hubZ, Ax, Ay, Az, Ux, Uy, Uz, Fx, Fy, Fz, focal, cx, hy, spin, bladeC, ppm);

        // its lights: the red beacons flashing (by day too, faintly), the white strobe's double flash, red and green
        // steady on the side that faces the camera
        float glowN = l.night;
        for (int i = 0; i < m.lightKind.length; i++) {
            float mx = m.lights[3 * i], my = m.lights[3 * i + 1], mz = m.lights[3 * i + 2];
            float gx = X + mx * Ax + my * Ux + mz * Fx, gy = Yw + mx * Ay + my * Uy + mz * Fy, gz = Z + mx * Az + my * Uz + mz * Fz;
            float qx = cx + gx * focal / gz, qy = hy - gy * focal / gz;
            int kind = m.lightKind[i];
            float a, rad;
            int colr;
            if (kind == 0) {
                float beat = (float) Math.pow(0.5f + 0.5f * Math.sin(t * 2.0 * Math.PI * 1.1 + i * 2.1), 6);
                a = beat * (0.35f + 0.65f * glowN);
                colr = CityScene.BEACON;
                rad = 0.55f * px;
            } else if (kind == 1) {
                float ph = (t % 1.3f);
                a = (ph < 0.06f || (ph > 0.16f && ph < 0.21f)) ? Math.max(0.25f, glowN) : 0f;
                colr = 0xFFFFFFFF;
                rad = 0.5f * px;
            } else {
                // seen from its own side only: the left light from the left, the right from the right
                float side = (kind == 2 ? 1 : -1) * (Ax * -gx + Ay * -gy + Az * -gz);
                a = side > -0.5f ? glowN : 0f;
                colr = kind == 2 ? 0xFFFF4A3A : 0xFF4CFF7A;
                rad = 0.42f * px;
            }
            if (a <= 0.02f) continue;
            p.setColor(Scene.alpha(colr, 0.28f * a));
            c.drawCircle(qx, qy, rad * 3.2f, p);
            p.setColor(Scene.alpha(colr, a));
            c.drawCircle(qx, qy, rad, p);
        }
    }

    /** The main rotor: a faint disc where the blades sweep, and the five blades turning in it, a little blurred. */
    private static void rotor(Canvas c, Paint p, Model m, float hx, float hy, float hz, float Ax, float Ay, float Az,
                              float Ux, float Uy, float Uz, float Fx, float Fy, float Fz, float focal, float cx, float hzr,
                              float spin, int col, float ppm) {
        int nb = m.blades.length / 5;
        float tip = 0f, rise = 0f;
        for (int b = 0; b < nb; b++) {
            tip = Math.max(tip, m.blades[5 * b + 2]);
            rise = m.blades[5 * b + 4];
        }
        // the disc
        PATH.reset();
        for (int k = 0; k <= 32; k++) {
            float a = (float) (k * 2 * Math.PI / 32), ca = (float) Math.cos(a) * tip, sa = (float) Math.sin(a) * tip;
            float gx = hx + ca * Ax + rise * Ux + sa * Fx, gy = hy + ca * Ay + rise * Uy + sa * Fy, gz = hz + ca * Az + rise * Uz + sa * Fz;
            float qx = cx + gx * focal / gz, qy = hzr - gy * focal / gz;
            if (k == 0) PATH.moveTo(qx, qy); else PATH.lineTo(qx, qy);
        }
        PATH.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(Scene.alpha(col, 0.13f));
        c.drawPath(PATH, p);
        // the blades, each with two fainter copies just behind it (the sweep a camera smears)
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int b = 0; b < nb; b++) {
            float az0 = m.blades[5 * b], r0 = m.blades[5 * b + 1], r1 = m.blades[5 * b + 2], chord = m.blades[5 * b + 3];
            for (int ghost = 2; ghost >= 0; ghost--) {
                float a = az0 + spin - ghost * 0.13f;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                float ax = hx + ca * r0 * Ax + sa * r0 * Fx, ay = hy + ca * r0 * Ay + sa * r0 * Fy, az = hz + ca * r0 * Az + sa * r0 * Fz;
                float bx = hx + ca * r1 * Ax + rise * Ux + sa * r1 * Fx, by = hy + ca * r1 * Ay + rise * Uy + sa * r1 * Fy,
                        bz = hz + ca * r1 * Az + rise * Uz + sa * r1 * Fz;
                p.setStrokeWidth(Math.max(0.6f, chord * 0.6f * ppm));
                p.setColor(Scene.alpha(col, ghost == 0 ? 0.62f : ghost == 1 ? 0.26f : 0.12f));
                c.drawLine(cx + ax * focal / az, hzr - ay * focal / az, cx + bx * focal / bz, hzr - by * focal / bz, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
    }
}
