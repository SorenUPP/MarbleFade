"""Small vector sums the model scripts share."""
import math


def angles(across, along, out):
    """Blockbench rotation (X, then Y, then Z) that turns the x, y and z axes onto these three."""
    ry = math.asin(max(-1.0, min(1.0, -across[2])))
    rx = math.atan2(along[2], out[2])
    rz = math.atan2(across[1], across[0])
    return [round(math.degrees(a), 4) for a in (rx, ry, rz)]


def normalise(v):
    size = math.sqrt(sum(c * c for c in v)) or 1.0
    return [c / size for c in v]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]
