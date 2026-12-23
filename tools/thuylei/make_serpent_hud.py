"""Draws the health bar of a player in the dragon's shape as small, blocky pixel art, one texture pixel to one GUI
pixel, in the game's own manner: square shapes outlined in black, bevels lit from the top left and shaded at the bottom
right, and the health laid out as a row of little cubes, one for every tenth. A square bronze medallion holds the
dragon's eye at its left end and a bronze cube caps its right.

Run from the project folder:
    python tools/thuylei/make_serpent_hud.py

Writes serpent_back.png (the trough), serpent_fill.png (the health), serpent_front.png (frame, medallion and cap) and
serpent_eye.png (the eye's glow, faded in and out as it pulses).
"""
from pathlib import Path

from PIL import Image

GUI = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem/textures/gui/thuylei"
# must match SerpentHealthBar.java
WIDTH, HEIGHT = 120, 13
BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT = 13, 4, 100, 5
CUBE = 10
EYE_X, EYE_Y = 6, 6

INK = (0, 0, 0, 255)
TROUGH = ((20, 5, 8, 255), (38, 10, 14, 255))
HIDE = ((26, 18, 22, 255), (48, 34, 38, 255))
BRONZE = ((92, 60, 28, 255), (150, 106, 50, 255), (204, 160, 82, 255), (246, 214, 138, 255))
FILL = ((255, 120, 90, 255), (222, 48, 42, 255), (204, 38, 36, 255), (160, 22, 30, 255), (112, 10, 20, 255))
SHINE = (255, 196, 170, 255)
GAP = (70, 6, 12, 255)
EYE = ((255, 236, 120, 255), (255, 150, 36, 255), (214, 36, 24, 255))
# The eye: a blocky almond three rows tall
ALMOND = ((EYE_Y - 1, 2), (EYE_Y, 3), (EYE_Y + 1, 2))


def layer():
    return Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))


def box(image, x0, y0, x1, y1, colour):
    """Fills the pixels from x0, y0 up to but not including x1, y1."""
    for x in range(x0, x1):
        for y in range(y0, y1):
            image.putpixel((x, y), colour)


def block(image, x0, y0, x1, y1, face):
    """A bevelled square: a black outline, its top and left edge lit, its foot and right edge shaded."""
    box(image, x0, y0, x1, y1, INK)
    box(image, x0 + 1, y0 + 1, x1 - 1, y1 - 1, face)
    box(image, x0 + 1, y0 + 1, x1 - 1, y0 + 2, BRONZE[3])
    box(image, x0 + 1, y0 + 1, x0 + 2, y1 - 1, BRONZE[2])
    box(image, x0 + 1, y1 - 2, x1 - 1, y1 - 1, BRONZE[0])
    box(image, x1 - 2, y0 + 2, x1 - 1, y1 - 1, BRONZE[0])
    image.putpixel((x0 + 1, y1 - 2), BRONZE[1])
    image.putpixel((x1 - 2, y0 + 1), BRONZE[1])


def save(image, name):
    image.save(GUI / f"serpent_{name}.png")


def back():
    image = layer()
    box(image, BAR_X, BAR_Y, BAR_X + BAR_WIDTH, BAR_Y + BAR_HEIGHT, TROUGH[1])
    box(image, BAR_X, BAR_Y, BAR_X + BAR_WIDTH, BAR_Y + 1, TROUGH[0])
    save(image, "back")


def fill():
    image = layer()
    for row in range(BAR_HEIGHT):
        box(image, BAR_X, BAR_Y + row, BAR_X + BAR_WIDTH, BAR_Y + row + 1, FILL[row])
    # Cut into cubes, each lit at its top left corner
    for x in range(BAR_X, BAR_X + BAR_WIDTH, CUBE):
        if x > BAR_X:
            box(image, x - 1, BAR_Y, x, BAR_Y + BAR_HEIGHT, GAP)
        image.putpixel((x, BAR_Y), SHINE)
        image.putpixel((x + 1, BAR_Y), SHINE)
        image.putpixel((x, BAR_Y + 1), SHINE)
    save(image, "fill")


def front():
    image = layer()
    left, right = BAR_X - 1, BAR_X + BAR_WIDTH + 1
    top, bottom = BAR_Y - 2, BAR_Y + BAR_HEIGHT + 2
    # The frame: a black outline round a bronze rim, lit on top and shaded at its foot
    box(image, left, top, right + 1, top + 1, INK)
    box(image, left, bottom - 1, right + 1, bottom, INK)
    box(image, left, top + 1, right, top + 2, BRONZE[2])
    box(image, left, bottom - 2, right, bottom - 1, BRONZE[0])
    box(image, right - 1, top + 2, right, bottom - 2, BRONZE[0])
    # Rivets on the rim, one over each cube
    for x in range(BAR_X + CUBE // 2, BAR_X + BAR_WIDTH, CUBE):
        image.putpixel((x, top + 1), BRONZE[3])
        image.putpixel((x, bottom - 2), BRONZE[1])
    # The cube capping its right end
    block(image, right, BAR_Y - 1, WIDTH, BAR_Y + BAR_HEIGHT + 1, BRONZE[1])
    image.putpixel((WIDTH - 3, BAR_Y + 2), INK)
    # The medallion: a bronze square with the hide of the dragon's face inside and a black almond for the eye
    block(image, 0, 0, HEIGHT, HEIGHT, BRONZE[1])
    box(image, 2, 2, HEIGHT - 2, HEIGHT - 2, INK)
    box(image, 3, 3, HEIGHT - 3, HEIGHT - 3, HIDE[0])
    for x, y in ((3, 3), (HEIGHT - 4, 3), (3, HEIGHT - 4), (HEIGHT - 4, HEIGHT - 4)):
        image.putpixel((x, y), HIDE[1])
    for y, half in ALMOND:
        box(image, EYE_X - half, y, EYE_X + half + 1, y + 1, INK)
    # A brow over it
    box(image, EYE_X - 2, EYE_Y - 2, EYE_X + 3, EYE_Y - 1, HIDE[1])
    save(image, "front")


def eye():
    image = layer()
    # Gold at the heart, burning to red at the corners, cut by a black slit
    for y, half in ALMOND:
        for x in range(EYE_X - half, EYE_X + half + 1):
            out = abs(x - EYE_X)
            colour = EYE[2] if out == half else EYE[1] if out > 1 or y != EYE_Y else EYE[0]
            image.putpixel((x, y), colour)
    for y, _ in ALMOND:
        image.putpixel((EYE_X, y), INK)
    image.putpixel((EYE_X - 1, EYE_Y - 1), (255, 255, 230, 255))
    save(image, "eye")


def main():
    GUI.mkdir(parents=True, exist_ok=True)
    back()
    fill()
    front()
    eye()


if __name__ == "__main__":
    main()
