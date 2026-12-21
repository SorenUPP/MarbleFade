"""Builds Thuy Lei's arena, the Crimson Court, as tiles the mod lays high over the middle of the End island.

An octagonal floor of black stone with a crimson dragon coiled into it and the eight trigrams round its rim; a terrace
of seven-storey pagodas, lily ponds, crimson trees, a bell tower and a drum tower, gates, stone lanterns and fire
bowls; a roofed walk inside a tall crimson parapet; a shrine in the west that holds the way home. All of it stands on
a great root of black rock driven into the island, and a stone dragon as long as the court is wide coils up that
root, over the rim, and looks down on the fight from above the shrine.
Islets drift round it with crimson trees on them, and an open stair tower in the east winds down to the island.
Open to the sky, for the wyrm.

Run from the project folder:
    python tools/thuylei/make_arena.py

North is -z. The great gate is in the east, toward where players land in the End.
"""
import math
import sys
from pathlib import Path

sys.path.append(str(Path(__file__).resolve().parents[1] / "shared"))
from structure import join_walls, write_structure, write_tag

DATA = Path(__file__).resolve().parents[2] / "src/main/resources/data/marblefadegolem"
OUT = DATA / "structure/crimson_court"
TAG = DATA / "tags/block/court_blocks.json"

# Keep these in step with CrimsonCourt
CX = CZ = 117
SIZE = (235, 144, 235)
TILE = 47
FLOOR = 60  # the floor's own layer: one stands at FLOOR + 1
FIGHT = 60.0  # the fight floor, out to its rail
EDGE = 93.0  # the edge of the court
SHRINE = 75  # how far west of the middle the shrine stands
TOWER = 110  # how far east of the middle the stair tower stands
TOP = FLOOR + 1

RED, RED_WALL, RED_STAIRS = "red_nether_bricks", "red_nether_brick_wall", "red_nether_brick_stairs"
DARK, DARK_BRICKS, CARVED = "polished_blackstone", "polished_blackstone_bricks", "chiseled_polished_blackstone"
DARK_STAIRS, DARK_WALL, DARK_SLAB = ("polished_blackstone_brick_stairs", "polished_blackstone_brick_wall",
                                     "polished_blackstone_brick_slab")
ROOF, ROOF_STAIRS, ROOF_SLAB = "deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab"
POST, GOLD, GLOW = "stripped_crimson_stem", "gold_block", "shroomlight"
blocks = {}

OPPOSITE = {"east": "west", "west": "east", "north": "south", "south": "north"}
WAYS = {"east": (1, 0), "south": (0, 1), "west": (-1, 0), "north": (0, -1)}


def put(x, y, z, name, **p):
    if 0 <= x < SIZE[0] and 0 <= y < SIZE[1] and 0 <= z < SIZE[2]:
        if name in (POST, "crimson_stem", "chain", "bone_block") and "axis" not in p:
            p["axis"] = "y"
        if name.endswith(("_stairs", "_slab", "_wall", "lantern", "chain")) and "waterlogged" not in p:
            p["waterlogged"] = "false"
        if name.endswith("_stairs") and "shape" not in p:
            p["shape"] = "straight"
        blocks[x, y, z] = (name, tuple(sorted(p.items())))


def add(x, y, z, name, **p):
    """Only where nothing stands yet."""
    if (x, y, z) not in blocks:
        put(x, y, z, name, **p)


def name_at(x, y, z):
    return blocks.get((x, y, z), ("air",))[0]


def stairs(x, y, z, facing, name=DARK_STAIRS, half="bottom", only_empty=False):
    (add if only_empty else put)(x, y, z, name, facing=facing, half=half)


def lantern(x, y, z, hanging=True, only_empty=True):
    (add if only_empty else put)(x, y, z, "lantern", hanging="true" if hanging else "false")


def rnd(x, z, salt=0):
    n = (x * 374761393 + z * 668265263 + salt * 2246822519) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return (n ^ (n >> 16)) / 0xffffffff


def oct_of(dx, dz):
    """Distance in a regular octagon whose flat sides face the four ways: the court's shape."""
    return max(abs(dx), abs(dz), (abs(dx) + abs(dz)) / math.sqrt(2))


def court(reach, inside=-1.0, cx=CX, cz=CZ):
    """Every column out to reach: x, z, octagonal distance, round distance, bearing in degrees from east."""
    span = int(reach * 1.09) + 1
    for x in range(cx - span, cx + span + 1):
        for z in range(cz - span, cz + span + 1):
            o = oct_of(x - cx, z - cz)
            if inside < o <= reach:
                yield x, z, o, math.hypot(x - cx, z - cz), math.degrees(math.atan2(z - cz, x - cx)) % 360


def disc(cx, cz, reach, inside=-1.0):
    for x in range(int(cx - reach) - 1, int(cx + reach) + 2):
        for z in range(int(cz - reach) - 1, int(cz + reach) + 2):
            d = math.hypot(x - cx, z - cz)
            if inside < d <= reach:
                yield x, z, d, math.degrees(math.atan2(z - cz, x - cx)) % 360


def off(bearing, every):
    """How many degrees a bearing is from the nearest multiple of every."""
    return abs((bearing + every / 2) % every - every / 2)


def toward(dx, dz):
    """The way, of the four, that leans most along dx, dz."""
    if abs(dx) >= abs(dz):
        return "east" if dx > 0 else "west"
    return "south" if dz > 0 else "north"


def inward(x, z, cx=CX, cz=CZ):
    return toward(cx - x, cz - z)


def lane(x, z, width):
    """Whether a column lies on one of the four ways out from the middle."""
    return min(abs(x - CX), abs(z - CZ)) <= width


# The fight floor -------------------------------------------------------------------------------------------------

def dragon_coil(x, z, d, bearing):
    """The crimson dragon laid into the floor, coiled out from the pearl in the middle. Its block, or None."""
    turns = 1.75
    phi = math.radians(bearing)
    best = None
    for lap in range(-1, 3):
        theta = phi + 2 * math.pi * lap
        t = theta / (2 * math.pi * turns)
        if not 0.0 <= t <= 1.0:
            continue
        spine = 13.0 + t * 37.0
        gap = abs(d - spine)
        if best is None or gap < best[0]:
            best = (gap, t, theta)
    if best is None:
        return None
    gap, t, theta = best
    width = 1.0 + 3.0 * min(1.0, t * 5.0) * (1.0 - 0.35 * t)
    if t > 0.93:  # the head swells out
        width += (t - 0.93) * 45.0
    if gap > width:
        return None
    if t > 0.955:
        eye = abs(gap - width * 0.45) < 0.8 and 0.962 < t < 0.985
        return GLOW if eye else "black_concrete" if t > 0.99 else RED
    if gap < 0.8:
        return GOLD if int(theta * spine / 1.6) % 2 == 0 else "raw_gold_block"  # the scaled ridge of its back
    if gap > width - 1.2:
        return "gilded_blackstone" if int(theta * spine) % 3 == 0 else GOLD
    return RED if int(theta * spine / 2.2 + gap) % 3 else "nether_wart_block"


TRIGRAMS = ("111", "110", "101", "100", "011", "010", "001", "000")


def trigram(x, z):
    """The eight trigrams in gold round the rim of the fight, one on each side of the octagon, framed in red."""
    dx, dz = x - CX, z - CZ
    side = round((math.degrees(math.atan2(dz, dx)) % 360) / 45) % 8
    along = math.radians(side * 45)
    ux, uz = math.cos(along), math.sin(along)
    out = dx * ux + dz * uz
    aside = -dx * uz + dz * ux
    if abs(aside) <= 9.5 and 49.0 <= out <= 59.0 and (abs(aside) > 8.4 or out < 50.2 or out > 57.8):
        return RED
    for row, line in enumerate(TRIGRAMS[side]):
        if abs(out - (51.4 + row * 3.2)) < 0.9 and abs(aside) <= 6.9:
            if line == "0" and abs(aside) < 1.6:
                return None
            return GOLD
    return None


