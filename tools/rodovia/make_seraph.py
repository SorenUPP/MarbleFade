"""Builds Seraph's Blockbench model: a strong angel with four crossed wings and small feathers over
her eyes, standing on one leg with the other folded back and one arm held behind her back. Run from the project folder:
    python tools/rodovia/make_seraph.py

Writes seraph.bbmodel. Change this script, not the result, or the next run overwrites your edit. She faces
north (-z) and her right side is +x.

Each group's name is the part the game animates and its origin is that part's joint. Run the converter after:
    python tools/shared/convert_bbmodel.py models/rodovia/seraph.bbmodel seraph
"""
import base64, json, math, random, tempfile, uuid
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import corners, write_png
from geometry import angles, cross, normalise

ROOT = Path(__file__).resolve().parents[2]
SHEET = 512
FACES = ("north", "south", "east", "west", "up", "down")

PALETTE = {
    "skin": [(240, 208, 188), (246, 217, 198), (250, 224, 206)],
    "lips": [(196, 112, 116), (204, 122, 124)],
    "hair": [(14, 12, 18), (22, 19, 28), (32, 28, 40), (48, 42, 58)],
    "gown": [(226, 228, 236), (236, 238, 244), (246, 247, 250)],
    "shade": [(184, 190, 212), (198, 204, 222), (210, 216, 232)],
    "gold": [(168, 122, 40), (204, 156, 56), (230, 186, 80), (250, 218, 128)],
    "feather": [(232, 235, 244), (242, 244, 250), (252, 253, 255)],
    "covert": [(204, 212, 232), (216, 224, 240), (228, 234, 248)],
    "tip": [(226, 196, 120), (238, 214, 146), (248, 230, 176)],
    "gem": [(52, 92, 190), (72, 122, 220), (120, 176, 250)],
    "glint": [(255, 236, 150), (255, 246, 190), (255, 253, 232)],
}

rng = random.Random(33)
PARTS = {name: [] for name in ("head", "body", "right_arm", "right_forearm", "left_arm", "left_forearm",
                               "right_wing", "left_wing", "right_lowwing", "left_lowwing",
                               "right_leg", "right_shin", "left_leg", "left_shin",
                               "hair", "skirt", "ribbons", "eyes", "locks")}
# the joint of each part; arms() and legs() fill in theirs, wings() the wing roots
JOINTS = {"head": (0.0, 38.5, 0.0), "body": (0.0, 24.0, 0.0), "hair": (0.0, 45.0, 3.0), "skirt": (0.0, 27.0, 0.0),
          "ribbons": (0.0, 27.0, 3.2), "eyes": (0.0, 38.5, 0.0), "locks": (0.0, 44.0, -2.4)}


# ---- shapes -------------------------------------------------------------------------------------------------
def block(part, material, centre, size, degrees=(0, 0, 0), origin=None):
    PARTS[part].append({"material": material, "from": [c - s / 2 for c, s in zip(centre, size)],
                        "to": [c + s / 2 for c, s in zip(centre, size)], "rotation": list(degrees),
                        "origin": list(origin or centre)})


def bone(part, material, a, b, width, depth, over=0.3):
    """A box running from a to b, its depth toward the front."""
    along = normalise([q - p for p, q in zip(a, b)])
    out = [f - along[i] * -along[2] for i, f in enumerate((0.0, 0.0, -1.0))]
    out = normalise(out)
    across = cross(along, out)
    centre = [(p + q) / 2 for p, q in zip(a, b)]
    block(part, material, centre, (width, math.dist(a, b) + over, depth), angles(across, along, out))


def limb(part, material, a, b, start, end, steps=3):
    """A bone that thins from start to end."""
    for i in range(steps):
        near = [p + (q - p) * i / steps for p, q in zip(a, b)]
        far = [p + (q - p) * (i + 1) / steps for p, q in zip(a, b)]
        wide = start + (end - start) * (i + 0.5) / steps
        bone(part, material, near, far, wide, wide)


