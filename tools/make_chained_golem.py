"""Builds the Chained Golem's Blockbench model from the plain base: a round carved pumpkin head, chains and
shackles, a hunched back and a few long ice spikes. Run from the project folder:
    python tools/make_chained_golem.py

Reads chainedgolem_base.bbmodel and writes chainedgolem.bbmodel. Change the base or this script, not the
result, or the next run overwrites your edit.
"""
import base64, json, math, random, tempfile, uuid
from pathlib import Path

from convert_bbmodel import corners, write_png

ROOT = Path(__file__).resolve().parent.parent
SHEET = 256
FACES = ("north", "south", "east", "west", "up", "down")

ICE = [(52, 104, 190), (70, 130, 214), (96, 160, 232), (150, 200, 244)]
FROST = [(184, 214, 236), (214, 234, 246), (244, 251, 255)]
IRON = [(30, 33, 42), (50, 55, 66), (74, 80, 94), (112, 120, 136)]
RUST = (112, 74, 58)
SKIN = [(122, 56, 8), (168, 82, 10), (204, 108, 14), (230, 136, 24), (244, 164, 46)]
FLESH = [(176, 112, 30), (214, 156, 50), (238, 190, 82)]
STEM = [(52, 46, 24), (78, 70, 34), (108, 98, 48)]
GLOW = [(70, 232, 250), (110, 248, 255), (90, 240, 255)]

rng = random.Random(21)


def new_id():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


# ---- shapes -------------------------------------------------------------------------------------------------
def box(part, material, low, high, degrees=(0, 0, 0), origin=None):
    origin = origin or [(a + b) / 2 for a, b in zip(low, high)]
    PARTS[part].append({"material": material, "from": list(low), "to": list(high),
                        "rotation": list(degrees), "origin": list(origin), "lift": 0.0})


def block(part, material, centre, size, degrees=(0, 0, 0), origin=None):
    box(part, material, [c - s / 2 for c, s in zip(centre, size)], [c + s / 2 for c, s in zip(centre, size)],
        degrees, origin or list(centre))


def shard(part, base, length, width, degrees, material="ice"):
    """A tapering ice crystal growing out of base, tipped over by degrees."""
    along = 0.0
    for share, wide, kind in ((0.28, 1.0, material), (0.24, 0.72, material), (0.2, 0.5, material),
                              (0.16, 0.3, "frost"), (0.12, 0.13, "frost")):
        part_length = length * share
        block(part, kind, (base[0], base[1] + along + part_length / 2, base[2]),
              (width * wide, part_length, width * wide), degrees, list(base))
        along += part_length


def angles(across, along, out):
    """Blockbench rotation (X, then Y, then Z) that turns the x, y and z axes onto these three."""
    ry = math.asin(max(-1.0, min(1.0, -across[2])))
    rx = math.atan2(along[2], out[2])
    rz = math.atan2(across[1], across[0])
    return [round(math.degrees(a), 4) for a in (rx, ry, rz)]


def normalise(v):
    size = math.sqrt(sum(c * c for c in v)) or 1.0
    return [c / size for c in v]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def link(part, centre, direction, flat, length=3.2, width=2.4, bar=0.7, broken=False):
    """One chain link: four iron bars round an opening. direction runs along the chain, flat faces the viewer."""
    along = normalise(direction)
    out = [f - along[i] * sum(a * b for a, b in zip(flat, along)) for i, f in enumerate(flat)]
    out = normalise(out)
    across = cross(along, out)
    turn = angles(across, along, out)
    cx, cy, cz = centre
    for dx, dy, sx, sy in ((-(width - bar) / 2, 0, bar, length - bar), ((width - bar) / 2, 0, bar, length - bar),
                           (0, (length - bar) / 2, width, bar), (0, -(length - bar) / 2, width, bar)):
        if broken and dy < 0:
            continue
        block(part, "iron", (cx + dx, cy + dy, cz), (sx, sy, bar), turn, list(centre))


