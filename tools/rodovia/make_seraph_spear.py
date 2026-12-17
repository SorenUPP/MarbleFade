"""Builds the Blockbench model of Seraph's halo spear: a cross-edged leaf blade with a white spine, feathered wings
at its root, a wrapped and banded shaft, a jewelled pommel, and two halos set round the shaft that the game spins.
Run from the project folder:
    python tools/rodovia/make_seraph_spear.py

Writes seraphspear.bbmodel. Change this script, not the result, or the next run overwrites your edit. The point is
toward south (+z). Run the converter after:
    python tools/shared/convert_bbmodel.py models/rodovia/seraphspear.bbmodel seraphspear
"""
import base64, json, math, random, tempfile, uuid
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

ROOT = Path(__file__).resolve().parents[2]
FACES = ("north", "south", "east", "west", "up", "down")
# one stripe of the texture each
COLOURS = {"core": (255, 252, 226, 255), "gold": (255, 208, 60, 255), "deep": (214, 148, 32, 255),
           "white": (238, 242, 255, 255), "pale": (196, 210, 244, 255), "gem": (86, 150, 255, 255),
           "glow": (255, 224, 110, 80), "dark": (150, 100, 26, 255)}
SIZE = 32

rng = random.Random(9)
PARTS = {"spear": [], "halos": []}


def box(material, centre, size, turn=(0.0, 0.0, 0.0), part="spear"):
    PARTS[part].append((material, centre, size, turn))


def shaft():
    box("deep", (0, 0, -6), (0.9, 0.9, 27))
    for i in range(44):  # a bright cord wound round it
        angle, z = i * math.tau / 8, -17.5 + i * 0.5
        box("core" if i % 2 else "gold", (0.6 * math.cos(angle), 0.6 * math.sin(angle), z), (0.45, 0.45, 0.6),
            (0, 0, math.degrees(angle)))
    for z, wide in ((-18.5, 1.9), (-11.0, 1.6), (-2.0, 1.6), (6.0, 2.2)):
        box("gold", (0, 0, z), (wide, wide, 0.9))
        box("dark", (0, 0, z), (wide + 0.3, wide + 0.3, 0.3))
        box("gem", (0, 0, z), (wide + 0.5, 0.5, 0.45))
        box("gem", (0, 0, z), (0.5, wide + 0.5, 0.45))


def pommel():
    for turn in (0, 45):
        box("gold", (0, 0, -20.3), (1.9, 1.9, 1.4), (0, 0, turn))
    box("gem", (0, 0, -20.3), (2.5, 0.8, 0.8))
    box("gem", (0, 0, -20.3), (0.8, 2.5, 0.8))
    for i, wide in enumerate((1.1, 0.7, 0.35)):
        box("core" if i == 2 else "gold", (0, 0, -21.6 - i * 1.1), (wide, wide, 1.2))


def blade():
    widths = (2.6, 4.2, 5.4, 5.8, 5.4, 4.8, 4.0, 3.2, 2.5, 1.8, 1.2, 0.6)
    for i, wide in enumerate(widths):
        z = 7.6 + i * 1.25
        for flat, share in ((0, 1.0), (1, 0.55)):  # the broad edge, and a narrower one crossing it
            span = wide * share
            size = (lambda across, thick: (thick, across, 1.35)) if flat else (lambda a, thick: (a, thick, 1.35))
            box("white" if i % 2 else "pale", (0, 0, z), size(span, 0.45))
            for side in (-1, 1):  # gold edges
                off = side * span / 2
                box("gold", (0, off, z) if flat else (off, 0, z), size(0.45, 0.6))
        box("core", (0, 0, z), (0.7, 0.7, 1.35))  # spine
        if i % 3 == 1:
            box("gem", (0, 0, z), (0.9, 0.85, 0.6))
    box("core", (0, 0, 23.0), (0.4, 0.4, 1.4))
    for side in (-1, 1):  # barbs curling back from the root
        for k in range(3):
            box("gold" if k < 2 else "core", (side * (2.2 + k * 0.7), 0, 7.6 - k * 1.1), (0.6, 0.6, 1.6),
                (0, -side * (25 + 15 * k), 0))


