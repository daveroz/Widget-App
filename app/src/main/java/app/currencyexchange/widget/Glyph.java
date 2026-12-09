package app.currencyexchange.widget;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Nova 2's icons (the Nova_Visuals repository, icons/icons.js), as the apps draw them: thin lines on a 24-unit grid with
 * square ends and mitre joins, one colour. Chosen (the open tab) an icon is drawn heavier (2 units rather than 1.5) and
 * its solid parts fill in (play's triangle, a battery's charge); dots are always filled. The path data below is
 * icons.js's, word for word: when an icon changes there, copy it here. (Until LotoLab 3.1 and Worldly 3.1 these were
 * Nova 1's glyphs, drawn in code and filled in when chosen.)
 */
final class Glyph extends Drawable {
    static final int GLOBE = 0, CLOCK = 1, RATES = 2, WIDGETS = 3, STATUS = 4, REFRESH = 5, SPARKLE = 6, IMAGE = 7,
            WAVE = 8, STOPWATCH = 9, CHEVRON = 10, PLUS = 11, PIN = 12, CALENDAR = 13, BATTERY = 14, NOTE = 15,
            LEVELS = 16, CHECK = 17, PLAY = 18, PAUSE = 19, PREV = 20, NEXT = 21, SWAP = 22, BALL = 23, CHART = 24,
            BELL = 25;