def chain(part, points, facing, step=2.3, broken_end=False):
    """Links along a path, every other one turned a quarter so they hang through each other."""
    lengths = [math.dist(a, b) for a, b in zip(points, points[1:])]
    count = max(1, round(sum(lengths) / step))
    for n in range(count + 1):
        left = sum(lengths) * n / count
        for i, span in enumerate(lengths):
            if left <= span or i == len(lengths) - 1:
                break
            left -= span
        a, b = points[i], points[i + 1]
        t = min(1.0, left / span)
        centre = [a[k] + (b[k] - a[k]) * t for k in range(3)]
        direction = normalise([b[k] - a[k] for k in range(3)])
        flat = facing(centre) if callable(facing) else list(facing)
        if n % 2:
            flat = cross(direction, flat)
        link(part, centre, direction, flat, broken=broken_end and n == count)


def shackle(part, x0, x1, z0, z1, y, height=3.0, thick=1.1):
    """An iron cuff round a limb, with rivets and a ring to hang a chain from."""
    box(part, "iron", (x0 - thick, y, z0 - thick), (x1 + thick, y + height, z0 + 0.2))
    box(part, "iron", (x0 - thick, y, z1 - 0.2), (x1 + thick, y + height, z1 + thick))
    box(part, "iron", (x0 - thick, y, z0 + 0.2), (x0 + 0.2, y + height, z1 - 0.2))
    box(part, "iron", (x1 - 0.2, y, z0 + 0.2), (x1 + thick, y + height, z1 - 0.2))
    for x in (x0 + 0.6, (x0 + x1) / 2, x1 - 0.6):
        block(part, "stud", (x, y + height / 2, z0 - thick - 0.2), (0.9, 0.9, 0.5))
    # a lip of frost along the top edge
    box(part, "frost", (x0 - thick - 0.1, y + height, z0 - thick - 0.1), (x1 + thick + 0.1, y + height + 0.4, z0))


# ---- the pumpkin ----------------------------------------------------------------------------------------------
HEAD = (0.0, 53.5, -2.5)
RADII = (6.3, 5.0, 6.0)
HEAD_LIFT = 1.5
# The back bends this far forward at the hips; the head and arms turn back so they look ahead and hang
HUNCH, HEAD_UP, ARM_HANG = 24.0, 19.0, 31.0
HIPS, NECK, SHOULDERS = (0, 27, -1.5), (0, 50, -2.5), (0, 46, -1.5)
# The carving, seen from the front, top row first. The middle column is x = 0.
FACE = ["##.........##",
        "####.....####",
        ".####...####.",
        "..###...###..",
        "......#......",
        "#....###....#",
        "##.........##",
        "###.#.#.#.###",
        ".###########.",
        "..#.#.#.#.#..",
        "...#######..."]
FACE_TOP = 56.7
VOXEL = 0.75  # edge of one pumpkin voxel: finer than the body, so the head reads as round


def inside(x, y, z, shrink=0.0):
    dx, dy, dz = x - HEAD[0], y - HEAD[1], z - HEAD[2]
    ribs = 0.91 + 0.1 * abs(math.cos(math.atan2(dx, -dz) * 4)) ** 0.6  # eight rounded lobes
    rx, ry, rz = (r - shrink for r in RADII)
    dimple = 0.9 * max(0.0, 1 - math.hypot(dx, dz) / 3.0) if dy > 0 else 0.0  # sunk round the stem
    return (abs(dx / (rx * ribs)) ** 2.4 + abs(dy / (ry - dimple)) ** 2.4 + abs(dz / (rz * ribs)) ** 2.4) <= 1


def carved(x, y, z):
    row, column = math.floor((FACE_TOP - y) / VOXEL), math.floor(x / VOXEL + 0.5) + len(FACE[0]) // 2
    return (z < HEAD[2] - 1 and 0 <= row < len(FACE) and 0 <= column < len(FACE[0])
            and FACE[row][column] == "#")


