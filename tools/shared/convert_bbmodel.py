"""Converts the Blockbench model into the files the Glacier renders with.

Run from the project folder after editing the model:
    python tools/shared/convert_bbmodel.py "models/glacier/evil golem .bbmodel"
    python tools/shared/convert_bbmodel.py models/harrow/chainedgolem.bbmodel chainedgolem

Writes assets/marblefadegolem/mesh/<boss>/<name>.json (geometry) and textures/entity/<boss>/<name>.png, where <boss> is
the folder under models/ that the source is in:
(all model textures packed into one atlas), plus <name>_glow.png (the bright cyan pixels).
The name is glacier unless given; seraph and her spells (seraph*) are converted by their group names and have no glow. Needs only the Python standard library.
"""
import base64, colorsys, json, math, struct, sys, zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem"
ATLAS = 256

# Blockbench group name -> animated part. Everything else is part of the body.
GROUP_PARTS = {"group5": "head", "group3": "right_arm", "group2": "left_arm",
               "group7": "right_leg", "group8": "left_leg",
               "head": "head", "right_arm": "right_arm", "left_arm": "left_arm",
               "right_leg": "right_leg", "left_leg": "left_leg", "pupils": "pupils",
               "back_shard": "back_shard"}
# Joint of each part, in Blockbench coordinates
PIVOTS = {"body": (0, 25, -1.5), "head": (0, 49, -2.5), "right_arm": (11, 46, -1.5),
          "left_arm": (-11, 46, -1.5), "right_leg": (5, 25, -2), "left_leg": (-5, 25, -2),
          "pupils": (0, 49, -2.5), "back_shard": (0, 25, -1.5)}


# Models whose group names are the animated parts and whose group origins are their joints
JOINTED = ("seraph", "seraphhalo", "seraphspear", "seraphsigil", "seraphshield", "seraphfallen",
           "webshot", "webwrap")

# Models drawn as painted, with no glowing eyes
NO_GLOW = ("evilpumpkingolem",)


def read_png(data):
    """8 bit, non-interlaced PNG -> (width, height, RGBA rows)."""
    pos, idat, palette, alpha = 8, b"", b"", b""
    while pos < len(data):
        size, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + size]
        if kind == b"IHDR":
            w, h, depth, colour, _, _, interlace = struct.unpack(">IIBBBBB", body)
        elif kind == b"PLTE":
            palette = body
        elif kind == b"tRNS":
            alpha = body
        elif kind == b"IDAT":
            idat += body
        pos += 12 + size
    if depth != 8 or interlace:
        sys.exit("Unsupported PNG: save the texture as a normal 8 bit PNG")
    n = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[colour]
    raw, stride, prev, rows = zlib.decompress(idat), w * n, bytearray(w * n), []
    for y in range(h):
        start = y * (stride + 1)
        kind, line = raw[start], bytearray(raw[start + 1:start + 1 + stride])
        for i in range(stride):
            a = line[i - n] if i >= n else 0
            b, c = prev[i], prev[i - n] if i >= n else 0
            p = a + b - c
            paeth = min((abs(p - a), 0, a), (abs(p - b), 1, b), (abs(p - c), 2, c))[2]
            line[i] = (line[i] + (0, a, b, (a + b) // 2, paeth)[kind]) & 255
        prev = line
        px = [bytes(line[x * n:(x + 1) * n]) for x in range(w)]
        if colour == 6:
            rows.append(px)
        elif colour == 2:
            rows.append([p + b"\xff" for p in px])
        elif colour == 0:
            rows.append([p * 3 + b"\xff" for p in px])
        elif colour == 4:
            rows.append([p[:1] * 3 + p[1:] for p in px])
        else:
            rows.append([palette[p[0] * 3:p[0] * 3 + 3]
                         + bytes([alpha[p[0]] if p[0] < len(alpha) else 255]) for p in px])
    return w, h, rows


def write_png(path, rows):
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))

    raw = b"".join(b"\0" + b"".join(row) for row in rows)
    header = struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def rotate(v, origin, degrees):
    """Blockbench rotation: around X, then Y, then Z."""
    x, y, z = (v[i] - origin[i] for i in range(3))
    rx, ry, rz = (math.radians(a) for a in degrees)
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return (x + origin[0], y + origin[1], z + origin[2])


