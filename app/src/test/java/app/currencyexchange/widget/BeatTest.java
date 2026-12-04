package app.currencyexchange.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/**
 * The beat the face nods to (2.61, as Deco's): found from the frames of sound the phone's visualizer gives, 20 a
 * second, as eight bands from bass to treble, the frames a little late as callbacks are, and each scaled to fill the
 * visualizer's range as Android does, so a frame's loudness says nothing.
 */
public class BeatTest {
    private static final long T0 = 1_000_000;
    private static final int BANDS = 8;
    /**
     * How far the clock's beat may be from the song's. These drums hit hardest the instant they start, where a real
     * drum's sound goes on changing a moment, which {@link Beat#LAG_MS} allows for, so here the clock runs early, by up
     * to that less the frame or so it takes to see a hit.
     */
    private static final double OFF_MS = 100;

    /** A frame as the phone's visualizer hands it over: scaled so its loudest band fills the range. */
    private static float[] phone(double[] levels) {
        double loudest = 0;
        for (double l : levels) loudest = Math.max(loudest, l);
        float[] out = new float[levels.length];
        for (int i = 0; i < levels.length; i++) out[i] = loudest > 0 ? (float) (Math.max(0, levels[i]) * 100 / loudest) : 0;
        return out;
    }

    /** Drum patterns, over chords that hold: hi-hats on every half beat in each. */
    private static final int KICK_ON_1_AND_3 = 0, KICK_ON_EVERY_BEAT = 1, HATS_AND_SNARE = 2;

    /**
     * How loud each band is at {@code t} seconds into a song at {@code bpm}, its first beat {@code first} seconds in:
     * kick in the two lowest bands, snare (on 2 and 4) in the next two, chords in the middle, hi-hats in the top two,
     * each hit decaying, and each band a little off (5%) at random.
     */
    private static double[] levels(double t, double bpm, int pattern, double first, Random r) {
        double b = 60 / bpm;
        double kick = 0, snare = 0, hat = 0;
        for (int k = 0; k * b + first <= t; k++) {
            double since = t - (k * b + first);
            if (since > 0.6) continue;
            int pos = k % 4;
            boolean kicks = pattern == KICK_ON_EVERY_BEAT || pattern == KICK_ON_1_AND_3 && (pos == 0 || pos == 2);
            if (kicks) kick += Math.exp(-since / 0.15);
            if (pos == 1 || pos == 3) snare += Math.exp(-since / 0.08);
            hat += Math.exp(-since / 0.05);
            double off = since - b / 2;
            if (off >= 0) hat += Math.exp(-off / 0.05);
        }
        double[] l = new double[BANDS];
        l[0] += 90 * kick + 20;
        l[1] += 60 * kick + 15;
        l[2] += 50 * snare + 30;
        l[3] += 40 * snare + 25;
        l[4] += 35;
        l[5] += 25;
        l[6] += 30 * hat + 10;
        l[7] += 20 * hat + 6;
        for (int c = 0; c < BANDS; c++) l[c] *= 1 + 0.05 * r.nextGaussian();
        return l;
    }

    /** Plays {@code seconds} of a song into {@code beat}, starting {@code from} seconds in; returns the last frame's time. */
    private static long play(Beat beat, double from, double seconds, double bpm, int pattern, Random r) {
        long last = 0;
        for (double t = from; t < from + seconds; t += 0.05) {
            last = T0 + Math.round(t * 1000) + r.nextInt(17); // the callback comes a little late
            beat.hear(last, phone(levels(t, bpm, pattern, 0.137, r)));
        }
        return last;
    }