def pumpkin():
    """The head as unit voxels, hollow and carved, then merged into as few boxes as possible."""
    cells = set()
    for x in range(-10, 11):
        for y in range(64, 80):
            for z in range(-12, 6):
                centre = (x * VOXEL, (y + 0.5) * VOXEL, (z + 0.5) * VOXEL)
                if inside(*centre) and not inside(*centre, shrink=1.7) and not carved(*centre):
                    cells.add((x, y, z))
    while cells:
        x0, y0, z0 = min(cells, key=lambda c: (c[1], c[2], c[0]))
        x1, y1, z1 = x0 + 1, y0 + 1, z0 + 1
        while (x1, y0, z0) in cells:
            x1 += 1
        while all((x, y0, z1) in cells for x in range(x0, x1)):
            z1 += 1
        while all((x, y1, z) in cells for x in range(x0, x1) for z in range(z0, z1)):
            y1 += 1
        cells -= {(x, y, z) for x in range(x0, x1) for y in range(y0, y1) for z in range(z0, z1)}
        box("head", "pumpkin", ((x0 - 0.5) * VOXEL, y0 * VOXEL, z0 * VOXEL),
            ((x1 - 0.5) * VOXEL, y1 * VOXEL, z1 * VOXEL))
    # the cold fire inside, seen through the carving
    box("head", "glow", (-4.0, 50.0, -5.2), (4.0, 56.0, 0.5))
    # a bent stem
    block("head", "stem", (0.0, 58.3, -2.5), (3.2, 1.2, 3.2))
    block("head", "stem", (0.3, 59.7, -2.4), (2.2, 2.2, 2.2), (6, 20, -12))
    block("head", "stem", (1.0, 61.4, -2.3), (1.8, 2.0, 1.8), (10, 20, -34))
    block("head", "frost", (1.6, 62.5, -2.2), (1.9, 0.6, 1.9), (10, 20, -34))
    # frost settled on top, with a few icicles off the sides
    for x, z, w, d in ((-3.2, -4.2, 2.8, 2.4), (2.6, -0.6, 2.4, 2.8), (-1.8, 0.8, 2.0, 1.6)):
        block("head", "frost", (x, 58.0, z), (w, 0.7, d))
    for x, z, length in ((-6.3, -3.5, 2.6), (-5.8, -0.5, 1.6), (6.3, -1.5, 2.2), (5.6, -4.8, 1.4)):
        shard("head", (x, 56.0, z), length, 0.8, (180, 0, 0), "frost")


def skin_depth(x, y):
    """The front face of the pumpkin's outermost voxel at this spot of the face."""
    for k in range(-12, 0):
        if inside(x, y, (k + 0.5) * VOXEL):
            return k * VOXEL
    return HEAD[2]


def eyes():
    """A glowing eyeball filling each upper hole, sunk into the skin, with a slit pupil the game moves about."""
    half = len(FACE[0]) // 2
    for side in (-1, 1):
        cells = [((column - half) * VOXEL, FACE_TOP - (row + 0.5) * VOXEL)
                 for row, line in enumerate(FACE[:4]) for column, mark in enumerate(line)
                 if mark == "#" and (column - half) * side > 0]
        for x, y in cells:
            z = skin_depth(x, y) + 0.7
            box("head", "glow", (x - VOXEL / 2, y - VOXEL / 2, z), (x + VOXEL / 2, y + VOXEL / 2, z + 0.8))
        xs, ys = zip(*cells)
        x, y = sum(xs) / len(xs), sum(ys) / len(ys)
        z = skin_depth(x, y) + 0.55
        block("pupils", "pupil", (x, y, z), (0.6, 1.5, 0.4))
        block("pupils", "pupil", (x, y, z), (1.1, 0.7, 0.35))


