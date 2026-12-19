"""Builds the summit of the Split Caldera, the twins' arena: ice to the west, fire to the east and a cracked seam
between, with Glacier and Ember each waiting on their own side. The mountain it
stands on, the road up and the dragon about it are raised in game by MountainPiece and DragonPiece.

Run from the project folder:
    python tools/glacier/make_arena.py

Writes the tiles the mod lays on the summit. North is -z: the way in is from the south.
"""
import math
import sys
from pathlib import Path

sys.path.append(str(Path(__file__).resolve().parents[1] / "shared"))
from structure import join_walls, write_structure, write_tag

DATA = Path(__file__).resolve().parents[2] / "src/main/resources/data/marblefadegolem"
OUT = DATA / "structure/split_caldera"
TAG = DATA / "tags/block/caldera_blocks.json"

# Keep these in step with CalderaStructure and MountainPiece
CX = CZ = 70
SIZE = (141, 80, 141)
TILE = 47
FLOOR = 3
FIGHT = 48.0
OUTER = 70.0
POST = 23  # how far either side of the middle the twins wait
blocks = {}


def put(x, y, z, name, **p):
    if 0 <= x < SIZE[0] and 0 <= y < SIZE[1] and 0 <= z < SIZE[2]:
        blocks[x, y, z] = (name, tuple(sorted(p.items())))


def rnd(x, z, salt=0):
    n = (x * 374761393 + z * 668265263 + salt * 2246822519) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return (n ^ (n >> 16)) / 0xffffffff


def noise(x, z, size, salt):
    gx, gz = math.floor(x / size), math.floor(z / size)
    fx, fz = x / size - gx, z / size - gz
    fx, fz = fx * fx * (3 - 2 * fx), fz * fz * (3 - 2 * fz)
    a = rnd(gx, gz, salt) + (rnd(gx + 1, gz, salt) - rnd(gx, gz, salt)) * fx
    b = rnd(gx, gz + 1, salt) + (rnd(gx + 1, gz + 1, salt) - rnd(gx, gz + 1, salt)) * fx
    return a + (b - a) * fz


def axis_of(name):
    return {"axis": "y"} if name in ("basalt", "polished_basalt", "quartz_pillar") else {}


def block(x, y, z, name):
    put(x, y, z, name, **axis_of(name))


def box(x0, x1, y0, y1, z0, z1, name):
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                block(x, y, z, name)


def ball(cx, cy, cz, rx, ry, rz, name):
    for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
        for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
            for z in range(int(cz - rz) - 1, int(cz + rz) + 2):
                if math.hypot((x - cx) / rx, (y - cy) / ry, (z - cz) / rz) <= 1.0:
                    block(x, y, z, name)


def limb(start, end, r0, r1, name):
    """A thick tapering stroke from one point to another."""
    steps = int(math.dist(start, end) * 2) + 1
    for i in range(steps + 1):
        t = i / steps
        r = r0 + (r1 - r0) * t
        ball(*(start[k] + (end[k] - start[k]) * t for k in range(3)), r, r, r, name)


def stair(x, y, z, name, facing, half="bottom"):
    put(x, y, z, name, facing=facing, half=half, shape="straight", waterlogged="false")


def hang(x, y, z, length, lamp):
    """A lantern on a chain below the block at y."""
    for i in range(1, length + 1):
        put(x, y - i, z, "chain", axis="y", waterlogged="false")
    put(x, y - length - 1, z, lamp, hanging="true", waterlogged="false")


def polar(degrees, d):
    """A column at a bearing from the middle: 0 is east, 90 south."""
    a = math.radians(degrees)
    return round(CX + math.cos(a) * d), round(CZ + math.sin(a) * d)


def gate(x, z):
    return z > CZ and abs(x - CX) <= 5