    /** Plays {@code seconds} of talk: syllables at random, now and then a pause. Returns how many frames were nodded to. */
    private static int talk(Beat beat, double from, double seconds, Random r) {
        int steady = 0;
        double next = from + 0.2, end = 0;
        for (double t = from; t < from + seconds; t += 0.05) {
            if (t >= next) {
                end = t + 0.08 + r.nextDouble() * 0.25;
                next = end + r.nextDouble() * 0.35 + (r.nextDouble() < 0.15 ? 0.6 : 0);
            }
            double voice = t < end ? 50 + 30 * r.nextDouble() : 5, pitch = r.nextDouble();
            double[] l = new double[BANDS];
            for (int c = 0; c < BANDS; c++) l[c] = 8 + 2 * r.nextDouble();
            l[2] += voice * (0.5 + pitch);
            l[3] += voice;
            l[4] += voice * (1.2 - pitch) * 0.6;
            l[6] += voice * 0.2;
            long now = T0 + Math.round(t * 1000) + r.nextInt(17);
            beat.hear(now, phone(l));
            if (beat.steady(now)) steady++;
        }
        return steady;
    }

    /** How far (ms) the clock's next beat is from the song's nearest real one. */
    private static double offBy(Beat beat, long now, double bpm) {
        double real = 60000 / bpm;
        double next = now + beat.msToNextBeat(now) - T0 - 137;
        double beats = next / real;
        return Math.abs(beats - Math.round(beats)) * real;
    }

    /** The tempo nodded to is the song's, in the clock's octave: a song at 140 is nodded to at 70. */
    private static void assertTempo(double bpm, Beat beat) {
        double nodded = bpm >= 2 * Beat.LOW_BPM ? bpm / 2 : bpm;
        assertEquals(bpm + " BPM", nodded, beat.bpm(), nodded * 0.012);
    }

    @Test
    public void aSongGivesItsTempoAndWhereTheBeatFalls() {
        for (double bpm : new double[]{72, 92, 120, 140}) {
            for (int pattern : new int[]{KICK_ON_1_AND_3, KICK_ON_EVERY_BEAT}) {
                Beat beat = new Beat();
                long now = play(beat, 0, 15, bpm, pattern, new Random(1));
                String song = bpm + " BPM, pattern " + pattern;
                assertTrue(song + ": steady", beat.steady(now));
                assertTempo(bpm, beat);
                // the clock's beats fall on the song's beats, not the hi-hats between (at 72 it's found at 144, its
                // beats and their "ands", and the clock moved onto the louder of the two)
                assertTrue(song + ": the beat is off by " + offBy(beat, now, bpm) + " ms", offBy(beat, now, bpm) < OFF_MS);
            }
        }
    }

    @Test
    public void hiHatsAndASnareCarryTheBeatWithoutAKick() {
        // as in many songs, and through a phone's speaker, which hardly plays bass
        Beat beat = new Beat();
        long now = play(beat, 0, 15, 124, HATS_AND_SNARE, new Random(2));
        assertTrue(beat.steady(now));
        assertTempo(124, beat);
        assertTrue("off by " + offBy(beat, now, 124) + " ms", offBy(beat, now, 124) < OFF_MS);
    }

    @Test
    public void aFastSongIsNoddedToAtHalfItsTempo() {
        Beat beat = new Beat();
        long now = play(beat, 0, 15, 160, KICK_ON_EVERY_BEAT, new Random(2));
        assertTrue(beat.steady(now));
        assertEquals(80, beat.bpm(), 1);
        assertTrue("off by " + offBy(beat, now, 160) + " ms", offBy(beat, now, 160) < OFF_MS);
    }

    @Test
    public void itTakesAFewSecondsToBeSure() {
        // three heard before it looks, three for the tempo to hold, two and a half for the beat to be kept
        Beat beat = new Beat();
        Random r = new Random(3);
        long now = play(beat, 0, 6, 120, KICK_ON_1_AND_3, r);
        assertFalse("not after 6 s", beat.steady(now));
        now = play(beat, 6, 5, 120, KICK_ON_1_AND_3, r);
        assertTrue("by 11 s", beat.steady(now));
    }

    @Test
    public void talkIsHardlyEverABeat() {
        // Ten minutes of talk, as 20 half minutes. Talk this regular (every syllable as loud, none longer than a third
        // of a second) is harder than recorded speech through the visualizer, which never fell in step.
        int frames = 0, steady = 0;
        for (int seed = 0; seed < 20; seed++) {
            steady += talk(new Beat(), 0, 30, new Random(seed));
            frames += 600;
        }
        assertTrue("nodded to talk for " + steady * 0.05 + " s of " + frames * 0.05, steady < frames / 100);
    }

