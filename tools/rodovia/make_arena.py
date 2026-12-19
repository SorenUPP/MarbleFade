"""Builds Rodovia's arena as a structure file: one great white and gold tower trimmed in black, with a colosseum as its
top floor. She waits in the middle of that floor. A stair climbs inside the tower's walls from the door to the arena.

Run from the project folder:
    python tools/rodovia/make_arena.py

Writes the structure the mod spawns in deserts. North is -z: the door is in the south.
"""
import gzip
import json
import math
import struct
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/data/marblefadegolem/structure/rodovia_arena.nbt"
# The kinds of block the tower is made of, which the mod keeps from being broken in it
TAG = OUT.parents[1] / "tags/block/tower_blocks.json"
DATA_VERSION = 3955  # Minecraft 1.21.1

CX, CZ = 40, 40
SIZE = (81, 102, 81)
ARENA = 56  # the arena floor

# Rings out from the middle
FIGHT = 22  # the open floor
INNER = 27.5  # inside of the wall
OUTER = 29.5  # outside of the wall
STAIR_IN, STAIR_OUT = 22.5, 27.5
BAY = 22.5  # degrees from one pier to the next
TOP_WALL = ARENA + 22

AIR = "air"
DARK, DARK_BRICKS, CARVED = "polished_blackstone", "polished_blackstone_bricks", "chiseled_polished_blackstone"
OPPOSITE = {"east": "west", "west": "east", "north": "south", "south": "north"}
blocks = {}


def put(x, y, z, name, **properties):
    if 0 <= x < SIZE[0] and 0 <= y < SIZE[1] and 0 <= z < SIZE[2]:
        blocks[x, y, z] = (name, tuple(sorted(properties.items())))


def fill(x0, x1, y0, y1, z0, z1, name, **properties):
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                put(x, y, z, name, **properties)


def around(radius, inside=-1.0, cx=CX, cz=CZ):
    """Every column in a ring: x, z, distance and bearing in degrees, 0 to the south, turning east."""
    reach = int(radius) + 1
    for x in range(cx - reach, cx + reach + 1):
        for z in range(cz - reach, cz + reach + 1):
            distance = math.hypot(x - cx, z - cz)
            if inside < distance <= radius:
                yield x, z, distance, math.degrees(math.atan2(x - cx, z - cz)) % 360


def off(bearing, every, distance):
    """How far, in blocks along the ring, a bearing is from the nearest multiple of every."""
    return abs((bearing + every / 2) % every - every / 2) * math.pi / 180 * distance


def inward(x, z):
    """The way a stair faces so that its solid back is toward the middle of the tower."""
    dx, dz = CX - x, CZ - z
    if abs(dx) > abs(dz):
        return "east" if dx > 0 else "west"
    return "south" if dz > 0 else "north"


def stone(x, y, z):
    """White masonry, mottled so that no stretch of wall is one flat colour."""
    roll = (x * 73 + y * 179 + z * 283 + x * y * 7 + y * z * 13) % 100
    if roll < 62:
        return "quartz_bricks"
    return "calcite" if roll < 76 else "polished_diorite" if roll < 86 else "quartz_block"


def sunburst(y):
    """The floor of a hall: a sun of gold rays and rings."""
    for x, z, d, a in around(OUTER):
        name = "smooth_quartz"
        ray = 1.7 * (1 - (d - 7) / 8)
        if d <= 3.5:
            name = "ochre_froglight" if d <= 1.5 else "raw_gold_block" if d <= 2.5 else "gilded_blackstone"
        elif round(d) in (7, 15, 21):
            name = "gold_block"
        elif round(d) == 22:
            name = DARK
        elif off(a, 45, d) < 0.6 and d < 15:
            name = "gold_block"
        elif 7 < d < 15 and off(a + 22.5, 45, d) < ray:
            name = DARK if off(a + 22.5, 45, d) < ray - 0.8 else "gold_block"
        elif round(d) in (6, 8, 14):
            name = "chiseled_quartz_block"
        elif 16 < d < 21:
            name = "quartz_bricks" if int(a / 7.5) % 2 else "calcite"
        elif 8 < d < 14 and (x + z) % 2:
            name = "polished_diorite"
        if round(d) == 18 and off(a, 45, d) < 0.6:
            name = "pearlescent_froglight"
        elif round(d) in (17, 19) and off(a, 45, d) < 1.2 or round(d) == 18 and off(a, 45, d) < 1.7:
            name = "gold_block"
        put(x, y, z, name)


