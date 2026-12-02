package app.currencyexchange.widget;

/**
 * The world clocks' colours for every light of the day (2.30): one rule, not tables. The reference video gives a single
 * light, its dusk; from it two things were measured and kept for every hour:
 * <ol>
 * <li><b>The sky's shape.</b> Deep and cool at the top, warm and light at the horizon. The sky at any moment is a blend,
 * in the perceptual OKLab space, of five lights that rise and fade smoothly with the sun's height (each a soft bell, so
 * the day glides with no step): the night, the blue hour, the video's dusk (violet #5E40A6, purple-magenta #A55FCB,
 * pink #EB8ECB, at the sun 1.5 degrees down), the golden hour and the day. Mornings follow the same rule turned a little
 * cooler and rosier (their warm colours rotated towards pink, a touch softer and lighter), so dawn isn't a copy of dusk.
 * </li>
 * <li><b>How the city takes the sky.</b> The city is never painted for an hour: it's worked out from the sky by the
 * video's relationships, so it follows every light. In OKLCH: every role's hue sits a fixed step bluer than the sky's
 * top (kept within the blue to indigo band), its lightness a fixed ratio of the sky's mean, its colour a fixed share of
 * the sky top's. Measured off the video: far hills 0.96 of the mean lightness and 23 degrees bluer, lit faces 0.89 and
 * 19, the body 0.81 and 16, streets 0.72 and 13, faces in shade 0.67 and 3, trees and palms in front 0.66 and 8, edges
 * and balconies 1.04 and 10 (a lavender), and the rims of roofs 1.34 in the horizon's own hue (its warmth).</li>
 * </ol>
 * By day the city is a little softer (less colour), at night lifted to a moonlit blue (2.31) so it never goes black and
 * the lit windows read against it, as the reference poster's.
 */
final class Palette {
    private Palette() {}

    /** The range of the sun's height the colours are worked out over (beyond it they hold). */
    static final float[] AT = {-18f, 25f};

    /** The city's colours, by role. */
    static final int FAR = 0, LIT = 1, NEAR = 2, SHADE = 3, STREET = 4, FRONT = 5, EDGE = 6, RIM = 7;

    /** The windows' warm glow (the video's peach), the far lights' cool cream, and the street lamps' warm light. */
    static final int WINDOW = 0xFFF8C08E, FAR_LIGHT = 0xFFE8E2FF, LAMP = 0xFFFFD6A6;

    // the lights: the sky's top, middle and horizon. Since 2.54 after the user's reference pictures of the clocks
    // (measured in OKLCH, before the sky's own vibrance): the night Tokyo's and Melbourne's deep navy; the blue hour
    // between it and the dusk; the dusk Mexico City's violet, magenta and coral; the golden hour Charlotte's sunrise,
    // red-coral to orange; the in-between Paris's periwinkle, mauve and peach; the day Antwerp's blue to a pale blue haze.
    // (2.53's: night 030A2B 061645 152861, blue hour 0B1649 1E2769 503C8A, dusk 442D7D BC467C F77C56, golden B5596D
    // DA645C F89845, day 5E9AC0 95C4CA F0EBB5.)
    private static final int[] NIGHT = {0xFF04103A, 0xFF051B50, 0xFF0A245E};
    private static final int[] BLUE_HOUR = {0xFF22186A, 0xFF3A2380, 0xFF7A3A7E};
    private static final int[] DUSK = {0xFF4A2580, 0xFF9C3074, 0xFFCF6149};
    private static final int[] GOLDEN = {0xFFC5434F, 0xFFD5533F, 0xFFE68A4C};
    private static final int[] BETWEEN = {0xFF6C7DC2, 0xFFAF98AB, 0xFFD5917F};
    private static final int[] DAY = {0xFF2681D2, 0xFF5AA4DE, 0xFFC2D0E2};

