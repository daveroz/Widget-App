package app.currencyexchange.widget;

import java.util.Arrays;

/**
 * The beat of what's playing, for the face on the app's pages to nod to (2.61; Deco's, as it is).
 * <p>
 * {@link SoundWave} hands it each frame of the phone's sound as band levels, about 20 a second. Android scales every few
 * milliseconds of sound up or down to fill the visualizer's range, so how loud a frame is says nothing; what still shows
 * is the sound's shape, how much of it is in each band. A drum hit, a strum or a new chord changes that shape, so
 * for each frame it keeps how much the bands rose against the rest since the last frame, over the last {@link #SPAN_MS}.
 * Hi-hats and snares count as much as a kick: in many songs they carry the beat, and a phone's speaker hardly plays bass.
 * <p>
 * Twice a second it looks again. The tempo is where those rises repeat best (their autocorrelation a beat, two beats and
 * half a beat apart, leaning towards {@link #LIKELY_BPM}), then pinned down to a tenth of a BPM by lining the clearer
 * rises up against it, on its beats or on its half beats: many songs carry the beat in hi-hats on every half beat, with
 * little to tell the beat from the "and" between. Where the beat falls is the peak of the clear rises round it. A beat
 * clock runs at the tempo, in the octave from {@link #LOW_BPM} (a tempo and its half or double are the same beat to nod
 * to), and is nudged part of the way towards each finding.
 * <p>
 * It's {@link #steady} once the tempo has held for three seconds and the clock kept the beat for a few looks more: two
 * and a half seconds when the beat stands out from every other tempo, seven when it only just does (talk now and then
 * falls in step for a few seconds, never for seven). Then it nods on while the rises keep falling on the clock's beats or
 * half beats, which they do only by chance in talk, and through a break where they don't for {@link #MOMENTUM_MS} more,
 * the clock left as it was. While nodding, a stray finding at another tempo doesn't move the clock, and the tempo only
 * follows what the last few looks agree on; a new tempo that holds for three seconds and lines up better than the
 * clock's (the next song, without a pause between) stops the nodding until it's sure of the new beat. Nothing heard for a
 * second: the beat is forgotten, and what plays next heard afresh. Pure Java and fed with times, so it's tested away
 * from a phone.
 */
