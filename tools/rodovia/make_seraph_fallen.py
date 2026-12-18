"""Builds the Blockbench model of Seraph fallen: starved thin, her wings broken and the feathers over her eyes gone.
She weeps blood, her hands have turned to red claws and what is left of her dress hangs in soaked strips. Run from the
project folder:
    python tools/rodovia/make_seraph_fallen.py

Writes seraphfallen.bbmodel with the same parts as make_seraph.py, so the game moves her by them. She stands straight
in it: the game hunches her. Run the converter after:
    python tools/shared/convert_bbmodel.py models/rodovia/seraphfallen.bbmodel seraphfallen
"""
import math, random

from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
import make_seraph as m

# the colour has gone out of her
m.PALETTE["skin"] = [(214, 190, 188), (222, 199, 195), (229, 208, 202)]
m.PALETTE["hollow"] = [(166, 128, 136), (178, 142, 148)]  # the shadows between her bones
m.PALETTE["lips"] = [(128, 58, 70), (142, 66, 76)]
m.PALETTE["blood"] = [(104, 4, 10), (132, 8, 14), (164, 14, 20)]
m.PALETTE["fresh"] = [(186, 18, 24), (208, 30, 34)]  # still wet
m.PALETTE["dark"] = [(52, 2, 6), (70, 4, 8)]
m.PALETTE["bone"] = [(206, 194, 170), (222, 212, 190), (178, 150, 130)]
# cloth gone grey, then soaked through: clean at the top, black with it at the hem
m.PALETTE["rag"] = [(208, 204, 208), (198, 193, 200), (188, 182, 190)]
m.PALETTE["stained"] = [(154, 82, 88), (144, 64, 70), (132, 48, 54)]
m.PALETTE["soaked"] = [(100, 8, 14), (88, 6, 12), (76, 4, 10)]
m.PALETTE["tarnish"] = [(112, 84, 34), (146, 110, 42), (178, 138, 56), (96, 20, 20)]

splash = random.Random(7)


def seam(part, material, a, b, width, depth=0.2):
    """A thin line lying on her: a cut, a vein, a run of blood."""
    m.bone(part, material, a, b, width, depth, 0.15)


def trickle(part, x, top, bottom, z, width=0.3):
    """Blood running straight down, wandering a little, ending in a bead."""
    at = (x, top, z)
    steps = max(2, int((top - bottom) / 1.6))
    for i in range(steps):
        nxt = (x + splash.uniform(-0.22, 0.22), top - (top - bottom) * (i + 1) / steps, z)
        seam(part, "blood", at, nxt, width * (1.0 - 0.35 * i / steps))
        at = nxt
    m.block(part, "fresh", (at[0], at[1] - 0.15, z), (width + 0.12, width + 0.2, 0.24))


