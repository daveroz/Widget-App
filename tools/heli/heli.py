#!/usr/bin/env python3
"""
The helicopter (2.56): the user's model, "HELICOPTER" by pranav27 on Sketchfab (CC-BY-4.0,
https://sketchfab.com/3d-models/helicopter-c33f1be4708b422e8750d9b1db9894bf), cut from its 290,000 triangles to under
a thousand and packed for the app as assets/heli.bin.

    python3 tools/heli/heli.py <scene.gltf> <out heli.bin> [preview.png]

On screen the helicopter is some 20 dp long, so what is thinner than a few centimetres there is a line, not a surface:
  - the body (fuselage, tail boom, fins, doors, windows, the enclosed tail rotor, the mast and hub) is simplified
    piece by piece to triangles, each keeping its colour (the paint, the dark trim, the mid grey of the mast and hub,
    the glass);
  - the skids (curved tubes, 250,000 of the model's triangles) become their centre lines;
  - the main rotor becomes its five blades, each a line from root to tip with its chord, turned about the mast.
It is sized to a light twin (10.2 m long, the rotor 10.2 m across) and set with its nose to +z, up +y and its left +x.

heli.bin, little-endian:
    "HEL2"
    body:   int32 vertices, int16 x, y, z each (mm); int32 triangles, uint16 a, b, c and uint8 colour each
    lines:  int32 count; each uint8 colour, float width (m), int32 points, int16 x, y, z each (mm)
    rotor:  float hub x, y, z, float axis x, y, z, int32 blades; each float azimuth (rad), root, tip, chord, droop (m)
    lights: int32 count; each uint8 kind (0 red beacon, 1 white strobe, 2 red, 3 green), float x, y, z (m)
colours: 0 paint, 1 dark trim, 2 mid grey, 3 glass
"""
import json, struct, sys, os
import numpy as np
import fast_simplification

PAINT, DARK, MID, GLASS = 0, 1, 2, 3
# the model's materials to the app's colours
MAT = {"Material.004": PAINT, "Material": DARK, "Material.003": DARK, "Material.005": DARK, "Material.006": MID,
       "Material.002": MID, "Material.001": DARK, "material_0": GLASS}
# the door windows are the model's black, the app's glass
GLASS_NODES = ("Cube.009", "Cube.013")
# outlines a few millimetres wide (the frames round the windows and the windscreen, the doors' seams): dark shards at
# the size the app draws it, so left out
DROP = (("", DARK), ("Cube.003", DARK), ("Cube.014", DARK), ("Cube.015", DARK), ("DOOR 1", DARK), ("DOOR 2", DARK))
LENGTH = 10.2
BODY_KEEP = 800


def load(path):
    g = json.load(open(path))
    buf = open(os.path.join(os.path.dirname(path), g["buffers"][0]["uri"]), "rb").read()

    def acc(i):
        a = g["accessors"][i]
        v = g["bufferViews"][a["bufferView"]]
        dt = {5126: np.float32, 5125: np.uint32, 5123: np.uint16, 5121: np.uint8}[a["componentType"]]
        n = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[a["type"]]
        off = v.get("byteOffset", 0) + a.get("byteOffset", 0)
        stride = v.get("byteStride", 0)
        if stride and stride != np.dtype(dt).itemsize * n:
            raw = np.frombuffer(buf, np.uint8, a["count"] * stride, off).reshape(a["count"], stride)
            return raw[:, :np.dtype(dt).itemsize * n].copy().view(dt).reshape(a["count"], n)
        return np.frombuffer(buf, dt, a["count"] * n, off).reshape(a["count"], n)

    return g, acc


def local(n):
    if "matrix" in n:
        return np.array(n["matrix"], float).reshape(4, 4).T
    m = np.eye(4)
    if "scale" in n:
        m = np.diag(list(n["scale"]) + [1]) @ m
    if "rotation" in n:
        x, y, z, w = n["rotation"]
        r = np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                      [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                      [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])
        rm = np.eye(4); rm[:3, :3] = r
        m = rm @ m
    if "translation" in n:
        t = np.eye(4); t[:3, 3] = n["translation"]
        m = t @ m
    return m


