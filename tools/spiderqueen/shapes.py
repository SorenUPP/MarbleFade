"""What the brood's model scripts share: boxes, bones and round shapes, the colours they are painted with, and saving
them as a .bbmodel."""
import base64, json, math, random, tempfile, uuid
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import write_png
from geometry import angles, cross, normalise

ROOT = Path(__file__).resolve().parents[2]
FACES = ("north", "south", "east", "west", "up", "down")
SHEET, TILE = 256, 64

# each material is one tile of the texture: its shades, darkest first
PALETTE = {
    "chitin": [(24, 18, 26), (33, 25, 35), (43, 32, 44), (56, 42, 56)],
    "shell": [(40, 28, 42), (54, 38, 54), (68, 48, 66), (86, 62, 80)],
    "black": [(10, 8, 12), (16, 12, 18), (22, 17, 24)],
    "hair": [(78, 62, 70), (100, 82, 88), (124, 104, 106)],
    "red": [(128, 8, 18), (164, 14, 24), (196, 24, 32)],
    "ember": [(222, 56, 36), (244, 92, 44), (255, 128, 60)],
    "eye": [(214, 10, 20), (246, 24, 30), (255, 48, 44)],
    "glint": [(255, 186, 150), (255, 222, 200)],
    "fang": [(148, 110, 74), (184, 146, 100), (214, 182, 132)],
    "venom": [(112, 196, 40), (150, 232, 58), (192, 255, 92)],
    "horn": [(172, 132, 62), (208, 168, 82), (236, 204, 116)],
    "silk": [(188, 188, 178), (208, 208, 198), (226, 226, 216), (240, 240, 232)],
    "egg": [(196, 184, 150), (214, 204, 168), (232, 224, 190)],
    "brood": [(74, 58, 52), (102, 80, 68)],
}

rng = random.Random(21)
PARTS, JOINTS = {}, {}


# ---- shapes -------------------------------------------------------------------------------------------------
def block(part, material, centre, size, degrees=(0, 0, 0), origin=None):
    PARTS[part].append({"material": material, "from": [c - s / 2 for c, s in zip(centre, size)],
                        "to": [c + s / 2 for c, s in zip(centre, size)], "rotation": list(degrees),
                        "origin": list(origin or centre)})


def bone(part, material, a, b, width, depth=None, over=0.4):
    """A box running from a to b."""
    along = normalise([q - p for p, q in zip(a, b)])
    ref = (0.0, 1.0, 0.0) if abs(along[2]) > 0.9 else (0.0, 0.0, -1.0)
    lean = sum(r * c for r, c in zip(ref, along))
    out = normalise([r - c * lean for r, c in zip(ref, along)])
    centre = [(p + q) / 2 for p, q in zip(a, b)]
    block(part, material, centre, (width, math.dist(a, b) + over, depth or width),
          angles(cross(along, out), along, out))


def taper(part, material, points, start, end):
    """A run of bones through these points, thinning from start to end."""
    for i, (a, b) in enumerate(zip(points, points[1:])):
        wide = start + (end - start) * i / max(1, len(points) - 2)
        bone(part, material, a, b, wide)


def rounded(part, material, centre, size):
    """Three boxes crossed into something close to a ball."""
    w, h, d = size
    block(part, material, centre, (w, h * 0.72, d * 0.72))
    block(part, material, centre, (w * 0.72, h, d * 0.72))
    block(part, material, centre, (w * 0.72, h * 0.72, d))
    block(part, material, centre, (w * 0.88, h * 0.88, d * 0.88))


def ball(part, material, centre, radii, layers=7):
    """A round body built in slices from front to back, each cross-section stepped round."""
    rx, ry, rz = radii
    for i in range(layers):
        t = (i + 0.5) / layers * 2 - 1
        k = math.sqrt(1 - t * t * 0.9)
        deep = rz * 2 / layers + 0.1
        for j, lean in enumerate((20, 37, 53, 70)):
            c, s = math.cos(math.radians(lean)), math.sin(math.radians(lean))
            block(part, material, (centre[0], centre[1], centre[2] + t * rz),
                  (rx * 2 * k * c, ry * 2 * k * s, deep - 0.03 * j))