def ground():
    """The foundation, the hall floor inside, and a stepped black plinth round the foot."""
    for x, z, _, _ in around(34.5):
        put(x, 0, z, DARK_BRICKS)
    sunburst(1)
    for x, z, d, a in around(34.5, OUTER):
        if abs(x - CX) <= 6 and z > CZ:  # the way to the door
            side = abs(x - CX)
            put(x, 1, z, "gold_block" if side == 3 else DARK if side >= 5 else "smooth_quartz")
            continue
        height = 4 if d <= 31.5 else 3 if d <= 32.5 else 2 if d <= 33.5 else 1
        for y in range(1, height):
            put(x, y, z, DARK_BRICKS)
        put(x, height, z, "polished_blackstone_brick_stairs", facing=inward(x, z), half="bottom")


def window(x, y, z, aside, low, high, half, d):
    """One cell of a tall pointed window: its glass, tracery and frames. False where the wall is solid."""
    crown = high - (aside / half) ** 2 * 5
    if not (low <= y <= crown + 1.3 and aside <= half + 1.0):
        return False
    if y > crown or aside > half:
        if d > INNER + 0.9:
            put(x, y, z, "gold_block" if y > crown and aside < 0.7 else CARVED if (y - low) % 4 == 0 else DARK_BRICKS)
        else:
            put(x, y, z, "chiseled_quartz_block")
    elif d > OUTER - 1.1:
        blocks.pop((x, y, z), None)  # the glass sits back in the wall
    elif aside < 0.55:
        put(x, y, z, "quartz_pillar", axis="y")
    elif (y - low) % 5 == 0:
        put(x, y, z, "diorite_wall")
    else:
        rose = math.hypot(aside, y - (high - 6))
        colour = "orange" if rose < 1.3 else "yellow" if rose < 2.6 or aside < 1.4 else "white"
        put(x, y, z, f"{colour}_stained_glass")
    return True


def shaft():
    """The tower's wall: sixteen bays of tall windows between buttresses, banded in black and gold."""
    storeys = ((3, 14), (18, 28), (32, 42), (46, 52))
    belts = (16, 30, 44)
    for x, z, d, a in around(OUTER, INNER):
        pier = off(a, BAY, d) < 1.3
        aside = off(a + BAY / 2, BAY, d)
        for y in range(2, ARENA - 1):
            if pier:
                put(x, y, z, "quartz_pillar", axis="y")
            elif not any(window(x, y, z, aside, low, high, 2.6, d) for low, high in storeys):
                put(x, y, z, stone(x, y, z))
        for belt in belts:
            put(x, belt - 1, z, DARK)
            put(x, belt, z, "gold_block")
            put(x, belt + 1, z, CARVED)

    # Buttresses, three stages stepping back, each capped and lit
    for x, z, d, a in around(34.0, OUTER):
        aside = off(a, BAY, d)
        if aside >= 1.3 or (abs(x - CX) <= 7 and z > CZ):
            continue
        for low, high, reach in ((2, 16, 33.5), (17, 30, 32.0), (31, 44, 31.0)):
            if d > reach:
                continue
            for y in range(low, high + 1):
                if y <= low + 1:
                    put(x, y, z, DARK_BRICKS)
                elif y == high - 2:
                    put(x, y, z, "gold_block")
                elif aside < 0.6:
                    put(x, y, z, "quartz_pillar", axis="y")
                else:
                    put(x, y, z, stone(x, y, z))
            if d > reach - 1.2:
                put(x, high + 1, z, "quartz_stairs", facing=inward(x, z), half="bottom")
                if aside < 0.6:
                    put(x, high + 2, z, "diorite_wall")
                    put(x, high + 3, z, "lantern", hanging="false")

    # Cornices under each belt, and a gallery with a railing round the middle
    for belt in belts:
        for x, z, d, a in around(30.6, OUTER):
            if (x, belt, z) in blocks or (abs(x - CX) <= 6 and z > CZ and belt < 20):
                continue
            put(x, belt - 1, z, "polished_blackstone_brick_stairs", facing=inward(x, z), half="top")
            put(x, belt, z, "quartz_stairs", facing=inward(x, z), half="top")
    for x, z, d, a in around(31.8, OUTER):
        if (x, 30, z) not in blocks or blocks[x, 30, z][0] == "quartz_stairs":
            put(x, 30, z, "smooth_quartz_slab", type="top")
            if d > 30.8:
                put(x, 31, z, "diorite_wall")
                if off(a, BAY / 2, d) < 0.6:
                    put(x, 32, z, "end_rod", facing="up")


