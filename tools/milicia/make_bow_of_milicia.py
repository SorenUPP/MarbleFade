"""Builds the Bow of Milicia: a compound bow of plated gunmetal, cyan circuits glowing down its limbs, pulley cams at
its tips, a targeting emitter on its riser and a string of light.

Run from the project folder:
    python tools/milicia/make_bow_of_milicia.py

Writes the bow's texture at rest and at the three stages of its draw, with their models.
"""
import json
import math
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem"
SIZE = 32
NAME = "bow_of_milicia"

OUTLINE = (12, 14, 20, 255)
DARK, METAL, LIGHT, SHINE = (34, 38, 48, 255), (72, 80, 96, 255), (132, 142, 160, 255), (196, 206, 220, 255)
CYAN, CYAN_LIGHT, CYAN_DEEP = (0, 214, 255, 255), (170, 250, 255, 255), (0, 120, 170, 255)
STRING = (90, 236, 255, 255)
RED = (255, 60, 70, 255)

# The limb is an arc round a point off the lower right, from its top tip to its bottom tip
CENTRE = (29.0, 29.0)
RADIUS = 25.0
TOP = (CENTRE[0], CENTRE[1] - RADIUS)
BOTTOM = (CENTRE[0] - RADIUS, CENTRE[1])
TIP_TOP = (CENTRE[0] - 1.5, CENTRE[1] - RADIUS + 0.5)
TIP_BOTTOM = (CENTRE[0] - RADIUS + 0.5, CENTRE[1] - 1.5)
# How far back the string is drawn at each stage, along the way the arrow points
PULLS = {"": 0.0, "_pulling_0": 2.5, "_pulling_1": 4.5, "_pulling_2": 6.5}


def segment_distance(p, a, b):
    ax, ay = a
    bx, by = b
    dx, dy = bx - ax, by - ay
    length = dx * dx + dy * dy
    t = 0.0 if length == 0 else max(0.0, min(1.0, ((p[0] - ax) * dx + (p[1] - ay) * dy) / length))
    return math.hypot(p[0] - (ax + dx * t), p[1] - (ay + dy * t))


class Canvas:
    def __init__(self):
        self.image = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        self.px = self.image.load()

    def each(self):
        for y in range(SIZE):
            for x in range(SIZE):
                yield x, y, (x + 0.5, y + 0.5)

    def line(self, a, b, width, colour):
        for x, y, p in self.each():
            if segment_distance(p, a, b) <= width / 2:
                self.px[x, y] = colour

    def disc(self, centre, radius, colour):
        for x, y, p in self.each():
            if math.hypot(p[0] - centre[0], p[1] - centre[1]) <= radius:
                self.px[x, y] = colour

    def outline(self):
        filled = {(x, y) for x, y, _ in self.each() if self.px[x, y][3] > 0}
        for x, y in list(filled):
            for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if 0 <= nx < SIZE and 0 <= ny < SIZE and (nx, ny) not in filled:
                    self.px[nx, ny] = OUTLINE


def limb(canvas):
    """The two plated limbs and the riser between them."""
    for x, y, p in canvas.each():
        dx, dy = p[0] - CENTRE[0], p[1] - CENTRE[1]
        r = math.hypot(dx, dy)
        angle = math.degrees(math.atan2(dy, dx)) % 360
        if not 182 <= angle <= 268:
            continue
        # Thicker at the riser in the middle, thinning to the tips
        middle = abs(angle - 225) / 43
        half = 2.2 - 0.9 * middle
        offset = r - RADIUS
        if abs(offset) > half:
            continue
        # Plates with seams between them, lit on the outer edge, a circuit glowing along the inner one
        seam = (angle - 182) % 9 < 1.0 and middle > 0.18
        if seam:
            colour = DARK
        elif offset < -half + 0.9:
            colour = CYAN if middle > 0.12 else CYAN_LIGHT
        elif offset > half - 0.9:
            colour = SHINE if angle < 225 else LIGHT
        else:
            colour = METAL
        canvas.px[x, y] = colour
    # The riser: a block of dark metal over the middle of the arc, a grip wrapped round it
    mid = math.radians(225)
    rx, ry = CENTRE[0] + math.cos(mid) * RADIUS, CENTRE[1] + math.sin(mid) * RADIUS
    canvas.line((rx - 2.0, ry + 2.0), (rx + 2.0, ry - 2.0), 3.6, DARK)
    canvas.line((rx - 1.6, ry + 1.6), (rx + 1.6, ry - 1.6), 1.6, METAL)
    # The targeting emitter, out in front of the riser: a red lens in a cyan ring
    ex, ey = rx - 2.8, ry - 2.8
    canvas.disc((ex, ey), 1.9, CYAN_DEEP)
    canvas.disc((ex, ey), 1.0, RED)