def scanline(x, z):
    """Short glitch streaks through the stone, as if the floor had skipped a frame."""
    if rnd(z, 3, 11) > 0.32:
        return None
    start = int(rnd(z, 5, 12) * 90) - 45 + CX
    length = 4 + int(rnd(z, 7, 13) * 10)
    if start <= x < start + length:
        return ("red_concrete", GOLD, "black_concrete")[int(rnd(z, 9, 14) * 3)]
    return None


def fight_floor():
    for x, z, o, d, a in court(FIGHT + 2):
        dx, dz = x - CX, z - CZ
        name = DARK_BRICKS
        roll = rnd(x, z, 1)
        if roll < 0.14:
            name = DARK
        elif roll < 0.22:
            name = "cracked_polished_blackstone_bricks"
        elif roll < 0.24:
            name = "gilded_blackstone"
        if (dx + dz) % 7 == 0 or (dx - dz) % 7 == 0:
            name = "polished_basalt" if o < 45 else name  # a faint lattice under the coil
        if o > FIGHT:
            name = DARK
        elif round(o) in (47, 60):
            name = GOLD
        elif round(o) in (46, 48):
            name = RED
        elif round(o) == 59:
            name = CARVED
        elif round(o) in (44, 24) and off(a, 7.5) < 1.0:
            name = GLOW
        if d <= 12.0:  # the pearl the dragon chases
            name = GLOW if d <= 3.3 else "ochre_froglight" if d <= 4.8 else RED if d <= 8.1 else GOLD if d <= 9.6 else \
                "black_concrete" if d <= 10.8 else CARVED
            if 4.8 < d <= 8.1 and off(a, 22.5) * math.pi / 180 * d < 0.6:
                name = GOLD
        elif o < 45:
            coil = dragon_coil(x, z, d, a)
            streak = scanline(x, z)
            if coil:
                name = coil
            elif streak and o > 13:
                name = streak
        elif 48.5 < o < 59.5:
            name = trigram(x, z) or name
        put(x, FLOOR, z, name)
        put(x, FLOOR - 1, z, DARK_BRICKS)


def rail():
    """A carved balustrade round the fight: a black plinth, crimson balusters under a black rail, posts with gold
    caps and lamps, and at the eight corners a crouching guardian. Opened at the four gates."""
    for x, z, o, d, a in court(FIGHT + 1.5, FIGHT + 0.5):
        if lane(x, z, 6):
            continue
        corner = off(a + 22.5, 45) < 1.6
        post = corner or (x + z) % 5 == 0
        put(x, TOP, z, DARK_BRICKS)
        if post:
            put(x, TOP + 1, z, CARVED)
            put(x, TOP + 2, z, DARK_BRICKS)
            put(x, TOP + 3, z, GOLD)
            if not corner:
                lantern(x, TOP + 4, z, hanging=False, only_empty=False)
        else:
            put(x, TOP + 1, z, RED_WALL)
            put(x, TOP + 2, z, DARK_SLAB, type="bottom")
    for index in range(8):
        bearing = math.radians(22.5 + index * 45)
        reach = (FIGHT + 1.0) / math.cos(math.radians(22.5))
        guardian(CX + round(math.cos(bearing) * reach), CZ + round(math.sin(bearing) * reach), TOP + 4,
                 inward(CX + math.cos(bearing) * 50, CZ + math.sin(bearing) * 50))


def guardian(x, y, z, faces):
    """A small crouching gold guardian beast on a post, looking toward the fight."""
    fx, fz = WAYS[faces]
    put(x, y, z, "raw_gold_block")
    stairs(x + fx, y, z + fz, OPPOSITE[faces], RED_STAIRS)
    put(x, y + 1, z, GOLD)
    put(x + fx, y + 1, z + fz, "red_nether_brick_wall")
    put(x, y + 2, z, "red_nether_brick_wall")


# The terrace ------------------------------------------------------------------------------------------------------

def cloud(x, z, o, a, d):
    """A band of scrolling cloud figures in the terrace floor."""
    if not 64.0 < o < 70.5:
        return None
    phase = (a * d * math.pi / 180) % 12.0
    wave = 67.2 + 2.2 * math.sin(phase / 12.0 * 2 * math.pi)
    if abs(o - wave) < 0.55:
        return GOLD
    curl = math.hypot((phase - 3.0) * 0.9, o - 67.2)
    if abs(curl - 2.2) < 0.55 and phase < 6:
        return RED
    return None