# ---- her ------------------------------------------------------------------------------------------------------
def eye_feather(centre, lean, length, width):
    """A little feather standing on its quill, leaning over by lean degrees (toward +x when negative)."""
    turn = (0, 0, -lean)
    step = length / 5
    for i, wide in enumerate((0.45, 0.85, 1.0, 0.75, 0.35)):
        material = "tip" if i == 4 else "feather" if i % 2 else "covert"
        block("head", material, (centre[0], centre[1] + (i - 2) * step, centre[2] - 0.01 * i),
              (width * wide, step * 1.08, 0.3), turn, centre)
    block("head", "gold", (centre[0], centre[1] - 0.1 * length, centre[2] - 0.2), (0.22, length * 0.9, 0.2), turn,
          centre)


def head():
    block("head", "skin", (0.0, 43.0, -0.2), (6.4, 6.4, 6.0))
    block("head", "skin", (0.0, 39.6, -0.6), (4.6, 1.2, 4.6))  # narrow chin
    block("head", "skin", (0.0, 42.0, -3.35), (0.8, 1.2, 0.5))  # nose
    block("head", "lips", (0.0, 40.6, -3.22), (1.6, 0.5, 0.25))
    # a small feather laid slantwise over each closed eye, rising toward the temple, a shorter one under it
    for side in (-1, 1):
        eye_feather((side * 1.7, 43.5, -3.75), side * 58, 4.4, 1.7)
        eye_feather((side * 2.0, 42.9, -3.55), side * 74, 3.0, 1.1)
    # the light of her eyes through the feathers: the game draws these only while she casts
    for side in (-1, 1):
        block("eyes", "glint", (side * 1.7, 43.3, -4.2), (1.9, 0.7, 0.1))
        block("eyes", "glint", (side * 1.7, 43.3, -4.22), (3.4, 0.22, 0.1))
        block("eyes", "glint", (side * 1.7, 43.3, -4.24), (0.22, 1.9, 0.1))
    # hair: crown, fringe, side locks and a long fall down the back
    block("head", "hair", (0.0, 46.8, 0.0), (7.2, 1.6, 7.0))
    block("head", "hair", (0.0, 47.8, 0.2), (5.6, 0.8, 5.4))
    for x, length, turn in ((-2.6, 2.0, -14), (-0.9, 1.3, -6), (0.9, 1.3, 8), (2.6, 2.2, 16)):
        block("head", "hair", (x, 46.6 - length / 2, -3.35), (1.8, length, 0.7), (0, 0, turn))
    for side in (-1, 1):
        block("head", "hair", (side * 3.55, 43.0, 0.6), (0.8, 7.0, 5.0))
        bone("locks", "hair", (side * 3.5, 44.0, -2.4), (side * 4.1, 33.5, -2.9), 1.0, 0.8)
    block("hair", "hair", (0.0, 42.4, 3.2), (7.0, 8.4, 1.2))
    for x, bottom, width in ((-2.4, 32.5, 2.4), (0.0, 31.0, 2.8), (2.4, 32.0, 2.4)):
        bone("hair", "hair", (x * 0.9, 39.6, 3.3), (x * 1.3, bottom, 3.9), width, 0.9)
    # a slim gold circlet
    block("head", "gold", (0.0, 45.9, -3.55), (3.0, 0.45, 0.3))
    block("head", "gold", (0.0, 46.5, -3.6), (0.9, 0.9, 0.3), (0, 0, 45))


def panel(turn, top, hem, width, material, trim=True, point=None, stripe=False):
    """One cloth panel of a skirt. turn goes round her from straight ahead; top and hem are (rx, rz, y)."""
    side, ahead = math.sin(turn), math.cos(turn)
    high = (side * top[0], top[2], -ahead * top[1])
    low = (side * hem[0], hem[2], -ahead * hem[1])
    drop = high[1] - low[1]
    out = math.hypot(low[0] - high[0], low[2] - high[2])
    degrees = (math.degrees(math.atan2(out, drop)), -math.degrees(turn), 0)
    centre = [(a + b) / 2 for a, b in zip(high, low)]
    block("body", material, centre, (width, math.dist(high, low), 0.4), degrees)

    def spot(share, proud=0.0):
        """A place this far down the panel, standing a little off the cloth."""
        at = [a + (b - a) * share for a, b in zip(high, low)]
        return (at[0] + side * proud, at[1], at[2] - ahead * proud)

    if trim:
        block("body", "gold", spot(0.97), (width + 0.1, 0.55, 0.55), degrees)
    if point:  # the hem comes down to a point, tipped with gold
        block("body", material, spot(1.06), (width * 0.6, drop * 0.12, 0.38), degrees)
        block("body", point, spot(1.14), (width * 0.25, drop * 0.08, 0.42), degrees)
    if stripe:  # embroidery: a gold thread down the middle ending in a sapphire
        block("body", "gold", spot(0.45, 0.25), (0.28, math.dist(high, low) * 0.7, 0.2), degrees)
        block("body", "gold", spot(0.8, 0.3), (1.2, 1.2, 0.25), degrees)
        block("body", "gem", spot(0.8, 0.45), (0.6, 0.6, 0.25), degrees)


