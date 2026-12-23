#!/usr/bin/env python3
"""Synthese des sons de la montee de niveau (numpy), reprise du WebAudio de mod/docs/maquette-montee-niveau.html.

Ecrit sounds/rpg/montee_niveau.ogg (~4 s) et sounds/rpg/badge.ogg (< 1 s) : WAV mono puis ffmpeg (libvorbis).
Usage : python mod/tools/gen_sons_niveau.py   (ffmpeg dans le PATH). Deterministe (graine fixe).
"""
import subprocess
import sys
import tempfile
import wave
from pathlib import Path

import numpy as np

SR = 44100
DEST = Path(__file__).resolve().parent.parent / "src/main/resources/assets/interregne/sounds/rpg"


def tvec(dur):
    return np.arange(int(SR * dur)) / SR


def place(buf, sig, start):
    i = int(start * SR)
    n = min(len(sig), len(buf) - i)
    if n > 0:
        buf[i:i + n] += sig[:n]


def lowpass(x, fc):
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    spec *= 1 / np.sqrt(1 + (f / fc) ** 4)
    return np.fft.irfft(spec, len(x))


def osc(kind, freq, t):
    ph = 2 * np.pi * np.cumsum(np.broadcast_to(freq, t.shape)) / SR
    if kind == "sine":
        return np.sin(ph)
    if kind == "triangle":
        return 2 / np.pi * np.arcsin(np.sin(ph))
    return 2 * ((ph / (2 * np.pi)) % 1) - 1  # sawtooth


def exp_env(t, v0, dur, peak_t=0.008):
    """Attaque lineaire courte puis decroissance exponentielle vers 0,0008 (comme le WebAudio)."""
    dec = np.exp(np.log(0.0008) * np.clip((t - peak_t) / max(dur - peak_t, 1e-6), 0, 1))
    return np.where(t < peak_t, t / peak_t, dec) * v0


def echo(dry, wet, time=0.18, fb=0.28):
    """Ligne a retard avec retour : `wet` alimente la ligne, le resultat s'ajoute a `dry`."""
    d = int(time * SR)
    line = wet.copy()
    for i in range(d, len(line)):
        line[i] += line[i - d] * fb
    return dry + line


def noise_sweep(dur, f0, f1, q=3.0):
    """Bruit blanc passe dans un filtre a variables d'etat dont la frequence monte (exponentiellement)."""
    rng = np.random.default_rng(7)
    n = int(SR * dur)
    x = rng.uniform(-1, 1, n)
    fc = f0 * (f1 / f0) ** (np.arange(n) / n)
    out = np.empty(n)
    low = band = 0.0
    damp = 1 / q
    for i in range(n):
        f = 2 * np.sin(np.pi * fc[i] / SR)
        low += f * band
        high = x[i] - low - damp * band
        band += f * high
        out[i] = band
    return out / (np.max(np.abs(out)) + 1e-9)


def montee_niveau():
    total = 4.0
    t0 = 0.02
    hit = t0 + 0.7
    dry = np.zeros(int(SR * total))
    wet = np.zeros_like(dry)
    # 1. souffle montant pendant le remplissage
    tn = tvec(0.9)
    env = np.interp(tn, [0, 0.6, 0.8, 0.9], [0, 0.35, 0, 0])
    place(dry, noise_sweep(0.9, 300, 5000) * env, t0)
    # 2. impact grave
    tb = tvec(1.0)
    fb = 110 * (42 / 110) ** np.clip(tb / 0.6, 0, 1)
    gb = 0.9 * np.exp(np.log(0.001 / 0.9) * np.clip(tb / 0.9, 0, 1))
    gb[tb > 0.9] = 0
    place(dry, osc("sine", fb, tb) * gb, hit)
    # 3. arpege de cloches (do majeur montant) puis deux notes aigues
    for i, f in enumerate((523.25, 659.25, 783.99, 1046.5)):
        bell(dry, wet, f, hit + 0.05 + i * 0.09, 1.6, 0.22)
    bell(dry, wet, 1318.5, hit + 0.5, 2.2, 0.16)
    bell(dry, wet, 1567.98, hit + 0.5, 2.2, 0.12)
    # 4. nappe d'accord tenue, legerement desaccordee
    pad = np.zeros_like(dry)
    tp = tvec(3.3)
    genv = np.interp(tp, [0, 0.25, 1.6, 3.2, 3.3], [0, 0.025, 0.025, 0, 0])
    for f in (261.63, 329.63, 392, 523.25):
        for det in (-4, 4):
            place(pad, osc("saw", f * 2 ** (det / 1200), tp) * genv, hit)
    dry += lowpass(pad, 1400)
    out = echo(dry, wet) * 0.55
    fade = int(0.05 * SR)
    out[-fade:] *= np.linspace(1, 0, fade)
    return out


def bell(dry, wet, f, start, dur, v):
    t = tvec(dur)
    for k, m in enumerate((1, 2.01, 3.98)):
        d = dur / (k + 1)
        sig = osc("sine" if k else "triangle", f * m, t) * exp_env(t, v / (k + 1), d)
        sig[t > d] = 0
        place(dry, sig, start)
        place(wet, sig, start)


def badge():
    out = np.zeros(int(SR * 0.7))
    for i, f in enumerate((880, 1318.5)):
        t = tvec(0.45)
        sig = osc("triangle", f, t) * 0.15 * np.exp(np.log(0.001 / 0.15) * np.clip(t / 0.4, 0, 1))
        sig[t > 0.4] = 0
        place(out, sig, i * 0.06)
    fade = int(0.03 * SR)
    out[-fade:] *= np.linspace(1, 0, fade)
    return out


def ecrire(nom, sig):
    sig = np.clip(sig, -1, 1)
    with tempfile.TemporaryDirectory() as tmp:
        wav = Path(tmp) / (nom + ".wav")
        with wave.open(str(wav), "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes((sig * 32767).astype("<i2").tobytes())
        DEST.mkdir(parents=True, exist_ok=True)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "5",
                        str(DEST / (nom + ".ogg"))], check=True)
    print("ecrit", DEST / (nom + ".ogg"), round(len(sig) / SR, 2), "s")


if __name__ == "__main__":
    ecrire("montee_niveau", montee_niveau())
    ecrire("badge", badge())
    sys.exit(0)
