"""Builds the Iron Squire sounds from nothing: the wind-up, the dull touch and two versions of the bass hit.

usage: python squire.py <output folder>   (needs numpy and ffmpeg with libvorbis)
"""
import subprocess, sys
import numpy as np

R = 44100


def band(x, lo, hi, order=4):
    f = np.fft.rfftfreq(len(x), 1 / R)
    g = 1 / np.sqrt(1 + (f / hi) ** (2 * order))
    if lo:
        g *= 1 / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** (2 * order))
    return np.fft.irfft(np.fft.rfft(x) * g, len(x))


def unit(x):
    return x / (abs(x).max() + 1e-9)


def finish(y, level, fade=.02):
    t = np.arange(len(y)) / R
    return unit(y * np.minimum(1, np.minimum(t / .002, (t[-1] - t) / fade))) * level


def wind():
    """Eighteen ticks of pressure building, cut off dead for the silent hold."""
    t = np.arange(int(.92 * R)) / R
    rng = np.random.default_rng(1)
    rise = (t / t[-1]) ** 1.9
    sub = np.sin(2 * np.pi * np.cumsum(36 + 34 * rise) / R) * (1 + .25 * np.sin(2 * np.pi * (6 + 7 * rise) * t))
    air = unit(band(rng.standard_normal(len(t)), 60, 190))
    y = (.9 * sub + .8 * air) * (.10 + .9 * rise)
    for at in (.16, .41, .63, .80):  # rope and leather taking the strain
        n = int(.07 * R)
        i = int(at * R)
        c = unit(band(rng.standard_normal(n), 240, 900)) * np.exp(-np.arange(n) / R / .018) * np.sin(np.arange(n) / R * 2 * np.pi * 46) ** 2
        y[i:i + n] += .34 * c[:len(y) - i]
    return finish(band(np.tanh(1.5 * y), 28, 1300, 3), .62, .012)


def touch():
    t = np.arange(int(.20 * R)) / R
    rng = np.random.default_rng(2)
    y = np.sin(2 * np.pi * np.cumsum(58 + 90 * np.exp(-t / .016)) / R) * np.exp(-t / .045)
    y += .35 * unit(band(rng.standard_normal(len(t)), 150, 700)) * np.exp(-t / .014)
    return finish(y, .6)


def hit(n):
    t = np.arange(int(1.35 * R)) / R
    rng = np.random.default_rng(10 + n)
    low = (37, 34)[n]
    drop = np.sin(2 * np.pi * np.cumsum(low + (78, 92)[n] * np.exp(-t / .055)) / R) * np.exp(-t / (.36, .42)[n])
    room = unit(band(rng.standard_normal(len(t)), 34, 120)) * np.exp(-t / .30) * (1 - np.exp(-t / .02))
    body = np.tanh(2.6 * (drop + .42 * room))
    crack = np.zeros(len(t))
    for at, level, top in ((0, 1, 2100), (.021 + .012 * n, .6, 1500), (.060 + .02 * n, .34, 1100)):
        i = int(at * R)
        s = t[:len(t) - i]
        crack[i:] += level * unit(band(rng.standard_normal(len(s)), 260, top)) * np.exp(-s / .019)
        for f in ((176, 263, 431), (158, 247, 398))[n]:  # the post ringing
            crack[i:] += .22 * level * np.sin(2 * np.pi * f * s) * np.exp(-s / .050)
    straw = np.zeros(len(t))
    for _ in range(46):
        i = int(R * (.05 + .62 * rng.random() ** 1.6))
        m = int(.006 * R)
        straw[i:i + m] += rng.uniform(.3, 1) * rng.standard_normal(m) * np.hanning(m)
    y = body + .50 * unit(crack) + .07 * unit(band(straw, 900, 5200, 2))
    return finish(band(y, 26, 6000, 2), .97, .12)


if __name__ == "__main__":
    out = sys.argv[1]
    for name, y in (("squire_wind", wind()), ("squire_touch", touch()), ("squire_hit0", hit(0)), ("squire_hit1", hit(1))):
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(R), "-ac", "1", "-i", "-",
                        "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", f"{out}/{name}.ogg"],
                       input=y.astype("<f4").tobytes(), check=True)
        s = abs(np.fft.rfft(y)) ** 2
        f = np.fft.rfftfreq(len(y), 1 / R)
        print(f"{name}: {len(y) / R:.2f}s, peak {abs(y).max():.2f}, energy below 150 Hz {100 * s[f < 150].sum() / s.sum():.0f}%")