def beads(start, end, sag, count=11):
    """A swag of little gold beads hanging between two points, with a sapphire at its lowest."""
    for i in range(count):
        share = i / (count - 1)
        at = [a + (b - a) * share for a, b in zip(start, end)]
        at[1] -= sag * 4 * share * (1 - share)
        block("body", "gold", at, (0.45, 0.45, 0.45), (0, 0, 45))
        if i == count // 2:
            block("body", "gem", (at[0], at[1] - 0.8, at[2]), (0.8, 1.1, 0.5))


def skirt():
    # three layers: a long underskirt, an embroidered overskirt and a short ruff of petals at the hips
    for i in range(18):
        turn = math.tau * (i + 0.5) / 18
        ahead = math.cos(turn)
        # longest at the sides; high enough behind to leave the folded leg clear
        hem = 11.0 + 3.0 * max(0.0, -ahead) + 1.5 * max(0.0, ahead) - (1.2 if i % 2 else 0.0)
        panel(turn, (4.2, 2.5, 26.4), (7.2, 4.9, hem), 2.5, "shade")
    for i in range(10):
        turn = math.tau * i / 10 + math.pi / 10
        ahead = math.cos(turn)
        hem = 16.5 + 1.5 * max(0.0, -ahead) + (0.8 if i % 2 else 0.0)
        panel(turn, (4.6, 2.9, 26.8), (7.3, 5.0, hem), 3.3, "gown", point="gold", stripe=True)
    for i in range(20):
        turn = math.tau * (i + 0.5) / 20
        panel(turn, (4.8, 3.1, 27.4), (6.3, 4.4, 22.6 - (0.9 if i % 2 else 0.0)), 1.6,
              "feather" if i % 2 else "covert", trim=False, point="tip")