final class Beat {
    static final double SLOWEST_BPM = 60, FASTEST_BPM = 180;
    /** The tempo it leans towards when a tempo and its half or double are about as good. */
    static final double LIKELY_BPM = 115;
    /** How quickly the lean falls away from it (in octaves). */
    static final double LEAN_OCTAVES = 0.75;
    /** The clock runs from here to twice this: a song at 150 is nodded to at 75, one at 62 at 124. */
    static final double LOW_BPM = 68;
    /** How quickly a rise counts for less as it ages. */
    static final double RECENT_MS = 8000;
    /** How much of the past it looks at. */
    static final long SPAN_MS = 12000;
    /** How often it looks again. */
    static final long EVERY_MS = 500;
    /**
     * A beat shows, on average, about this long after it sounded: frames come 50 ms apart, each sees the last 21 ms of
     * sound, and a drum's sound goes on changing for a while after it's struck. Measured on recordings through a model of
     * Android's visualizer, so the face nods a touch ahead of the rises it sees, about with the sound as heard.
     */
    static final long LAG_MS = 85;
    /** A band's level below about this hardly counts (the visualizer's levels are whole steps of 8-bit sound). */
    static final double LEVEL_FLOOR = 1;
    /** How well the clear rises line up with the beat (0 to 1) for it to count: talk seldom stays above this. */
    static final double STEADY_AT = 0.3;
    /** How well they must keep falling on the clock's beats or half beats (-1 to 1), once nodding, to keep on. */
    static final double HOLD_AT = 0.15;
    /** A beat falling within this much of a beat of where the clock said counts as kept. */
    static final double KEPT_WITHIN = 0.12;
    /**
     * Looks running (half a second apart) that must find a steady beat before it counts: when the beat's line-up stands
     * out from the average tempo's by {@link #STANDS_OUT} or more, and when it stands out by a tenth less or under.
     */
    static final int LOOKS_TO_START = 5, LOOKS_WHEN_FAINT = 14;
    static final double STANDS_OUT = 0.3;
    /** How far apart (a share of the tempo) the last six looks' tempos may be for it to have held. */
    static final double HOLDS_WITHIN = 0.02;
    /** Nothing heard for this long: no beat. */
    static final long DEAF_AFTER_MS = 1200;
    /** Nodding on through a break in the beat for this long. */
    static final long MOMENTUM_MS = 4000;
    /** A tempo found within this share of the clock's is the clock's, a bit off; beyond, a different one. */
    static final double SAME_TEMPO = 0.06;
    /**
     * Looks running that must find the same different tempo for the clock to take it: before nodding, and while nodding
     * (a new song without a pause between), when it also lines up better than the clock's own by {@link #TAKES_OVER_BY}.
     */
    static final int RIVAL_LOOKS = 3, RIVAL_LOOKS_NODDING = 6;
    static final double TAKES_OVER_BY = 0.1;
    /** While nodding, the tempo follows the middle of the last few found, this quickly, when they're this close to it. */
    static final double FOLLOW = 0.15, FOLLOW_WITHIN = 0.04;
    /** The beats themselves must line up at least this well, beside the half beats, to say which is the beat. */
    static final double BEATS_TELL = 0.6;
    /** How much lining up on the half beats counts beside lining up on the beats. */
    static final double HALVES_COUNT = 0.8;
    /** How far the clear rises must lean towards the clock's "ands" (-1 to 1, smoothed) for it to move half a beat on. */
    static final double ON_THE_AND = -0.15;
    /** How sharply the beat's place is found: a von Mises kernel's concentration round each rise. */
    static final double SHARPNESS = 2;

    private static final int CAP = 320; // 16 s of frames at 20 a second
    private final long[] at = new long[CAP];
    private final float[] rise = new float[CAP];
    private int count, next;
    /** The last frame's shape, each band's level (its log) less their average, and the one being worked out. */
    private float[] lastShape = new float[0], shape = new float[0];
    private boolean hadShape;
    private long lastLook = Long.MIN_VALUE, lastHeard = Long.MIN_VALUE;

    /** The beat clock: {@code clockBeats} beats counted at {@code clockAt}, a beat {@code period} ms long. */
    private double clockBeats, period;
    private long clockAt;
    private boolean clockRunning, steady;
    /** How well the rises line up with the beat, smoothed (0 to 1). */
    private double strength;
    /** How often, lately, the beat has fallen where the clock said it would (0 to 1). */
    private double keeping;
    /** How well the rises fall on the clock's beats or half beats, smoothed (-1 to 1). */
    private double hold;
    /** Whether the rises fall on the clock's beats (above 0) or the "ands" between (below), smoothed. */
    private double side;
    /** How much the beat's line-up stands out from the average tempo's, smoothed. */
    private double standing;
    /** Looks running that found a steady beat. */
    private int run;
    /** Since when the beat has faded while nodding, or {@code Long.MIN_VALUE}. */
    private long fadingSince = Long.MIN_VALUE;
    /** The tempos the last few looks found (folded into one octave), and how many looks there have been. */
    private final double[] tempos = new double[6];
    private int looks;
    /** The beat lengths the last few findings had, in the clock's octave, and how many there have been. */
    private final double[] recent = new double[5];
    private int found;
    /** A different tempo found, and how many looks running have found it. */
    private double rival;
    private int rivalVotes;

    void reset() {
        count = next = 0;
        hadShape = false;
        lastLook = lastHeard = Long.MIN_VALUE;
        clockRunning = steady = false;
        strength = keeping = hold = standing = side = 0;
        run = looks = found = rivalVotes = 0;
        fadingSince = Long.MIN_VALUE;
    }

