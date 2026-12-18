"""Converts the twin's Blockbench model (bones plus animations) into its game files.

Run from the project folder after editing the model:
    python tools/convert_skeleton.py models/glacier/golem_1.bbmodel

Writes assets/marblefadegolem/mesh/ember.json, textures/entity/glacier/ember.png and
ember_glow.png (the bright lava pixels, which glow in the dark).
Keeps every bone, so the model's own "walk" and "attack" animations play in game.
"""
import base64, json, sys
from pathlib import Path

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import ASSETS, corners, read_png, rotate, write_png

ANIMATIONS = {"walk": "animation.golem_1.walk", "attack": "animation.golem_1.attack"}
FACING = -90  # the model faces west in Blockbench, turn it to face north (the front in game)
# The model is painted orange and yellow; in game those become crimson, darkest to brightest
CRIMSON = [(76, 2, 17), (112, 5, 25), (146, 14, 34), (180, 28, 48), (214, 48, 66)]


def recolour(p):
    r, g, b = p[0], p[1], p[2]
    if r <= 120 or r - b <= 60:
        return p  # the dark rock stays as it is
    light = 0.299 * r + 0.587 * g + 0.114 * b
    return bytes(CRIMSON[sum(light >= step for step in (100, 130, 165, 205))]) + p[3:4]


def main(source):
    model = json.loads(Path(source).read_text(encoding="utf-8"))
    groups = {g["uuid"]: g for g in model.get("groups", [])}
    elements = {e["uuid"]: e for e in model["elements"]}
    texture = model["textures"][0]
    width = texture.get("uv_width", texture["width"])
    height = texture.get("uv_height", texture["height"])
    bones, lowest = [], []

    def quads_of(cube):
        grow = cube.get("inflate", 0)
        a = [v - grow for v in cube["from"]]
        b = [v + grow for v in cube["to"]]
        origin, degrees = cube.get("origin", [0, 0, 0]), cube.get("rotation", [0, 0, 0])
        for name, face in cube["faces"].items():
            if face.get("texture") is None:
                continue
            points, normal = corners(name, a, b)
            u0, v0, u1, v1 = face["uv"]
            uvs = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
            steps = face.get("rotation", 0) // 90
            uvs = uvs[-steps:] + uvs[:-steps] if steps else uvs
            yield {"normal": [round(n, 4) for n in rotate(normal, (0, 0, 0), degrees)],
                   "vertices": [[*(round(c, 4) for c in rotate(p, origin, degrees)), u / width, v / height]
                                for p, (u, v) in zip(points, uvs)]}

    def walk(node, parent, chain):
        group = {**node, **groups.get(node.get("uuid"), {})}
        pivot, rest = group.get("origin", [0, 0, 0]), group.get("rotation", [0, 0, 0])
        bone = {"name": group["name"], "parent": parent, "pivot": pivot, "rotation": rest, "quads": []}
        index = len(bones)
        bones.append(bone)
        chain = [(pivot, rest)] + chain
        for child in node.get("children", []):
            if not isinstance(child, str):
                walk(child, index, chain)
                continue
            cube = elements[child]
            if cube.get("type", "cube") != "cube" or cube.get("visibility") is False:
                continue
            for quad in quads_of(cube):
                bone["quads"].append(quad)
                for vertex in quad["vertices"]:
                    point = vertex[:3]
                    for origin, degrees in chain:
                        point = rotate(point, origin, degrees)
                    lowest.append(point[1])

    for root in model["outliner"]:
        walk(root, -1, [])

    animations = {}
    for key, name in ANIMATIONS.items():
        animation = next(a for a in model["animations"] if a["name"] == name)
        channels = {}
        for animator in animation["animators"].values():
            if animator.get("type", "bone") != "bone":
                continue  # sound and particle tracks
            for frame in sorted(animator.get("keyframes", []), key=lambda k: k["time"]):
                point = frame["data_points"][0]
                value = [float(point[axis]) for axis in "xyz"]
                channels.setdefault(animator["name"], {}).setdefault(frame["channel"], []).append(
                    [frame["time"], *value])
        animations[key] = {"length": animation["length"], "bones": channels}

    out = {"floor": round(min(lowest), 4), "facing": FACING, "bones": bones, "animations": animations}
    (ASSETS / "mesh/glacier").mkdir(parents=True, exist_ok=True)
    (ASSETS / "mesh/glacier/ember.json").write_text(json.dumps(out, separators=(",", ":")))
    png = base64.b64decode(texture["source"].split(",", 1)[1])
    pixels = read_png(png)[2]
    write_png(ASSETS / "textures/entity/glacier/ember.png", [[recolour(p) for p in row] for row in pixels])
    # Bright orange and yellow pixels count as lava and glow
    write_png(ASSETS / "textures/entity/glacier/ember_glow.png",
              [[recolour(p) if p[0] > 190 and p[0] - p[2] > 110 else b"\0\0\0\0" for p in row] for row in pixels])
    print(f"{len(bones)} bones, {sum(len(b['quads']) for b in bones) // 6} cubes, floor {min(lowest):.2f}")


if __name__ == "__main__":
    main(sys.argv[1])
