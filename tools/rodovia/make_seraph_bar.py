"""Draws Seraph's health bar: two spread wings. The health is the flight feathers hanging from an arched gold spine,
with larger feathers curling up at both ends and a gem in the middle. Run from the project folder:
    python tools/rodovia/make_seraph_bar.py

Writes seraph_frame.png (the wings with their feathers dark) and seraph_fill.png (only the lit feathers, to lay over
it as far as her health reaches), and the same pair for the fallen one as seraph_blood_*: red and dripping. Both are drawn at twice the size they show at. Needs only the standard library.
"""
import math
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

GUI = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem/textures/gui/rodovia"
SCALE = 2
# must match RodoviaBar.java
WIDTH, HEIGHT = 220, 38
BAR_X, BAR_WIDTH = 30, 160

OUTLINE = (58, 40, 14, 255)
GOLD = (236, 190, 74, 255)
GOLD_LIGHT = (255, 232, 150, 255)
GOLD_DARK = (160, 112, 34, 255)
LIT = ((255, 253, 240, 255), (255, 240, 186, 255), (248, 208, 98, 255))  # root to tip
DARK = ((60, 58, 72, 225), (48, 46, 60, 225), (38, 36, 50, 225))
GEM = ((255, 255, 236, 255), (255, 214, 70, 255), (198, 134, 30, 255))


def canvas():
    return [[(0, 0, 0, 0)] * (WIDTH * SCALE) for _ in range(HEIGHT * SCALE)]


def spine(x):
    """Height of the gold spine here: highest in the middle, dipping, then rising again at the ends."""
    t = abs(x - WIDTH / 2) / (BAR_WIDTH / 2)
    return 12.0 + 5.0 * math.sin(min(t, 1.0) * math.pi * 0.62) - 4.0 * max(0.0, t - 0.55)


def feather(image, root, tip, width, colours, edge=OUTLINE, quill=None):
    """A blade from root to tip, round at the root and drawn to a point, outlined, with a quill down it."""
    ax, ay = tip[0] - root[0], tip[1] - root[1]
    length = math.hypot(ax, ay)
    ux, uy = ax / length, ay / length
    for py in range(HEIGHT * SCALE):
        y = (py + 0.5) / SCALE
        for px in range(WIDTH * SCALE):
            x = (px + 0.5) / SCALE
            along = ((x - root[0]) * ux + (y - root[1]) * uy) / length
            if not 0.0 <= along <= 1.0:
                continue
            side = (x - root[0]) * -uy + (y - root[1]) * ux
            half = width / 2 * min(1.0, 0.55 + 1.8 * along) * (1.0 - along ** 3) ** 0.8
            if abs(side) > half:
                continue
            if half - abs(side) < 0.55 or along > 0.97:
                image[py][px] = edge
            elif quill and abs(side) < 0.3 and along < 0.72:
                image[py][px] = quill
            else:
                colour = colours[min(2, int(along * 3))]
                if side * (1 if ux >= 0 else -1) > half * 0.35:  # the lower vane sits in shade
                    colour = tuple(int(c * 0.86) for c in colour[:3]) + (colour[3],)
                image[py][px] = colour


def flight_feathers(image, colours, edge, quill):
    """Eleven a side, fanning outward from the middle, longer toward the wing tips."""
    for side in (-1, 1):
        for i in range(10, -1, -1):  # outermost first, so each lies under its inner neighbour
            x = WIDTH / 2 + side * (5 + i * 7.0)
            length = 12.0 + 5.0 * math.sin(i / 10 * math.pi * 0.8) - i * 0.15
            lean = math.radians(16 + i * 4.6)
            root = (x, spine(x))
            tip = (x + side * length * math.sin(lean), spine(x) + length * math.cos(lean))
            feather(image, root, tip, 8.4, colours, edge, quill)