    /** A frame of sound heard at {@code timeMs}: each band's level, lowest first. */
    void hear(long timeMs, float[] levels) {
        int n = levels.length;
        double all = 0;
        for (float v : levels) all += Math.max(0f, v);
        if (n == 0 || all <= 0) { // silence
            hadShape = false;
            add(timeMs, 0f);
            return;
        }
        if (shape.length != n) {
            shape = new float[n];
            lastShape = new float[n];
            hadShape = false;
        }
        double mean = 0;
        for (int c = 0; c < n; c++) {
            shape[c] = (float) Math.log(Math.max(0f, levels[c]) + LEVEL_FLOOR);
            mean += shape[c];
        }
        mean /= n;
        double r = 0;
        for (int c = 0; c < n; c++) {
            shape[c] -= (float) mean;
            if (hadShape) r += Math.max(0, shape[c] - lastShape[c]);
        }
        float[] swap = lastShape;
        lastShape = shape;
        shape = swap;
        hadShape = true;
        add(timeMs, (float) Math.max(r, 1e-6)); // sound, even if its shape held still
    }

    /** A frame's rise directly (for tests): 0 is silence. */
    void add(long timeMs, float r) {
        // after a gap in the frames (the phone stalled), what came before can't be lined up with what comes now: start afresh
        if (count > 0 && timeMs - at[(next - 1 + CAP) % CAP] > DEAF_AFTER_MS) count = next = 0;
        at[next] = timeMs;
        rise[next] = r;
        next = (next + 1) % CAP;
        count = Math.min(count + 1, CAP);
        if (r > 0f) lastHeard = timeMs;
        if (lastLook == Long.MIN_VALUE || timeMs - lastLook >= EVERY_MS) {
            lastLook = timeMs;
            look(timeMs);
        }
    }

    /** Whether there's a beat to nod to at {@code nowMs}. */
    boolean steady(long nowMs) {
        return steady && clockRunning && nowMs - lastHeard < DEAF_AFTER_MS;
    }

    /** The clock's tempo (beats a minute), or 0 before there is one. */
    double bpm() {
        return clockRunning ? 60000.0 / period : 0;
    }

    /** How well the rises line up with the beat, 0 to 1. */
    double strength() {
        return strength;
    }

    /** Beats counted at {@code nowMs}: whole on a beat, so its fraction is how far into the beat it is. */
    double beatsAt(long nowMs) {
        return clockRunning ? clockBeats + (nowMs - clockAt) / period : 0;
    }

    /** How long until the next beat. */
    long msToNextBeat(long nowMs) {
        if (!clockRunning) return 0;
        double b = beatsAt(nowMs);
        return Math.round((Math.ceil(b) - b) * period);
    }

