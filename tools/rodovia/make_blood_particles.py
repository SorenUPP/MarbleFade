"""Draws Anastasia's blood effects into assets/marblefadegolem/textures/particle/rodovia/. Run from the project folder:
    python tools/rodovia/make_blood_particles.py

blood_splash_0..7 is a burst seen face on, blood_ring_0..7 the shock spreading over the ground, seen from above,
blood_drop a drop in the air and blood_splat what it leaves.
"""
import math, random
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import ASSETS, write_png

OUT = ASSETS / "textures/particle/rodovia"
FRAMES = 8
CLEAR = bytes(4)
# from the black of the thick of it to the wet glint
SHADES = ((48, 0, 4), (84, 2, 8), (124, 6, 12), (166, 12, 18), (206, 28, 32), (240, 86, 80))


def canvas(size):
    return [[0.0] * size for _ in range(size)]


def dab(grid, x, y, radius, heat):
    """A round spot of blood; heat picks how bright it is, the middle brightest."""
    size = len(grid)
    for row in range(max(0, int(y - radius - 1)), min(size, int(y + radius + 2))):
        for column in range(max(0, int(x - radius - 1)), min(size, int(x + radius + 2))):
            away = math.hypot(column + 0.5 - x, row + 0.5 - y)
            if away <= radius:
                grid[row][column] = max(grid[row][column], heat * (1.0 - 0.55 * away / max(radius, 0.01)))


def save(name, grid, rng):
    rows = []
    for line in grid:
        out = []
        for heat in line:
            if heat <= 0.05:
                out.append(CLEAR)
                continue
            shade = min(len(SHADES) - 1, max(0, int(heat * len(SHADES) + rng.uniform(-0.7, 0.5))))
            out.append(bytes(SHADES[shade]) + b"\xff")
        rows.append(out)
    write_png(OUT / f"{name}.png", rows)


def splash():
    rng = random.Random(5)
    spikes = [(math.tau * i / 15 + rng.uniform(-0.18, 0.18), rng.uniform(0.55, 1.0)) for i in range(15)]
    for frame in range(FRAMES):
        t = (frame + 1) / FRAMES
        reach = 14.5 * (1.0 - (1.0 - t) ** 2)
        grid = canvas(32)
        if t < 0.8:  # the heart of the burst, torn hollow as it goes
            dab(grid, 16, 16, 9.0 * (1.0 - t) + 2.0, 0.85)
        for angle, length in spikes:
            far, near = reach * length, reach * length * max(0.0, t * 1.3 - 0.35)
            steps = 14
            for i in range(steps + 1):
                at = near + (far - near) * i / steps
                thick = 2.3 * (1.0 - i / steps * 0.7) * (1.0 - t * 0.6)
                dab(grid, 16 + math.cos(angle) * at, 16 + math.sin(angle) * at, thick, 0.55 + 0.3 * i / steps)
            # a bead thrown off the end
            out = min(15.0, far * 1.12 + 1.0)
            dab(grid, 16 + math.cos(angle) * out, 16 + math.sin(angle) * out, 1.5 * (1.0 - t * 0.45), 1.0)
        save(f"blood_splash_{frame}", grid, rng)


def ring():
    rng = random.Random(11)
    waves = [(rng.randrange(3, 14), rng.random() * math.tau) for _ in range(3)]
    streaks = [(rng.random() * math.tau, rng.uniform(0.5, 1.0)) for _ in range(34)]
    for frame in range(FRAMES):
        t = (frame + 1) / FRAMES
        radius = 5.0 + 23.0 * (1.0 - (1.0 - t) ** 2)
        thick = 4.6 * (1.0 - t) + 1.0
        grid = canvas(64)
        for i in range(260):
            angle = math.tau * i / 260
            ragged = sum(math.sin(angle * n + p) for n, p in waves) / 3
            at = radius + ragged * 2.6
            if t > 0.7 and math.sin(angle * 11 + 1.7) > 0.55:
                continue  # breaking up at the last
            dab(grid, 32 + math.cos(angle) * at, 32 + math.sin(angle) * at, max(0.6, thick * (0.7 + ragged * 0.6)),
                0.7)
        for angle, length in streaks:
            for i in range(9):  # tongues running out ahead, and trails left behind
                at = radius * (1.0 + length * 0.3 * i / 8)
                if at < 31:
                    dab(grid, 32 + math.cos(angle) * at, 32 + math.sin(angle) * at, 1.5 * (1.0 - i / 11), 0.85)
            at = radius * length * 0.7
            dab(grid, 32 + math.cos(angle + 0.3) * at, 32 + math.sin(angle + 0.3) * at, 1.7 * (1.0 - t * 0.5), 0.5)
        save(f"blood_ring_{frame}", grid, rng)


def drops():
    rng = random.Random(3)
    drop = canvas(8)
    dab(drop, 4, 5, 2.6, 0.9)
    dab(drop, 4, 3, 1.5, 0.75)
    dab(drop, 4, 1.5, 0.8, 0.6)
    save("blood_drop", drop, rng)
    splat = canvas(16)
    dab(splat, 8, 8, 4.2, 0.6)
    for i in range(11):
        angle, out = rng.random() * math.tau, rng.uniform(3.0, 6.6)
        dab(splat, 8 + math.cos(angle) * out, 8 + math.sin(angle) * out, rng.uniform(0.7, 1.9), 0.55)
        dab(splat, 8 + math.cos(angle) * out * 0.6, 8 + math.sin(angle) * out * 0.6, 1.3, 0.55)
    save("blood_splat", splat, rng)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    splash()
    ring()
    drops()
