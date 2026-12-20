"""Builds Thuy Lei's Blockbench model in his first shape: a tall lean man, taller than a player, hair tied up,
red eyes, in a black robe, his hands clasped behind his back and only his legs to fight with. Run from the
project folder:
    python tools/thuylei/make_thuy_lei.py

Writes thuy_lei.bbmodel. Change this script, not the result, or the next run overwrites your edit. He faces
north (-z) and his right side is +x.

Each group's name is the part the game will animate and its origin is that part's joint.
"""
import base64, json, math, random, sys, tempfile, uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import corners, write_png
from geometry import angles, cross, normalise

ROOT = Path(__file__).resolve().parents[2]
SHEET = 512
FACES = ("north", "south", "east", "west", "up", "down")

PALETTE = {
    "skin": [(182, 142, 118), (190, 150, 124), (197, 158, 132)],
    "shadow": [(136, 98, 82), (146, 108, 90)],
    "crease": [(102, 70, 62), (112, 78, 68)],
    "lips": [(118, 70, 68), (128, 78, 74)],
    "scale": [(74, 16, 20), (90, 20, 24), (104, 26, 28)],
    "scale_dark": [(38, 16, 20), (48, 20, 24)],
    "scale_lit": [(132, 38, 32), (150, 50, 38)],
    "horn": [(58, 46, 42), (70, 56, 50), (82, 68, 58)],
    "grey": [(120, 116, 120), (146, 142, 146), (170, 166, 168)],
    "hair": [(12, 10, 14), (19, 16, 22), (28, 24, 33), (42, 37, 49)],
    "robe": [(21, 20, 25), (26, 25, 31), (31, 30, 37)],
    "fold": [(12, 11, 15), (16, 15, 19)],
    "edge": [(52, 50, 60), (60, 58, 70)],
    "inner": [(186, 182, 178), (200, 196, 192)],
    "crimson": [(104, 14, 22), (126, 18, 28), (146, 24, 34)],
    "wrap": [(46, 43, 50), (58, 55, 62), (70, 66, 74)],
    "boot": [(14, 13, 16), (20, 18, 22)],
    "white": [(214, 208, 208), (226, 222, 222)],
    "eye": [(255, 30, 26), (255, 52, 40)],
    "spark": [(255, 170, 150), (255, 196, 176)],
    "iron": [(62, 62, 72), (78, 78, 90), (96, 96, 110)],
    "bone": [(196, 184, 158), (214, 204, 180), (228, 220, 198)],
    "gold": [(150, 112, 46), (178, 138, 60), (206, 168, 84)],
    "leather": [(48, 28, 24), (60, 36, 30), (72, 44, 34)],
}

rng = random.Random(7)
PARTS = {name: [] for name in ("head", "eyes", "hair", "body", "sash", "skirt",
                               "right_arm", "right_forearm", "left_arm", "left_forearm",
                               "right_leg", "right_shin", "left_leg", "left_shin")}
JOINTS = {"head": (0.0, 28.6, 0.0), "eyes": (0.0, 28.6, 0.0), "hair": (0.0, 36.0, 3.2), "body": (0.0, 17.4, 0.0),
          "sash": (0.0, 18.4, 0.0), "skirt": (0.0, 17.8, 0.0)}
LIFT = 5.0  # the head and hair are laid out from a neck this much lower, then raised onto the body


def block(part, material, centre, size, degrees=(0, 0, 0), origin=None):
    PARTS[part].append({"material": material, "from": [c - s / 2 for c, s in zip(centre, size)],
                        "to": [c + s / 2 for c, s in zip(centre, size)], "rotation": list(degrees),
                        "origin": list(origin or centre)})


def bone(part, material, a, b, width, depth, over=0.3, face=(0.0, 0.0, -1.0)):
    """A box running from a to b, its depth toward face."""
    along = normalise([q - p for p, q in zip(a, b)])
    lean = sum(f * d for f, d in zip(face, along))
    out = [f - d * lean for f, d in zip(face, along)]
    out = normalise(out)
    across = cross(along, out)
    centre = [(p + q) / 2 for p, q in zip(a, b)]
    block(part, material, centre, (width, math.dist(a, b) + over, depth), angles(across, along, out))


def between(a, b, share):
    return [p + (q - p) * share for p, q in zip(a, b)]


def limb(part, material, a, b, start, end, steps=3):
    """A bone that thins from start to end."""
    for i in range(steps):
        wide = start + (end - start) * (i + 0.5) / steps
        bone(part, material, between(a, b, i / steps), between(a, b, (i + 1) / steps), wide, wide)


def scales(side, plates):
    """Overlapping diamond plates on the face, each given as (x out from the middle, y, size)."""
    for i, (x, y, size) in enumerate(plates):
        z = -3.08 - 0.02 * (i % 3)
        block("head", ("scale", "scale_dark", "scale")[i % 3], (side * x, y, z), (size, size, 0.2), (0, 0, 45))
        block("head", "scale_lit", (side * x, y + size * 0.3, z - 0.12), (size * 0.35, size * 0.35, 0.1), (0, 0, 45))


def horn(side):
    """Swept back from the brow, ridged, with a spur of its own."""
    path = [(2.1, 30.3, -2.7), (3.5, 31.7, -2.1), (4.35, 32.4, -0.2), (4.6, 32.8, 2.2), (4.4, 33.9, 4.2),
            (3.8, 35.6, 5.2)]
    path = [(side * x, y, z) for x, y, z in path]
    block("head", "scale_dark", (side * 2.1, 30.3, -2.95), (1.9, 1.5, 0.8), (0, 0, side * 40))  # the root
    for i, (a, b) in enumerate(zip(path, path[1:])):
        wide = (1.45, 1.2, 0.95, 0.7, 0.4)[i]
        bone("head", "horn", a, b, wide, wide, 0.35)
        if i < 4:  # a growth ring
            bone("head", "scale_dark", between(a, b, 0.42), between(a, b, 0.58), wide + 0.22, wide + 0.22, 0.0)
    bone("head", "horn", path[1], (side * 4.6, 33.3, -2.4), 0.6, 0.6)
    bone("head", "bone", (side * 4.6, 33.3, -2.4), (side * 4.85, 34.2, -2.3), 0.3, 0.3)