def height(x, z):
    """How high the ground stands in this column."""
    d = math.hypot(x - CX, z - CZ)
    if d <= FIGHT or gate(x, z):
        return FLOOR
    peak = 11 + 15 * noise(x, z, 8, 1) + 6 * noise(x, z, 3, 2)
    rise = (d - FIGHT) * 1.9
    fall = max(0.0, (OUTER - d) * 2.4)
    h = min(rise, peak, fall)
    if z > CZ:
        h = min(h, max(0.0, (abs(x - CX) - 13) * 1.4))
    return FLOOR + max(0, int(h // 3 * 3 if d < 46 else h))  # terraces on the inner face


def ground():
    for x in range(SIZE[0]):
        for z in range(SIZE[2]):
            d = math.hypot(x - CX, z - CZ)
            if d > OUTER:
                continue
            h = height(x, z)
            ice = x < CX
            for y in range(h + 1):
                r = rnd(x * 7 + y, z * 3 - y, 5)
                band = (y + int(noise(x, z, 9, 12) * 4)) % 7 == 0
                if ice:
                    name = "blue_ice" if band or noise(x + y, z - y, 3, 8) > 0.68 else "packed_ice"
                    if y == h and h > FLOOR:
                        name = "snow_block"
                    elif band and r < 0.3:
                        name = "diorite"
                else:
                    name = "basalt" if noise(x * 2, z * 2, 3, 9) > 0.55 else "blackstone"
                    if band:
                        name = "polished_basalt" if r < 0.6 else "deepslate_tiles"
                    if noise(x + y * 2, z + y, 4, 10) > 0.72 and r < 0.5:
                        name = "magma_block"
                    elif r > 0.992:
                        name = "gilded_blackstone"
                block(x, y, z, name)


def arena_floor():
    for x in range(SIZE[0]):
        for z in range(SIZE[2]):
            d = math.hypot(x - CX, z - CZ)
            if not (d <= FIGHT or gate(x, z) and d <= OUTER):
                continue
            ice = x < CX
            a = math.degrees(math.atan2(z - CZ, x - CX))
            ray = abs((a + 11.25) % 22.5 - 11.25) * math.pi / 180 * d < 0.7
            ring = round(d) in (11, 12, 32, 44, 45)
            crack = abs(noise(x, z, 5, 20) - 0.5) < 0.022
            if ice:
                name = "blue_ice" if ring or ray and 12 < d < 44 else "packed_ice"
                if noise(x, z, 6, 21) > 0.68:
                    name = "snow_block"
                if round(d) == 46:
                    name = "polished_diorite" if int(a / 6) % 2 else "quartz_bricks"
                elif crack:
                    name = "light_blue_concrete"
                elif round(d) >= 47:
                    name = "snow_block"
            else:
                name = "gilded_blackstone" if ring or ray and 12 < d < 44 else "polished_blackstone_bricks"
                if noise(x, z, 6, 22) > 0.68:
                    name = "blackstone"
                if round(d) == 46:
                    name = "chiseled_polished_blackstone" if int(a / 6) % 2 else "gilded_blackstone"
                elif crack or round(d) >= 47:
                    name = "magma_block"
            # Each twin's own seal: six arms of frost, eight tongues of flame
            px = x - (CX - POST if ice else CX + POST)
            r, turn = math.hypot(px, z - CZ), math.atan2(z - CZ, px)
            if r <= 11:
                if ice:
                    arm = abs((turn + math.pi / 6) % (math.pi / 3) - math.pi / 6) * r
                    barb = abs(arm - (r - 6)) < 0.6 and 6 < r < 9
                    if r > 9.6 or arm < 0.7 or barb:
                        name = "white_concrete" if r <= 9.6 else "light_blue_concrete"
                else:
                    tongue = abs((turn + r * 0.12 + math.pi / 8) % (math.pi / 4) - math.pi / 8) * r
                    if r > 9.6:
                        name = "red_nether_bricks"
                    elif tongue < 2.2 * (1 - r / 10):
                        name = "orange_concrete" if tongue < 0.8 else "red_nether_bricks"
            # The seam, ragged, with a glowing split down it
            off = x - CX - round(2.6 * (noise(z, 0, 5, 30) - 0.5) * 2)
            if abs(off) <= 2:
                name = "crying_obsidian" if off == 0 else "cracked_deepslate_tiles" if rnd(x, z, 31) < 0.5 else "deepslate_tiles"
            # The altar: two arms of ice and fire turning into each other
            if d <= 9.5:
                if d > 8:
                    name = "chiseled_deepslate" if int(a / 15) % 2 else "gold_block"
                elif d <= 2:
                    name = "sea_lantern" if x < CX else "shroomlight"
                else:
                    name = "blue_ice" if (math.radians(a) + d * 0.7) % (2 * math.pi) < math.pi else "magma_block"
            block(x, FLOOR, z, name)
    # A crown laid in gold across the way in, a jewel of each twin in it
    for row, line in enumerate(("#...#...#", "##.###.##", "#########", "#i#####f#", "#########")):
        for i, mark in enumerate(line):
            if mark != ".":
                block(CX - 4 + i, FLOOR, CZ + 34 + row, {"#": "gold_block", "i": "sea_lantern", "f": "shroomlight"}[mark])


def spike(x, z, tall, wide, name, cap=None, lean=(0.0, 0.0)):
    base = height(x, z)
    for i in range(tall):
        r = wide * (1 - i / tall) + 0.35
        cx, cz = x + lean[0] * i, z + lean[1] * i
        for px in range(int(cx - r) - 1, int(cx + r) + 2):
            for pz in range(int(cz - r) - 1, int(cz + r) + 2):
                if math.hypot(px - cx, pz - cz) <= r:
                    block(px, base + i, pz, name)
    if cap:
        put(round(x + lean[0] * tall), base + tall, round(z + lean[1] * tall), cap)


def spikes():
    for i in range(70):
        a = math.radians(98 + i * 164 / 69)  # the western rim
        for side in (1, -1):
            angle = a if side == 1 else math.pi - a
            d = 53 + 11 * rnd(i, side, 40)
            x, z = round(CX + math.cos(angle) * d), round(CZ + math.sin(angle) * d)
            if gate(x, z) or abs(x - CX) < 6 or z > CZ and abs(x - CX) < 19:
                continue
            big = rnd(i, side, 41) > 0.72
            tall = int((18 if big else 6) + 10 * rnd(i, side, 42))
            inward = (-math.cos(angle) * 0.12, -math.sin(angle) * 0.12)
            if side == 1:
                spike(x, z, tall, 3.0 if big else 1.4, "packed_ice" if i % 3 else "blue_ice", "sea_lantern" if big else None, inward)
            else:
                spike(x, z, tall, 2.7 if big else 1.3, "basalt" if i % 3 else "blackstone", "shroomlight" if big else "magma_block",
                      (inward[0] * 0.4, inward[1] * 0.4))


def falls():
    """Lava pouring down the eastern wall, the same frozen solid down the western."""
    for degrees in (-42, -18, 12, 36, 58):
        for ice in (False, True):
            angle = math.radians(180 - degrees if ice else degrees)
            top = 0
            for step in range(0, 46):
                d = FIGHT - 1.0 + step * 0.3
                for across in (-1, 0, 1):
                    x = round(CX + math.cos(angle) * d - math.sin(angle) * across)
                    z = round(CZ + math.sin(angle) * d + math.cos(angle) * across)
                    h = height(x, z)
                    for y in range(FLOOR, h + 1):
                        if y >= top - 2 or y == h:
                            put(x, y, z, ("sea_lantern" if (y + across) % 5 == 0 else "light_blue_concrete") if ice else "lava")
                    if across == 0:
                        top = h


def obelisks():
    """Standing stones on the rim, just clear of the floor, each with its lamps."""
    for degrees in (20, 45, 135, 160, 192, 220, 320, 348):
        x, z = polar(degrees, FIGHT + 3)
        ice = x < CX
        stone, trim, glow, lamp = (("packed_ice", "quartz_bricks", "sea_lantern", "soul_lantern") if ice
                                   else ("polished_blackstone_bricks", "gilded_blackstone", "shroomlight", "lantern"))
        box(x - 1, x + 1, FLOOR + 1, FLOOR + 1, z - 1, z + 1, trim)
        box(x, x, FLOOR + 2, FLOOR + 11, z, z, stone)
        for y in (FLOOR + 2, FLOOR + 6, FLOOR + 10):
            box(x - 1, x + 1, y, y, z, z, trim)
            box(x, x, y, y, z - 1, z + 1, trim)
        put(x, FLOOR + 12, z, glow)
        block(x, FLOOR + 13, z, trim)
        for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            hang(x + dx, FLOOR + 10, z + dz, 2, lamp)


def entrance():
    for sign in (-1, 1):
        ice = sign < 0
        stone, trim, glow, lamp, wool = (("packed_ice", "quartz_bricks", "sea_lantern", "soul_lantern", "blue_wool") if ice
                                         else ("polished_blackstone_bricks", "gilded_blackstone", "shroomlight", "lantern", "red_wool"))
        # the gate tower
        x, z = CX + sign * 10, CZ + int(FIGHT) + 8
        box(x - 3, x + 3, FLOOR, FLOOR + 18, z - 3, z + 3, stone)
        for y in (FLOOR + 1, FLOOR + 9, FLOOR + 18):
            box(x - 4, x + 4, y, y, z - 4, z + 4, trim)
        for dx in (-4, 4):
            for dz in (-4, 4):
                box(x + dx, x + dx, FLOOR + 1, FLOOR + 21, z + dz, z + dz, "chiseled_deepslate")
                put(x + dx, FLOOR + 22, z + dz, glow)
        for i in range(6):
            r = 3 - i // 2
            box(x - r, x + r, FLOOR + 19 + i, FLOOR + 19 + i, z - r, z + r, trim if i % 2 else "deepslate_tiles")
        put(x, FLOOR + 25, z, glow)
        for y in range(FLOOR + 12, FLOOR + 16):
            put(x, y, z + 3, glow)
        for y in range(FLOOR + 8, FLOOR + 17):  # a banner either side of the way
            for dx in (-1, 0, 1):
                if y > FLOOR + 8 or dx == 0:
                    block(x + dx, y, z + 5, "gold_block" if y in (FLOOR + 13, FLOOR + 16) else wool)
        # the low walls of the road, lamps along them
        for z in range(CZ + int(FIGHT) - 1, CZ + int(OUTER)):
            x = CX + sign * 6
            if (x, FLOOR + 1, z) in blocks and abs(z - (CZ + int(FIGHT) + 8)) <= 4:
                continue
            block(x, FLOOR, z, trim)
            put(x, FLOOR + 1, z, "polished_blackstone_brick_wall" if sign > 0 else "diorite_wall")
            if (z - CZ) % 5 == 0:
                for y in range(FLOOR + 1, FLOOR + 5):
                    block(x, y, z, stone)
                put(x, FLOOR + 5, z, glow)
    # the arch between the towers
    z = CZ + int(FIGHT) + 8
    for dx in range(-6, 7):
        rise = int(3.5 * math.cos(dx / 6.5 * math.pi / 2))
        for dz in (-2, -1, 0, 1, 2):
            block(CX + dx, FLOOR + 13 + rise, z + dz, "chiseled_deepslate" if abs(dz) == 2 else "deepslate_tiles")
        block(CX + dx, FLOOR + 14 + rise, z, "gold_block" if dx % 3 == 0 else "deepslate_tiles")
    for dx, name in ((-1, "sea_lantern"), (0, "gold_block"), (1, "shroomlight")):
        put(CX + dx, FLOOR + 15 + 3, z, name)
    for dx, lamp in ((-4, "soul_lantern"), (4, "lantern")):
        hang(CX + dx, FLOOR + 13 + int(3.5 * math.cos(dx / 6.5 * math.pi / 2)), z, 2, lamp)


def hold_lava():
    """Lava with an open side would pour across the floor, so there it is magma that looks the part."""
    def open_to(spot):
        return blocks.get(spot, ("air",))[0] == "air"
    loose = [(x, y, z) for (x, y, z), (name, _) in blocks.items() if name == "lava"
             and any(open_to(beside) for beside in ((x - 1, y, z), (x + 1, y, z), (x, y, z - 1), (x, y, z + 1), (x, y - 1, z)))]
    for spot in loose:
        put(*spot, "magma_block")


def clear():
    """Air over the crater, so that hills and trees do not stand inside it."""
    for x in range(SIZE[0]):
        for z in range(SIZE[2]):
            if math.hypot(x - CX, z - CZ) <= OUTER - 1:
                for y in range(FLOOR + 1, FLOOR + 70):
                    blocks.setdefault((x, y, z), ("air", ()))


def build():
    blocks.clear()
    ground()
    arena_floor()
    spikes()
    falls()
    obelisks()
    entrance()
    hold_lava()
    clear()
    join_walls(blocks)
    return blocks


def twin(name, x):
    """One of the twins on its own side, tagged as a twin so that the one-fight limit lets both in."""
    return {"pos": [x + 0.5, float(FLOOR + 1), CZ + 0.5], "blockPos": [x, FLOOR + 1, CZ],
            "nbt": {"id": f"marblefadegolem:{name}", "Tags": ["marblefadegolem.twin"]}}


# What MountainPiece and DragonPiece build with, so that the protection covers the mountain, road and dragon as well
MOUNTAIN = ("packed_ice", "blue_ice", "snow_block", "diorite", "blackstone", "basalt", "magma_block", "deepslate_tiles",
            "crying_obsidian", "quartz_bricks", "chiseled_quartz_block", "smooth_quartz_slab", "polished_blackstone_bricks",
            "polished_blackstone_brick_slab", "gilded_blackstone", "sea_lantern", "shroomlight",
            "polished_blackstone", "black_concrete", "nether_wart_block", "red_nether_bricks", "red_concrete",
            "quartz_block", "redstone_block", "white_concrete",
            "gray_concrete", "light_gray_concrete", "polished_andesite", "orange_concrete", "orange_terracotta")


def main():
    build()
    twins = [twin("glacier", CX - POST), twin("ember", CX + POST)]
    kinds = set(MOUNTAIN)
    for tx in range(SIZE[0] // TILE):
        for tz in range(SIZE[2] // TILE):
            x0, z0 = tx * TILE, tz * TILE
            tile = {(x - x0, y, z - z0): state for (x, y, z), state in blocks.items()
                    if x0 <= x < x0 + TILE and z0 <= z < z0 + TILE}
            here = [dict(e, pos=[e["pos"][0] - x0, e["pos"][1], e["pos"][2] - z0],
                         blockPos=[e["blockPos"][0] - x0, e["blockPos"][1], e["blockPos"][2] - z0])
                    for e in twins if x0 <= e["blockPos"][0] < x0 + TILE and z0 <= e["blockPos"][2] < z0 + TILE]
            kinds |= write_structure(OUT / f"tile_{tx}_{tz}.nbt", (TILE, SIZE[1], TILE), tile, here)
    write_tag(TAG, kinds)


if __name__ == "__main__":
    main()
