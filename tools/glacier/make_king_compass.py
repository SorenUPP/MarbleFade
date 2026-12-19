"""Builds the Compass of Kings: a crowned ring, frozen on one side and burning on the other, with a needle of ice.

Run from the project folder:
    python tools/glacier/make_king_compass.py
"""
import math
import sys
from pathlib import Path

sys.path.append(str(Path(__file__).resolve().parents[1] / "shared"))
from compass import FRAMES, Canvas, write_compass

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem"
CX, CY = 20.0, 23.0

OUTLINE = (24, 20, 32)
ICE_LIGHT, ICE, ICE_DARK, ICE_FACE, ICE_LINE = (226, 246, 255), (128, 200, 244), (60, 120, 190), (24, 36, 62), (44, 70, 108)
FIRE_LIGHT, FIRE, FIRE_DARK, FIRE_FACE, FIRE_LINE = (255, 218, 110), (240, 120, 30), (148, 36, 22), (52, 24, 28), (100, 42, 34)
GOLD_LIGHT, GOLD, GOLD_DARK = (255, 228, 132), (218, 172, 68), (148, 104, 36)


def frame(index):
    canvas = Canvas()
    # Ice bursting from the left, flame from the right: long spikes with short ones between
    ice = (((-10, -7), (-19.5, -15), 3.0), ((-12, -2), (-19.5, -5), 2.4), ((-12, 2), (-20, 3), 3.0),
           ((-10, 7), (-18, 13), 2.6), ((-7, 10), (-10.5, 16.5), 1.8))
    for n, (start, end, width) in enumerate(ice):
        canvas.blade((CX + start[0], CY + start[1]), (CX + end[0], CY + end[1]), width, ICE, ICE_LIGHT,
                     1.5 - 0.2 * (n % 2), tip=ICE_LIGHT, glow=True)
    fire = (((10, -7), (16, -18), 3.0), ((12, -3), (19.5, -9), 2.8), ((12, 2), (20, -1), 2.4),
            ((10, 7), (18.5, 7), 2.6), ((7, 10), (12, 16), 2.0))
    for n, (start, end, width) in enumerate(fire):
        canvas.blade((CX + start[0], CY + start[1]), (CX + end[0], CY + end[1]), width, FIRE, FIRE_LIGHT,
                     1.5 - 0.2 * (n % 2), tip=FIRE_DARK, glow=True)
    canvas.outline(OUTLINE)

    def ring(dx, dy, d):
        cold = dx < 0
        light, mid, dark = (ICE_LIGHT, ICE, ICE_DARK) if cold else (FIRE_LIGHT, FIRE, FIRE_DARK)
        face, line = (ICE_FACE, ICE_LINE) if cold else (FIRE_FACE, FIRE_LINE)
        angle = math.degrees(math.atan2(dy, dx)) % 360
        if d > 13.2:
            return OUTLINE, 1.6
        if d > 10.8:  # the great bezel, lit from above
            return (light if dy < -6 else dark if dy > 6 else mid), 2.2
        if d > 9.8:
            return OUTLINE, 1.5
        if d > 8.8:  # a gold band inside it
            return (GOLD_LIGHT if dy < -3 else GOLD_DARK if dy > 4 else GOLD), 1.7
        # The dial, sunk well below the rim: ticks about its edge and a star of eight points
        if d > 7.3 and min(angle % 22.5, 22.5 - angle % 22.5) < 4.5:
            return (GOLD if angle % 45 < 5 or angle % 45 > 40 else line), 0.8
        point = abs((angle + 22.5) % 45 - 22.5)
        if d < 7.0 * max(0.0, 1 - point / (16 if (angle + 22.5) % 90 < 45 else 24)) + 1.5:
            return line, 0.7
        return face, 0.55

    canvas.disc(CX, CY, 14.2, ring)
    # Rivets about the bezel
    for turn in range(8):
        a = (turn + 0.5) * math.pi / 4
        x, y = int(CX + 12.0 * math.cos(a)), int(CY + 12.0 * math.sin(a))
        canvas.put(x, y, GOLD_LIGHT, 2.6)
    # The crown over it: five points and a jewel of each twin
    for x in range(12, 28):
        for y in range(8, 12):
            canvas.put(x, y, GOLD_LIGHT if y == 8 else GOLD_DARK if y == 11 else GOLD, 2.5 if y in (8, 11) else 2.3)
    for left, top, wide in ((12, 3, 2), (16, 5, 2), (19, 1, 2), (22, 5, 2), (26, 3, 2)):
        for y in range(top, 8):
            for x in range(left, left + wide):
                canvas.put(x, y, GOLD_LIGHT if y == top else GOLD, 1.6 if y > top + 1 else 1.2)
        canvas.put(left, top - 1, ICE_LIGHT if left < 19 else FIRE_LIGHT if left > 19 else GOLD_LIGHT, 1.0, True)
        canvas.put(left + 1, top - 1, ICE if left < 19 else FIRE if left > 19 else GOLD_LIGHT, 1.0, True)
    for x, colour in ((14, ICE), (15, ICE_LIGHT), (24, FIRE_LIGHT), (25, FIRE)):
        for y in (9, 10):
            canvas.put(x, y, colour, 3.0, True)
    for x in (19, 20):
        for y in (9, 10):
            canvas.put(x, y, ICE_LIGHT if x == 19 else FIRE_LIGHT, 3.2, True)
    # A split jewel hanging under it
    canvas.disc(CX, 37.5, 2.6, lambda dx, dy, d: (GOLD_DARK, 1.6) if d > 1.7 else
                (ICE if dx < 0 else FIRE, 2.4, True))
    # The needle: frame 16 points up, and later frames turn clockwise
    a = (index - FRAMES // 2) * 2 * math.pi / FRAMES
    ux, uy = math.sin(a), -math.cos(a)
    canvas.blade((CX, CY), (CX - ux * 7.0, CY - uy * 7.0), 2.0, FIRE_DARK, FIRE, 1.6)
    canvas.blade((CX - ux, CY - uy), (CX + ux * 10.5, CY + uy * 10.5), 2.7, ICE, ICE_LIGHT, 2.0,
                 tip=ICE_LIGHT, glow=True)
    canvas.disc(CX, CY, 2.0, lambda dx, dy, d: (GOLD_DARK, 2.2) if d > 1.2 else (GOLD_LIGHT, 2.8))
    return canvas


def main():
    write_compass(ASSETS, "compass_of_kings", frame)


if __name__ == "__main__":
    main()