def body():
    block("body", "skin", (0.0, 38.2, -0.1), (2.9, 2.4, 2.8))  # neck
    # high collar, broad chest, solid waist and hips
    block("body", "gold", (0.0, 37.3, 0.0), (4.4, 0.9, 4.0))
    block("body", "gown", (0.0, 35.4, 0.0), (10.0, 3.2, 5.2))
    block("body", "gown", (0.0, 33.0, -0.1), (9.0, 2.6, 5.4))
    block("body", "gown", (0.0, 30.2, 0.0), (7.4, 3.4, 4.6))
    block("body", "gown", (0.0, 27.6, 0.0), (7.8, 2.0, 4.9))
    block("body", "gown", (0.0, 25.4, 0.0), (9.2, 2.8, 5.4))
    for side in (-1, 1):
        bone("body", "gold", (side * 4.0, 36.8, -2.8), (side * 0.3, 31.6, -2.9), 0.6, 0.25)
    block("body", "gold", (0.0, 34.4, -3.0), (1.6, 1.6, 0.4), (0, 0, 45))
    block("body", "gold", (0.0, 28.0, 0.0), (8.3, 1.0, 5.4))
    block("body", "gold", (0.0, 27.2, -2.85), (1.9, 2.0, 0.4))
    # neckline, a jewelled gorget and laced corsetry, front and back
    for side in (-1, 1):
        bone("body", "gold", (side * 4.9, 37.0, -2.75), (side * 1.4, 34.6, -2.95), 0.45, 0.25)
        for y, material in ((36.0, "gem"), (37.3, "gold")):
            block("body", material, (side * 2.6, y, -2.85), (0.7, 0.7, 0.4), (0, 0, 45))
        for face in (-1, 1):
            bone("body", "gold", (side * 3.4, 31.8, face * 2.45), (side * 3.0, 28.4, face * 2.6), 0.5, 0.25)
    block("body", "gem", (0.0, 34.4, -3.25), (0.8, 0.8, 0.4), (0, 0, 45))
    for face, depth in ((-1, 2.55), (1, 2.5)):
        for y in (28.6, 29.8, 31.0):
            for side in (-1, 1):
                bone("body", "gold", (side * 1.4, y, face * depth), (-side * 1.4, y + 1.2, face * depth), 0.25, 0.2)
    block("body", "gold", (0.0, 31.9, -2.75), (7.6, 0.6, 0.4))
    for x in (-2.6, 0.0, 2.6):
        block("body", "gem", (x, 28.0, -2.85), (0.9, 0.7, 0.4))
    block("body", "gem", (0.0, 27.2, -3.15), (0.9, 1.0, 0.4))
    hips = len(PARTS["body"])  # everything from here to the ribbons swings with the skirt
    skirt()
    # swags of beads slung from the belt
    for side in (-1, 1):
        beads((side * 0.8, 27.0, -4.0), (side * 5.0, 27.4, -3.2), 3.4)
        beads((side * 5.4, 27.4, -1.8), (side * 4.2, 27.4, 3.2), 3.0, 9)
    # a long embroidered sash down the front, and two ribbon tails behind
    bone("body", "shade", (0.0, 27.4, -3.6), (0.0, 12.0, -6.4), 3.0, 0.4)
    for x in (-1.45, 1.45):
        bone("body", "gold", (x, 27.0, -3.85), (x, 12.0, -6.6), 0.35, 0.25)
    for y in (23.0, 18.5, 14.5):
        z = -3.6 - (27.4 - y) / 15.4 * 2.8 - 0.35
        block("body", "gold", (0.0, y, z), (1.3, 1.3, 0.25), (0, 0, 45))
        block("body", "gem", (0.0, y, z - 0.2), (0.6, 0.6, 0.25), (0, 0, 45))
    block("body", "gold", (0.0, 11.6, -6.5), (2.0, 2.0, 0.4), (0, 0, 45))
    PARTS["skirt"] += PARTS["body"][hips:]
    del PARTS["body"][hips:]
    for side in (-1, 1):
        bone("ribbons", "covert", (side * 1.0, 27.2, 3.2), (side * 4.4, 17.0, 6.0), 1.3, 0.3)
        bone("ribbons", "tip", (side * 4.4, 17.0, 6.0), (side * 4.9, 15.4, 6.4), 0.8, 0.3)
    # where the wings are rooted
    for side in (-1, 1):
        block("body", "covert", (side * 2.4, 34.0, 3.0), (3.0, 4.6, 1.4), (0, 0, side * -20))


def arm(side, shoulder, elbow, wrist, fingers):
    part, fore = side + "_arm", side + "_forearm"
    JOINTS[part], JOINTS[fore] = shoulder, elbow
    block(part, "gown", shoulder, (3.8, 3.4, 4.0))
    block(part, "gold", (shoulder[0], shoulder[1] + 1.7, shoulder[2]), (4.0, 0.7, 4.2))
    limb(part, "skin", shoulder, elbow, 3.0, 2.4)
    outward = 1 if shoulder[0] > 0 else -1
    for i, (z, drop, material) in enumerate(((-1.7, 4.4, "gown"), (0.0, 5.6, "shade"), (1.7, 4.8, "gown"))):
        top = (shoulder[0] + outward * 1.7, shoulder[1] + 0.8, shoulder[2] + z)
        end = (top[0] + outward * 1.5, top[1] - drop, top[2])
        bone(part, material, top, end, 0.35, 1.8, 0.0)
        block(part, "gold", end, (0.5, 0.5, 1.9))
    block(part, "gem", (shoulder[0] + outward * 1.95, shoulder[1] + 0.9, shoulder[2] - 1.0), (0.5, 0.9, 0.9))
    block(fore, "skin", elbow, (2.2, 2.2, 2.2))
    limb(fore, "skin", elbow, wrist, 2.5, 1.8)
    # a gold armlet, a vambrace and a bracelet
    for a, b, share, width, reach in ((shoulder, elbow, 0.55, 3.1, 0.07), (elbow, wrist, 0.68, 2.6, 0.2),
                                      (elbow, wrist, 0.95, 2.2, 0.05)):
        near = [p + (q - p) * (share - reach) for p, q in zip(a, b)]
        far = [p + (q - p) * (share + reach) for p, q in zip(a, b)]
        bone(part if a == shoulder else fore, "gold", near, far, width, width, 0.0)
    limb(fore, "skin", wrist, fingers, 1.9, 1.1, 2)


