package app.currencyexchange.widget;

import android.graphics.Bitmap;

/**
 * The world clocks' final grade (2.34), after the user's own edit of a screenshot in Lightroom (contrast +20,
 * saturation +40, brightness +0.76 for the daylight's too-dark shadows), measured against the same clocks as the app
 * drew them: every colour 1.35 times as saturated, and by full day the shadows lifted (in OKLab lightness, +0.07 round
 * the darkest tones, fading out by the mid-tones: 0.29 to 0.33, 0.33 to 0.40, 0.56 to 0.57), the night and the golden
 * hours unchanged in their lightness. Worked once on each still layer of a clock (its sky, clouds and city), never per
 * frame.
 */
final class Grade {
    private Grade() {}

    /** How much more saturated every colour is (the edit's +40, measured). */
    static final float SATURATION = 1.35f;

    private static final float[] LIN = new float[256];
    static {
        for (int i = 0; i < 256; i++) {
            float v = i / 255f;
            LIN[i] = v <= 0.04045f ? v / 12.92f : (float) Math.pow((v + 0.055f) / 1.055f, 2.4f);
        }
    }

    /** How much daylight there is in the light (the shadow lift's share): none below 8 degrees, all from 20. */
    static float day(float sunDegrees) {
        float t = Math.max(0f, Math.min(1f, (sunDegrees - 8f) / 12f));
        return t * t * (3 - 2 * t);
    }