# ---- the body -------------------------------------------------------------------------------------------------
def torso():
    # layered ice plates over the chest, belly and back
    for side in (-1, 1):
        block("body", "ice", (side * 3.7, 39.4, -6.7), (6.2, 4.8, 1.2), (0, side * -8, side * 6))
        block("body", "frost", (side * 4.2, 41.9, -7.2), (4.6, 1.0, 0.9), (0, side * -8, side * 6))
        for y in (31.2, 28.6):
            block("body", "ice", (side * 2.2, y, -6.4), (3.8, 2.0, 0.8))
        block("body", "ice", (side * 3.6, 37.0, 3.7), (4.6, 7.0, 1.2), (0, side * 8, side * -8))
    for y in (32.0, 39.0):  # spine
        shard("body", (0.0, y, 3.0), 6.0, 1.8, (62, 0, 0))

    def outwards(point):
        x, _, z = point
        return [1.0 if x > 6.5 else -1.0 if x < -6.5 else 0.0, 0.0, -1.0 if z < -4 else 1.0 if z > 2 else 0.0]

    # two chains crossed over chest and back, wound round the ribs
    front, back, edge = -8.0, 5.0, 7.4
    for side in (-1, 1):
        lift = 0.5 if side > 0 else 0.0
        chain("body", [(side * edge, 42.0, front + lift * 0.4), (-side * edge, 30.0, front + lift * 0.4)],
              (0, 0, -1))
        chain("body", [(-side * edge, 30.0, front + 1.5), (-side * edge, 30.0, back - 1.5)], outwards)
        chain("body", [(-side * edge, 30.0, back), (side * edge, 42.0, back)], (0, 0, 1))
    # a belt of chain round the waist
    ring = [(-7.6, 27.0, -7.2), (7.6, 27.0, -7.2), (7.6, 27.0, 4.2), (-7.6, 27.0, 4.2), (-7.6, 27.0, -7.2)]
    for a, b in zip(ring, ring[1:]):
        chain("body", [a, b], outwards)
    # the padlock holding it all, and a loose end hanging from it
    block("body", "iron", (0.0, 35.0, -9.2), (5.4, 4.8, 1.8))
    block("body", "stud", (0.0, 35.4, -10.2), (1.5, 1.5, 0.3))
    block("body", "stud", (0.0, 34.1, -10.2), (0.6, 1.4, 0.3))
    for x in (-1.7, 1.7):
        block("body", "iron", (x, 38.4, -9.2), (0.9, 2.2, 0.9))
    block("body", "iron", (0.0, 39.8, -9.2), (4.3, 0.9, 0.9))
    block("body", "frost", (0.0, 37.6, -9.4), (5.8, 0.5, 2.0))
    chain("body", [(3.0, 26.0, -8.0), (3.6, 19.5, -8.4)], (0, 0, -1), broken_end=True)
    # crystals breaking out of the upper back, clear of the head. The long one is its own part: Harrow tears it off
    shard("back_shard", (-5.0, 46.0, 3.4), 15.0, 3.2, (40, 0, -26))
    shard("body", (4.4, 46.0, 3.4), 11.0, 2.8, (48, 0, 22))
    # the iron collar the head sits in, with the ring its chains pull on
    for x, z, w, d in ((0.0, -6.6, 9.6, 1.6), (0.0, 1.6, 9.6, 1.6), (-4.0, -2.5, 1.6, 6.6),
                       (4.0, -2.5, 1.6, 6.6)):
        block("body", "iron", (x, 49.7, z), (w, 2.0, d))
    for x in (-3.6, 0.0, 3.6):
        block("body", "stud", (x, 49.7, -7.5), (0.9, 0.9, 0.4))
    link("body", (0.0, 47.7, -8.0), (0, -1, 0), (0, 0, -1), 3.0, 2.6)
    block("body", "ice", (0.0, 49.6, -2.5), (6.4, 2.6, 6.4))
    # icicles under the shoulder yoke
    for x, length in ((-6.0, 4.6), (5.6, 3.4)):
        shard("body", (x, 43.0, -6.4), length, 1.1, (180, 0, 0), "frost")


