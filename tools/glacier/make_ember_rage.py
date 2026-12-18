"""Builds Ember's MarbleFade form from its normal look: evolved (horns, blade wings, shoulder and arm spikes,
a core in the chest) and merged with Glacier, whose ice has taken its left side. Run from the project folder,
after convert_skeleton.py whenever the model changes.

Writes mesh/ember_rage.json and textures/entity/glacier/ember_rage.png and ember_rage_glow.png. The texture is twice
as wide as the normal one (molten copy left, icy copy right), with a strip of plain swatches underneath for
the new parts.
"""
import json
import random

from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import ASSETS, corners, read_png, rotate, write_png

CLEAR = bytes(4)
ICE = [(34, 62, 100), (60, 104, 150), (104, 164, 206), (170, 218, 242)]
FROST = [(96, 214, 255), (184, 242, 255), (244, 254, 255)]
STRIP = 16
# name: darkest to lightest, and whether it glows
SWATCHES = {
    "ice": ([(96, 160, 214), (140, 204, 240), (190, 232, 252)], False),
    "tip": (FROST, True),
    "rock": ([(22, 12, 15), (40, 26, 30), (64, 46, 50)], False),
    "lava": ([(146, 14, 34), (190, 30, 50), (236, 84, 100)], True),
}


def textures():
    hot = read_png((ASSETS / "textures/entity/glacier/ember.png").read_bytes())[2]
    glow = read_png((ASSETS / "textures/entity/glacier/ember_glow.png").read_bytes())[2]
    height, width = len(hot), len(hot[0])
    rng = random.Random(7)
    skin, shine = [], []
    for y in range(height):
        cold, cold_glow, warm, warm_glow = [], [], [], []
        for x in range(width):
            p = hot[y][x]
            if not p[3]:
                for row in (cold, cold_glow, warm, warm_glow):
                    row.append(CLEAR)
                continue
            light = 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]
            molten = p[0] > 70 and p[0] > p[2] * 1.8  # Ember's crimson parts
            if molten:  # become glowing frost on the icy side
                c = bytes(FROST[min(2, int(light / 45))]) + b"\xff"
                cold.append(c)
                cold_glow.append(c)
            else:
                cold.append(bytes(ICE[min(3, int(light / 22))]) + p[3:4])
                cold_glow.append(CLEAR)
            # The molten side keeps its look, with the odd fleck of frost breaking in
            if not molten and rng.random() < 0.035:
                c = bytes(FROST[0]) + b"\xff"
                warm.append(c)
                warm_glow.append(c)
            else:
                warm.append(p)
                warm_glow.append(glow[y][x])
        skin.append(warm + cold)
        shine.append(warm_glow + cold_glow)
    cell = width * 2 // len(SWATCHES)
    for y in range(STRIP):
        row, lit = [], []
        for colours, glows in SWATCHES.values():
            for x in range(cell):
                c = bytes(colours[rng.choice((0, 1, 1, 2))]) + b"\xff"
                row.append(c)
                lit.append(c if glows else CLEAR)
        skin.append(row)
        shine.append(lit)
    write_png(ASSETS / "textures/entity/glacier/ember_rage.png", skin)
    write_png(ASSETS / "textures/entity/glacier/ember_rage_glow.png", shine)
    return height


def cube(centre, size, material, height, degrees=(0, 0, 0), origin=None):
    """A new box, painted with one swatch. degrees turns it about origin (its own centre if not given)."""
    origin = origin or centre
    low = [c - s / 2 for c, s in zip(centre, size)]
    high = [c + s / 2 for c, s in zip(centre, size)]
    index = list(SWATCHES).index(material)
    u0 = index / len(SWATCHES) + 0.02
    u1 = (index + 1) / len(SWATCHES) - 0.02
    v0 = (height + 1) / (height + STRIP)
    v1 = (height + STRIP - 1) / (height + STRIP)
    quads = []
    for name in ("north", "south", "east", "west", "up", "down"):
        points, normal = corners(name, low, high)
        uvs = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
        quads.append({"normal": [round(n, 4) for n in rotate(normal, (0, 0, 0), degrees)],
                      "vertices": [[*(round(c, 4) for c in rotate(p, origin, degrees)), round(u, 6), round(v, 6)]
                                   for p, (u, v) in zip(points, uvs)]})
    return quads


def spike(base, length, width, degrees, body, point, height):
    """A tapering spike standing on base and tipped over by degrees."""
    quads, along = [], 0.0
    for share, wide, material in ((0.45, 1.0, body), (0.35, 0.66, body), (0.2, 0.34, point)):
        part = length * share
        quads += cube((base[0], base[1] + along + part / 2, base[2]), (width * wide, part, width * wide),
                      material, height, degrees, base)
        along += part
    return quads


