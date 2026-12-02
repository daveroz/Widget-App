package app.currencyexchange.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * A pair of robot eyes (2.47, after the user's pick of playfultechnology/esp32-eyes, the Cozmo-style eyes: drawn here
 * from scratch, not its code, which is GPL) at the top of the app's pages and the converter, in the widget's mood-icon
 * white. Each eye is a rounded block cut by its lids: a straight lid from above, slanted for anger, sadness or worry;
 * one from below; or an arch from below, the happy crescent. An expression is a set of those for each eye, and the eyes
 * glide from one to the next. They blink now and then and glance about, think looking up, spin when dizzy, nod off when
 * left alone and wake up surprised. {@link #flash} shows an expression for a while, then the resting one again.
 */
final class Face extends View {
    /** How long left alone before it nods off. */
    private static final long IDLE_MS = 45_000L;

    // an eye's shape: width and height (shares of the base eye), its corners' roundness at the top and the bottom
    // (shares of its width), how far the upper lid comes down at its inner and outer edge and the lower lid up (shares of
    // its height), how high an arch from below cuts into it (the happy crescent), and how far it sits lower
    private static final int W = 0, H = 1, RT = 2, RB = 3, LI = 4, LO = 5, BI = 6, BO = 7, ARCH = 8, DY = 9, N = 10;

    /** The expressions: one eye (the other its mirror image) or the left and the right; inner is towards the nose. */
    private static final Map<String, float[][]> LOOKS = new HashMap<>();

    private static void look(String name, float[] left, float[] right) {
        LOOKS.put(name, new float[][]{left, right == null ? left : right});
    }

    static {
        look("normal", new float[]{1f, 1f, .3f, .3f, 0, 0, 0, 0, 0, 0}, null);
        look("happy", new float[]{1.08f, .95f, .42f, .3f, 0, 0, 0, 0, .55f, -.05f}, null);
        look("glee", new float[]{1.12f, 1.05f, .46f, .3f, 0, 0, 0, 0, .42f, -.08f}, null);
        look("excited", new float[]{1.05f, 1.24f, .46f, .2f, 0, 0, 0, 0, .22f, -.08f}, null);
        look("sad", new float[]{1f, .8f, .3f, .42f, .04f, .5f, 0, 0, 0, .14f}, null);
        look("worried", new float[]{.95f, .9f, .3f, .36f, 0, .38f, 0, 0, 0, .06f}, null);
        look("angry", new float[]{1f, .85f, .3f, .36f, .55f, .04f, 0, 0, 0, .1f}, null);
        look("furious", new float[]{1.05f, .7f, .2f, .3f, .85f, .1f, 0, 0, 0, .14f}, null);
        look("frustrated", new float[]{1f, .8f, .25f, .25f, .5f, .15f, .2f, .2f, 0, .08f}, null);
        look("surprised", new float[]{.92f, 1.28f, .5f, .5f, 0, 0, 0, 0, 0, -.06f}, null);
        look("awe", new float[]{1.05f, 1.22f, .5f, .12f, 0, 0, 0, 0, 0, -.08f}, null);
        look("scared", new float[]{.85f, 1.08f, .4f, .4f, 0, .25f, 0, 0, 0, 0}, null);
        look("focused", new float[]{1f, .62f, .2f, .2f, .18f, .1f, .15f, .15f, 0, 0}, null);
        look("squint", new float[]{1.02f, .55f, .2f, .2f, .25f, .25f, .25f, .25f, 0, 0}, null);
        look("suspicious", new float[]{1.05f, .36f, .15f, .15f, .3f, .3f, .3f, .3f, 0, .05f}, null);
        look("unimpressed", new float[]{1f, .95f, .1f, .45f, .48f, .48f, 0, 0, 0, .08f}, null);
        look("sleepy", new float[]{1.05f, .7f, .1f, .45f, .58f, .7f, 0, 0, 0, .14f}, null);
        look("asleep", new float[]{1.1f, .08f, .5f, .5f, 0, 0, 0, 0, 0, .3f}, null);
        look("skeptic", new float[]{1f, .95f, .3f, .3f, .1f, .2f, 0, 0, 0, 0},
                new float[]{1f, .55f, .2f, .2f, .45f, .3f, .1f, .1f, 0, .12f});
        look("annoyed", new float[]{1f, .9f, .25f, .3f, .1f, .4f, 0, 0, 0, .04f},
                new float[]{1f, .6f, .2f, .2f, .55f, .2f, 0, 0, 0, .14f});
        look("wink", new float[]{1.1f, .5f, .5f, .5f, 0, 0, 0, 0, .75f, .05f},
                new float[]{1.04f, 1f, .32f, .3f, 0, 0, 0, 0, 0, -.02f});
        look("dizzy", new float[]{.9f, 1.05f, .45f, .45f, 0, .2f, 0, 0, 0, 0}, null);
    }

    /** The app's names for what's happening (from the emoji faces before), as the eyes show them. */
    private static String eyesFor(String name) {
        switch (name) {
            case "laugh": return "normal";
            case "thinking": return "focused";
            case "approve": case "grateful": return "happy";
            case "poker": case "bored": return "unimpressed";
            case "confused": return "skeptic";
            case "rich": return "awe";
            case "playful": case "kiss": return "wink";
            case "love": return "glee";
            case "cool": return "suspicious";
            default: return LOOKS.containsKey(name) ? name : "normal";
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path eye = new Path(), cut = new Path();
    private final RectF box = new RectF();
    private final float[] radii = new float[8];
    private final Random rnd = new Random();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private final float[][] from = new float[2][N], to = new float[2][N], cur = new float[2][N];
    private float t = 1f, blink, lookX, lookY;
    private String curName = "", restName = "normal";
    private boolean flashing;
    private ValueAnimator morph, blinker, glancer, spinner;

    private final Runnable back = () -> {
        flashing = false;
        show(restName);
    };
    private final Runnable doze = () -> {
        ui.removeCallbacks(back);
        flashing = false;
        show("sleepy");
        ui.postDelayed(this::fallAsleep, 1600);
    };
    private final Runnable blinkLater = new Runnable() {
        @Override public void run() {
            blinkOnce(rnd.nextFloat() < 0.15f);
            ui.postDelayed(this, 2600 + rnd.nextInt(3600));
        }
    };
    private final Runnable glanceLater = new Runnable() {
        @Override public void run() {
            if (!flashing && "normal".equals(curName)) {
                // mostly back to the middle, now and then a look aside
                boolean aside = rnd.nextFloat() < 0.55f;
                glance(aside ? rnd.nextFloat() * 1.6f - 0.8f : 0f, aside ? rnd.nextFloat() * 0.8f - 0.4f : 0f);
            }
            ui.postDelayed(this, 1500 + rnd.nextInt(2600));
        }
    };

    Face(Context ctx) {
        super(ctx);
        paint.setColor(0xFFF5F4FA);
        paint.setStyle(Paint.Style.FILL);
        snap(restName);
        setOnClickListener(v -> {
            // a tap: a little play
            String[] fun = {"glee", "wink", "happy", "awe", "excited"};
            flash(fun[rnd.nextInt(fun.length)], 1600);
        });
        setContentDescription("Face");
    }

    /** The expression it goes back to (shown now unless another is showing for a while). */
    void rest(String name) {
        restName = eyesFor(name);
        if (!flashing && !asleep()) show(restName);
    }

    /** Shows {@code name} for {@code ms}, then the resting expression again. */
    void flash(String name, long ms) {
        touch();
        show(name);
        flashing = true;
        ui.removeCallbacks(back);
        ui.postDelayed(back, ms);
    }

    /** Something was done: it's awake (surprised a moment if it was dozing), and the doze timer starts again. */
    void touch() {
        ui.removeCallbacks(doze);
        ui.postDelayed(doze, IDLE_MS);
        if (asleep()) {
            ui.removeCallbacksAndMessages(null);
            ui.postDelayed(doze, IDLE_MS);
            startIdle();
            show("surprised");
            flashing = true;
            ui.postDelayed(back, 700);
        }
    }

    private boolean asleep() {
        return "sleepy".equals(curName) || "asleep".equals(curName);
    }

    /** Glides to the expression {@code name} (the app's names, or the eyes' own). */
    void show(String name) {
        String n = eyesFor(name);
        stopSpin();
        if ("dizzy".equals(n)) spin();
        // thinking looks up and aside; anything else back to the middle
        if ("thinking".equals(name)) glance(0.7f, -0.7f);
        else if (!"normal".equals(n) && !"dizzy".equals(n)) glance(0f, 0f);
        if (n.equals(curName)) return;
        curName = n;
        float[][] target = LOOKS.get(n);
        for (int e = 0; e < 2; e++) {
            System.arraycopy(cur[e], 0, from[e], 0, N);
            System.arraycopy(target[e], 0, to[e], 0, N);
        }
        if (morph != null) morph.cancel();
        morph = ValueAnimator.ofFloat(0f, 1f);
        morph.setDuration(260);
        morph.setInterpolator(new OvershootInterpolator(1.1f));
        morph.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            for (int e = 0; e < 2; e++) for (int i = 0; i < N; i++) cur[e][i] = from[e][i] + (to[e][i] - from[e][i]) * t;
            invalidate();
        });
        morph.start();
    }

    /** Straight to an expression, with no glide (for pictures of it). */
    void snap(String name) {
        curName = eyesFor(name);
        float[][] target = LOOKS.get(curName);
        for (int e = 0; e < 2; e++) {
            System.arraycopy(target[e], 0, cur[e], 0, N);
            System.arraycopy(target[e], 0, to[e], 0, N);
        }
        blink = 0f;
        lookX = "thinking".equals(name) ? 0.7f : 0f;
        lookY = "thinking".equals(name) ? -0.7f : 0f;
        invalidate();
    }

    private void fallAsleep() {
        ui.removeCallbacks(blinkLater);
        ui.removeCallbacks(glanceLater);
        glance(0f, 0.3f);
        show("asleep");
    }

    private void blinkOnce(boolean twice) {
        if (asleep() || cur[0][H] < 0.5f) return;
        if (blinker != null) blinker.cancel();
        blinker = twice ? ValueAnimator.ofFloat(0f, 1f, 0f, 1f, 0f) : ValueAnimator.ofFloat(0f, 1f, 0f);
        blinker.setDuration(twice ? 340 : 170);
        blinker.addUpdateListener(a -> {
            blink = (float) a.getAnimatedValue();
            invalidate();
        });
        blinker.start();
    }

    private void glance(float x, float y) {
        if (glancer != null) glancer.cancel();
        final float x0 = lookX, y0 = lookY;
        glancer = ValueAnimator.ofFloat(0f, 1f);
        glancer.setDuration(170);
        glancer.setInterpolator(new DecelerateInterpolator());
        glancer.addUpdateListener(a -> {
            float k = (float) a.getAnimatedValue();
            lookX = x0 + (x - x0) * k;
            lookY = y0 + (y - y0) * k;
            invalidate();
        });
        glancer.start();
    }

    /** Dizzy: the eyes roll round and round. */
    private void spin() {
        if (glancer != null) glancer.cancel();
        spinner = ValueAnimator.ofFloat(0f, (float) (Math.PI * 4));
        spinner.setDuration(900);
        spinner.setInterpolator(new LinearInterpolator());
        spinner.addUpdateListener(a -> {
            float ang = (float) a.getAnimatedValue();
            lookX = (float) Math.cos(ang) * 0.7f;
            lookY = (float) Math.sin(ang) * 0.5f;
            invalidate();
        });
        spinner.start();
    }

    private void stopSpin() {
        if (spinner != null) {
            spinner.cancel();
            spinner = null;
        }
    }

    private void startIdle() {
        ui.removeCallbacks(blinkLater);
        ui.removeCallbacks(glanceLater);
        ui.postDelayed(blinkLater, 1800 + rnd.nextInt(2000));
        ui.postDelayed(glanceLater, 1200 + rnd.nextInt(1500));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ui.postDelayed(doze, IDLE_MS);
        startIdle();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ui.removeCallbacksAndMessages(null);
        for (ValueAnimator a : new ValueAnimator[]{morph, blinker, glancer, spinner}) if (a != null) a.cancel();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), s = Math.min(w, h);
        float cx = w / 2f + lookX * 0.1f * s, cy = h / 2f + lookY * 0.08f * s;
        float ew = 0.31f * s, eh = 0.41f * s, gap = 0.215f * s;
        // looking aside, the far eye a touch smaller, as on a turned head
        drawEye(c, cur[0], cx - gap, cy, ew * (1f - 0.08f * Math.max(0f, lookX)), eh, true);
        drawEye(c, cur[1], cx + gap, cy, ew * (1f - 0.08f * Math.max(0f, -lookX)), eh, false);
    }

    /** One eye: its rounded block, less its lids; {@code left} the eye on the left (its inner edge on its right). */
    private void drawEye(Canvas c, float[] p, float ex, float ey, float ew, float eh, boolean left) {
        float w = ew * p[W], h = Math.max(0.6f, eh * p[H] * (1f - 0.92f * blink));
        float top = ey - h / 2f + eh * p[DY] + (eh * p[H] - h) * 0.25f, bot = top + h;
        float l = ex - w / 2f, r = ex + w / 2f;
        float rt = Math.min(p[RT] * w, h / 2f), rb = Math.min(p[RB] * w, h / 2f);
        radii[0] = radii[1] = radii[2] = radii[3] = rt;
        radii[4] = radii[5] = radii[6] = radii[7] = rb;
        eye.reset();
        box.set(l, top, r, bot);
        eye.addRoundRect(box, radii, Path.Direction.CW);
        float in = left ? r : l, out = left ? l : r, pad = w;
        if (p[LI] > 0.001f || p[LO] > 0.001f) { // the upper lid: everything above the line from its inner to its outer edge
            float yi = top + p[LI] * h, yo = top + p[LO] * h;
            lid(in, yi, out, yo, top - h, pad);
            eye.op(cut, Path.Op.DIFFERENCE);
        }
        if (p[BI] > 0.001f || p[BO] > 0.001f) { // the lower lid
            float yi = bot - p[BI] * h, yo = bot - p[BO] * h;
            lid(in, yi, out, yo, bot + h, pad);
            eye.op(cut, Path.Op.DIFFERENCE);
        }
        if (p[ARCH] > 0.001f) { // an arch from below: the happy crescent
            float a = p[ARCH] * h;
            cut.reset();
            box.set(ex - 0.8f * w, bot - a, ex + 0.8f * w, bot + a + 0.4f * h);
            cut.addOval(box, Path.Direction.CW);
            eye.op(cut, Path.Op.DIFFERENCE);
        }
        c.drawPath(eye, paint);
    }

    /** The lid as a shape: the side of the line through (x1, y1) and (x2, y2) towards {@code far}. */
    private void lid(float x1, float y1, float x2, float y2, float far, float pad) {
        float slope = (y2 - y1) / (x2 - x1);
        float xa = Math.min(x1, x2) - pad, xb = Math.max(x1, x2) + pad;
        cut.reset();
        cut.moveTo(xa, y1 + slope * (xa - x1));
        cut.lineTo(xb, y1 + slope * (xb - x1));
        cut.lineTo(xb, far);
        cut.lineTo(xa, far);
        cut.close();
    }
}
