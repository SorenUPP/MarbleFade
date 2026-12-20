"""Draws Thuy Lei's health bar: a slim iron bar with a lean dark dragon coiled round it, passing behind it and in front.
The dragon is ornament only. Run from the project folder:
    python tools/thuylei/make_thuy_lei_bar.py

Writes dragon_back.png (the coils behind, and the empty trough over them), dragon_fill.png (the health) and
dragon_front.png (the rim, the coils in front, head and tail). They are drawn at twice the size they show at, each
pixel averaged from nine. Needs only the standard library.
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

GUI = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem/textures/gui/thuylei"
SCALE, SMOOTH = 2, 3
FINE = SCALE * SMOOTH
# must match ThuyLeiBar.java
WIDTH, HEIGHT = 214, 30
BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT = 30, 13, 164, 5

MIDDLE = BAR_Y + BAR_HEIGHT / 2
INK = (6, 4, 6)
HIDE = ((20, 15, 18), (32, 23, 27), (48, 34, 37), (70, 50, 49), (104, 74, 66))  # shaded to lit
BELLY = ((58, 36, 26), (86, 58, 36), (120, 86, 50))
BONE = ((88, 76, 66), (138, 124, 104), (184, 170, 144))
BLOOD = ((48, 8, 12), (82, 14, 18), (122, 24, 24))
BRONZE = ((78, 56, 30), (128, 96, 48), (176, 140, 76))
IRON = ((30, 26, 30), (62, 54, 56), (108, 92, 80))


def canvas():
    return [[None] * (WIDTH * FINE) for _ in range(HEIGHT * FINE)]


def span(low, high, limit):
    return range(max(0, int(low * FINE)), min(limit * FINE, int(high * FINE) + 2))


def rect(image, x0, y0, x1, y1, colour):
    for py in span(y0, y1, HEIGHT):
        for px in span(x0, x1, WIDTH):
            if x0 <= (px + 0.5) / FINE < x1 and y0 <= (py + 0.5) / FINE < y1:
                image[py][px] = colour


def shape(image, points, ramp, rim=0.4):
    """A filled outline, dark underneath and catching the light along its top."""
    xs, ys = [p[0] for p in points], [p[1] for p in points]
    top, tall = min(ys), max(1e-6, max(ys) - min(ys))
    edges = list(zip(points, points[1:] + points[:1]))
    for py in span(min(ys), max(ys), HEIGHT):
        y = (py + 0.5) / FINE
        for px in span(min(xs), max(xs), WIDTH):
            x = (px + 0.5) / FINE
            found, near = False, 1e9
            for (ax, ay), (bx, by) in edges:
                if (ay > y) != (by > y) and x < ax + (y - ay) / (by - ay) * (bx - ax):
                    found = not found
                dx, dy = bx - ax, by - ay
                t = max(0.0, min(1.0, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)))
                near = min(near, math.hypot(x - ax - t * dx, y - ay - t * dy))
            if found:
                level = min(len(ramp) - 1, int((1.0 - (y - top) / tall) * len(ramp)))
                image[py][px] = INK if near < rim else ramp[level]


def stroke(image, path, start, end, colour, rim=0.35):
    """A line through the path, thinning from start to end."""
    lengths = [math.dist(a, b) for a, b in zip(path, path[1:])]
    total, done, near = sum(lengths), 0.0, {}
    for (ax, ay), (bx, by), length in zip(path, path[1:], lengths):
        steps = int(length * FINE / 2) + 1
        for step in range(steps + 1):
            t = step / steps
            x, y = ax + (bx - ax) * t, ay + (by - ay) * t
            half = (start + (end - start) * (done + length * t) / total) / 2
            for py in span(y - half - rim, y + half + rim, HEIGHT):
                for px in span(x - half - rim, x + half + rim, WIDTH):
                    off = math.hypot((px + 0.5) / FINE - x, (py + 0.5) / FINE - y) - half
                    if off < near.get((px, py), 1e9):
                        near[(px, py)] = off
        done += length
    for (px, py), off in near.items():
        if off <= 0.0:
            image[py][px] = colour
        elif off <= rim:
            image[py][px] = INK


def curve(points, steps=10):
    """A smooth line through the points."""
    padded = [points[0], *points, points[-1]]
    out = []
    for a, b, c, d in zip(padded, padded[1:], padded[2:], padded[3:]):
        for i in range(steps):
            t = i / steps
            out.append(tuple(0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t
                                    + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t ** 3) for k in (0, 1)))
    return [*out, points[-1]]


COIL_START, COIL_END = 27.0, 197.0
TURN = 62.0  # how far along the bar one whole coil takes


def angle(x):
    return (x - COIL_START) / TURN * math.tau - 0.55


def height(x):
    return MIDDLE + 7.2 * math.sin(angle(x))


def girth(x):
    """Half the body's thickness."""
    return 3.0 - 1.9 * ((x - COIL_START) / (COIL_END - COIL_START)) ** 1.2


