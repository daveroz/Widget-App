"""Traces the robot eyes the app's face shows (2.48, after the user's two sheets of a desk robot's eye expressions:
not in the repository, being others' photos) into app/src/main/assets/eyes.bin: each expression's two eyes as their
outlines, measured to a fraction of a pixel, so the app draws them as they are (their sizes, slants, corners, the domes
and bowls) and morphs from one to the next point by point.

  python3 -I eyes.py <first sheet> <second sheet> [preview.png]

Each eye's light (its cyan against the black screen, (G + B) / 2 - R, softened a little) is traced at half its own brightest
(skimage's marching squares), its outline resampled to N points evenly round it, starting at its leftmost point and
going clockwise, and smoothed a little (the pixels' stair-steps). Positions are in units of the robot's head width, from its middle and the bottom of its screen, so the
two sheets' different sizes agree. File (little-endian): 'EYS1', count, N; then each expression: its name's length and
name, and its left and right eye's N points (x, y as int16, ten-thousandths).
"""
import os, struct, sys
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage
from skimage import measure

N = 64
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'app', 'src', 'main', 'assets', 'eyes.bin')

# each expression's robot head on the sheets (top, bottom, left, right of its dark screen, in pixels)
FIRST = [('neutral', (64, 282, 20, 270)), ('worried', (65, 283, 393, 644)), ('blinklow', (64, 282, 770, 1020)),
         ('sadup', (67, 307, 1144, 1421)), ('focused', (615, 832, 18, 270)), ('glee', (616, 833, 394, 644)),
         ('blinkhigh', (616, 834, 769, 1020)), ('suspicious', (1061, 1280, 18, 270)), ('annoyed', (1063, 1280, 394, 645)),
         ('frustrated', (1063, 1280, 769, 1019)), ('unimpressed', (1065, 1306, 1144, 1422)), ('squint', (1587, 1804, 18, 270)),
         ('angry', (1588, 1806, 394, 644)), ('scared', (1588, 1805, 769, 1019)), ('awe', (1590, 1831, 1144, 1421))]
SECOND = [('sleepy', (0, 452, 123, 657)), ('happy', (0, 454, 784, 1317)), ('skeptical', (723, 1185, 124, 657)),
          ('furious', (720, 1182, 784, 1315)), ('surprised', (1453, 1917, 123, 657)), ('saddown', (1454, 1916, 784, 1316))]


def resample(pts):
    """N points evenly round a closed outline, from its leftmost point, clockwise (on screen)."""
    x, y = pts[:, 0], pts[:, 1]
    if np.sum(x * np.roll(y, -1) - np.roll(x, -1) * y) < 0:  # make it clockwise on screen (y down)
        pts = pts[::-1]
    cy = pts[:, 1].mean()
    lm = pts[:, 0].min()
    cand = np.nonzero(pts[:, 0] < lm + 0.3)[0]
    start = cand[np.argmin(np.abs(pts[cand, 1] - cy))]
    pts = np.roll(pts, -start, axis=0)
    closed = np.vstack([pts, pts[:1]])
    seg = np.hypot(*np.diff(closed, axis=0).T)
    cum = np.concatenate([[0], np.cumsum(seg)])
    s = np.linspace(0, cum[-1], N, endpoint=False)
    return np.stack([np.interp(s, cum, closed[:, 0]), np.interp(s, cum, closed[:, 1])], 1)


def eyes(img, box, name=''):
    """The two eyes' outlines (left, right) in head units."""
    a = np.asarray(img).astype(float)
    y0, y1, x0, x1 = box
    sub = a[y0:y1, x0:x1]
    f = ndimage.gaussian_filter((sub[..., 1] + sub[..., 2]) / 2 - sub[..., 0], 0.9)
    level = 0.5 * np.median(f[f > 60])
    m = f > level
    cxh = (x1 - x0) / 2.0
    # two eyes that touch (or a blink's one line): parted down the middle of the head
    lab, n = ndimage.label(m)
    sizes = ndimage.sum(m, lab, range(1, n + 1))
    if (sizes > 15).sum() < 2:
        mid = int(round(cxh))
        win = m[:, mid - 12:mid + 12].sum(0)
        cut = mid if name.startswith('blink') else mid - 12 + int(np.argmin(win))  # a blink's line: in half
        f = f.copy()
        f[:, cut - 1:cut + 1] = 0
        m = f > level
        lab, n = ndimage.label(m)
        sizes = ndimage.sum(m, lab, range(1, n + 1))
    keep = [i + 1 for i in range(n) if sizes[i] > 15]
    out = []
    for i in keep:
        comp = ndimage.binary_dilation(lab == i, iterations=3)
        # traced at half its own light: a thin line, its light spread by the softening, would come out too thick at
        # half the big eyes' light
        own = 0.5 * np.percentile(f[lab == i], 95)
        cs = measure.find_contours(np.where(comp, f, 0), own)
        c = max(cs, key=len)
        pts = np.stack([c[:, 1], c[:, 0]], 1)  # x, y in pixels
        r = resample(pts)
        for _ in range(2):  # the pixels' stair-steps smoothed out (a 1-2-1 pass round it, twice)
            r = (np.roll(r, 1, 0) + 2 * r + np.roll(r, -1, 0)) / 4
        W = x1 - x0
        r = np.stack([(r[:, 0] - cxh) / W, (r[:, 1] - (y1 - y0)) / W], 1)
        out.append(r)
    out.sort(key=lambda r: r[:, 0].mean())
    assert len(out) == 2, len(out)
    return out


