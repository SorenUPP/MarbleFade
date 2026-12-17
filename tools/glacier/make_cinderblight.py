"""Draws the animated Cinderblight flame and its particle. Run from the mod folder."""
import math
import random
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

TEXTURES = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem/textures"
FRAMES = 32
# Dark crimson body, with a white glow along the top edges of the flames
COLOURS = [(74, 4, 18), (96, 6, 22), (120, 9, 27), (146, 14, 34), (170, 22, 42), (196, 36, 56)]
TIP = bytes((255, 232, 236, 255))  # white parts of the edge
RIM = bytes((24, 0, 6, 255))  # dark parts of the edge
HALO = bytes((236, 112, 134, 255))  # blends the edge into the crimson

def pixel(heat):
    if heat <= 0.08:
        return bytes(4)
    return bytes(COLOURS[min(len(COLOURS) - 1, int((heat - 0.08) * 6.5))]) + b"\xff"


def flame():
    rng = random.Random(7)
    grid = [[rng.random() for _ in range(16)] for _ in range(32)]

    def noise(x, y):  # tiles every 16 across and 32 up, so the animation loops
        xi, yi = int(math.floor(x)), int(math.floor(y))
        fx, fy = x - xi, y - yi
        a, b = grid[yi % 32][xi % 16], grid[yi % 32][(xi + 1) % 16]
        c, d = grid[(yi + 1) % 32][xi % 16], grid[(yi + 1) % 32][(xi + 1) % 16]
        return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy

    rows = []
    for frame in range(FRAMES):
        heats = []
        for y in range(16):
            row = []
            for x in range(16):
                up = (15 - y) / 15
                n = 0.65 * noise(x / 2, (y + frame) / 4) + 0.35 * noise(x * 0.9 + 5, (y + 2 * frame) / 2)
                row.append((1 - up) * 0.75 + (n - 0.5) * 1.9 + 0.12 * (1 - up))
            heats.append(row)

        def lit(x, y):
            return y >= 0 and heats[y][x] > 0.08

        for y in range(16):
            row = []
            for x in range(16):
                if lit(x, y) and y < 13 and not lit(x, y - 1):
                    # clumps of white and dark that rise with the flame
                    row.append(TIP if noise(x * 0.6 + 11, (y + frame) / 2) > 0.5 else RIM)
                elif lit(x, y) and y < 13 and not lit(x, y - 2):
                    row.append(HALO)
                else:
                    row.append(pixel(heats[y][x]))
            rows.append(row)
    return rows


def spark():  # a small tongue of flame, not a round drop
    shape = ["...W....",
             "...DR...",
             "..WRD...",
             "..RRRW..",
             ".DRHRD..",
             ".WRHHRD.",
             ".DRHHRW.",
             "..DRRD.."]
    colours = {".": bytes(4), "W": TIP, "D": RIM, "R": pixel(0.45), "H": pixel(1.0)}
    return [[colours[c] for c in line] for line in shape]


def blast():  # 8 frames: white flash, swelling fireball, then a dark ring breaking apart
    rng = random.Random(11)
    grid = [[rng.random() for _ in range(16)] for _ in range(16)]

    def noise(x, y):
        xi, yi = int(math.floor(x)), int(math.floor(y))
        fx, fy = x - xi, y - yi
        a, b = grid[yi % 16][xi % 16], grid[yi % 16][(xi + 1) % 16]
        c, d = grid[(yi + 1) % 16][xi % 16], grid[(yi + 1) % 16][(xi + 1) % 16]
        return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy

    frames = []
    for f in range(8):
        age = f / 7
        outer = 7 + 9 * math.sin(min(1.0, age * 1.3) * math.pi / 2)
        hole = max(0.0, age - 0.3) * 19  # the middle burns out
        rows = []
        for y in range(32):
            row = []
            for x in range(32):
                dx, dy = x - 15.5, y - 15.5
                d = math.hypot(dx, dy) + (noise(x / 3 + f, y / 3) - 0.5) * 9
                if d > outer or d < hole or (age > 0.7 and noise(x / 2 + 7, y / 2 + f) < (age - 0.6)):
                    row.append(bytes(4))
                elif f == 0:
                    row.append(TIP if d < outer - 2.5 else HALO)
                elif d > outer - 1.6:
                    row.append(TIP if noise(x / 2 + 3, y / 2 + f) > 0.5 else RIM)
                elif d > outer - 3.2:
                    row.append(HALO if age < 0.6 else RIM)
                else:
                    heat = 1.1 - d / outer - age * 0.6 + (noise(x / 2, y / 2 + f * 2) - 0.5)
                    row.append(TIP if heat > 0.85 else pixel(max(0.1, heat)))
            rows.append(row)
        frames.append(rows)
    return frames


(TEXTURES / "block").mkdir(parents=True, exist_ok=True)
(TEXTURES / "particle").mkdir(parents=True, exist_ok=True)
write_png(TEXTURES / "block/cinderblight.png", flame())
(TEXTURES / "block/cinderblight.png.mcmeta").write_text('{"animation": {"frametime": 2}}\n')
write_png(TEXTURES / "particle/cinderblight.png", spark())
for index, frame in enumerate(blast()):
    write_png(TEXTURES / f"particle/cinder_blast_{index}.png", frame)