# ---- head ----------------------------------------------------------------------------------------------------
def face():
    # no feathers over her eyes now: shut, sunken and weeping
    feathers, m.eye_feather = m.eye_feather, lambda *args: None
    m.head()
    m.eye_feather = feathers
    m.PARTS["eyes"].clear()
    # her long fall of hair is torn off ragged, and what hung at her sides with it
    del m.PARTS["hair"][1:]
    m.PARTS["locks"].clear()
    for side in (-1, 1):
        m.block("head", "hollow", (side * 1.7, 43.3, -3.22), (2.3, 1.3, 0.2), (0, 0, side * 6))
        m.block("head", "dark", (side * 1.7, 43.3, -3.34), (1.8, 0.4, 0.2), (0, 0, side * 8))
        m.block("head", "fresh", (side * 1.7, 42.98, -3.36), (1.5, 0.3, 0.2), (0, 0, side * 8))
        # three runs from each eye, one of them to the chin and over it
        seam("head", "blood", (side * 1.45, 42.9, -3.38), (side * 1.25, 41.0, -3.38), 0.55)
        seam("head", "blood", (side * 1.25, 41.0, -3.38), (side * 1.5, 39.1, -3.1), 0.38)
        seam("head", "dark", (side * 2.05, 43.0, -3.37), (side * 2.35, 40.9, -3.37), 0.28)
        seam("head", "blood", (side * 2.35, 40.9, -3.37), (side * 2.1, 40.0, -3.35), 0.2)
        seam("head", "fresh", (side * 0.95, 42.8, -3.4), (side * 0.85, 41.8, -3.4), 0.22)
        # hollow cheeks under sharp bones
        seam("head", "hollow", (side * 3.05, 42.0, -3.21), (side * 1.9, 40.2, -3.21), 0.7)
        # black veins spreading from the eyes
        for a, b in (((2.6, 43.6), (3.15, 44.6)), ((2.7, 43.1), (3.15, 42.9)), ((2.2, 44.0), (2.3, 45.0))):
            seam("head", "dark", (side * a[0], a[1], -3.3), (side * b[0], b[1], -3.28), 0.16, 0.12)
    # blood from the corner of her mouth, and dripping off the chin
    seam("head", "blood", (0.7, 40.55, -3.4), (0.9, 39.1, -3.05), 0.35)
    m.block("head", "fresh", (0.9, 38.75, -3.0), (0.35, 0.6, 0.3))
    # the circlet is broken: one half hangs
    m.block("head", "tarnish", (-2.3, 45.5, -3.6), (1.8, 0.35, 0.25), (0, 0, 24))
    # matted strands: some across her face, the rest ragged down her back
    for x, end, width in ((-2.9, 37.4, 0.75), (-2.3, 40.6, 0.35), (2.75, 35.8, 0.65), (0.5, 44.2, 0.3)):
        m.bone("locks", "hair", (x * 0.8, 46.2, -3.55), (x * 1.12, end, -3.75), width, 0.35)
        m.block("locks", "dark", (x * 1.12, end - 0.2, -3.75), (width * 0.9, 0.7, 0.4))
    for side in (-1, 1):
        m.bone("locks", "hair", (side * 3.4, 44.0, -2.2), (side * 4.0, 35.5 - side, -2.4), 0.7, 0.6)
    for i in range(13):
        x = -3.3 + i * 0.55
        bottom = splash.uniform(29.5, 39.0)
        z = 3.25 + (i % 3) * 0.28
        m.bone("hair", "hair", (x * 0.92, 41.0, z), (x * 1.2, bottom, z + 0.5), splash.uniform(0.45, 0.85), 0.35)
        if i % 3 == 1:
            m.block("hair", "dark", (x * 1.2, bottom - 0.3, z + 0.5), (0.5, 0.9, 0.4))
    # thinner than she was: draw the whole head in
    for part in ("head", "hair", "locks"):
        for shape in m.PARTS[part]:
            for key in ("from", "to", "origin"):
                shape[key] = [shape[key][0] * 0.92, shape[key][1], shape[key][2]]