def arms():
    # right: elbow bent, forearm laid across the small of her back
    arm("right", (6.2, 35.6, 0.2), (7.9, 29.4, 2.6), (1.6, 28.6, 4.1), (-1.0, 28.2, 4.1))
    # left: hanging easy, a little clear of the skirt
    arm("left", (-6.2, 35.6, 0.0), (-8.4, 29.0, 0.2), (-10.0, 22.8, -1.6), (-10.6, 19.6, -2.4))


def leg(side, hip, knee, ankle, toe):
    thigh, part = side + "_leg", side + "_shin"
    JOINTS[thigh], JOINTS[part] = hip, knee
    limb(thigh, "skin", hip, knee, 4.1, 2.7)
    block(part, "skin", knee, (2.6, 2.6, 2.6))
    limb(part, "skin", knee, ankle, 2.9, 1.8, 4)
    # sandals laced up the shin
    for share in (0.55, 0.7, 0.85):
        at = [p + (q - p) * share for p, q in zip(knee, ankle)]
        near = [p + (q - p) * (share - 0.025) for p, q in zip(knee, ankle)]
        width = 3.3 - share * 1.2
        bone(part, "gold", near, at, width, width, 0.0)
    limb(part, "skin", ankle, toe, 2.0, 1.4, 2)
    middle = [(p + q) / 2 for p, q in zip(ankle, toe)]
    block(part, "gold", middle, (2.3, 0.7, 2.3))


def legs():
    # she stands on the left, drawn up on the ball of the foot
    leg("left", (-2.3, 24.0, 0.0), (-1.9, 12.8, -0.4), (-1.6, 2.8, 0.2), (-1.6, 0.5, -2.0))
    # the right is folded back at the knee and crosses behind the left, toes pointed
    leg("right", (2.3, 24.0, 0.0), (1.2, 13.6, -2.2), (-2.4, 9.6, 6.8), (-3.7, 7.7, 9.1))


# ---- wings: two a side, crossing behind her back. Solid feathers, one by one, gold along the top -----------
PICTURE_W, PICTURE_H = 16, 64  # one feather's painting, shared by every feather of its row
# the arm of a wing, as (along the wing, toward its upper side)
ARM = ((0.0, 0.0), (7.0, 3.6), (15.0, 5.6), (23.0, 5.0), (30.0, 2.4))
# the solid pieces of a feather from foot to tip: (where it starts and ends along the feather, share of the width)
PIECES = ((0.0, 0.2, 0.62), (0.2, 0.72, 1.0), (0.72, 0.86, 0.84), (0.86, 0.95, 0.6), (0.95, 1.0, 0.32))
# feathers hanging from the arm, the row underneath first:
# (how many, length against the flight feathers, half width, colour at the root, colour at the tip)
ROWS = ((17, 1.0, 1.5, (250, 251, 255), (178, 198, 240)),
        (15, 0.6, 1.35, (255, 255, 255), (206, 218, 248)),
        (14, 0.34, 1.15, (255, 255, 255), (232, 237, 252)))
# root (on the far side of her spine, so the wings cross), the way the wing points, size, depth, sweep
WINGS = (((-3.0, 27.0), 40.0, 1.22, 3.6, 14),  # climbing
         ((-3.0, 40.0), -46.0, 1.05, 4.5, 20))  # falling


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


def along(points, share):
    """The spot this far along a chain of points."""
    step = min(int(share * (len(points) - 1)), len(points) - 2)
    rest = share * (len(points) - 1) - step
    return [p + (q - p) * rest for p, q in zip(points[step], points[step + 1])]


def placed(root, heading, size, point):
    """A point given along and across the wing, where it lies behind her."""
    c, s_ = math.cos(math.radians(heading)), math.sin(math.radians(heading))
    u, v = point[0] * size, point[1] * size
    return (root[0] + u * c - v * s_, root[1] + u * s_ + v * c)


