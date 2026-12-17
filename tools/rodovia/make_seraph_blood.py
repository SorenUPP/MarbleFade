"""Draws the pool of blood Anastasia's blows leave on the ground. Run from the project folder:
    python tools/rodovia/make_seraph_blood.py

Writes textures/entity/rodovia/seraphblood.png. Needs only the standard library.
"""
import math
import random
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem/textures/entity/rodovia/seraphblood.png"
SIZE = 48
DEEP, MID, BRIGHT = (60, 2, 6), (104, 6, 12), (146, 14, 18)


def main():
    rng = random.Random(11)
    middle = SIZE / 2
    # the ragged edge of the pool, spikes flung out from it, and drops beyond
    waves = [(rng.randint(3, 11), rng.random() * math.tau, rng.uniform(0.6, 1.6)) for _ in range(4)]
    spikes = [(rng.random() * math.tau, rng.uniform(5, 10), rng.uniform(0.06, 0.13)) for _ in range(11)]
    drops = []
    for _ in range(26):
        angle, out = rng.random() * math.tau, rng.uniform(16, 22)
        drops.append((middle + math.cos(angle) * out, middle + math.sin(angle) * out, rng.uniform(0.7, 1.8)))
    rows = []
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            dx, dy = x + 0.5 - middle, y + 0.5 - middle
            out, angle = math.hypot(dx, dy), math.atan2(dy, dx)
            edge = 12.5 + sum(height * math.sin(n * angle + phase) for n, phase, height in waves)
            for at, length, wide in spikes:
                off = abs(math.remainder(angle - at, math.tau))
                if off < wide:
                    edge += length * (1 - off / wide) ** 2
            drop = any(math.hypot(x + 0.5 - cx, y + 0.5 - cy) <= r for cx, cy, r in drops)
            if out > min(edge, middle - 0.5) and not drop:
                row.append(bytes(4))
                continue
            share = out / edge
            colour = DEEP if share < 0.45 else MID if share < 0.82 else BRIGHT
            if rng.random() < 0.16:
                colour = rng.choice((DEEP, MID, BRIGHT))
            row.append(bytes(colour) + b"\xff")
        rows.append(row)
    write_png(OUT, rows)
    print("blood pool drawn")


if __name__ == "__main__":
    main()