def gather(path):
    """Every primitive of the model in world space: (group, node name, points, triangles, colour)."""
    g, acc = load(path)
    out, hubs = [], {}

    def walk(i, parent, group, owner):
        n = g["nodes"][i]
        m = parent @ local(n)
        name = n.get("name", "")
        if name.startswith("BLADE"):
            group = "rotor"
            hubs["rotor"] = m
        elif name.startswith("NurbsPath"):
            group = "skid"
        if any(name.startswith(k) for k in ("Cube", "DOOR", "BACK", "Cylinder", "Circle", "REAR", "FRONT", "BLADE", "NurbsPath")):
            owner = name
        if "mesh" in n:
            for pr in g["meshes"][n["mesh"]]["primitives"]:
                p = acc(pr["attributes"]["POSITION"]).astype(float)
                p = (np.c_[p, np.ones(len(p))] @ m.T)[:, :3]
                f = acc(pr["indices"]).reshape(-1, 3).astype(np.int64) if "indices" in pr else np.arange(len(p)).reshape(-1, 3)
                col = MAT[g["materials"][pr["material"]]["name"]]
                if col == DARK and any(owner.startswith(k) for k in GLASS_NODES):
                    col = GLASS
                if group == "body" and any(owner.startswith(k) and col == c and (k or not owner) for k, c in DROP):
                    continue
                if group == "body" and owner.startswith("BACK DOOR"):
                    if len(f) < 4:
                        continue
                    col = MID  # the lower rear panel: a grey trim, not a black hole
                out.append((group, owner, p, f, col))
        for ch in n.get("children", []):
            walk(ch, m, group, owner)

    for r in g["scenes"][g.get("scene", 0)]["nodes"]:
        walk(r, np.eye(4), "body", "")
    return out, hubs


def weld(p, f, eps=1e-4):
    q = np.round(p / eps).astype(np.int64)
    _, first, inv = np.unique(q, axis=0, return_index=True, return_inverse=True)
    f2 = inv.reshape(-1)[f]
    keep = (f2[:, 0] != f2[:, 1]) & (f2[:, 1] != f2[:, 2]) & (f2[:, 0] != f2[:, 2])
    return p[first], f2[keep]


def compact(p, f):
    used = np.unique(f)
    remap = np.full(len(p), -1); remap[used] = np.arange(len(used))
    return p[used], remap[f]


def cluster(p, f, cell):
    """Vertex clustering: every vertex in a cell merged to their mean, the triangles that collapse dropped."""
    key = np.floor(p / cell).astype(np.int64)
    _, inv = np.unique(key, axis=0, return_inverse=True)
    inv = inv.reshape(-1)
    cnt = np.bincount(inv)
    pts = np.stack([np.bincount(inv, p[:, k]) / cnt for k in range(3)], 1)
    f2 = inv[f]
    f2 = f2[(f2[:, 0] != f2[:, 1]) & (f2[:, 1] != f2[:, 2]) & (f2[:, 0] != f2[:, 2])]
    if len(f2):
        s = np.sort(f2, 1)
        _, u = np.unique(s, axis=0, return_index=True)
        f2 = f2[np.sort(u)]
    return compact(pts, f2) if len(f2) else (pts[:0], f2)


def simplify(p, f, want):
    """The quadric simplifier, or where it can't get near (thin, doubled or open shells) vertex clustering."""
    p, f = weld(p, f)
    if len(f) <= want:
        return compact(p, f)
    p2, f2 = fast_simplification.simplify(p, f.astype(np.int64), target_reduction=1 - want / len(f), agg=7)
    if len(f2) <= want * 1.5:
        return compact(p2, f2)
    ext = p.max(0) - p.min(0)
    lo, hi = 1e-3, float(max(ext))
    best = None
    for _ in range(24):
        mid = (lo * hi) ** 0.5
        q, g = cluster(p, f, mid)
        if len(g) > want:
            lo = mid
        else:
            hi = mid
            best = (q, g)
    return best if best is not None else cluster(p, f, hi)


