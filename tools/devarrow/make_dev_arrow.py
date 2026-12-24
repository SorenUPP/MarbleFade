"""Builds the dev arrow's textures: a black arrow with a dark grey head and black fletching.

Run from the project folder:
    python tools/devarrow/make_dev_arrow.py

Writes the item icon and the texture the arrow is drawn with in flight.
"""
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem/textures"

OUTLINE = (6, 6, 8, 255)
BLACK = (18, 18, 22, 255)
SHAFT = (34, 34, 40, 255)
EDGE = (62, 62, 72, 255)
SHINE = (104, 104, 118, 255)
FEATHER = (26, 26, 30, 255)
FEATHER_LIGHT = (48, 48, 56, 255)


def item():
    """A 16x16 icon pointing up and to the right, as the game's arrows do."""
    image = Image.new("RGBA", (16, 16))
    px = image.load()
    # Shaft along the diagonal from the nock at the lower left to the head at the upper right
    for i in range(2, 12):
        px[i, 14 - i] = SHAFT
        px[i + 1, 14 - i] = BLACK
    px[1, 14] = OUTLINE
    # Head: a barbed point, lit along its upper edge
    for x, y, colour in [(14, 1, SHINE), (13, 1, SHINE), (12, 1, EDGE), (11, 1, OUTLINE),
                         (14, 2, EDGE), (14, 3, EDGE), (14, 4, OUTLINE),
                         (13, 2, SHINE), (12, 2, EDGE), (13, 3, EDGE), (12, 3, BLACK),
                         (11, 2, OUTLINE), (13, 4, OUTLINE)]:
        px[x, y] = colour
    # Fletching: a vane either side of the shaft near the nock
    for t in range(4):
        px[1 + t, 11 - t] = FEATHER_LIGHT if t % 2 else FEATHER
        px[4 + t, 13 - t] = FEATHER_LIGHT if t % 2 else FEATHER
    for t in range(3):
        px[1 + t, 12 - t] = FEATHER
        px[3 + t, 13 - t] = FEATHER
    image.save(ASSETS / "item/dev_arrow.png")


def entity():
    """The 32x32 sheet the arrow renderer reads: the side view along the top, the end view below it."""
    image = Image.new("RGBA", (32, 32))
    px = image.load()
    # Side view, 16 by 5: fletching on the left, head on the right
    for x in range(16):
        px[x, 2] = SHAFT
    for x in range(4):
        px[x, 0 if x < 3 else 1] = FEATHER
        px[x + 1, 1] = FEATHER_LIGHT
        px[x, 4 if x < 3 else 3] = FEATHER
        px[x + 1, 3] = FEATHER_LIGHT
    for x, y, colour in [(13, 1, EDGE), (14, 1, EDGE), (13, 3, EDGE), (14, 3, EDGE), (13, 2, SHINE),
                         (14, 2, SHINE), (15, 2, SHINE), (12, 2, BLACK)]:
        px[x, y] = colour
    # End view, 5 by 5: the fletching seen from behind
    for i in range(5):
        px[2, 5 + i] = FEATHER
        px[i, 7] = FEATHER
    px[2, 7] = SHAFT
    image.save(ASSETS / "entity/dev_arrow.png")


if __name__ == "__main__":
    item()
    entity()
