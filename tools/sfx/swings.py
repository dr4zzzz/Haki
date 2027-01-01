"""Rebuild the twelve mace swing cuts with real low-end weight.

usage: python swings.py <folder with the alpha.66 swing*.ogg> <output folder>
Always start from the alpha.66 files (git show 7fa5fe1:...), never from this
script's own output. Each peak stays where MaceSpin.PEAK_TICKS expects it.
"""
import subprocess, sys
import numpy as np
import soundfile as sf

R = 44100
# Per speed bank: peak time in ticks, length in s, sub start/end in Hz, drive, level.
BANKS = [(5.86, .66, 118, 66, 1.1, .62), (3.70, .46, 126, 64, 1.4, .74),
         (2.40, .34, 138, 60, 1.8, .85), (1.56, .29, 150, 56, 2.2, .95)]
# File number -> (bank, is the softer return pass)
FILES = [(0, 0), (0, 0), (0, 1), (1, 0), (1, 0), (1, 1), (2, 0), (2, 0), (2, 1), (3, 0), (3, 0), (3, 1)]


def band(x, lo, hi, order=4):
    f = np.fft.rfftfreq(len(x), 1 / R)
    g = 1 / np.sqrt(1 + (f / hi) ** (2 * order))
    if lo:
        g *= 1 / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** (2 * order))
    return np.fft.irfft(np.fft.rfft(x) * g, len(x))


def unit(x):
    return x / (abs(x).max() + 1e-9)


def build(src, n):
    bank, back = FILES[n]
    ticks, length, top, low, drive, level = BANKS[bank]
    peak, size = ticks / 20, int(length * R)
    t = np.arange(size) / R
    rng = np.random.default_rng(700 + n)
    top *= (1, 1.05, .9)[n % 3]
    # Fast push into the pass, slower fall behind it: mass arriving, not a whip.
    fall = (length - peak) / 4.2
    env = np.where(t < peak, np.clip(t / peak, 0, 1) ** 2.6, np.exp(-np.maximum(t - peak, 0) / fall))
    # Sub drops in pitch as the head goes by.
    freq = low + (top - low) / (1 + np.exp((t - peak) / (.018 + .02 * peak)))
    sub = np.sin(2 * np.pi * np.cumsum(freq) / R) * env
    wind = unit(band(rng.standard_normal(size), 90, 330)) * env ** 1.15
    # The recording, slowed for a darker tone and stripped of its hiss.
    x, rate = sf.read(f"{src}/swing{n}.ogg")
    assert rate == R and x.ndim == 1
    slow = .62
    centre = np.argmax(np.convolve(x * x, np.ones(441), "same"))
    grit = np.interp(centre + (t - peak) * R * slow, np.arange(len(x)), x, left=0, right=0)
    grit = unit(band(grit, 90, 750, 3))
    y = .8 * sub + 1.05 * wind + .5 * grit
    # Saturation adds the harmonics that carry bass on small speakers.
    y = band(np.tanh(drive * y) / np.tanh(drive), 32, 1100, 3)
    edge = np.minimum(1, np.minimum(t / .004, (length - t) / .03))
    return unit(y * edge) * level * (.42 if back else 1)


if __name__ == "__main__":
    src, out = sys.argv[1:3]
    for n in range(len(FILES)):
        pcm = (np.clip(build(src, n), -1, 1) * 32767).astype("<i2").tobytes()
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(R), "-ac", "1", "-i", "-",
                        "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5", f"{out}/swing{n}.ogg"],
                       input=pcm, check=True)
