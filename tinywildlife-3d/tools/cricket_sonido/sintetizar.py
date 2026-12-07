#!/usr/bin/env python3
"""SINTETIZA el salto y el aterrizaje del grillo (no son grabaciones): reemplazalos por grabaciones reales cuando las tengas.

Uso (desde la carpeta tinywildlife-3d):
    python3 tools/cricket_sonido/sintetizar.py [--out RUTA]

Salida: jump1..3.ogg y land1..2.ogg (variantes; el juego elige una al azar y ademas varia el tono).
- Salto: el "tic" seco del resorte de las patas traseras al soltarse, un resonador corto del cuerpo y el roce de las patas con el pasto.
- Aterrizaje: un golpecito grave y corto (poca masa), un toque seco y un roce breve.
El sonido es determinista (semillas fijas). No pude oirlos al hacerlos: ajustar de oido las constantes de arriba de cada funcion.
"""
import argparse
import sys
from pathlib import Path

import numpy as np
from scipy.signal import butter, sosfilt

sys.path.insert(0, str(Path(__file__).resolve().parent))
from preparar import RATE, edge_fade, normalize, write_ogg  # noqa: E402


def band(x: np.ndarray, low: float, high: float) -> np.ndarray:
    return sosfilt(butter(4, [low, high], btype="band", fs=RATE, output="sos"), x)


def lowpass(x: np.ndarray, cutoff: float) -> np.ndarray:
    return sosfilt(butter(4, cutoff, btype="low", fs=RATE, output="sos"), x)


def decay(n: int, attack_s: float, tau_s: float) -> np.ndarray:
    t = np.arange(n) / RATE
    attack = np.minimum(t / max(attack_s, 1e-6), 1.0)
    return attack * np.exp(-t / tau_s)


def crackle(rng: np.random.Generator, n: int, rate_hz: float) -> np.ndarray:
    """Modulacion irregular y rapida (0 a 1): vuelve granular el ruido, como hojas y pasto."""
    m = lowpass(rng.normal(size=n), rate_hz)
    m = (m - m.min()) / (m.max() - m.min() + 1e-12)
    return m ** 1.5


def place(canvas: np.ndarray, piece: np.ndarray, start_s: float, gain: float) -> None:
    a = int(start_s * RATE)
    canvas[a:a + piece.size] += piece[: canvas.size - a] * gain


def jump(seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    out = np.zeros(int(0.22 * RATE))
    # Tic del resorte: ruido agudo de 2.5 ms.
    n = int(0.0025 * RATE)
    click = band(rng.normal(size=n + 200), 2000, 7000)[:n] * np.hanning(n)
    place(out, click, 0.004, 1.0)
    # Resonador del cuerpo: seno amortiguado de unos 2.4 kHz (cambia un poco con cada variante).
    freq = 2400 * (1 + 0.12 * rng.uniform(-1, 1))
    n = int(0.05 * RATE)
    ring = np.sin(2 * np.pi * freq * np.arange(n) / RATE) * decay(n, 0.0004, 0.008)
    place(out, ring, 0.004, 0.45)
    # Roce de las patas con el pasto: ruido de banda media, granular, que se apaga rapido.
    n = int(0.13 * RATE)
    rustle = band(rng.normal(size=n + 200), 1200, 6000)[:n]
    rustle *= decay(n, 0.004, 0.035) * (0.35 + 0.65 * crackle(rng, n, 70))
    place(out, rustle, 0.006, 0.35)
    return out


def land(seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    out = np.zeros(int(0.18 * RATE))
    # Golpecito grave: seno que baja de ~230 a ~110 Hz en 30 ms.
    n = int(0.06 * RATE)
    t = np.arange(n) / RATE
    start_hz = 230 * (1 + 0.1 * rng.uniform(-1, 1))
    sweep = start_hz * (1.0 - 0.55 * np.minimum(t / 0.03, 1.0))
    thump = np.sin(2 * np.pi * np.cumsum(sweep) / RATE) * decay(n, 0.0008, 0.012)
    place(out, thump, 0.0, 1.0)
    # Toque seco: ruido grave que se corta en 20 ms.
    n = int(0.03 * RATE)
    tap = lowpass(rng.normal(size=n + 200), 1600)[:n] * decay(n, 0.0005, 0.008)
    place(out, tap, 0.0, 0.9)
    # Roce breve al asentarse las patas.
    n = int(0.09 * RATE)
    rustle = band(rng.normal(size=n + 200), 1500, 5000)[:n]
    rustle *= decay(n, 0.006, 0.025) * (0.3 + 0.7 * crackle(rng, n, 60))
    place(out, rustle, 0.012, 0.12)
    return out


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", default="src/main/resources/assets/tinywildlife/sounds/cricket")
    out = Path(parser.parse_args().out)
    for i, seed in enumerate((11, 23, 37), start=1):
        write_ogg(edge_fade(normalize(jump(seed))), out / f"jump{i}.ogg")
    for i, seed in enumerate((53, 71), start=1):
        write_ogg(edge_fade(normalize(land(seed))), out / f"land{i}.ogg")


if __name__ == "__main__":
    main()