def entrance():
    """A great door in the south, framed in black and gold, between two angels."""
    for x in range(CX - 7, CX + 8):
        side = abs(x - CX)
        crown = 16 - (side / 4.5) ** 2 * 5
        for z in range(CZ + 22, CZ + 35):
            d = math.hypot(x - CX, z - CZ)
            if not INNER - 0.5 < d <= 31.5:
                continue
            for y in range(2, 21):
                if side <= 4 and y <= crown:
                    blocks.pop((x, y, z), None)
                elif d > INNER and (d <= OUTER + 1 or side >= 6):
                    if side >= 6:
                        if y < 18:
                            put(x, y, z, "quartz_pillar", axis="y")
                        else:
                            put(x, y, z, "gold_block")
                    elif y <= crown + 1.2:
                        put(x, y, z, "gold_block")
                    elif y <= crown + 2.5:
                        put(x, y, z, DARK_BRICKS)
                    else:
                        put(x, y, z, CARVED if y > 17 else stone(x, y, z))
            if side >= 6 and OUTER < d <= OUTER + 1:
                put(x, 21, z, "glowstone")
                put(x, 22, z, "gold_block")
                put(x, 23, z, "end_rod", facing="up")
    for x in (CX - 9, CX + 9):
        angel(x, 2, CZ + 33, (1, 0))


def angel(x, y, z, across):
    """A hooded angel on a black plinth, wings spread along the given axis."""
    ax, az = across
    for dy in range(4):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                put(x + dx, y + dy, z + dz, "gold_block" if dy == 3 else CARVED if dy == 1 else DARK_BRICKS)
    for dy in (4, 5, 6):
        put(x, y + dy, z, "quartz_pillar", axis="y")
    put(x, y + 7, z, "chiseled_quartz_block")
    put(x, y + 8, z, "chiseled_quartz_block")
    put(x, y + 9, z, DARK)
    put(x, y + 11, z, "gold_block")
    for out, low, high in ((1, 6, 9), (2, 7, 11), (3, 9, 12), (4, 11, 12)):
        for side in (-1, 1):
            for dy in range(low, high + 1):
                name = "gold_block" if dy == high else "white_concrete" if out % 2 else "smooth_quartz"
                put(x + side * out * ax, y + dy, z + side * out * az, name)
    # Toward the middle of the tower is in front of the statue
    fx, fz = az, ax
    if fx * (CX - x) + fz * (CZ - z) < 0:
        fx, fz = -fx, -fz
    toward = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}
    for out, low, high in ((1, 4, 7), (2, 5, 9), (3, 7, 10), (4, 9, 10), (5, 12, 13)):
        for side in (-1, 1):
            px, pz = x + side * out * ax - fx, z + side * out * az - fz
            for dy in range(low, high + 1):
                put(px, y + dy, pz, "gold_block" if dy == high else DARK if dy == low else "quartz_bricks")
    for side in (-1, 1):  # the shoulders and the arms coming forward to the hilt
        inner = toward[-side * ax, -side * az]
        put(x + side * ax, y + 8, z + side * az, "quartz_stairs", facing=inner, half="bottom")
        put(x + side * ax + fx, y + 7, z + side * az + fz, "quartz_stairs", facing=inner, half="top")
    put(x + fx, y + 7, z + fz, "gold_block")
    put(x + fx, y + 8, z + fz, "end_rod", facing="up")
    for dy in (4, 5, 6):
        put(x + fx, y + dy, z + fz, "diorite_wall")
    put(x - fx, y + 9, z - fz, DARK)
    put(x, y + 10, z, "quartz_slab", type="bottom")
    for side in (-1, 0, 1):
        put(x + side * ax - fx, y + 11 + (side == 0), z + side * az - fz, "gold_block")


