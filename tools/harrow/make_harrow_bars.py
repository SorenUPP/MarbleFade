"""Draws Harrow's crystal bar, whole and corrupted, into assets/marblefadegolem/textures/gui/harrow/. Run from the project folder:
    python tools/harrow/make_harrow_bars.py

Each bar is <theme>_frame.png (140x19, hollow where the health shows) and <theme>_fill.png (224x5, two identical
halves so it can scroll).
"""
import math, random
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from bars import *
from convert_bbmodel import ASSETS, write_png

# Harrow's: a cluster of crystals held by an iron band
CRYSTAL_EMBLEM = [
    ".....o.....",
    "....owo....",
    "..o.owco...",
    ".owoowcvo..",
    ".owcowcvooo",
    ".owcowcvowo",
    "oowcvwcvwco",
    "oiiiiiiiiio",
    "oIiIiIiIiIo",
    ".owcvwcvvo.",
    "..ooovooo.."]
CRYSTAL = {"o": (10, 20, 36), "w": (244, 250, 255), "c": (138, 232, 250), "v": (78, 156, 220),
           "i": (62, 66, 82), "I": (126, 134, 154)}


def crystal_frame():
    """An iron setting with crystals of different heights breaking out above and below."""
    rng = random.Random("crystal")
    img = [[b"\0\0\0\0"] * FRAME_W for _ in range(FRAME_H)]

    def put(x, y, c):
        if 0 <= x < FRAME_W and 0 <= y < FRAME_H:
            img[y][x] = rgba(c)

    for x in range(BAR_X - 2, BAR_X + BAR_W + 2):
        for y in range(BAR_Y - 2, BAR_Y + BAR_H + 2):
            if BAR_X <= x < BAR_X + BAR_W and BAR_Y <= y < BAR_Y + BAR_H:
                continue
            ring = max(BAR_X - x, x - (BAR_X + BAR_W - 1), BAR_Y - y, y - (BAR_Y + BAR_H - 1))
            iron = CRYSTAL["I"] if (x // 3) % 2 else CRYSTAL["i"]  # links of a chain
            put(x, y, iron if ring == 1 else CRYSTAL["o"])

    x = BAR_X + 4
    while x < BAR_X + BAR_W - 6:
        up = rng.random() < 0.6
        base, step = (BAR_Y - 2, -1) if up else (BAR_Y + BAR_H + 1, 1)
        length = rng.randint(3, 4) if up else rng.randint(2, 4)
        tint = CRYSTAL["v"] if rng.random() < 0.4 else CRYSTAL["c"]
        for i in range(length):
            y = base + step * i
            if i == length - 1:
                put(x + 1, y, CRYSTAL["w"])  # the point
            else:
                put(x, y, mix(CRYSTAL["w"], tint, 0.3))
                put(x + 1, y, tint)
                put(x + 2, y, mix(tint, CRYSTAL["o"], 0.45))
        x += rng.randint(6, 11)

    for left in (1, FRAME_W - 12):
        for j, row in enumerate(CRYSTAL_EMBLEM):
            for i, key in enumerate(row):
                if key != ".":
                    put(left + i, BAR_Y - 3 + j, CRYSTAL[key])
    return img


def crystal_fill():
    """Slanted facets, each its own shade, with bright edges where they meet."""
    shades = [(106, 196, 236), (150, 232, 250), (84, 156, 222), (92, 170, 228), (176, 232, 250), (120, 214, 242)]
    img = []
    for y in range(BAR_H):
        row = []
        for x in range(BAR_W):
            slant = (x + y * 2) % BAR_W
            c = shades[slant // 7 % len(shades)]
            if slant % 7 == 0:
                c = (232, 248, 255)
            elif y == 0:
                c = mix(c, (255, 255, 255), 0.45)
            elif y == BAR_H - 1:
                c = mix(c, (16, 46, 90), 0.4)
            row.append(rgba(c))
        img.append(row + row)
    return img


def corrupted(img):
    """Harrow's crystal bar after his scream: the same shapes, blue turned to dark red."""
    def turn(p):
        r, g, b, a = p
        light = (r * 3 + g * 6 + b) / 10
        if b <= r + 20:  # iron and outline: blacker
            return bytes([int(r * 0.6), int(g * 0.4), int(b * 0.4), a])
        return bytes([min(255, int(light * 1.05)), int(light * 0.16), int(light * 0.22), a])

    return [[turn(p) for p in row] for row in img]


if __name__ == "__main__":
    (ASSETS / "textures/gui/harrow").mkdir(parents=True, exist_ok=True)
    write_png(ASSETS / "textures/gui/harrow/crystal_frame.png", crystal_frame())
    write_png(ASSETS / "textures/gui/harrow/crystal_fill.png", crystal_fill())
    write_png(ASSETS / "textures/gui/harrow/corrupt_frame.png", corrupted(crystal_frame()))
    write_png(ASSETS / "textures/gui/harrow/corrupt_fill.png", corrupted(crystal_fill()))