def coils(image, front):
    """The stretches of the body on one side of the bar: each pixel shaded as a round, scaled trunk."""
    found, along, last = {}, 0.0, (COIL_START, height(COIL_START))
    for i in range(int((COIL_END - COIL_START) * FINE) + 1):
        x = COIL_START + i / FINE
        y = height(x)
        along += math.dist(last, (x, y))
        dx, dy = x - last[0], y - last[1]
        size = math.hypot(dx, dy) or 1.0
        last = (x, y)
        if (math.cos(angle(x)) >= 0) != front:
            continue
        nx, ny = (-dy / size, dx / size) if i else (0.0, 1.0)  # points to the belly side
        half = girth(x)
        for py in span(y - half - 0.4, y + half + 0.4, HEIGHT):
            for px in span(x - half - 0.4, x + half + 0.4, WIDTH):
                ox, oy = (px + 0.5) / FINE - x, (py + 0.5) / FINE - y
                gap = math.hypot(ox, oy)
                if gap <= half + 0.4 and gap / half < found.get((px, py), (9.0,))[0]:
                    found[(px, py)] = (gap / half, along, (ox * nx + oy * ny) / half, oy / half)
    for (px, py), (out, s, across, up) in found.items():
        if out > 1.0:
            image[py][px] = INK
            continue
        light = max(0.0, min(1.0, 0.55 - 0.6 * up)) * (1.0 - 0.35 * out ** 3)
        if across > 0.45:  # belly plates
            colour = INK if s % 2.2 < 0.45 else BELLY[min(2, int(light * 3.4))]
        else:
            level = min(4, int(light * 5.6))
            chevron = (s + abs(across + 0.25) * 2.4) % 2.6
            colour = HIDE[max(0, level - 2)] if chevron < 0.6 else HIDE[min(4, level + (chevron > 2.0))]
            if -0.95 < across < -0.7:  # a thread of red down the back
                colour = BLOOD[min(2, int(light * 3))]
        image[py][px] = colour


def spines(image, front):
    """Small hooked blades along the outer side of each coil."""
    x = COIL_START + 5.0
    while x < COIL_END - 6.0:
        if (math.cos(angle(x)) >= 0) == front:
            y, half = height(x), girth(x)
            away = 1.0 if y > MIDDLE else -1.0
            base = y + away * (half - 0.5)
            shape(image, [(x - 1.5, base), (x + 2.8, base + away * (half * 0.8 + 0.8)), (x + 1.2, base)], BONE[:2], 0.25)
        x += 5.2


def claws(image):
    """Two forefeet gripping the bar."""
    for x, down in ((47.0, 1), (141.0, -1)):
        hip = (x, height(x))
        rim = BAR_Y - 1.0 if down < 0 else BAR_Y + BAR_HEIGHT + 1.0
        wrist = (x + 3.0, rim + down * 1.6)
        stroke(image, [hip, (x + 0.5, rim + down * 3.0), wrist], 2.6, 1.6, HIDE[2])
        for dx in (1.2, 3.2, 4.8):
            stroke(image, curve([wrist, (wrist[0] + dx, rim + down * 0.6), (wrist[0] + dx - 0.6, rim - down * 1.8)]),
                   0.95, 0.25, BONE[1], 0.25)


