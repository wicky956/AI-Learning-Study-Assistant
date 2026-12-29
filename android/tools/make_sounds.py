"""Makes the sounds of the app: python3 tools/make_sounds.py (needs numpy and ffmpeg).

All of them are soft plucked notes from one scale (C major), so they fit together. Nothing is taken from elsewhere.
"""
import os
import subprocess
import numpy as np

RATE = 44_100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main/res/raw")
E4, G4, A4, C5, E5, G5, C6, E6 = 329.63, 392.0, 440.0, 523.25, 659.26, 783.99, 1046.5, 1318.5


def note(freq, seconds, ring=0.22, bright=1.0, attack=0.004):
    """A small wooden bar: the tone rings, the overtones die quickly."""
    t = np.arange(int(seconds * RATE)) / RATE
    tone = np.sin(2 * np.pi * freq * t) * np.exp(-t / ring)
    tone += bright * 0.32 * np.sin(2 * np.pi * freq * 2 * t) * np.exp(-t / (ring * 0.55))
    tone += bright * 0.16 * np.sin(2 * np.pi * freq * 3.93 * t) * np.exp(-t / (ring * 0.2))
    return tone * np.minimum(1, t / attack)


def mix(parts, seconds):
    out = np.zeros(int(seconds * RATE))
    for at, volume, sound in parts:
        start = int(at * RATE)
        part = sound[: len(out) - start]
        out[start : start + len(part)] += volume * part
    return out


def room(x, amount=0.16):
    """A little space around the notes."""
    out = x.copy()
    for delay, gain in ((0.023, 0.7), (0.037, 0.55), (0.061, 0.4), (0.089, 0.28)):
        n = int(delay * RATE)
        out[n:] += amount * gain * x[:-n]
    return out


def page(seconds=0.15):
    """Paper that turns: soft noise that rises and falls."""
    n = int(seconds * RATE)
    noise = np.fft.rfft(np.random.default_rng(7).standard_normal(n))
    hz = np.fft.rfftfreq(n, 1 / RATE)
    noise *= np.exp(-(((hz - 1900) / 1300) ** 2))
    return np.fft.irfft(noise, n) * np.sin(np.pi * np.linspace(0, 1, n) ** 0.6) ** 2


def save(name, x, peak):
    fade = int(0.03 * RATE)
    x[-fade:] *= np.linspace(1, 0, fade)
    x = x / np.abs(x).max() * peak
    pcm = (x * 32767).astype("<i2").tobytes()
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
         "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", os.path.join(OUT, f"sound_{name}.ogg")],
        input=pcm, check=True,
    )


save("flip", page(), 0.16)
save("right", room(note(G5, 0.42, ring=0.12)), 0.42)
save("wrong", room(mix([(0, 1, note(A4, 0.3, 0.09, 2.2, 0.01)), (0.11, 0.85, note(E4, 0.34, 0.11, 2.2, 0.01))], 0.45)), 0.3)
save("ready", room(mix([(0, 0.8, note(C5, 0.6, 0.18)), (0.13, 1, note(G5, 0.65, 0.22))], 0.8)), 0.42)
save("finish", room(mix([(i * 0.095, v, note(f, 0.8, 0.2 + i * 0.03)) for i, (f, v) in enumerate([(C5, 0.7), (E5, 0.75), (G5, 0.85), (C6, 1)])], 1.1)), 0.48)
save("badge", room(mix(
    [(i * 0.085, v, note(f, 1.0, 0.24)) for i, (f, v) in enumerate([(G4, 0.6), (C5, 0.65), (E5, 0.7), (G5, 0.8)])]
    + [(0.38, 0.75, note(C6, 1.3, 0.42)), (0.38, 0.4, note(E5, 1.3, 0.4)), (0.38, 0.4, note(G5, 1.3, 0.4)), (0.52, 0.28, note(E6, 1.1, 0.35)), (0.64, 0.2, note(C6 * 2, 1.0, 0.3))],
    1.75,
), 0.22), 0.5)
