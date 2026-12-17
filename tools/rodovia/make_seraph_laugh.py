"""Makes Seraph's laugh: a light giggle falling in pitch, with a soft echoing hall and a few small bells.
Run from the project folder, with ffmpeg on the path:
    python tools/rodovia/make_seraph_laugh.py

Writes assets/marblefadegolem/sounds/rodovia/seraph_laugh.ogg. The sound is built from scratch here, so change this
script and run it again. Needs only the Python standard library besides ffmpeg.
"""
import array, math, random, subprocess, tempfile, wave
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/marblefadegolem/sounds/rodovia/seraph_laugh.ogg"
RATE = 44100
LENGTH = 2.4
# when each "ha" starts, how long it lasts, its pitch and how loud it is
SYLLABLES = ((0.00, 0.13, 620, 0.70), (0.16, 0.11, 784, 1.00), (0.29, 0.10, 740, 0.90), (0.42, 0.10, 698, 0.80),
             (0.55, 0.10, 659, 0.72), (0.70, 0.12, 587, 0.62), (0.90, 0.30, 660, 0.55))
# where the mouth and throat ring, for an open "ha": (frequency, width, strength)
VOWEL = ((950, 130, 1.0), (1450, 170, 0.6), (3000, 300, 0.25))
BELLS = ((0.95, 2093.0), (1.05, 2637.0), (1.17, 3136.0))

rng = random.Random(7)


def ring(frequency):
    """How strongly the vowel carries a tone."""
    return 0.04 + sum(strength / (1.0 + ((frequency - centre) / width) ** 2) for centre, width, strength in VOWEL)


def add(track, start, samples):
    at = int(start * RATE)
    for i, value in enumerate(samples[:len(track) - at]):
        track[at + i] += value


def breath(length, volume):
    """The "h": noise through the two lower resonances."""
    out = [0.0] * int(length * RATE)
    for centre, width, strength in VOWEL[:2]:
        r = math.exp(-math.pi * width * 2 / RATE)
        a, b = 2 * r * math.cos(math.tau * centre / RATE), -r * r
        one = two = 0.0
        for i in range(len(out)):
            value = rng.uniform(-1, 1) * (1 - r) + a * one + b * two
            one, two = value, one
            out[i] += value * strength * math.sin(math.pi * i / len(out))
    return [value * volume for value in out]


def voice(length, pitch, volume):
    """One sung syllable: the pitch scoops up and falls away, with a little waver."""
    out, phase = [], 0.0
    count = int(length * RATE)
    for i in range(count):
        share = i / count
        bend = 0.93 + 0.12 * math.sin(math.pi * min(1.0, share * 1.4)) - 0.07 * share
        now = pitch * bend * (1 + 0.012 * math.sin(math.tau * 6.5 * i / RATE))
        phase += math.tau * now / RATE
        if i % 64 == 0:
            gains = [ring(now * h) / h ** 0.9 for h in range(1, 9) if now * h < 9000]
        value = sum(gain * math.sin(phase * (h + 1)) for h, gain in enumerate(gains))
        envelope = min(1.0, i / (0.015 * RATE)) * (1 - share) ** 1.3
        out.append(value * envelope * volume)
    return out


def bell(pitch, volume):
    return [volume * math.exp(-i / (0.22 * RATE)) * min(1.0, i / 90)
            * (math.sin(math.tau * pitch * i / RATE) + 0.3 * math.sin(math.tau * pitch * 2.76 * i / RATE))
            for i in range(int(0.9 * RATE))]


def hall(dry):
    """A bright, soft room: four echoes feeding back on themselves."""
    wet = [0.0] * len(dry)
    for seconds, keep in ((0.0297, 0.77), (0.0371, 0.75), (0.0411, 0.73), (0.0437, 0.71)):
        gap = int(seconds * RATE)
        line = [0.0] * len(dry)
        for i in range(len(dry)):
            line[i] = dry[i] + (line[i - gap] * keep if i >= gap else 0.0)
            wet[i] += line[i] - dry[i]
    return [d + 0.16 * w for d, w in zip(dry, wet)]


def main():
    dry = [0.0] * int(LENGTH * RATE)
    for start, length, pitch, volume in SYLLABLES:
        add(dry, start, breath(0.05, volume * 1.6))
        add(dry, start + 0.03, voice(length, pitch, volume * 0.5))
        add(dry, start + 0.05, voice(length, pitch * 1.006, volume * 0.16))  # a second voice just behind
        add(dry, start + 0.03, voice(length, pitch * 2.0, volume * 0.06))  # and a faint one above
    for start, pitch in BELLS:
        add(dry, start, bell(pitch, 0.06))
    sound = hall(dry)
    peak = max(abs(value) for value in sound)
    fade = int(0.3 * RATE)
    pcm = array.array("h", (int(value / peak * 0.85 * 32767 * min(1.0, (len(sound) - i) / fade))
                            for i, value in enumerate(sound)))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as folder:
        source = str(Path(folder) / "laugh.wav")
        with wave.open(source, "wb") as file:
            file.setnchannels(1)  # mono, so the game can place it in the world
            file.setsampwidth(2)
            file.setframerate(RATE)
            file.writeframes(pcm.tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", source, "-c:a", "libvorbis", "-q:a", "5",
                        str(OUT)], check=True)
    print(f"{OUT.name}: {OUT.stat().st_size} bytes")


if __name__ == "__main__":
    main()
