#!/usr/bin/env python3
"""SINTETIZA el salto y el aterrizaje del grillo de cueva (no son grabaciones): reemplazalos por grabaciones reales cuando las tengas.

Uso (desde tinywildlife-3d): python3 tools/cricket_sonido/sintetizar_cueva.py [--out RUTA]
Salida: sounds/cave_cricket/jump1..3.ogg y land1..2.ogg.
Respecto del grillo de campo: tono mas bajo (cuerpo mas pesado, sin pasto), el roce es de grava seca (granos sueltos, no hojas) y
cada golpe lleva un eco corto de roca. Determinista (semillas fijas). No pude oirlos al hacerlos: ajustar de oido las constantes.
"""
import argparse
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from preparar import RATE, edge_fade, normalize, write_ogg  # noqa: E402
from sintetizar import band, crackle, decay, lowpass, place  # noqa: E402

# Eco de roca: (retardo s, ganancia, corte del pasabajos Hz). Cada rebote pierde agudos.
ECHOES = ((0.034, 0.30, 3200.0), (0.071, 0.17, 2200.0), (0.118, 0.08, 1500.0))


def cave_echo(x: np.ndarray, tail_s: float) -> np.ndarray:
    out = np.zeros(x.size + int(tail_s * RATE))
    out[:x.size] += x
    for delay, gain, cutoff in ECHOES:
        place(out, lowpass(x, cutoff), delay, gain)
    return out


def gravel(rng: np.random.Generator, length_s: float, grains: int, low: float, high: float) -> np.ndarray:
    """Granos sueltos: clics cortos de tono y fuerza distintos, repartidos al azar (mas juntos al principio)."""
    out = np.zeros(int(length_s * RATE))
    for _ in range(grains):
        start = length_s * rng.random() ** 2
        n = int(rng.uniform(0.0008, 0.003) * RATE)
        centre = rng.uniform(low, high)
        grain = band(rng.normal(size=n + 200), centre * 0.7, min(centre * 1.4, RATE / 2 - 100))[:n] * np.hanning(n)
        place(out, grain, start, rng.uniform(0.15, 0.6))
    return out


def jump(seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    out = np.zeros(int(0.2 * RATE))
    # Tic del resorte, mas grave que el del campo: 1.2 a 4.5 kHz.
    n = int(0.003 * RATE)
    place(out, band(rng.normal(size=n + 200), 1200, 4500)[:n] * np.hanning(n), 0.004, 1.0)
    # Resonador del cuerpo: ~1.6 kHz, amortiguado un poco mas lento (cuerpo mas hueco).
    freq = 1600 * (1 + 0.12 * rng.uniform(-1, 1))
    n = int(0.06 * RATE)
    ring = np.sin(2 * np.pi * freq * np.arange(n) / RATE) * decay(n, 0.0005, 0.011)
    place(out, ring, 0.004, 0.5)
    # Granos de grava que se sueltan con el empuje.
    place(out, gravel(rng, 0.09, int(rng.integers(5, 9)), 1500, 4000), 0.007, 0.4)
    return cave_echo(out, 0.14)


def land(seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    out = np.zeros(int(0.17 * RATE))
    # Golpecito grave sobre piedra: de ~170 a ~85 Hz en 30 ms.
    n = int(0.07 * RATE)
    t = np.arange(n) / RATE
    start_hz = 170 * (1 + 0.1 * rng.uniform(-1, 1))
    sweep = start_hz * (1.0 - 0.5 * np.minimum(t / 0.03, 1.0))
    place(out, np.sin(2 * np.pi * np.cumsum(sweep) / RATE) * decay(n, 0.0008, 0.014), 0.0, 1.0)
    # Toque seco de roca: ruido grave que se corta en 20 ms.
    n = int(0.03 * RATE)
    place(out, lowpass(rng.normal(size=n + 200), 1300)[:n] * decay(n, 0.0005, 0.008), 0.0, 0.8)
    # Un par de granos que rebotan al asentarse.
    place(out, gravel(rng, 0.08, int(rng.integers(3, 6)), 1500, 3500), 0.01, 0.22)
    return cave_echo(out, 0.14)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", default="src/main/resources/assets/tinywildlife/sounds/cave_cricket")
    out = Path(parser.parse_args().out)
    out.mkdir(parents=True, exist_ok=True)
    for i, seed in enumerate((13, 29, 41), start=1):
        write_ogg(edge_fade(normalize(jump(seed))), out / f"jump{i}.ogg")
    for i, seed in enumerate((59, 83), start=1):
        write_ogg(edge_fade(normalize(land(seed))), out / f"land{i}.ogg")


if __name__ == "__main__":
    main()
