"""Writes a structure file the game can place, and the list of block kinds it is made of."""
import gzip
import json
import struct

DATA_VERSION = 3955  # Minecraft 1.21.1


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


def join_walls(blocks):
    """A structure in the world is not told to connect its walls, so each one says here what it joins."""
    open_shapes = ("_stairs", "_slab", "_wall", "_candle", "end_rod", "chain", "lantern", "air")
    sides = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
    for (x, y, z), (name, _) in list(blocks.items()):
        if not name.endswith("_wall"):
            continue
        joined = {}
        for side, (dx, dz) in sides.items():
            beside = blocks.get((x + dx, y, z + dz), ("air",))[0]
            joined[side] = beside.endswith("_wall") or beside == "sea_lantern" or not beside.endswith(open_shapes)
        straight = [side for side in sides if joined[side]] in (["north", "south"], ["west", "east"])
        properties = {"up": "false" if straight else "true", "waterlogged": "false",
                      **{side: "low" if on else "none" for side, on in joined.items()}}
        blocks[x, y, z] = (name, tuple(sorted(properties.items())))


def write_structure(out, size, blocks, entities, tag=None):
    """blocks maps (x, y, z) to (name, ((property, value), ...)). tag, if given, is where the kinds of block are
    listed. They are returned too, for a structure cut into several files."""
    states = sorted(set(blocks.values()))
    index = {state: i for i, state in enumerate(states)}
    palette = []
    for name, properties in states:
        entry = {"Name": f"minecraft:{name}"}
        if properties:
            entry["Properties"] = dict(properties)
        palette.append(entry)
    root = {"DataVersion": DATA_VERSION, "size": list(size), "palette": palette, "entities": entities,
            "blocks": [{"pos": list(pos), "state": index[state]} for pos, state in sorted(blocks.items())]}
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(gzip.compress(b"\x0a\0\0" + nbt(root)[1], mtime=0))
    kinds = sorted({name for name, _ in states} - {"air"})
    if tag:
        write_tag(tag, kinds)
    solid = sum(1 for name, _ in blocks.values() if name != "air")
    print(f"wrote {out.name}: {size[0]}x{size[1]}x{size[2]}, {solid} blocks of {len(kinds)} kinds")
    return set(kinds)


def write_tag(tag, kinds):
    tag.parent.mkdir(parents=True, exist_ok=True)
    tag.write_text(json.dumps({"values": [f"minecraft:{name}" for name in sorted(kinds)]}, indent=2) + "\n", encoding="utf-8")