def head():
    block("head", "skin", (0.0, 27.6, 0.0), (6.4, 6.6, 6.0))
    block("head", "skin", (0.0, 24.25, -0.35), (5.2, 1.1, 5.0))  # a hard, square jaw
    block("head", "skin", (0.0, 23.55, -1.7), (2.6, 0.8, 2.6))  # a long chin
    for side in (-1, 1):
        # ears drawn out to a point
        block("head", "skin", (side * 3.45, 27.0, 0.3), (0.6, 1.8, 1.2))
        bone("head", "skin", (side * 3.6, 27.4, 0.3), (side * 4.35, 28.4, 1.0), 1.3, 0.45)
        bone("head", "scale", (side * 4.35, 28.4, 1.0), (side * 4.85, 29.1, 1.6), 0.8, 0.35)
        bone("head", "scale_dark", (side * 4.85, 29.1, 1.6), (side * 5.2, 29.65, 2.1), 0.4, 0.3)
        bone("head", "scale_dark", (side * 3.9, 26.8, 0.7), (side * 4.75, 27.3, 1.7), 0.35, 0.3)
        block("head", "crease", (side * 3.78, 27.0, 0.2), (0.1, 0.9, 0.5))
        # sunken sockets under a ridge that juts out and drops toward the nose
        block("head", "crease", (side * 1.6, 28.05, -3.02), (2.4, 1.2, 0.1))
        block("head", "shadow", (side * 1.55, 28.95, -3.25), (2.7, 0.8, 0.75), (0, 0, side * 17))
        block("head", "scale", (side * 1.0, 28.95, -3.6), (0.9, 0.5, 0.3), (0, 0, side * 24))
        block("head", "scale_dark", (side * 2.0, 29.25, -3.62), (1.0, 0.45, 0.3), (0, 0, side * 14))
        # long grey brows that trail off past the temples
        bone("head", "grey", (side * 0.7, 29.1, -3.72), (side * 2.3, 29.7, -3.7), 0.55, 0.3)
        bone("head", "grey", (side * 2.3, 29.7, -3.7), (side * 3.35, 29.95, -3.5), 0.4, 0.25)
        bone("head", "grey", (side * 3.35, 29.95, -3.5), (side * 3.9, 29.45, -3.2), 0.2, 0.2)
        # eyes: small and slanted, burning, split by a beast's slit
        block("eyes", "eye", (side * 1.55, 28.1, -3.14), (1.55, 0.5, 0.2), (0, 0, side * 15))
        block("eyes", "spark", (side * 1.25, 28.06, -3.27), (0.5, 0.3, 0.08), (0, 0, side * 15))
        block("head", "boot", (side * 1.55, 28.1, -3.33), (0.18, 0.66, 0.08))  # pupil
        block("head", "crease", (side * 1.6, 28.48, -3.24), (1.9, 0.26, 0.22), (0, 0, side * 16))  # heavy lid
        # the bags and lines of long years
        block("head", "shadow", (side * 1.55, 27.55, -3.16), (1.6, 0.3, 0.2), (0, 0, side * 10))
        block("head", "crease", (side * 1.65, 27.28, -3.08), (1.3, 0.13, 0.1), (0, 0, side * 14))
        for turn, y in ((24, 28.0), (-4, 27.7)):  # crow's feet
            block("head", "crease", (side * 2.85, y, -3.06), (0.65, 0.12, 0.08), (0, 0, side * turn))
        # high cheekbones over hollow cheeks
        block("head", "skin", (side * 2.35, 27.0, -3.05), (1.6, 0.6, 0.45), (0, 0, side * 16))
        block("head", "shadow", (side * 2.3, 25.9, -3.03), (1.1, 1.3, 0.1), (0, 0, side * 24))
        bone("head", "crease", (side * 0.75, 26.35, -3.12), (side * 1.65, 24.85, -3.1), 0.18, 0.12, 0.0)
    for y, wide in ((30.0, 2.6), (29.6, 1.7)):  # furrows across the forehead
        block("head", "crease", (0.0, y, -3.03), (wide, 0.12, 0.08))
    for x in (-0.22, 0.22):  # and between the brows
        block("head", "crease", (x, 28.9, -3.07), (0.12, 0.75, 0.08))
    # a broad ridged nose, flared at the end
    block("head", "skin", (0.0, 27.1, -3.25), (0.75, 2.0, 0.6))
    for y in (28.0, 27.45, 26.9):
        block("head", "scale", (0.0, y, -3.6), (0.5, 0.35, 0.2), (0, 0, 45))
    block("head", "skin", (0.0, 26.25, -3.45), (1.15, 0.65, 0.7))
    for side in (-1, 1):
        block("head", "skin", (side * 0.68, 26.15, -3.25), (0.45, 0.5, 0.5))
        block("head", "crease", (side * 0.4, 25.9, -3.5), (0.35, 0.2, 0.3))
    # a wide thin mouth turned down, a fang showing at each side
    block("head", "lips", (0.0, 25.2, -3.06), (2.3, 0.22, 0.16))
    block("head", "shadow", (0.0, 24.88, -3.05), (1.6, 0.3, 0.14))
    for side in (-1, 1):
        block("head", "lips", (side * 1.35, 25.02, -3.08), (0.65, 0.2, 0.14), (0, 0, side * -34))
        bone("head", "bone", (side * 0.85, 25.2, -3.24), (side * 0.92, 24.5, -3.3), 0.26, 0.22, 0.05)
        # the long hanging moustache of an old master
        bone("head", "grey", (side * 0.45, 25.6, -3.55), (side * 2.0, 25.05, -3.6), 0.45, 0.3)
        bone("head", "grey", (side * 2.0, 25.05, -3.6), (side * 2.55, 23.3, -3.45), 0.3, 0.25)
        bone("head", "grey", (side * 2.55, 23.3, -3.45), (side * 2.4, 21.5, -3.4), 0.18, 0.16)
    # and a beard to a point, bound once
    bone("head", "grey", (0.0, 23.9, -3.05), (0.0, 22.6, -3.3), 1.5, 0.6)
    bone("head", "grey", (0.0, 22.6, -3.3), (0.0, 21.2, -3.4), 0.9, 0.45)
    bone("head", "grey", (0.0, 21.2, -3.4), (0.0, 20.1, -3.4), 0.4, 0.3)
    block("head", "gold", (0.0, 22.6, -3.35), (1.3, 0.35, 0.75))
    for x in (-0.45, 0.45):
        bone("head", "grey", (x, 24.3, -3.0), (x * 0.5, 22.9, -3.45), 0.3, 0.25)
    # the change takes his right side first: scales from temple to throat, only a few on the left
    scales(1, ((2.85, 29.7, 0.75), (2.35, 30.1, 0.6), (3.0, 29.0, 0.7), (2.9, 27.45, 0.7), (2.5, 26.7, 0.8),
               (3.0, 26.5, 0.65), (2.75, 25.95, 0.75), (2.1, 25.85, 0.55), (2.95, 25.25, 0.7), (2.4, 25.1, 0.75),
               (1.95, 24.55, 0.6), (2.45, 24.35, 0.6), (1.5, 30.2, 0.45)))
    scales(-1, ((2.95, 29.45, 0.55), (2.85, 25.3, 0.6), (2.45, 24.55, 0.55)))
    for i, (y, z) in enumerate(((29.2, -2.4), (27.6, -2.6), (26.7, -1.9), (26.0, -2.5), (25.5, -1.5),
                                (26.2, -0.9), (24.9, -2.2), (25.0, -0.6))):
        block("head", ("scale", "scale_dark")[i % 2], (3.24, y, z), (0.2, 0.75, 0.75), (45, 0, 0))
    for side, rows in ((1, 4), (-1, 2)):
        for i in range(rows):  # plates along the jaw, and a spine off each
            y, z = 24.6 + i * 0.1, -2.0 + i * 1.1
            block("head", "scale", (side * 2.7, y, z), (0.25, 0.8, 0.8), (45, 0, 0))
            bone("head", "horn", (side * 2.75, y, z), (side * (3.55 - i * 0.05), y - 0.5, z + 0.7), 0.3, 0.3)
    # an old claw scar through the left brow
    for a, b in (((-2.45, 29.9), (-1.9, 28.75)), ((-1.3, 27.4), (-0.95, 26.6))):
        bone("head", "lips", (a[0], a[1], -3.72 if a[1] > 28 else -3.2), (b[0], b[1], -3.72 if b[1] > 28 else -3.2),
             0.2, 0.1, 0.0)
    horn(-1)
    horn(1)
    block("head", "gold", (3.95, 25.8, 0.3), (0.25, 0.7, 0.25))  # an earring in the right ear
    block("head", "crimson", (3.95, 24.9, 0.3), (0.45, 1.2, 0.45))


