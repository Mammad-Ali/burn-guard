# draws the launcher icon: a phone slab with a hot top bar and a resting bottom bar
# writes the android vector and an svg to look at
import math
import sys

YAW, PITCH, ROLL = 0.62, -0.42, 0.0
W, H, T, SCALE = 0.5, 0.94, 0.1, 31.5
CX, CY = 54, 54


def at(x, y, z):
    x1 = x * math.cos(YAW) + z * math.sin(YAW)
    z1 = -x * math.sin(YAW) + z * math.cos(YAW)
    y1 = y * math.cos(PITCH) - z1 * math.sin(PITCH)
    z2 = y * math.sin(PITCH) + z1 * math.cos(PITCH)
    k = 5 / (5 - z2)
    return CX + x1 * k * SCALE, CY + y1 * k * SCALE


def outline(w, h, r, n=8):
    pts = []
    for cx, cy, start in ((w - r, -h + r, -90), (w - r, h - r, 0), (-w + r, h - r, 90), (-w + r, -h + r, 180)):
        for i in range(n + 1):
            a = math.radians(start + 90 * i / n)
            pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def path(pts):
    return "M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + "Z"


def cut(pts, lo, hi):
    # the part of an outline between two heights
    out = []
    for i, a in enumerate(pts):
        b = pts[(i + 1) % len(pts)]
        if lo <= a[1] <= hi:
            out.append(a)
        for edge in sorted((lo, hi), key=lambda e: abs(e - a[1])):
            if (a[1] - edge) * (b[1] - edge) < 0:
                t = (edge - a[1]) / (b[1] - a[1])
                out.append((a[0] + t * (b[0] - a[0]), edge))
    return out


def grey(v):
    c = round(max(0, min(255, v)))
    return f"#{c:02X}{c:02X}{c:02X}"


shapes = []  # (path, fill) where fill is a color or (kind, coords, stops)
shapes.append((f"M{CX-50},{CY-50}h100v100h-100Z", ("radial", (47, 31, 40), [(0, "#66FFC61A"), (0.45, "#1FFFC61A"), (1, "#00FFC61A")])))

body = outline(W, H, 0.15)
for i, a in enumerate(body):
    b = body[(i + 1) % len(body)]
    q = [at(*a, T), at(*b, T), at(*b, -T), at(*a, -T)]
    cross = (q[1][0] - q[0][0]) * (q[2][1] - q[0][1]) - (q[1][1] - q[0][1]) * (q[2][0] - q[0][0])
    if cross > 0:
        continue
    d = math.hypot(b[0] - a[0], b[1] - a[1]) or 1
    nx, ny = (b[1] - a[1]) / d, -(b[0] - a[0]) / d
    lit = max(0, -0.6 * nx - 0.95 * ny)
    shapes.append((path(q), grey(52 + 200 * lit)))

tl, br = at(-W, -H, T), at(W, H, T)
shapes.append((path([at(x, y, T) for x, y in body]), ("linear", (*tl, *br), [(0, "#FFFFFFFF"), (0.35, "#FF6B6B6B"), (1, "#FF2A2A2A")])))
shapes.append((path([at(x, y, T) for x, y in outline(W - 0.018, H - 0.018, 0.137)]), "#FF0A0A0A"))

glass = outline(W - 0.05, H - 0.05, 0.11)
shapes.append((path([at(x, y, T) for x, y in glass]), ("linear", (*tl, *br), [(0, "#FF2E2E2E"), (1, "#FF080808")])))
a, b = at(-W, -0.8, T), at(W, -0.8, T)
spill = [(x, y) for x, y in cut(glass, -0.66, 0.1)]
shapes.append((path([at(x, y, T) for x, y in spill]), ("linear", (*at(0, -0.66, T), *at(0, -0.16, T)), [(0, "#73FFC61A"), (1, "#00FFC61A")])))
shapes.append((path([at(x, y, T) for x, y in cut(glass, -2, -0.64)]), ("linear", (*a, *b), [(0, "#FFFFF0BF"), (0.4, "#FFFFC61A"), (1, "#FFF0A800")])))
shapes.append((path([at(x, y, T) for x, y in cut(glass, 0.64, 2)]), "#FF4A3A0C"))


def svg():
    defs, out = [], []
    for i, (d, fill) in enumerate(shapes):
        if isinstance(fill, str):
            c = fill if len(fill) == 7 else "#" + fill[3:]
            out.append(f'<path d="{d}" fill="{c}" stroke="{c}" stroke-width="0.15"/>')
            continue
        kind, at_, stops = fill
        s = "".join(f'<stop offset="{o}" stop-color="#{c[3:]}" stop-opacity="{int(c[1:3], 16) / 255:.3f}"/>' for o, c in stops)
        if kind == "linear":
            x1, y1, x2, y2 = at_
            defs.append(f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">{s}</linearGradient>')
        else:
            x, y, r = at_
            defs.append(f'<radialGradient id="g{i}" gradientUnits="userSpaceOnUse" cx="{x}" cy="{y}" r="{r}">{s}</radialGradient>')
        out.append(f'<path d="{d}" fill="url(#g{i})"/>')
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="648" height="648" viewBox="0 0 108 108"><defs>{"".join(defs)}</defs><rect width="108" height="108" fill="#000"/>{"".join(out)}</svg>'


def vector():
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    xmlns:aapt="http://schemas.android.com/aapt"',
           '    android:width="108dp"', '    android:height="108dp"',
           '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    for d, fill in shapes:
        if isinstance(fill, str):
            out.append(f'    <path android:fillColor="{fill}" android:pathData="{d}" android:strokeColor="{fill}" android:strokeWidth="0.15" />')
            continue
        kind, at_, stops = fill
        if kind == "linear":
            where = 'android:startX="%.2f" android:startY="%.2f" android:endX="%.2f" android:endY="%.2f"' % at_
        else:
            where = 'android:centerX="%.2f" android:centerY="%.2f" android:gradientRadius="%.2f"' % at_
        out.append(f'    <path android:pathData="{d}">')
        out.append('        <aapt:attr name="android:fillColor">')
        out.append(f'            <gradient android:type="{kind}" {where}>')
        out += [f'                <item android:offset="{o}" android:color="{c}" />' for o, c in stops]
        out += ['            </gradient>', '        </aapt:attr>', '    </path>']
    return "\n".join(out + ["</vector>", ""])


open("app/src/main/res/drawable/ic_phone.xml", "w").write(vector())
if len(sys.argv) > 1:
    open(sys.argv[1], "w").write(svg())