def centreline(p, f, cell):
    """A tube's centre line: its vertices clustered along it, joined as the tube's triangles join them, and the
    longest path through that graph, smoothed and thinned."""
    p, f = weld(p, f)
    key = np.floor(p / cell).astype(np.int64)
    _, inv = np.unique(key, axis=0, return_inverse=True)
    inv = inv.reshape(-1)
    cnt = np.bincount(inv)
    pts = np.stack([np.bincount(inv, p[:, k]) / cnt for k in range(3)], 1)
    adj = {}
    for a, b in np.concatenate([inv[f[:, [0, 1]]], inv[f[:, [1, 2]]], inv[f[:, [2, 0]]]]):
        if a != b:
            adj.setdefault(a, set()).add(b)
            adj.setdefault(b, set()).add(a)
    lines = []
    seen = set()
    for start in adj:
        if start in seen:
            continue
        comp, stack = set([start]), [start]
        while stack:
            u = stack.pop()
            for v in adj[u]:
                if v not in comp:
                    comp.add(v); stack.append(v)
        seen |= comp

        def far(src):
            dist, prev, order = {src: 0.0}, {src: None}, [src]
            import heapq
            h = [(0.0, src)]
            while h:
                d, u = heapq.heappop(h)
                if d > dist[u]:
                    continue
                for v in adj[u]:
                    nd = d + float(np.linalg.norm(pts[u] - pts[v]))
                    if nd < dist.get(v, 1e18):
                        dist[v], prev[v] = nd, u
                        heapq.heappush(h, (nd, v))
            end = max(dist, key=dist.get)
            return end, prev
        a, _ = far(start)
        b, prev = far(a)
        path = []
        u = b
        while u is not None:
            path.append(pts[u]); u = prev[u]
        path = np.array(path)
        if len(path) >= 3:  # a little smoothing (the clusters zig-zag about the true line)
            sm = path.copy()
            sm[1:-1] = (path[:-2] + 2 * path[1:-1] + path[2:]) / 4
            path = sm
        lines.append(dp(path, cell * 0.25))
    return lines


def dp(pts, tol):
    """Douglas-Peucker: the fewest points within tol of the line."""
    if len(pts) < 3:
        return pts
    a, b = pts[0], pts[-1]
    ab = b - a
    L = np.linalg.norm(ab)
    if L < 1e-9:
        d = np.linalg.norm(pts - a, axis=1)
    else:
        d = np.linalg.norm(np.cross(pts - a, ab / L), axis=1)
    i = int(np.argmax(d))
    if d[i] <= tol:
        return np.array([a, b])
    return np.vstack([dp(pts[:i + 1], tol)[:-1], dp(pts[i:], tol)])


def components(p, f):
    import trimesh
    m = trimesh.Trimesh(p, f, process=False)
    return [f[c] for c in trimesh.graph.connected_components(m.face_adjacency, nodes=np.arange(len(f)), min_len=1)]