def hair():
    # pulled back tight off the brow to a point, two long strands left loose beside the face
    block("head", "hair", (0.0, 31.1, 0.1), (7.0, 1.2, 6.6))
    block("head", "hair", (0.0, 31.8, 0.5), (5.6, 0.5, 5.2))
    block("head", "hair", (0.0, 30.75, -2.95), (6.5, 0.7, 0.7))
    block("head", "hair", (0.0, 30.4, -3.05), (0.8, 0.8, 0.4), (0, 0, 45))  # widow's peak
    for side in (-1, 1):
        for i, x in enumerate((0.9, 1.7)):  # grey combed back from the brow
            bone("head", "grey", (side * x, 30.6, -3.36), (side * (x + 0.5), 31.75, -2.6), 0.22 - i * 0.05, 0.15)
    block("head", "hair", (0.0, 28.0, 3.1), (6.8, 6.4, 0.8))
    block("head", "hair", (0.0, 25.0, 2.6), (5.0, 1.2, 1.2))  # nape
    for side in (-1, 1):
        block("head", "hair", (side * 3.35, 29.3, 0.8), (0.7, 3.8, 5.0))
        block("head", "hair", (side * 3.35, 26.4, 1.8), (0.7, 2.8, 3.0))
        block("head", "grey", (side * 3.25, 27.9, -2.0), (0.4, 2.2, 0.7))  # sideburns, gone grey
        for i, z in enumerate((-1.4, 0.4, 2.2)):  # combed locks standing off the sides
            bone("head", "hair", (side * 3.62, 31.4 - i * 0.2, z - 0.9), (side * 3.68, 29.8 - i * 0.7, z + 1.1),
                 0.2, 0.5)
        bone("head", "hair", (side * 2.7, 31.0, -3.2), (side * 3.55, 27.2, -3.35), 0.9, 0.5)
        bone("head", "hair", (side * 3.55, 27.2, -3.35), (side * 3.5, 23.6, -2.95), 0.65, 0.4)
        bone("head", "hair", (side * 3.5, 23.6, -2.95), (side * 3.2, 21.6, -2.85), 0.4, 0.3)
        block("head", "gold", (side * 3.53, 24.4, -3.05), (0.85, 0.5, 0.6))  # a ring holding each strand
        bone("head", "hair", (side * 1.0, 31.7, -2.8), (side * 2.2, 32.0, 0.8), 1.2, 0.5)
    # the knot on the crown in two tiers, bound in crimson and gold, a bone pin through it
    block("head", "hair", (0.0, 32.6, 1.2), (3.6, 2.0, 3.6))
    block("head", "hair", (0.0, 34.0, 1.3), (2.8, 1.3, 2.8), (0, 45, 0))
    block("head", "hair", (0.0, 34.9, 1.4), (1.6, 0.8, 1.6))
    block("head", "crimson", (0.0, 32.1, 1.2), (4.0, 0.9, 4.0))
    block("head", "gold", (0.0, 32.65, 1.2), (4.1, 0.25, 4.1))
    block("head", "gold", (0.0, 32.6, -0.9), (1.2, 1.4, 0.3))
    block("head", "eye", (0.0, 32.6, -1.08), (0.5, 0.6, 0.12))
    block("head", "bone", (0.0, 33.4, 1.2), (6.8, 0.4, 0.4), (0, 0, 9))
    for side in (-1, 1):
        block("head", "gold", (side * 3.45, 33.4 + side * 0.54, 1.2), (0.8, 0.8, 0.8), (0, 0, 45))
    bone("head", "crimson", (3.4, 33.7, 1.2), (3.8, 31.4, 1.2), 0.25, 0.25)  # a tassel from the pin
    block("head", "crimson", (3.85, 30.9, 1.2), (0.6, 1.1, 0.6))
    # the tail of it, swinging out from the knot and down his back
    path = [(0.0, 32.5, 2.4), (0.0, 30.8, 4.0), (0.2, 27.2, 4.2), (0.5, 23.4, 3.9), (0.3, 20.0, 4.6),
            (-0.3, 17.4, 5.0)]
    for i, (a, b) in enumerate(zip(path, path[1:])):
        wide, deep = (2.4, 2.9, 2.6, 2.0, 1.2)[i], (1.5, 1.6, 1.4, 1.1, 0.7)[i]
        bone("hair", "hair", a, b, wide, deep, 0.5)
        for side in (-1, 1):
            bone("hair", "hair", (a[0] + side * wide * 0.45, a[1], a[2] + 0.2),
                 (b[0] + side * wide * 0.6, b[1] - 0.6, b[2] + 0.4), 0.5, 0.5)
    bone("hair", "crimson", (0.3, 23.8, 3.95), (0.45, 22.9, 3.95), 2.5, 1.6, 0.0)  # tied again low down
    for side in (-1, 1):
        bone("hair", "crimson", (side * 0.6, 32.0, 2.9), (side * 2.3, 27.4, 3.9), 0.55, 0.25)  # the ribbon's ends
        bone("hair", "crimson", (side * 2.3, 27.4, 3.9), (side * 2.6, 24.4, 4.4), 0.45, 0.2)


