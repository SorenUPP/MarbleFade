"""Builds Thuy Lei's dragon shape: a long wingless serpent with four small legs, in the colours of his health bar.
Run from the project folder:
    python tools/thuylei/make_thuy_lei_dragon.py

Writes thuy_lei_dragon.bbmodel. It is laid out straight, facing north (-z), spine at y 0. The game places each segment
along the flight path by itself, so every group's origin is the point of the spine it rides on. Must match
ThuyLeiDragonRenderer.java.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_thuy_lei as base
from make_thuy_lei import PARTS, JOINTS, block, bone

SEGMENTS, LENGTH = 24, 10.0

base.PALETTE.update({
    "hide": [(24, 18, 21), (32, 23, 27), (42, 30, 33)],
    "hide_lit": [(56, 40, 42), (70, 50, 49)],
    "red": [(70, 12, 16), (82, 14, 18), (104, 20, 22)],
    "red_lit": [(122, 24, 24), (142, 32, 28)],
    "belly": [(86, 58, 36), (100, 70, 42), (120, 86, 50)],
    "belly_dark": [(58, 36, 26), (66, 42, 28)],
    "horn": [(88, 76, 66), (112, 100, 84), (138, 124, 104)],
    "tooth": [(170, 156, 132), (184, 170, 144)],
    "bronze": [(128, 96, 48), (150, 116, 58), (176, 140, 76)],
    "eye": [(232, 108, 24), (255, 150, 40)],
    "spark": [(255, 196, 90), (255, 216, 130)],
    "slit": [(8, 4, 4)],
})


def part(name, joint):
    PARTS[name] = []
    JOINTS[name] = joint


def girth(i):
    """Half the body's thickness at a segment."""
    return 7.0 - 5.2 * (i / (SEGMENTS - 1)) ** 1.5


def segment(i):
    name, z, r = f"seg{i}", 5.0 + i * LENGTH, girth(i)
    part(name, (0.0, 0.0, z))
    block(name, "hide", (0.0, 0.0, z), (r * 1.7, r * 1.7, LENGTH + 2.0))
    block(name, "hide", (0.0, 0.0, z), (r * 1.3, r * 1.3, LENGTH + 1.4), (0, 0, 45))
    for k in range(3):  # belly plates
        zz = z - LENGTH / 3 + k * LENGTH / 3
        block(name, "belly", (0.0, -r * 0.86, zz), (r * 1.25, r * 0.35, LENGTH / 3 - 0.3), (-7, 0, 0))
        block(name, "belly_dark", (0.0, -r * 0.84, zz + LENGTH / 6), (r * 1.35, r * 0.3, 0.6))
    for side in (-1, 1):
        for row, (y, material) in enumerate(((0.42, "red"), (0.05, "hide_lit"), (-0.35, "hide_lit"))):
            for k in range(2):  # overlapping scales, rows staggered
                zz = z - LENGTH / 4 + k * LENGTH / 2 + (row % 2) * LENGTH / 4
                size = r * 0.36
                block(name, material, (side * r * 0.9, r * y, zz), (0.5, size, size), (45, 0, 0))
    block(name, "red", (0.0, r * 0.9, z), (r * 0.45, 0.6, LENGTH + 1.0))  # the stripe down the back
    # a hooked blade on the back
    bone(name, "horn", (0.0, r * 0.85, z - 2.0), (0.0, r * 1.45 + 1.5, z + 2.0), 0.8, r * 0.45)
    bone(name, "horn", (0.0, r * 1.45 + 1.5, z + 2.0), (0.0, r * 1.6 + 1.8, z + 5.0), 0.5, r * 0.2)