def bristles(part, centre, radii, count, length, up=-0.2):
    """Stiff hairs standing out of a rounded shape."""
    for _ in range(count):
        while True:
            d = normalise([rng.uniform(-1, 1) for _ in range(3)])
            if d[1] > up:
                break
        root = [c + r * x * 0.96 for c, r, x in zip(centre, radii, d)]
        tip = [p + x * length * rng.uniform(0.6, 1.3) for p, x in zip(root, d)]
        tip[2] += length * 0.4  # swept back
        bone(part, "hair", root, tip, 0.3, over=0.0)


# ---- writing it out -------------------------------------------------------------------------------------------
def texture():
    paint = random.Random(5)
    rows = [[bytes((0, 0, 0, 0))] * SHEET for _ in range(SHEET)]
    for index, (name, shades) in enumerate(PALETTE.items()):
        left, top = index % (SHEET // TILE) * TILE, index // (SHEET // TILE) * TILE
        # blotches two pixels wide, speckled with single ones
        coarse = [[paint.randrange(len(shades)) for _ in range(TILE // 2)] for _ in range(TILE // 2)]
        for y in range(TILE):
            for x in range(TILE):
                shade = coarse[y // 2][x // 2]
                if paint.random() < 0.18:
                    shade = paint.randrange(len(shades))
                if name == "silk" and (x + y) % 5 == 0:
                    shade = len(shades) - 1
                rows[top + y][left + x] = bytes((*shades[shade], 255))
    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "queen.png"
        write_png(png, rows)
        return "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


def write(name):
    """Paints the shapes gathered in PARTS and saves them as <name>.bbmodel."""
    names = list(PALETTE)
    elements, groups, outliner = [], [], []
    for part, shapes in PARTS.items():
        children = []
        for shape in shapes:
            index = names.index(shape["material"])
            left, top = index % (SHEET // TILE) * TILE, index // (SHEET // TILE) * TILE
            w, h, d = (b - a for a, b in zip(shape["from"], shape["to"]))
            faces = {}
            for face in FACES:
                across, down = {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h),
                                "up": (w, d), "down": (w, d)}[face]
                # a pixel of texture to a pixel of model, from a random spot in the tile
                across, down = (min(TILE, max(1, round(n))) for n in (across, down))
                u, v = left + rng.randrange(TILE - across + 1), top + rng.randrange(TILE - down + 1)
                faces[face] = {"uv": [u, v, u + across, v + down], "texture": 0}
            elements.append({"name": shape["material"], "type": "cube", "uuid": new_id(), "box_uv": False,
                             "from": [round(c, 4) for c in shape["from"]], "to": [round(c, 4) for c in shape["to"]],
                             "rotation": [round(c, 4) for c in shape["rotation"]],
                             "origin": [round(c, 4) for c in shape["origin"]], "faces": faces})
            children.append(elements[-1]["uuid"])
        group = new_id()
        groups.append({"name": part, "uuid": group, "origin": [round(c, 4) for c in JOINTS[part]],
                       "rotation": [0, 0, 0]})
        outliner.append({"uuid": group, "isOpen": False, "children": children})

    model = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": name,
             "resolution": {"width": SHEET, "height": SHEET}, "elements": elements, "groups": groups,
             "outliner": outliner,
             "textures": [{"name": name, "id": "0", "uuid": new_id(), "width": SHEET, "height": SHEET,
                           "uv_width": SHEET, "uv_height": SHEET, "source": texture()}]}
    target = ROOT / f"models/spiderqueen/{name}.bbmodel"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(model), encoding="utf-8")
    print(f"{name}: {len(elements)} cubes")