def wing_tips(image):
    """The great feathers curling up and out at each end, and small ones along the spine."""
    for side in (-1, 1):
        x = WIDTH / 2 + side * 74
        root = (x, spine(x) + 1.0)
        for angle, length, width in ((8, 33, 6.0), (26, 32, 6.4), (44, 27, 6.0), (64, 20, 5.0)):
            turn = math.radians(angle)
            tip = (x + side * length * math.cos(turn), max(1.0, spine(x) - length * math.sin(turn) * 0.55))
            tip = (min(WIDTH - 1.0, max(1.0, tip[0])), tip[1])
            feather(image, root, tip, width, ((255, 250, 232, 255), (250, 226, 150, 255), GOLD), OUTLINE, GOLD_DARK)
        for i in range(8):  # coverts
            cx = WIDTH / 2 + side * (10 + i * 8.4)
            feather(image, (cx, spine(cx) - 1.5), (cx + side * 9.0, spine(cx + side * 8) - 4.5 - (i % 2)), 3.6,
                    (GOLD_LIGHT, GOLD, GOLD_DARK))


def rail(image):
    for py in range(HEIGHT * SCALE):
        for px in range(WIDTH * SCALE):
            x, y = (px + 0.5) / SCALE, (py + 0.5) / SCALE
            off = abs(x - WIDTH / 2)
            if off > 76:
                continue
            thick = 2.6 - 1.4 * off / 76
            gap = y - spine(x)
            if abs(gap) <= thick:
                image[py][px] = (OUTLINE if abs(gap) > thick - 0.55 else GOLD_LIGHT if gap < -0.2
                                 else GOLD if gap < 0.8 else GOLD_DARK)


def gem(image):
    cx, cy = WIDTH / 2, spine(WIDTH / 2) + 1.0
    for py in range(HEIGHT * SCALE):
        for px in range(WIDTH * SCALE):
            x, y = (px + 0.5) / SCALE - cx, (py + 0.5) / SCALE - cy
            reach = abs(x) / 6.0 + abs(y) / (9.0 if y > 0 else 7.0)  # a diamond, longer below
            if reach > 1.0:
                continue
            image[py][px] = (OUTLINE if reach > 0.86 else GOLD if reach > 0.62
                             else GEM[0] if x < 0 and y < 0 else GEM[1] if x + y < 1.2 else GEM[2])


def save(name, image):
    write_png(GUI / f"{name}.png", [[bytes(pixel) for pixel in row] for row in image])


def drips(image, over=None):
    """Runs of blood hanging from the feathers. With over, only where that picture is lit."""
    for i in range(23):
        x = 24.0 + i * 7.7 + (i * 5) % 4
        top = spine(x) + (1.0 if i % 3 == 0 else 8.0 + (i * 7) % 5)
        end = min(HEIGHT - 1.5, top + 4.0 + (i * 11) % 9)
        for py in range(HEIGHT * SCALE):
            y = (py + 0.5) / SCALE
            for px in range(WIDTH * SCALE):
                off = abs((px + 0.5) / SCALE - x)
                if math.hypot(off, y - end) <= 1.2 or (off <= 0.5 and top <= y <= end):
                    if over is None:
                        image[py][px] = (130, 8, 16, 255)
                    elif over[py][px][3]:
                        image[py][px] = (214, 24, 32, 255)


def draw(name, blood=False):
    frame = canvas()
    wing_tips(frame)
    flight_feathers(frame, DARK, OUTLINE, (88, 84, 100, 255))
    rail(frame)
    gem(frame)

    lit = canvas()
    flight_feathers(lit, LIT, OUTLINE, GOLD)
    cover = canvas()
    rail(cover)
    gem(cover)
    for y, row in enumerate(lit):
        for x, pixel in enumerate(row):
            if cover[y][x][3]:  # the spine and gem stay in front
                row[x] = (0, 0, 0, 0)

    GUI.mkdir(parents=True, exist_ok=True)
    if blood:
        drips(lit, lit)
        drips(frame)
    save(f"{name}_frame", frame)
    save(f"{name}_fill", lit)


def main():
    global OUTLINE, GOLD, GOLD_LIGHT, GOLD_DARK, LIT, DARK, GEM
    draw("seraph")
    OUTLINE = (24, 2, 4, 255)
    GOLD, GOLD_LIGHT, GOLD_DARK = (112, 14, 20, 255), (168, 30, 34, 255), (66, 6, 10, 255)
    LIT = ((255, 120, 112, 255), (200, 22, 30, 255), (112, 4, 12, 255))
    DARK = ((52, 36, 40, 225), (42, 26, 30, 225), (32, 18, 22, 225))
    GEM = ((255, 200, 190, 255), (220, 24, 30, 255), (96, 0, 8, 255))
    draw("seraph_blood", blood=True)
    print("seraph bars drawn")


if __name__ == "__main__":
    main()