def tail_fin():
    name, z = f"seg{SEGMENTS - 1}", 5.0 + (SEGMENTS - 1) * LENGTH + 4.0
    for y, x, far in ((5.5, 0.0, 12.0), (0.0, 0.0, 16.0), (-4.0, 0.0, 9.0), (1.0, 4.5, 10.0), (1.0, -4.5, 10.0)):
        bone(name, "red", (0.0, 0.0, z), (x * 0.6, y * 0.6, z + far * 0.6), 0.8, 2.6)
        bone(name, "red_lit", (x * 0.6, y * 0.6, z + far * 0.6), (x, y, z + far), 0.5, 1.2)
    bone(name, "horn", (0.0, 0.0, z), (0.0, 1.5, z + 19.0), 0.7, 0.7)


def leg(name, at, side):
    """Short, held close: a thigh out and back, a shin forward, three hooked claws."""
    z, r = 5.0 + at * LENGTH, girth(at)
    hip = (side * r * 0.75, -r * 0.35, z)
    knee = (side * (r + 4.0), -r - 1.0, z + 3.0)
    wrist = (side * (r + 3.0), -r - 6.0, z - 2.0)
    part(name, hip)
    bone(name, "hide", hip, knee, 4.0, 4.0, 1.0)
    bone(name, "hide_lit", knee, wrist, 2.6, 2.6, 0.8)
    bone(name, "red", (knee[0], knee[1], knee[2]), (knee[0] + side * 1.0, knee[1] + 2.5, knee[2] + 4.0), 0.6, 1.6)
    block(name, "hide", wrist, (3.4, 2.0, 3.0))
    for dx in (-1.4, 0.0, 1.4):
        tip = (wrist[0] + dx * 1.7, wrist[1] - 1.0, wrist[2] - 3.6)
        bone(name, "hide_lit", (wrist[0] + dx * 0.6, wrist[1], wrist[2] - 1.0), tip, 1.0, 1.0)
        bone(name, "tooth", tip, (tip[0] + dx * 0.2, tip[1] - 2.2, tip[2] - 0.8), 0.6, 0.6)