def terrace():
    for x, z, o, d, a in court(EDGE, FIGHT + 2):
        name = "deepslate_tiles" if ((x // 2) + (z // 2)) % 2 else "polished_deepslate"
        if round(o) in (63, 82):
            name = GOLD
        elif round(o) in (62, 64, 81):
            name = DARK_BRICKS
        elif o > 82.5:
            name = "polished_blackstone" if (x + z) % 2 else DARK_BRICKS
        else:
            name = cloud(x, z, o, a, d) or name
        if 71 < o < 81 and off(a + 11.25, 22.5) * math.pi / 180 * d < 0.7:
            name = RED
        # The ways from the four gates to the rail, laid in crimson edged with gold
        if FIGHT + 1 < o <= EDGE and lane(x, z, 3):
            side = min(abs(x - CX), abs(z - CZ))
            name = GOLD if side == 3 else GLOW if side == 0 and (x + z) % 4 == 0 else RED
        put(x, FLOOR, z, name)
        put(x, FLOOR - 1, z, DARK_BRICKS)


def parapet():
    """The tall crimson wall round the edge: a black foot, carved panels with glowing niches, a gold coping, merlons
    capped in black, and lamp pillars at the eight corners."""
    for x, z, o, d, a in court(EDGE - 0.5, EDGE - 2.5):
        if x > CX and abs(z - CZ) <= 10:
            continue  # the great gate
        outer = o > EDGE - 1.5
        for y in range(TOP, TOP + 7):
            name = DARK_BRICKS if y <= TOP + 1 else GOLD if y == TOP + 6 else RED
            if outer and y == TOP + 3 and (x + z) % 6 == 0:
                name = GLOW
            elif outer and TOP + 2 <= y <= TOP + 4 and (x + z) % 6 in (2, 4):
                name = CARVED if y == TOP + 3 else DARK_BRICKS
            put(x, y, z, name)
        if (x + z) % 4 < 2:
            put(x, TOP + 7, z, RED)
            put(x, TOP + 8, z, DARK_SLAB, type="bottom")
        else:
            put(x, TOP + 7, z, RED_WALL)
    # Corbels under the outer lip
    for x, z, o, d, a in court(EDGE + 0.6, EDGE - 0.5):
        if x > CX and abs(z - CZ) <= 10:
            continue
        stairs(x, TOP + 5, z, inward(x, z), DARK_STAIRS, "top")
        put(x, TOP + 6, z, GOLD)
    # Lamp pillars at the corners
    for index in range(8):
        bearing = math.radians(22.5 + index * 45)
        reach = (EDGE - 1.5) / math.cos(math.radians(22.5))
        x, z = CX + round(math.cos(bearing) * reach), CZ + round(math.sin(bearing) * reach)
        for y in range(TOP, TOP + 12):
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    edge = abs(dx) + abs(dz)
                    if y < TOP + 8 or edge == 0 or (y == TOP + 11 and edge <= 2):
                        put(x + dx, y, z + dz, GOLD if y in (TOP + 6, TOP + 11) else
                            GLOW if (y == TOP + 9 and edge == 0) else CARVED if edge == 0 else RED)
            if y == TOP + 9:
                for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    put(x + dx, y, z + dz, "red_stained_glass")
        for dx in (-2, -1, 0, 1, 2):
            for dz in (-2, -1, 0, 1, 2):
                if max(abs(dx), abs(dz)) == 2:
                    stairs(x + dx, TOP + 12, z + dz, toward(-dx, -dz), ROOF_STAIRS)
                elif max(abs(dx), abs(dz)) == 1:
                    put(x + dx, TOP + 12, z + dz, ROOF)
        put(x, TOP + 13, z, ROOF_SLAB, type="bottom")
        put(x, TOP + 13, z, GOLD)
        put(x, TOP + 14, z, "lightning_rod", facing="up", powered="false")


def colonnade():
    """A roofed walk along the inside of the parapet: crimson posts, a gold-banded beam, a tiled roof sloping in,
    lamps hung between the posts."""
    for x, z, o, d, a in court(EDGE - 2.5, EDGE - 8.5):
        if lane(x, z, 7):
            continue
        posts = o <= EDGE - 7.5
        if posts and (x * 3 + z * 7) % 4 == 0:
            for y in range(TOP, TOP + 5):
                add(x, y, z, POST if y > TOP else DARK_BRICKS)
            add(x, TOP + 5, z, GOLD)
        elif posts:
            add(x, TOP + 5, z, RED)
        else:
            add(x, TOP + 5, z, DARK_BRICKS if o < EDGE - 3.6 else RED)
            if o < EDGE - 5 and (x + z) % 5 == 0:
                add(x, TOP + 4, z, "chain")
                lantern(x, TOP + 3, z)
        if o <= EDGE - 6.5:
            stairs(x, TOP + 6, z, OPPOSITE[inward(x, z)], ROOF_STAIRS, only_empty=True)
        else:
            add(x, TOP + 6, z, ROOF)
    for x, z, o, d, a in court(EDGE - 8.5, EDGE - 9.5):
        if not lane(x, z, 7):
            stairs(x, TOP + 5, z, OPPOSITE[inward(x, z)], ROOF_STAIRS, only_empty=True)


def stone_lanterns():
    """Stone lanterns lining the ways from the gates: all the way out in the east, short of the halls north and south.
    The west way is the shrine's."""
    for way, (ux, uz) in WAYS.items():
        steps = {"east": (66, 72, 78, 84), "west": ()}.get(way, (66, 72))
        for step in steps:
            for side in (-7, 7):
                x, z = CX + ux * step + (-uz) * side, CZ + uz * step + ux * side
                put(x, TOP, z, CARVED)
                put(x, TOP + 1, z, DARK_WALL)
                put(x, TOP + 2, z, GLOW)
                put(x, TOP + 3, z, DARK_SLAB, type="bottom")
                for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    stairs(x + dx, TOP + 3, z + dz, toward(-dx, -dz), DARK_STAIRS, "top")


def braziers():
    """Fire bowls on gold-trimmed plinths between the gates and the pagodas."""
    for index in range(8):
        bearing = math.radians(22.5 + index * 45)
        x, z = CX + round(math.cos(bearing) * 65), CZ + round(math.sin(bearing) * 65)
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                put(x + dx, TOP, z + dz, CARVED if (dx, dz) == (0, 0) else DARK_BRICKS)
                put(x + dx, TOP + 1, z + dz, GOLD if dx and dz else RED)
        put(x, TOP + 2, z, "campfire", facing="north", lit="true", signal_fire="false", waterlogged="false")


# Buildings ---------------------------------------------------------------------------------------------------------

def gate(way, reach, half, height, roofs=1, inner_posts=False):
    """A crimson gate astride the way out from the middle: posts on black plinths, painted beams on bracket sets, a
    gold plaque, and black roofs whose ends turn up, with gold beasts on the ridge ends."""
    ux, uz = WAYS[way]
    sx, sz = -uz, ux

    def at(u, w, y, name, **p):
        put(CX + ux * (reach + w) + sx * u, y, CZ + uz * (reach + w) + sz * u, name, **p)

    posts = [-(half - 1), half - 1] + ([-(half // 3) - 1, half // 3 + 1] if inner_posts else [])
    for u in posts:
        tall = height if abs(u) == half - 1 else height - 4
        for du in (-1, 0, 1):
            for dw in (-1, 0, 1):
                at(u + du, dw, TOP, DARK_BRICKS)
                at(u + du, dw, TOP + 1, CARVED if du == 0 or dw == 0 else DARK_BRICKS)
            at(u + du, -2, TOP, DARK_STAIRS, facing=way, half="bottom")
            at(u + du, 2, TOP, DARK_STAIRS, facing=OPPOSITE[way], half="bottom")
        at(u, 0, TOP + 2, GOLD)
        for y in range(TOP + 3, TOP + tall):
            at(u, 0, y, GOLD if y in (TOP + 3, TOP + tall - 3) else POST)
        if abs(u) == half - 1:  # braces from the post to the beam
            inner = -1 if u > 0 else 1
            at(u + inner, 0, TOP + height - 5, RED_STAIRS, facing=toward(-inner * sx, -inner * sz), half="top")
    beam = TOP + height - 4
    for u in range(-(half - 1), half):
        at(u, 0, beam, GOLD if u % 4 == 0 else RED)
        at(u, 0, beam + 1, "black_concrete" if abs(u) > 2 else GOLD)
    for u in range(-2, 3):
        for y in (beam + 1, beam + 2):
            at(u, 0, y, GLOW if abs(u) < 2 and y == beam + 1 else GOLD)
    for tier in range(roofs):
        y = TOP + height - 1 + tier * 4
        reach_u = half + 1 - tier * 2
        for u in range(-reach_u, reach_u + 1):  # the upper beam, painted, on its brackets
            at(u, 0, y, GOLD if abs(u) == reach_u else RED if u % 2 else DARK_BRICKS)
            for w in (-1, 1):
                at(u, w, y - 1, DARK_STAIRS, facing=way if w == -1 else OPPOSITE[way], half="top")
        for u in range(-reach_u - 1, reach_u + 2):
            end = abs(u) == reach_u + 1
            for w in (-1, 1):
                facing = way if w == -1 else OPPOSITE[way]
                at(u, w, y + 1 + end, ROOF_STAIRS, facing=facing, half="bottom")
                at(u, 2 * w, y + end, ROOF_STAIRS, facing=facing, half="bottom")
                at(u, 3 * w, y - 1 + end, ROOF_STAIRS, facing=facing, half="bottom")
                if end:
                    at(u, 3 * w, y - 1, GOLD)
            at(u, 0, y + 1 + end, ROOF if not end else GOLD)
        for u in range(-reach_u, reach_u + 1):
            at(u, 0, y + 2, ROOF_SLAB, type="bottom")
        for side in (-1, 1):  # ridge beasts
            at(side * (reach_u + 1), 0, y + 3, GOLD)
            at(side * (reach_u + 1), 0, y + 4, RED_WALL)
            at(side * reach_u, 0, y + 2, GOLD)
            for w in (-1, 1):
                at(side * (reach_u + 1), 3 * w, y + 1, "lantern", hanging="false")
        if tier + 1 < roofs:
            for u in (-(reach_u - 2), reach_u - 2):
                for dy in (1, 2, 3):
                    at(u, 0, y + dy, POST)
    for u in (-(half - 3), half - 3):
        at(u, 0, beam - 1, "chain")
        at(u, 0, beam - 2, "lantern", hanging="true")


def pagoda(px, pz):
    """A seven-storey pagoda: crimson walls on stem posts with lit lattice windows, a balcony round every upper storey,
    bracketed black eaves with upturned gold corners and hanging lamps, and a tall gold spire."""
    door = inward(px, pz)
    dx0, dz0 = WAYS[door]
    halves = (7, 6, 6, 5, 5, 4, 4)
    plinth = halves[0] + 3
    for dx in range(-plinth, plinth + 1):
        for dz in range(-plinth, plinth + 1):
            edge = max(abs(dx), abs(dz))
            put(px + dx, TOP, pz + dz, GOLD if edge == plinth else DARK_BRICKS)
            if edge <= plinth - 1:
                put(px + dx, TOP + 1, pz + dz, CARVED if edge == plinth - 1 else DARK)
            if edge == plinth:
                stairs(px + dx, TOP + 1, pz + dz, toward(-dx, -dz), DARK_STAIRS)
    for corner_x, corner_z in ((-1, -1), (-1, 1), (1, -1), (1, 1)):  # lamp posts on the plinth's corners
        lx, lz = px + corner_x * (plinth - 1), pz + corner_z * (plinth - 1)
        put(lx, TOP + 2, lz, DARK_WALL)
        put(lx, TOP + 3, lz, GOLD)
        put(lx, TOP + 4, lz, "lantern", hanging="false")
    base = TOP + 2
    for tier, half in enumerate(halves):
        for dx in range(-half, half + 1):
            for dz in range(-half, half + 1):
                edge = max(abs(dx), abs(dz))
                for y in range(base, base + 5):
                    if edge < half:
                        put(px + dx, y, pz + dz, "air")
                    elif abs(dx) == half and abs(dz) == half:
                        put(px + dx, y, pz + dz, POST)
                    elif min(abs(dx), abs(dz)) <= 1 and base + 1 <= y <= base + 3:
                        put(px + dx, y, pz + dz, GLOW if (y == base + 2 and min(abs(dx), abs(dz)) == 0) else
                            "red_stained_glass")
                    elif y == base:
                        put(px + dx, y, pz + dz, DARK_BRICKS)
                    else:
                        put(px + dx, y, pz + dz, RED if (dx + dz + y) % 3 else "nether_wart_block")
                put(px + dx, base + 5, pz + dz, GOLD if edge == half and abs(dx) == abs(dz) else
                    RED if edge == half and (dx + dz) % 2 else DARK_BRICKS)
                put(px + dx, base - 1, pz + dz, DARK_BRICKS if edge == half else "polished_deepslate")
        if tier == 0:  # the door, toward the middle of the court
            for along in (-1, 0, 1):
                for y in range(base, base + 4):
                    put(px + dx0 * half + (along if dz0 else 0), y, pz + dz0 * half + (along if dx0 else 0), "air")
        else:  # a balcony with a rail round the storey
            for dx in range(-half - 1, half + 2):
                for dz in range(-half - 1, half + 2):
                    if max(abs(dx), abs(dz)) == half + 1:
                        add(px + dx, base - 1, pz + dz, DARK_SLAB, type="top")
                        add(px + dx, base, pz + dz, RED_WALL if (dx + dz) % 3 else DARK_WALL)
        put(px, base + 4, pz, "chain")
        put(px, base + 3, pz, "lantern", hanging="true")
        # Brackets under the eaves, then the eaves, sloping out and down, their corners turned up
        eave = base + 6
        for dx in range(-half - 1, half + 2):
            for dz in range(-half - 1, half + 2):
                if max(abs(dx), abs(dz)) == half + 1:
                    stairs(px + dx, base + 5, pz + dz, toward(-dx, -dz), DARK_STAIRS, "top", only_empty=False)
        for dx in range(-half - 3, half + 4):
            for dz in range(-half - 3, half + 4):
                edge = max(abs(dx), abs(dz))
                if edge <= half:
                    if edge >= half - 1:
                        put(px + dx, eave, pz + dz, ROOF)
                    elif edge >= half - 2:
                        put(px + dx, eave, pz + dz, ROOF_SLAB, type="bottom")
                    continue
                corner = abs(dx) == abs(dz)
                out = edge - half
                y = eave - (out - 1) + (2 if corner and out == 3 else 1 if corner and out == 2 else 0)
                facing = toward(-dx, -dz)
                if corner and out == 3:
                    put(px + dx, y, pz + dz, GOLD)
                    put(px + dx, y + 1, pz + dz, RED_WALL)
                    put(px + dx, y - 1, pz + dz, "chain")
                    put(px + dx, y - 2, pz + dz, "lantern", hanging="true")
                elif corner:
                    put(px + dx, y, pz + dz, GOLD if out == 2 else ROOF)
                else:
                    put(px + dx, y, pz + dz, ROOF_STAIRS, facing=facing, half="bottom")
                    if out == 3:
                        put(px + dx, y - 1, pz + dz, DARK_STAIRS, facing=OPPOSITE[facing], half="top")
        base += 7
    spire = base - 1
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if max(abs(dx), abs(dz)) <= 1:
                put(px + dx, spire, pz + dz, ROOF)
            else:
                put(px + dx, spire, pz + dz, ROOF_STAIRS, facing=toward(-dx, -dz), half="bottom")
    for y, name in enumerate((GOLD, DARK_WALL, GOLD, RED_WALL, GLOW, GOLD, DARK_WALL, GOLD, "lightning_rod")):
        put(px, spire + 1 + y, pz, name, **({"facing": "up", "powered": "false"} if name == "lightning_rod" else {}))
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):  # rings on the spire
        put(px + dx, spire + 3, pz + dz, "lantern", hanging="false")
        put(px + dx, spire + 5, pz + dz, GOLD)


def shrine():
    """The way home: a basin on a raised dais under a double-roofed pavilion, sealed until he falls, guarded by two
    beasts, censers and lamps. The middle pillar is where his egg is set the first time."""
    sx, sz = CX - SHRINE, CZ
    for x, z, d, a in disc(sx, sz, 12.4):
        put(x, TOP, z, GOLD if d > 11.6 else DARK_BRICKS)
        if d <= 11.6:
            put(x, TOP + 1, z, CARVED if d > 10.8 else GOLD if round(d) == 7 else DARK if (x + z) % 2 else DARK_BRICKS)
        if 10.8 < d <= 11.6 and (x + z) % 4 == 0:
            put(x, TOP + 2, z, DARK_WALL)
            put(x, TOP + 3, z, "lantern", hanging="false")
    for dz in range(-3, 4):
        stairs(sx + 12, TOP, sz + dz, "west")
        stairs(sx + 11, TOP + 1, sz + dz, "west")
    for side in (-1, 1):
        put(sx + 12, TOP, sz + side * 5, DARK_BRICKS)
        put(sx + 12, TOP + 1, sz + side * 5, CARVED)
        guardian(sx + 12, TOP + 2, sz + side * 5, "east")
        for cx_, cz_ in ((sx + 7, sz + side * 8), (sx - 7, sz + side * 8)):
            put(cx_, TOP + 2, cz_, "cauldron")
            put(cx_, TOP + 3, cz_, "campfire", facing="north", lit="true", signal_fire="false", waterlogged="false")
    for x, z, d, a in disc(sx, sz, 4.4):
        if d <= 2.5:
            put(x, TOP + 1, z, "obsidian")
            put(x, TOP + 2, z, "air")
        elif d <= 3.5:
            put(x, TOP + 2, z, "crying_obsidian")
        else:
            put(x, TOP + 2, z, GOLD if (x + z) % 2 else DARK_BRICKS)
    for y in range(TOP + 2, TOP + 5):
        put(sx, y, sz, "obsidian")
    put(sx, TOP + 5, sz, GOLD)
    for cx_, cz_ in ((-7, -7), (-7, 7), (7, -7), (7, 7), (-7, 0), (7, 0), (0, -7), (0, 7)):
        for y in range(TOP + 2, TOP + 11):
            put(sx + cx_, y, sz + cz_, GOLD if y in (TOP + 2, TOP + 10) else POST)
    for low, half, eave in ((TOP + 11, 7, 4), (TOP + 18, 4, 3)):
        for dx in range(-half - eave, half + eave + 1):
            for dz in range(-half - eave, half + eave + 1):
                edge = max(abs(dx), abs(dz))
                if edge <= half:
                    put(sx + dx, low, sz + dz, DARK_BRICKS if edge == half else RED if edge % 2 else GOLD)
                    if edge == half:
                        stairs(sx + dx, low - 1, sz + dz, toward(-dx, -dz), DARK_STAIRS, "top", only_empty=True)
                    continue
                corner = abs(dx) == abs(dz)
                out = edge - half
                y = low - (out - 1) // 2 + (1 if corner and out == eave else 0)
                if corner and out == eave:
                    put(sx + dx, y, sz + dz, GOLD)
                    put(sx + dx, y + 1, sz + dz, RED_WALL)
                    put(sx + dx, y - 1, sz + dz, "chain")
                    put(sx + dx, y - 2, sz + dz, "lantern", hanging="true")
                else:
                    put(sx + dx, y, sz + dz, ROOF_STAIRS, facing=toward(-dx, -dz), half="bottom")
        for edge in range(half, 0, -1):
            y = low + 1 + (half - edge)
            for dx in range(-edge, edge + 1):
                for dz in range(-edge, edge + 1):
                    if max(abs(dx), abs(dz)) == edge:
                        put(sx + dx, y, sz + dz, ROOF_STAIRS, facing=toward(-dx, -dz), half="bottom")
                    elif edge == 1:
                        put(sx + dx, y, sz + dz, ROOF)
        if low == TOP + 11:
            for cx_, cz_ in ((-4, -4), (-4, 4), (4, -4), (4, 4)):
                for y in range(low + 1, TOP + 18):
                    put(sx + cx_, y, sz + cz_, POST)
    for y, name in enumerate((GOLD, GLOW, GOLD, RED_WALL, GOLD, GLOW, GOLD, "lightning_rod")):
        put(sx, TOP + 23 + y, sz, name, **({"facing": "up", "powered": "false"} if name == "lightning_rod" else {}))
    for y in range(TOP + 7, TOP + 11):
        put(sx, y, sz, "chain")
    put(sx, TOP + 6, sz, "lantern", hanging="true")


def pond(px, pz):
    """A round lily pond in a black and gold rim, lit from below, with a stone lantern on a stepping stone."""
    for x, z, d, a in disc(px, pz, 6.8):
        if d <= 5.6:
            put(x, FLOOR, z, "water", level="0")
            put(x, FLOOR - 1, z, "water", level="0")
            put(x, FLOOR - 2, z, GLOW if rnd(x, z, 61) < 0.18 else "crimson_nylium")
            if d > 1.5 and rnd(x, z, 62) < 0.16:
                put(x, TOP, z, "lily_pad")
            elif d > 1.5 and rnd(x, z, 63) < 0.08:
                put(x, FLOOR - 1, z, "sea_pickle", pickles="4", waterlogged="true")
        else:
            put(x, FLOOR, z, GOLD if (x + z) % 2 else CARVED)
            put(x, TOP, z, DARK_SLAB, type="bottom")
    for x, z, d, a in disc(px, pz, 1.2):
        put(x, FLOOR, z, CARVED)
        put(x, FLOOR - 1, z, DARK_BRICKS)
    put(px, TOP, pz, CARVED)
    put(px, TOP + 1, pz, DARK_WALL)
    put(px, TOP + 2, pz, GLOW)
    put(px, TOP + 3, pz, DARK_SLAB, type="bottom")
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        stairs(px + dx, TOP + 3, pz + dz, toward(-dx, -dz), DARK_STAIRS, "top")


def ponds():
    for index in range(8):
        bearing = math.radians(22.5 + index * 45)
        if index in (3, 4):
            continue  # the shrine's side
        pond(CX + round(math.cos(bearing) * 73), CZ + round(math.sin(bearing) * 73))


def tree(px, pz):
    """A crimson tree in a planter: a crooked stem, a wide canopy of wart lit through with shroomlight, vines below."""
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            edge = max(abs(dx), abs(dz))
            put(px + dx, TOP, pz + dz, RED if edge == 2 else "crimson_nylium")
            if edge == 2:
                put(px + dx, TOP + 1, pz + dz, DARK_SLAB, type="bottom")
    lean = (1, 0) if rnd(px, pz, 64) < 0.5 else (0, 1)
    for y in range(TOP + 1, TOP + 9):
        shift = 1 if y > TOP + 5 else 0
        put(px + lean[0] * shift, y, pz + lean[1] * shift, "crimson_stem")
    cx_, cz_ = px + lean[0], pz + lean[1]
    for x in range(cx_ - 5, cx_ + 6):
        for y in range(TOP + 7, TOP + 12):
            for z in range(cz_ - 5, cz_ + 6):
                d = math.hypot((x - cx_) / 4.6, (y - TOP - 9) / 2.2, (z - cz_) / 4.6)
                if d <= 1.0 and rnd(x * 7 + y, z, 65) < 0.92:
                    add(x, y, z, GLOW if rnd(x, y + z, 66) < 0.1 else "nether_wart_block")
    for x, z, d, a in disc(cx_, cz_, 4.2, 2.0):
        if rnd(x, z, 67) < 0.35:
            for k in range(1 + int(rnd(x, z, 68) * 4)):
                add(x, TOP + 7 - k, z, "weeping_vines_plant")


def trees():
    for index in range(16):
        bearing = 11.25 + index * 22.5
        if 160 < bearing < 200:
            continue  # the shrine's side
        a = math.radians(bearing)
        tree(CX + round(math.cos(a) * 81), CZ + round(math.sin(a) * 81))


def hall(px, pz, faces, bell):
    """A two-storey tower hall at the end of the north or south way: an open ground floor on crimson posts, a walled
    upper storey with lattice windows round a great bell (or a drum), each storey under bracketed upturned eaves."""
    half = 5
    for dx in range(-half - 2, half + 3):
        for dz in range(-half - 2, half + 3):
            edge = max(abs(dx), abs(dz))
            put(px + dx, TOP, pz + dz, GOLD if edge == half + 2 else DARK_BRICKS)
            if edge <= half + 1:
                put(px + dx, TOP + 1, pz + dz, CARVED if edge == half + 1 else DARK)
    fx, fz = WAYS[faces]
    for k in range(-2, 3):  # steps up from the way
        stairs(px + fx * (half + 3) + (k if fz else 0), TOP, pz + fz * (half + 3) + (k if fx else 0), OPPOSITE[faces])
    base = TOP + 2
    for storey in range(2):
        for dx in range(-half, half + 1):
            for dz in range(-half, half + 1):
                edge = max(abs(dx), abs(dz))
                for y in range(base, base + 6):
                    if edge < half:
                        put(px + dx, y, pz + dz, "air")
                    elif abs(dx) % 5 == 0 and abs(dz) % 5 == 0 or (storey == 0 and min(abs(dx), abs(dz)) == 0):
                        put(px + dx, y, pz + dz, POST if not (storey == 0 and min(abs(dx), abs(dz)) == 0) else "air")
                    elif storey == 1:
                        put(px + dx, y, pz + dz, "red_stained_glass" if 1 <= y - base <= 4 and min(abs(dx), abs(dz)) <= 2
                            else RED)
                    elif y == base + 5:
                        put(px + dx, y, pz + dz, RED_STAIRS, facing=toward(-dx, -dz), half="top")
                put(px + dx, base + 6, pz + dz, GOLD if edge == half and abs(dx) == abs(dz) else
                    RED if edge == half else DARK_BRICKS)
        eave = base + 7
        for dx in range(-half - 3, half + 4):
            for dz in range(-half - 3, half + 4):
                edge = max(abs(dx), abs(dz))
                if edge <= half:
                    if storey == 1 or edge >= half - 1:
                        put(px + dx, eave, pz + dz, ROOF)
                    continue
                corner = abs(dx) == abs(dz)
                out = edge - half
                y = eave - (out - 1) + (2 if corner and out == 3 else 1 if corner and out == 2 else 0)
                if corner and out == 3:
                    put(px + dx, y, pz + dz, GOLD)
                    put(px + dx, y + 1, pz + dz, RED_WALL)
                    put(px + dx, y - 1, pz + dz, "chain")
                    put(px + dx, y - 2, pz + dz, "lantern", hanging="true")
                elif corner:
                    put(px + dx, y, pz + dz, GOLD if out == 2 else ROOF)
                else:
                    put(px + dx, y, pz + dz, ROOF_STAIRS, facing=toward(-dx, -dz), half="bottom")
                    if out == 3:
                        put(px + dx, y - 1, pz + dz, DARK_STAIRS, facing=toward(dx, dz), half="top")
        if storey == 0:
            for dx in range(-half - 1, half + 2):  # a railed walk round the upper storey
                for dz in range(-half - 1, half + 2):
                    if max(abs(dx), abs(dz)) == half + 1:
                        add(px + dx, eave + 1, pz + dz, RED_WALL)
        base += 8
    top = base
    for edge in range(half, 0, -1):
        y = top + (half - edge)
        for dx in range(-edge, edge + 1):
            for dz in range(-edge, edge + 1):
                if max(abs(dx), abs(dz)) == edge:
                    put(px + dx, y, pz + dz, ROOF_STAIRS, facing=toward(-dx, -dz), half="bottom")
                elif edge == 1:
                    put(px + dx, y, pz + dz, ROOF)
    for y, name in enumerate((GOLD, GLOW, GOLD, "lightning_rod")):
        put(px, top + half + y, pz, name, **({"facing": "up", "powered": "false"} if name == "lightning_rod" else {}))
    upper = TOP + 10
    if bell:
        put(px, upper + 4, pz, "chain")
        put(px, upper + 3, pz, "bell", attachment="ceiling", facing="north", powered="false")
    else:  # a great drum on a stand
        for dy in range(-1, 2):
            for dz in range(-2, 3):
                if abs(dy) + abs(dz) <= 2:
                    put(px, upper + 2 + dy, pz + dz, "red_concrete" if abs(dy) + abs(dz) == 2 else "white_wool")
                    put(px - 1, upper + 2 + dy, pz + dz, GOLD if abs(dy) + abs(dz) == 2 else "red_concrete")
                    put(px + 1, upper + 2 + dy, pz + dz, GOLD if abs(dy) + abs(dz) == 2 else "red_concrete")
    for dx in range(-half + 1, half):  # the upper floor
        for dz in range(-half + 1, half):
            put(px + dx, upper - 1, pz + dz, "polished_deepslate")
    for dy in range(TOP + 2, upper - 1):  # a ladder up the back post
        put(px - fx * (half - 1), dy, pz - fz * (half - 1), "ladder", facing=faces)


def depth_at(o, x, z):
    """How far the root reaches below the floor at a column, rough as broken rock."""
    shape = max(0.0, 1 - o / EDGE) ** 0.9
    rough = (rnd(x // 3, z // 3, 41) - 0.5) * 5 + (rnd(x, z, 42) - 0.5) * 2
    return max(8, int(8 + (FLOOR - 10) * shape + rough * min(1.0, shape * 3)))


def cone_radius(y):
    """The octagonal reach of the root at a height, for the dragon to coil round."""
    below = FLOOR - y
    shape = min(1.0, max(0.0, (below - 8) / (FLOOR - 10)))
    return EDGE * (1 - shape ** (1 / 0.9))


def root():
    """The court's footing: a masonry skirt with glowing niches under the rim, then rock — end stone layered with
    blackstone, split by crimson veins and streaks of crying obsidian — hanging in spikes underneath. Only its shell
    is laid, the rest is left to the island."""
    columns = {(x, z): (o, d, a) for x, z, o, d, a in court(EDGE + 0.6)}
    depth = {(x, z): depth_at(min(o, EDGE), x, z) for (x, z), (o, d, a) in columns.items()}
    for (x, z), (o, d, a) in columns.items():
        bottom = FLOOR - depth[x, z]
        # A cell shows where a neighbouring column ends above it: only those, the underside and the skirt are laid
        shown = max(FLOOR - depth.get((x + dx, z + dz), 0) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        for y in range(bottom, FLOOR - 1):
            below = FLOOR - y
            if not (y <= shown + 1 or y < bottom + 3 or below <= 7):
                continue
            if below <= 5:
                if o > EDGE - 0.6:
                    name = GOLD if below == 5 else GLOW if below == 3 and (x + z) % 5 == 0 else \
                        CARVED if below == 3 else RED if below in (2, 4) else DARK_BRICKS
                else:
                    name = DARK_BRICKS
            elif below == 6:
                name = DARK_STAIRS
                if o > EDGE - 1.5:
                    stairs(x, y, z, inward(x, z), DARK_STAIRS, "top")
                    continue
                name = DARK_BRICKS
            else:
                vein = off(a + 7 * math.sin(y * 0.3), 24) * math.pi / 180 * d < 0.8
                streak = rnd(x // 2, z // 2 + y // 5, 43) < 0.05
                band = (y + int(3 * math.sin(a * math.pi / 90) + 2 * math.sin(d * 0.3))) % 11
                roll = rnd(x * 3 + y, z, 2)
                if vein:
                    name = GLOW if rnd(x, z + y, 44) < 0.2 else "magma_block" if rnd(x, y, 45) < 0.3 else \
                        "nether_wart_block" if rnd(x, y, 46) < 0.5 else RED
                elif streak:
                    name = "crying_obsidian" if rnd(x, z, y) < 0.4 else "obsidian"
                elif band in (0, 1):
                    name = "basalt" if roll < 0.6 else "polished_basalt"
                elif band == 5:
                    name = "gilded_blackstone" if roll < 0.15 else "polished_blackstone"
                else:
                    name = "blackstone" if roll < 0.55 else "deepslate" if roll < 0.8 else \
                        "cobbled_deepslate" if roll < 0.93 else "crimson_nylium"
            put(x, y, z, name)
        # Spikes of rock hanging under
        if o < EDGE - 6 and rnd(x, z, 48) < 0.012:  # crimson roots and vines hanging under
            for step in range(2 + int(rnd(x, z, 49) * 6)):
                add(x, bottom - 1 - step, z, "weeping_vines_plant")
            continue
        if o < EDGE - 6 and rnd(x, z, 46) < 0.035:
            length = 4 + int(rnd(x, z, 47) * 13)
            for step in range(length):
                y = bottom - 1 - step
                name = "pointed_dripstone" if step == length - 1 else "basalt" if step % 3 == 0 else "blackstone"
                if name == "pointed_dripstone":
                    put(x, y, z, name, thickness="tip", vertical_direction="down", waterlogged="false")
                else:
                    put(x, y, z, name)
    # Chains and lamps hung from under the rim
    for x, z, o, d, a in court(EDGE - 0.6, EDGE - 1.6):
        if (x * 5 + z * 11) % 7 == 0:
            drop = 3 + int(rnd(x, z, 4) * 6)
            start = FLOOR - 7
            for y in range(start - drop, start):
                add(x, y, z, "chain")
            lantern(x, start - drop - 1, z)


def tube(points, radius_at, paint):
    """A body swept along points: each point a sphere of the radius given, painted by where in it a cell lies."""
    for i, (px, py, pz) in enumerate(points):
        r = radius_at(i)
        nx, ny, nz = (points[min(i + 1, len(points) - 1)][k] - points[max(i - 1, 0)][k] for k in range(3))
        span = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
        along = (nx / span, ny / span, nz / span)
        for x in range(int(px - r) - 1, int(px + r) + 2):
            for y in range(int(py - r) - 1, int(py + r) + 2):
                for z in range(int(pz - r) - 1, int(pz + r) + 2):
                    v = (x + 0.5 - px, y + 0.5 - py, z + 0.5 - pz)
                    if v[0] ** 2 + v[1] ** 2 + v[2] ** 2 <= r * r:
                        name = paint(i, v, r, along, (x, y, z))
                        if name:
                            put(x, y, z, name)


def dragon():
    """The stone dragon: its tail at the root's tip, three coils up round the rock, a reaching neck over the west
    rim, and its head with open jaws above the shrine, looking down on the fight. Claws grip the rim."""
    coil = []
    steps = 520
    end_angle = math.pi  # the west
    turns = 1.7
    for i in range(steps):
        s = i / (steps - 1)
        y = 8 + s * (FLOOR - 18 - 8)
        angle = end_angle - (1 - s) * turns * 2 * math.pi
        reach = cone_radius(y) * 1.03 + 1.0 + 6.4 * min(1.0, s * 2.5)
        coil.append((CX + math.cos(angle) * reach, y, CZ + math.sin(angle) * reach))
    # The neck: out and up past the rim, then over and down toward the shrine
    p0 = coil[-1]
    p1 = (CX - EDGE - 18, FLOOR + 44, CZ)
    p2 = (CX - SHRINE - 11, FLOOR + 40, CZ)
    neck = []
    for i in range(1, 140):
        t = i / 139
        neck.append(tuple((1 - t) ** 2 * p0[k] + 2 * (1 - t) * t * p1[k] + t * t * p2[k] for k in range(3)))
    body = coil + neck

    def radius(i):
        s = i / (len(body) - 1)
        if i < len(coil):
            return 1.2 + 6.0 * min(1.0, (i / len(coil)) * 3.0)
        return 7.0 - 1.2 * (i - len(coil)) / len(neck)

    def paint(i, v, r, along, cell):
        x, y, z = cell
        px, py, pz = body[i]
        out = (px - CX, 0.0, pz - CZ)
        span = math.hypot(out[0], out[2]) or 1.0
        out = (out[0] / span, 0.0, out[2] / span)
        if i >= len(coil):  # the neck faces the court with its belly
            out = (-1.0, 0.2, 0.0)
        facing = (v[0] * out[0] + v[1] * out[1] + v[2] * out[2]) / r
        up = v[1] / r
        if facing < -0.45:  # the belly, against the rock or toward the court: gold plates
            return GOLD if int(i / 9) % 2 else "raw_gold_block"
        if up > 0.7 and facing > -0.2:
            return "black_concrete" if int(i / 4) % 2 else DARK
        scale = (int(i / 6) + int((math.atan2(v[1], facing) + 4) * 2)) % 4
        return (RED, RED, "nether_wart_block", "red_concrete")[scale]

    tube(body, radius, paint)
    # A ridge of black spines down its back, and gold tips at the end of its tail
    for i in range(20, len(body), 11):
        px, py, pz = body[i]
        r = radius(i)
        for rise in range(2 + int(r * 0.45)):
            put(round(px - 0.5), round(py + r + rise - 0.5), round(pz - 0.5), DARK_WALL if rise else DARK)
    for i in range(0, 20, 4):
        px, py, pz = body[i]
        put(round(px), round(py) - 1, round(pz), GOLD)
    # Claws on the rim, either side of where it climbs over
    for bearing in (150, 210, 110, 250):
        a = math.radians(bearing)
        reach = EDGE / math.cos(math.radians(off(bearing, 45) if off(bearing, 45) <= 22.5 else 45 - off(bearing, 45)))
        x0, z0 = CX + math.cos(a) * (reach + 8), CZ + math.sin(a) * (reach + 8)
        x1, z1 = CX + math.cos(a) * (reach - 0.5), CZ + math.sin(a) * (reach - 0.5)
        limb = [(x0 + (x1 - x0) * t, FLOOR - 16 + 17 * t, z0 + (z1 - z0) * t) for t in [k / 40 for k in range(41)]]
        tube(limb, lambda i: 2.6 - i / 40 * 1.2, lambda i, v, r, a_, c: RED if v[1] > -0.3 else GOLD)
        for side in (-1, 0, 1):
            tx = x1 + math.sin(a) * side * 1.2
            tz = z1 - math.cos(a) * side * 1.2
            for rise in (0, 1, 2):
                put(round(tx - math.cos(a) * rise * 0.5), TOP + rise, round(tz - math.sin(a) * rise * 0.5),
                    GOLD if rise < 2 else "raw_gold_block")
    head()


def ellipsoid(cx, cy, cz, rx, ry, rz, paint):
    for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
        for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
            for z in range(int(cz - rz) - 1, int(cz + rz) + 2):
                v = ((x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry, (z + 0.5 - cz) / rz)
                if v[0] ** 2 + v[1] ** 2 + v[2] ** 2 <= 1.0:
                    name = paint(v, (x, y, z))
                    if name:
                        put(x, y, z, name)


def head():
    """The dragon's head above the shrine, looking east down the court: skull, long snout, open jaws with teeth,
    glowing eyes under gold brows, swept horns, a crimson mane and whiskers trailing."""
    hx, hy, hz = CX - SHRINE - 12, FLOOR + 43, CZ
    k = 2.1  # drawn at this many times the sizes below

    def at(dx, dy, dz):
        return hx + dx * k, hy + dy * k, hz + dz * k

    def oval(dx, dy, dz, rx, ry, rz, paint):
        ellipsoid(*at(dx, dy, dz), rx * k, ry * k, rz * k, paint)

    def dot(dx, dy, dz, name):
        x, y, z = at(dx, dy, dz)
        put(round(x), round(y), round(z), name)

    oval(0, 0, 0, 4.6, 3.6, 3.8, lambda v, c: RED if v[1] > -0.2 else DARK if v[1] > -0.6 else GOLD)  # skull
    oval(6, -0.8, 0, 4.8, 2.0, 2.6, lambda v, c: RED if v[1] > 0 else DARK)  # snout
    oval(10.2, -0.4, 0, 1.4, 1.6, 2.2, lambda v, c: "black_concrete")  # nose
    oval(5, -4.6, 0, 4.6, 1.2, 2.2, lambda v, c: GOLD if v[1] < -0.3 else RED)  # lower jaw, open
    oval(3, -3, 0, 4.0, 0.9, 1.4, lambda v, c: "air")  # the open mouth
    for n in range(5):  # teeth
        for side in (-1, 1):
            dot(2.4 + n * 1.5, -2.4, side * 1.5, "bone_block")
            dot(3.0 + n * 1.5, -3.6, side * 1.5, "bone_block")
    dot(1, -3, 0, GLOW)  # fire in the throat
    for side in (-1, 1):
        dot(2.5, 1, side * 3.0, GLOW)  # eyes
        dot(2.5, 1, side * 3.4, "ochre_froglight")
        for n in range(4):  # brows
            dot(1 + n * 0.8, 2.4 + n * 0.2, side * 2.8, GOLD)
        horn = [at(-1 - t * 7, 3 + t * 4.5 - t * t * 1.5, side * (1.8 + t * 2)) for t in [n / 30 for n in range(31)]]
        tube(horn, lambda i: (1.2 - i / 30 * 0.85) * k, lambda i, v, r, a, c: GOLD if i % 6 else "raw_gold_block")
        whisker = [at(9 - t * 2, -1.5 - t * 6 + t * t * 2, side * (2.0 + t * 4)) for t in [n / 30 for n in range(31)]]
        tube(whisker, lambda i: 0.7, lambda i, v, r, a, c: RED)
    for n in range(16):  # mane
        t = n / 15
        for side in (-1, 1):
            for rise in range(4):
                dot(-3 - t * 6, 2 + math.sin(t * 3) * 1.2 + rise * 0.7, side * (1.6 + rise * 0.5),
                    "nether_wart_block" if rise < 3 else RED_WALL)


def islet(cx, cy, cz, reach, kind):
    """A drifting crag with something on it: a crimson tree, a lantern pavilion, or a small shrine of gold."""
    for x, z, d, a in disc(cx, cz, reach):
        depth = int((reach - d) * 1.4 + rnd(x, z, 51) * 2) + 1
        for y in range(cy - depth, cy):
            put(x, y, z, "blackstone" if rnd(x, y + z, 52) < 0.55 else "basalt" if y % 3 else
                "magma_block" if rnd(x, z, y) < 0.3 else "deepslate")
        put(x, cy, z, "crimson_nylium" if d < reach - 1 else "polished_blackstone")
        if d < reach - 0.8 and rnd(x, z, 53) < 0.12:
            drop = 2 + int(rnd(x, z, 54) * 5)
            for k in range(drop):
                y = cy - depth - 1 - k
                if k == drop - 1:
                    put(x, y, z, "weeping_vines", age="25")
                else:
                    put(x, y, z, "weeping_vines_plant")
    if kind == "tree":
        for y in range(cy + 1, cy + 7):
            put(cx, y, cz, "crimson_stem")
        for x, z, d, a in disc(cx, cz, 3.6):
            for y in (cy + 6, cy + 7):
                if d <= 3.6 - (y - cy - 6):
                    add(x, y, z, "shroomlight" if rnd(x, z, y) < 0.12 else "nether_wart_block")
        put(cx, cy + 8, cz, "nether_wart_block")
        for x, z, d, a in disc(cx, cz, 3.2, 2.2):
            if rnd(x, z, 55) < 0.5:
                for k in range(1 + int(rnd(x, z, 56) * 3)):
                    add(x, cy + 5 - k, z, "weeping_vines_plant")
    elif kind == "pavilion":
        for dx, dz in ((-2, -2), (-2, 2), (2, -2), (2, 2)):
            for y in range(cy + 1, cy + 5):
                put(cx + dx, y, cz + dz, POST)
        for dx in range(-3, 4):
            for dz in range(-3, 4):
                edge = max(abs(dx), abs(dz))
                if edge == 3:
                    stairs(cx + dx, cy + 5, cz + dz, toward(-dx, -dz), ROOF_STAIRS)
                else:
                    put(cx + dx, cy + 5, cz + dz, ROOF if edge else GOLD)
        put(cx, cy + 6, cz, GOLD)
        put(cx, cy + 4, cz, "chain")
        put(cx, cy + 3, cz, "lantern", hanging="true")
        put(cx, cy + 1, cz, CARVED)
    else:
        put(cx, cy + 1, cz, DARK_BRICKS)
        put(cx, cy + 2, cz, GOLD)
        put(cx, cy + 3, cz, GLOW)
        put(cx, cy + 4, cz, GOLD)
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            stairs(cx + dx, cy + 1, cz + dz, toward(-dx, -dz))
            put(cx + dx, cy + 3, cz + dz, "lantern", hanging="false")


def islets():
    for bearing, reach, rise, size, kind in ((60, 104, -28, 7, "tree"), (110, 106, -8, 6, "pavilion"),
                                             (150, 101, -40, 5, "shrine"), (205, 104, 6, 6, "tree"),
                                             (245, 103, -20, 7, "pavilion"), (290, 106, -34, 5, "shrine"),
                                             (325, 101, -10, 6, "tree"), (180, 107, -48, 5, "shrine"),
                                             (35, 102, 2, 5, "pavilion"), (130, 100, 10, 4, "tree")):
        a = math.radians(bearing)
        islet(CX + round(math.cos(a) * reach), FLOOR + rise, CZ + round(math.sin(a) * reach), size, kind)


def fragments():
    """Glitch shards hanging in the air round the court: a few pixels of crimson, gold and black out of place."""
    colours = ("red_stained_glass", "red_concrete", GOLD, "black_concrete", "black_stained_glass", GLOW)
    for index in range(110):
        bearing = math.radians(index * 3.27 + rnd(index, 1, 21) * 3)
        reach = 95.5 + rnd(index, 2, 22) * 16
        x, z = CX + round(math.cos(bearing) * reach), CZ + round(math.sin(bearing) * reach)
        y = FLOOR - 52 + int(rnd(index, 3, 23) * 80)
        if x > CX + 85 and abs(z - CZ) <= 16:
            continue  # leave the way in clear
        for part in range(1 + int(rnd(index, 4, 24) * 5)):
            px = x + int(rnd(index, part, 25) * 3) - 1
            py = y + int(rnd(index, part, 26) * 3) - 1
            pz = z + int(rnd(index, part, 27) * 3) - 1
            add(px, py, pz, colours[int(rnd(index, part, 28) * len(colours))])


def stair_tower():
    """The way up from the island: a bridge from the great gate to an open tower of black posts, whose stair winds
    down round a crimson core. Open on every side, so that wherever the island meets it one can step off."""
    tx, tz = CX + TOWER, CZ
    # The bridge, on a stepped arch
    for x in range(CX + 91, tx - 5):
        for z in range(CZ - 4, CZ + 5):
            side = abs(z - CZ)
            put(x, FLOOR, z, GOLD if side == 3 else RED if side < 3 else DARK_BRICKS)
            put(x, FLOOR - 1, z, DARK_BRICKS)
            if side == 4:
                put(x, TOP, z, DARK_BRICKS if x % 4 == 0 else RED_WALL)
                if x % 4 == 0:
                    put(x, TOP + 1, z, GOLD)
                    lantern(x, TOP + 2, z, hanging=False)
            arch = 2 + int(((x - (CX + 91)) - (tx - 5 - CX - 91) / 2) ** 2 / 10)
            for y in range(FLOOR - 2, FLOOR - 2 - min(arch, 8), -1):
                if side in (3, 4):
                    put(x, y, z, DARK_BRICKS if y % 3 else RED)
    lap = 26.0  # blocks the stair falls in one turn
    for x, z, d, a in disc(tx, tz, 6.9):
        if d <= 2.4:
            for y in range(1, TOP + 6):
                put(x, y, z, GOLD if y % 9 == 0 else GLOW if (y % 9 == 4 and d > 1.4) else RED if d > 1.4 else CARVED)
            continue
        if d > 6.0:
            if off(a, 45) * math.pi / 180 * d < 0.8:
                for y in range(1, TOP + 6):
                    put(x, y, z, GOLD if y % 9 == 0 else DARK_BRICKS)
                    if y % 9 == 5:
                        lantern(x + (1 if x > tx else -1), y, z, hanging=False)
            continue
        turned = (180.0 - a) % 360.0  # going round from the bridge
        for k in range(8):
            y = round(FLOOR - (turned + 360 * k) / 360.0 * lap)
            if y < 1:
                break
            if y >= FLOOR - 1:
                put(x, FLOOR, z, RED if d < 5 else GOLD)
                continue
            a_rad = math.radians(a)
            up = toward(-math.sin(a_rad), math.cos(a_rad))  # back toward the top
            put(x, y, z, DARK_STAIRS if d < 5.2 else RED_STAIRS, facing=up, half="bottom")
            add(x, y - 1, z, DARK_BRICKS)
    # The tower's roof
    for dx in range(-9, 10):
        for dz in range(-9, 10):
            edge = max(abs(dx), abs(dz))
            if edge > 9:
                continue
            y = TOP + 6 + max(0, 6 - edge)
            if edge >= 7:
                stairs(tx + dx, TOP + 6 - (edge - 7), tz + dz, toward(-dx, -dz), ROOF_STAIRS)
            else:
                put(tx + dx, y, tz + dz, ROOF if edge else GOLD)
    for y, name in enumerate((GOLD, GLOW, GOLD, "lightning_rod")):
        put(tx, TOP + 13 + y, tz, name, **({"facing": "up", "powered": "false"} if name == "lightning_rod" else {}))


def build():
    blocks.clear()
    root()
    fight_floor()
    terrace()
    rail()
    for sx, sz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        pagoda(CX + sx * 49, CZ + sz * 49)
    ponds()
    trees()
    hall(CX, CZ - 83, "south", True)
    hall(CX, CZ + 83, "north", False)
    parapet()
    for way in ("north", "south", "west", "east"):
        gate(way, round(FIGHT + 1), 9, 18, roofs=2)
    gate("east", round(EDGE - 2), 12, 22, roofs=3, inner_posts=True)
    shrine()
    colonnade()
    stone_lanterns()
    braziers()
    stair_tower()
    dragon()
    islets()
    fragments()
    join_walls(blocks)


def main():
    build()
    # Thuy Lei himself, waiting on the pearl in the middle of the floor
    waiting = [{"pos": [CX + 0.5, float(TOP), CZ + 0.5], "blockPos": [CX, TOP, CZ],
                "nbt": {"id": "marblefadegolem:thuy_lei"}}]
    kinds = set()
    for tx in range(SIZE[0] // TILE):
        for tz in range(SIZE[2] // TILE):
            x0, z0 = tx * TILE, tz * TILE
            tile = {(x - x0, y, z - z0): state for (x, y, z), state in blocks.items()
                    if x0 <= x < x0 + TILE and z0 <= z < z0 + TILE}
            here = [dict(e, pos=[e["pos"][0] - x0, e["pos"][1], e["pos"][2] - z0],
                         blockPos=[e["blockPos"][0] - x0, e["blockPos"][1], e["blockPos"][2] - z0])
                    for e in waiting if x0 <= e["blockPos"][0] < x0 + TILE and z0 <= e["blockPos"][2] < z0 + TILE]
            kinds |= write_structure(OUT / f"tile_{tx}_{tz}.nbt", (TILE, SIZE[1], TILE), tile, here)
    # The island's own end stone is left out, so that only the court is kept from being broken
    write_tag(TAG, kinds - {"end_stone"})


if __name__ == "__main__":
    main()