def main():
    shapes = {}
    for path, lst in ((sys.argv[1], FIRST), (sys.argv[2], SECOND)):
        img = Image.open(path).convert('RGB')
        for name, box in lst:
            shapes[name] = eyes(img, box, name)
    # neutral, after the user: the right eye the left one's mirror image (on the sheet it's a little taller, the robot
    # glancing), across the middle between them, at the same height
    l, r = shapes['neutral']
    axis = (l[:, 0].max() + r[:, 0].min()) / 2
    shapes['neutral'][1] = resample(np.stack([2 * axis - l[:, 0], l[:, 1]], 1))
    # surprised and awe, after the user: on the sheet each eye is about 30% bigger than a neutral one, too big for the
    # face; each now 8% wider than a neutral eye (its own shape, scaled about its middle), as far apart as the neutral
    # eyes, at the sheet's height
    nl, nr = shapes['neutral']
    nw, gap = np.ptp(nl[:, 0]), nr[:, 0].min() - nl[:, 0].max()
    for name in ('surprised', 'awe'):
        l, r = shapes[name]
        out = []
        for e, side in ((l, -1), (r, 1)):
            c = np.array([(e[:, 0].max() + e[:, 0].min()) / 2, (e[:, 1].max() + e[:, 1].min()) / 2])
            e = c + (e - c) * (1.08 * nw / np.ptp(e[:, 0]))
            # its inner edge half the neutral gap from the middle
            inner = e[:, 0].max() if side < 0 else e[:, 0].min()
            e[:, 0] += (axis + side * gap / 2) - inner
            out.append(e)
        shapes[name] = out
    for name in ('blinklow', 'blinkhigh'):
        # the blink's line is a pixel or two thick on the sheet, its glow in the photo traced with it: as thin as the
        # sheet's own line (its lit pixels, 1% of the head's width), its slant kept; and, after the user, one line
        # exactly as long as the open eyes are across (from the left eye's outer edge to the right one's), its two
        # halves overlapping a little in the middle so it reads as one
        left_edge, right_edge = shapes['neutral'][0][:, 0].min(), shapes['neutral'][1][:, 0].max()
        both = np.vstack(shapes[name])
        k = np.polyfit(both[:, 0], both[:, 1], 1)  # one slant for the whole line, so its halves meet without a step
        for e, outer_to in zip(shapes[name], (left_edge, right_edge)):
            dev = e[:, 1] - np.polyval(k, e[:, 0])
            dev *= 0.010 / np.ptp(dev)
            left = e[:, 0].mean() < 0
            outer, inner = (e[:, 0].min(), e[:, 0].max()) if left else (e[:, 0].max(), e[:, 0].min())
            inner_to = 0.008 if left else -0.008
            e[:, 0] = outer_to + (e[:, 0] - outer) * ((inner_to - outer_to) / (inner - outer))
            # a clean pill along the same slant (the traced line's ripples, a pixel's, gone): its edges 0.005 off the
            # middle, its ends round
            r = 0.005
            xe = np.clip(e[:, 0], e[:, 0].min() + r, e[:, 0].max() - r)
            e[:, 1] = np.polyval(k, e[:, 0]) + np.sign(dev) * np.sqrt(np.maximum(0.0, r * r - (e[:, 0] - xe) ** 2))
    # made from them: a wink (the happy left eye, the neutral right one); asleep (the low blink)
    shapes['wink'] = [shapes['happy'][0], shapes['neutral'][1]]
    shapes['asleep'] = shapes['blinklow']
    b = bytearray(b'EYS1')
    b += bytes([len(shapes), N])
    for name, (l, r) in shapes.items():
        nb = name.encode()
        b += bytes([len(nb)]) + nb
        for e in (l, r):
            b += np.round(e * 10000).astype('<i2').tobytes()
    open(OUT, 'wb').write(b)
    print(OUT, len(b), 'bytes,', len(shapes), 'expressions')
    if len(sys.argv) > 3:
        cols, s = 6, 200
        rows = (len(shapes) + cols - 1) // cols
        im = Image.new('RGB', (cols * s, rows * s), (12, 14, 20))
        d = ImageDraw.Draw(im)
        for k, (name, ee) in enumerate(shapes.items()):
            ox, oy = (k % cols) * s + s / 2, (k // cols) * s + s / 2
            for e in ee:
                d.polygon([(ox + x * 1.55 * s, oy + (y + 0.58) * 1.55 * s) for x, y in e], fill=(245, 244, 250))
            d.text((ox - s / 2 + 6, oy - s / 2 + 4), name, fill=(150, 150, 180))
        im.save(sys.argv[3])


if __name__ == '__main__':
    main()