# ---- body ----------------------------------------------------------------------------------------------------
def chest():
    m.block("body", "skin", (0.0, 38.2, -0.1), (2.1, 2.6, 2.1))  # thin neck
    for side in (-1, 1):
        seam("body", "hollow", (side * 0.8, 39.2, -1.17), (side * 0.25, 37.1, -1.17), 0.25)
    # what is left of the collar, snapped at the front
    for side in (-1, 1):
        m.block("body", "tarnish", (side * 1.35, 37.2, -0.2), (1.2, 0.7, 2.7), (0, 0, side * -9))
    m.block("body", "tarnish", (0.0, 37.2, 1.1), (1.7, 0.7, 0.6))
    # shoulders, ribcage, a waist with nothing to it, and the hips
    m.block("body", "skin", (0.0, 35.7, 0.0), (8.2, 2.0, 3.0))
    m.block("body", "skin", (0.0, 33.6, 0.0), (6.4, 2.6, 3.4))
    m.block("body", "skin", (0.0, 31.4, 0.0), (5.4, 2.0, 3.0))
    m.block("body", "hollow", (0.0, 29.4, 0.2), (3.5, 2.4, 2.2))
    m.block("body", "skin", (0.0, 27.5, 0.1), (4.4, 1.8, 2.8))
    m.block("body", "skin", (0.0, 25.4, 0.0), (6.2, 2.8, 3.6))
    for side in (-1, 1):
        # collarbones and the hollow under each
        seam("body", "hollow", (side * 0.3, 36.1, -1.56), (side * 3.5, 36.4, -1.56), 0.8)
        m.bone("body", "skin", (side * 0.3, 36.45, -1.6), (side * 3.7, 36.85, -1.55), 0.45, 0.35)
        # ribs showing down her front and sides
        for i, y in enumerate((31.9, 30.9, 29.95)):
            seam("body", "hollow", (side * 0.55, y - 0.35, -1.56), (side * (2.65 - i * 0.2), y + 0.35, -1.56), 0.28)
            m.bone("body", "skin", (side * 0.5, y, -1.5), (side * (2.75 - i * 0.2), y + 0.65, -1.45), 0.4, 0.3)
            seam("body", "hollow", (side * 2.72, y + 0.2, -1.2), (side * 2.72, y - 0.2, 1.3), 0.25)
        # hip bones
        m.bone("body", "skin", (side * 2.9, 27.0, -1.75), (side * 1.5, 25.4, -1.95), 0.6, 0.35)
    seam("body", "hollow", (0.0, 30.6, -1.55), (0.0, 27.2, -1.45), 0.25)
    # the bodice: still across her chest, torn into points below, one strap snapped
    m.block("body", "rag", (0.0, 34.15, -1.75), (6.6, 3.1, 0.4))
    for side in (-1, 1):
        m.block("body", "rag", (side * 3.25, 34.15, -0.1), (0.4, 2.7, 3.5))
    m.block("body", "rag", (0.0, 34.15, 1.75), (6.6, 2.7, 0.35))
    m.block("body", "stained", (0.1, 32.75, -1.92), (6.7, 0.7, 0.3), (0, 0, -3))
    m.block("body", "stained", (-1.5, 34.6, -1.98), (1.7, 1.5, 0.2), (0, 0, 18))
    for x, top, length, turn in ((2.6, 32.6, 2.4, -10), (1.0, 32.5, 1.2, 6), (-1.2, 32.4, 1.8, 14), (-2.8, 32.6, 3.0, 4)):
        m.block("body", "stained", (x, top - length / 2, -1.85), (0.75, length, 0.25), (0, 0, turn))
    m.bone("body", "rag", (2.6, 35.6, -1.8), (3.0, 37.0, -1.2), 0.7, 0.3)
    m.bone("body", "rag", (-2.9, 35.4, -2.05), (-4.0, 32.2, -2.2), 0.6, 0.25)
    # corset lacing, burst
    for a, b in (((-1.4, 33.2), (1.5, 32.2)), ((1.4, 33.3), (-0.4, 32.4)), ((-1.2, 32.1), (-2.4, 29.8))):
        seam("body", "tarnish", (a[0], a[1], -2.05), (b[0], b[1], -2.05), 0.22)
    # the great wound: a slash from her left shoulder down across the ribs
    cut = ((-3.3, 35.9), (-1.6, 34.6), (0.2, 33.4), (0.9, 31.7), (2.3, 30.3))
    for i, (a, b) in enumerate(zip(cut, cut[1:])):
        seam("body", "dark", (a[0], a[1], -2.04), (b[0], b[1], -2.04), 0.5)
        seam("body", "fresh", (a[0], a[1], -2.16), (b[0], b[1], -2.16), 0.2)
        if i % 2 == 0:
            trickle("body", b[0], b[1], b[1] - 2.6 - i, -2.0, 0.28)
    # claw marks over her belly
    for i in range(3):
        seam("body", "blood", (-2.0 + i * 0.6, 28.9, -1.5), (-0.6 + i * 0.6, 26.6, -1.68), 0.2)
    # blood down her throat and between the ribs
    for x, top, bottom, z in ((0.55, 39.0, 36.4, -1.2), (-0.4, 37.6, 35.0, -1.65), (1.3, 36.0, 34.6, -2.0),
                              (-0.9, 30.6, 26.6, -1.62), (1.8, 29.6, 24.6, -1.95)):
        trickle("body", x, top, bottom, z, 0.32)
    for x, y, size in ((-1.6, 35.6, 0.6), (2.6, 36.0, 0.45), (1.9, 31.4, 0.5), (-2.3, 30.2, 0.4)):
        m.block("body", "blood", (x, y, -1.75), (size, size * 1.3, 0.2), (0, 0, 25))