def relief():
    """What stands proud of the walls: columns and their capitals, mouldings over the arches, balconies and spires."""
    arches = ((ARENA + 2, ARENA + 9), (ARENA + 12, ARENA + 17))
    # Outside the colosseum: a column on every pier, a cornice under each storey, a balcony along the upper one
    for x, z, d, a in around(31.4, OUTER):
        if off(a, BAY, d) < 0.75 and d <= 30.8:
            for y in range(ARENA + 1, TOP_WALL):
                if y in (ARENA + 1, ARENA + 11, ARENA + 19):
                    put(x, y, z, CARVED)
                elif y in (ARENA + 9, ARENA + 17, TOP_WALL - 1):
                    put(x, y, z, "quartz_stairs", facing=inward(x, z), half="top")
                elif y in (ARENA + 10, ARENA + 18):
                    put(x, y, z, "gold_block")
                else:
                    put(x, y, z, "quartz_pillar", axis="y")
            put(x, TOP_WALL, z, "polished_blackstone_brick_stairs", facing=inward(x, z), half="top")
            continue
        aside = off(a + BAY / 2, BAY, d)
        if d <= 30.6:
            for y in (ARENA + 9, ARENA + 19, TOP_WALL - 1):
                put(x, y, z, "polished_blackstone_brick_stairs" if y > ARENA + 9 else "quartz_stairs",
                    facing=inward(x, z), half="top")
        if aside < 3.0:
            put(x, ARENA + 11, z, "smooth_quartz_slab", type="top")
            if d > 30.4:
                put(x, ARENA + 12, z, "diorite_wall")
                if aside < 0.6:
                    put(x, ARENA + 10, z, "gold_block")
                    put(x, ARENA + 9, z, "lantern", hanging="true")
    # Inside, facing the fight: columns above the seats and a moulded hood over every arch
    for x, z, d, a in around(INNER, INNER - 1.2):
        out = OPPOSITE[inward(x, z)]
        aside = off(a + BAY / 2, BAY, d)
        if off(a, BAY, d) < 0.75:
            for y in range(ARENA + 9, TOP_WALL):
                if y in (ARENA + 9, ARENA + 19, TOP_WALL - 1):
                    put(x, y, z, "quartz_stairs", facing=out, half="top")
                elif y in (ARENA + 10, ARENA + 18):
                    put(x, y, z, "gold_block")
                else:
                    put(x, y, z, "quartz_pillar", axis="y")
            continue
        for low, high in arches:
            if aside <= 4.0:
                y = int(high - (aside / 3.3) ** 2 * 3) + 1
                if y > ARENA + 8:
                    if aside < 0.7:
                        put(x, y, z, "gold_block")
                    else:
                        put(x, y, z, "quartz_stairs", facing=out, half="top")
    # A spire on each buttress, above its last step
    for index in range(1, 16):
        angle = math.radians(index * BAY)
        x, z = CX + round(math.sin(angle) * 30.4), CZ + round(math.cos(angle) * 30.4)
        for y in range(45, 49):
            put(x, y, z, "quartz_pillar", axis="y")
        for dx, dz, facing in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
            put(x + dx, 45, z + dz, "quartz_stairs", facing=facing, half="bottom")
        put(x, 49, z, "gold_block")
        put(x, 50, z, "end_rod", facing="up")


def core():
    """A column of light up the middle, ribs vaulting out from it under the arena, chandeliers hanging from them."""
    for x, z, d, a in around(3.5):
        for y in range(2, ARENA - 1):
            if y % 14 in (0, 1):
                put(x, y, z, "gold_block" if y % 14 == 0 else CARVED)
            elif d > 2.7:
                if off(a, 45, d) <= 0.7:
                    put(x, y, z, "quartz_pillar", axis="y")
            else:
                put(x, y, z, "ochre_froglight" if d <= 1.5 else "yellow_stained_glass")
    for x, z, d, a in around(STAIR_IN, 3.5):
        if off(a, 45, d) >= 0.8:
            continue
        drop = round(((d - 3.5) / 19) ** 2 * 9)  # the ribs curve down to meet the wall
        put(x, ARENA - 3 - drop, z, "quartz_bricks")
        put(x, ARENA - 4 - drop, z, "gold_block" if round(d) % 4 == 0 else DARK)
        if round(d) == 13:
            for y in range(ARENA - 10 - drop, ARENA - 4 - drop):
                put(x, y, z, "chain", axis="y")
            put(x, ARENA - 11 - drop, z, "gold_block")
            put(x, ARENA - 12 - drop, z, "lantern", hanging="true")


def arrival(bearing, d):
    """Where the stair comes up into the arena: no seats, and open floor over the last steps."""
    return d > STAIR_IN - 0.5 and (bearing > 265 or bearing < 16)


def stair():
    """Three turns inside the wall, half a block at a time, from the door to the arena."""
    steps = (ARENA - 1) * 2
    turn = 1080 / steps
    for x, z, d, a in around(STAIR_OUT, STAIR_IN):
        for lap in range(3):
            step = int((a + 360 * lap) / turn)
            half = 4 + step  # height of the tread in half blocks
            y = (half - 1) // 2
            for head in range(y + 1, y + 5):
                blocks.pop((x, head, z), None)
            put(x, y, z, "smooth_quartz_slab", type="top" if half % 2 == 0 else "bottom")
            if y - 1 > 1:
                put(x, y - 1, z, "quartz_bricks" if d > STAIR_IN + 1 else DARK)
            if d <= STAIR_IN + 1 and 8 <= step < steps - 2:
                put(x, y, z, DARK_BRICKS)
                put(x, y + 1, z, "polished_blackstone_brick_wall")
                if step % 8 == 0:
                    put(x, y + 1, z, "gold_block")
                    put(x, y + 2, z, "lantern", hanging="false")
            elif d > STAIR_OUT - 1.2 and step % 5 == 0:
                put(x, y + 3, z, "ochre_froglight")