    /** Where each light is at its fullest (the sun's height, degrees) and how broad its bell is. */
    private static float bell(float e, float at, float width) {
        float x = (e - at) / width;
        return (float) Math.exp(-x * x);
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /**
     * How much of each light there is with the sun {@code e} degrees up: night, blue hour, dusk, golden, in-between
     * (2.54), day.
     */
    private static float[] weights(float e) {
        float[] w = {1f - smooth(-15f, -9f, e), bell(e, -8f, 2.8f), bell(e, -1.5f, 2.6f), bell(e, 5f, 3.0f), bell(e, 11f, 3.0f),
                smooth(12f, 22f, e)};
        float sum = 0;
        for (float v : w) sum += v;
        for (int i = 0; i < w.length; i++) w[i] /= Math.max(1e-4f, sum);
        return w;
    }

    /** The sky (top, middle, horizon) for the sun {@code e} degrees up, {@code morning} 0 (evening) to 1 (morning). */
    static int[] sky(float e, float morning) {
        float[] w = weights(e);
        int[][] lights = {NIGHT, BLUE_HOUR, DUSK, GOLDEN, BETWEEN, DAY};
        int[] out = new int[3];
        for (int k = 0; k < 3; k++) {
            float L = 0, a = 0, b = 0;
            for (int i = 0; i < lights.length; i++) {
                float[] lab = lab(lights[i][k]); // 2.54: the morning as the evening (the references' sunrises)
                L += w[i] * lab[0];
                a += w[i] * lab[1];
                b += w[i] * lab[2];
            }
            out[k] = rgb(L, a, b);
        }
        return out;
    }

    /** The clouds: lit edge, body. As the video's: soft streaks a little lighter than the sky behind them. */
    static int[] cloud(float e, float morning) {
        int[] sky = sky(e, morning);
        float day = smooth(4f, 18f, e);
        float[] mid = lab(sky[1]), hor = lab(sky[2]);
        float[] body = lerp(mid, hor, 0.4f);
        body[0] += 0.035f;
        body = lerp(body, lab(0xFFE2E9F4), 0.55f * day); // 2.33: a cool steel white by day, not paper white
        float[] lit = lerp(hor, lab(0xFFFFFFFF), 0.12f + 0.78f * day); // 2.33: less white at night
        float night = 1f - smooth(-12f, -2f, e), deep = 1f + 0.08f * night; // a calm navy at night (more turned their shade electric blue)
        body[1] *= deep;
        body[2] *= deep;
        return new int[]{rgb(lit[0], lit[1], lit[2]), rgb(body[0], body[1], body[2])};
    }

    /**
     * The city's colours for each light (2.54, after the user's reference pictures, measured in OKLCH: L, C, h for each
     * role: far, lit face, body, face in shade, streets, front (trees), edges, rim), blended by the same weights as the
     * sky: the night's navy with violet edges and mauve rims (Tokyo, Melbourne), the dusk's violet and purple (Mexico
     * City), the golden hour's navy silhouettes with warm rims (Charlotte's sunrise), the in-between's violet with warm pink
     * light (Paris), the day's cream light, blue-violet shade, mauve body and green trees (Antwerp). (Until 2.53 the city
     * was worked out from the sky by the reference video's rule.)
     */
    private static final float[][][] CITY = {
            { // night
                    {0.30f, 0.090f, 263f}, {0.30f, 0.075f, 272f}, {0.26f, 0.075f, 268f}, {0.21f, 0.070f, 266f},
                    {0.24f, 0.060f, 280f}, {0.18f, 0.060f, 270f}, {0.34f, 0.060f, 295f}, {0.40f, 0.060f, 320f}},
            { // blue hour
                    {0.36f, 0.110f, 275f}, {0.36f, 0.100f, 282f}, {0.31f, 0.100f, 280f}, {0.26f, 0.090f, 275f},
                    {0.30f, 0.090f, 285f}, {0.22f, 0.080f, 280f}, {0.40f, 0.090f, 300f}, {0.48f, 0.100f, 330f}},
            { // dusk
                    {0.46f, 0.130f, 300f}, {0.44f, 0.130f, 300f}, {0.38f, 0.130f, 290f}, {0.31f, 0.100f, 288f},
                    {0.36f, 0.110f, 295f}, {0.28f, 0.090f, 290f}, {0.50f, 0.120f, 315f}, {0.58f, 0.120f, 346f}},
            { // golden
                    {0.42f, 0.110f, 268f}, {0.40f, 0.130f, 262f}, {0.34f, 0.110f, 265f}, {0.29f, 0.090f, 263f},
                    {0.32f, 0.100f, 266f}, {0.26f, 0.080f, 265f}, {0.46f, 0.090f, 290f}, {0.70f, 0.120f, 55f}},
            { // in-between
                    {0.58f, 0.080f, 330f}, {0.66f, 0.095f, 15f}, {0.48f, 0.100f, 315f}, {0.40f, 0.105f, 292f},
                    {0.44f, 0.100f, 300f}, {0.34f, 0.090f, 295f}, {0.60f, 0.090f, 350f}, {0.74f, 0.100f, 30f}},
            { // day
                    {0.72f, 0.050f, 268f}, {0.82f, 0.045f, 30f}, {0.52f, 0.070f, 315f}, {0.40f, 0.095f, 280f},
                    {0.42f, 0.075f, 285f}, {0.44f, 0.070f, 135f}, {0.72f, 0.050f, 20f}, {0.84f, 0.040f, 40f}}};

    /** The city's colours, by role ({@link #FAR} ... {@link #RIM}), for the sun {@code e} degrees up. */
    static int[] city(float e, float morning) {
        float[] w = weights(e);
        int[] out = new int[8];
        for (int r = 0; r < 8; r++) {
            float L = 0, a = 0, b = 0;
            for (int i = 0; i < CITY.length; i++) {
                float[] c = CITY[i][r];
                double h = Math.toRadians(c[2]);
                L += w[i] * c[0];
                a += w[i] * (float) (c[1] * Math.cos(h));
                b += w[i] * (float) (c[1] * Math.sin(h));
            }
            out[r] = rgb(L, a, b);
        }
        return out;
    }

    // ---------------------------------------------------------------- OKLab

    private static float lin(int c) {
        float v = c / 255f;
        return v <= 0.04045f ? v / 12.92f : (float) Math.pow((v + 0.055f) / 1.055f, 2.4f);
    }

    private static int enc(float v) {
        v = Math.max(0f, Math.min(1f, v));
        float s = v <= 0.0031308f ? 12.92f * v : (float) (1.055f * Math.pow(v, 1 / 2.4) - 0.055f);
        return Math.round(Math.max(0f, Math.min(1f, s)) * 255f);
    }

    static float[] lab(int c) {
        float r = lin((c >> 16) & 0xFF), g = lin((c >> 8) & 0xFF), b = lin(c & 0xFF);
        float l = (float) Math.cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b);
        float m = (float) Math.cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b);
        float s = (float) Math.cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b);
        return new float[]{0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s,
                1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s,
                0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s};
    }

    static int rgb(float L, float a, float b) {
        float l = L + 0.3963377774f * a + 0.2158037573f * b;
        float m = L - 0.1055613458f * a - 0.0638541728f * b;
        float s = L - 0.0894841775f * a - 1.2914855480f * b;
        l = l * l * l;
        m = m * m * m;
        s = s * s * s;
        float r = 4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s;
        float g = -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s;
        float bb = -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s;
        return 0xFF000000 | (enc(r) << 16) | (enc(g) << 8) | enc(bb);
    }

    static float[] lch(int c) {
        float[] lab = lab(c);
        float h = (float) Math.toDegrees(Math.atan2(lab[2], lab[1]));
        return new float[]{lab[0], (float) Math.hypot(lab[1], lab[2]), h < 0 ? h + 360 : h};
    }

    /** {@code a} to {@code b}, {@code t} of the way, in OKLab (no grey or green on the way). */
    static int mixLab(int a, int b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        float[] x = lab(a), y = lab(b);
        return rgb(x[0] + (y[0] - x[0]) * t, x[1] + (y[1] - x[1]) * t, x[2] + (y[2] - x[2]) * t);
    }

    static int fromLch(float L, float C, float h) {
        double r = Math.toRadians(h);
        return rgb(L, C * (float) Math.cos(r), C * (float) Math.sin(r));
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }
}