def back():
    for i in range(9):  # her spine
        y = 35.8 - i * 1.1
        depth = 1.75 if y > 30.5 else 1.45
        m.block("body", "hollow", (0.0, y, depth - 0.1), (1.0, 0.9, 0.3))
        m.block("body", "skin", (0.0, y + 0.1, depth + 0.1), (0.55, 0.55, 0.4), (0, 0, 45))
    for side in (-1, 1):
        # shoulder blades
        m.bone("body", "skin", (side * 3.5, 36.0, 1.6), (side * 1.5, 32.6, 1.8), 1.1, 0.5)
        # where the wings tear out of her back: gaping wounds round their roots
        m.bone("body", "dark", (side * 0.9, 36.3, 1.95), (side * 2.9, 31.4, 1.95), 1.5, 0.35)
        m.bone("body", "fresh", (side * 1.1, 35.9, 2.1), (side * 2.7, 31.9, 2.1), 0.55, 0.3)
        # quills left in the flesh
        for share, reach in ((0.35, 1.8), (0.7, 1.2), (0.95, 0.9)):
            at = (side * (0.9 + 2.0 * share), 36.3 - 4.9 * share, 2.0)
            end = (at[0] + side * reach * 0.6, at[1] + reach * 0.3, at[2] + reach)
            m.bone("body", "bone", at, end, 0.22, 0.22)
            m.block("body", "blood", at, (0.55, 0.55, 0.5))
        for x, top, length in ((0.8, 33.0, 7.0), (2.0, 31.6, 4.2), (2.7, 32.0, 6.0)):
            trickle("body", side * x, top, top - length, 1.85 if top > 30.5 else 1.6, 0.34)
    # a last feather, stuck to her
    m.bone("body", "rag", (-1.0, 30.6, 1.75), (-2.4, 27.8, 2.0), 0.9, 0.15)
    seam("body", "blood", (-1.2, 30.2, 1.9), (-2.2, 28.3, 2.1), 0.2)


# ---- what is left of her wings -------------------------------------------------------------------------------
def ragged_feather(near, far, notches):
    """A dirty feather, red toward its tip, with bites torn out of its edges."""
    rows = []
    for row in range(m.PICTURE_H):
        t = (row + 0.5) / m.PICTURE_H
        line = []
        for column in range(m.PICTURE_W):
            u = (column + 0.5) / m.PICTURE_W * 2 - 1
            colour = m.mix(near, far, (t - 0.25) / 0.6)
            if (row + abs(u) * 9) % 7 < 1.2 and t > 0.2:
                colour = m.mix(colour, (96, 62, 74), 0.4)
            if abs(u) < 0.14:  # the quill
                colour = m.mix(colour, (86, 52, 56), 0.5)
            elif abs(u) > 0.76:
                colour = m.mix(colour, (78, 40, 48), 0.5)
            torn = column > 0 and any(abs(row - at - abs(u) * 6) < 2.5 and u * hand > 0.25
                                      for at, hand in notches)
            line.append(bytes(colour) + (b"\x00" if torn else b"\xff"))
        rows.append(line)
    return {"rows": rows}


