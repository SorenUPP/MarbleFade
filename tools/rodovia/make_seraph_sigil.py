"""Builds the Blockbench model of the circle Seraph lays on the ground: two parts lying flat that turn against each
other (a rim of rays and runes, and a star within rings), and a cage of great circles that swells into a dome over
them. Run from the project folder:
    python tools/rodovia/make_seraph_sigil.py

Writes seraphsigil.bbmodel. Change this script, not the result, or the next run overwrites your edit. It is 3.5
blocks in radius, and the game stretches it to the reach of the blast. Run the converter after:
    python tools/shared/convert_bbmodel.py models/rodovia/seraphsigil.bbmodel seraphsigil
"""
import base64, json, math, random, tempfile, uuid
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png
from make_seraph_halo import RUNES

ROOT = Path(__file__).resolve().parents[2]
FACES = ("north", "south", "east", "west", "up", "down")
# one stripe of the texture each
COLOURS = {"core": (255, 251, 220, 235), "gold": (255, 206, 56, 225), "deep": (228, 156, 30, 220),
           "glow": (255, 224, 110, 70)}
SIZE = 16
RADIUS = 56.0

rng = random.Random(21)
PARTS = {"outer": [], "inner": [], "orb": []}


def box(part, material, centre, size, turn=(0.0, 0.0, 0.0)):
    PARTS[part].append((material, centre, size, turn))


def flat(part, material, angle, radius, length, width, height=0.3):
    """A strip lying on the ground, this far out at this angle, its length running round the circle."""
    box(part, material, (radius * math.cos(angle), 0.0, radius * math.sin(angle)), (length, height, width),
        (0.0, -(math.degrees(angle) + 90.0), 0.0))


def ring(part, material, radius, width, pieces, height=0.3):
    for i in range(pieces):
        angle = math.tau * i / pieces
        flat(part, material, angle, radius, math.tau * radius / pieces + 0.3, width, height)


def line(part, material, a, b, width, height):
    """A straight stroke on the ground from a to b, both (x, z)."""
    middle = ((a[0] + b[0]) / 2, 0.0, (a[1] + b[1]) / 2)
    turn = math.degrees(math.atan2(-(b[1] - a[1]), b[0] - a[0]))
    box(part, material, middle, (math.dist(a, b), height, width), (0.0, turn, 0.0))


def rune(part, pattern, angle, radius, cell):
    out = (math.cos(angle), math.sin(angle))
    along = (math.sin(angle), -math.cos(angle))
    for row, text in enumerate(pattern):
        for column, mark in enumerate(text):
            if mark == "#":
                up, across = (2 - row) * cell, (column - 1) * cell
                box(part, "core", (out[0] * (radius + up) + along[0] * across, 0.0,
                                   out[1] * (radius + up) + along[1] * across), (cell, 0.45, cell),
                    (0.0, -(math.degrees(angle) - 90.0), 0.0))


def circle():
    ring("outer", "gold", RADIUS, 1.8, 72)
    ring("outer", "glow", RADIUS - 1.8, 2.4, 72, 0.2)
    ring("outer", "core", RADIUS - 3.6, 0.6, 72)
    ring("outer", "deep", 43.0, 1.0, 64)
    for i in range(16):
        angle = math.tau * i / 16
        rune("outer", RUNES[i % len(RUNES)], angle, 47.5, 1.6)
        between = angle + math.tau / 32
        flat("outer", "gold", between, 47.8, 1.0, 1.0)
        flat("outer", "core", between, 45.6, 0.8, 0.8)
        flat("outer", "core", between, 50.0, 0.8, 0.8)

    ring("inner", "core", 39.0, 0.8, 64)
    ring("inner", "gold", 22.0, 1.2, 48)
    ring("inner", "deep", 12.0, 1.0, 32)
    ring("inner", "core", 8.0, 0.6, 24)
    corners = [(39.0 * math.cos(math.tau * i / 8), 39.0 * math.sin(math.tau * i / 8)) for i in range(8)]
    for i in range(8):  # an eight pointed star, each point joined to the third on
        line("inner", "gold", corners[i], corners[(i + 3) % 8], 0.9, 0.35 + 0.01 * i)
        angle = math.tau * i / 8
        flat("inner", "core", angle, 39.0, 3.6, 3.6, 0.5)
        flat("inner", "deep", angle, 39.0, 2.0, 2.0, 0.6)
        rune("inner", RUNES[(i + 3) % len(RUNES)], angle + math.tau / 16, 16.8, 1.2)
    for i in range(4):
        angle = math.tau * i / 4
        flat("inner", "gold", angle, 4.0, 1.2, 8.0, 0.4)


def orb():
    """Three great circles, upright and crossing, and two girdles."""
    pieces = 56
    length = math.tau * RADIUS / pieces + 0.3
    for i in range(pieces):
        angle = math.tau * i / pieces
        along, across = RADIUS * math.cos(angle), RADIUS * math.sin(angle)
        turn = math.degrees(angle) + 90.0
        box("orb", "glow", (along, across, 0.0), (length, 0.9, 0.9), (0.0, 0.0, turn))
        box("orb", "glow", (0.0, along, across), (0.9, length, 0.9), (turn, 0.0, 0.0))
        for side in (-1, 1):  # the diagonal
            box("orb", "glow", (along * 0.7071, across, side * along * 0.7071), (0.7, 0.7, 0.7))
    for height in (0.45, 0.78):
        radius = RADIUS * math.sqrt(1 - height * height)
        for i in range(48):
            angle = math.tau * i / 48
            box("orb", "gold" if i % 4 == 0 else "glow",
                (radius * math.cos(angle), -RADIUS * height, radius * math.sin(angle)),
                (math.tau * radius / 48 * 0.7, 0.6, 0.6), (0.0, -(math.degrees(angle) + 90.0), 0.0))


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


def texture():
    stripe = SIZE // len(COLOURS)
    row = [bytes(colour) for colour in COLOURS.values() for _ in range(stripe)]
    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "sigil.png"
        write_png(png, [row] * SIZE)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def main():
    circle()
    orb()
    names = list(COLOURS)
    stripe = SIZE // len(names)
    elements, groups, outliner = [], [], []
    for part, cubes in PARTS.items():
        children = []
        for material, centre, size, turn in cubes:
            u = names.index(material) * stripe
            elements.append({"name": material, "type": "cube", "uuid": new_id(), "box_uv": False,
                             "from": [round(c - s / 2, 4) for c, s in zip(centre, size)],
                             "to": [round(c + s / 2, 4) for c, s in zip(centre, size)],
                             "rotation": [round(c, 4) for c in turn], "origin": [round(c, 4) for c in centre],
                             "faces": {face: {"uv": [u + 1, 1, u + stripe - 1, SIZE - 1], "texture": 0}
                                       for face in FACES}})
            children.append(elements[-1]["uuid"])
        group = new_id()
        groups.append({"name": part, "uuid": group, "origin": [0, 0, 0], "rotation": [0, 0, 0]})
        outliner.append({"uuid": group, "isOpen": False, "children": children})
    model = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": "seraphsigil",
             "resolution": {"width": SIZE, "height": SIZE}, "elements": elements, "groups": groups,
             "outliner": outliner,
             "textures": [{"name": "seraphsigil", "id": "0", "uuid": new_id(), "width": SIZE, "height": SIZE,
                           "uv_width": SIZE, "uv_height": SIZE, "source": texture()}]}
    (ROOT / "models/rodovia/seraphsigil.bbmodel").write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(elements)} cubes")


if __name__ == "__main__":
    main()
