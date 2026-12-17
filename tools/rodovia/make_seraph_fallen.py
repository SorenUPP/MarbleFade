"""Builds the Blockbench model of Seraph fallen: her wings and the feathers over her eyes are gone, she weeps blood,
her hands are red with it and her dress is stained. Run from the project folder:
    python tools/rodovia/make_seraph_fallen.py

Writes seraphfallen.bbmodel, built from the same shapes as make_seraph.py. She stands straight in it: the game
hunches her. Run the converter after:
    python tools/shared/convert_bbmodel.py models/rodovia/seraphfallen.bbmodel seraphfallen
"""
import random

from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
import make_seraph as m

m.PALETTE["blood"] = [(92, 4, 10), (128, 8, 14), (158, 14, 20)]
m.PALETTE["dark"] = [(52, 2, 6), (70, 4, 8)]
# white cloth soaked through in blotches
m.PALETTE["stained"] = [(214, 214, 222), (196, 196, 208), (170, 150, 160), (150, 40, 44), (118, 10, 16)]

splash = random.Random(7)


def stain(part, share):
    """Soaks some of a part's cloth."""
    for shape in m.PARTS[part]:
        if shape["material"] in ("gown", "shade", "feather", "covert") and splash.random() < share:
            shape["material"] = "stained"


def face():
    # no feathers over her eyes now: shut, red-rimmed, and weeping
    feathers, m.eye_feather = m.eye_feather, lambda *args: None
    m.head()
    m.eye_feather = feathers
    m.PARTS["eyes"].clear()
    # her long fall of hair is torn off ragged at the shoulders, which leaves her back bare
    del m.PARTS["hair"][1:]
    for x, bottom, width in ((-3.0, 36.0, 1.6), (-1.3, 38.0, 1.5), (0.2, 36.8, 1.4), (1.7, 38.4, 1.4),
                             (3.1, 35.4, 1.5)):
        m.bone("hair", "hair", (x * 0.9, 39.6, 3.3), (x * 1.15, bottom, 3.6), width, 0.8)
    for side in (-1, 1):
        m.block("head", "dark", (side * 1.7, 43.3, -3.3), (1.9, 0.45, 0.2), (0, 0, side * 6))
        m.block("head", "blood", (side * 1.7, 42.95, -3.27), (1.6, 0.35, 0.2))
        # two runs from each eye, the longer one to the chin
        m.bone("head", "blood", (side * 1.5, 42.9, -3.3), (side * 1.35, 41.0, -3.3), 0.55, 0.2)
        m.bone("head", "blood", (side * 1.35, 41.0, -3.3), (side * 1.55, 39.1, -3.05), 0.4, 0.2)
        m.bone("head", "blood", (side * 2.3, 43.0, -3.28), (side * 2.6, 40.8, -3.28), 0.3, 0.18)
    for x, y in ((-1.55, 38.3), (1.5, 37.8), (1.4, 38.7)):
        m.block("head", "blood", (x, y, -3.0), (0.35, 0.55, 0.25))


def wounds():
    # drops fallen from her chin onto the collar
    for x, y, size in ((-1.6, 36.2, 0.9), (1.4, 35.3, 0.7), (-0.7, 34.0, 0.5), (2.2, 33.2, 0.55)):
        m.block("body", "blood", (x, y, -3.05), (size, size * 1.3, 0.2), (0, 0, 20))
    # where the wings were torn out: two ragged gashes, running down her back
    for side in (-1, 1):
        m.bone("body", "dark", (side * 1.2, 36.4, 2.75), (side * 3.6, 31.8, 2.75), 1.3, 0.35)
        m.bone("body", "blood", (side * 1.0, 36.8, 2.9), (side * 3.9, 31.2, 2.9), 0.6, 0.3)
        # the broken quills left in them
        for share, reach in ((0.15, 2.2), (0.5, 1.5), (0.82, 1.0)):
            at = (side * (1.2 + 2.4 * share), 36.4 - 4.6 * share, 2.8)
            m.bone("body", "blood", at, (at[0] + side * reach * 0.7, at[1] + reach * 0.4, at[2] + reach), 0.45, 0.45)
        for x, top, length in ((1.6, 34.0, 5.5), (2.9, 31.8, 3.4), (3.4, 31.0, 6.0)):
            m.bone("body", "blood", (side * x, top, 2.85), (side * x * 0.95, top - length, 2.85), 0.35, 0.2)


def hand(side, shoulder, elbow, wrist, fingers):
    part = side + "_forearm"
    m.arm(side, shoulder, elbow, wrist, fingers)
    # the hand soaked, a little proud of the skin, and running up toward the elbow
    m.limb(part, "blood", wrist, fingers, 2.05, 1.25, 2)
    for share, width in ((0.62, 2.3), (0.86, 2.15)):
        at = [p + (q - p) * share for p, q in zip(elbow, wrist)]
        m.block(part, "blood", (at[0], at[1], at[2] - 0.9), (width * 0.6, 1.6, 0.5))
    # and dripping
    x, y, z = fingers
    for drop, size in ((0.9, 0.5), (2.2, 0.35)):
        m.block(part, "blood", (x, y - drop, z), (size, size * 1.8, size))


def main():
    face()
    m.body()
    stain("body", 0.25)
    stain("skirt", 0.3)
    wounds()
    # both arms loose at her sides
    hand("right", (6.2, 35.6, 0.0), (7.8, 29.0, 0.0), (8.7, 22.6, -0.6), (9.0, 19.2, -1.0))
    hand("left", (-6.2, 35.6, 0.0), (-7.8, 29.0, 0.0), (-8.7, 22.6, -0.6), (-9.0, 19.2, -1.0))
    # on both feet, a little apart
    m.leg("left", (-2.3, 24.0, 0.0), (-2.7, 12.8, -0.2), (-3.0, 2.8, 0.2), (-3.3, 0.5, -2.0))
    m.leg("right", (2.3, 24.0, 0.0), (2.7, 12.8, -0.2), (3.0, 2.8, 0.2), (3.3, 0.5, -2.0))
    for part in [part for part, shapes in m.PARTS.items() if not shapes]:
        del m.PARTS[part]
    m.write("seraphfallen")


if __name__ == "__main__":
    main()
