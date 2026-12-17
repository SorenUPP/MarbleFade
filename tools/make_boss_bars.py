"""Draws the boss bar textures into assets/marblefadegolem/textures/gui/.

Run from the project folder:  python tools/make_boss_bars.py
For each theme: <theme>_frame.png (140x19, hollow where the health shows) and
<theme>_fill.png (224x5, two identical halves so it can scroll). The themes are the twins' ice and lava,
their mix for the last stand, and Harrow's crystal, whole and corrupted.
"""
import math, random

from convert_bbmodel import ASSETS, write_png

FRAME_W, FRAME_H = 140, 19
BAR_X, BAR_Y, BAR_W, BAR_H = 14, 7, 112, 5  # must match BossBars.java

# 11x11 emblems for the ends of the bar
ICE_EMBLEM = [
    ".....o.....",
    "..o.owo.o..",
    ".owoowooml.",
    "..owwlmmo..",
    ".owwlclmmo.",
    "owwlcCclmdo",
    ".omllclmdo.",
    "..omllmdo..",
    ".omoomoomo.",
    "..o.omo.o..",
    ".....o....."]
LAVA_EMBLEM = [
    "oo.......oo",
    "oho.....oho",
    ".obooooobo.",
    ".orrrrrrro.",
    "orkkrrrkkro",
    "orYYkrkYYro",
    "orrrrrrrrro",
    "orkYkYkYkro",
    ".orYYYYYro.",
    "..orrrrro..",
    "...ooooo..."]

THEMES = {
    "ice": {"o": (14, 34, 66), "w": (240, 252, 255), "l": (180, 226, 250), "m": (104, 170, 230),
            "d": (58, 112, 186), "c": (130, 250, 255), "C": (235, 255, 255)},
    "lava": {"o": (14, 6, 8), "r": (62, 56, 58), "b": (104, 94, 96), "h": (214, 48, 66),
             "k": (30, 6, 10), "Y": (236, 84, 100)},
}


# Harrow's: a cluster of crystals held by an iron band
CRYSTAL_EMBLEM = [
    ".....o.....",
    "....owo....",
    "..o.owco...",
    ".owoowcvo..",
    ".owcowcvooo",
    ".owcowcvowo",
    "oowcvwcvwco",
    "oiiiiiiiiio",
    "oIiIiIiIiIo",
    ".owcvwcvvo.",
    "..ooovooo.."]
CRYSTAL = {"o": (10, 20, 36), "w": (244, 250, 255), "c": (138, 232, 250), "v": (78, 156, 220),
           "i": (62, 66, 82), "I": (126, 134, 154)}


def rgba(colour, alpha=255):
    return bytes([max(0, min(255, int(c))) for c in colour] + [alpha])


def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * max(0.0, min(1.0, t)) for i in range(3))