    @Test
    public void itNodsOnThroughAShortBreakButNotALongOne() {
        Beat beat = new Beat();
        Random r = new Random(9);
        long now = play(beat, 0, 15, 120, KICK_ON_1_AND_3, r);
        assertTrue(beat.steady(now));
        double clock = beat.beatsAt(now);
        // two seconds of talk over the song's break: nodding on, at the same tempo
        assertEquals(0, 40 - talk(beat, 15, 2, r));
        now = play(beat, 17, 5, 120, KICK_ON_1_AND_3, r);
        assertTrue(beat.steady(now));
        assertTempo(120, beat);
        assertEquals("the clock kept counting", (now - (T0 + 15_000)) / 500.0, beat.beatsAt(now) - clock, 1);
        // and a minute of talk: still once the song has passed out of what it looks at, and the momentum run out
        int nodded = talk(beat, 22, 60, r);
        assertTrue("nodded " + nodded * 0.05 + " s", nodded * 50 < Beat.SPAN_MS + Beat.MOMENTUM_MS);
        assertFalse(beat.steady(T0 + 82_000));
    }

    @Test
    public void afterSilenceTheNextSongIsHeardAfresh() {
        Beat beat = new Beat();
        Random r = new Random(10);
        long now = play(beat, 0, 15, 120, KICK_ON_1_AND_3, r);
        assertTrue(beat.steady(now));
        for (int i = 1; i <= 40; i++) beat.hear(now + i * 50, new float[BANDS]); // two seconds between songs
        assertEquals("forgotten", 0, beat.bpm(), 0);
        now = play(beat, 17, 10, 100, KICK_ON_EVERY_BEAT, r);
        assertTrue(beat.steady(now));
        assertTempo(100, beat);
    }

    @Test
    public void silenceLetsTheBeatGo() {
        Beat beat = new Beat();
        Random r = new Random(4);
        long now = play(beat, 0, 12, 120, KICK_ON_1_AND_3, r);
        assertTrue(beat.steady(now));
        for (int i = 1; i <= 30; i++) beat.hear(now + i * 50, new float[BANDS]);
        assertFalse("1.5 s of silence", beat.steady(now + 30 * 50));
    }

    @Test
    public void afterAGapInTheFramesItStartsAfresh() {
        Beat beat = new Beat();
        Random r = new Random(8);
        long now = play(beat, 0, 12, 120, KICK_ON_EVERY_BEAT, r);
        assertTrue(beat.steady(now));
        // the phone stalls for three seconds, then the song goes on: not nodded to until it's sure again
        now = play(beat, 15, 3, 120, KICK_ON_EVERY_BEAT, r);
        assertFalse(beat.steady(now));
        now = play(beat, 18, 8, 120, KICK_ON_EVERY_BEAT, r);
        assertTrue(beat.steady(now));
        assertTempo(120, beat);
    }

    @Test
    public void aNewSongsTempoIsFollowed() {
        Beat beat = new Beat();
        Random r = new Random(5);
        play(beat, 0, 15, 120, KICK_ON_1_AND_3, r);
        assertTempo(120, beat);
        long now = play(beat, 15, 20, 96, KICK_ON_1_AND_3, r);
        assertTempo(96, beat);
        assertTrue(beat.steady(now));
        assertTrue(offBy(beat, now, 96) < 90);
    }

    @Test
    public void theClockCountsBeatsAtTheTempo() {
        Beat beat = new Beat();
        long now = play(beat, 0, 12, 120, KICK_ON_1_AND_3, new Random(6));
        double p = 60000 / beat.bpm();
        assertEquals(2.0, beat.beatsAt(now + Math.round(2 * p)) - beat.beatsAt(now), 0.01);
        long toNext = beat.msToNextBeat(now);
        assertTrue(toNext >= 0 && toNext <= p + 1);
        double at = beat.beatsAt(now + toNext);
        assertEquals(Math.round(at), at, 0.01);
        beat.reset();
        assertFalse(beat.steady(now));
        assertEquals(0, beat.bpm(), 0);
    }
}
