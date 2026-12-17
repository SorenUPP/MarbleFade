"""Builds Harrow's great sword, the shard from its back, as a Blockbench model. Run from the project folder:
    python tools/harrow/make_harrow_sword.py
    python tools/shared/convert_bbmodel.py models/harrow/harrowsword.bbmodel harrowsword

Writes harrowsword.bbmodel. The blade points up, the pommel rests on y = 0 and the hand closes at GRIP, which
ChainedGolemRenderer must match. The second command also makes the dark red textures.
"""
import base64, json, random, tempfile, uuid
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

ROOT = Path(__file__).resolve().parents[2]
GRIP = 7.0
SHEET = 64
FACES = ("north", "south", "east", "west", "up", "down")
# material -> (corner of its patch on the texture, patch size, colours)
PATCHES = {
    "ice": ((0, 0), 32, [(52, 104, 190), (70, 130, 214), (96, 160, 232), (150, 200, 244)]),
    "frost": ((32, 0), 16, [(184, 214, 236), (214, 234, 246), (244, 251, 255)]),
    "iron": ((48, 0), 16, [(30, 33, 42), (50, 55, 66), (74, 80, 94)]),
    "glow": ((32, 16), 16, [(70, 232, 250), (110, 248, 255), (90, 240, 255)]),  # the converter makes these shine
    "stud": ((48, 16), 16, [(112, 120, 136), (112, 74, 58), (74, 80, 94)]),
}

rng = random.Random(8)
elements = []


def box(material, centre, size, degrees=0.0):
    """A cube of the given material, turned by degrees about the blade's flat (the z axis)."""
    (u, v), patch, _ = PATCHES[material]
    faces = {}
    for name in FACES:
        w = size[2] if name in ("east", "west") else size[0]
        h = size[2] if name in ("up", "down") else size[1]
        faces[name] = {"uv": [u, v, u + min(patch, max(1, round(w))), v + min(patch, max(1, round(h)))], "texture": 0}
    elements.append({"name": material, "uuid": str(uuid.UUID(int=rng.getrandbits(128), version=4)),
                     "from": [round(c - s / 2, 4) for c, s in zip(centre, size)],
                     "to": [round(c + s / 2, 4) for c, s in zip(centre, size)],
                     "origin": list(centre), "rotation": [0, 0, degrees], "faces": faces})


def build():
    # pommel, wrapped grip and a heavy iron crossguard
    box("iron", (0.0, 1.5, 0.0), (3.4, 3.0, 3.4))
    box("stud", (0.0, 1.5, 0.0), (1.4, 1.4, 4.0))
    box("iron", (0.0, GRIP, 0.0), (1.9, 8.0, 1.9))
    for i in range(4):
        box("stud", (0.0, 4.2 + i * 2.0, 0.0), (2.4, 0.7, 2.4), 12.0)
    box("iron", (0.0, 12.2, 0.0), (12.0, 2.4, 3.6))
    for side in (-1, 1):
        box("iron", (side * 6.6, 13.2, 0.0), (2.2, 4.0, 2.6), side * -30.0)
        box("frost", (side * 7.6, 15.6, 0.0), (1.2, 3.0, 1.4), side * -30.0)
    # the shard itself: uneven slabs narrowing to a broken point
    y = 13.4
    for width, height, lean in ((8.0, 6.0, 0.0), (9.4, 5.0, 0.0), (8.2, 6.0, 0.6), (7.2, 5.0, 0.3),
                                (5.8, 4.5, -0.3), (4.2, 3.5, -0.6), (2.6, 3.0, -0.4), (1.2, 2.5, 0.0)):
        box("ice", (lean, y + height / 2, 0.0), (width, height, 1.8))
        y += height
    # splinters breaking out of the edges
    for x, height, length, turn in ((-4.6, 20.0, 5.0, 28.0), (4.9, 24.0, 6.0, -24.0), (-4.2, 31.0, 4.0, 22.0),
                                    (3.6, 36.0, 4.0, -18.0)):
        box("frost", (x, height, 0.0), (1.6, length, 1.4), turn)
    # the cold light trapped down its middle
    box("glow", (0.0, 25.0, 0.0), (1.2, 22.0, 2.3))
    box("glow", (0.3, 39.0, 0.0), (0.8, 6.0, 2.2))
    # what is left of the chain that held it
    for i, (x, y) in enumerate(((2.6, 10.4), (3.4, 8.6), (3.8, 6.6))):
        box("stud", (x, y, 0.0), (1.6, 2.2, 0.6) if i % 2 else (0.6, 2.2, 1.6), 14.0)


def texture():
    rows = [[bytes(4)] * SHEET for _ in range(SHEET)]
    for (u, v), patch, colours in PATCHES.values():
        for y in range(patch):
            for x in range(patch):
                rows[v + y][u + x] = bytes(rng.choice(colours)) + b"\xff"
    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "sword.png"
        write_png(png, rows)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def main():
    build()
    model = {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": "harrowsword",
             "resolution": {"width": SHEET, "height": SHEET}, "elements": elements,
             "outliner": [e["uuid"] for e in elements],
             "textures": [{"name": "harrowsword", "id": "0", "width": SHEET, "height": SHEET, "uv_width": SHEET,
                           "uv_height": SHEET, "source": texture()}]}
    (ROOT / "models/harrow/harrowsword.bbmodel").write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(elements)} cubes")


if __name__ == "__main__":
    main()