def wings():
    pictures = [ragged_feather((204, 200, 208), (116, 14, 22), ((20, 1), (44, -1))),
                ragged_feather((184, 176, 186), (84, 6, 14), ((30, -1), (34, 1), (52, 1))),
                ragged_feather((160, 120, 128), (66, 4, 10), ((14, -1), (40, 1)))]

    def feathers(part, side, a, b, hung):
        """Feathers hanging off the bone from a to b: (how far along it, lean, length, half width)."""
        for i, (share, lean, length, half) in enumerate(hung):
            spot = (a[0] + (b[0] - a[0]) * share, a[1] + (b[1] - a[1]) * share)
            heading = (math.sin(math.radians(lean)), -math.cos(math.radians(lean)))
            depth = a[2] + (b[2] - a[2]) * share
            m.solid_feather(part, side, (0.0, 0.0), depth, 0, spot, heading, length, half, 0.3 * (i % 3) - 0.3, pictures[i % 3], False)

    def span(part, side, a, b, wide, material="skin"):
        m.bone(part, material, (side * a[0], a[1], a[2]), (side * b[0], b[1], b[2]), wide, wide)

    def break_at(part, side, at):
        """Torn flesh round a snapped end, with splinters standing out of it and blood running off."""
        x, y, z = side * at[0], at[1], at[2]
        m.block(part, "blood", (x, y, z), (1.5, 1.5, 1.5), (20, 30, 45))
        for dx, dy, dz in ((1.7, 1.2, 0.3), (0.5, 2.0, -0.3), (1.9, -0.2, 0.6)):
            m.bone(part, "bone", (x, y, z), (x + side * dx, y + dy, z + dz), 0.3, 0.3)
        trickle(part, x, y - 0.6, y - 4.2, z + 0.2, 0.32)

    # her right wing still has its reach, but snaps at the joint and the end of it hangs straight down
    part, side = "right_wing", 1
    root, joint, wrist, end = (1.6, 34.6, 2.3), (9.5, 42.5, 4.6), (13.0, 33.0, 5.0), (12.2, 24.5, 5.2)
    m.JOINTS[part] = root
    span(part, side, root, joint, 1.3)
    span(part, side, joint, wrist, 0.9, "blood")
    span(part, side, wrist, end, 0.55, "bone")
    feathers(part, side, root, joint, ((0.35, 8, 9.0, 1.3), (0.55, 16, 11.5, 1.4), (0.78, 30, 8.0, 1.2),
                                       (0.95, 62, 7.0, 1.1)))
    feathers(part, side, joint, wrist, ((0.25, 20, 6.5, 1.0), (0.7, -4, 13.0, 1.5), (0.95, 10, 12.0, 1.4)))
    feathers(part, side, wrist, end, ((0.35, 26, 8.5, 1.1), (0.85, 2, 9.5, 1.0)))
    break_at(part, side, joint)

    # her left is torn off short: a stub of bone, a few feathers, and one swinging by a thread of flesh
    part, side = "left_wing", -1
    root, joint, stub = (1.6, 34.6, 2.3), (8.0, 39.0, 4.4), (11.0, 37.2, 5.2)
    m.JOINTS[part] = (-root[0], root[1], root[2])
    span(part, side, root, joint, 1.25)
    span(part, side, joint, stub, 0.6, "bone")
    feathers(part, side, root, joint, ((0.3, 4, 8.0, 1.2), (0.55, 12, 12.5, 1.45), (0.75, -6, 7.0, 1.1),
                                       (0.98, 24, 10.5, 1.3)))
    break_at(part, side, stub)
    seam(part, "blood", (-stub[0], stub[1] - 0.5, stub[2]), (-stub[0] - 0.4, 30.5, stub[2]), 0.18)
    feathers(part, side, (stub[0] + 0.4, 30.8, stub[2]), (stub[0] + 0.4, 30.8, stub[2]), ((0.0, 14, 6.5, 1.0),))