def corners(face, a, b):
    """Top left, bottom left, bottom right, top right as seen from outside, plus the face normal."""
    x0, y0, z0 = a
    x1, y1, z1 = b
    return {
        "north": ([(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)], (0, 0, -1)),
        "south": ([(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)], (0, 0, 1)),
        "east": ([(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)], (1, 0, 0)),
        "west": ([(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)], (-1, 0, 0)),
        "up": ([(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], (0, 1, 0)),
        "down": ([(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)], (0, -1, 0)),
    }[face]


def main(source, name="glacier"):
    boss = Path(source).resolve().parent.name
    model = json.loads(Path(source).read_text(encoding="utf-8"))
    groups = {g["uuid"]: g for g in model.get("groups", [])}
    elements = {e["uuid"]: e for e in model["elements"]}

    # Pack the textures that faces actually use, largest first, into shelves
    used = sorted({f["texture"] for e in elements.values() for f in e["faces"].values()
                   if f.get("texture") is not None})
    images = {i: read_png(base64.b64decode(model["textures"][i]["source"].split(",", 1)[1])) for i in used}
    for size in (ATLAS, ATLAS * 2):
        offsets, x, y, shelf = {}, 0, 0, 0
        for i in sorted(used, key=lambda i: -images[i][1]):
            w, h, _ = images[i]
            if x + w > size:
                x, y, shelf = 0, y + shelf, 0
            offsets[i] = (x, y)
            x, shelf = x + w, max(shelf, h)
        if y + shelf <= size:
            break
    else:
        sys.exit("Textures no longer fit, raise ATLAS")
    atlas = [[b"\0\0\0\0"] * size for _ in range(size)]
    for i, (x, y) in offsets.items():
        w, h, rows = images[i]
        for row in range(h):
            atlas[y + row][x:x + w] = rows[row]

    if name in JOINTED:
        pivots = {g["name"]: g["origin"] for g in groups.values()}
        names = {part: part for part in pivots}
    else:
        pivots, names = PIVOTS, GROUP_PARTS
    parts = {part: [] for part in pivots}

    def add(cube, part, parents):
        if cube.get("type", "cube") != "cube" or cube.get("visibility") is False:
            return
        grow = cube.get("inflate", 0)
        a = [v - grow for v in cube["from"]]
        b = [v + grow for v in cube["to"]]
        turns = [(t.get("origin", [0, 0, 0]), t.get("rotation", [0, 0, 0])) for t in [cube] + parents]

        def turned(point):
            for origin, degrees in turns:
                point = rotate(point, origin, degrees)
            return point

        for name, face in cube["faces"].items():
            index = face.get("texture")
            if index is None:
                continue
            points, normal = corners(name, a, b)
            tex = model["textures"][index]
            sx = images[index][0] / tex.get("uv_width", images[index][0])
            sy = images[index][1] / tex.get("uv_height", images[index][1])
            u0, v0, u1, v1 = face["uv"]
            uvs = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
            steps = face.get("rotation", 0) // 90
            uvs = uvs[-steps:] + uvs[:-steps] if steps else uvs
            ox, oy = offsets[index]
            tip = turned(tuple(a[i] + normal[i] for i in range(3)))
            base = turned(tuple(a))
            parts[part].append({
                "normal": [tip[i] - base[i] for i in range(3)],
                "vertices": [[*turned(p), (ox + u * sx) / size, (oy + v * sy) / size]
                             for p, (u, v) in zip(points, uvs)]})

    def walk(node, part, parents):
        if isinstance(node, str):
            add(elements[node], part, parents)
            return
        group = {**node, **groups.get(node.get("uuid"), {})}
        part = names.get(group.get("name"), part)
        for child in node.get("children", []):
            walk(child, part, [group] + parents)  # innermost group first

    for node in model["outliner"]:
        walk(node, "body", [])

    # Stand the lowest point on the ground, then convert to Minecraft model space (y down, x flipped)
    floor = min(v[1] for quads in parts.values() for q in quads for v in q["vertices"])

    def to_minecraft(x, y, z):
        return [round(-x, 4), round(24 - (y - floor), 4), round(z, 4)]

    out = {}
    # A "hunch" group bends everything above the hips, so those joints move with it
    bent = next((g for g in model.get("groups", []) if g.get("name") == "hunch"), None)
    for part, quads in parts.items():
        if part in ("pupils", "back_shard") and not quads:
            continue  # only some models have them
        pivot = pivots[part]
        if bent and not part.endswith("_leg"):
            pivot = rotate(pivot, bent["origin"], bent["rotation"])
        out[part] = {"pivot": to_minecraft(*pivot), "quads": [{
            "normal": [round(-q["normal"][0], 4), round(-q["normal"][1], 4), round(q["normal"][2], 4)],
            "vertices": [to_minecraft(*v[:3]) + [round(v[3], 6), round(v[4], 6)] for v in q["vertices"]]}
            for q in quads]}
        print(f"{part}: {len(quads) // 6} cubes")

    for folder in ("mesh", "textures/entity"):
        (ASSETS / folder / boss).mkdir(parents=True, exist_ok=True)
    (ASSETS / f"mesh/{boss}/{name}.json").write_text(json.dumps(out, separators=(",", ":")))
    write_png(ASSETS / f"textures/entity/{boss}/{name}.png", atlas)
    if name in JOINTED or name in NO_GLOW:
        return
    # Bright cyan pixels (the eyes) glow in the dark
    write_png(ASSETS / f"textures/entity/{boss}/{name}_glow.png",
              [[p if p[0] < 130 and p[1] > 220 and p[2] > 240 else b"\0\0\0\0" for p in row] for row in atlas])


def corrupt(name, boss="harrow"):
    """The dark red textures a boss turns to: <name>_corrupt, its glow and its halo, from the normal ones."""
    def turn(p):
        r, g, b, a = p
        if a == 0:
            return p
        if r < 130 and g > 180 and b > 220:  # the cold fire in the eyes turns red
            return bytes([255, int(g * 0.12), int(b * 0.14), a])
        hue, light, saturation = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
        if 0.45 < hue < 0.75 and saturation > 0.25:  # ice and frost: dark crimson
            return bytes([int(20 + 190 * light ** 1.6), int(30 * light ** 2), int(8 + 45 * light ** 2), a])
        # iron, pumpkin and the rest: sunk into the dark, with a red cast
        return bytes([int(r * 0.52), int(g * 0.28), int(b * 0.3), a])

    for suffix in ("", "_glow", "_halo"):
        if not (ASSETS / f"textures/entity/{boss}/{name}{suffix}.png").exists():
            continue
        rows = read_png((ASSETS / f"textures/entity/{boss}/{name}{suffix}.png").read_bytes())[2]
        write_png(ASSETS / f"textures/entity/{boss}/{name}_corrupt{suffix}.png", [[turn(p) for p in row] for row in rows])


if __name__ == "__main__":
    main(*sys.argv[1:3])
    if sys.argv[2:3] in (["evilpumpkingolem"], ["harrowsword"]):
        corrupt(sys.argv[2])
