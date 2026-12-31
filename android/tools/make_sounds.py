"""Makes all sounds of the app: python3 tools/make_sounds.py [folder]

Needs numpy and ffmpeg. Every sound is computed here, so none of them has the license of somebody else.
They are one family: a soft mallet on wood, warm air and a small room around them. All notes are from the C major
pentatonic scale, so any two of them fit together. Nothing starts hard, and there is little above 3 kHz, which is what
makes a phone speaker sound sharp. LEVELS says how loud each one is: often means quiet, rare may be a little louder.
"""
import os
import subprocess
import sys
import numpy as np

RATE = 44_100
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main/res/raw")

C4, E4, G4, A4, C5, D5, E5, G5, A5, C6, D6, E6 = (261.63 * 2 ** (n / 12) for n in (0, 4, 7, 9, 12, 14, 16, 19, 21, 24, 26, 28))

# The loudest 50 ms in dB below full scale, without the lows that a phone cannot play.
LEVELS = {
    "chalk": -34, "tap": -32, "wipe": -32, "swipe": -31, "flip": -30, "count": -32, "pop": -29, "jump": -29,
    "wrong": -26, "stamp": -26, "right": -24, "ready": -24, "finish": -22.5, "badge": -22,
}


def time(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def low(x, hz):
    """Takes the sharp top away."""
    return np.fft.irfft(np.fft.rfft(x) / (1 + (np.fft.rfftfreq(len(x), 1 / RATE) / hz) ** 4), len(x))


def high(x, hz):
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(x) * (f / hz) ** 4 / (1 + (f / hz) ** 4), len(x))


def soft(t, attack):
    """A start without a click."""
    return np.sin(np.pi / 2 * np.minimum(1, t / attack)) ** 2


def mallet(freq, ring=0.3, attack=0.009, bright=1.0):
    """A felt mallet on a wooden bar. Two strings that are almost in tune make it warm."""
    t = time(ring * 5)
    tone = sum(np.sin(2 * np.pi * freq * d * t) for d in (0.9992, 1.0008)) / 2 * np.exp(-t / ring)
    tone += 0.20 * bright * np.sin(2 * np.pi * 2 * freq * t) * np.exp(-t / (ring * 0.45))
    tone += 0.07 * bright * np.sin(2 * np.pi * 3 * freq * t) * np.exp(-t / (ring * 0.2))
    return tone * soft(t, attack)


def pad(freqs, seconds, rise):
    """A quiet chord that swells and leaves, below the melody."""
    t = time(seconds)
    tone = sum(np.sin(2 * np.pi * f * d * t + i) for i, f in enumerate(freqs) for d in (0.998, 1.002))
    return tone / len(freqs) * soft(t, rise) * np.sin(np.pi / 2 * np.clip((seconds - t) / (seconds - rise), 0, 1)) ** 2


def glide(start, end, seconds, ring):
    """A drop of water: one tone that bends upwards."""
    t = time(ring * 5 + seconds)
    freq = start * (end / start) ** (1 - (1 - np.minimum(1, t / seconds)) ** 2)
    return np.sin(2 * np.pi * np.cumsum(freq) / RATE) * soft(t, 0.008) * np.exp(-np.maximum(0, t - seconds * 0.5) / ring)


def air(seconds, seed, lowest, highest, peak=0.4):
    """Air that swells and fades."""
    t = time(seconds) / seconds
    x = high(low(np.random.default_rng(seed).normal(0, 1, len(t)), highest), lowest)
    return x * np.where(t < peak, np.sin(np.pi / 2 * t / peak), np.cos(np.pi / 2 * (t - peak) / (1 - peak))) ** 2


def mix(*parts):
    """Each part is its start in seconds, its volume and its sound."""
    out = np.zeros(max(int(at * RATE) + len(x) for at, _, x in parts))
    for at, volume, x in parts:
        out[int(at * RATE) :][: len(x)] += volume * x
    return out


def room(x, wet, seconds=0.5):
    """A small warm room, a little different for each ear."""
    out = []
    for ear in (1, 2):
        t = time(seconds)
        tail = low(np.random.default_rng(ear).normal(0, 1, len(t)), 2_200) * np.exp(-t / (seconds / 5)) * soft(t, 0.012)
        tail /= np.sqrt((tail**2).sum())
        n = len(x) + len(t)
        out.append(np.pad(x, (0, len(t))) + wet * np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(tail, n), n))
    return np.array(out)


def loudness(x):
    heard = high(x.mean(0), 350)
    n = int(0.05 * RATE)
    heard = np.pad(heard, (0, n))
    return 10 * np.log10(np.convolve(heard**2, np.ones(n) / n, "valid").max())


