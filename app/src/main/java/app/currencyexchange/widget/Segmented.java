package app.currencyexchange.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Nova's switch, after a car's mode selector: two or three cells side by side stepping from black to grey, a 1 px #333
 * line round them, and the lit frame (#B2B2B2, 1 px, over a 6% white fill) sliding to the choice in 460 ms with a
 * glint running through it. The chosen word is clay and Bold, the others #8F8F8F. Tap a word or swipe across; a change
 * ticks ({@link Theme#feel}). Square. (Until 3.0 a recessed track with a raised pill.)
 */
final class Segmented extends LinearLayout {
    interface Listener { void picked(int index); }

    /** Chosen and not chosen, as the tab bar uses them: ink and label. (The switch's own chosen word is clay.) */
    static final int ON = 0xFFF2F2F2, OFF = 0xFF8F8F8F;
    private static final int CLAY = 0xFFC18B68, LINE = 0xFF333333, FRAME = 0xFFB2B2B2, LIT = 0x0FFFFFFF;
    /** The cells' greys, black to grey: two cells, three cells. */
    private static final int[] TWO = {0xFF141414, 0xFF1F1F1F}, THREE = {0xFF121212, 0xFF1A1A1A, 0xFF232323};
    /** The frame's slide and the glint, as on the web (ms). */
    private static final long SLIDE = 460, GLINT = 760;

    private final float px;
    private final TextView[] labels;
    private final Glyph[] icons;
    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF(), pill = new RectF();
    private final int slop;
    private int selected;
    /** Where the frame is, in options (0 = over the first; fractions while it slides). */
    private float at;
    /** How far the glint has run through the frame (0 to 1), or -1 when it isn't running. */
    private float glint = -1;
    private ValueAnimator slide, shine;
    private float downX;
    private boolean swiping;

    /**
     * Options {@code words} (with {@code glyphs}, {@link Glyph} shapes, or null for words alone), {@code selected}
     * picked; {@code listener} hears when another is picked.
     */
    Segmented(Context c, String[] words, int[] glyphs, int selected, Listener listener) {
        this(c, words, glyphs, null, selected, listener);
    }

    /** As above with a small picture before each word ({@code images}). */
    Segmented(Context c, String[] words, android.graphics.Bitmap[] images, int selected, Listener listener) {
        this(c, words, null, images, selected, listener);
    }

    private Segmented(Context c, String[] words, int[] glyphs, android.graphics.Bitmap[] images, int selected,
                      Listener listener) {
        super(c);
        this.listener = listener;
        this.selected = selected;
        this.at = selected;
        px = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setOrientation(HORIZONTAL);
        setWillNotDraw(false);
        int line = Math.max(1, Math.round(px));
        setPadding(line, line, line, line);
        labels = new TextView[words.length];
        icons = new Glyph[words.length];
        for (int i = 0; i < words.length; i++) {
            final int index = i;
            LinearLayout option = new LinearLayout(c);
            option.setOrientation(HORIZONTAL);
            option.setGravity(Gravity.CENTER);
            option.setMinimumHeight(Math.round(42 * px));
            option.setPadding(Math.round(6 * px), 0, Math.round(6 * px), 0);
            if (glyphs != null) {
                ImageView icon = new ImageView(c);
                icons[i] = new Glyph(glyphs[i], i == selected ? CLAY : OFF, false, 1.5f);
                icon.setImageDrawable(icons[i]);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Math.round(16 * px), Math.round(16 * px));
                ip.rightMargin = Math.round(7 * px);
                option.addView(icon, ip);
            } else if (images != null && images[i] != null) {
                ImageView pic = new ImageView(c);
                pic.setImageBitmap(images[i]);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Math.round(16 * px), Math.round(16 * px));
                ip.rightMargin = Math.round(7 * px);
                option.addView(pic, ip);
            }
            TextView t = new Theme.FringeText(c);
            t.setText(words[i].toUpperCase(java.util.Locale.getDefault())); // spaced capitals
            t.setTextSize(12f / Theme.FONT_SCALE); // 12, as Nova's switch
            t.setTypeface(i == selected ? Theme.uiBold(c) : Theme.uiMedium(c));
            t.setLetterSpacing(0.1f);
            t.setTextColor(i == selected ? CLAY : OFF);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels[i] = t;
            option.addView(t);
            option.setClickable(true);
            option.setOnClickListener(v -> select(index, true));
            addView(option, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    /**
     * Picks option {@code index}, the frame sliding over to it with a glint (or jumping, without {@code animate}).
     * Tapping the chosen one again runs the glint alone, as on the web, with no tick and nothing picked.
     */
    void select(int index, boolean animate) {
        if (index == selected && animate) {
            if (isAttachedToWindow()) shine();
            return;
        }
        int from = selected;
        selected = index;
        if (slide != null) slide.cancel();
        if (animate && isAttachedToWindow()) {
            Theme.feel(this, Theme.SWITCH);
            slide = ValueAnimator.ofFloat(at, index);
            slide.setDuration(SLIDE);
            slide.setInterpolator(Theme.ease());
            slide.addUpdateListener(a -> {
                at = (float) a.getAnimatedValue();
                paintLabels();
                invalidate();
            });
            slide.start();
            shine();
        } else {
            at = index;
            paintLabels();
            invalidate();
        }
        if (from != index && listener != null && animate) listener.picked(index);
    }

    int selected() { return selected; }

    /**
     * The glint: a band of light running left to right through the lit frame as it fades, on Nova's ease, so it
     * crosses quickly and bright and fades out as the frame lands (the trip planner's, to the frame). Work that would
     * stall the main thread meanwhile waits for it ({@link Theme#whenStill}).
     */
    private void shine() {
        if (shine != null) shine.cancel();
        Theme.stillAt = Math.max(Theme.stillAt, android.os.SystemClock.uptimeMillis() + SLIDE);
        shine = ValueAnimator.ofFloat(0f, 1f);
        shine.setDuration(GLINT);
        shine.setInterpolator(Theme.ease());
        shine.addUpdateListener(a -> {
            glint = (float) a.getAnimatedValue();
            invalidate();
        });
        shine.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                glint = -1;
                invalidate();
            }
        });
        shine.start();
    }

    /** The words and icons: clay and Bold under the frame, #8F8F8F elsewhere, blending as it passes. */
    private void paintLabels() {
        for (int i = 0; i < labels.length; i++) {
            float near = Math.max(0f, 1f - Math.abs(at - i));
            int c = Scene.mix(OFF, CLAY, near);
            labels[i].setTextColor(c);
            android.graphics.Typeface tf = near > 0.5f ? Theme.uiBold(getContext()) : Theme.uiMedium(getContext());
            if (labels[i].getTypeface() != tf) labels[i].setTypeface(tf);
            if (icons[i] != null) icons[i].setColour(c);
        }
    }

    /** A swipe across the switch moves the choice with the finger. */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                swiping = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!swiping && Math.abs(e.getX() - downX) > slop) {
                    swiping = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return swiping;
            default:
                return false;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!swiping) return super.onTouchEvent(e);
        int n = labels.length;
        float cell = (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) n;
        int i = Math.max(0, Math.min(n - 1, (int) ((e.getX() - getPaddingLeft()) / cell)));
        if (i != selected) select(i, true);
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) swiping = false;
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight(), n = labels.length;
        if (w <= 0 || h <= 0 || n == 0) return;
        float line = Math.max(1f, Math.round(px)), in = line / 2;
        float cell = (w - 2 * line) / n;
        // the cells, black to grey
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            paint.setColor(n == 2 ? TWO[i] : n == 3 ? THREE[i] : Scene.mix(THREE[0], THREE[2], n == 1 ? 0 : i / (n - 1f)));
            canvas.drawRect(line + i * cell, line, line + (i + 1) * cell, h - line, paint);
        }
        // the line round them
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        paint.setColor(LINE);
        box.set(in, in, w - in, h - in);
        canvas.drawRect(box, paint);
        // the lit frame over the choice, over the line
        pill.set(at * cell, 0, at * cell + cell + 2 * line, h);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(LIT);
        canvas.drawRect(pill, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(FRAME);
        canvas.drawRect(pill.left + in, pill.top + in, pill.right - in, pill.bottom - in, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** The glint goes over the words, as on the web, inside the frame's line. */
    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (glint < 0 || pill.isEmpty()) return;
        // a band 45% of the frame wide, from just left of it to just past its right side, white at 32% fading to 0
        float line = Math.max(1f, Math.round(px));
        float inner = pill.width() - 2 * line, gw = inner * 0.45f;
        float x = pill.left + line - gw + glint * inner * 1.44f;
        canvas.save();
        canvas.clipRect(pill.left + line, pill.top + line, pill.right - line, pill.bottom - line);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(x, 0, x + gw, 0, new int[]{0x00FFFFFF,
                Scene.alpha(0xFFFFFFFF, 0.32f * (1 - glint)), 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(x, pill.top, x + gw, pill.bottom, paint);
        paint.setShader(null);
        canvas.restore();
    }
}