    private void look(long now) {
        if (lastHeard == Long.MIN_VALUE || now - lastHeard >= DEAF_AFTER_MS) { // silence: what comes next is heard afresh
            forget();
            return;
        }
        // the frames in the span, oldest first
        int m = 0;
        long[] t = new long[count];
        double[] s = new double[count];
        for (int k = 0; k < count; k++) {
            int i = (next - count + k + CAP) % CAP;
            if (at[i] > now - SPAN_MS) {
                t[m] = at[i];
                s[m] = rise[i];
                m++;
            }
        }
        if (m < 50 || t[m - 1] - t[0] < 3000) { // under about 3 seconds heard: too soon to say
            fade();
            return;
        }
        double dt = (t[m - 1] - t[0]) / (double) (m - 1); // a frame's spacing
        // The rises above the middle one, softened a frame either side so a beat falling between frames repeats as
        // clearly as one that doesn't, and their autocorrelation frame by frame (a lag of L frames is L * dt ms), each
        // lag scaled up for the fewer pairs it has.
        double middle = quantile(s, m, 0.5);
        double[] soft = new double[m];
        for (int i = 0; i < m; i++) {
            soft[i] = 0.5 * above(s[i], middle) + 0.25 * (above(s[Math.max(0, i - 1)], middle) + above(s[Math.min(m - 1, i + 1)], middle));
        }
        double mean = 0;
        for (int i = 0; i < m; i++) mean += soft[i];
        mean /= m;
        double zero = 0;
        for (int i = 0; i < m; i++) zero += (soft[i] - mean) * (soft[i] - mean);
        if (zero <= 1e-9) {
            fade();
            return;
        }
        int maxLag = (int) Math.min(m - 2, Math.ceil(2 * 60000 / SLOWEST_BPM / dt) + 2);
        double[] ac = new double[maxLag + 1];
        for (int lag = 1; lag <= maxLag; lag++) {
            double sum = 0;
            for (int i = 0; i + lag < m; i++) sum += (soft[i] - mean) * (soft[i + lag] - mean);
            ac[lag] = sum / zero * m / (m - lag);
        }
        double best = -1, bestBpm = 0;
        for (double bpm = SLOWEST_BPM; bpm <= FASTEST_BPM; bpm += 0.5) {
            double score = repeats(ac, 60000 / bpm / dt) * lean(bpm);
            if (score > best) {
                best = score;
                bestBpm = bpm;
            }
        }
        // the clear rises (above three quarters of them), the recent ones counting most
        double floor = quantile(s, m, 0.75);
        double[] w = new double[m];
        for (int i = 0; i < m; i++) w[i] = Math.max(0, s[i] - floor) * Math.exp(-(now - t[i]) / RECENT_MS);
        // pinned down: the tempo near it where they line up best, or near twice it if the beats line up much better there
        double[] got = pinned(t, w, m, bestBpm);
        double tempo = got[0], beats = got[1], halves = got[2];
        double p = 60000 / tempo;
        double lined = lined(got);
        // Where the beat falls: the peak of the clear rises round it, less the lag they show with, tipped a little
        // towards where the clock has it when two places are about as good.
        double prefer = clockRunning && Math.abs(fold(p) / period - 1) < SAME_TEMPO
                ? 2 * Math.PI * mod(Math.round(clockAt - frac(clockBeats) * period + LAG_MS), p) / p : Double.NaN;
        double beatAt = peak(t, w, m, p, prefer) / (2 * Math.PI) * p - LAG_MS;
        strength = strength * 0.5 + lined * 0.5;
        // how much it stands out from the average tempo's line-up: talk lines up a little at any tempo, a song at its own
        if (!steady) standing = standing * 0.5 + (lined - averageLineUp(t, w, m)) * 0.5;
        double trust = !steady ? 1 : fadingSince != Long.MIN_VALUE ? 0 : Math.min(1, lined / STEADY_AT);
        boolean better = lined >= STEADY_AT && lined >= hold + TAKES_OVER_BY;
        double off = setClock(now, p, beatAt, trust, beats < BEATS_TELL * halves, better);
        keeping = keeping * 0.6 + (off < KEPT_WITHIN ? 0.4 : 0);
        // has the tempo held? A song's holds to a fraction of a BPM; talk that falls in step for a while drifts
        tempos[looks++ % tempos.length] = octave(tempo);
        boolean holds = looks >= tempos.length && spread(tempos) <= HOLDS_WITHIN;
        run = strength >= STEADY_AT && keeping >= 0.75 && holds ? run + 1 : 0;
        // still in step with the clock, on its beats or its half beats? (other sound falls on them only by chance)
        double[] step = inStep(t, w, m);
        hold = hold * 0.5 + Math.max(step[0], step[1]) * 0.5;
        // and on its beats rather than the "ands" between? A finding at twice the clock's tempo, or one whose half beats
        // line up as well as its beats, only says where the half beats are, so which of them is the beat is told apart
        // slowly: where the rises keep coming louder
        side = side * 0.7 + step[0] * 0.3;
        if (side < ON_THE_AND) {
            clockBeats += 0.5;
            side = 0;
        }
        if (steady) {
            // the beat fading (a break, a quiet verse): nod on at the tempo for a while, the clock left as it is
            if (hold >= HOLD_AT) fadingSince = Long.MIN_VALUE;
            else if (fadingSince == Long.MIN_VALUE) fadingSince = now;
            if (hold < HOLD_AT && now - fadingSince >= MOMENTUM_MS) {
                steady = false;
                fadingSince = Long.MIN_VALUE;
            }
        } else {
            double faint = Math.max(0, Math.min(1, (STANDS_OUT - standing) / 0.1));
            steady = run >= Math.round(LOOKS_TO_START + (LOOKS_WHEN_FAINT - LOOKS_TO_START) * faint);
        }
    }