# ---- what is left of the dress -------------------------------------------------------------------------------
def strip(turn, top, hem, width, flare):
    """A torn length of skirt in three pieces, soaked darker toward its ragged end."""
    side, ahead = math.sin(turn), math.cos(turn)

    def spot(share):
        y = top + (hem - top) * share
        out = 1.0 + flare * share
        return (side * 3.35 * out, y, -ahead * 2.15 * out)

    degrees = (math.degrees(math.atan2(flare * 2.6, top - hem)), -math.degrees(turn), 0)

    def cloth(material, start, end, wide, shift=0.0):
        a, b = spot(start), spot(end)
        centre = [(p + q) / 2 for p, q in zip(a, b)]
        centre[0] += math.cos(turn) * shift
        centre[2] += math.sin(turn) * shift
        m.block("skirt", material, centre, (wide, math.dist(a, b) + 0.15, 0.3), degrees)

    upper = "rag" if splash.random() < 0.65 else "stained"
    cloth(upper, 0.0, 0.45, width)
    cloth("stained", 0.45, 0.75, width * 0.82, splash.uniform(-0.2, 0.2))
    cloth("soaked", 0.75, 0.92, width * 0.55, splash.uniform(-0.35, 0.35))
    cloth("soaked", 0.92, 1.0, width * 0.22, splash.uniform(-0.45, 0.45))


def skirt():
    for i in range(20):
        turn = math.tau * (i + 0.5) / 20
        ahead = math.cos(turn)
        if ahead > 0.9:  # split up the front
            continue
        # short at the front, trailing behind
        hem = 17.0 - 7.0 * max(0.0, -ahead) + splash.uniform(-3.0, 3.5)
        strip(turn, 26.2, hem, 1.35, 0.55)
    for i in range(14):  # a shorter ragged layer over it
        turn = math.tau * i / 14 + 0.11
        if math.cos(turn) > 0.93:
            continue
        strip(turn, 26.8, splash.uniform(19.5, 23.5), 1.5, 0.45)
    # the belt, broken and slung crooked
    for x, y, z, wide, turn, tip in ((0.0, 26.1, -2.35, 4.8, 0, -9), (0.0, 26.5, 2.35, 6.0, 0, 0),
                                     (-3.45, 26.7, 0.0, 4.6, 90, 4), (3.45, 25.7, 0.0, 4.6, 90, -4)):
        m.block("skirt", "tarnish", (x, y, z), (wide, 0.8, 0.4), (0, turn, tip))
    m.block("skirt", "gem", (0.3, 26.1, -2.65), (0.9, 1.0, 0.4), (0, 0, 40))
    # a torn length of her sash, and the chain of beads hanging loose
    m.bone("skirt", "stained", (0.6, 25.8, -2.6), (1.1, 19.5, -3.5), 1.5, 0.25)
    m.bone("skirt", "soaked", (1.1, 19.5, -3.5), (0.7, 16.0, -3.9), 0.9, 0.25)
    for i in range(9):
        at = (-3.5 - 0.06 * i, 26.2 - i * 0.85, -1.2 - 0.12 * i)
        m.block("skirt", "tarnish", at, (0.4, 0.4, 0.4), (0, 0, 45))
    m.block("skirt", "gem", (-4.05, 18.4, -2.3), (0.7, 1.0, 0.4))
    for side in (-1, 1):  # two long tatters behind
        m.bone("ribbons", "stained", (side * 1.0, 27.0, 2.6), (side * 3.0, 18.0, 5.2), 1.1, 0.25)
        m.bone("ribbons", "soaked", (side * 3.0, 18.0, 5.2), (side * (3.0 + side), 12.0 - side * 2, 6.2), 0.55, 0.25)


