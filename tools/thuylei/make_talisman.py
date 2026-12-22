"""Builds Thuy Lei's talisman: a black disc in a gold rim, his crimson serpent coiled glowing inside it, hung from a gold loop.

Run from the project folder:
    python tools/thuylei/make_talisman.py

Writes the item texture and its model.
"""
import json
import math
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem"
SIZE = 32
CX, CY = 15.5, 18.5
RIM_OUT, RIM_IN = 12.2, 10.4

OUTLINE = (24, 8, 14, 255)
GOLD, GOLD_LIGHT, GOLD_DARK = (214, 160, 62, 255), (255, 222, 128, 255), (140, 92, 34, 255)
FACE, FACE_DEEP = (52, 12, 22, 255), (22, 4, 10, 255)
RED, RED_LIGHT, RED_DARK = (210, 22, 36, 255), (255, 96, 96, 255), (120, 8, 20, 255)
EYE = (255, 236, 200, 255)


def spiral():
    """Points along the coiled serpent, from the tip of its tail in the middle out to its head."""
    points = []
    turns = 1.6
    steps = 400
    for i in range(steps + 1):
        t = i / steps
        angle = -math.pi / 2 + t * turns * math.pi * 2
        radius = 1.2 + t * 6.8
        points.append((CX + math.cos(angle) * radius, CY + math.sin(angle) * radius, t))
    return points


def main():
    image = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = image.load()
    coil = spiral()

    for y in range(SIZE):
        for x in range(SIZE):
            fx, fy = x + 0.5, y + 0.5
            dx, dy = fx - CX, fy - CY
            r = math.hypot(dx, dy)
            # The loop it hangs from, and the bail joining it to the rim
            loop = math.hypot(fx - CX, fy - 4.5)
            if 1.6 <= loop <= 3.0 and fy < 6.8:
                px[x, y] = GOLD_LIGHT if fx < CX else GOLD
            if abs(fx - CX) <= 1.0 and 6.5 <= fy <= 7.6:
                px[x, y] = GOLD_DARK
            if r <= RIM_OUT:
                if r > RIM_IN:
                    # Lit from the top left
                    light = (-dx - dy) / (r + 1e-6)
                    px[x, y] = GOLD_LIGHT if light > 0.55 else GOLD_DARK if light < -0.45 else GOLD
                else:
                    shade = r / RIM_IN
                    px[x, y] = FACE if shade < 0.75 else FACE_DEEP
    # A few notches round the rim, like runes cut in it
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        x = int(CX + math.cos(a) * (RIM_IN + 0.9))
        y = int(CY + math.sin(a) * (RIM_IN + 0.9))
        px[x, y] = GOLD_DARK

    # The serpent: thin at the tail in the middle, thick toward the head, lit down its spine
    for y in range(SIZE):
        for x in range(SIZE):
            fx, fy = x + 0.5, y + 0.5
            best, along = 99.0, 0.0
            for cx, cy, t in coil:
                d = math.hypot(fx - cx, fy - cy)
                if d < best:
                    best, along = d, t
            width = 0.45 + along * 1.05
            if best <= width and math.hypot(fx - CX, fy - CY) <= RIM_IN:
                px[x, y] = RED_LIGHT if best < width * 0.35 and along > 0.25 else RED if best < width * 0.8 else RED_DARK
    # Its head at the end of the coil, with a bright eye and the glint of its horn
    hx, hy, _ = coil[-1]
    for y in range(SIZE):
        for x in range(SIZE):
            if math.hypot(x + 0.5 - hx, y + 0.5 - hy) <= 2.0:
                px[x, y] = RED
    px[int(hx), int(hy)] = EYE
    px[int(hx) + 1, int(hy) - 1] = RED_LIGHT

    # Dark outline round all of it
    filled = {(x, y) for y in range(SIZE) for x in range(SIZE) if px[x, y][3] > 0}
    for x, y in list(filled):
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= nx < SIZE and 0 <= ny < SIZE and (nx, ny) not in filled:
                px[nx, ny] = OUTLINE

    texture = ASSETS / "textures/item/thuy_lei_talisman.png"
    texture.parent.mkdir(parents=True, exist_ok=True)
    image.save(texture)
    model = {"parent": "minecraft:item/generated", "textures": {"layer0": "marblefadegolem:item/thuy_lei_talisman"}}
    (ASSETS / "models/item/thuy_lei_talisman.json").write_text(json.dumps(model, indent=2) + "\n")


if __name__ == "__main__":
    main()
