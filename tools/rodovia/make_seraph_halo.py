"""Builds the Blockbench model of the halo Seraph throws: a gold ring with rays, studs and a soft glow round the
edge, and inside it a second part, a wheel of enchanting runes round a star, which the game turns the other way. Run from the project folder:
    python tools/rodovia/make_seraph_halo.py

Writes seraphhalo.bbmodel. Change this script, not the result, or the next run overwrites your edit. The ring lies
flat toward north (-z). Run the converter after:
    python tools/shared/convert_bbmodel.py models/rodovia/seraphhalo.bbmodel seraphhalo
"""
import base64, json, math, random, tempfile, uuid
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

ROOT = Path(__file__).resolve().parents[2]
FACES = ("north", "south", "east", "west", "up", "down")
# one stripe of the texture each
COLOURS = {"core": (255, 250, 214, 255), "gold": (255, 210, 64, 255), "deep": (232, 164, 36, 255),
           "glow": (255, 224, 110, 90)}
SIZE = 16
# enchanting symbols, top row first
RUNES = (("###", "..#", ".#.", "#..", "#.."), ("#.#", "#.#", ".#.", ".#.", "###"),
         ("##.", "..#", "###", "#..", ".##"), (".#.", "###", "...", "#.#", "#.#"),
         ("#..", "###", "..#", "..#", ".##"), ("###", "#..", "##.", "...", "#.#"),
         ("..#", ".#.", "###", "..#", "..#"), ("#.#", "...", "###", ".#.", "##."))
CELL = 0.55

rng = random.Random(5)
PARTS = {"halo": [], "runes": []}


def add(part, material, centre, size, turn):
    PARTS[part].append((material, [c - s / 2 for c, s in zip(centre, size)], [c + s / 2 for c, s in zip(centre, size)],
                        turn, centre))


def block(material, angle, radius, length, width, depth, part="halo"):
    """A box whose middle is this far out at this angle, its length running round the ring."""
    centre = (radius * math.cos(angle), radius * math.sin(angle), 0.0)
    add(part, material, centre, (length, width, depth), math.degrees(angle) + 90.0)


def ring(material, radius, width, depth, pieces, part="halo"):
    for i in range(pieces):
        block(material, math.tau * i / pieces, radius, math.tau * radius / pieces + 0.15, width, depth, part)


def rune(pattern, angle, radius):
    """A symbol standing at this angle, its top toward the outside of the wheel."""
    out = (math.cos(angle), math.sin(angle))
    along = (math.sin(angle), -math.cos(angle))
    for row, line in enumerate(pattern):
        for column, mark in enumerate(line):
            if mark == "#":
                up, across = (2 - row) * CELL, (column - 1) * CELL
                centre = (out[0] * (radius + up) + along[0] * across, out[1] * (radius + up) + along[1] * across, 0.0)
                add("runes", "core", centre, (CELL, CELL, 0.9), math.degrees(angle) - 90.0)


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


def texture():
    stripe = SIZE // len(COLOURS)
    row = [bytes(colour) for colour in COLOURS.values() for _ in range(stripe)]
    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "halo.png"
        write_png(png, [row] * SIZE)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def main():
    ring("gold", 7.0, 1.4, 1.2, 32)
    ring("core", 7.0, 0.5, 1.5, 32)
    ring("glow", 8.2, 1.2, 0.6, 32)
    for i in range(8):
        angle = math.tau * i / 8
        block("gold", angle, 9.4, 1.0, 2.4 if i % 2 == 0 else 1.4, 0.8)  # ray
        block("core", angle, 11.1 if i % 2 == 0 else 10.4, 0.5, 1.2, 0.5)
        between = angle + math.tau / 16
        block("deep", between, 7.0, 1.5, 2.0, 1.4)  # stud set with a light
        block("core", between, 7.0, 0.7, 0.9, 1.8)
    ring("deep", 6.1, 0.3, 0.6, 32, "runes")
    ring("deep", 2.7, 0.5, 0.6, 24, "runes")
    for i, pattern in enumerate(RUNES):
        rune(pattern, math.tau * i / len(RUNES), 4.4)
    for i in range(4):  # the star at the heart
        angle = math.tau * i / 4
        block("gold", angle, 1.2, 0.5, 2.6, 0.6, "runes")
        block("core", angle + math.tau / 8, 0.9, 0.4, 1.6, 0.6, "runes")
    add("runes", "core", (0.0, 0.0, 0.0), (1.0, 1.0, 1.0), 45.0)

    names = list(COLOURS)
    stripe = SIZE // len(names)
    elements, groups, outliner = [], [], []
    for part, cubes in PARTS.items():
        children = []
        for material, low, high, turn, centre in cubes:
            u = names.index(material) * stripe
            elements.append({"name": material, "type": "cube", "uuid": new_id(), "box_uv": False,
                             "from": [round(c, 4) for c in low], "to": [round(c, 4) for c in high],
                             "rotation": [0, 0, round(turn, 4)], "origin": [round(c, 4) for c in centre],
                             "faces": {face: {"uv": [u + 1, 1, u + stripe - 1, SIZE - 1], "texture": 0}
                                       for face in FACES}})
            children.append(elements[-1]["uuid"])
        group = new_id()
        groups.append({"name": part, "uuid": group, "origin": [0, 0, 0], "rotation": [0, 0, 0]})
        outliner.append({"uuid": group, "isOpen": False, "children": children})
    model = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": "seraphhalo",
             "resolution": {"width": SIZE, "height": SIZE}, "elements": elements,
             "groups": groups, "outliner": outliner,
             "textures": [{"name": "seraphhalo", "id": "0", "uuid": new_id(), "width": SIZE, "height": SIZE,
                           "uv_width": SIZE, "uv_height": SIZE, "source": texture()}]}
    (ROOT / "models/rodovia/seraphhalo.bbmodel").write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(elements)} cubes")


if __name__ == "__main__":
    main()
