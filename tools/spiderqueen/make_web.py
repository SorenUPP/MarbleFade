"""Builds the Spider Queen's web: the clot of silk she spits (webshot) and the web that wraps whoever it hits
(webwrap). Run from the project folder:
    python tools/spiderqueen/make_web.py

Writes webshot.bbmodel and webwrap.bbmodel. Run the converter after, once for each:
    python tools/shared/convert_bbmodel.py models/spiderqueen/webshot.bbmodel webshot
    python tools/shared/convert_bbmodel.py models/spiderqueen/webwrap.bbmodel webwrap
"""
import math, random

import shapes as q

rng = random.Random(4)


def start(part, joint):
    q.PARTS.clear()
    q.JOINTS.clear()
    q.PARTS[part], q.JOINTS[part] = [], joint


def shot():
    """A knot of silk with threads thrown out all round it."""
    start("web", (0.0, 8.0, 0.0))
    q.ball("web", "silk", (0.0, 8.0, 0.0), (2.8, 2.8, 2.8), 7)
    for i in range(22):
        y = 1 - 2 * (i + 0.5) / 22
        r, a = math.sqrt(1 - y * y), i * 2.399963
        d = (r * math.cos(a), y, r * math.sin(a))
        reach = rng.uniform(5.0, 7.5)
        q.bone("web", "silk", (0.0, 8.0, 0.0), tuple(c + x * reach for c, x in zip((0.0, 8.0, 0.0), d)), 0.3, over=0.0)
    q.write("webshot")


def wrap():
    """Sized round a player: a mat under the feet, uprights pinned to it and threads wound about the body."""
    start("web", (0.0, 0.0, 0.0))

    def at(angle, radius, y):
        return (math.cos(angle) * radius, y, math.sin(angle) * radius)

    spokes = 10
    for i in range(spokes):  # the mat
        a = math.tau * i / spokes
        q.bone("web", "silk", (0.0, 0.3, 0.0), at(a, 17.0, 0.2), 0.45, over=0.0)
        for radius in (7.0, 12.0, 16.0):
            q.bone("web", "silk", at(a, radius, 0.3), at(a + math.tau / spokes, radius, 0.3), 0.3, over=0.0)
    for i in range(7):  # guy lines from the mat to the shoulders
        a = math.tau * i / 7 + 0.3
        q.bone("web", "silk", at(a, 16.0, 0.3), at(a + 0.25, 5.5, rng.uniform(17.0, 27.0)), 0.35, over=0.0)
    for turn, (low, high) in enumerate(((2.0, 8.0), (7.0, 12.0), (13.0, 19.0), (20.0, 17.0))):  # wound about the body
        steps = 12
        for i in range(steps):
            a, b = (math.tau * k / steps + turn for k in (i, i + 1))
            ya, yb = (low + (high - low) * (0.5 - 0.5 * math.cos(math.tau * k / steps)) for k in (i, i + 1))
            q.bone("web", "silk", at(a, 6.8, ya), at(b, 6.8, yb), 0.55, over=0.1)
    for _ in range(9):  # clots stuck where threads cross
        a, y = rng.uniform(0, math.tau), rng.uniform(2.0, 21.0)
        q.rounded("web", "silk", at(a, 6.8, y), (1.4, 1.4, 1.4))
    q.write("webwrap")


if __name__ == "__main__":
    shot()
    wrap()
