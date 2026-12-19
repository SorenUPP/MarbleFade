"""Paints the young spiders' skins, laid out as the game's spider model expects them (64x32).

Run from the repo root: python tools/spiderqueen/make_skins.py
"""
import random
import struct
import zlib
from pathlib import Path

WIDTH, HEIGHT = 64, 32
OUT = Path("src/main/resources/assets/marblefadegolem/textures/entity/spiderqueen")

# Where each box sits on the skin: corner, then width, height and depth
HEAD = (32, 4, 8, 8, 8)
NECK = (0, 0, 6, 6, 6)
BACK = (0, 12, 10, 8, 12)
LEG = (18, 0, 16, 2, 2)


def faces(box):
    """The box's six faces as (x, y, width, height)."""
    u, v, w, h, d = box
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


def shade(colour, by):
    return tuple(max(0, min(255, c + by)) for c in colour)


def skin(body, spots, seed):
    """A mottled coat over every box, darker underneath."""
    rng = random.Random(seed)
    pixels = {}
    for box in (HEAD, NECK, BACK, LEG):
        for name, (x, y, w, h) in faces(box).items():
            for i in range(x, x + w):
                for j in range(y, y + h):
                    colour = spots if rng.random() < 0.12 else shade(body, rng.choice((-10, -4, 0, 0, 6)))
                    pixels[i, j] = shade(colour, -22 if name == "bottom" else 0)
    return pixels


def fill(pixels, x, y, w, h, colour):
    for i in range(x, x + w):
        for j in range(y, y + h):
            pixels[i, j] = colour


def face(pixels, eye, fang):
    x, y, _, _ = faces(HEAD)["front"]
    for i, j in ((1, 2), (6, 2), (2, 4), (3, 4), (4, 4), (5, 4), (0, 3), (7, 3)):
        pixels[x + i, y + j] = eye
    for i in (1, 6):
        fill(pixels, x + i, y + 6, 1, 2, fang)


def plate(pixels, x, y, w, h):
    """A square of iron: lit along the top, shadowed along the bottom, a rivet in each corner."""
    iron = (150, 154, 160)
    fill(pixels, x, y, w, h, iron)
    fill(pixels, x, y, w, 1, shade(iron, 45))
    fill(pixels, x, y + h - 1, w, 1, shade(iron, -55))
    for i in (x, x + w - 1):
        for j in (y + 1, y + h - 2):
            pixels[i, j] = shade(iron, -80)


def armour(pixels):
    x, y, w, d = faces(BACK)["top"]
    for j in (0, 4, 8):
        plate(pixels, x + 1, y + j, w - 2, 4)
    for side in ("right", "left"):
        x, y, w, h = faces(BACK)[side]
        plate(pixels, x + 1, y + 1, 5, 4)
        plate(pixels, x + 6, y + 1, 5, 4)
    x, y, w, h = faces(BACK)["back"]
    plate(pixels, x + 1, y + 1, w - 2, 5)
    x, y, w, d = faces(HEAD)["top"]
    plate(pixels, x, y, w, d)
    x, y, w, h = faces(HEAD)["front"]
    plate(pixels, x, y, w, 2)
    for side in ("right", "left"):
        x, y, w, h = faces(HEAD)[side]
        plate(pixels, x, y, w, 4)
    # A band of iron round the middle of every leg
    for name, (x, y, w, h) in faces(LEG).items():
        if w == 16:
            fill(pixels, x + 6, y, 4, h, (128, 132, 138))


def png(pixels):
    rows = b""
    for j in range(HEIGHT):
        rows += b"\0" + b"".join(bytes((*pixels[i, j], 255)) if (i, j) in pixels else bytes(4) for i in range(WIDTH))

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", WIDTH, HEIGHT, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


def main():
    cave = skin((52, 128, 58), (26, 82, 36), 1)
    face(cave, (214, 30, 30), (222, 232, 196))
    armored = skin((58, 50, 48), (36, 30, 30), 2)
    armour(armored)
    face(armored, (214, 30, 30), (206, 198, 184))
    OUT.mkdir(parents=True, exist_ok=True)
    for name, pixels in (("cave_spiderling", cave), ("armored_spiderling", armored)):
        (OUT / f"{name}.png").write_bytes(png(pixels))
        print("wrote", OUT / f"{name}.png")


if __name__ == "__main__":
    main()