def arms():
    for side, part in ((1, "right_arm"), (-1, "left_arm")):
        def at(x0, x1):
            return (x0, x1) if side > 0 else (-x1, -x0)
        # shoulder cap with a small cluster of crystals
        block(part, "ice", (side * 12.0, 48.3, -1.5), (8.4, 2.4, 10.4), (0, 0, side * -10))
        block(part, "frost", (side * 12.4, 49.8, -1.5), (6.2, 0.9, 8.0), (0, 0, side * -10))
        for x, z, length, width, lean in ((13.5, -2.0, 11.0, 2.8, 36), (15.0, 1.5, 6.5, 2.0, 64)):
            shard(part, (side * x, 49.0, z), length, width, (0, 0, side * -lean))
        # elbow plate, heavy fist and knuckles
        low, high = at(8.6, 16.9)
        box(part, "ice", (low, 27.5, -7.0), (high, 33.0, 4.0))
        low, high = at(8.7, 16.8)
        box(part, "ice", (low, 8.4, -7.2), (high, 14.4, 4.0))
        for i in range(4):
            block(part, "frost", (side * (9.8 + i * 1.9), 9.6, -7.6), (1.5, 2.2, 1.2))
        # the cuff, and what is left of the chain that held this wrist
        low, high = at(9.25, 16.25)
        shackle(part, low, high, -6.0, 3.0, 15.5, 3.6)
        chain(part, [(side * 18.2, 16.6, -1.5), (side * 19.0, 11.5, -1.8), (side * 19.0, 6.0, -2.6)],
              (side, 0, 0), broken_end=True)


def legs():
    for side, part, front in ((1, "right_leg", -7.9), (-1, "left_leg", -6.7)):
        def at(x0, x1):
            return (x0, x1) if side > 0 else (-x1, -x0)
        low, high = at(2.2, 7.8)
        box(part, "ice", (low, 17.0, front - 0.7), (high, 21.0, front + 1.0))
        block(part, "frost", (side * 5.0, 19.2, front - 1.0), (3.0, 2.2, 0.8), (0, 0, 45))
        for x in (3.0, 5.0, 7.0):
            block(part, "frost", (side * x, 5.3, front - 3.6 if side > 0 else -10.0), (1.5, 1.6, 1.4))
        low, high = at(2.0, 8.0)
        shackle(part, low, high, front, 1.3 if side > 0 else 1.6, 9.2, 3.0, 0.9)
        chain(part, [(side * 9.3, 10.4, -2.5), (side * 9.8, 6.0, -0.5), (side * 9.8, 5.6, 4.0)],
              (side, 0, 0), broken_end=True)


# ---- textures ---------------------------------------------------------------------------------------------
def noise(x, y, z, scale, seed):
    cell = (math.floor(x / scale), math.floor(y / scale), math.floor(z / scale))
    return random.Random(f"{seed}{cell}").random()


def paint(material, point, outside, normal):
    """The colour of one texel: point is where it sits on the model, outside just off the face."""
    x, y, z = point
    fine = noise(x, y, z, 0.9, material)
    broad = noise(x, y, z, 2.7, material + "b")
    if material == "ice":
        if normal[1] > 0.5 and fine > 0.35:
            return FROST[0]
        return ICE[min(3, int(broad * 2.2 + fine * 1.6 + (0.6 if fine > 0.9 else 0)))]
    if material == "frost":
        return FROST[min(2, int(fine * 1.6 + broad * 1.3))]
    if material == "iron":
        if fine > 0.93:
            return FROST[0]
        if broad > 0.8 and fine > 0.4:
            return RUST
        return IRON[min(2, int(fine * 2 + broad))]
    if material == "stud":
        return IRON[3] if fine > 0.3 else IRON[2]
    if material == "stem":
        return STEM[min(2, int(fine * 1.7 + (x * 2 % 1.0)))]
    if material == "pupil":
        return (8, 14, 30)
    if material == "glow":
        return GLOW[int(fine * 3) % 3]
    # pumpkin: flesh where it was cut, otherwise ribbed skin, paler on top and frosted in places
    if carved(*outside):
        return FLESH[min(2, int(fine * 3))]
    if not inside(x, y, z, shrink=1.4):
        lobe = abs(math.cos(math.atan2(x - HEAD[0], -(z - HEAD[2])) * 4)) ** 0.5
        if y > 55.5 and noise(x, y, z, 1.4, "rime") + (y - 55.5) * 0.12 > 0.95:
            return FROST[0]
        return SKIN[max(0, min(4, int(lobe * 3.4 + fine * 1.1 + (y - HEAD[1]) * 0.12)))]
    return FLESH[0] if fine > 0.5 else SKIN[1]


