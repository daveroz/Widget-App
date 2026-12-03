package app.currencyexchange.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.TextView;

/**
 * Worldly's visual language: OLED-black panels lit in the playing song's colour, with edges lit like light catching
 * them rather than solid borders, in the chosen {@link Look}. Structure (edges, rules, ticks, small labels) is in the
 * song's line colour ({@link Scene#line}); the key light (the song's colour, Worldly's own orange when nothing plays) is kept for what
 * matters right now: live values, today, and what's on, which is "lit" (a touch of the key on the black with a glowing
 * key edge). Small labels are spaced bold capitals. Type stays the original Carbon+ font from the KWGT preset. Used by
 * the settings screen, the converter and the widget renderer so they all feel like one family. Amber stays fixed
 * only where it means something: "needs attention" on the settings screen.
 */
final class Theme {
    private Theme() {}

    // surfaces (darkest to lightest)
    static final int BG = 0xFF000000;        // the room behind everything: black, all over (2.21)
    static final int HEADER = 0xFF070A10;
    static final int PANEL = 0xFF0B1220;
    static final int SURFACE = 0xFF0D1422;
    static final int SURFACE_HI = 0xFF131C2C;
    static final int DEEP = 0xFF020306;
    /** A card on the settings screen: nearly the panels' black, so the room behind barely shows. */
    static final int CARD = 0xF5010203;
    /** A well inside a card (inputs, pickers): a breath lighter than the card. */
    static final int WELL = 0xFF06080C;
    static final int NIGHT = 0xFF33405A;     // the night strip on the clocks
    // text
    static final int TEXT = 0xFFEEF4F8;
    static final int TEXT_SOFT = 0xFFC9D4DD;
    static final int MUTED = 0xFF8FA0B3;
    static final int DIM = 0xFF6F8091;
    // the key light
    static final int AMBER = 0xFFEB9438;
    static final int AMBER_MID = 0xFFE08A33;
    static final int AMBER_DEEP = 0xFFC97624;
    /** The key a quarter of the way to white: labels and lines drawn in the light. */
    static final int AMBER_LIGHT = 0xFFF0AE6A;
    /** The key almost white: the hot core of a lamp. */
    static final int LED = 0xFFFDF2E7;
    static final int GREEN = 0xFF34D399;

    /** The light the screens are drawn in: the playing song's colour, as on the widgets (Worldly's own orange when nothing plays). */
    static Scene accent() {
        return Ambience.scene();
    }

    /** A hairline in the song's line colour, {@code strength} strong (0 to 1). */
    static int line(float strength) {
        return Scene.alpha(accent().line, strength);
    }

    private static Typeface uiMedium, uiSemi, uiBold, monoMedium, monoSemi, monoBold;

    /**
     * How large text is drawn for a given size. Every size was tuned for Carbon+, the font before Futura (1.85), whose
     * capitals are 0.58 of its size; Futura's are 0.754, so sizes are scaled by this to keep the same capital height.
     */
    static final float FONT_SCALE = 0.58f / 0.754f;

    private static synchronized void init(Context c) {
        if (uiMedium != null) return;
        Context app = c.getApplicationContext();
        // Futura 100 everywhere: Text Medium (cut for small sizes) for text and numbers, Bold for titles and the big
        // clock digits.
        Typeface regular = load(app, "fonts/futura100-text-medium.otf", Typeface.create("sans-serif-medium", Typeface.NORMAL));
        Typeface bold = load(app, "fonts/futura100-bold.otf", Typeface.create("sans-serif", Typeface.BOLD));
        uiMedium = regular;
        uiSemi = regular;
        uiBold = bold;
        monoMedium = regular;
        monoSemi = regular;
        monoBold = bold;
    }

    private static Typeface load(Context c, String asset, Typeface fallback) {
        try {
            return Typeface.createFromAsset(c.getAssets(), asset);
        } catch (Exception e) {
            return fallback;
        }
    }

    static Typeface uiMedium(Context c) { init(c); return uiMedium; }
    static Typeface uiSemi(Context c) { init(c); return uiSemi; }
    static Typeface uiBold(Context c) { init(c); return uiBold; }
    static Typeface monoMedium(Context c) { init(c); return monoMedium; }
    static Typeface monoSemi(Context c) { init(c); return monoSemi; }
    static Typeface monoBold(Context c) { init(c); return monoBold; }