def capital():
    """Where the tower flares out to carry the arena: corbels in black, gold and white."""
    for level, reach in enumerate((30.5, 31.5, 32.5, 33.5)):
        y = ARENA - 4 + level
        for x, z, d, a in around(reach, OUTER - 0.2):
            if d > reach - 1.2:
                put(x, y, z, "quartz_stairs" if level % 2 else "polished_blackstone_brick_stairs",
                    facing=inward(x, z), half="top")
            else:
                put(x, y, z, "gold_block" if level == 1 else DARK_BRICKS if level == 0 else stone(x, y, z))
            if level == 0 and off(a, BAY / 4, d) < 0.8 and d > reach - 1.2:
                put(x, y - 1, z, "gold_block")
                put(x, y - 2, z, "lantern", hanging="true")
    for x, z, d, a in around(34.0, OUTER):
        put(x, ARENA, z, "gold_block" if d > 33 else DARK if d > 32 else "smooth_quartz")
        if d > 33:
            put(x, ARENA + 1, z, "diorite_wall")
            if off(a, BAY / 2, d) < 0.7:
                put(x, ARENA + 1, z, CARVED)
                put(x, ARENA + 2, z, "end_rod", facing="up")


def floor():
    for x, z, _, _ in around(OUTER):
        put(x, ARENA - 1, z, "quartz_bricks")
    sunburst(ARENA)


def seats():
    """Steps of seating climbing from the open floor to the wall."""
    for x, z, d, a in around(INNER, FIGHT + 0.5):
        if arrival(a, d):
            continue
        row = int(d - FIGHT - 0.5)
        top = ARENA + 3 + row
        for y in range(ARENA + 1, top):
            put(x, y, z, DARK_BRICKS if y == ARENA + 1 else CARVED if y == ARENA + 2 and row == 0 else stone(x, y, z))
        put(x, top, z, "smooth_quartz_stairs", facing=OPPOSITE[inward(x, z)], half="bottom")
        if row == 0:
            put(x, ARENA + 3, z, "gold_block")
            if off(a, BAY / 2, d) < 0.7:
                put(x, ARENA + 2, z, "ochre_froglight")
                put(x, ARENA + 4, z, "end_rod", facing="up")
    # A rail round the opening where the stair arrives
    for x, z, d, a in around(STAIR_IN, FIGHT - 0.5):
        if 270 < a < 352:
            put(x, ARENA + 1, z, "polished_blackstone_brick_wall")


def colosseum():
    """Round the arena: two storeys of open arches and one of glass, piers crowned with gold and angels."""
    storeys = ((ARENA + 2, ARENA + 9), (ARENA + 12, ARENA + 17))
    for x, z, d, a in around(OUTER, INNER):
        pier = off(a, BAY, d) < 1.3
        aside = off(a + BAY / 2, BAY, d)
        for y in range(ARENA + 1, TOP_WALL):
            if pier:
                put(x, y, z, "quartz_pillar", axis="y")
                continue
            opened, rim = None, False
            for low, high in storeys:
                crown = high - (aside / 3.3) ** 2 * 3
                if low <= y <= crown and aside <= 3.3:
                    opened = low
                rim |= low <= y <= crown + 1.3 and aside <= 4.2
            if opened is not None:
                if y == opened and d > OUTER - 1.1:
                    put(x, y, z, "diorite_wall")  # a sill to lean on
                continue
            put(x, y, z, "chiseled_quartz_block" if rim else stone(x, y, z))
        for y in (ARENA + 10, ARENA + 18):
            put(x, y, z, "gold_block")
            put(x, y + 1, z, CARVED if y == ARENA + 18 else "quartz_bricks")
        put(x, TOP_WALL, z, DARK)
        if pier:
            put(x, TOP_WALL + 1, z, "gold_block")
            put(x, TOP_WALL + 2, z, "quartz_pillar", axis="y")
            continue
        for y in range(ARENA + 20, TOP_WALL - 1):
            if aside < 2.6:
                put(x, y, z, "yellow_stained_glass" if aside < 1.0 else "white_stained_glass")
        put(x, TOP_WALL + 1, z, "polished_blackstone_brick_stairs", facing=inward(x, z), half="bottom")
        if aside < 0.8:
            put(x, TOP_WALL + 1, z, DARK_BRICKS)
            put(x, TOP_WALL + 2, z, "gold_block")
            put(x, TOP_WALL + 3, z, "end_rod", facing="up")
            for crown_y in (ARENA + 8, ARENA + 16):
                put(x, crown_y, z, "chain", axis="y")
                put(x, crown_y - 1, z, "lantern", hanging="true")
    for index in range(16):
        angle = math.radians(index * BAY)
        x, z = CX + round(math.sin(angle) * 28.5), CZ + round(math.cos(angle) * 28.5)
        if index % 2:
            fill(x, x, TOP_WALL + 3, TOP_WALL + 5, z, z, "quartz_pillar", axis="y")
            put(x, TOP_WALL + 6, z, "glowstone")
            put(x, TOP_WALL + 7, z, "gold_block")
            put(x, TOP_WALL + 8, z, "end_rod", facing="up")
        else:
            angel(x, TOP_WALL - 1, z, (1, 0) if abs(math.cos(angle)) > abs(math.sin(angle)) else (0, 1))