def lift(parts, by):
    for part in parts:
        for shape in PARTS[part]:
            for key in ("from", "to", "origin"):
                shape[key][1] += by


def body():
    block("body", "skin", (0.0, 28.6, 0.0), (2.6, 2.0, 2.6))  # neck
    block("body", "shadow", (0.0, 29.0, -1.32), (2.2, 0.8, 0.1))
    # broad in the shoulder, narrow at the waist
    block("body", "robe", (0.0, 26.6, 0.0), (9.4, 2.8, 4.6))
    block("body", "robe", (0.0, 23.9, 0.0), (8.4, 2.8, 4.4))
    block("body", "robe", (0.0, 21.3, 0.0), (7.0, 2.6, 3.9))
    block("body", "robe", (0.0, 18.8, 0.0), (6.4, 2.6, 3.7))
    # the collar crossing left over right, a pale under-robe showing in the notch
    block("body", "inner", (0.0, 26.9, -2.32), (2.4, 2.2, 0.2))
    block("body", "skin", (0.0, 27.6, -2.42), (1.4, 0.9, 0.15))
    bone("body", "crimson", (-2.2, 28.0, -2.55), (1.9, 21.4, -2.5), 1.0, 0.3)
    bone("body", "gold", (-1.65, 28.0, -2.68), (2.4, 21.6, -2.62), 0.22, 0.15)
    bone("body", "edge", (-2.85, 28.0, -2.5), (1.3, 21.4, -2.45), 0.35, 0.3)
    bone("body", "crimson", (2.2, 28.0, -2.45), (0.1, 24.8, -2.45), 0.9, 0.25)
    bone("body", "gold", (1.65, 28.0, -2.56), (-0.1, 25.4, -2.56), 0.22, 0.15)
    # a cord of beast fangs hung round his neck
    for x, y, size in ((-2.5, 27.2, 0.8), (-1.6, 26.1, 1.0), (0.0, 25.3, 1.5), (1.6, 26.1, 1.0), (2.5, 27.2, 0.8)):
        block("body", "leather", (x, y + size * 0.5, -2.82), (0.55, 0.55, 0.45), (0, 0, 45))
        bone("body", "bone", (x, y + 0.2, -2.85), (x * 1.06, y - size, -2.95), size * 0.4, size * 0.3, 0.0)
    for x, y in ((-2.1, 27.0), (-0.85, 26.0), (0.85, 26.0), (2.1, 27.0)):
        block("body", "crimson", (x, y, -2.78), (0.45, 0.45, 0.35))
    for side in (-1, 1):
        block("body", "robe", (side * 1.85, 28.2, 0.3), (0.7, 1.5, 3.4), (0, 0, side * 12))  # standing collar
        block("body", "gold", (side * 2.02, 28.95, 0.3), (0.75, 0.2, 3.5), (0, 0, side * 12))
        # short mantle over each shoulder, edged twice
        block("body", "fold", (side * 3.8, 27.8, 0.0), (2.8, 0.8, 5.0), (0, 0, side * -10))
        block("body", "crimson", (side * 4.1, 27.3, 0.0), (2.5, 0.35, 5.2), (0, 0, side * -10))
        block("body", "gold", (side * 5.05, 27.4, 0.0), (0.25, 0.5, 5.25), (0, 0, side * -10))
        bone("body", "fold", (side * 3.3, 26.0, -2.32), (side * 2.4, 19.8, -1.98), 0.5, 0.12)
        bone("body", "fold", (side * 2.6, 27.2, 2.32), (side * 1.0, 19.6, 1.98), 0.5, 0.12)
        # claw marks worked in red thread on the breast
        for i in range(3):
            bone("body", "crimson", (side * (2.3 + i * 0.55), 24.6 - i * 0.2, -2.26),
                 (side * (2.9 + i * 0.55), 22.8 - i * 0.2, -2.24), 0.22, 0.12, 0.0)
    # a broken ring on his back: the mark of one who changes shape
    for i in range(10):
        a, b = (math.radians(20 + 34 * j) for j in (i, i + 0.8))
        bone("body", "crimson", (2.3 * math.sin(a), 24.6 + 2.3 * math.cos(a), 2.36),
             (2.3 * math.sin(b), 24.6 + 2.3 * math.cos(b), 2.36), 0.45, 0.15, 0.1)

    # the sash, wound twice over a leather belt, knotted at his left hip with long ends
    block("sash", "crimson", (0.0, 18.5, 0.0), (7.0, 2.2, 4.3))
    block("sash", "leather", (0.0, 18.5, 0.0), (7.2, 0.8, 4.5))
    for x in (-2.6, -1.3, 1.3, 2.6):
        block("sash", "gold", (x, 18.5, -2.32), (0.4, 0.4, 0.15))
    block("sash", "gold", (0.0, 18.5, -2.4), (1.5, 1.5, 0.3))
    block("sash", "eye", (0.0, 18.5, -2.58), (0.55, 0.55, 0.12), (0, 0, 45))
    block("sash", "crimson", (-2.7, 18.2, -2.5), (1.7, 1.7, 0.8), (0, 0, 45))
    bone("sash", "crimson", (-2.9, 17.7, -2.7), (-3.8, 10.6, -3.3), 1.1, 0.3)
    bone("sash", "crimson", (-2.3, 17.7, -2.75), (-2.1, 12.4, -3.4), 0.9, 0.3)
    block("sash", "gold", (-3.85, 10.2, -3.3), (1.25, 0.6, 0.45), (0, 0, -7))
    block("sash", "crimson", (-3.9, 9.4, -3.3), (0.9, 1.1, 0.25), (0, 0, -7))
    # a carved token on a cord at his right hip
    bone("sash", "leather", (2.9, 17.6, -2.5), (3.2, 15.4, -2.9), 0.25, 0.25)
    block("sash", "bone", (3.25, 14.6, -2.95), (1.4, 1.4, 0.35), (0, 0, 45))
    block("sash", "crimson", (3.25, 14.6, -3.15), (0.5, 0.5, 0.15))
    block("sash", "crimson", (3.3, 13.1, -2.95), (0.55, 1.4, 0.3))


