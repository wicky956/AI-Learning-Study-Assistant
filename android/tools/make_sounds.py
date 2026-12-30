"""Makes the sounds of the app: python3 tools/make_sounds.py <folder with a checkout of github.com/mirli-ai/soundbox>

Needs numpy and ffmpeg. Most sounds are samples of SoundBox (Mirli), made with Stable Audio 3.0 Small SFX. They are cut, tuned to
C major and set to a level here. Their terms are the Stability AI Community License: free for people and companies with less than
1 million US dollars of revenue a year, and an Enterprise License above that.
The sound of a wrong answer is made here, because it has to be soft and must not sound like an alarm.
"""
import glob
import os
import subprocess
import sys
import numpy as np

RATE = 44_100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main/res/raw")


def sample(name, start=0.0, end=None, speed=1.0):
    """A part of a sample, in seconds. A [speed] below 1 makes it lower and longer."""
    path = glob.glob(os.path.join(sys.argv[1], "site/public/sfx/*", name + ".mp3"))[0]
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", path, "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, "<f4").astype(float)
    x = x[int(start * RATE) : None if end is None else int(end * RATE)]
    x = np.interp(np.arange(0, len(x) - 1, speed), np.arange(len(x)), x)
    n = int(0.002 * RATE)
    x[:n] *= np.linspace(0, 1, n)
    return x / np.abs(x).max()


def note(freq, seconds, ring, bright, attack):
    """A small wooden bar: the tone rings, the overtones die quickly."""
    t = np.arange(int(seconds * RATE)) / RATE
    tone = np.sin(2 * np.pi * freq * t) * np.exp(-t / ring)
    tone += bright * 0.32 * np.sin(2 * np.pi * freq * 2 * t) * np.exp(-t / (ring * 0.55))
    tone += bright * 0.16 * np.sin(2 * np.pi * freq * 3.93 * t) * np.exp(-t / (ring * 0.2))
    return tone * np.minimum(1, t / attack)


def low(x, hz):
    """Takes the sharp top away."""
    spec = np.fft.rfft(x)
    return np.fft.irfft(spec / (1 + (np.fft.rfftfreq(len(x), 1 / RATE) / hz) ** 4), len(x))


def high(x, hz):
    """Takes the rumble away, which a phone cannot play."""
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(x) * (f / hz) ** 4 / (1 + (f / hz) ** 4), len(x))


def mix(parts):
    out = np.zeros(max(int(at * RATE) + len(x) for at, _, x in parts))
    for at, volume, x in parts:
        out[int(at * RATE) :][: len(x)] += volume * x
    return out


def save(name, x, peak, fade=0.03):
    n = min(int(fade * RATE), len(x))
    x[-n:] *= np.linspace(1, 0, n) ** 2
    pcm = (x / np.abs(x).max() * peak * 32767).astype("<i2").tobytes()
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
         "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", os.path.join(OUT, f"sound_{name}.ogg")],
        input=pcm, check=True,
    )


marimba = "notif-marimba-triple"
save("tap", low(sample("ui-tab-switch"), 3_500), 0.12, 0.012)
save("pop", sample("notif-chat-message-pop"), 0.26, 0.02)
save("flip", high(sample("whoosh-page-flip-air", 0.13), 160), 0.3)
save("swipe", sample("ui-swipe-tick"), 0.2)
save("jump", low(sample("powerup-double-jump"), 5_000), 0.14, 0.12)
save("count", high(low(sample("ui-slider-detent"), 6_000), 150), 0.13)
save("right", mix([(0, 1, sample("notif-ios-style-ping", speed=2 / 3)[: int(0.62 * RATE)]), (0, 0.3, sample("notif-chat-message-pop"))]), 0.4, 0.4)
save("wrong", mix([(0, 1, note(440.0, 0.3, 0.09, 2.2, 0.01)), (0.11, 0.85, note(329.63, 0.34, 0.11, 2.2, 0.01))]), 0.3)
save("ready", sample("powerup-stat-boost-chime"), 0.42, 0.25)
save("finish", mix([(0, 1, sample(marimba)), (0.55, 0.16, sample("ui-success-chime-warm", speed=0.5)[: int(0.9 * RATE)])]), 0.5, 0.4)
save("badge", mix([
    (0, 0.9, sample(marimba)), (0.62, 1, sample(marimba, speed=2)), (0.95, 0.3, sample("ui-success-chime-warm")), (0.95, 0.3, sample("game-loot-drop")),
]), 0.55, 0.5)