def halo():
    """Broken rings of light floating round the tower."""
    for height, radius in ((23, 38.0), (ARENA - 12, 39.0)):
        for x, z, d, a in around(radius, radius - 1.6):
            if off(a + 22.5, 90, d) > 4:
                put(x, height, z, "gold_block" if d > radius - 0.8 else "ochre_froglight")
                if off(a, 15, d) < 0.6:
                    put(x, height - 1, z, "chain", axis="y")
                    put(x, height - 2, z, "lantern", hanging="true")


def puff(cx, cy, cz, rx, ry, rz):
    """One billow of cloud: snow at its heart, thinning to glass at the edge. It fills only empty air."""
    for x in range(int(cx - rx), int(cx + rx) + 2):
        for y in range(int(cy - ry), int(cy + ry) + 2):
            for z in range(int(cz - rz), int(cz + rz) + 2):
                d = math.hypot((x - cx) / rx, (y - cy) / ry, (z - cz) / rz)
                door = abs(x - CX) <= 7 and z > CZ and y < 24  # the way in stays open
                if d <= 1.0 and not door and math.hypot(x - CX, z - CZ) > OUTER + 0.5 and (x, y, z) not in blocks:
                    put(x, y, z, "snow_block" if d < 0.72 else "white_stained_glass")


def clouds():
    """A bank of cloud the tower rises out of, and wisps drifting higher up it."""
    for index in range(30):  # round the foot, uneven on purpose
        angle = math.radians(index * 12 + (index * 7) % 5)
        reach = 34.5 + (index * 5) % 4
        size = 3.0 + (index * 3) % 4 * 0.7
        x, z = CX + math.sin(angle) * reach, CZ + math.cos(angle) * reach
        puff(x, 2 + (index * 11) % 3, z, size, size * 0.6, size)
        puff(x + 2, 3 + (index * 11) % 3, z - 1, size * 0.6, size * 0.5, size * 0.6)
    for bearing, height in ((35, 22), (160, 26), (285, 20), (100, 37), (230, 40), (330, 35), (65, 52), (200, 50),
                            (300, 66), (130, 70)):
        angle = math.radians(bearing)
        x, z = CX + math.sin(angle) * 36.0, CZ + math.cos(angle) * 36.0
        puff(x, height, z, 4.6, 1.7, 4.6)
        puff(x + 3 * math.cos(angle), height + 1, z - 3 * math.sin(angle), 3.0, 1.6, 3.0)


def crystals():
    """Shards of light that hang in the air round the tower."""
    for bearing, height, reach in ((22, 31, 38), (112, 47, 38), (202, 29, 38), (292, 49, 38), (68, 69, 36),
                                   (158, 82, 34), (248, 67, 36), (338, 80, 34)):
        angle = math.radians(bearing)
        x, z = CX + round(math.sin(angle) * reach), CZ + round(math.cos(angle) * reach)
        for dy in range(-4, 5):
            wide = 2 - abs(dy) // 2
            for dx in range(-wide, wide + 1):
                for dz in range(-wide, wide + 1):
                    if abs(dx) + abs(dz) <= wide:
                        core = dx == 0 and dz == 0 and abs(dy) <= 2
                        put(x + dx, height + dy, z + dz, "sea_lantern" if core else "white_stained_glass")
        put(x, height + 5, z, "gold_block")
        put(x, height + 6, z, "end_rod", facing="up")
        put(x, height - 5, z, "gold_block")
        put(x, height - 6, z, "end_rod", facing="down")


