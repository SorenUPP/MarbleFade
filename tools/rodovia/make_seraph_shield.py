"""Builds the Blockbench model of the shields that circle Seraph: a gold-rimmed kite shield with a white face, a pair
of spread wings across it, a halo and a blue gem at its heart, and a small crest on top. Run from the project folder:
    python tools/rodovia/make_seraph_shield.py

Writes seraphshield.bbmodel. Change this script, not the result, or the next run overwrites your edit. It faces
north (-z). Run the converter after:
    python tools/shared/convert_bbmodel.py models/rodovia/seraphshield.bbmodel seraphshield
"""
import base64, json, math, random, tempfile, uuid
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

ROOT = Path(__file__).resolve().parents[2]
FACES = ("north", "south", "east", "west", "up", "down")
# one stripe of the texture each
COLOURS = {"core": (255, 252, 226, 255), "gold": (255, 206, 60, 255), "deep": (190, 132, 30, 255),
           "white": (240, 243, 255, 255), "pale": (206, 218, 246, 255), "gem": (80, 146, 255, 255),
           "glow": (255, 224, 110, 90), "dark": (130, 88, 24, 255)}
SIZE = 32
# half the width of the shield at each row, top row first; each row is one pixel high
ROWS = (5, 7, 8, 8, 8, 8, 8, 8, 8, 7.6, 7.2, 6.8, 6.2, 5.6, 5, 4.4, 3.6, 2.8, 2, 1.2, 0.6)
TOP = 10.0

rng = random.Random(11)
cubes = []


def box(material, centre, size, turn=(0.0, 0.0, 0.0)):
    cubes.append((material, centre, size, turn))


def face():
    for i, half in enumerate(ROWS):
        y = TOP - i
        inner = half - 1.2
        if inner > 0:
            box("white" if i % 4 < 2 else "pale", (0, y, 0), (inner * 2, 1.0, 1.0))
        for side in (-1, 1):  # the rim, standing proud
            wide = min(1.3, half)
            box("gold", (side * (half - wide / 2), y, -0.1), (wide, 1.05, 1.5))
            box("dark", (side * (half + 0.15), y, 0.1), (0.3, 1.05, 1.1))
    box("gold", (0, TOP + 0.6, -0.1), (10.4, 0.8, 1.5))
    for i, half in enumerate(ROWS):  # light round its edge, the same shape
        box("glow", (0, TOP - i, 0.7), (half * 2 + 2.0, 1.0, 0.2))
    box("deep", (0, TOP - 9.5, -0.6), (0.7, 17.0, 0.3))  # spine


def wings():
    for side in (-1, 1):
        for k, (length, angle) in enumerate(((6.4, 42), (6.8, 24), (6.0, 6), (4.8, -12))):
            lean = math.radians(angle)
            x = side * (1.0 + math.cos(lean) * length / 2)
            y = 2.0 - k * 0.5 + math.sin(lean) * length / 2
            turn = (0, 0, side * angle)
            box("gold" if k % 2 == 0 else "core", (x, y, -0.75 - k * 0.04), (length, 1.0, 0.35), turn)
            end = (side * (1.0 + math.cos(lean) * length), 2.0 - k * 0.5 + math.sin(lean) * length)
            box("core" if k % 2 == 0 else "gold", (end[0], end[1], -0.8), (0.9, 0.55, 0.4), turn)


def heart():
    for i in range(20):  # a halo
        angle = math.tau * i / 20
        box("gold", (3.0 * math.cos(angle), 1.0 + 3.0 * math.sin(angle), -1.1), (1.05, 0.55, 0.4),
            (0, 0, math.degrees(angle) + 90))
    for turn in (0, 45):
        box("deep", (0, 1.0, -1.15), (2.6, 2.6, 0.5), (0, 0, turn))
    box("gem", (0, 1.0, -1.45), (1.8, 1.8, 0.6), (0, 0, 45))
    box("core", (-0.4, 1.4, -1.8), (0.5, 0.5, 0.2))
    box("gold", (0, -5.0, -0.9), (1.0, 4.0, 0.4))  # a pendant below
    box("gem", (0, -7.4, -0.9), (1.1, 1.1, 0.5), (0, 0, 45))


def crest():
    for x, height in ((-2.6, 2.0), (0.0, 3.4), (2.6, 2.0)):
        box("gold", (x, TOP + 0.8 + height / 2, -0.1), (1.0, height, 0.8))
        box("core", (x, TOP + 1.2 + height, -0.1), (0.8, 0.8, 0.8), (0, 0, 45))


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


def texture():
    stripe = SIZE // len(COLOURS)
    row = [bytes(colour) for colour in COLOURS.values() for _ in range(stripe)]
    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "shield.png"
        write_png(png, [row] * SIZE)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def main():
    face()
    wings()
    heart()
    crest()
    names = list(COLOURS)
    stripe = SIZE // len(names)
    elements = []
    for material, centre, size, turn in cubes:
        u = names.index(material) * stripe
        elements.append({"name": material, "type": "cube", "uuid": new_id(), "box_uv": False,
                         "from": [round(c - s / 2, 4) for c, s in zip(centre, size)],
                         "to": [round(c + s / 2, 4) for c, s in zip(centre, size)],
                         "rotation": [round(c, 4) for c in turn], "origin": [round(c, 4) for c in centre],
                         "faces": {face_: {"uv": [u + 1, 1, u + stripe - 1, SIZE - 1], "texture": 0}
                                   for face_ in FACES}})
    group = new_id()
    model = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": "seraphshield",
             "resolution": {"width": SIZE, "height": SIZE}, "elements": elements,
             "groups": [{"name": "shield", "uuid": group, "origin": [0, 0, 0], "rotation": [0, 0, 0]}],
             "outliner": [{"uuid": group, "isOpen": False, "children": [e["uuid"] for e in elements]}],
             "textures": [{"name": "seraphshield", "id": "0", "uuid": new_id(), "width": SIZE, "height": SIZE,
                           "uv_width": SIZE, "uv_height": SIZE, "source": texture()}]}
    (ROOT / "models/rodovia/seraphshield.bbmodel").write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(elements)} cubes")


if __name__ == "__main__":
    main()