def panel(turn, top, hem, width, material, trim, teeth=True):
    """One cloth panel of the robe's skirt. turn goes round him from straight ahead; top and hem are (rx, rz, y)."""
    side, ahead = math.sin(turn), math.cos(turn)
    high = (side * top[0], top[2], -ahead * top[1])
    low = (side * hem[0], hem[2], -ahead * hem[1])
    drop = high[1] - low[1]
    length = math.dist(high, low)
    out = math.hypot(low[0] - high[0], low[2] - high[2])
    degrees = (math.degrees(math.atan2(out, drop)), -math.degrees(turn), 0)
    centre = [(a + b) / 2 for a, b in zip(high, low)]
    block("skirt", material, centre, (width, length, 0.35), degrees)
    if not trim:
        return
    for share, stripe, thick in ((0.97, "crimson", 0.7), (0.89, "gold", 0.2), (0.84, "edge", 0.2)):
        block("skirt", stripe, between(high, low, share), (width + 0.05, thick, 0.5), degrees)
    if teeth:  # a row of fangs embroidered above the hem
        flat = (math.cos(turn), 0.0, math.sin(turn))
        count = int(width / 0.9)
        for i in range(count):
            shift = (i - (count - 1) / 2) * 0.9
            spot = between(high, low, 0.77)
            spot = [c + f * shift for c, f in zip(spot, flat)]
            spot = [spot[0] + side * 0.12, spot[1], spot[2] - ahead * 0.12]
            block("skirt", "crimson", spot, (0.45, 0.45, 0.4), (degrees[0], degrees[1], 45), spot)