class Sheet:
    """Packs every new face into one texture, in shelves."""

    def __init__(self):
        self.rows = [[bytes(4)] * SHEET for _ in range(SHEET)]
        self.x = self.y = self.shelf = 0

    def room(self, w, h):
        if self.x + w > SHEET:
            self.x, self.y, self.shelf = 0, self.y + self.shelf, 0
        if self.y + h > SHEET:
            raise SystemExit("Model texture is full, raise SHEET")
        spot = (self.x, self.y)
        self.x, self.shelf = self.x + w, max(self.shelf, h)
        return spot


def texture_face(sheet, shape, name):
    low, high = shape["from"], shape["to"]
    points, normal = corners(name, low, high)
    top_left, bottom_left, _, top_right = points
    texel = VOXEL if shape["material"] == "pumpkin" else 1.0
    width = max(1, math.ceil(math.dist(top_left, top_right) / texel - 0.01))
    height = max(1, math.ceil(math.dist(top_left, bottom_left) / texel - 0.01))
    u, v = sheet.room(width, height)
    for row in range(height):
        for column in range(width):
            s, t = (column + 0.5) / width, (row + 0.5) / height
            point = [top_left[i] + (top_right[i] - top_left[i]) * s + (bottom_left[i] - top_left[i]) * t
                     for i in range(3)]
            outside = [point[i] + normal[i] * 0.5 for i in range(3)]
            inner = [point[i] - normal[i] * 0.5 for i in range(3)]
            if shape["lift"]:  # paint the head where it was carved, before it was raised
                inner[1] -= shape["lift"]
                outside[1] -= shape["lift"]
            colour = paint(shape["material"], inner, outside, normal)
            sheet.rows[v + row][u + column] = bytes(colour) + b"\xff"
    return [u, v, u + width, v + height]


# ---- the file ---------------------------------------------------------------------------------------------
PARTS = {name: [] for name in ("head", "pupils", "body", "back_shard", "right_arm", "left_arm", "right_leg",
                              "left_leg")}


def hunch(model, groups, template):
    """Bends the back: torso, head and arms go under a "hunch" group, which the converter also looks for."""
    def group(name, origin, degrees, children):
        gid = new_id()
        groups[gid] = {**template, "name": name, "uuid": gid, "children": [], "origin": list(origin),
                       "rotation": [degrees, 0, 0]}
        return {"uuid": gid, "isOpen": True, "children": children}

    def name_of(node):
        return groups[node["uuid"]]["name"]

    def straighten(node):
        """Turns arms and head back about their own joint, wherever they sit in the outliner."""
        if isinstance(node, str):
            return node
        name = name_of(node)
        if name in ("group2", "group3", "left_arm", "right_arm"):
            return group("hang", SHOULDERS, ARM_HANG, [node])
        if name in ("group5", "head", "pupils"):
            return group("chin", NECK, HEAD_UP, [node])
        node["children"] = [straighten(child) for child in node["children"]]
        return node

    def take_legs(nodes, parents, taken):
        """Lifts the leg groups out, each keeping the turn of the groups that held it."""
        kept = []
        for node in nodes:
            if isinstance(node, str):
                kept.append(node)
            elif name_of(node) in ("group7", "group8", "right_leg", "left_leg"):
                for parent in reversed(parents):
                    node = {"uuid": parent["uuid"], "isOpen": True, "children": [node]}
                    gid = new_id()
                    groups[gid] = {**groups[parent["uuid"]], "uuid": gid, "name": "stance"}
                    node["uuid"] = gid
                taken.append(node)
            else:
                node["children"] = take_legs(node["children"], parents + [node], taken)
                kept.append(node)
        return kept

    lower = []
    upper = [straighten(node) for node in take_legs(model["outliner"], [], lower)]
    model["outliner"] = [group("hunch", HIPS, -HUNCH, upper)] + lower


