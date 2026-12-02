package app.currencyexchange.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * A face from the user's emoji pack (2.45, traced into res/drawable/emo_*.xml, in the widget's mood-icon white) that
 * takes the app icon's place at the top of the app's pages and the converter, and changes its expression with what's
 * done: it thinks while you type, smiles at a result, winks at a new tab, gets dizzy at a swap, falls asleep when
 * left alone and wakes up surprised. Each change cross-fades with a small pop. {@link #flash} shows an expression for
 * a while and then goes back to the resting one ({@link #rest}).
 */
final class Face extends View {
    /** How long left alone before it nods off. */
    private static final long IDLE_MS = 45_000L;

    private Drawable cur, prev;
    private String curName = "", restName = "laugh";
    private float t = 1f;
    private ValueAnimator anim;
    private boolean flashing;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable back = () -> {
        flashing = false;
        show(restName);
    };
    private final Runnable doze = () -> {
        ui.removeCallbacks(back);
        flashing = false;
        show("sleepy");
    };

    Face(Context ctx) {
        super(ctx);
        show(restName);
        setOnClickListener(v -> {
            // a tap: a little play
            String[] fun = {"playful", "love", "kiss", "cool", "laugh", "grateful"};
            flash(fun[(int) (Math.abs(System.nanoTime() / 1_000_000L) % fun.length)], 1600);
        });
        setContentDescription("Face");
    }

    /** The expression it goes back to (shown now unless another is showing for a while). */
    void rest(String name) {
        restName = name;
        if (!flashing && !"sleepy".equals(curName)) show(name);
    }

    /** Shows {@code name} for {@code ms}, then the resting expression again. */
    void flash(String name, long ms) {
        touch();
        show(name);
        flashing = true;
        ui.removeCallbacks(back);
        ui.postDelayed(back, ms);
    }

    /** Something was done: it's awake (surprised a moment if it was asleep), and the doze timer starts again. */
    void touch() {
        ui.removeCallbacks(doze);
        ui.postDelayed(doze, IDLE_MS);
        if ("sleepy".equals(curName)) {
            show("surprised");
            flashing = true;
            ui.removeCallbacks(back);
            ui.postDelayed(back, 700);
        }
    }

    /** Cross-fades to the expression {@code name} (an emo_ drawable). */
    void show(String name) {
        if (name.equals(curName)) return;
        int id = getResources().getIdentifier("emo_" + name, "drawable", getContext().getPackageName());
        if (id == 0) return;
        curName = name;
        prev = cur;
        cur = getContext().getDrawable(id).mutate();
        if (anim != null) anim.cancel();
        if (prev == null) {
            t = 1f;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(240);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ui.postDelayed(doze, IDLE_MS);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ui.removeCallbacks(doze);
        ui.removeCallbacks(back);
        if (anim != null) anim.cancel();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        // the traced frame leaves room round the ring for crowns and sparkles: drawn a little larger than the view
        int s = Math.round(Math.min(w, h) * 1.18f), l = (w - s) / 2, tp = (h - s) / 2;
        if (prev != null && t < 1f) { // the old expression fades and shrinks a little
            float k = 1f - 0.08f * t;
            draw(c, prev, l, tp, s, k, 1f - t);
        }
        if (cur != null) { // the new one fades in with a small pop
            float k = t < 1f ? 0.9f + 0.1f * t + 0.05f * (float) Math.sin(Math.PI * t) : 1f;
            draw(c, cur, l, tp, s, k, t);
        }
    }

    private static void draw(Canvas c, Drawable d, int l, int tp, int s, float k, float alpha) {
        int save = c.save();
        c.scale(k, k, l + s / 2f, tp + s / 2f);
        d.setBounds(l, tp, l + s, tp + s);
        d.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, alpha))));
        d.draw(c);
        c.restoreToCount(save);
    }
}