def crown_of_light():
    """A vast halo floating level over the arena, a smaller one inside it, and rays between heaven and it."""
    y = ARENA + 36
    for x, z, d, a in around(20.0):
        if 13.0 < d <= 15.5:
            put(x, y, z, "gold_block" if d > 14.7 or d <= 13.8 else "pearlescent_froglight")
        elif 15.5 < d <= (20.0 if round(a / 22.5) % 2 == 0 else 17.5) and off(a, 22.5, d) < 0.6:
            put(x, y, z, "gold_block")
        elif 5.5 < d <= 7.5:
            put(x, y + 4, z, "sea_lantern" if d <= 6.6 else "gold_block")
        if 13.8 < d <= 14.7 and off(a, 11.25, d) < 0.55:
            put(x, y + 1, z, "end_rod", facing="up")
            if off(a, 22.5, d) < 0.6:
                for drop in (1, 2, 3):
                    put(x, y - drop, z, "end_rod", facing="down")


def candles():
    """Flames all round the fight, on the rim of the seats and along the balconies."""
    for x, z, d, a in around(FIGHT + 1.6, FIGHT + 0.5):
        if (x, ARENA + 3, z) in blocks and (x, ARENA + 4, z) not in blocks and (x + z) % 2 == 0:
            put(x, ARENA + 4, z, "white_candle", candles=str(2 + (x * 3 + z) % 3), lit="true", waterlogged="false")


def inlays():
    """Sixteen feathers laid into the arena floor, pointing out from the sun at its middle."""
    for x, z, d, a in around(20.9, 15.6):
        along = (d - 15.6) / 5.3
        aside = off(a + 11.25, 22.5, d)
        width = 1.7 * math.sin(math.pi * (0.1 + 0.85 * along))
        if aside <= width and blocks[x, ARENA, z][0] != "pearlescent_froglight":
            name = "gold_block" if aside < 0.45 else "white_concrete" if aside < width - 0.6 else DARK
            put(x, ARENA, z, name)


def ornaments():
    """The fine work round the fight: banded seats and aisles, a carved front and winged pillars."""
    for x, z, d, a in around(INNER, FIGHT + 0.5):
        row = int(d - FIGHT - 0.5)
        aisle = off(a, 45, d)
        for y in range(ARENA + 3, ARENA + 10):
            name, properties = blocks.get((x, y, z), (AIR, ()))
            if name != "smooth_quartz_stairs":
                continue
            if aisle < 1.0:
                put(x, y, z, "polished_blackstone_stairs", **dict(properties))
            elif aisle < 1.9:
                put(x, y, z, "gold_block")
                if row == 4:
                    put(x, y + 1, z, "lantern", hanging="false")
            elif row % 2:
                put(x, y, z, "polished_diorite_stairs", **dict(properties))
        # Carved panels in the wall that fronts the seats
        if row == 0 and not arrival(a, d) and off(a + 5.625, 11.25, d) < 0.6:
            put(x, ARENA + 1, z, "chiseled_quartz_block")
            put(x, ARENA + 2, z, "gold_block")
    # Slender pillars on the rim, each bearing a small angel
    for index in range(8):
        bearing = 22.5 + index * 45
        angle = math.radians(bearing)
        x, z = CX + round(math.sin(angle) * 23), CZ + round(math.cos(angle) * 23)
        if arrival(bearing, 23):
            continue
        for y in range(ARENA + 4, ARENA + 8):
            put(x, y, z, "quartz_pillar", axis="y")
        for dx, dz, facing in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
            put(x + dx, ARENA + 7, z + dz, "quartz_stairs", facing=facing, half="top")
        put(x, ARENA + 8, z, "gold_block")
        put(x, ARENA + 9, z, "quartz_pillar", axis="y")
        put(x, ARENA + 10, z, "chiseled_quartz_block")
        put(x, ARENA + 12, z, "end_rod", facing="up")
        ax, az = (1, 0) if abs(math.cos(angle)) > abs(math.sin(angle)) else (0, 1)
        for side in (-1, 1):
            inner = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}[-side * ax, -side * az]
            put(x + side * ax, ARENA + 9, z + side * az, "quartz_stairs", facing=inner, half="top")
            put(x + side * ax, ARENA + 10, z + side * az, "gold_block")
            put(x + side * 2 * ax, ARENA + 10, z + side * 2 * az, "raw_gold_block")
            put(x + side * 2 * ax, ARENA + 11, z + side * 2 * az, "gold_block")