def wings():
    """Four fans of feathers where the blade meets the shaft, long to the sides and short above and below."""
    for side in (-1, 1):
        for i, (length, sweep) in enumerate(((7.4, 18), (6.4, 32), (5.2, 46), (3.8, 60))):
            lean = math.radians(sweep)
            z = 6.0 - i * 0.7
            for flat, scale in ((0, 1.0), (1, 0.55)):
                reach = length * scale
                middle = side * (0.8 + reach / 2 * math.cos(lean))
                back = z - reach / 2 * math.sin(lean)
                end = side * (0.8 + reach * math.cos(lean))
                tail = z - reach * math.sin(lean)
                if flat:  # above and below
                    turn = (-side * sweep, 0, 0)
                    box("white" if i % 2 else "pale", (0, middle, back), (0.3, reach, 0.9), turn)
                    box("gold", (0, end, tail), (0.34, 0.9, 0.6), turn)
                else:
                    turn = (0, side * sweep, 0)
                    box("white" if i % 2 else "pale", (middle, 0, back), (reach, 0.3, 1.1), turn)
                    box("core", (middle, 0, back), (reach * 0.8, 0.42, 0.25), turn)
                    box("gold", (end, 0, tail), (1.1, 0.34, 0.7), turn)


def halo(z, radius, pieces, rays):
    for i in range(pieces):
        angle = math.tau * i / pieces
        for material, out, wide, deep in (("gold", radius, 0.55, 0.55), ("core", radius, 0.22, 0.7),
                                          ("glow", radius + 0.65, 0.7, 0.3)):
            box(material, (out * math.cos(angle), out * math.sin(angle), z),
                (math.tau * out / pieces + 0.12, wide, deep), (0, 0, math.degrees(angle) + 90), "halos")
    for i in range(rays):
        angle = math.tau * i / rays
        turn = (0, 0, math.degrees(angle) + 90)
        for material, out, size in (("deep", radius + 1.0, (0.7, 1.3, 0.6)), ("core", radius + 2.0, (0.35, 0.8, 0.4)),
                                    ("core", radius, (0.8, 0.8, 0.95))):
            box(material, (out * math.cos(angle), out * math.sin(angle), z), size, turn, "halos")
        # a little rune floating between the rays
        between = angle + math.tau / rays / 2
        for along, across in ((0, 0), (0.45, 0.45), (-0.45, 0.45), (0, -0.5)) if i % 2 else (
                (0.45, 0), (-0.45, 0), (0, 0.45), (-0.45, -0.45)):
            out, round_ = radius + 1.5 + along, between + across / (radius + 1.5)
            box("core", (out * math.cos(round_), out * math.sin(round_), z), (0.4, 0.4, 0.4),
                (0, 0, math.degrees(round_) + 90), "halos")


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


def texture():
    stripe = SIZE // len(COLOURS)
    row = [bytes(colour) for colour in COLOURS.values() for _ in range(stripe)]
    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "spear.png"
        write_png(png, [row] * SIZE)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def main():
    shaft()
    pommel()
    blade()
    wings()
    halo(2.6, 4.2, 28, 8)
    halo(-8.0, 2.6, 20, 6)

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
    model = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": "seraphspear",
             "resolution": {"width": SIZE, "height": SIZE}, "elements": elements, "groups": groups,
             "outliner": outliner,
             "textures": [{"name": "seraphspear", "id": "0", "uuid": new_id(), "width": SIZE, "height": SIZE,
                           "uv_width": SIZE, "uv_height": SIZE, "source": texture()}]}
    (ROOT / "models/rodovia/seraphspear.bbmodel").write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(elements)} cubes")


if __name__ == "__main__":
    main()