    /** The tempo near {@code bpm} or twice it where the rises line up best: {tempo, on its beats, on its half beats}. */
    private static double[] pinned(long[] t, double[] w, int m, double bpm) {
        double[] got = pinDown(t, w, m, bpm);
        if (bpm * 2 <= FASTEST_BPM) {
            double[] twice = pinDown(t, w, m, bpm * 2);
            if (got[1] < BEATS_TELL * twice[1]) got = twice;
        }
        return got;
    }

    /** How well a finding lines up, on its beats or its half beats. */
    private static double lined(double[] got) {
        return Math.max(got[1], HALVES_COUNT * got[2]);
    }

    /** The tempo within 3% of {@code bpm} where the rises line up best: {tempo, on its beats, on its half beats}. */
    private static double[] pinDown(long[] t, double[] w, int m, double bpm) {
        double[] lined = new double[2], best = {bpm, -1, -1};
        for (double b = bpm * 0.97; b <= bpm * 1.03; b += 0.1) {
            lineUp(t, w, m, 60000 / b, lined);
            if (Math.max(lined[0], HALVES_COUNT * lined[1]) > Math.max(best[1], HALVES_COUNT * best[2])) {
                best[0] = b;
                best[1] = lined[0];
                best[2] = lined[1];
            }
        }
        return best;
    }

    /** How well the rises line up at an average tempo from the slowest to the fastest. */
    private static double averageLineUp(long[] t, double[] w, int m) {
        double[] lined = new double[2];
        double sum = 0;
        int n = 0;
        for (double bpm = SLOWEST_BPM; bpm <= FASTEST_BPM; bpm += 1, n++) {
            lineUp(t, w, m, 60000 / bpm, lined);
            sum += Math.max(lined[0], HALVES_COUNT * lined[1]);
        }
        return sum / n;
    }