def motifs(turn, top, hem, width):
    """Draws on the outside of a panel: across is units from its middle line, share runs from top (0) to hem."""
    side, ahead = math.sin(turn), math.cos(turn)
    high = (side * top[0], top[2], -ahead * top[1])
    low = (side * hem[0], hem[2], -ahead * hem[1])
    flat = (math.cos(turn), 0.0, side)
    face = (side, 0.0, -ahead)

    def spot(across, share, raised=0.27):
        return [c + f * across + n * raised for c, f, n in zip(between(high, low, share), flat, face)]

    def stitch(material, a, b, thick=0.2, raised=0.27):
        bone("skirt", material, spot(*a, raised), spot(*b, raised), thick, 0.14, thick * 0.5, face)

    def path(material, points, thick=0.2, raised=0.27):
        for a, b in zip(points, points[1:]):
            stitch(material, a, b, thick, raised)

    def diamond(material, across, share, size, raised=0.3):
        reach = size / math.dist(high, low)
        path(material, [(across, share - reach), (across + size * 0.7, share), (across, share + reach),
                        (across - size * 0.7, share), (across, share - reach)], 0.18, raised)

    def scroll(material, across, share, size, mirror):
        """A cloud curl: a squared spiral."""
        reach = size / math.dist(high, low)
        turns = ((-1, 1), (1, 1), (1, -1), (-0.55, -1), (-0.55, 0.4), (0.4, 0.4), (0.4, -0.3))
        path(material, [(across + mirror * x * size, share + y * reach) for x, y in turns], 0.18)

    # a gold thread and a crimson one run down each edge
    for edge in (-1, 1):
        stitch("gold", (edge * (width / 2 - 0.12), 0.03), (edge * (width / 2 - 0.12), 0.95), 0.16)
        stitch("crimson", (edge * (width / 2 - 0.4), 0.1), (edge * (width / 2 - 0.4), 0.72), 0.14)
    return stitch, path, diamond, scroll


def serpent(turn, top, hem, width):
    """A red snake climbing the back of the robe, gold along its spine."""
    _, path, diamond, _ = motifs(turn, top, hem, width)
    coil = [(0.85 * math.sin(i / 16 * math.pi * 3), 0.7 - i / 16 * 0.54) for i in range(17)]
    path("crimson", coil[:5], 0.34)
    path("crimson", coil[4:], 0.55)
    path("gold", coil[2:], 0.14, 0.36)
    head_at = coil[-1]
    path("crimson", [head_at, (head_at[0], head_at[1] - 0.07)], 0.9, 0.31)
    for edge in (-1, 1):
        diamond("gold", head_at[0] + edge * 0.28, head_at[1] - 0.05, 0.16, 0.42)
        path("crimson", [(head_at[0], head_at[1] - 0.085), (head_at[0] + edge * 0.35, head_at[1] - 0.12)], 0.14, 0.34)


def skirt_work():
    inner, outer = 3.3, 2.05
    back = (math.radians(180), (inner, outer, 17.9), (5.2, 4.1, 5.6), 3.4)
    serpent(*back)
    for degrees, mirror in ((146, 1), (214, -1)):
        _, path, diamond, scroll = motifs(math.radians(degrees), (inner, outer, 17.9), (5.2, 4.1, 6.4), 2.8)
        scroll("gold", 0.0, 0.62, 0.75, mirror)
        scroll("crimson", 0.0, 0.42, 0.6, -mirror)
        diamond("gold", 0.0, 0.2, 0.55)
        diamond("crimson", 0.0, 0.2, 0.22)
    for degrees in (112, 248):
        _, path, diamond, scroll = motifs(math.radians(degrees), (inner, outer, 17.9), (5.2, 4.1, 8.2), 2.4)
        for share, size in ((0.22, 0.4), (0.42, 0.55), (0.64, 0.7)):
            diamond("gold" if size != 0.55 else "crimson", 0.0, share, size)
            diamond("bone" if size == 0.7 else "gold", 0.0, share, size * 0.35)
    _, path, diamond, scroll = motifs(0.0, (inner, 2.1, 17.8), (3.6, 3.0, 11.8), 2.6)
    for mirror in (-1, 1):
        scroll("gold", mirror * 0.48, 0.56, 0.36, mirror)
        path("crimson", [(0.0, 0.42), (mirror * 0.65, 0.22), (mirror * 0.2, 0.3), (0.0, 0.1)], 0.18)
    diamond("gold", 0.0, 0.3, 0.3)


def robe_work():
    """The needlework and layers on the robe's body."""
    for side in (-1, 1):
        # a second, finer collar beside the first, stitched in bone thread
        top, bottom = (side * 2.85, 27.9), (side * 0.25, 24.2 if side > 0 else 23.6)
        for i in range(7):
            x = top[0] + (bottom[0] - top[0]) * (i + 0.5) / 7
            y = top[1] + (bottom[1] - top[1]) * (i + 0.5) / 7
            block("body", "bone" if i % 2 else "gold", (x, y, -2.64), (0.2, 0.28, 0.12), (0, 0, side * -35))
        # piping down the side seams, front and back
        for z in (-1, 1):
            bone("body", "gold", (side * 4.55, 27.6, z * 2.34), (side * 3.18, 19.8, z * 1.98), 0.16, 0.14)
        # brocade: small diamonds scattered over chest, ribs and back
        for x, y, z in ((3.7, 26.6, 2.34), (3.1, 25.2, 2.34), (3.5, 23.6, 2.24), (2.4, 21.6, 1.99),
                        (3.9, 26.4, 2.34), (2.0, 20.6, 1.99), (3.8, 25.7, 2.34), (2.7, 22.9, 2.24)):
            for front in ((-1, 1) if y < 24 else (1,)):
                block("body", "edge", (side * x, y, front * z), (0.45, 0.45, 0.14), (0, 0, 45))
                block("body", "gold", (side * x, y, front * (z + 0.08)), (0.18, 0.18, 0.1), (0, 0, 45))
        # rows of scales on the mantle
        for i, x in enumerate((3.0, 3.7, 4.4)):
            for z in (-2.56, 2.56):
                block("body", "gold", (side * x, 27.62 + (x - 3.8) * -0.17, z), (0.3, 0.3, 0.14), (0, 0, 45))
        for z in (-1.6, -0.5, 0.6, 1.7):
            block("body", "edge", (side * 3.9, 28.22 - 0.03, z), (1.6, 0.14, 0.5), (0, 0, side * -10))
    # knotted cord fastenings where the robe closes under the sash
    for y, x in ((22.6, 1.35), (21.2, 1.85), (19.9, 2.25)):
        block("body", "gold", (x, y, -2.45), (1.5, 0.22, 0.2))
        for side in (-1, 1):
            block("body", "crimson", (x + side * 0.75, y, -2.48), (0.42, 0.42, 0.25), (0, 0, 45))