def tail(image):
    x, y = COIL_END - 0.5, height(COIL_END - 0.5)
    path = curve([(x, y), (x + 5.0, y - 2.0), (x + 9.0, MIDDLE - 3.0), (x + 11.0, MIDDLE - 7.0)])
    stroke(image, path, girth(x) * 2, 0.7, HIDE[2])
    tip = path[-1]
    shape(image, [(tip[0] - 1.0, tip[1] + 1.6), (tip[0] + 0.2, tip[1] - 2.0), (tip[0] + 5.0, tip[1] - 3.4),
                  (tip[0] + 2.0, tip[1] + 0.2)], BLOOD)
    for dx, dy in ((5.0, 0.5), (1.0, -5.0)):
        stroke(image, [tip, (tip[0] + dx, tip[1] + dy)], 0.9, 0.2, BONE[1], 0.25)


def head(image):
    """A long, lean profile facing left, its neck running into the first coil."""
    y = height(COIL_START)
    neck = (COIL_START + 0.5, y)
    # horns and the blades of the mane, swept far back
    stroke(image, curve([(21, y - 5), (29, y - 9.5), (38, y - 10), (46, y - 12.5)]), 2.3, 0.25, BONE[1])
    stroke(image, curve([(22, y - 5.6), (29, y - 9.8), (37, y - 10.4)]), 0.6, 0.2, BONE[2], 0.0)
    stroke(image, curve([(33, y - 10), (36, y - 12.4), (41, y - 13)]), 1.1, 0.2, BONE[0])
    stroke(image, curve([(23, y - 2.5), (31, y - 5.5), (38, y - 4.5)]), 1.5, 0.2, BONE[0])
    for tip, wide in (((40, y - 7), 3.4), ((42, y - 1), 3.8), ((38, y + 5), 3.0)):
        stroke(image, curve([(24, y - 0.5), (31, (y + tip[1]) / 2 - 1.0), tip]), wide, 0.2, BLOOD[1])
    stroke(image, [(22.0, y), neck], 7.0, 6.0, HIDE[2])
    # upper jaw and skull
    shape(image, [(2.0, y + 0.6), (2.6, y - 1.8), (5.5, y - 2.8), (7.5, y - 2.0), (13.0, y - 3.4), (17.0, y - 6.6),
                  (21.5, y - 6.2), (27.0, y - 3.4), (29.0, y + 0.4), (24.0, y + 1.6), (17.0, y + 0.8),
                  (10.0, y + 1.4), (5.0, y + 1.2), (3.0, y + 2.6)], HIDE)
    # lower jaw, parted
    shape(image, [(5.0, y + 4.6), (10.0, y + 3.8), (17.0, y + 3.0), (25.0, y + 1.6), (26.0, y + 4.0),
                  (20.0, y + 6.4), (12.0, y + 6.6), (7.0, y + 6.0)], HIDE[:3])
    stroke(image, curve([(8, y + 5.9), (15, y + 6.0), (22, y + 4.8)]), 0.9, 0.5, BELLY[1], 0.0)
    for x, long in ((4.0, 2.8), (7.0, 1.5), (9.8, 1.7), (12.6, 1.3), (15.4, 1.2)):  # needle teeth
        shape(image, [(x - 0.5, y + 1.1), (x + 0.9, y + 1.1), (x, y + 1.1 + long)], BONE[1:], 0.0)
    for x, long in ((6.4, 2.2), (11.2, 1.3), (14.0, 1.1)):
        top = y + 4.6 - (x - 5.0) * 0.12
        shape(image, [(x - 0.4, top), (x + 0.8, top), (x + 0.3, top - long)], BONE[1:], 0.0)
    # a heavy brow over a narrow ember of an eye
    shape(image, [(14.0, y - 2.6), (17.5, y - 5.4), (24.0, y - 4.6), (20.0, y - 3.8)], HIDE[2:], 0.3)
    shape(image, [(15.6, y - 2.4), (20.6, y - 3.7), (19.8, y - 2.2), (17.2, y - 1.7)], ((214, 92, 20), (255, 176, 60)),
          0.0)
    stroke(image, [(18.2, y - 3.4), (18.0, y - 2.0)], 0.55, 0.55, INK, 0.0)
    stroke(image, [(4.6, y - 1.0), (6.0, y - 1.4)], 0.8, 0.5, INK, 0.0)
    for x0, y0, x1, y1 in ((21, -0.8, 27, -2.4), (22, 0.6, 28, -0.4), (12, -1.8, 16, -0.6)):  # ridges of scale
        stroke(image, [(x0, y + y0), (x1, y + y1)], 0.55, 0.3, HIDE[4], 0.0)
    for x, dy in ((18, 6.3), (22, 5.4), (25, 3.8)):  # spines under the jaw
        shape(image, [(x - 1.0, y + dy - 0.6), (x + 3.6, y + dy + 2.4), (x + 1.4, y + dy - 0.9)], BONE[:2], 0.25)
    # long whiskers
    stroke(image, curve([(5, y - 2.2), (3.4, y - 6.4), (8, y - 9), (14, y - 8.6), (19, y - 11)]), 0.8, 0.2,
           BRONZE[2], 0.25)
    stroke(image, curve([(5.6, y + 1.0), (8, y + 9), (15, y + 11.4), (23, y + 9.6), (30, y + 11)]), 0.75, 0.2,
           BRONZE[1], 0.25)