    /** Each icon's lines, solid parts and dots, as SVG path data on the 24 grid (icons.js's d, solid and dot). */
    private static final String[][] DATA = {
            /* GLOBE */ {"M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z M12 3c-2.6 2.6-4 5.6-4 9s1.4 6.4 4 9M12 3c2.6 2.6 4 5.6 4 9s-1.4 6.4-4 9 M3 12h18", null, null},
            /* CLOCK */ {"M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z M12 7v5l3.5 2", null, null},
            /* RATES */ {"M4 8h15l-4-4 M20 16H5l4 4", null, null},
            /* WIDGETS */ {"M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z", null, null},
            /* STATUS */ {"M3 12h4l2.5-6 5 12 2.5-6h4", null, null},
            /* REFRESH */ {"M19.5 12a7.5 7.5 0 1 1-2.2-5.3 M19.5 4v4.5H15", null, null},
            /* SPARKLE */ {"M12 3v5M12 16v5M3 12h5M16 12h5", null, "M10.75 10.75h2.5v2.5h-2.5Z"},
            /* IMAGE */ {"M3.5 4.5h17v15h-17z M3.5 16l5-5 4 4 2.5-2.5 5.5 5.5", null, "M14.3 7.8h2.4v2.4h-2.4Z"},
            /* WAVE */ {"M3 16l5-6 4 3.5L17 7l4 4.5", null, null},
            /* STOPWATCH */ {"M4.5 13.5a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0Z M12 13.5V9.5M10 2.5h4M12 2.5V6M18.5 6.5l1.5-1.5", null, null},
            /* CHEVRON */ {"M9 6l6 6-6 6", null, null},
            /* PLUS */ {"M12 5v14M5 12h14", null, null},
            /* PIN */ {"M12 21.5s-6.5-6.2-6.5-11.5a6.5 6.5 0 0 1 13 0c0 5.3-6.5 11.5-6.5 11.5z", null, "M10.5 8.5h3v3h-3Z"},
            /* CALENDAR */ {"M3.5 5.5h17v15h-17z M3.5 10h17M8 3v5M16 3v5", null, "M7 13h2v2h-2Z"},
            /* BATTERY */ {"M3 7.5h16v9H3z M21 10.5v3", "M5.5 10h7v4h-7z", null},
            /* NOTE */ {"M9 18V5l11-2v13 M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0Z M15 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0Z", null, null},
            /* LEVELS */ {"M5 20V14M9.67 20V8M14.33 20V11M19 20V4", null, null},
            /* CHECK */ {"M5 12.5l4.5 4.5L19 7.5", null, null},
            /* PLAY */ {null, "M7 4.5v15L19.5 12z", null},
            /* PAUSE */ {null, "M6.5 5h4v14h-4zM13.5 5h4v14h-4z", null},
            /* PREV */ {"M5.5 5v14", "M18.5 5v14L8.5 12z", null},
            /* NEXT */ {"M18.5 5v14", "M5.5 5v14l10-7z", null},
            /* SWAP */ {"M8 20V5L4 9 M16 4v15l4-4", null, null},
            /* BALL */ {"M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "M7.8 12a4.2 4.2 0 1 0 8.4 0a4.2 4.2 0 1 0 -8.4 0Z", null},
            /* CHART */ {"M4 20.5h16 M6.5 17V12M12 17V6M17.5 17V9.5", null, null},
            /* BELL */ {"M6 17V10.5a6 6 0 0 1 12 0V17 M4 17h16 M10 20.5h4", null, null},
    };
    private static final Path[][] PATHS = new Path[DATA.length][];

    private final int shape;
    private final boolean chosen;
    private final float weight;
    private int colour;
    private int alpha = 255;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Icon {@code shape} in {@code colour}; {@code chosen} fills in its solid parts. {@code weight} is its lines' width
     * in grid units: 1.5, or 2 when chosen.
     */
    Glyph(int shape, int colour, boolean chosen, float weight) {
        this.shape = shape;
        this.colour = colour;
        this.chosen = chosen;
        this.weight = weight;
        paint.setStrokeCap(Paint.Cap.SQUARE);
        paint.setStrokeJoin(Paint.Join.MITER);
        paint.setStrokeMiter(10f);
    }

    /** As above, its lines 1.5, or 2 when chosen. */
    Glyph(int shape, int colour, boolean chosen) {
        this(shape, colour, chosen, chosen ? 2f : 1.5f);
    }

    void setColour(int c) {
        colour = c;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0 || shape < 0 || shape >= DATA.length) return;
        Path[] p = paths(shape);
        float s = Math.min(b.width(), b.height()) / 24f;
        canvas.save();
        canvas.translate(b.centerX() - 12 * s, b.centerY() - 12 * s);
        canvas.scale(s, s);
        paint.setColor(colour);
        paint.setAlpha(Color.alpha(colour) * alpha / 255);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(weight);
        if (p[0] != null) canvas.drawPath(p[0], paint);
        if (p[1] != null) {
            if (chosen) paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(p[1], paint);
        }
        if (p[2] != null) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(p[2], paint);
        }
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { this.alpha = alpha; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    /** The icon's three paths (lines, solid parts, dots; null where it has none), parsed once. */
    private static synchronized Path[] paths(int shape) {
        if (PATHS[shape] == null) {
            Path[] p = new Path[3];
            for (int i = 0; i < 3; i++) {
                String d = DATA[shape][i];
                if (d == null) continue;
                Path path = new Path();
                parse(d, new Sink() {
                    public void moveTo(float x, float y) { path.moveTo(x, y); }
                    public void lineTo(float x, float y) { path.lineTo(x, y); }
                    public void cubicTo(float x1, float y1, float x2, float y2, float x, float y) { path.cubicTo(x1, y1, x2, y2, x, y); }
                    public void close() { path.close(); }
                });
                p[i] = path;
            }
            PATHS[shape] = p;
        }
        return PATHS[shape];
    }

    /** Where {@link #parse} draws: a path's four moves, all absolute. */
    interface Sink {
        void moveTo(float x, float y);
        void lineTo(float x, float y);
        void cubicTo(float x1, float y1, float x2, float y2, float x, float y);
        void close();
    }

    /**
     * SVG path data (M L H V C S Q T A Z, absolute and relative) drawn into {@code out} as moves, lines and cubic
     * curves: quadratic curves are raised to cubics and arcs split into quarter-turn cubics.
     */
    static void parse(String d, Sink out) {
        int i = 0, n = d.length();
        char cmd = 0;
        float x = 0, y = 0, sx = 0, sy = 0;     // the pen; where the subpath started
        float cx = 0, cy = 0;                   // the last control point, for S and T
        char last = 0;
        float[] a = new float[7];
        while (i < n) {
            char ch = d.charAt(i);
            if (Character.isLetter(ch) && ch != 'e' && ch != 'E') {
                cmd = ch;
                i++;
                if (cmd == 'Z' || cmd == 'z') {
                    out.close();
                    x = sx;
                    y = sy;
                    last = cmd;
                }
                continue;
            }
            if (ch == ' ' || ch == ',' || ch == '\n' || ch == '\t' || ch == '\r') {
                i++;
                continue;
            }
            int count;
            switch (Character.toUpperCase(cmd)) {
                case 'M': case 'L': case 'T': count = 2; break;
                case 'H': case 'V': count = 1; break;
                case 'C': count = 6; break;
                case 'S': case 'Q': count = 4; break;
                case 'A': count = 7; break;
                default: throw new IllegalArgumentException("path data: " + d);
            }
            for (int k = 0; k < count; k++) {
                while (i < n && (d.charAt(i) == ' ' || d.charAt(i) == ',')) i++;
                int start = i;
                if (i < n && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
                boolean dot = false, exp = false;
                while (i < n) {
                    char c = d.charAt(i);
                    if (Character.isDigit(c)) i++;
                    else if (c == '.' && !dot && !exp) { dot = true; i++; }
                    else if ((c == 'e' || c == 'E') && !exp) {
                        exp = true;
                        i++;
                        if (i < n && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
                    } else break;
                    // an arc's flags are single digits, often written together ("a1 1 0 01 2 2")
                    if (Character.toUpperCase(cmd) == 'A' && (k == 3 || k == 4)) break;
                }
                a[k] = Float.parseFloat(d.substring(start, i));
            }
            boolean rel = Character.isLowerCase(cmd);
            float ox = rel ? x : 0, oy = rel ? y : 0;
            char up = Character.toUpperCase(cmd);
            boolean smoothC = last == 'C' || last == 'c' || last == 'S' || last == 's';
            boolean smoothQ = last == 'Q' || last == 'q' || last == 'T' || last == 't';
            switch (up) {
                case 'M':
                    x = ox + a[0];
                    y = oy + a[1];
                    sx = x;
                    sy = y;
                    out.moveTo(x, y);
                    cmd = rel ? 'l' : 'L';                // more pairs after a move are lines
                    break;
                case 'L':
                    x = ox + a[0];
                    y = oy + a[1];
                    out.lineTo(x, y);
                    break;
                case 'H':
                    x = ox + a[0];
                    out.lineTo(x, y);
                    break;
                case 'V':
                    y = oy + a[0];
                    out.lineTo(x, y);
                    break;
                case 'C':
                    out.cubicTo(ox + a[0], oy + a[1], ox + a[2], oy + a[3], ox + a[4], oy + a[5]);
                    cx = ox + a[2];
                    cy = oy + a[3];
                    x = ox + a[4];
                    y = oy + a[5];
                    break;
                case 'S': {
                    float x1 = smoothC ? 2 * x - cx : x, y1 = smoothC ? 2 * y - cy : y;
                    out.cubicTo(x1, y1, ox + a[0], oy + a[1], ox + a[2], oy + a[3]);
                    cx = ox + a[0];
                    cy = oy + a[1];
                    x = ox + a[2];
                    y = oy + a[3];
                    break;
                }
                case 'Q':
                case 'T': {
                    float qx, qy, ex, ey;
                    if (up == 'Q') {
                        qx = ox + a[0];
                        qy = oy + a[1];
                        ex = ox + a[2];
                        ey = oy + a[3];
                    } else {
                        qx = smoothQ ? 2 * x - cx : x;
                        qy = smoothQ ? 2 * y - cy : y;
                        ex = ox + a[0];
                        ey = oy + a[1];
                    }
                    out.cubicTo(x + 2f / 3 * (qx - x), y + 2f / 3 * (qy - y), ex + 2f / 3 * (qx - ex), ey + 2f / 3 * (qy - ey), ex, ey);
                    cx = qx;
                    cy = qy;
                    x = ex;
                    y = ey;
                    break;
                }
                case 'A': {
                    float ex = ox + a[5], ey = oy + a[6];
                    arc(out, x, y, a[0], a[1], a[2], a[3] != 0, a[4] != 0, ex, ey);
                    x = ex;
                    y = ey;
                    break;
                }
                default:
                    break;
            }
            last = cmd;
        }
    }

    /** An SVG arc from (x0, y0) to (x, y), as cubic curves a quarter turn or less each. */
    private static void arc(Sink out, float x0, float y0, float rx, float ry, float deg, boolean large, boolean sweep,
                            float x, float y) {
        if (x0 == x && y0 == y) return;
        if (rx == 0 || ry == 0) {
            out.lineTo(x, y);
            return;
        }
        double phi = Math.toRadians(deg), cos = Math.cos(phi), sin = Math.sin(phi);
        double dx = (x0 - x) / 2.0, dy = (y0 - y) / 2.0;
        double x1 = cos * dx + sin * dy, y1 = -sin * dx + cos * dy;
        double ra = Math.abs(rx), rb = Math.abs(ry);
        double lambda = x1 * x1 / (ra * ra) + y1 * y1 / (rb * rb);
        if (lambda > 1) {
            ra *= Math.sqrt(lambda);
            rb *= Math.sqrt(lambda);
        }
        double num = ra * ra * rb * rb - ra * ra * y1 * y1 - rb * rb * x1 * x1;
        double den = ra * ra * y1 * y1 + rb * rb * x1 * x1;
        double co = Math.sqrt(Math.max(0, num / den)) * (large == sweep ? -1 : 1);
        double cx1 = co * ra * y1 / rb, cy1 = -co * rb * x1 / ra;
        double ccx = cos * cx1 - sin * cy1 + (x0 + x) / 2.0, ccy = sin * cx1 + cos * cy1 + (y0 + y) / 2.0;
        double ux = (x1 - cx1) / ra, uy = (y1 - cy1) / rb, vx = (-x1 - cx1) / ra, vy = (-y1 - cy1) / rb;
        double start = Math.atan2(uy, ux);
        double turn = Math.atan2(ux * vy - uy * vx, ux * vx + uy * vy);
        if (!sweep && turn > 0) turn -= 2 * Math.PI;
        else if (sweep && turn < 0) turn += 2 * Math.PI;
        int parts = Math.max(1, (int) Math.ceil(Math.abs(turn) / (Math.PI / 2) - 1e-9));
        double step = turn / parts, k = 4.0 / 3.0 * Math.tan(step / 4);
        for (int i = 0; i < parts; i++) {
            double t0 = start + i * step, t1 = t0 + step;
            double ax = Math.cos(t0), ay = Math.sin(t0), bx = Math.cos(t1), by = Math.sin(t1);
            double[] u = {ax - k * ay, ay + k * ax, bx + k * by, by - k * bx, bx, by};
            float[] p = new float[6];
            for (int j = 0; j < 6; j += 2) {
                p[j] = (float) (ccx + cos * ra * u[j] - sin * rb * u[j + 1]);
                p[j + 1] = (float) (ccy + sin * ra * u[j] + cos * rb * u[j + 1]);
            }
            out.cubicTo(p[0], p[1], p[2], p[3], p[4], p[5]);
        }
    }
}