    // ---- drawable helpers for the settings screen ----

    static float dp(Context c, float v) { return v * c.getResources().getDisplayMetrics().density; }

    /** Rounded box with an optional 1dp border (stroke = 0 for none). */
    static GradientDrawable box(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, Math.round(dp(c, 1))), stroke);
        return g;
    }

    /**
     * A card on the settings screen, after the glowing card reference: near black on the left, warming into the song's
     * colour on the right, with a hairline edge that's light at the top left and fades round, and a faint sheen along
     * its top.
     */
    static Drawable card(Context c, float radiusDp) {
        return new Card(dp(c, radiusDp), dp(c, 1), CARD);
    }

    /** A card floating over anything (the converter): nearly opaque, so the numbers read over any wallpaper. */
    static Drawable card(Context c, float radiusDp, int fill) {
        return new Card(dp(c, radiusDp), dp(c, 1), fill);
    }

    /**
     * A tile on the settings screen (2.20): a card ({@link #card}); {@code lifted}, the one that stands out in a row of
     * them, as the reference's "Next service" tile, a lighter grey glass.
     */
    static Drawable tile(Context c, float radiusDp, boolean lifted) {
        Card k = new Card(dp(c, radiusDp), dp(c, 1), CARD);
        k.lifted = lifted;
        return k;
    }

    /** How strong the glass ring round the page's badge is along its length ({@link #glassEdge}). */
    private static final float[] RING_RIM = {0.75f, 0.55f, 0.28f, 0.2f, 0.26f, 0.42f, 0.5f};

    /** A ring of crystal round something round (2.20: the page's badge, as the car app's logo in its glass ring). */
    static Drawable ring(Context c) {
        return new GlassButton(0x00000000, 0, dp(c, 1.3f), Stage.ICE, RING_RIM, true);
    }

    private static final android.util.LruCache<Integer, Bitmap> BADGES = new android.util.LruCache<>(4);

    /**
     * The icon's crystal ball for a page's head (2.20; the converter's too since 2.23; the globe in it is a widget since
     * 2.60), {@code size} pixels: the icon's two layers (deep space and the ball), the ball drawn larger so it fills its
     * ring as the car app's logo does, cut to a circle. Wear it with a {@link #ring}.
     */
    static Bitmap badge(Context c, int size) {
        Bitmap hit = BADGES.get(size);
        if (hit != null) return hit;
        Bitmap sq = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(sq);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Bitmap back = android.graphics.BitmapFactory.decodeResource(c.getResources(), R.mipmap.ic_launcher_background);
        Bitmap globe = android.graphics.BitmapFactory.decodeResource(c.getResources(), R.mipmap.ic_launcher_foreground);
        if (back != null) cv.drawBitmap(back, null, new RectF(0, 0, size, size), p);
        float big = size * 1.42f, at = (size - big) / 2f;
        if (globe != null) cv.drawBitmap(globe, null, new RectF(at, at, at + big, at + big), p);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        p.setShader(new android.graphics.BitmapShader(sq, android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP));
        new Canvas(out).drawCircle(size / 2f, size / 2f, size / 2f, p);
        BADGES.put(size, out);
        return out;
    }

    /** An icon disc (2.23, as the app's Widgets tiles and the Calendar's "+"): dark glass, a faint icy line round it. */
    static Drawable disc(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Scene.mix(0xFF1E222A, Stage.ICE, 0.07f), Scene.mix(0xFF1E222A, 0xFF000000, 0.14f)});
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(Math.max(1, Math.round(dp(c, 0.8f))), Scene.alpha(Stage.ICE, 0.12f));
        return g;
    }

    /** A pill (2.20): fully round ends, {@code fill}, and a faint line of light along its top when {@code edged}. */
    static GradientDrawable pill(Context c, int fill, boolean edged) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, 100));
        if (edged) g.setStroke(Math.max(1, Math.round(dp(c, 0.8f))), Scene.alpha(Stage.ICE, 0.12f));
        return g;
    }

    /**
     * A well inside a card: inputs and pickers, a pane of the crystal's navy glass (2.06) with an icy hairline. The edge
     * turns to the key when it's focused or pressed.
     */
    static GradientDrawable well(Context c, float radiusDp, boolean active) {
        Scene s = accent();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, active
                ? new int[]{Scene.alpha(s.key, 0.18f), Scene.alpha(s.key, 0.1f)}
                : new int[]{0xFF111520, 0xFF080A10});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, Math.round(dp(c, 1))), active ? Scene.alpha(s.key, 0.6f) : Scene.alpha(Stage.ICE, 0.16f));
        return g;
    }

    /** A card picture ({@link #card}), drawn once whenever its size changes, in the light it was made in. */
    static final class Card extends Drawable {
        private final float radius, px;
        private final int fill;
        /** The tile that stands out in a row (2.20): a lighter grey glass. */
        boolean lifted;
        private final Scene scene = accent();
        private Bitmap picture;

        Card(float radius, float px, int fill) {
            this.radius = radius;
            this.px = px;
            this.fill = fill;
        }

        @Override
        protected void onBoundsChange(Rect b) {
            picture = null;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            if (picture == null) {
                picture = Bitmap.createBitmap(b.width(), b.height(), Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(picture);
                float r = Math.min(radius, b.height() / 2f), opacity = ((fill >>> 24) & 0xFF) / 255f;
                RectF box = new RectF(0, 0, b.width(), b.height());
                Stage.fill(c, box, Stage.round(r), scene, opacity, px, 0f, null); // the same card as the widgets'
                if (lifted) {
                    Paint lift = new Paint(Paint.DITHER_FLAG);
                    lift.setShader(new android.graphics.LinearGradient(0, 0, 0, b.height(), Scene.alpha(0xFFA8B4C4, 0.13f),
                            Scene.alpha(0xFFA8B4C4, 0.09f), android.graphics.Shader.TileMode.CLAMP));
                    c.drawRect(box, lift);
                }
                c.restore();
                Stage.rim(c, box, Stage.round(r), px);
            }
            canvas.drawBitmap(picture, b.left, b.top, null);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Something that's on, or the main action, after the Justice store's buttons (without their glow): solid, in the
     * light's main colour ({@link #litFill}), with a glass rim paler than it ({@link #glassEdge}); its text near black
     * on a bright colour, white on a deep one. The same size and corners as everything else, on or off.
     */
    static Drawable lit(Context c, float radiusDp, boolean pressed) {
        Scene s = accent();
        int fill = litFill(s);
        return new GlassButton(pressed ? Scene.mix(fill, 0xFF000000, 0.14f) : fill, dp(c, radiusDp), dp(c, 1.2f),
                litEdge(s), LIT_RIM, false);
    }

    /** A lit button's rim colour: its fill paled further toward a warm white, so the rim reads as light on it. */
    static int litEdge(Scene s) {
        return Scene.mix(litFill(s), 0xFFFFF8EE, 0.6f);
    }

    /** A dark button's fill: the crystal logo's deep navy glass (2.06), with a breath of the song's colour. */
    static int darkFill(Scene s) {
        return Scene.mix(0xFF141823, s.key, 0.04f);
    }

    /** A dark button's rim colour: the crystal's icy white (2.06), a touch of the song's line colour in it. */
    static int darkEdge(Scene s) {
        return Scene.mix(Stage.ICE, s.line, 0.1f);
    }

    /**
     * A round button drawn straight onto a canvas (the widgets' buttons): a solid {@code fill} at (cx, cy), radius
     * {@code r}, with a glass rim {@code stroke} wide ({@link #glassEdge}) in {@code edge}, {@code rim} strong.
     */
    static void glassCircle(Canvas c, float cx, float cy, float r, float stroke, int fill, int edge, float[] rim) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        RectF box = new RectF(cx - r, cy - r, cx + r, cy + r);
        p.setShader(crystal(box, fill));
        c.drawCircle(cx, cy, r, p);
        float in = stroke / 2;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke);
        p.setShader(glassEdge(box, edge, rim));
        c.drawCircle(cx, cy, r - in, p);
        // the bevel's inner line, fainter (2.06, as the crystal logo's)
        p.setStrokeWidth(Math.max(1f, stroke * 0.6f));
        p.setShader(glassEdge(box, edge, scaled(rim, 0.35f)));
        c.drawCircle(cx, cy, r - stroke * 2.2f, p);
    }

    /**
     * A button's fill as crystal (2.06): its colour a touch lighter towards the top left, where the light is, and a touch
     * deeper towards the bottom right, across {@code box}.
     */
    static android.graphics.Shader crystal(RectF box, int fill) {
        return new android.graphics.LinearGradient(box.left, box.top, box.right, box.bottom,
                Scene.mix(fill, Stage.ICE, 0.07f), Scene.mix(fill, 0xFF000000, 0.14f), android.graphics.Shader.TileMode.CLAMP);
    }

    private static float[] scaled(float[] a, float k) {
        float[] out = new float[a.length];
        for (int i = 0; i < a.length; i++) out[i] = a[i] * k;
        return out;
    }

    /**
     * How strong a glass rim is along its length ({@link #glassEdge}): a dark button's, measured off the Justice store's
     * "Shop all" button (white over its near black), and a lit button's, fuller.
     */
    static final float[] DARK_RIM = {0.27f, 0.2f, 0.06f, 0.03f, 0.06f, 0.13f, 0.15f};
    static final float[] LIT_RIM = {0.8f, 0.66f, 0.36f, 0.28f, 0.34f, 0.5f, 0.56f};
    /** Where along the rim each strength is, from its top left (0) round to its bottom right (1). */
    private static final float[] RIM_AT = {0f, 0.2f, 0.35f, 0.5f, 0.65f, 0.8f, 1f};

    /**
     * A glass rim's colour along its length, after the Justice store's buttons: not a flat border but light caught by the
     * glass's edge, brightest at the top left, fading almost to nothing across the top middle and the bottom left, and
     * coming back, softer, at the bottom right where the light reflects inside the glass. A gradient at 45° across
     * {@code box} (the way CSS draws "135deg"), in {@code colour}, {@code alphas} strong at {@link #RIM_AT}.
     */
    static android.graphics.Shader glassEdge(RectF box, int colour, float[] alphas) {
        float cx = box.centerX(), cy = box.centerY(), q = (box.width() + box.height()) / 4f;
        int[] colours = new int[alphas.length];
        // one colour all round: the bottom right's light the same as the top left's (2.10)
        for (int i = 0; i < alphas.length; i++) colours[i] = Scene.alpha(colour, alphas[i]);
        return new android.graphics.LinearGradient(cx - q, cy - q, cx + q, cy + q, colours, RIM_AT,
                android.graphics.Shader.TileMode.CLAMP);
    }

    /** A button: a solid fill in its rounded shape (or round), with a glass rim ({@link #glassEdge}). */
    private static final class GlassButton extends Drawable {
        private final int fill, edge;
        private final float radius, stroke;
        private final float[] rim;
        private final boolean round;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF box = new RectF();

        GlassButton(int fill, float radius, float stroke, int edge, float[] rim, boolean round) {
            this.fill = fill;
            this.radius = radius;
            this.stroke = Math.max(1f, stroke);
            this.edge = edge;
            this.rim = rim;
            this.round = round;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            box.set(b);
            float r = round ? Math.min(b.width(), b.height()) / 2f : Math.min(radius, b.height() / 2f);
            if ((fill >>> 24) != 0) { // a ring (2.20) has no fill: only its rim over what's under it
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(crystal(box, fill));
                canvas.drawRoundRect(box, r, r, paint);
            }
            float in = stroke / 2;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setShader(glassEdge(box, edge, rim));
            box.inset(in, in);
            canvas.drawRoundRect(box, r - in, r - in, paint);
            // the bevel's inner line, fainter
            float deep = stroke * 1.8f;
            paint.setStrokeWidth(Math.max(1f, stroke * 0.6f));
            paint.setShader(glassEdge(box, edge, scaled(rim, 0.35f)));
            box.inset(deep, deep);
            canvas.drawRoundRect(box, Math.max(0, r - in - deep), Math.max(0, r - in - deep), paint);
            paint.setShader(null);
        }

        @Override
        public void getOutline(android.graphics.Outline outline) {
            Rect b = getBounds();
            float r = round ? Math.min(b.width(), b.height()) / 2f : Math.min(radius, b.height() / 2f);
            outline.setRoundRect(b, r);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** A lit button's fill: the light's main colour, the middle one of its three ({@link Scene#key}). */
    static int litFill(Scene s) {
        return s.key;
    }

    /** Text on a lit button ({@link #lit}): near black on a bright colour, white on a deep one ({@link #onLit(int)}). */
    static int onLit() {
        return onLit(litFill(accent()));
    }

    /**
     * Text or a symbol on something solid in {@code colour}: white on a deep colour (violet, crimson), near black on a
     * bright one (amber, teal, green), where white would barely read.
     */
    static int onLit(int colour) {
        return Scene.luminance(colour) > 0.3f ? 0xFF0B0A12 : 0xFFFFFFFF;
    }

    /**
     * A button that's off, or a quieter action, after the Justice store's dark buttons: near black (a breath of the
     * song's colour) with a glass rim ({@link #glassEdge}) in a warm white.
     */
    static Drawable dark(Context c, float radiusDp, boolean pressed) {
        return darkButton(c, radiusDp, pressed, false);
    }

    /** A round icon button in the app (the converter's swap): a dark button ({@link #dark}), round. */
    static Drawable iconButton(Context c, boolean pressed) {
        return darkButton(c, 0, pressed, true);
    }

    private static Drawable darkButton(Context c, float radiusDp, boolean pressed, boolean round) {
        Scene s = accent();
        int fill = darkFill(s);
        return new GlassButton(pressed ? Scene.mix(fill, 0xFFFFFFFF, 0.06f) : fill, dp(c, radiusDp), dp(c, 1.2f),
                darkEdge(s), DARK_RIM, round);
    }

    /** An icon button's dark fill: the song's colour, deep and dark. */
    static int iconFill(Scene s) {
        return Scene.mix(s.key, 0xFF0B0A12, 0.8f);
    }

    /** An icon button's glyph: the song's colour, pale. */
    static int iconGlyph(Scene s) {
        return Scene.mix(s.key, 0xFFFFFFFF, 0.72f);
    }

    /** A TextView with the subtle colour fringe all text has (see {@link Lens#text}), never a glow. */
    static class FringeText extends TextView {
        /** Sizes as tuned for Carbon+, drawn at the same capital height in Futura ({@link #FONT_SCALE}). */
        @Override
        public void setTextSize(int unit, float size) {
            super.setTextSize(unit, size * FONT_SCALE);
        }

        FringeText(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Lens.text(this, canvas);
            super.onDraw(canvas);
        }
    }

    /**
     * Big numbers (2.20), as the reference's "89" and "54,320": polished metal, white at the top of the figures
     * turning to a cool silver at their foot. No fringe, no glow.
     */
    static class Chrome extends TextView {
        Chrome(Context c) {
            super(c);
        }

        @Override
        public void setTextSize(int unit, float size) {
            super.setTextSize(unit, size * FONT_SCALE);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            Paint.FontMetrics fm = getPaint().getFontMetrics();
            float base = getBaseline(), top = base + fm.ascent * 0.78f;
            getPaint().setShader(new android.graphics.LinearGradient(0, top, 0, base,
                    new int[]{0xFFFFFFFF, 0xFFE6EAF0, 0xFFA3ACB8}, new float[]{0f, 0.42f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
        }
    }

    /** An input with the subtle colour fringe all text has, as {@link FringeText}. */
    static class FringeEdit extends android.widget.EditText {
        @Override
        public void setTextSize(int unit, float size) {
            super.setTextSize(unit, size * FONT_SCALE);
        }

        FringeEdit(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Lens.text(this, canvas);
            super.onDraw(canvas);
        }
    }

    /** Small label: bold capitals, spaced out, like markings on a piece of equipment. */
    static void label(Context c, TextView t) {
        t.setAllCaps(true);
        t.setTypeface(uiBold(c));
        t.setTextSize(11);
        t.setLetterSpacing(0.22f);
    }

    /** A card's title (WORLD CLOCKS, CONVERTER...): a label ({@link #label}), a little bigger than the others. */
    static void cardTitle(Context c, TextView t) {
        label(c, t);
        t.setTextSize(14f);
    }

    static StateListDrawable pressable(Drawable normal, Drawable pressed) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, pressed);
        s.addState(new int[]{}, normal);
        return s;
    }
}