# ---- limbs ---------------------------------------------------------------------------------------------------
def arm(side, outward):
    part, fore = side + "_arm", side + "_forearm"
    shoulder, elbow = (outward * 4.8, 35.4, 0.0), (outward * 6.5, 28.8, 0.1)
    wrist, knuckle = (outward * 7.4, 22.4, -0.6), (outward * 7.65, 20.4, -0.9)
    m.JOINTS[part], m.JOINTS[fore] = shoulder, elbow
    m.block(part, "skin", shoulder, (2.1, 2.0, 2.2))
    m.limb(part, "skin", shoulder, elbow, 1.85, 1.35)
    m.block(fore, "skin", elbow, (1.6, 1.6, 1.6))
    m.block(fore, "hollow", (elbow[0], elbow[1], elbow[2] + 0.75), (0.9, 0.9, 0.3))
    m.limb(fore, "skin", elbow, wrist, 1.6, 1.0)

    def on(a, b, share):
        return tuple(p + (q - p) * share for p, q in zip(a, b))

    # the arm red to the elbow, unevenly, with veins crawling on up to the shoulder
    m.limb(fore, "blood", on(elbow, wrist, 0.6), wrist, 1.45, 1.15, 2)
    for x, share in ((-0.35, 0.25), (0.3, 0.42), (0.05, 0.1)):
        start, end = on(elbow, wrist, share), on(elbow, wrist, 0.65)
        seam(fore, "blood", (start[0] + x, start[1], start[2] - 0.8), (end[0], end[1], end[2] - 0.72), 0.25)
    for a, b in (((0.2, 0.95), (-0.2, 0.55)), ((-0.2, 0.55), (0.25, 0.2))):
        p, q = on(shoulder, elbow, a[1]), on(shoulder, elbow, b[1])
        seam(part, "dark", (p[0] + a[0], p[1], p[2] - 0.92), (q[0] + b[0], q[1], q[2] - 0.92), 0.18, 0.12)
    # a long hand: a narrow palm, four clawed fingers and a thumb
    m.limb(fore, "blood", wrist, knuckle, 1.25, 1.35, 2)
    for i, (spread, length) in enumerate(((-0.55, 1.9), (-0.18, 2.4), (0.2, 2.3), (0.56, 1.7))):
        base = (knuckle[0] + spread, knuckle[1] + 0.15, knuckle[2])
        joint = (base[0] + spread * 0.35, base[1] - length * 0.6, base[2] - 0.35)
        claw = (joint[0] + spread * 0.15, joint[1] - length * 0.55, joint[2] - 0.75)
        m.bone(fore, "blood", base, joint, 0.33, 0.36, 0.1)
        m.bone(fore, "dark", joint, claw, 0.22, 0.24, 0.1)
        if i % 2:
            m.block(fore, "fresh", (claw[0], claw[1] - 0.7, claw[2]), (0.22, 0.55, 0.22))
    thumb = (wrist[0] - outward * 0.7, wrist[1] - 0.7, wrist[2] - 0.4)
    tip = (thumb[0] - outward * 0.35, thumb[1] - 1.3, thumb[2] - 0.6)
    m.bone(fore, "blood", thumb, tip, 0.42, 0.45, 0.1)
    m.bone(fore, "dark", tip, (tip[0], tip[1] - 0.8, tip[2] - 0.55), 0.24, 0.24, 0.1)
    m.block(fore, "fresh", (knuckle[0], knuckle[1] - 3.9, knuckle[2] - 0.6), (0.3, 0.8, 0.3))
    return shoulder, elbow, wrist


def arms():
    # right: the last torn sleeve, and a soaked binding round the upper arm
    shoulder, elbow, wrist = arm("right", 1)
    m.block("right_arm", "rag", (4.95, 35.7, 0.0), (2.6, 1.8, 2.7), (0, 0, 8))
    for x, z, length in ((5.9, -1.0, 3.6), (6.0, 0.3, 4.8), (5.7, 1.2, 2.8)):
        m.bone("right_arm", "rag", (x, 35.4, z), (x + 0.9, 35.4 - length, z), 0.25, 0.9, 0.0)
        m.block("right_arm", "soaked", (x + 1.0, 35.0 - length, z), (0.3, 0.9, 0.55))
    for y, material, turn in ((32.3, "stained", 6), (31.5, "soaked", 22), (30.8, "stained", 10)):
        x = 4.8 + (35.4 - y) / 6.6 * 1.7
        m.block("right_arm", material, (x, y, 0.05), (2.05, 0.7, 2.05), (0, 0, turn))
    # left: bare but for a cracked armlet and half a vambrace, a gash across it
    arm("left", -1)
    m.block("left_arm", "tarnish", (-5.55, 32.4, 0.0), (2.05, 0.8, 2.05), (0, 0, -14))
    m.block("left_forearm", "tarnish", (-7.1, 24.9, -0.75), (1.55, 2.6, 0.45), (0, 0, -8))
    seam("left_arm", "dark", (-4.6, 34.0, -1.05), (-6.2, 31.4, -0.95), 0.55)
    seam("left_arm", "fresh", (-4.75, 33.7, -1.15), (-6.05, 31.6, -1.05), 0.22)
    trickle("left_forearm", -6.7, 28.4, 24.4, -1.0, 0.28)