def sleeve_work(name, side, shoulder, elbow, wrist):
    """Cloud bands round the sleeve and the long drop of cloth hanging under it."""
    upper, fore = name + "_arm", name + "_forearm"
    for i in range(4):
        a = between(shoulder, elbow, 0.12 + i * 0.1)
        block(upper, "gold" if i % 2 else "crimson", (a[0] + side * 1.38, a[1], a[2] + (0.35 if i % 2 else -0.35)),
              (0.16, 0.45, 0.45), (45, 0, 0))
    for share, drop in ((0.08, 3.2), (0.26, 4.4), (0.44, 5.2)):
        x, y, z = between(elbow, wrist, share)
        foot = y - 1.0 - drop
        block(fore, "robe", (x, y - 0.9 - drop / 2, z), (1.15, drop, 1.5))
        block(fore, "crimson", (x, foot + 0.35, z), (1.2, 0.55, 1.6))
        block(fore, "gold", (x, foot + 0.82, z), (1.2, 0.18, 1.6))
        block(fore, "edge", (x, foot + 1.15, z), (1.2, 0.18, 1.6))
        block(fore, "crimson", (x, foot + 1.75, z + 0.8), (0.4, 0.4, 0.2), (0, 0, 45))
        block(fore, "gold", (x, foot - 0.05, z), (0.5, 0.5, 0.5), (0, 0, 45))


def skirt():
    # long behind and at the sides, split at the front and over both thighs so the legs are free to kick
    for degrees, hem, width in ((180, 5.6, 3.4), (146, 6.4, 2.8), (214, 6.4, 2.8), (112, 8.2, 2.4),
                                (248, 8.2, 2.4)):
        panel(math.radians(degrees), (3.3, 2.05, 17.9), (5.2, 4.1, hem), width, "robe", True)
    for degrees in (163, 197, 129, 231):
        panel(math.radians(degrees), (3.2, 1.95, 17.8), (4.8, 3.7, 8.8), 1.0, "fold", False)
    for degrees in (135, 225):  # crimson lining showing between the panels
        panel(math.radians(degrees), (3.0, 1.8, 17.6), (4.5, 3.4, 8.4), 1.6, "crimson", False)
    panel(0.0, (3.3, 2.1, 17.8), (3.6, 3.0, 11.8), 2.6, "robe", True)
    skirt_work()


def arm(name, side):
    """Down and back from the shoulder, then across the small of the back to clasp the other."""
    upper, fore = name + "_arm", name + "_forearm"
    shoulder, elbow = (side * 5.1, 27.0, 0.2), (side * 6.1, 22.0, 2.4)
    wrist = (side * 1.35, 19.9 + side * 0.25, 3.8)
    JOINTS[upper], JOINTS[fore] = shoulder, elbow
    block(upper, "robe", (side * 5.0, 27.0, 0.2), (2.8, 2.4, 3.2), (0, 0, side * -10))
    limb(upper, "robe", shoulder, elbow, 2.7, 2.5)
    bone(upper, "crimson", between(shoulder, elbow, 0.55), between(shoulder, elbow, 0.67), 2.85, 2.85, 0.0)
    bone(upper, "gold", between(shoulder, elbow, 0.69), between(shoulder, elbow, 0.73), 2.85, 2.85, 0.0)
    block(fore, "robe", elbow, (2.5, 2.5, 2.5))
    limb(fore, "robe", elbow, between(elbow, wrist, 0.68), 2.5, 3.0, 2)  # the sleeve opening wide
    bone(fore, "crimson", between(elbow, wrist, 0.6), between(elbow, wrist, 0.71), 3.3, 3.3, 0.0)
    bone(fore, "gold", between(elbow, wrist, 0.56), between(elbow, wrist, 0.59), 3.2, 3.2, 0.0)
    bone(fore, "wrap", between(elbow, wrist, 0.68), wrist, 1.7, 1.7)
    for share in (0.76, 0.9):
        bone(fore, "leather", between(elbow, wrist, share), between(elbow, wrist, share + 0.05), 1.85, 1.85, 0.0)
    sleeve_work(name, side, shoulder, elbow, wrist)
    hand = (side * 0.45, 19.7 + side * 0.35, 4.0)
    block(fore, "skin", hand, (1.9, 1.5, 1.3), (0, 0, side * 14))
    for i in range(3):  # fingers wrapped round the other hand, the nails black
        y = hand[1] + 0.45 - i * 0.45
        block(fore, "shadow" if i == 1 else "skin", (hand[0] - side * 0.5, y, 4.7), (1.2, 0.36, 0.4))
        block(fore, "hair", (hand[0] - side * 1.15, y, 4.72), (0.25, 0.3, 0.42))
    bone(fore, "skin", (hand[0] + side * 0.3, hand[1] + 0.6, 4.3), (hand[0] - side * 0.5, hand[1] + 0.9, 4.6),
         0.45, 0.45)