def hall_columns():
    """Seven columns round the hall at the foot, up to the ribs; the eighth place is left clear before the door."""
    for index in range(1, 8):
        angle = math.radians(index * 45)
        x, z = CX + round(math.sin(angle) * 18), CZ + round(math.cos(angle) * 18)
        top = ARENA - 4 - round(((18 - 3.5) / 19) ** 2 * 9)
        for y in range(2, top):
            put(x, y, z, "gold_block" if y % 12 == 0 else "quartz_pillar", **({} if y % 12 == 0 else {"axis": "y"}))
        for dx, dz, facing in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
            put(x + dx, 2, z + dz, "polished_blackstone_brick_stairs", facing=facing, half="bottom")
            put(x + dx, top - 1, z + dz, "quartz_stairs", facing=facing, half="top")
            put(x + dx, 14, z + dz, "quartz_stairs", facing=facing, half="top")
            put(x + dx, 15, z + dz, "lantern", hanging="false")


def clear():
    """Air wherever the tower is open, so that hills and trees do not stand inside it."""
    for radius, low, high in ((INNER, 2, ARENA - 2), (OUTER, ARENA + 1, ARENA + 30)):
        for x, z, _, _ in around(radius):
            for y in range(low, high + 1):
                blocks.setdefault((x, y, z), (AIR, ()))


def join_walls():
    """A structure in the world is not told to connect its walls, so each one says here what it joins."""
    open_shapes = ("_stairs", "_slab", "_wall", "_candle", "end_rod", "chain", "lantern", AIR)
    sides = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
    for (x, y, z), (name, _) in list(blocks.items()):
        if not name.endswith("_wall"):
            continue
        joined = {}
        for side, (dx, dz) in sides.items():
            beside = blocks.get((x + dx, y, z + dz), (AIR,))[0]
            joined[side] = beside.endswith("_wall") or beside == "sea_lantern" or not beside.endswith(open_shapes)
        straight = [side for side in sides if joined[side]] in (["north", "south"], ["west", "east"])
        put(x, y, z, name, up="false" if straight else "true", waterlogged="false",
            **{side: "low" if on else "none" for side, on in joined.items()})


def build():
    blocks.clear()
    ground()
    shaft()
    entrance()
    core()
    capital()
    floor()
    seats()
    colosseum()
    relief()
    stair()
    inlays()
    ornaments()
    hall_columns()
    halo()
    crown_of_light()
    crystals()
    candles()
    clouds()
    clear()
    join_walls()
    return blocks


def nbt(value):
    """A value as its tag number and its bytes."""
    if isinstance(value, float):
        return 6, struct.pack(">d", value)
    if isinstance(value, int):
        return 3, struct.pack(">i", value)
    if isinstance(value, str):
        data = value.encode("utf-8")
        return 8, struct.pack(">H", len(data)) + data
    if isinstance(value, list):
        items = [nbt(v) for v in value]
        kind = items[0][0] if items else 0
        return 9, struct.pack(">bi", kind, len(items)) + b"".join(data for _, data in items)
    out = b""
    for key, item in value.items():
        kind, data = nbt(item)
        name = key.encode("utf-8")
        out += struct.pack(">bH", kind, len(name)) + name + data
    return 10, out + b"\0"


def main():
    build()
    states = sorted(set(blocks.values()))
    index = {state: i for i, state in enumerate(states)}
    palette = []
    for name, properties in states:
        entry = {"Name": f"minecraft:{name}"}
        if properties:
            entry["Properties"] = dict(properties)
        palette.append(entry)
    # Rodovia herself, waiting over the middle of the arena floor
    waiting = {"pos": [CX + 0.5, ARENA + 2.2, CZ + 0.5], "blockPos": [CX, ARENA + 2, CZ],
               "nbt": {"id": "marblefadegolem:seraph"}}
    root = {"DataVersion": DATA_VERSION, "size": list(SIZE), "palette": palette, "entities": [waiting],
            "blocks": [{"pos": list(pos), "state": index[state]} for pos, state in sorted(blocks.items())]}
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(gzip.compress(b"\x0a\0\0" + nbt(root)[1], mtime=0))
    TAG.parent.mkdir(parents=True, exist_ok=True)
    kinds = [f"minecraft:{name}" for name in sorted({n for n, _ in states} - {AIR})]
    TAG.write_text(json.dumps({"values": kinds}, indent=2) + "\n", encoding="utf-8")
    solid = sum(1 for name, _ in blocks.values() if name != AIR)
    print(f"wrote {OUT.name}: {SIZE[0]}x{SIZE[1]}x{SIZE[2]}, {solid} blocks of {len({n for n, _ in states}) - 1} kinds")


if __name__ == "__main__":
    main()