def leg(side, outward):
    thigh, part = side + "_leg", side + "_shin"
    hip, knee = (outward * 1.85, 24.0, 0.0), (outward * 2.2, 12.8, -0.2)
    ankle, toe = (outward * 2.5, 2.6, 0.2), (outward * 2.8, 0.5, -2.0)
    m.JOINTS[thigh], m.JOINTS[part] = hip, knee
    m.limb(thigh, "skin", hip, knee, 2.7, 1.75, 4)
    m.block(part, "skin", knee, (1.95, 1.95, 1.95))
    m.block(part, "hollow", (knee[0], knee[1] - 0.75, knee[2] - 0.9), (1.3, 0.35, 0.25))
    if outward < 0:  # one knee skinned raw
        for x, y, w, h in ((0.1, 0.1, 1.2, 0.7), (-0.35, -0.45, 0.6, 0.7), (0.45, 0.55, 0.45, 0.5)):
            m.block(part, "blood", (knee[0] + x, knee[1] + y, knee[2] - 1.02), (w, h, 0.2))
    m.limb(part, "skin", knee, ankle, 1.85, 1.15, 4)
    m.block(part, "skin", ankle, (1.35, 1.2, 1.35))
    m.limb(part, "skin", ankle, toe, 1.45, 1.1, 2)
    # bare feet in blood
    m.block(part, "blood", (toe[0], 0.45, -1.7), (1.6, 0.9, 1.7))
    for x in (-0.5, 0.0, 0.5):
        m.block(part, "dark", (toe[0] + x, 0.3, -2.7), (0.35, 0.5, 0.7))
    return hip, knee, ankle


def legs():
    _, knee, ankle = leg("left", -1)
    # runs down the inside of her thighs and shins
    for x, top, bottom, z in ((-1.3, 23.0, 16.0, -1.38), (-2.3, 20.5, 14.2, -1.22), (-2.1, 11.5, 5.0, -1.06)):
        trickle("left_leg" if top > 13 else "left_shin", x, top, bottom, z, 0.34)
    for share in (0.5, 0.68):  # one sandal lace still holds
        at = [p + (q - p) * share for p, q in zip(knee, ankle)]
        m.block("left_shin", "tarnish", at, (1.85, 0.35, 1.85), (0, 0, -12 if share < 0.6 else 10))
    leg("right", 1)
    for x, top, bottom, z in ((1.6, 19.5, 13.6, -1.22), (2.3, 11.8, 2.8, -1.06)):
        trickle("right_leg" if top > 13 else "right_shin", x, top, bottom, z, 0.34)
    seam("right_leg", "dark", (1.2, 18.2, -1.3), (3.0, 16.6, -1.24), 0.6)
    seam("right_leg", "fresh", (1.35, 18.05, -1.4), (2.85, 16.75, -1.34), 0.22)
    for i, y in enumerate((8.6, 7.9, 7.1)):  # a binding on the shin
        m.block("right_shin", "stained" if i != 1 else "soaked", (2.4, y, 0.05), (1.75, 0.6, 1.75), (0, 0, 9 - i * 8))


def main():
    face()
    chest()
    back()
    wings()
    skirt()
    arms()
    legs()
    for part in [part for part, shapes in m.PARTS.items() if not shapes]:
        del m.PARTS[part]
    m.write("seraphfallen")


if __name__ == "__main__":
    main()