def halo(model):
    """The soft light the game draws round each eye."""
    rows = [[bytes((110, 240, 255, int(150 * max(0.0, 1 - math.hypot(x - 15.5, y - 15.5) / 15.5) ** 1.7)))
             for x in range(32)] for y in range(32)]
    write_png(ROOT / "src/main/resources/assets/marblefadegolem/textures/entity/chainedgolem_halo.png", rows)


def main():
    model = json.loads((ROOT / "chainedgolem_base.bbmodel").read_text(encoding="utf-8"))
    elements = {e["uuid"]: e for e in model["elements"]}
    groups = {g["uuid"]: g for g in model["groups"]}

    # The plain pumpkin box and the straight ice rods go: the carved head and tapered crystals replace them
    for uid, element in list(elements.items()):
        rod = all(element.get("rotation", [0, 0, 0]))
        if rod or element["from"] == [-4.5, 48.85, -7] and element["to"] == [4.5, 57.85, 2]:
            del elements[uid]

    def drop(node):
        node["children"] = [c for c in node["children"] if not isinstance(c, str) or c in elements]
        for child in node["children"]:
            if not isinstance(child, str):
                drop(child)
    for node in model["outliner"]:
        drop(node)

    pumpkin()
    eyes()
    for shape in PARTS["head"] + PARTS["pupils"]:  # sit the head proud of the shoulders
        for key in ("from", "to", "origin"):
            shape[key][1] += HEAD_LIFT
        shape["lift"] = HEAD_LIFT
    torso()
    arms()
    legs()

    sheet = Sheet()
    index = len(model["textures"])
    # tallest faces first, so the shelves fill well
    jobs = [(part, shape, name) for part, shapes in PARTS.items() for shape in shapes for name in FACES]
    jobs.sort(key=lambda job: -(job[1]["to"][2 if job[2] in ("up", "down") else 1]
                                - job[1]["from"][2 if job[2] in ("up", "down") else 1]))
    faces = {}
    for part, shape, name in jobs:
        faces.setdefault(id(shape), {})[name] = {"uv": texture_face(sheet, shape, name), "texture": index}

    template_element = next(iter(elements.values()))
    template_group = next(iter(groups.values()))
    torso_turn = next(g for g in model["groups"] if g["name"] == "group4")
    for part, shapes in PARTS.items():
        children = []
        for shape in shapes:
            uid = new_id()
            elements[uid] = {**template_element, "name": shape["material"], "box_uv": False, "uuid": uid,
                             "from": [round(c, 4) for c in shape["from"]], "to": [round(c, 4) for c in shape["to"]],
                             "rotation": shape["rotation"], "origin": [round(c, 4) for c in shape["origin"]],
                             "inflate": 0, "uv_offset": [0, 0], "faces": faces[id(shape)]}
            children.append(uid)
        gid = new_id()
        # the torso leans with the base model's chest
        lean = part in ("body", "back_shard")
        groups[gid] = {**template_group, "name": part, "uuid": gid, "children": [],
                       "origin": torso_turn["origin"] if lean else [0, 0, 0],
                       "rotation": torso_turn["rotation"] if lean else [0, 0, 0]}
        model["outliner"].append({"uuid": gid, "isOpen": False, "children": children})

    hunch(model, groups, template_group)
    halo(model)

    with tempfile.TemporaryDirectory() as folder:
        png = Path(folder) / "sheet.png"
        write_png(png, sheet.rows)
        source = "data:image/png;base64," + base64.b64encode(png.read_bytes()).decode()
    model["textures"].append({**model["textures"][1], "name": "chained_details", "id": str(index),
                              "uuid": new_id(), "width": SHEET, "height": SHEET, "uv_width": SHEET,
                              "uv_height": SHEET, "source": source})
    model["elements"], model["groups"] = list(elements.values()), list(groups.values())
    model["name"] = "chainedgolem"
    (ROOT / "chainedgolem.bbmodel").write_text(json.dumps(model), encoding="utf-8")
    print(f"{len(model['elements'])} cubes, texture used to row {sheet.y + sheet.shelf} of {SHEET}")


if __name__ == "__main__":
    main()
