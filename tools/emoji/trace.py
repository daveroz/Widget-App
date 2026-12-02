"""Traces the user's emoji pack (art/emoji/emoji_sheet.png: 30 solid white faces on black, in six columns and five rows,
each named underneath) into SVG paths, one per face, in a common 220 x 220 frame round each face (2.45): the white
(brighter than half) traced with potrace (potracer), the eyes and other features its even-odd holes. A face keeps
what sits round it (a crown, a heart, a Z, sound waves, a thought bubble) but never the name under it. The app's
vector drawables (res/drawable/emo_*.xml) carry these paths in the widget's mood-icon white.

  python3 -I trace.py ../../art/emoji/emoji_sheet.png <outdir> [<drawable dir>]
"""
import sys, os, json
import numpy as np
from PIL import Image
from scipy import ndimage
import potrace

NAMES = [['happy', 'laugh', 'wink', 'sleepy', 'scared', 'love'],
         ['embarrassed', 'smug', 'sick', 'heartbroken', 'relieved', 'kiss'],
         ['dizzy', 'determined', 'grateful', 'playful', 'angry', 'sad'],
         ['surprised', 'excited', 'bored', 'poker', 'approve', 'reject'],
         ['cry', 'thinking', 'confused', 'cool', 'listening', 'rich']]
VIEW = 220  # the square frame round each face
ERODE = 22  # what's thinner than this (a crown's points, a thermometer) doesn't count when finding a face's middle

XML = '''<?xml version="1.0" encoding="utf-8"?>
<!-- %s, traced from the user's emoji pack (art/emoji, tools/emoji/trace.py) -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="48dp" android:height="48dp"
    android:viewportWidth="%d" android:viewportHeight="%d">
    <path android:fillColor="#FFF5F4FA" android:fillType="evenOdd"
        android:pathData="%s" />
</vector>
'''


def faces(white):
    """Each face's body (the big white shapes) as (top, bottom, left, right, label), in rows top to bottom, each left
    to right."""
    lab, n = ndimage.label(white, structure=np.ones((3, 3)))
    big = []
    for i, s in enumerate(ndimage.find_objects(lab), 1):
        h, w = s[0].stop - s[0].start, s[1].stop - s[1].start
        if h > 80 and w > 80: big.append((s[0].start, s[0].stop, s[1].start, s[1].stop, i))
    big.sort()
    rows, cur = [], []
    for b in big:  # rows: bodies whose tops are within 60 px
        if cur and b[0] - cur[0][0] > 60:
            rows.append(sorted(cur, key=lambda q: q[2]))
            cur = []
        cur.append(b)
    rows.append(sorted(cur, key=lambda q: q[2]))
    return lab, rows


def path_of(keep, offx, offy):
    bm = potrace.Bitmap(~keep)  # potracer traces the False pixels
    plist = bm.trace(turdsize=6, turnpolicy=potrace.POTRACE_TURNPOLICY_MINORITY, alphamax=1.0, opticurve=True,
                     opttolerance=0.2)
    d = []
    for curve in plist:
        sp = curve.start_point
        d.append('M%.1f,%.1f' % (sp.x + offx, sp.y + offy))
        for seg in curve.segments:
            if seg.is_corner:
                d.append('L%.1f,%.1f L%.1f,%.1f' % (seg.c.x + offx, seg.c.y + offy, seg.end_point.x + offx, seg.end_point.y + offy))
            else:
                d.append('C%.1f,%.1f %.1f,%.1f %.1f,%.1f' % (seg.c1.x + offx, seg.c1.y + offy, seg.c2.x + offx, seg.c2.y + offy,
                                                          seg.end_point.x + offx, seg.end_point.y + offy))
        d.append('Z')
    return ' '.join(d), len(plist)


def main():
    sheet, out = sys.argv[1], sys.argv[2]
    res = sys.argv[3] if len(sys.argv) > 3 else None
    os.makedirs(out, exist_ok=True)
    white = np.asarray(Image.open(sheet).convert('L')) > 128
    H, W = white.shape
    lab, rows = faces(white)
    assert [len(r) for r in rows] == [6] * 5, [len(r) for r in rows]
    meta = {}
    bodies = {q[4] for row in rows for q in row}
    for r, row in enumerate(rows):
        for c, (t, b, l, rt, idx) in enumerate(row):
            name = NAMES[r][c]
            body = lab[t:b, l:rt] == idx
            # its middle: the body with its eyes and tears filled in, less what's thin (a crown's points, a thermometer)
            whole = ndimage.binary_fill_holes(ndimage.binary_closing(np.pad(body, 12), iterations=10))[12:-12, 12:-12]
            core = ndimage.binary_erosion(whole, iterations=ERODE)
            ys, xs = np.nonzero(core)
            cx, cy = l + (xs.min() + xs.max()) / 2, t + (ys.min() + ys.max()) / 2
            top, bottom = t + ys.min() - ERODE, t + ys.max() + ERODE  # the body's head and foot (its name is below)
            # the column: halfway to the faces on either side
            left = (row[c - 1][3] + l) / 2 if c else 0
            right = (rt + row[c + 1][2]) / 2 if c < 5 else W
            bx0, by0 = int(round(cx - VIEW * 0.47)), int(round(cy - VIEW * 0.53))
            keep = np.zeros((VIEW, VIEW), bool)
            for i, s in enumerate(ndimage.find_objects(lab), 1):
                if s is None or (i in bodies and i != idx): continue  # never another face
                # the face's own marks: starting above its foot, ending at most a little over its head, in its column
                # (never its name underneath, nor the name of the face above)
                if s[0].start >= bottom - 4 or s[0].stop < top - 30 or s[1].start >= right or s[1].stop <= left: continue
                if s[0].stop <= by0 or s[0].start >= by0 + VIEW or s[1].stop <= bx0 or s[1].start >= bx0 + VIEW: continue
                y0, y1 = max(s[0].start, by0), min(s[0].stop, by0 + VIEW)
                x0, x1 = max(s[1].start, bx0), min(s[1].stop, bx0 + VIEW)
                keep[y0 - by0:y1 - by0, x0 - bx0:x1 - bx0] |= lab[y0:y1, x0:x1] == i
            path, n = path_of(keep, 0, 0)
            svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d"><path fill="#F5F4FA" fill-rule="evenodd" d="%s"/></svg>'
                   % (VIEW, VIEW, path))
            open(os.path.join(out, name + '.svg'), 'w').write(svg)
            if res: open(os.path.join(res, 'emo_' + name + '.xml'), 'w').write(XML % (name, VIEW, VIEW, path))
            meta[name] = {'curves': n, 'chars': len(path)}
    json.dump(meta, open(os.path.join(out, 'meta.json'), 'w'), indent=1)
    print(len(meta), 'traced')


main()