    /**
     * Sets the clock to a beat found (a beat {@code p} ms long, one at {@code beatAt}), part of the way ({@code trust},
     * 0 to 1) unless it's new. A tempo at half or double the clock's is the same beat; when only the half beats line up
     * ({@code halvesOnly}), it only says where the half beats are. A different tempo is taken when found three looks
     * running; while nodding, only when found six running and each time lining up {@code better} than the clock's, and
     * then the nodding stops until it's sure of the new beat. Returns how far off the clock was (in beats), or 1 for a
     * different tempo.
     */
    private double setClock(long now, double p, double beatAt, double trust, boolean halvesOnly, boolean better) {
        double foundBeats = (now - beatAt) / p; // beats since that beat, at now
        if (!clockRunning) {
            startClock(now, p, foundBeats);
            return 1;
        }
        double k = 1, ratio = p / period;
        if (Math.abs(ratio / 2 - 1) < SAME_TEMPO) k = 2;
        else if (Math.abs(ratio * 2 - 1) < SAME_TEMPO) k = 0.5;
        double pk = p / k; // in the clock's octave
        double apart = Math.abs(pk / period - 1);
        if (apart > SAME_TEMPO) {
            double fp = fold(p);
            if (rivalVotes > 0 && Math.abs(fp / rival - 1) < 0.04) rivalVotes++;
            else {
                rival = fp;
                rivalVotes = 1;
            }
            if (steady && !better) rivalVotes = 0;
            if (rivalVotes >= (steady ? RIVAL_LOOKS_NODDING : RIVAL_LOOKS)) {
                startClock(now, p, foundBeats);
                rivalVotes = 0;
                steady = false;
                run = 0;
                fadingSince = Long.MIN_VALUE;
            } else {
                clockBeats = beatsAt(now); // counting on at its own tempo
                clockAt = now;
            }
            return 1;
        }
        rivalVotes = 0;
        if (steady) trust *= 1 - apart / SAME_TEMPO; // a finding a little off the clock's tempo counts for less
        double ours = beatsAt(now);
        double grid = Math.min(halvesOnly ? 0.5 : 1, k);
        double err = (frac((ours - foundBeats * k) / grid + 0.5) - 0.5) * grid; // how far ahead the clock is, in beats
        clockBeats = ours - 0.35 * trust * err;
        clockAt = now;
        recent[found++ % recent.length] = pk;
        if (!steady) period += (pk - period) * 0.3;
        else if (found >= recent.length) {
            // towards the middle of the last few found: one stray finding doesn't move it, a lasting change does
            double[] sorted = recent.clone();
            Arrays.sort(sorted);
            double middle = sorted[sorted.length / 2];
            if (Math.abs(middle / period - 1) < FOLLOW_WITHIN) period += (middle - period) * FOLLOW * Math.min(1, 4 * trust);
        }
        return Math.abs(err);
    }

    /** Starts the clock at a tempo found, in the clock's octave, on the beat found. */
    private void startClock(long now, double p, double foundBeats) {
        double fp = fold(p);
        clockBeats = Math.floor(beatsAt(now)) + frac(foundBeats * p / fp);
        clockAt = now;
        period = fp;
        clockRunning = true;
        found = 0;
    }

    /** A beat length in the clock's octave. */
    private static double fold(double p) {
        double bpm = 60000 / p;
        while (bpm < LOW_BPM) bpm *= 2;
        while (bpm >= 2 * LOW_BPM) bpm /= 2;
        return 60000 / bpm;
    }

    /** Nothing heard for a while: the beat is forgotten. */
    private void forget() {
        count = next = 0;
        clockRunning = steady = false;
        strength = keeping = hold = standing = side = 0;
        run = looks = found = rivalVotes = 0;
        fadingSince = Long.MIN_VALUE;
    }

    /** Too little heard to look: the beat fades. */
    private void fade() {
        run = 0;
        strength *= 0.5;
        hold *= 0.5;
        if (hold < HOLD_AT) {
            steady = false;
            fadingSince = Long.MIN_VALUE;
        }
    }

    /** How well the rises (weighed by {@code w}) line up a beat {@code p} ms long: {on its beats, on its half beats}, 0 to 1. */
    private static void lineUp(long[] t, double[] w, int m, double p, double[] out) {
        double re = 0, im = 0, re2 = 0, im2 = 0, total = 0;
        for (int i = 0; i < m; i++) {
            if (w[i] <= 0) continue;
            double a = 2 * Math.PI * mod(t[i], p) / p, c = Math.cos(a), sn = Math.sin(a);
            re += w[i] * c;
            im += w[i] * sn;
            re2 += w[i] * (2 * c * c - 1); // the half beats: twice the angle
            im2 += w[i] * 2 * sn * c;
            total += w[i];
        }
        out[0] = total > 0 ? Math.hypot(re, im) / total : 0;
        out[1] = total > 0 ? Math.hypot(re2, im2) / total : 0;
    }