def feather_picture(near, far, gilded):
    """One feather laid out straight, foot at the top: quill, a shaded half, slanting barbs and a darker rim."""
    rows = []
    for row in range(PICTURE_H):
        t = (row + 0.5) / PICTURE_H
        line = []
        for column in range(PICTURE_W):
            u = (column + 0.5) / PICTURE_W * 2 - 1
            colour = mix(near, far, t ** 1.7)
            if u < -0.3:
                colour = mix(colour, (178, 192, 230), 0.45)
            if (row + abs(u) * 9) % 7 < 1.2 and t > 0.25:
                colour = mix(colour, (170, 184, 226), 0.4)
            if gilded and t > 0.8:
                colour = mix(colour, (222, 178, 76), (t - 0.8) / 0.14)
            if abs(u) > 0.78:
                colour = mix(colour, (132, 146, 192), 0.55)
            line.append(bytes(colour) + b"\xff")
        rows.append(line)
    return {"rows": rows}


def plumage(root, heading, size):
    """Every feather of a wing, flat behind her: (foot, direction, length, half width, row)."""
    out = []
    for row, (count, scale, half, *_) in enumerate(ROWS):
        for i in range(count):
            share = i / (count - 1)
            base = along(ARM, share * 0.97)
            # hanging straight down at the body, swinging round to point along the wing at its end
            swing = math.radians(-8 + 90 * share ** 1.5)
            length = scale * (6.0 + 9.0 * math.sin(math.pi * min(1.0, share * 0.75 + 0.12)))
            tip = (base[0] + math.sin(swing) * length, base[1] - math.cos(swing) * length)
            a, b = placed(root, heading, size, base), placed(root, heading, size, tip)
            reach = math.dist(a, b)
            out.append((a, ((b[0] - a[0]) / reach, (b[1] - a[1]) / reach), reach, half * size, row, i))
    return out


def turned_back(vector, sweep):
    """A direction (or an offset from the wing's root) swung back about the upright axis."""
    c, s_ = math.cos(math.radians(sweep)), math.sin(math.radians(sweep))
    x, y, z = vector
    return [x * c - z * s_, y, x * s_ + z * c]


def solid_feather(part, side, root, depth, sweep, spot, heading, length, half, offset, picture, quill):
    """A feather as a stack of thin slabs, rounded toward its tip and tilted to lie over the next one."""
    tilt = math.radians(16)
    up = [-heading[0], -heading[1], 0.0]  # the box's own up runs from the tip back to the foot
    flat = [up[1], -up[0], 0.0]
    front = [-flat[0] * math.sin(tilt), -flat[1] * math.sin(tilt), -math.cos(tilt)]
    up = turned_back(up, sweep)
    front = turned_back(front, sweep)
    up[0] *= side
    front[0] *= side
    out = [-c for c in front]
    degrees = angles(cross(up, out), up, out)

    def where(t, proud):
        local = turned_back((spot[0] + heading[0] * length * t - root[0],
                             spot[1] + heading[1] * length * t - root[1], offset), sweep)
        local[0] += front[0] * side * proud
        local[2] += front[2] * proud
        return [side * (root[0] + local[0]), root[1] + local[1], depth + local[2]]

    for start, end, share in PIECES:
        PARTS[part].append({"material": "plume", "picture": picture, "span": (start, end, share),
                            "size": (2 * half * share, length * (end - start) + 0.12, 0.45),
                            "centre": where((start + end) / 2, 0.0), "rotation": degrees})
    if quill:
        for face in (-0.3, 0.3):
            block(part, "gold", where(0.45, face), (0.22, length * 0.66, 0.2), degrees)


def wings():
    pictures = [feather_picture(near, far, scale == 1.0) for _, scale, _, near, far in ROWS]
    for root, heading, size, depth, sweep in WINGS:
        arm = [placed(root, heading, size, along(ARM, i / 20)) for i in range(21)]
        kind = "wing" if heading > 0 else "lowwing"
        for side, part in ((1, "right_" + kind), (-1, "left_" + kind)):
            z = depth + 0.12 * side  # the two sides pass through each other without flickering
            JOINTS[part] = (side * root[0], root[1], z)
            for spot, direction, length, half, row, i in plumage(root, heading, size):
                # the long feathers in the middle, the shorter rows standing out in front of them and behind
                offsets = (0.0,) if row == 0 else (-0.42 * row, 0.42 * row)
                for offset in offsets:
                    solid_feather(part, side, root, z, sweep, spot, direction, length, half,
                                  offset + 0.07 * (i % 3 - 1), pictures[row], row < 2)
            for i, (a, b) in enumerate(zip(arm, arm[1:])):
                wide = 1.5 - 0.8 * i / len(arm)
                bone(part, "gold", swept(side, root, a, z, sweep), swept(side, root, b, z, sweep), wide, 2.0, 0.2)