def head():
    part("head", (0.0, 0.0, 0.0))
    part("eyes", (0.0, 0.0, 0.0))
    part("jaw", (0.0, -2.0, -4.0))
    # skull, then a long snout stepping down to the nose
    block("head", "hide", (0.0, 1.5, -5.0), (13.0, 10.0, 13.0))
    block("head", "hide", (0.0, 1.5, -5.0), (9.6, 9.6, 12.0), (0, 0, 45))
    block("head", "hide", (0.0, 1.0, -15.5), (8.6, 6.0, 9.0))
    block("head", "hide", (0.0, 0.6, -23.0), (6.6, 4.6, 7.0))
    block("head", "hide", (0.0, 1.0, -27.5), (7.4, 5.2, 3.0))  # the flare of the nose
    block("head", "red", (0.0, 4.3, -16.0), (2.4, 1.0, 14.0), (-4, 0, 0))  # the ridge of the snout
    for z, high in ((-25.0, 2.2), (-20.0, 1.8), (-15.0, 2.0)):
        bone("head", "horn", (0.0, 3.0, z), (0.0, 4.5 + high, z + 2.4), 0.8, 1.6)
    for side in (-1, 1):
        block("head", "slit", (side * 2.4, 2.4, -29.1), (1.4, 1.1, 0.4))  # nostrils
        # a heavy brow over a narrow burning eye
        block("head", "hide_lit", (side * 4.4, 6.2, -10.8), (5.2, 2.4, 4.4), (0, side * 14, side * 20))
        block("head", "red", (side * 5.6, 7.6, -9.0), (3.6, 1.0, 4.0), (0, 0, side * 24))
        block("eyes", "eye", (side * 5.6, 3.6, -11.6), (2.4, 1.5, 1.0), (0, 0, side * 16))
        block("eyes", "eye", (side * 6.55, 3.6, -10.6), (0.5, 1.5, 2.4), (side * -16, 0, 0))
        block("eyes", "spark", (side * 5.0, 3.6, -12.2), (0.9, 0.7, 0.3), (0, 0, side * 16))
        block("head", "slit", (side * 5.6, 3.6, -12.3), (0.5, 1.5, 0.2))
        # upper teeth, two long fangs
        for z, long in ((-27.5, 3.6), (-24.5, 1.8), (-22.0, 2.0), (-19.0, 1.7), (-16.0, 1.6), (-13.0, 1.5)):
            x = side * (2.8 if z < -20.0 else 3.8)
            bone("head", "tooth", (x, -1.4, z), (x, -1.8 - long, z + 0.5), 0.8, 0.8)
        # two pairs of long horns swept back
        path = [(side * 4.0, 6.0, -5.0), (side * 6.5, 10.5, 1.0), (side * 7.5, 12.0, 9.0), (side * 7.0, 15.0, 16.0),
                (side * 5.5, 19.0, 20.0)]
        for i, (a, b) in enumerate(zip(path, path[1:])):
            wide = (2.6, 2.1, 1.5, 0.9)[i]
            bone("head", "horn", a, b, wide, wide, 0.6)
        bone("head", "horn", path[2], (side * 10.5, 16.0, 12.0), 1.0, 1.0)
        bone("head", "horn", (side * 6.0, 2.0, -1.0), (side * 11.0, 4.0, 8.0), 1.6, 1.6)
        bone("head", "horn", (side * 11.0, 4.0, 8.0), (side * 12.0, 6.0, 13.0), 0.8, 0.8)
        # the mane: dark red blades flaring off the back of the skull
        for y, x, far in ((7.0, 7.0, 12.0), (3.0, 10.0, 11.0), (-1.0, 9.0, 10.0), (-4.0, 6.0, 8.0)):
            bone("head", "red", (side * 5.0, y * 0.6, -1.0), (side * x, y, -1.0 + far), 0.7, 3.2)
            bone("head", "red_lit", (side * x, y, -1.0 + far), (side * (x + 1.0), y + 0.8, 2.0 + far), 0.4, 1.4)
        # long thin whiskers
        whisker = [(side * 3.6, 1.0, -27.0), (side * 9.0, 3.0, -28.0), (side * 13.0, 4.0, -21.0),
                   (side * 14.0, 2.0, -12.0), (side * 16.5, 3.0, -3.0), (side * 16.0, 6.0, 5.0)]
        for i, (a, b) in enumerate(zip(whisker, whisker[1:])):
            wide = 0.9 - i * 0.13
            bone("head", "bronze", a, b, wide, wide)
    # the lower jaw, hinged and parted
    block("jaw", "hide", (0.0, -3.6, -9.0), (9.6, 2.6, 11.0))
    block("jaw", "hide", (0.0, -3.9, -19.0), (6.0, 2.0, 10.0))
    block("jaw", "belly", (0.0, -5.1, -13.0), (5.0, 0.8, 18.0))
    block("jaw", "red", (0.0, -2.3, -15.0), (3.6, 0.5, 15.0))  # tongue
    for side in (-1, 1):
        for z, long in ((-23.0, 2.8), (-20.0, 1.3), (-17.0, 1.4), (-13.5, 1.2)):
            x = side * (2.5 if z < -15.0 else 3.8)
            bone("jaw", "tooth", (x, -3.0, z), (x, -2.6 + long, z + 0.4), 0.7, 0.7)
        bone("jaw", "horn", (side * 3.0, -4.6, -8.0), (side * 5.5, -8.5, -1.0), 1.0, 1.0)
        bone("jaw", "horn", (side * 2.0, -4.8, -14.0), (side * 3.0, -8.0, -9.0), 0.8, 0.8)
    bone("jaw", "red", (0.0, -5.0, -6.0), (0.0, -10.0, 4.0), 0.8, 3.0)  # beard


def main():
    PARTS.clear()
    JOINTS.clear()
    head()
    for i in range(SEGMENTS):
        segment(i)
    tail_fin()
    for name, at, side in (("right_arm", 2, 1), ("left_arm", 2, -1), ("right_leg", 15, 1), ("left_leg", 15, -1)):
        leg(name, at, side)
    base.write("thuy_lei_dragon")


if __name__ == "__main__":
    main()