def new_parts(height):
    """Extra pieces per bone. The golem faces -x, its right is -z and its left +z."""
    parts = {"head": [], "bodytop": [], "armbotright": [], "armbotleft": [], "armtopright": [], "armtopleft": []}
    for side, body, point in ((-1, "rock", "lava"), (1, "ice", "tip")):
        # Great horns sweeping up and out, and a smaller pair behind
        parts["head"] += spike((-2.0, 49.0, side * 5.0), 13.0, 3.2, (side * 42, 0, 8), body, point, height)
        parts["head"] += spike((0.5, 50.0, side * 3.0), 8.0, 2.2, (side * 18, 0, -25), body, point, height)
        # Blade wings off the back
        for y, length, out, back in ((39.0, 24.0, 40, -38), (34.0, 19.0, 68, -48), (30.0, 13.0, 95, -55)):
            parts["bodytop"] += spike((7.0, y, side * 4.0), length, 3.4, (side * out, 0, back), body, point, height)
        # Spikes crowding the shoulders
        for x, z, length, out, tip in ((-1.0, 10.0, 11.0, 22, 6), (3.0, 12.0, 8.0, 48, -16), (-3.0, 13.5, 6.0, 62, 20)):
            parts["bodytop"] += spike((x, 40.0, side * z), length, 3.0, (side * out, 0, tip), body, point, height)
        # Heavier forearms with spikes off the elbows
        name = "right" if side < 0 else "left"
        parts["armbot" + name] += cube((1.0, 21.0, side * 12.5), (8.5, 6.0, 8.5), body, height)
        for x, length, lean in ((3.0, 7.0, -40), (-1.0, 5.0, -15)):
            parts["armbot" + name] += spike((x, 23.0, side * 16.0), length, 2.2, (side * 55, 0, lean),
                                            body, point, height)
        parts["armtop" + name] += spike((1.0, 33.0, side * 15.0), 6.0, 2.4, (side * 70, 0, 0), body, point, height)
    # A crest down the middle, and the core where fire and ice meet in the chest
    for x, y, length, lean in ((0.0, 51.0, 8.0, -12), (6.0, 42.0, 9.0, -50), (7.5, 36.0, 7.0, -70)):
        material = ("ice", "tip") if y > 40 else ("rock", "lava")
        parts["head" if y > 50 else "bodytop"] += spike((x, y, 0.0), length, 2.4, (0, 0, lean), *material, height)
    parts["bodytop"] += cube((-5.4, 34.5, 0.0), (2.0, 5.0, 5.0), "tip", height, (45, 0, 0))
    parts["bodytop"] += cube((-5.0, 34.5, 0.0), (1.6, 7.0, 7.0), "lava", height)
    return parts


def split(quad, molten_v):
    """Moves a face of the old model to its half of the texture, cutting those that cross the middle."""
    corners_ = quad["vertices"]

    def place(vertices, icy):
        return [[*v[:3], round(v[3] / 2 + (0.5 if icy else 0.0), 6), round(v[4] * molten_v, 6)] for v in vertices]

    right = [v[2] < -0.01 for v in corners_]
    left = [v[2] > 0.01 for v in corners_]
    if sum(right) == 2 and sum(left) == 2:
        for icy in (True, False):
            piece = []
            for i, v in enumerate(corners_):
                if (v[2] > 0) != icy:  # on the other side: slide it along its edge to the middle
                    for other in (corners_[i - 1], corners_[(i + 1) % 4]):
                        if (other[2] > 0) == icy:
                            t = v[2] / (v[2] - other[2])
                            v = [a + (b - a) * t for a, b in zip(v, other)]
                            break
                piece.append([round(c, 6) for c in v])
            yield {"normal": quad["normal"], "vertices": place(piece, icy)}
    else:
        yield {"normal": quad["normal"], "vertices": place(corners_, sum(v[2] for v in corners_) > 0)}


def geometry(height):
    model = json.loads((ASSETS / "mesh/glacier/ember.json").read_text())
    extra = new_parts(height)
    for bone in model["bones"]:
        bone["quads"] = [piece for quad in bone["quads"] for piece in split(quad, height / (height + STRIP))]
        bone["quads"] += extra.get(bone["name"], [])
    (ASSETS / "mesh/glacier/ember_rage.json").write_text(json.dumps(model, separators=(",", ":")))


if __name__ == "__main__":
    geometry(textures())
    print("Ember's MarbleFade model written")