def frame(theme):
    rng = random.Random(theme)
    colours = THEMES[theme]
    img = [[b"\0\0\0\0"] * FRAME_W for _ in range(FRAME_H)]

    def put(x, y, c):
        if 0 <= x < FRAME_W and 0 <= y < FRAME_H:
            img[y][x] = rgba(c)

    outline = colours["o"]
    for x in range(BAR_X - 2, BAR_X + BAR_W + 2):
        for y in range(BAR_Y - 2, BAR_Y + BAR_H + 2):
            if BAR_X <= x < BAR_X + BAR_W and BAR_Y <= y < BAR_Y + BAR_H:
                continue
            ring = max(BAR_X - x, x - (BAR_X + BAR_W - 1), BAR_Y - y, y - (BAR_Y + BAR_H - 1))
            if theme == "ice":
                c = {1: (200, 238, 255), 2: outline}[ring]
            else:
                c = {1: mix((58, 52, 54), (108, 98, 100), rng.random()), 2: outline}[ring]
                if ring == 1 and rng.random() < 0.07:
                    c = (180, 28, 48)  # glowing seam in the rock
            put(x, y, c)

    top, bottom = BAR_Y - 3, BAR_Y + BAR_H + 2
    x = BAR_X + 3
    while x < BAR_X + BAR_W - 5:
        if theme == "ice":
            # Icicles below, small frost crystals above
            length = rng.randint(2, 4)
            for i in range(length):
                width = 3 if i < length * 0.4 else 2 if i < length * 0.75 else 1
                for j in range(width):
                    put(x + j, bottom + i, mix((200, 238, 255), (90, 156, 222), i / length + j * 0.2))
            if rng.random() < 0.6:
                for i in range(rng.randint(1, 2)):
                    put(x + 4, top - i, mix((150, 206, 246), (240, 252, 255), i))
            x += rng.randint(6, 13)
        else:
            # Jagged rock above, lava drips below
            height = rng.randint(1, 2)
            for i in range(height):
                for j in range(height - i):
                    put(x + j + i // 2, top - i, (44, 38, 40) if i else (84, 76, 78))
            if rng.random() < 0.55:
                length = rng.randint(2, 4)
                for i in range(length):
                    put(x + 5, bottom + i, mix((112, 5, 25), (214, 48, 66), i / length))
                put(x + 4, bottom + length - 1, (180, 28, 48))
            x += rng.randint(7, 14)

    emblem = ICE_EMBLEM if theme == "ice" else LAVA_EMBLEM
    for left in (1, FRAME_W - 12):
        for j, row in enumerate(emblem):
            for i, key in enumerate(row):
                if key != ".":
                    put(left + i, BAR_Y - 3 + j, colours[key])
    return img


def fill(theme):
    rng = random.Random(theme + "fill")
    phases = [rng.uniform(0, math.tau) for _ in range(6)]
    img = []
    for y in range(BAR_H):
        row = []
        for x in range(BAR_W):
            t = x / BAR_W * math.tau  # whole number of waves, so it repeats without a seam
            wave = math.sin(t * 4 + y * 1.2 + phases[0]) + math.sin(t * 9 - y * 2.1 + phases[1])
            if theme == "ice":
                c = mix((126, 206, 250), (44, 104, 196), y / (BAR_H - 1))
                if wave > 1.25:
                    c = mix(c, (236, 252, 255), 0.75)
                if (x + y * 2) % 16 < 2:
                    c = mix(c, (255, 255, 255), 0.45)  # crystal facets
            else:
                heat = (wave + math.sin(t * 15 + y * 2.3 + phases[2])) / 3
                c = mix((160, 16, 38), (232, 72, 92), heat * 1.6) if heat > 0 else mix((160, 16, 38), (60, 1, 14), -heat * 1.8)
            if y == 0:
                c = mix(c, (255, 255, 255), 0.35)
            row.append(rgba(c))
        img.append(row + row)
    return img


def crystal_frame():
    """An iron setting with crystals of different heights breaking out above and below."""
    rng = random.Random("crystal")
    img = [[b"\0\0\0\0"] * FRAME_W for _ in range(FRAME_H)]

    def put(x, y, c):
        if 0 <= x < FRAME_W and 0 <= y < FRAME_H:
            img[y][x] = rgba(c)

    for x in range(BAR_X - 2, BAR_X + BAR_W + 2):
        for y in range(BAR_Y - 2, BAR_Y + BAR_H + 2):
            if BAR_X <= x < BAR_X + BAR_W and BAR_Y <= y < BAR_Y + BAR_H:
                continue
            ring = max(BAR_X - x, x - (BAR_X + BAR_W - 1), BAR_Y - y, y - (BAR_Y + BAR_H - 1))
            iron = CRYSTAL["I"] if (x // 3) % 2 else CRYSTAL["i"]  # links of a chain
            put(x, y, iron if ring == 1 else CRYSTAL["o"])

    x = BAR_X + 4
    while x < BAR_X + BAR_W - 6:
        up = rng.random() < 0.6
        base, step = (BAR_Y - 2, -1) if up else (BAR_Y + BAR_H + 1, 1)
        length = rng.randint(3, 4) if up else rng.randint(2, 4)
        tint = CRYSTAL["v"] if rng.random() < 0.4 else CRYSTAL["c"]
        for i in range(length):
            y = base + step * i
            if i == length - 1:
                put(x + 1, y, CRYSTAL["w"])  # the point
            else:
                put(x, y, mix(CRYSTAL["w"], tint, 0.3))
                put(x + 1, y, tint)
                put(x + 2, y, mix(tint, CRYSTAL["o"], 0.45))
        x += rng.randint(6, 11)

    for left in (1, FRAME_W - 12):
        for j, row in enumerate(CRYSTAL_EMBLEM):
            for i, key in enumerate(row):
                if key != ".":
                    put(left + i, BAR_Y - 3 + j, CRYSTAL[key])
    return img


def crystal_fill():
    """Slanted facets, each its own shade, with bright edges where they meet."""
    shades = [(106, 196, 236), (150, 232, 250), (84, 156, 222), (92, 170, 228), (176, 232, 250), (120, 214, 242)]
    img = []
    for y in range(BAR_H):
        row = []
        for x in range(BAR_W):
            slant = (x + y * 2) % BAR_W
            c = shades[slant // 7 % len(shades)]
            if slant % 7 == 0:
                c = (232, 248, 255)
            elif y == 0:
                c = mix(c, (255, 255, 255), 0.45)
            elif y == BAR_H - 1:
                c = mix(c, (16, 46, 90), 0.4)
            row.append(rgba(c))
        img.append(row + row)
    return img


def corrupted(img):
    """Harrow's crystal bar after his scream: the same shapes, blue turned to dark red."""
    def turn(p):
        r, g, b, a = p
        light = (r * 3 + g * 6 + b) / 10
        if b <= r + 20:  # iron and outline: blacker
            return bytes([int(r * 0.6), int(g * 0.4), int(b * 0.4), a])
        return bytes([min(255, int(light * 1.05)), int(light * 0.16), int(light * 0.22), a])

    return [[turn(p) for p in row] for row in img]


def rage_frame():
    ice, lava = frame("ice"), frame("lava")
    return [left[:FRAME_W // 2] + right[FRAME_W // 2:] for left, right in zip(ice, lava)]


def rage_fill():
    """Ice and fire chasing each other along the bar."""
    ice, lava = fill("ice"), fill("lava")
    rows = []
    for y in range(BAR_H):
        row = []
        for x in range(BAR_W):
            heat = 0.5 + math.sin(x / BAR_W * math.tau * 2 + y * 0.6) * 1.4
            a, b = ice[y][x], lava[y][x]
            row.append(rgba(mix(tuple(a[:3]), tuple(b[:3]), heat)))
        rows.append(row + row)
    return rows


if __name__ == "__main__":
    (ASSETS / "textures/gui").mkdir(parents=True, exist_ok=True)
    for name in THEMES:
        write_png(ASSETS / f"textures/gui/{name}_frame.png", frame(name))
        write_png(ASSETS / f"textures/gui/{name}_fill.png", fill(name))
    write_png(ASSETS / "textures/gui/rage_frame.png", rage_frame())
    write_png(ASSETS / "textures/gui/rage_fill.png", rage_fill())
    write_png(ASSETS / "textures/gui/crystal_frame.png", crystal_frame())
    write_png(ASSETS / "textures/gui/crystal_fill.png", crystal_fill())
    write_png(ASSETS / "textures/gui/corrupt_frame.png", corrupted(crystal_frame()))
    write_png(ASSETS / "textures/gui/corrupt_fill.png", corrupted(crystal_fill()))
    print("boss bar textures written")
