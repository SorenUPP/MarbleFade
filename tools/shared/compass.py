"""Builds 3D compasses: one item model for each step of the needle, and the overrides that pick between them.

A compass is drawn as a grid seen from the front, each cell with a colour and a thickness. The cells are
joined into boxes standing out equally to the front and back, so it reads the same from either side.
"""
import json
import math

from convert_bbmodel import write_png

FRAMES = 32
SIZE = 40
UNIT = 16.0 / SIZE

# Held, dropped and framed as a flat item is, and turned a little in the inventory to show its depth
DISPLAY = {
    "gui": {"rotation": [12, -22, 0]},
    "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7]},
    "fixed": {"rotation": [0, 180, 0]},
    "thirdperson_righthand": {"translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
}


class Canvas:
    """The cells of one frame: (x, y) from the top left, to (colour, half thickness, glowing)."""

    def __init__(self):
        self.cells = {}

    def put(self, x, y, colour, depth, glow=False):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.cells[x, y] = (colour, depth, glow)

    def disc(self, cx, cy, radius, paint):
        """paint(dx, dy, distance) gives (colour, depth[, glow]) or None for each cell within the radius."""
        for y in range(SIZE):
            for x in range(SIZE):
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                d = math.hypot(dx, dy)
                if d <= radius:
                    cell = paint(dx, dy, d)
                    if cell:
                        self.put(x, y, *cell)

    def blade(self, start, end, width, body, core, depth, tip=None, leaf=False, glow=False):
        """A spike, or with leaf a feather, from start to end with a line down it, thinning towards the end."""
        (x0, y0), (x1, y1) = start, end
        length = math.hypot(x1 - x0, y1 - y0)
        ux, uy = (x1 - x0) / length, (y1 - y0) / length
        for y in range(SIZE):
            for x in range(SIZE):
                px, py = x + 0.5 - x0, y + 0.5 - y0
                along, across = (px * ux + py * uy) / length, px * -uy + py * ux
                if not 0 <= along <= 1:
                    continue
                reach = width * (math.sin(math.pi * (0.12 + 0.82 * along)) if leaf else 1 - along * 0.85)
                if abs(across) > reach:
                    continue
                middle = abs(across) < 0.6 and along < 0.82
                colour = core if middle else tip if tip and along > 0.7 else body
                self.put(x, y, colour, depth * (1 - along * 0.45) + (0.2 if middle else 0.0), glow and middle)

    def outline(self, colour):
        """A thinner dark edge about whatever has been drawn so far, which bevels it."""
        edge = {}
        for (x, y), (_, depth, _) in self.cells.items():
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                beside = x + dx, y + dy
                if beside not in self.cells:
                    edge[beside] = max(edge.get(beside, 0.0), depth * 0.6)
        for (x, y), depth in edge.items():
            self.put(x, y, colour, depth)


def boxes(cells):
    """Joins like cells into as few rectangles as a simple sweep finds."""
    left = dict(cells)
    for x, y in sorted(cells, key=lambda c: (c[1], c[0])):
        kind = left.get((x, y))
        if kind is None:
            continue
        x1 = x + 1
        while left.get((x1, y)) == kind:
            x1 += 1
        y1 = y + 1
        while all(left.get((i, y1)) == kind for i in range(x, x1)):
            y1 += 1
        for i in range(x, x1):
            for j in range(y, y1):
                del left[i, j]
        yield x, y, x1, y1, kind


def element(cells, box, uvs):
    x0, y0, x1, y1, (colour, depth, glow) = box
    # A side is only drawn where something beside it is thinner and leaves it bare
    beside = {"west": [(x0 - 1, y) for y in range(y0, y1)], "east": [(x1, y) for y in range(y0, y1)],
              "up": [(x, y0 - 1) for x in range(x0, x1)], "down": [(x, y1) for x in range(x0, x1)]}
    sides = [side for side, row in beside.items() if any(c not in cells or cells[c][1] < depth for c in row)]
    face = {"uv": uvs[colour], "texture": "#p"}
    part = {"from": [round(x0 * UNIT, 3), round((SIZE - y1) * UNIT, 3), round(8 - depth, 3)],
            "to": [round(x1 * UNIT, 3), round((SIZE - y0) * UNIT, 3), round(8 + depth, 3)],
            "faces": {side: face for side in ["north", "south", *sides]}}
    if glow:
        part["neoforge_data"] = {"block_light": 15, "sky_light": 15}
    return part


def swatches(path, colours):
    """One small square of each colour, and where each lies on the sheet."""
    assert len(colours) <= 64, "too many colours for the sheet"
    rows = [[b"\0\0\0\0"] * 16 for _ in range(16)]
    uvs = {}
    for i, colour in enumerate(colours):
        left, top = i % 8 * 2, i // 8 * 2
        for x in range(left, left + 2):
            for y in range(top, top + 2):
                rows[y][x] = bytes((*colour, 255))
        uvs[colour] = [left + 0.5, top + 0.5, left + 1.5, top + 1.5]
    write_png(path, rows)
    return uvs


def write_compass(assets, name, frame):
    """frame(index) gives the Canvas of one step of the needle. Frame 16 points straight up."""
    textures, models = assets / "textures/item", assets / "models/item"
    textures.mkdir(parents=True, exist_ok=True)

    def model_name(index):
        return name if index == FRAMES // 2 else f"{name}_{index:02d}"

    frames = [frame(index).cells for index in range(FRAMES)]
    uvs = swatches(textures / f"{name}.png", sorted({cell[0] for cells in frames for cell in cells.values()}))
    base = {"gui_light": "front", "display": DISPLAY}
    (models / "compass_base.json").write_text(json.dumps(base, indent=2) + "\n", encoding="utf-8")
    # The same steps the vanilla compass takes: each frame covers a 32nd of a turn, centred on its direction
    steps = [(0.0, FRAMES // 2)] + [((2 * k - 1) / 64, (FRAMES // 2 + k) % FRAMES) for k in range(1, FRAMES)]
    steps.append((63 / 64, FRAMES // 2))
    for index, cells in enumerate(frames):
        texture = f"marblefadegolem:item/{name}"
        model = {"parent": "marblefadegolem:item/compass_base", "textures": {"p": texture, "particle": texture},
                 "elements": [element(cells, box, uvs) for box in boxes(cells)]}
        if index == FRAMES // 2:
            model["overrides"] = [{"predicate": {"angle": angle}, "model": f"marblefadegolem:item/{model_name(i)}"}
                                  for angle, i in steps]
        (models / f"{model_name(index)}.json").write_text(json.dumps(model, separators=(",", ":")) + "\n",
                                                          encoding="utf-8")
    print(f"wrote {FRAMES} {name} models, {len(frames[0])} cells, {len(list(boxes(frames[0])))} boxes")