def build(src):
    prims, hubs = gather(src)
    body = [x for x in prims if x[0] == "body"]
    allb = np.vstack([p for _, _, p, _, _ in body])
    lo, hi = allb.min(0), allb.max(0)
    scale = LENGTH / (hi[2] - lo[2])
    centre = np.array([(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2])

    def T(p):
        return (p - centre) * scale

    # the body: each piece its share of the budget by its area (what shows), at least a few triangles
    def area(p, f):
        return float(np.linalg.norm(np.cross(p[f[:, 1]] - p[f[:, 0]], p[f[:, 2]] - p[f[:, 0]]), axis=1).sum() / 2)
    areas = [area(T(p), f) for _, _, p, f, _ in body]
    total = sum(areas)
    verts, tris, cols = [], [], []
    for (g, owner, p, f, col), a in zip(body, areas):
        want = max(6, int(round(BODY_KEEP * a / total)))
        q, h = simplify(T(p), f, want)
        if len(h) == 0:
            continue
        tris.append(h + sum(len(v) for v in verts)); verts.append(q); cols += [col] * len(h)
        print(f"  body {owner or 'fuselage':24s} col {col} {len(f):6d} -> {len(h):4d}")
    verts, tris = np.vstack(verts), np.vstack(tris)

    # the skids: their tubes' centre lines, as thick as the tubes
    lines = []
    for g, owner, p, f, col in prims:
        if g != "skid":
            continue
        q, qf = weld(T(p), f)
        for comp in components(q, qf):
            cp, cf = compact(q, comp)
            for line in centreline(cp, cf, 0.2):
                if np.linalg.norm(np.diff(line, axis=0), axis=1).sum() < 0.2:
                    continue
                # the tube's thickness: twice its vertices' median distance from the line
                seg_a, seg_b = line[:-1], line[1:]
                d = np.full(len(cp), 1e9)
                for a, b in zip(seg_a, seg_b):
                    ab = b - a
                    t = np.clip(((cp - a) @ ab) / max(1e-9, ab @ ab), 0, 1)
                    d = np.minimum(d, np.linalg.norm(cp - (a + t[:, None] * ab), axis=1))
                wid = float(2 * np.median(d))
                lines.append((DARK, wid, line))
                print(f"  skid {owner:24s} line {len(line)} points, {np.linalg.norm(np.diff(line, axis=0), axis=1).sum():.2f} m, {wid:.3f} m thick")

    # the main rotor: its blades from root to tip about the mast
    hub = T(hubs["rotor"][:3, 3])
    axis = np.array([0, 1.0, 0])
    rot = [x for x in prims if x[0] == "rotor"]
    rp = np.vstack([T(p) for _, _, p, _, _ in rot])
    rf, off = [], 0
    for _, _, p, f, _ in rot:
        rf.append(f + off); off += len(p)
    rf = np.vstack(rf)
    blades = []
    rel = rp - hub
    rad = np.hypot(rel[:, 0], rel[:, 2])
    az = np.arctan2(rel[:, 2], rel[:, 0])
    # the blades by azimuth (the yellow tips join theirs): five clusters of the outer points' azimuths
    outer = rad > rad.max() * 0.5
    angles = np.sort(az[outer])
    gaps = np.diff(np.r_[angles, angles[0] + 2 * np.pi])
    cuts = np.argsort(gaps)[-5:]
    starts = sorted((angles[(c + 1) % len(angles)]) for c in cuts)
    for i, s in enumerate(starts):
        e = starts[(i + 1) % 5] if i < 4 else starts[0] + 2 * np.pi
        da = (az - s) % (2 * np.pi)
        sel = (da < (e - s) % (2 * np.pi) if i < 4 else da < (e - s)) & (rad > 0.25)
        pa = rel[sel]
        ra = np.hypot(pa[:, 0], pa[:, 2])
        tip_i = int(np.argmax(ra))
        tip = pa[tip_i]
        azi = float(np.arctan2(tip[2], tip[0]))
        dirv = np.array([np.cos(azi), 0, np.sin(azi)])
        side = np.array([-dirv[2], 0, dirv[0]])
        along = pa @ dirv
        mid = (along > ra.max() * 0.4) & (along < ra.max() * 0.8)
        chord = float(np.ptp(pa[mid] @ side)) if mid.any() else 0.3
        root = float(max(0.3, along[along > 0].min()))
        blades.append([azi, root, float(ra.max()), chord, float(tip[1])])
    # the blades' tips as high above the hub as each other: the model's rotor is tilted a little on its mast, which
    # turning it would make wobble
    droop = float(np.mean([b[4] for b in blades]))
    for b in blades:
        b[4] = droop
    print("  rotor blades", [(round(np.degrees(a)), round(r0, 2), round(r1, 2), round(c, 2), round(d, 2)) for a, r0, r1, c, d in blades])

    # the lights: the red beacons on the roof behind the mast and under the belly, the white strobe atop the fin,
    # the red and green on the stabiliser's ends (red on the left, +x)
    bx = verts
    roof = bx[np.argmax(bx[:, 1] - 0.02 * np.abs(bx[:, 2] - (hub[2] - 1.2)))]
    lights = []
    top = bx[(bx[:, 2] < hub[2] - 1.0) & (bx[:, 2] > hub[2] - 2.6)]
    if len(top):  # on the middle line
        q = top[np.argmax(top[:, 1])] + [0, 0.05, 0]
        q[0] = 0
        lights.append((0, q))
    belly = bx[(np.abs(bx[:, 2] - hub[2]) < 0.8)]
    q = belly[np.argmin(belly[:, 1])] + [0, -0.03, 0]
    q[0] = 0
    lights.append((0, q))
    fin = bx[bx[:, 2] < bx[:, 2].min() + 1.0]
    lights.append((1, fin[np.argmax(fin[:, 1])] + [0, 0.05, 0]))
    stab = bx[(bx[:, 2] < hub[2] - 4.0) & (bx[:, 2] > bx[:, 2].min() + 0.6)]
    lights.append((2, stab[np.argmax(stab[:, 0])]))
    lights.append((3, stab[np.argmin(stab[:, 0])]))
    print("  lights", [(k, np.round(v, 2).tolist()) for k, v in lights])
    return verts, tris, np.array(cols), lines, (hub, axis, blades), lights


def write(dst, verts, tris, cols, lines, rotor, lights):
    with open(dst, "wb") as fo:
        fo.write(b"HEL2")
        q = np.round(verts * 1000).astype("<i2")
        fo.write(struct.pack("<i", len(q))); fo.write(q.tobytes())
        rec = np.zeros(len(tris), dtype=[("a", "<u2"), ("b", "<u2"), ("c", "<u2"), ("m", "u1")])
        rec["a"], rec["b"], rec["c"], rec["m"] = tris[:, 0], tris[:, 1], tris[:, 2], cols
        fo.write(struct.pack("<i", len(tris))); fo.write(rec.tobytes())
        fo.write(struct.pack("<i", len(lines)))
        for col, wid, pts in lines:
            fo.write(struct.pack("<Bfi", col, wid, len(pts)))
            fo.write(np.round(np.asarray(pts) * 1000).astype("<i2").tobytes())
        hub, axis, blades = rotor
        fo.write(struct.pack("<3f3fi", *hub, *axis, len(blades)))
        for b in blades:
            fo.write(struct.pack("<5f", *b))
        fo.write(struct.pack("<i", len(lights)))
        for k, v in lights:
            fo.write(struct.pack("<B3f", k, *v))


def read(path):
    b = open(path, "rb").read()
    assert b[:4] == b"HEL2"
    o = 4
    nv, = struct.unpack_from("<i", b, o); o += 4
    v = np.frombuffer(b, "<i2", nv * 3, o).reshape(-1, 3) / 1000.0; o += nv * 6
    nt, = struct.unpack_from("<i", b, o); o += 4
    rec = np.frombuffer(b, dtype=[("a", "<u2"), ("b", "<u2"), ("c", "<u2"), ("m", "u1")], count=nt, offset=o); o += nt * 7
    nl, = struct.unpack_from("<i", b, o); o += 4
    lines = []
    for _ in range(nl):
        col, wid, n = struct.unpack_from("<Bfi", b, o); o += 9
        pts = np.frombuffer(b, "<i2", n * 3, o).reshape(-1, 3) / 1000.0; o += n * 6
        lines.append((col, wid, pts))
    hx, hy, hz, ax, ay, az, nb = struct.unpack_from("<3f3fi", b, o); o += 28
    blades = []
    for _ in range(nb):
        blades.append(struct.unpack_from("<5f", b, o)); o += 20
    nlt, = struct.unpack_from("<i", b, o); o += 4
    lights = []
    for _ in range(nlt):
        k, x, y, z = struct.unpack_from("<B3f", b, o); o += 13
        lights.append((k, np.array([x, y, z])))
    assert o == len(b)
    return v, np.c_[rec["a"], rec["b"], rec["c"]].astype(int), rec["m"], lines, (np.array([hx, hy, hz]), np.array([ax, ay, az]), blades), lights


def rot(axis, a):
    axis = axis / np.linalg.norm(axis)
    x, y, z = axis
    c, s = np.cos(a), np.sin(a)
    return np.array([[c + x * x * (1 - c), x * y * (1 - c) - z * s, x * z * (1 - c) + y * s],
                     [y * x * (1 - c) + z * s, c + y * y * (1 - c), y * z * (1 - c) - x * s],
                     [z * x * (1 - c) - y * s, z * y * (1 - c) + x * s, c + z * z * (1 - c)]])


def preview(path, out):
    """The packed model as the app draws it (faces turned away left out, far to near), from several sides, large
    and at about its size on screen."""
    from PIL import Image, ImageDraw
    v, f, m, lines, (hub, axis, blades), lights = read(path)
    cols = {PAINT: (236, 236, 240), DARK: (44, 46, 58), MID: (120, 122, 132), GLASS: (52, 70, 100)}
    views = [(90, 0), (90, -10), (55, -12), (15, -8), (135, -15), (90, 15)]
    S = 360
    sheet = Image.new("RGB", (S * 3, S * 2 + 90), (200, 214, 236))
    for vi, (yaw, pitch) in enumerate(views):
        for big in (True, False):
            Z = 4 if big else 1
            W = S * Z if big else 90 * 4
            img = Image.new("RGB", (W, W), (200, 214, 236))
            d = ImageDraw.Draw(img)
            R = rot(np.array([1, 0, 0.0]), np.radians(pitch)) @ rot(np.array([0, 1, 0.0]), np.radians(yaw))
            light = np.array([-0.5, 0.75, 0.45]); light /= np.linalg.norm(light)
            sc = W / 13.0
            items = []
            w = v @ R.T
            for (a, b, c), mm in zip(f, m):
                A, B, C = w[a], w[b], w[c]
                n = np.cross(B - A, C - A)
                ln = np.linalg.norm(n)
                if ln < 1e-12:
                    continue
                n /= ln
                if n[2] <= 0:  # turned away from the viewer (+z towards it)
                    continue
                k = 0.55 + 0.45 * max(0.0, float(n @ light))
                # the glass lies on the fuselage: drawn after the paint under it (as the app does)
                bias = 0.3 if mm == GLASS else 0.0
                items.append(((A[2] + B[2] + C[2]) / 3 + bias, "t", [A, B, C], tuple(int(min(255, x * k)) for x in cols[int(mm)])))
            for col, wid, pts in lines:
                q = pts @ R.T
                for i in range(len(q) - 1):
                    items.append(((q[i][2] + q[i + 1][2]) / 2, "l", [q[i], q[i + 1]], cols[col], wid))
            ang = 0.4
            for azi, r0, r1, ch, dr in blades:
                a2 = azi + ang
                p0 = hub + np.array([np.cos(a2) * r0, 0, np.sin(a2) * r0])
                p1 = hub + np.array([np.cos(a2) * r1, dr - hub[1] + hub[1] * 0 + 0, np.sin(a2) * r1])
                p1[1] = hub[1] + dr
                q0, q1 = p0 @ R.T, p1 @ R.T
                items.append(((q0[2] + q1[2]) / 2, "l", [q0, q1], cols[DARK], ch * 0.5))
            items.sort(key=lambda t: t[0])
            for it in items:
                if it[1] == "t":
                    d.polygon([(W / 2 + x * sc, W / 2 - y * sc) for x, y, _ in it[2]], fill=it[3])
                else:
                    (x0, y0, _), (x1, y1, _) = it[2]
                    d.line([(W / 2 + x0 * sc, W / 2 - y0 * sc), (W / 2 + x1 * sc, W / 2 - y1 * sc)], fill=it[3],
                           width=max(1, int(round(it[4] * sc))))
            for k, p in lights:
                q = p @ R.T
                col = [(255, 40, 40), (255, 255, 255), (255, 60, 60), (40, 230, 90)][k]
                rr = max(2, W / 200)
                d.ellipse((W / 2 + q[0] * sc - rr, W / 2 - q[1] * sc - rr, W / 2 + q[0] * sc + rr, W / 2 - q[1] * sc + rr), fill=col)
            if big:
                sheet.paste(img.resize((S, S), Image.LANCZOS), ((vi % 3) * S, (vi // 3) * S))
            else:
                sheet.paste(img.resize((90, 90), Image.LANCZOS), (vi * 90, S * 2))
    sheet.save(out)
    print("preview", out)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    verts, tris, cols, lines, rotor, lights = build(src)
    write(dst, verts, tris, cols, lines, rotor, lights)
    print(f"wrote {dst}: {len(verts)} vertices, {len(tris)} triangles, {len(lines)} lines "
          f"({sum(len(l[2]) for l in lines)} points), {len(rotor[2])} blades, {len(lights)} lights, "
          f"{os.path.getsize(dst)} bytes")
    if len(sys.argv) > 3:
        preview(dst, sys.argv[3])


if __name__ == "__main__":
    main()