def leg(name, side, ahead):
    thigh, shin = name + "_leg", name + "_shin"
    hip = (side * 1.8, 17.4, 0.0)
    knee = (side * 2.25, 9.6, -ahead * 1.2 - 0.3)
    ankle = (side * 2.6, 2.0, -ahead * 2.0 + 0.3)
    JOINTS[thigh], JOINTS[shin] = hip, knee
    limb(thigh, "robe", hip, knee, 3.3, 2.7)
    bone(thigh, "crimson", between(hip, knee, 0.55), between(hip, knee, 0.59), 3.2, 3.2, 0.0)
    block(shin, "robe", knee, (2.8, 2.5, 2.8))
    bone(shin, "robe", knee, between(knee, ankle, 0.24), 3.1, 3.1)  # trousers bloused over the wraps
    limb(shin, "wrap", between(knee, ankle, 0.24), ankle, 2.5, 1.9, 3)
    for share in (0.26, 0.86):
        width = 2.9 - share * 0.9
        bone(shin, "crimson", between(knee, ankle, share), between(knee, ankle, share + 0.06), width, width, 0.0)

    def front(share, out):
        x, y, z = between(knee, ankle, share)
        return (x, y, z - out)

    # iron over knee and shin, since his legs are the only weapon he has
    block(shin, "iron", (knee[0], knee[1] + 0.1, knee[2] - 1.55), (2.3, 2.2, 0.6))
    block(shin, "gold", (knee[0], knee[1] + 0.1, knee[2] - 1.95), (0.9, 0.9, 0.3), (0, 0, 45))
    bone(shin, "iron", front(0.22, 1.35), front(0.78, 1.05), 1.5, 0.5, 0.0)
    bone(shin, "edge", front(0.22, 1.65), front(0.78, 1.35), 0.35, 0.25, 0.0)
    for share in (0.34, 0.54, 0.72):
        width = 2.75 - share * 0.9
        bone(shin, "leather", between(knee, ankle, share), between(knee, ankle, share + 0.045), width, width, 0.0)
        x, y, z = front(share + 0.02, 1.5)
        for edge in (-1, 1):
            block(shin, "gold", (x + edge * 0.65, y, z), (0.3, 0.3, 0.2))

    x, z = ankle[0], ankle[2]
    block(shin, "boot", (x, 1.4, z - 0.3), (2.4, 2.2, 2.8))
    block(shin, "leather", (x, 2.55, z - 0.3), (2.55, 0.4, 2.95))
    block(shin, "boot", (x, 0.85, z - 2.3), (2.2, 1.2, 1.5))
    block(shin, "iron", (x, 0.75, z - 3.2), (2.0, 0.9, 0.5))  # toe cap
    block(shin, "iron", (x, 1.5, z - 3.3), (0.6, 0.7, 0.4), (35, 0, 0))  # its upturned point
    block(shin, "iron", (x, 0.9, z + 1.2), (2.2, 1.0, 0.4))  # heel
    block(shin, "edge", (x, 0.15, z - 0.9), (2.5, 0.35, 4.7))


def paint(shapes):
    """One patch per face, speckled from its material's colours, packed in shelves onto one sheet."""
    jobs = []
    for shape in shapes:
        for name in FACES:
            points, _ = corners(name, shape["from"], shape["to"])
            w = max(1, math.ceil(math.dist(points[0], points[3]) - 0.01))
            h = max(1, math.ceil(math.dist(points[0], points[1]) - 0.01))
            jobs.append((h, w, shape, name))
    jobs.sort(key=lambda job: (-job[0], -job[1]))
    rows = [[bytes(4)] * SHEET for _ in range(SHEET)]
    x = y = shelf = 0
    for h, w, shape, name in jobs:
        if x + w > SHEET:
            x, y, shelf = 0, y + shelf, 0
        if y + h > SHEET:
            raise SystemExit("Model texture is full, raise SHEET")
        colours = PALETTE[shape["material"]]
        for row in range(h):
            for column in range(w):
                if shape["material"] == "hair":  # strands
                    index = (column * 7 + row // 4) % len(colours)
                elif shape["material"] == "robe":  # soft upright folds
                    index = (column // 2 + (rng.random() > 0.8)) % len(colours)
                elif shape["material"] == "wrap":  # wound cloth
                    index = (row + column // 3) % len(colours)
                else:
                    index = rng.randrange(len(colours))
                rows[y + row][x + column] = bytes(colours[index]) + b"\xff"
        shape.setdefault("faces", {})[name] = {"uv": [x, y, x + w, y + h], "texture": 0}
        x, shelf = x + w, max(shelf, h)
    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "sheet.png"
        write_png(png, rows)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


def write(name):
    """Paints the shapes gathered in PARTS and saves them as <name>.bbmodel."""
    source = paint([shape for shapes in PARTS.values() for shape in shapes])
    elements, groups, outliner = [], [], []
    for part, shapes in PARTS.items():
        children = []
        for shape in shapes:
            uid = new_id()
            elements.append({"name": shape["material"], "type": "cube", "uuid": uid, "box_uv": False,
                             "from": [round(c, 4) for c in shape["from"]], "to": [round(c, 4) for c in shape["to"]],
                             "rotation": [round(c, 4) for c in shape["rotation"]],
                             "origin": [round(c, 4) for c in shape["origin"]], "faces": shape["faces"]})
            children.append(uid)
        gid = new_id()
        groups.append({"name": part, "uuid": gid, "origin": [round(c, 4) for c in JOINTS[part]],
                       "rotation": [0, 0, 0]})
        outliner.append({"uuid": gid, "isOpen": False, "children": children})
    model = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": name,
             "resolution": {"width": SHEET, "height": SHEET}, "elements": elements, "groups": groups,
             "outliner": outliner,
             "textures": [{"name": name, "id": "0", "uuid": new_id(), "width": SHEET, "height": SHEET,
                           "uv_width": SHEET, "uv_height": SHEET, "source": source}]}
    path = ROOT / f"models/thuylei/{name}.bbmodel"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(elements)} cubes, {max(e['to'][1] for e in elements):.1f} high")


def main():
    head()
    hair()
    lift(("head", "eyes", "hair"), LIFT)
    body()
    robe_work()
    skirt()
    for name, side, ahead in (("right", 1, 0.9), ("left", -1, -0.4)):
        arm(name, side)
        leg(name, side, ahead)
    write("thuy_lei")


if __name__ == "__main__":
    main()