def swept(side, root, point, z, sweep):
    """Where a point of a wing's sheet ends up once the sheet is swept back."""
    origin, turn = side * root[0], math.radians(-side * sweep)
    away = side * point[0] - origin
    return [origin + away * math.cos(turn), point[1], z - away * math.sin(turn)]


# ---- texture and file ---------------------------------------------------------------------------------------
def paint(shapes):
    """One patch per face, speckled from its material's colours, packed in shelves onto one sheet."""
    jobs = []
    pictures = {}
    for shape in shapes:
        if shape["material"] == "plume":
            picture = shape["picture"]
            pictures[id(picture)] = picture
            continue
        for name in FACES:
            points, _ = corners(name, shape["from"], shape["to"])
            w = max(1, math.ceil(math.dist(points[0], points[3]) - 0.01))
            h = max(1, math.ceil(math.dist(points[0], points[1]) - 0.01))
            jobs.append((h, w, shape, name))
    for picture in pictures.values():
        jobs.append((len(picture["rows"]), len(picture["rows"][0]), picture, None))
    jobs.sort(key=lambda job: (-job[0], -job[1]))
    rows = [[bytes(4)] * SHEET for _ in range(SHEET)]
    x = y = shelf = 0
    for h, w, shape, name in jobs:
        if x + w > SHEET:
            x, y, shelf = 0, y + shelf, 0
        if y + h > SHEET:
            raise SystemExit("Model texture is full, raise SHEET")
        if name is None:  # a wing's picture, copied as painted
            for row in range(h):
                rows[y + row][x:x + w] = shape["rows"][row]
            shape["uv"] = [x, y, x + w, y + h]
            x, shelf = x + w, max(shelf, h)
            continue
        colours = PALETTE[shape["material"]]
        for row in range(h):
            for column in range(w):
                if shape["material"] in ("feather", "covert"):  # a quill down the middle, paler edges
                    index = 0 if w > 2 and column == w // 2 else 1 + (rng.random() > 0.6)
                elif shape["material"] == "hair":  # strands
                    index = (column * 7 + (row // 4)) % len(colours)
                else:
                    index = rng.randrange(len(colours))
                rows[y + row][x + column] = bytes(colours[min(index, len(colours) - 1)]) + b"\xff"
        shape.setdefault("faces", {})[name] = {"uv": [x, y, x + w, y + h], "texture": 0}
        x, shelf = x + w, max(shelf, h)
    for shape in shapes:
        if shape["material"] != "plume":
            continue
        u0, v0 = shape["picture"]["uv"][:2]
        t0, t1, share = shape["span"]
        middle = u0 + PICTURE_W / 2
        face = [middle - PICTURE_W / 2 * share, v0 + PICTURE_H * t0, middle + PICTURE_W / 2 * share,
                v0 + PICTURE_H * t1]
        rim = [u0, face[1], u0 + 1, face[3]]  # the dark edge of the painting, for the thin sides
        shape["faces"] = {name: {"uv": face if name in ("north", "south") else rim, "texture": 0}
                          for name in FACES}
        # slab ends inside a feather are never seen: leaving them out keeps the model light
        for name, buried in (("up", t0 > 0.0), ("down", t1 < 1.0)):
            if buried:
                shape["faces"][name] = {"uv": [0, 0, 0, 0], "texture": None}
        shape["from"] = [c - d / 2 for c, d in zip(shape["centre"], shape["size"])]
        shape["to"] = [c + d / 2 for c, d in zip(shape["centre"], shape["size"])]
        shape["origin"] = shape["centre"]

    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "sheet.png"
        write_png(png, rows)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


def main():
    head()
    body()
    arms()
    legs()
    wings()
    write("seraph")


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
    (ROOT / f"models/rodovia/{name}.bbmodel").write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(elements)} cubes")


if __name__ == "__main__":
    main()
