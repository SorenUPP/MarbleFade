"""Draws the Feather Compass: a gold ring borne on two small wings, with a feather for its needle.

Run from the project folder:
    python tools/rodovia/make_feather_compass.py

Writes the 32 frames of the needle and the item models that pick between them.
"""
import json
import math
import sys
from pathlib import Path

sys.path.append(str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem"
SIZE, FRAMES = 32, 32
MIDDLE_X, MIDDLE_Y = 16.0, 17.0

OUTLINE = (38, 30, 40)
FACE, FACE_LIGHT = (44, 40, 58), (66, 60, 84)
GOLD, GOLD_LIGHT, GOLD_DARK = (214, 170, 70), (255, 226, 130), (150, 108, 40)
WHITE, SHADE = (244, 245, 250), (188, 192, 210)
TAIL = (128, 104, 168)


def feather(pixels, start, end, width, body, quill, tip=None):
    """A leaf shape from start to end with a quill down it."""
    (x0, y0), (x1, y1) = start, end
    length = math.hypot(x1 - x0, y1 - y0)
    ux, uy = (x1 - x0) / length, (y1 - y0) / length
    for y in range(SIZE):
        for x in range(SIZE):
            px, py = x + 0.5 - x0, y + 0.5 - y0
            along, across = (px * ux + py * uy) / length, px * -uy + py * ux
            if 0 <= along <= 1 and abs(across) <= width * math.sin(math.pi * (0.12 + 0.82 * along)):
                colour = tip if tip and along > 0.72 else body
                pixels[x, y] = quill if abs(across) < 0.55 and along < 0.8 else colour


def outline(pixels):
    edge = {(x + dx, y + dy) for x, y in pixels for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))}
    for x, y in edge - set(pixels):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            pixels[x, y] = OUTLINE


def frame(index):
    pixels = {}
    # Three feathers a side, fanning out behind the ring
    for side in (-1, 1):
        for start, end, width in (((6, -2), (15, -13), 2.3), ((7, 0), (15.5, -6), 2.2), ((7, 2), (14.5, 2), 1.9)):
            feather(pixels, (MIDDLE_X + side * start[0], MIDDLE_Y + start[1]),
                    (MIDDLE_X + side * end[0], MIDDLE_Y + end[1]), width, WHITE, SHADE, GOLD_LIGHT)
    outline(pixels)
    # The ring, lit from above, and the dark face inside it
    for y in range(SIZE):
        for x in range(SIZE):
            dx, dy = x + 0.5 - MIDDLE_X, y + 0.5 - MIDDLE_Y
            d = math.hypot(dx, dy)
            if d <= 11.0:
                if d > 10.0:
                    pixels[x, y] = OUTLINE
                elif d > 7.8:
                    pixels[x, y] = GOLD_LIGHT if dy < -5 else GOLD_DARK if dy > 5 else GOLD
                else:
                    pixels[x, y] = FACE_LIGHT if d > 6.6 else FACE
            # A little halo above the ring
            halo = math.hypot(dx / 5.0, (dy + 13.5) / 2.0)
            if 0.6 <= halo <= 1.15:
                pixels[x, y] = GOLD_LIGHT
    for turn in range(4):  # the four quarters, marked on the face
        a = turn * math.pi / 2
        pixels[int(MIDDLE_X - 0.5 + 6.4 * math.sin(a)), int(MIDDLE_Y - 0.5 - 6.4 * math.cos(a))] = GOLD
    # The needle: frame 16 points up, and later frames turn clockwise
    a = (index - FRAMES // 2) * 2 * math.pi / FRAMES
    ux, uy = math.sin(a), -math.cos(a)
    feather(pixels, (MIDDLE_X, MIDDLE_Y), (MIDDLE_X - ux * 4.5, MIDDLE_Y - uy * 4.5), 0.9, TAIL, TAIL)
    feather(pixels, (MIDDLE_X - ux, MIDDLE_Y - uy), (MIDDLE_X + ux * 9.0, MIDDLE_Y + uy * 9.0), 2.5,
            WHITE, SHADE, GOLD_LIGHT)
    pixels[int(MIDDLE_X), int(MIDDLE_Y)] = GOLD_LIGHT
    return [[bytes((*pixels[x, y], 255)) if (x, y) in pixels else b"\0\0\0\0" for x in range(SIZE)]
            for y in range(SIZE)]


def model_name(index):
    return "feather_compass" if index == FRAMES // 2 else f"feather_compass_{index:02d}"


def main():
    textures, models = ASSETS / "textures/item", ASSETS / "models/item"
    textures.mkdir(parents=True, exist_ok=True)
    # The same steps the vanilla compass takes: each frame covers a 32nd of a turn, centred on its direction
    steps = [(0.0, FRAMES // 2)] + [((2 * k - 1) / 64, (FRAMES // 2 + k) % FRAMES) for k in range(1, FRAMES)]
    steps.append((63 / 64, FRAMES // 2))
    for index in range(FRAMES):
        write_png(textures / f"feather_compass_{index:02d}.png", frame(index))
        model = {"parent": "item/generated", "textures": {"layer0": f"marblefadegolem:item/feather_compass_{index:02d}"}}
        if index == FRAMES // 2:
            model["overrides"] = [{"predicate": {"angle": angle}, "model": f"marblefadegolem:item/{model_name(i)}"}
                                  for angle, i in steps]
        (models / f"{model_name(index)}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {FRAMES} compass frames")


if __name__ == "__main__":
    main()
