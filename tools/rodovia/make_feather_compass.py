"""Builds the Feather Compass: a gold ring borne on two layered wings, with a feather for its needle.

Run from the project folder:
    python tools/rodovia/make_feather_compass.py

Writes the 32 models of the needle, with the overrides that pick between them.
"""
import math
import sys
from pathlib import Path

sys.path.append(str(Path(__file__).resolve().parents[1] / "shared"))
from compass import FRAMES, Canvas, write_compass

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem"
CX, CY = 20.0, 22.0

OUTLINE = (38, 30, 40)
FACE, FACE_LINE = (44, 40, 58), (80, 70, 100)
GOLD, GOLD_LIGHT, GOLD_DARK = (214, 170, 70), (255, 226, 130), (150, 108, 40)
WHITE, PALE, SHADE = (244, 245, 250), (216, 220, 233), (174, 178, 200)
VIOLET, VIOLET_LIGHT = (128, 104, 168), (190, 164, 232)


def frame(index):
    canvas = Canvas()
    # Two rows of feathers a side: long flight feathers behind, short thick ones over their roots
    for side in (-1, 1):
        flight = (((8, -4), (19, -19), 2.8), ((9, -2), (20, -13), 2.8), ((10, 1), (20, -6), 2.7),
                  ((10, 3), (19.5, 1), 2.6), ((9, 5), (17.5, 7), 2.3), ((8, 8), (14, 12.5), 2.0))
        for n, (start, end, width) in enumerate(flight):
            canvas.blade((CX + side * start[0], CY + start[1]), (CX + side * end[0], CY + end[1]), width,
                         WHITE if n % 2 == 0 else PALE, SHADE, 0.7 + 0.12 * n, tip=GOLD_LIGHT, leaf=True)
        cover = (((9, -3), (15, -11), 2.2), ((10, 0), (16, -5), 2.2), ((10, 3), (15.5, 2), 2.0))
        for start, end, width in cover:
            canvas.blade((CX + side * start[0], CY + start[1]), (CX + side * end[0], CY + end[1]), width,
                         WHITE, GOLD, 1.8, leaf=True)
    canvas.outline(OUTLINE)

    def ring(dx, dy, d):
        angle = math.degrees(math.atan2(dy, dx)) % 360
        if d > 13.2:
            return OUTLINE, 1.6
        if d > 10.8:  # the great bezel, lit from above
            return (GOLD_LIGHT if dy < -6 else GOLD_DARK if dy > 6 else GOLD), 2.2
        if d > 9.8:
            return GOLD_DARK, 1.5
        if d > 8.8:  # an ivory band inside it
            return (WHITE if dy < -3 else SHADE if dy > 4 else PALE), 1.7
        # The dial: ticks about its edge and a star of eight points
        if d > 7.3 and min(angle % 22.5, 22.5 - angle % 22.5) < 4.5:
            return (GOLD if angle % 45 < 5 or angle % 45 > 40 else FACE_LINE), 0.8
        point = abs((angle + 22.5) % 45 - 22.5)
        if d < 7.0 * max(0.0, 1 - point / (16 if (angle + 22.5) % 90 < 45 else 24)) + 1.5:
            return FACE_LINE, 0.7
        return FACE, 0.55

    canvas.disc(CX, CY, 14.2, ring)
    for turn in range(4):  # violet stones at the quarters of the bezel
        a = turn * math.pi / 2
        x, y = round(CX + 11.9 * math.cos(a)) - 1, round(CY + 11.9 * math.sin(a)) - 1
        for i in range(2):
            for j in range(2):
                canvas.put(x + i, y + j, VIOLET_LIGHT if i == j == 0 else VIOLET, 2.8, True)
    # The halo floating above, with rays
    for y in range(9):
        for x in range(40):
            halo = math.hypot((x + 0.5 - CX) / 7.5, (y + 0.5 - 4.5) / 3.0)
            if 0.68 <= halo <= 1.12:
                canvas.put(x, y, GOLD_LIGHT if y < 4 else GOLD, 0.8 if y > 4 else 0.5, True)
    for x, y in ((19, 0), (20, 0), (11, 2), (28, 2)):
        canvas.put(x, y, GOLD_LIGHT, 0.6, True)
    # A tassel: a clasp, a stone and three small feathers under the ring
    for end, width in (((CX - 4.5, 39.5), 1.3), ((CX + 4.5, 39.5), 1.3), ((CX, 40.0), 1.6)):
        canvas.blade((CX, 35.0), end, width, WHITE, SHADE, 0.9, tip=VIOLET_LIGHT, leaf=True)
    canvas.disc(CX, 36.0, 2.0, lambda dx, dy, d: (GOLD_DARK, 1.8) if d > 1.2 else (VIOLET_LIGHT, 2.5, True))
    # The needle: frame 16 points up, and later frames turn clockwise
    a = (index - FRAMES // 2) * 2 * math.pi / FRAMES
    ux, uy = math.sin(a), -math.cos(a)
    canvas.blade((CX, CY), (CX - ux * 6.5, CY - uy * 6.5), 1.4, VIOLET, VIOLET_LIGHT, 1.6, leaf=True)
    canvas.blade((CX - ux, CY - uy), (CX + ux * 10.5, CY + uy * 10.5), 2.9, WHITE, SHADE, 2.0,
                 tip=GOLD_LIGHT, leaf=True)
    canvas.disc(CX, CY, 2.0, lambda dx, dy, d: (GOLD_DARK, 2.2) if d > 1.2 else (GOLD_LIGHT, 2.8, True))
    return canvas


def main():
    write_compass(ASSETS, "feather_compass", frame)


if __name__ == "__main__":
    main()
