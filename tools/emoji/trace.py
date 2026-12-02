"""Traces the user's emoji pack (art/emoji/emoji_sheet.png, 30 faces in six columns and five rows) into SVG paths,
one per face, in a common 220 x 220 frame round each face's ring (2.45): the bright line art (brighter than 95 of 255:
the whole line, its dimmer lower edge included, never the glow round it) traced with potrace (potracer), its holes
even-odd. The app's vector drawables (res/drawable/emo_*.xml) carry these paths in the widget's mood-icon white.

  python3 -I trace.py ../../art/emoji/emoji_sheet.png <outdir>
"""
import sys, os, json
import numpy as np
from PIL import Image
import potrace

NAMES = [['happy', 'laugh', 'wink', 'sleepy', 'scared', 'love'],
         ['embarrassed', 'smug', 'sick', 'heartbroken', 'relieved', 'kiss'],
         ['dizzy', 'determined', 'grateful', 'playful', 'angry', 'sad'],
         ['surprised', 'excited', 'bored', 'poker', 'approve', 'reject'],
         ['cry', 'thinking', 'confused', 'cool', 'listening', 'rich']]
COLS = [(100, 282), (352, 524), (576, 757), (808, 999), (1038, 1238), (1273, 1451)]
ROWS = [(38, 200), (238, 382), (424, 563), (610, 754), (798, 950)]
VIEW = 220  # the square viewport round each face's ring

def components(mask):
    """Labels of 8-connected components (a small flood fill)."""
    h, w = mask.shape
    lab = np.zeros((h, w), np.int32)
    n = 0
    for y in range(h):
        for x in range(w):
            if mask[y, x] and not lab[y, x]:
                n += 1
                st = [(y, x)]
                lab[y, x] = n
                while st:
                    cy, cx = st.pop()
                    for dy in (-1, 0, 1):
                        for dx in (-1, 0, 1):
                            yy, xx = cy + dy, cx + dx
                            if 0 <= yy < h and 0 <= xx < w and mask[yy, xx] and not lab[yy, xx]:
                                lab[yy, xx] = n
                                st.append((yy, xx))
    return lab, n

def main():
    sheet, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    a = np.asarray(Image.open(sheet).convert('RGB')).astype(float)
    L = a.mean(2)
    meta = {}
    for r, (y0, y1) in enumerate(ROWS):
        for c, (x0, x1) in enumerate(COLS):
            name = NAMES[r][c]
            cell = L[y0:y1, x0:x1] > 95
            lab, n = components(cell)
            # the ring: the component with the widest box
            best, bw = 0, 0
            for i in range(1, n + 1):
                ys, xs = np.nonzero(lab == i)
                w = xs.max() - xs.min()
                if w > bw: best, bw = i, w
            ys, xs = np.nonzero(lab == best)
            cx, cy = x0 + (xs.min() + xs.max()) / 2, y0 + (ys.min() + ys.max()) / 2
            bx0, by0 = int(round(cx - VIEW * 0.47)), int(round(cy - VIEW * 0.53))
            box = L[max(0, by0):by0 + VIEW, max(0, bx0):bx0 + VIEW] > 95
            # keep only the cell's own marks (not a neighbour's or a label's)
            keep = np.zeros_like(box)
            sy, sx = max(0, by0), max(0, bx0)
            for yy in range(box.shape[0]):
                for xx in range(box.shape[1]):
                    Y, X = sy + yy, sx + xx
                    keep[yy, xx] = box[yy, xx] and y0 <= Y < y1 and x0 <= X < x1
            bm = potrace.Bitmap(~keep)  # potracer traces the False pixels
            plist = bm.trace(turdsize=6, turnpolicy=potrace.POTRACE_TURNPOLICY_MINORITY, alphamax=1.0, opticurve=True, opttolerance=0.2)
            d = []
            offx, offy = sx - bx0, sy - by0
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
            path = ' '.join(d)
            svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d"><path fill="#F5F4FA" fill-rule="evenodd" d="%s"/></svg>'
                   % (VIEW, VIEW, path))
            open(os.path.join(out, name + '.svg'), 'w').write(svg)
            meta[name] = {'curves': len(plist), 'chars': len(path)}
    json.dump(meta, open(os.path.join(out, 'meta.json'), 'w'), indent=1)
    print(len(meta), 'traced')

main()