def save(name, x, seconds, wet=0.2, top=3_800):
    x = np.array([low(ear, top) for ear in room(x, wet)])[:, : int(seconds * RATE)]
    n = int(min(0.25, seconds / 3) * RATE)
    x[:, -n:] *= np.linspace(1, 0, n) ** 2
    x *= 10 ** ((LEVELS[name] - loudness(x)) / 20)
    assert np.abs(x).max() < 0.5, name
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(RATE), "-ac", "2", "-i", "-",
         "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5", os.path.join(OUT, f"sound_{name}.ogg")],
        input=x.T.astype("<f4").tobytes(), check=True,
    )


# Under the finger, many times a day.
save("tap", mix((0, 1, mallet(C5, 0.028, 0.004, 0.6)), (0, 0.25, air(0.03, 1, 300, 1_200, 0.2))), 0.16, 0.12)
save("pop", glide(G4, C5, 0.05, 0.045), 0.3)
save("jump", glide(E4 * 1.5, G5, 0.13, 0.06), 0.45)
save("flip", mix((0, 1, air(0.24, 2, 350, 1_700, 0.55)), (0.2, 0.5, mallet(G4, 0.05, 0.006, 0.5))), 0.42)
save("swipe", mix((0, 1, air(0.22, 3, 400, 2_000, 0.3)), (0.03, 0.22, glide(C5, G5, 0.12, 0.04))), 0.36)

# The board.
def stroke(seconds, seed, middle):
    """Chalk that glides. The grain is what tells it from air."""
    t = time(seconds)
    grain = 0.7 + 0.3 * low(np.random.default_rng(seed + 9).normal(0, 6, len(t)), 90)
    return air(seconds, seed, middle * 0.6, middle * 1.4, 0.25) * grain


save("chalk", mix((0, 0.8, stroke(0.09, 4, 1_500)), (0.1, 1, stroke(0.14, 5, 1_750)), (0, 0.8, mallet(G4, 0.012, 0.003, 0.4)), (0.1, 0.8, mallet(A4, 0.012, 0.003, 0.4))), 0.32, 0.12)
save("wipe", mix((0, 1, air(0.3, 6, 260, 1_100)), (0.22, 0.8, air(0.32, 7, 260, 1_000))), 0.62, 0.15)
save("stamp", mix((0, 1, mallet(G4, 0.09, 0.005)), (0.0, 0.7, mallet(C5, 0.16, 0.008)), (0, 0.6, air(0.05, 8, 200, 900, 0.15))), 0.7, 0.25)
save("count", mix(*((sum(0.07 + 0.012 * j for j in range(i)), 0.6 + 0.07 * i, mallet(f, 0.05, 0.006, 0.4)) for i, f in enumerate((C5, D5, E5, G5, A5, C6)))), 0.95)

# Answers. A wrong one is as kind as a right one, only lower and without a finish.
save("right", mix((0, 0.8, mallet(E5, 0.16)), (0.09, 1, mallet(G5, 0.26)), (0, 0.35, mallet(C5, 0.3, 0.02))), 0.95, 0.28)
save("wrong", mix((0, 1, mallet(E5 / 1.189207, 0.1, 0.014, 0.5)), (0.13, 0.9, mallet(C5, 0.16, 0.016, 0.5))), 0.7, 0.22)

# Rare moments.
save("ready", mix((0, 0.8, mallet(C5, 0.3)), (0.12, 0.85, mallet(E5, 0.3)), (0.24, 1, mallet(G5, 0.42)), (0, 0.3, pad((C4, G4), 1.4, 0.3))), 1.7, 0.32)
save("finish", mix(
    (0, 0.8, mallet(G4, 0.35)), (0.13, 0.85, mallet(C5, 0.35)), (0.26, 0.9, mallet(E5, 0.4)), (0.42, 1, mallet(G5, 0.55)), (0.42, 0.4, mallet(C6, 0.4, 0.014)),
    (0, 0.4, pad((C4, G4, E5), 2.2, 0.5)),
), 2.4, 0.34)
save("badge", mix(
    (0, 0.8, mallet(C5, 0.35)), (0.12, 0.85, mallet(E5, 0.35)), (0.24, 0.9, mallet(G5, 0.4)), (0.4, 1, mallet(C6, 0.5, 0.012)),
    (0.72, 0.5, mallet(G5, 0.4)), (0.84, 0.5, mallet(A5, 0.4)), (0.98, 0.6, mallet(D6, 0.45, 0.014)), (1.14, 0.55, mallet(E6, 0.5, 0.016)),
    (0, 0.45, pad((C4, G4, D5, E5), 2.9, 0.7)),
), 3.1, 0.36)
