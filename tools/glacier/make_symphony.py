"""Cuts the Symphony of Ember out of the boss: the torso, wings and shoulders of Ember's MarbleFade form, fitted to
a player. Run from the project folder, after make_ember_rage.py whenever the boss changes.

Writes mesh/glacier/symphony.json (what is worn and held) and models/glacier/symphony_of_ember.bbmodel to look at in
Blockbench. It wears the boss's own texture.
"""
import base64
import json
import sys
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import ASSETS, read_png

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ASSETS / "mesh/glacier/ember_rage.json"
TEXTURE = ASSETS / "textures/entity/glacier/ember_rage.png"
GLOW = ASSETS / "textures/entity/glacier/ember_rage_glow.png"
OUT = ASSETS / "mesh/glacier/symphony.json"
PROJECT = ROOT / "models/glacier/symphony_of_ember.bbmodel"


# The boss faces -x, its right hand at -z, with y up. A player model faces -z, its right arm at -x, with y down, and
# each arm turns about its own shoulder. All in pixels.
def on_body(x, y, z):
    return (z * 0.62, -0.5 + (41.5 - y) * 0.8, (x - 1.0) * 0.6)


def on_arm(side):
    """side is -1 for the right arm, 1 for the left."""
    def place(x, y, z):
        return ((z - side * 12.5) * 0.62 + side * 1.0, -2.8 + (44.5 - y) * 0.6, (x - 1.0) * 0.6)
    return place


PARTS = {"body": (("bodytop",), on_body),
         "right_arm": (("armright", "armtopright"), on_arm(-1)),
         "left_arm": (("armleft", "armtopleft"), on_arm(1))}


def normal_of(points):
    a, b, c = points[0], points[1], points[2]
    u, v = [b[i] - a[i] for i in range(3)], [c[i] - a[i] for i in range(3)]
    n = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]]
    length = sum(k * k for k in n) ** 0.5 or 1.0
    return [round(k / length, 4) for k in n]


def build():
    bones = {bone["name"]: bone for bone in json.loads(SOURCE.read_text(encoding="utf-8"))["bones"]}
    width, height, _ = read_png(TEXTURE.read_bytes())
    glow = read_png(GLOW.read_bytes())[2]
    parts = {}
    for part, (names, place) in PARTS.items():
        quads = []
        for name in names:
            for quad in bones[name]["quads"]:
                vertices = quad["vertices"]
                u, v = (sum(p[i] for p in vertices) / len(vertices) for i in (3, 4))
                placed = [[*(round(k, 3) for k in place(*p[:3])), p[3], p[4]] for p in vertices]
                quads.append({"normal": normal_of(placed), "vertices": placed,
                              "glow": glow[min(int(v * len(glow)), len(glow) - 1)][min(int(u * len(glow[0])), len(glow[0]) - 1)][3] > 0})
        parts[part] = quads
    return parts, width, height


def project(parts, width, height):
    """The same shape as Blockbench meshes, standing on the ground the way a player would wear it."""
    pivots = {"body": (0, 0, 0), "right_arm": (-5, 2, 0), "left_arm": (5, 2, 0)}
    elements = []
    for part, quads in parts.items():
        vertices, faces = {}, {}
        for i, quad in enumerate(quads):
            keys, uvs = [], {}
            for j, (x, y, z, u, v) in enumerate(quad["vertices"]):
                key = f"v{i}_{j}"
                px, py, pz = (x + pivots[part][0], y + pivots[part][1], z + pivots[part][2])
                vertices[key] = [round(px, 3), round(24 - py, 3), round(pz, 3)]
                uvs[key] = [round(u * width, 3), round(v * height, 3)]
                keys.append(key)
            faces[f"f{i}"] = {"vertices": keys, "uv": uvs, "texture": 0}
        elements.append({"name": part, "type": "mesh", "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, part)),
                         "origin": [0, 0, 0], "rotation": [0, 0, 0], "vertices": vertices, "faces": faces})
    png = "data:image/png;base64," + base64.b64encode(TEXTURE.read_bytes()).decode("ascii")
    return {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
            "name": "symphony_of_ember", "resolution": {"width": width, "height": height}, "elements": elements,
            "outliner": [e["uuid"] for e in elements],
            "textures": [{"name": "ember_rage.png", "id": "0", "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, "texture")),
                          "width": width, "height": height, "uv_width": width, "uv_height": height, "source": png}]}


def main():
    parts, width, height = build()
    OUT.write_text(json.dumps(parts, separators=(",", ":")) + "\n", encoding="utf-8")
    PROJECT.write_text(json.dumps(project(parts, width, height)) + "\n", encoding="utf-8")
    print("wrote", OUT.name, {part: len(quads) for part, quads in parts.items()}, "and", PROJECT.name)


if __name__ == "__main__":
    main()
