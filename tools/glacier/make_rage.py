"""Builds Glacier's last-stand look from its normal one: ice on its left half, Ember's molten rock on its
right. Run from the project folder, after convert_bbmodel.py whenever the model changes.

Writes mesh/glacier_rage.json and textures/entity/glacier/glacier_rage.png and glacier_rage_glow.png. The texture
is twice as wide as the normal one: the icy copy on the left, the molten copy on the right.
"""
import json
import math
import random

from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import ASSETS, read_png, write_png

ROCK = [(20, 12, 14), (38, 30, 32), (60, 54, 56), (90, 82, 84)]
CRIMSON = [(112, 5, 25), (180, 28, 48), (236, 84, 100)]
CLEAR = bytes(4)


def noise_field(size, cell, seed):
    rng = random.Random(seed)
    count = size // cell + 2
    grid = [[rng.random() for _ in range(count)] for _ in range(count)]

    def at(x, y):
        x, y = x / cell, y / cell
        xi, yi = int(x), int(y)
        fx, fy = x - xi, y - yi
        a, b = grid[yi][xi], grid[yi][xi + 1]
        c, d = grid[yi + 1][xi], grid[yi + 1][xi + 1]
        return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy

    return at


def textures():
    ice = read_png((ASSETS / "textures/entity/glacier/glacier.png").read_bytes())[2]
    glow = read_png((ASSETS / "textures/entity/glacier/glacier_glow.png").read_bytes())[2]
    size = len(ice)
    veins = noise_field(size, 5, 3)
    skin, shine = [], []
    for y in range(size):
        cold, hot, cold_glow, hot_glow = [], [], [], []
        for x in range(size):
            p = ice[y][x]
            if not p[3]:
                for row in (cold, hot, cold_glow, hot_glow):
                    row.append(CLEAR)
                continue
            light = (0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]) / 255
            crack = abs(veins(x, y) - 0.5)  # thin lines where the noise crosses its middle
            eye = glow[y][x][3] > 0
            # Molten half: dark rock with wide crimson cracks
            if eye or crack < 0.07:
                lava = bytes(CRIMSON[2 if eye or crack < 0.025 else 1]) + b"\xff"
                hot.append(lava)
                hot_glow.append(lava)
            else:
                hot.append(bytes(ROCK[min(3, int(light * 4.2))]) + p[3:4])
                hot_glow.append(CLEAR)
            # Icy half: the heat is only just breaking through
            if crack < 0.022:
                ember = bytes(CRIMSON[1]) + b"\xff"
                cold.append(ember)
                cold_glow.append(ember)
            else:
                cold.append(p)
                cold_glow.append(glow[y][x])
        skin.append(cold + hot)
        shine.append(cold_glow + hot_glow)
    write_png(ASSETS / "textures/entity/glacier/glacier_rage.png", skin)
    write_png(ASSETS / "textures/entity/glacier/glacier_rage_glow.png", shine)


def on_half(vertices, molten):
    return [[*v[:3], round(v[3] / 2 + (0.5 if molten else 0.0), 6), v[4]] for v in vertices]


def split(quad):
    """Cuts a face lying across the middle in two, so the seam runs straight down the golem."""
    corners = quad["vertices"]
    right = [v[0] < -0.01 for v in corners]  # the golem's right is -x
    left = [v[0] > 0.01 for v in corners]
    if sum(right) == 2 and sum(left) == 2:
        for molten in (True, False):
            piece = []
            for i, v in enumerate(corners):
                if (v[0] < 0) != molten:  # on the other side: slide it along its edge to the middle
                    for other in (corners[i - 1], corners[(i + 1) % 4]):
                        if (other[0] < 0) == molten:
                            t = v[0] / (v[0] - other[0])
                            v = [a + (b - a) * t for a, b in zip(v, other)]
                            break
                piece.append([round(c, 6) for c in v])
            yield {"normal": quad["normal"], "vertices": on_half(piece, molten)}
    else:
        yield {"normal": quad["normal"], "vertices": on_half(corners, sum(v[0] for v in corners) < 0)}


def geometry():
    parts = json.loads((ASSETS / "mesh/glacier/glacier.json").read_text())
    for part in parts.values():
        part["quads"] = [piece for quad in part["quads"] for piece in split(quad)]
    (ASSETS / "mesh/glacier/glacier_rage.json").write_text(json.dumps(parts, separators=(",", ":")))


if __name__ == "__main__":
    textures()
    geometry()
    print("rage model written")
