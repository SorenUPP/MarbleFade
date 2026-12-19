"""Models the Blade of Rodovia: one great feather for a blade, white and gold on its light side, black and crimson on
its dark side, rising from two small wings and a halo.

Run from the project folder:
    python tools/rodovia/make_rodovia_blade.py

Writes the Blockbench project, the item model the game draws, its colours, and the icons of the sword's two effects.
"""
import base64
import json
import math
import sys
import uuid
from pathlib import Path

sys.path.append(str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/marblefadegolem"
PROJECT = ROOT / "models/rodovia/blade_of_rodovia.bbmodel"
NAME = "blade_of_rodovia"

# Sixteen colours, four to a row, each a square of four pixels in the texture
COLOURS = {
    "white": (246, 247, 252), "pearl": (214, 218, 232), "shade": (170, 176, 198), "gold_light": (255, 228, 132),
    "gold": (218, 172, 68), "gold_dark": (148, 104, 36), "glow": (255, 250, 205), "black": (30, 24, 36),
    "night": (52, 40, 66), "violet": (86, 60, 112), "crimson": (176, 20, 40), "blood": (104, 6, 22),
    "ember": (232, 56, 66), "grip": (44, 34, 46), "gem": (255, 206, 72), "outline": (20, 16, 26),
}

elements = []


def box(name, low, high, colour, turn=0.0, origin=None):
    """A cuboid, optionally turned about the axis that runs through the blade's flat."""
    elements.append({"name": name, "from": [round(v, 3) for v in low], "to": [round(v, 3) for v in high],
                     "colour": colour, "turn": turn, "origin": origin or [8, 8, 8]})


def slab(name, x0, x1, y0, y1, depth, colour, **kwargs):
    box(name, (min(x0, x1), y0, 8 - depth / 2), (max(x0, x1), y1, 8 + depth / 2), colour, **kwargs)


def blade():
    base, tip, step = 4.0, 29.0, 1.25
    rows = int((tip - base) / step)
    for i in range(rows):
        t = i / (rows - 1)
        y0, y1 = base + i * step, base + (i + 1) * step
        wide = 0.7 + 5.4 * math.sin(math.pi * (0.12 + 0.83 * t)) ** 0.8
        for side, inner, outer, edge in ((-1, "white", "pearl", "gold_light"), (1, "night", "black", "crimson")):
            # Splits in the vane, at different heights on each side, as a real feather has
            split = i in ((5, 12) if side < 0 else (8, 15))
            reach = wide * (0.55 if split else 1.0)
            slab("vane", 8 + side * 0.6, 8 + side * reach * 0.55, y0, y1, 1.4, inner)
            slab("vane", 8 + side * reach * 0.55, 8 + side * reach * 0.86, y0, y1, 1.0, outer)
            slab("edge", 8 + side * reach * 0.86, 8 + side * reach, y0, y1, 0.6, edge)
            if i % 3 == 1 and not split and 0.18 < t < 0.85:
                # Barbs sweeping up and out past the edge
                x = 8 + side * (reach - 0.4)
                slab("barb", x - 0.45, x + 0.45, y0, y0 + 3.2, 0.5, edge, turn=-side * 45.0, origin=[x, y0, 8])
                slab("grain", 8 + side * 1.0, 8 + side * reach * 0.8, y0 + 0.3, y0 + 0.75, 1.55,
                     "shade" if side < 0 else "violet" if i % 6 == 1 else "blood")
    slab("point", 7.4, 8.6, tip, tip + 1.8, 0.8, "gold_light")
    slab("point", 7.7, 8.3, tip + 1.8, tip + 3.0, 0.6, "glow")
    # The quill, standing proud of both faces
    slab("quill", 7.35, 8.0, base - 0.5, 24.0, 2.0, "gold_light")
    slab("quill", 8.0, 8.65, base - 0.5, 24.0, 2.0, "gold")
    slab("quill", 7.65, 8.35, 24.0, tip + 0.5, 1.7, "gold_light")
    for y in (7.0, 11.5, 16.0, 20.5):
        slab("rune", 7.7, 8.3, y, y + 0.9, 2.3, "glow" if y < 14 else "ember")


def guard():
    # Two small wings: three feathers a side, fanning out from the foot of the blade
    for side, feathers, tipped in ((-1, ("white", "pearl", "shade"), "gold_light"), (1, ("black", "night", "violet"), "crimson")):
        for index, (colour, length, rise) in enumerate(zip(feathers, (8.0, 6.8, 5.4), (45.0, 22.5, 0.0))):
            y = 3.6 - index * 1.1
            start, end = 8 + side * 0.8, 8 + side * (0.8 + length)
            pivot = [start, y, 8]
            slab("wing", start, end - side * 1.8, y - 0.75, y + 0.75, 1.9 - index * 0.3, colour, turn=side * rise, origin=pivot)
            slab("wingtip", end - side * 1.8, end, y - 0.5, y + 0.5, 1.6 - index * 0.3, tipped, turn=side * rise, origin=pivot)
    slab("guard", 5.8, 10.2, 1.2, 4.2, 2.6, "gold")
    slab("guard", 6.6, 9.4, 4.2, 5.0, 2.3, "gold_light")
    box("jewel", (7.0, 1.7, 6.3), (9.0, 3.7, 9.7), "gem", turn=45.0, origin=[8, 2.7, 8])
    # A halo standing round the guard
    for i in range(24):
        a = 2 * math.pi * i / 24
        x, y = 8 + 5.6 * math.sin(a), 3.0 + 5.6 * math.cos(a)
        box("halo", (x - 0.55, y - 0.55, 6.5), (x + 0.55, y + 0.55, 7.1), "gold_light" if i % 2 else "glow")


def grip():
    slab("grip", 7.1, 8.9, -8.0, 1.2, 1.8, "grip")
    for y, colour in ((-7.0, "gold"), (-4.6, "gold_light"), (-2.2, "gold_light"), (0.2, "gold")):
        slab("band", 6.9, 9.1, y, y + 0.7, 2.2, colour)
    slab("pommel", 6.6, 9.4, -9.4, -8.0, 2.6, "gold")
    box("pommel_jewel", (7.0, -11.6, 7.2), (9.0, -9.6, 8.8), "ember", turn=45.0, origin=[8, -10.6, 8])
    slab("feather", 7.6, 8.4, -14.0, -11.6, 0.6, "white", turn=-22.5, origin=[8, -11.6, 8])
    slab("feather", 7.6, 8.4, -13.4, -11.6, 0.6, "black", turn=22.5, origin=[8, -11.6, 8])


def swatch(colour):
    index = list(COLOURS).index(colour)
    u, v = index % 4 * 4, index // 4 * 4
    return [u + 1, v + 1, u + 3, v + 3]


def texture():
    names = list(COLOURS)
    return [[bytes((*COLOURS[names[y // 4 * 4 + x // 4]], 255)) for x in range(16)] for y in range(16)]


# How it sits in the hand, in the inventory and on the ground. The grip lies well below the model's middle.
DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, -90, 10], "translation": [0, 8, 0], "scale": [0.85, 0.85, 0.85]},
    "thirdperson_lefthand": {"rotation": [0, 90, -10], "translation": [0, 8, 0], "scale": [0.85, 0.85, 0.85]},
    "firstperson_righthand": {"rotation": [0, -90, -20], "translation": [1.13, 6.4, 2.3], "scale": [0.68, 0.68, 0.68]},
    "firstperson_lefthand": {"rotation": [0, 90, 20], "translation": [1.13, 6.4, 2.3], "scale": [0.68, 0.68, 0.68]},
    "gui": {"rotation": [0, 0, -45], "translation": [-0.4, -0.4, 0], "scale": [0.44, 0.44, 0.44]},
    "fixed": {"rotation": [0, 0, -45], "translation": [-0.5, -0.5, 0], "scale": [0.55, 0.55, 0.55]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 4, 0], "scale": [0.5, 0.5, 0.5]},
}

FACES = ("north", "south", "east", "west", "up", "down")


def build():
    elements.clear()
    blade()
    guard()
    grip()
    return elements


def item_model():
    out = []
    for e in elements:
        entry = {"from": e["from"], "to": e["to"],
                 "faces": {face: {"uv": swatch(e["colour"]), "texture": "#blade"} for face in FACES}}
        if e["turn"]:
            entry["rotation"] = {"angle": e["turn"], "axis": "z", "origin": e["origin"]}
        out.append(entry)
    path = f"marblefadegolem:item/{NAME}"
    return {"gui_light": "front", "textures": {"blade": path, "particle": path}, "elements": out, "display": DISPLAY}


def project(png):
    cubes = []
    for index, e in enumerate(elements):
        cubes.append({"name": e["name"], "type": "cube", "uuid": str(uuid.uuid5(uuid.NAMESPACE_OID, f"{NAME}{index}")),
                      "from": e["from"], "to": e["to"], "origin": e["origin"], "rotation": [0, 0, e["turn"]],
                      "box_uv": False,
                      "faces": {face: {"uv": swatch(e["colour"]), "texture": 0} for face in FACES}})
    return {"meta": {"format_version": "4.5", "model_format": "java_block", "box_uv": False}, "name": NAME,
            "resolution": {"width": 16, "height": 16}, "elements": cubes, "outliner": [c["uuid"] for c in cubes],
            "textures": [{"name": f"{NAME}.png", "id": "0", "uuid": str(uuid.uuid5(uuid.NAMESPACE_OID, NAME)),
                          "source": "data:image/png;base64," + base64.b64encode(png).decode("ascii")}],
            "display": DISPLAY}


def icon(path, rows):
    """An effect's little picture, from rows of letters."""
    ink = {"r": COLOURS["crimson"], "d": COLOURS["blood"], "e": COLOURS["ember"], "g": COLOURS["gold"],
           "l": COLOURS["gold_light"], "w": COLOURS["white"]}
    write_png(path, [[bytes((*ink[c], 255)) if c in ink else b"\0\0\0\0" for c in row.ljust(18, ".")] for row in rows])


def main():
    build()
    textures = ASSETS / "textures/item"
    textures.mkdir(parents=True, exist_ok=True)
    write_png(textures / f"{NAME}.png", texture())
    (ASSETS / f"models/item/{NAME}.json").write_text(json.dumps(item_model(), indent=1) + "\n", encoding="utf-8")
    PROJECT.parent.mkdir(parents=True, exist_ok=True)
    PROJECT.write_text(json.dumps(project((textures / f"{NAME}.png").read_bytes())) + "\n", encoding="utf-8")
    effects = ASSETS / "textures/mob_effect"
    effects.mkdir(parents=True, exist_ok=True)
    blank = "." * 18
    icon(effects / "bleeding.png", [blank, "........dd", "........rr", ".......drrd", ".......rrrr", "......drrrrd",
                                    "......rrrrrr", ".....drerrrrd", ".....rerrrrrr", "....drerrrrrrd", "....rrerrrrrrr",
                                    "....rrreerrrrr", "....drrrrrrrrd", ".....drrrrrrd", "......ddrrdd", blank, blank, blank])
    icon(effects / "stunned.png", [blank, "......llllll", "....ll......ll", "....g........g", "....ll......ll",
                                   "......gggggg", blank, "....w.......w", "...www.....www", "....w.......w", blank,
                                   "........w", ".......www", "......wwlww", ".......www", "........w", blank, blank])
    print(f"wrote {NAME}: {len(elements)} cuboids")


if __name__ == "__main__":
    main()