    /**
     * The angle (radians) round a beat {@code p} ms long where the rises peak: a soft kernel round each, so a beat and
     * its half beats each make a peak; {@code prefer} (or NaN) tips the balance a little when two are about as high.
     */
    private static double peak(long[] t, double[] w, int m, double p, double prefer) {
        int n = 48;
        double[] v = new double[n], cos = new double[n], sin = new double[n];
        for (int k = 0; k < n; k++) {
            cos[k] = Math.cos(2 * Math.PI * k / n);
            sin[k] = Math.sin(2 * Math.PI * k / n);
        }
        for (int i = 0; i < m; i++) {
            if (w[i] <= 0) continue;
            double a = 2 * Math.PI * mod(t[i], p) / p, c = Math.cos(a), sn = Math.sin(a);
            for (int k = 0; k < n; k++) v[k] += w[i] * Math.exp(SHARPNESS * (c * cos[k] + sn * sin[k]));
        }
        double hi = 0;
        for (double x : v) hi = Math.max(hi, x);
        int best = 0;
        double bv = -1;
        for (int k = 0; k < n; k++) {
            double x = v[k] + (Double.isNaN(prefer) ? 0 : 0.05 * hi * Math.cos(2 * Math.PI * k / n - prefer));
            if (x > bv) {
                bv = x;
                best = k;
            }
        }
        return 2 * Math.PI * best / n;
    }

    /** How well the clear rises fall on the clock's beats, and on its half beats: {beats, half beats}, -1 to 1 each. */
    private double[] inStep(long[] t, double[] w, int m) {
        if (!clockRunning) return new double[2];
        double c1 = 0, c2 = 0, total = 0;
        for (int i = 0; i < m; i++) {
            if (w[i] <= 0) continue;
            double c = Math.cos(2 * Math.PI * beatsAt(t[i] - LAG_MS));
            c1 += w[i] * c;
            c2 += w[i] * (2 * c * c - 1);
            total += w[i];
        }
        return total > 0 ? new double[]{c1 / total, c2 / total} : new double[2];
    }

    /** How well the rises repeat a beat apart, with two beats and half a beat apart counting half. */
    private static double repeats(double[] ac, double lag) {
        return Math.max(0, at(ac, lag)) + 0.5 * Math.max(0, at(ac, 2 * lag)) + 0.5 * Math.max(0, at(ac, lag / 2));
    }

    private static double above(double v, double floor) {
        return Math.max(0, v - floor);
    }

    private static double mod(long t, double p) {
        return t - Math.floor(t / p) * p;
    }

    /** The autocorrelation at a lag between frames, read between the two nearest. */
    private static double at(double[] ac, double lag) {
        int k = (int) Math.floor(lag);
        if (k < 1 || k + 1 >= ac.length) return 0;
        double f = lag - k;
        return ac[k] * (1 - f) + ac[k + 1] * f;
    }

    /** How much a tempo is leaned towards: 1 at {@link #LIKELY_BPM}, less an octave away. */
    private static double lean(double bpm) {
        double oct = Math.log(bpm / LIKELY_BPM) / Math.log(2);
        return Math.exp(-0.5 * oct * oct / (LEAN_OCTAVES * LEAN_OCTAVES));
    }

    /** A tempo folded into the octave from 90 to 180, so a tempo and its half or double read the same. */
    private static double octave(double bpm) {
        while (bpm < 90) bpm *= 2;
        while (bpm >= 180) bpm /= 2;
        return bpm;
    }

    /** How far apart the tempos are, as a share of their middle (the octave's two ends counted as close). */
    private static double spread(double[] bpms) {
        double hi = 0;
        for (double b : bpms) hi = Math.max(hi, b);
        double lo = Double.MAX_VALUE, top = 0;
        for (double b : bpms) {
            double v = b < 120 && hi > 160 ? b * 2 : b; // 91 and 179 are nearly the same beat
            lo = Math.min(lo, v);
            top = Math.max(top, v);
        }
        return (top - lo) / ((top + lo) / 2);
    }

    private static double quantile(double[] s, int m, double q) {
        double[] sorted = Arrays.copyOf(s, m);
        Arrays.sort(sorted);
        return sorted[(int) (q * (m - 1))];
    }

    private static double frac(double x) {
        return x - Math.floor(x);
    }
}
