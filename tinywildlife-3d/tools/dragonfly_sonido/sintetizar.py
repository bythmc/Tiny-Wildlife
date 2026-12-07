#!/usr/bin/env python3
"""SINTETIZA la crepitacion de la libelula (LIBELULA_PROMPTS F4). No es una grabacion: es un placeholder, reemplazar por la final.

Uso (desde la carpeta tinywildlife-3d):
    python -I tools/dragonfly_sonido/sintetizar.py [--out RUTA]

Salida (por defecto src/main/resources/assets/tinywildlife/sounds/dragonfly/): dragonfly_clatter_1..3.ogg, mono, 44.1 kHz,
pico -10 dBFS. Cada una: 6 a 10 clics a ~50 Hz de repeticion (jitter +-15 % en el tiempo); cada clic es un estallido de ruido
filtrado en 3 a 5 kHz con caida exponencial de 4 ms, mas una resonancia debil a 400 Hz (ruido de banda angosta, no un seno).
Duracion 0.25 a 0.5 s. Misma idea que la crepitacion de alas del saltamontes (tools/grasshopper_sonido), sin scipy ni ffmpeg:
filtros por FFT con numpy y escritura de .ogg (Vorbis) con soundfile. Determinista (semillas fijas). No pude oirlos: ajustar de
oido las constantes.
"""
import argparse
from pathlib import Path

import numpy as np
import soundfile as sf

RATE = 44100
PEAK_DB = -10.0
FADE_EDGE_S = 0.004
CLICK_HZ = 50.0
CLICK_JITTER = 0.15
CLICK_TAU_S = 0.004
CLICK_BAND = (3000.0, 5000.0)
RESONANCE_HZ = 400.0
RESONANCE_WIDTH_HZ = 60.0
RESONANCE_GAIN = 0.25
VARIANTS = ((211, 7, 0.30), (223, 9, 0.42), (239, 10, 0.48))


def band(x: np.ndarray, low: float, high: float) -> np.ndarray:
    """Pasabanda por FFT con bordes suaves (coseno elevado de 200 Hz), sin fase rara: sirve para estallidos cortos."""
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(x.size, 1.0 / RATE)
    edge = 200.0
    up = np.clip((f - (low - edge)) / edge, 0.0, 1.0)
    down = np.clip(((high + edge) - f) / edge, 0.0, 1.0)
    mask = (0.5 - 0.5 * np.cos(np.pi * up)) * (0.5 - 0.5 * np.cos(np.pi * down))
    return np.fft.irfft(spec * mask, x.size)


def click(rng: np.random.Generator) -> np.ndarray:
    n = int(0.03 * RATE)
    t = np.arange(n) / RATE
    noise = band(rng.normal(size=n), *CLICK_BAND)
    env = np.exp(-t / CLICK_TAU_S) * np.minimum(t / 0.0003, 1.0)
    return noise * env


def clatter(seed: int, clicks: int, seconds: float) -> np.ndarray:
    rng = np.random.default_rng(seed)
    out = np.zeros(int(seconds * RATE))
    t = 0.01
    period = 1.0 / CLICK_HZ
    for _ in range(clicks):
        piece = click(rng) * rng.uniform(0.55, 1.0)
        a = int(t * RATE)
        if a >= out.size:
            break
        out[a:a + piece.size] += piece[: out.size - a]
        t += period * (1.0 + rng.uniform(-CLICK_JITTER, CLICK_JITTER))
    # Resonancia debil del torax a 400 Hz: el mismo tren filtrado en banda angosta (ruido coloreado, no seno).
    reso = band(out + 0.02 * rng.normal(size=out.size) * (np.abs(out) > 1e-4),
                RESONANCE_HZ - RESONANCE_WIDTH_HZ, RESONANCE_HZ + RESONANCE_WIDTH_HZ)
    out += RESONANCE_GAIN * reso * np.max(np.abs(out)) / max(np.max(np.abs(reso)), 1e-9)
    tail = np.minimum((out.size - np.arange(out.size)) / RATE / 0.05, 1.0)
    return out * tail


def normalize(x: np.ndarray) -> np.ndarray:
    return x * (10 ** (PEAK_DB / 20) / np.max(np.abs(x)))


def edge_fade(x: np.ndarray) -> np.ndarray:
    n = min(int(FADE_EDGE_S * RATE), x.size // 2)
    y = x.copy()
    ramp = np.linspace(0.0, 1.0, n)
    y[:n] *= ramp
    y[-n:] *= ramp[::-1]
    return y


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", default="src/main/resources/assets/tinywildlife/sounds/dragonfly")
    out = Path(parser.parse_args().out)
    out.mkdir(parents=True, exist_ok=True)
    for i, (seed, clicks, seconds) in enumerate(VARIANTS, start=1):
        x = edge_fade(normalize(clatter(seed, clicks, seconds)))
        path = out / f"dragonfly_clatter_{i}.ogg"
        sf.write(str(path), x.astype(np.float32), RATE, format="OGG", subtype="VORBIS")
        info = sf.info(str(path))
        print(f"{path}  {info.duration:.3f} s  {info.channels} canal  {info.samplerate} Hz  pico {20 * np.log10(np.max(np.abs(x))):.1f} dBFS")


if __name__ == "__main__":
    main()