def cams(canvas):
    """The pulley cams at either tip, each a wheel round a glowing hub."""
    for tip in (TIP_TOP, TIP_BOTTOM):
        canvas.disc(tip, 2.6, DARK)
        canvas.disc(tip, 1.8, LIGHT)
        canvas.disc(tip, 0.9, CYAN_LIGHT)


def bowstring(canvas, pull):
    """The string of light: straight across at rest, drawn back to the nock as it is pulled."""
    mid = ((TIP_TOP[0] + TIP_BOTTOM[0]) / 2, (TIP_TOP[1] + TIP_BOTTOM[1]) / 2)
    nock = (mid[0] + pull / math.sqrt(2), mid[1] + pull / math.sqrt(2))
    canvas.line(TIP_TOP, nock, 1.0, STRING)
    canvas.line(nock, TIP_BOTTOM, 1.0, STRING)
    return nock


def arrow(canvas, nock):
    """An arrow on the string: a dark shaft, cyan fletching at the nock and a head of light at the front."""
    ahead = (-1 / math.sqrt(2), -1 / math.sqrt(2))
    head = (5.0, 5.0)
    shaft_end = (head[0] + 2.2, head[1] + 2.2)
    canvas.line(nock, shaft_end, 1.2, LIGHT)
    canvas.line((nock[0] + ahead[0] * 0.5, nock[1] + ahead[1] * 0.5),
                (nock[0] + ahead[0] * 3.0, nock[1] + ahead[1] * 3.0), 2.4, CYAN_DEEP)
    canvas.line(shaft_end, head, 2.6, CYAN)
    canvas.line(shaft_end, head, 1.0, CYAN_LIGHT)


def build(suffix, pull):
    canvas = Canvas()
    nock = bowstring(canvas, pull)
    if suffix:
        arrow(canvas, nock)
    limb(canvas)
    cams(canvas)
    canvas.outline()
    path = ASSETS / f"textures/item/{NAME}{suffix}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    canvas.image.save(path)


def models():
    # Held as the game's own bow is
    bow = {"parent": "minecraft:item/generated", "display": {
        "thirdperson_righthand": {"rotation": [-80, 260, -40], "translation": [-1, -2, 2.5], "scale": [0.9, 0.9, 0.9]},
        "thirdperson_lefthand": {"rotation": [-80, -280, 40], "translation": [-1, -2, 2.5], "scale": [0.9, 0.9, 0.9]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    }}
    bow["textures"] = {"layer0": f"marblefadegolem:item/{NAME}"}
    bow["overrides"] = [
        {"predicate": {"pulling": 1}, "model": f"marblefadegolem:item/{NAME}_pulling_0"},
        {"predicate": {"pulling": 1, "pull": 0.65}, "model": f"marblefadegolem:item/{NAME}_pulling_1"},
        {"predicate": {"pulling": 1, "pull": 0.9}, "model": f"marblefadegolem:item/{NAME}_pulling_2"},
    ]
    folder = ASSETS / "models/item"
    (folder / f"{NAME}.json").write_text(json.dumps(bow, indent=2) + "\n")
    for i in range(3):
        stage = {"parent": f"marblefadegolem:item/{NAME}",
                 "textures": {"layer0": f"marblefadegolem:item/{NAME}_pulling_{i}"}}
        (folder / f"{NAME}_pulling_{i}.json").write_text(json.dumps(stage, indent=2) + "\n")


def main():
    for suffix, pull in PULLS.items():
        build(suffix, pull)
    models()


if __name__ == "__main__":
    main()