    /**
     * The grade on {@code b} (its see-through parts left as they are), with {@code lift} of the day's shadow lift.
     * Returns the graded picture: {@code b} itself, or a copy when {@code b} can't be written to (a scaled bitmap can be
     * immutable).
     */
    static Bitmap apply(Bitmap b, float lift) {
        if (b == null) return null;
        if (!b.isMutable()) b = b.copy(Bitmap.Config.ARGB_8888, true);
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        // the shadow lift as a gain for each lightness (on sRGB luma, worked out in OKLab lightness)
        float[] gain = new float[256];
        for (int y = 0; y < 256; y++) {
            float lin = LIN[y], L = (float) Math.cbrt(lin);
            float x = (L - 0.32f) / 0.25f, d = lift * 0.05f * Math.max(0f, 1f - x * x);
            if (L < 0.32f) d *= Math.min(1f, L / 0.12f); // never lifting black itself
            float L2 = L + d, lin2 = L2 * L2 * L2;
            float s2 = lin2 <= 0.0031308f ? 12.92f * lin2 : (float) (1.055f * Math.pow(lin2, 1 / 2.4) - 0.055f);
            gain[y] = y == 0 ? 1f : Math.max(1f, s2 * 255f / y);
        }
        for (int i = 0; i < px.length; i++) {
            int c = px[i], a = c >>> 24;
            if (a == 0) continue;
            float r = (c >> 16) & 255, g = (c >> 8) & 255, bb = c & 255;
            float Y = 0.299f * r + 0.587f * g + 0.114f * bb;
            float k = gain[Math.min(255, Math.round(Y))];
            r *= k; g *= k; bb *= k; Y *= k;
            r = Y + (r - Y) * SATURATION;
            g = Y + (g - Y) * SATURATION;
            bb = Y + (bb - Y) * SATURATION;
            px[i] = (a << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(bb);
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    // ------------------------------------------------------------------ the daylight look (2.53)

    /**
     * The daylight look on {@code b} (2.53), after the user's second Lightroom edit of the clocks by day (highlights -13,
     * whites +30, blacks -40; the horizon's yellow: temperature -30, tint +8, hue -0.8; the buildings' pinkest colour:
     * tint -33; the ground: temperature +6, tint -13; the buildings' colours: hue +15), measured pixel for pixel against
     * the same screenshot as the app drew it (Antwerp's and Paris's clocks at midday) and worked in OKLab:
     * <ul>
     * <li>the sky ({@code sky}): its blue 43% richer and 5 degrees towards cyan, the clouds a little cooler and richer,
     * the horizon's yellow 16 degrees towards lime and a touch paler and darker (not the sun's near-white);</li>
     * <li>the city: its warm colours 25 degrees on (pink to salmon-peach, peach to a warm beige), the peach and cream
     * richer, its lavender 9 degrees towards violet, its steel blue a little bluer;</li>
     * <li>both: the darkest tones deeper, the lightest a little lighter.</li>
     * </ul>
     * {@code k} of it (the daylight's share: none at dusk or night). The same transform on the screenshot halves the
     * difference from the user's edit (0.016 to 0.008 in OKLab). Each colour is worked once (a scene's colours repeat).
     */
    /** The daylight look's share: all of it with the sun 14 degrees up and more (a winter midday), none below 4. */
    static float daylightShare(float sunDegrees) {
        return smooth(4f, 14f, sunDegrees);
    }

    static Bitmap daylight(Bitmap b, float k, boolean sky) {
        if (b == null || k <= 0.001f) return b;
        if (!b.isMutable()) b = b.copy(Bitmap.Config.ARGB_8888, true);
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int[] keys = new int[1 << 15], vals = new int[1 << 15];
        java.util.Arrays.fill(keys, -1);
        for (int i = 0; i < px.length; i++) {
            int c = px[i], a = c >>> 24;
            if (a == 0) continue;
            int rgb = c & 0xFFFFFF, slot = (rgb * 0x9E3779B1 >>> 17) & ((1 << 15) - 1), out;
            if (keys[slot] == rgb) out = vals[slot];
            else {
                out = look(rgb, k, sky);
                keys[slot] = rgb;
                vals[slot] = out;
            }
            px[i] = (a << 24) | out;
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    private static int look(int rgb, float k, boolean sky) {
        float[] lab = Palette.lab(0xFF000000 | rgb);
        float L = lab[0], a = lab[1], bb = lab[2];
        float C = (float) Math.hypot(a, bb), h = (float) Math.toDegrees(Math.atan2(bb, a));
        if (h < 0) h += 360f;
        float hueOk = smooth(0.006f, 0.02f, C);
        float dh, cm, dl;
        if (sky) {
            float wc = 1f - smooth(0.03f, 0.05f, C); // the clouds and the pale sky
            float wb = bell(h, 222f, 32f) * (1f - wc), wa = bell(h, 168f, 22f) * (1f - wc);
            float wy = bell(h, 112f, 34f) * (1f - wc) * (1f - smooth(0.9f, 0.96f, L)); // the horizon, not the sun
            dh = -5.4f * wb + 16.5f * wy + 2.7f * wa + 5f * wc * hueOk;
            cm = 1f + 0.43f * wb - 0.11f * wy + 0.38f * wa + 0.37f * wc;
            dl = -0.011f * wb - 0.016f * wy;
        } else {
            float ww = bell(h, 25f, 75f), wy = bell(h, 75f, 30f), wl = bell(h, 296f, 32f), ws = bell(h, 255f, 16f);
            dh = (25f * ww + 9.5f * wl - 4.5f * ws) * hueOk;
            if (ww > 0f) dh -= 6f * wy * hueOk;
            cm = 1f + 0.27f * bell(h, 40f, 25f) + 0.06f * bell(h, 358f, 20f) + 0.25f * wy - 0.03f * wl + 0.15f * ws
                    + (1f - smooth(0.01f, 0.025f, C)) * 0.15f;
            dl = 0.008f * ww - 0.005f * wl - 0.014f * ws;
        }
        double h2 = Math.toRadians(h + dh * k);
        float C2 = C * (1f + (cm - 1f) * k), L2 = L + dl * k;
        L2 += (tone(L2) - L2) * k;
        return Palette.rgb(L2, (float) (C2 * Math.cos(h2)), (float) (C2 * Math.sin(h2))) & 0xFFFFFF;
    }

    /** Blacks -40: the darkest tones deeper (fading out by 0.45); whites +30 with highlights -13: the lightest lighter. */
    private static float tone(float L) {
        return L - 0.026f * (1f - smooth(0.2f, 0.45f, L)) * smooth(0.05f, 0.15f, L) + 0.016f * smooth(0.84f, 0.97f, L);
    }

    private static float bell(float h, float c, float half) {
        float d = Math.abs(((h - c + 540f) % 360f) - 180f), t = Math.max(0f, 1f - d / half);
        return t * t * (3 - 2 * t);
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    private static int clamp(float v) { return v <= 0 ? 0 : v >= 255 ? 255 : Math.round(v); }
}