def down(image):
    """To the size it is stored at: each pixel the average of those under it."""
    rows = []
    for y in range(HEIGHT * SCALE):
        row = []
        for x in range(WIDTH * SCALE):
            cover = [image[y * SMOOTH + j][x * SMOOTH + i] for j in range(SMOOTH) for i in range(SMOOTH)]
            solid = [c for c in cover if c is not None]
            if not solid:
                row.append(bytes(4))
                continue
            colour = [round(sum(c[k] for c in solid) / len(solid)) for k in range(3)]
            row.append(bytes((*colour, round(255 * len(solid) / len(cover)))))
        rows.append(row)
    return rows


def main():
    right, bottom = BAR_X + BAR_WIDTH, BAR_Y + BAR_HEIGHT

    back = canvas()
    coils(back, False)
    spines(back, False)
    for row in back:  # what is behind stands in shadow
        row[:] = [None if c is None else tuple(int(v * 0.62) for v in c) for c in row]
    rect(back, BAR_X - 1, BAR_Y - 1, right + 1, bottom + 1, INK)
    rect(back, BAR_X, BAR_Y, right, bottom, (22, 12, 14))

    fill = canvas()
    for i, colour in enumerate(((236, 104, 62), (196, 46, 34), (160, 24, 26), (122, 14, 22), (84, 8, 18))):
        rect(fill, BAR_X, BAR_Y + i, right, BAR_Y + i + 1, colour)
    for x in range(BAR_X + 3, right, 7):  # the faint edges of scales in it
        stroke(fill, [(x, BAR_Y + 0.5), (x - 2.0, MIDDLE), (x, bottom - 0.5)], 0.5, 0.5, (96, 10, 18), 0.0)

    front = canvas()
    # the iron rim, a lit upper edge and a dark lower one
    rect(front, BAR_X - 1, BAR_Y - 2, right + 1, BAR_Y - 1, IRON[2])
    rect(front, BAR_X - 1, BAR_Y - 1, right + 1, BAR_Y, IRON[0])
    rect(front, BAR_X - 1, bottom, right + 1, bottom + 1, IRON[1])
    rect(front, BAR_X - 1, bottom + 1, right + 1, bottom + 2, INK)
    shape(front, [(right, BAR_Y - 2), (right + 4, MIDDLE), (right, bottom + 2)], IRON, 0.3)
    coils(front, True)
    spines(front, True)
    claws(front)
    tail(front)
    head(front)

    GUI.mkdir(parents=True, exist_ok=True)
    for name, image in (("back", back), ("fill", fill), ("front", front)):
        write_png(GUI / f"dragon_{name}.png", down(image))
    print("dragon bar drawn")


if __name__ == "__main__":
    main()
