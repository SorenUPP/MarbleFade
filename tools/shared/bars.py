"""The size of the golems' bars and the colour sums their scripts share."""
FRAME_W, FRAME_H = 140, 19
BAR_X, BAR_Y, BAR_W, BAR_H = 14, 7, 112, 5  # must match BarParts.java


def rgba(colour, alpha=255):
    return bytes([max(0, min(255, int(c))) for c in colour] + [alpha])


def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * max(0.0, min(1.0, t)) for i in range(3))
