#!/usr/bin/env python3
"""SINTETIZA los sonidos del saltamontes (no son grabaciones): reemplazalos por grabaciones reales cuando las tengas.

Uso (desde la carpeta tinywildlife-3d):
    python3 tools/grasshopper_sonido/sintetizar.py [--out RUTA]

Salida (por defecto src/main/resources/assets/tinywildlife/sounds/grasshopper/):
- jump1..3.ogg: el empujon de las patas traseras (un "tic" seco, mas grave y blando que el del grillo) y bastante roce de pasto.
- land1..2.ogg: un golpe grave y corto de algo con mas masa que el grillo, un toque seco y un roce.
- wings1..2.ogg: la crepitacion de las alas al despegar: una tira irregular de chasquidos secos que acelera un poco, sobre un
  aleteo grave, con ataque corto y cola. Suena en los saltos que abren las alas.
Determinista (semillas fijas). No pude oirlos al hacerlos: ajustar de oido las constantes de arriba de cada funcion.
Usa las funciones de apoyo de tools/cricket_sonido (filtros, normalizado, escritura de .ogg con ffmpeg y libvorbis).
"""
import argparse
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "cricket_sonido"))
from preparar import RATE, edge_fade, normalize, write_ogg  # noqa: E402
from sintetizar import band, crackle, decay, lowpass, place  # noqa: E402


def jump(seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    out = np.zeros(int(0.30 * RATE))
    # Tic del resorte de la pata: ruido de 3 ms, mas grave que el del grillo.
    n = int(0.003 * RATE)
    click = band(rng.normal(size=n + 200), 1500, 5500)[:n] * np.hanning(n)
    place(out, click, 0.004, 1.0)
    # Resonador del cuerpo, mas grande: ~1.9 kHz.
    freq = 1900 * (1 + 0.12 * rng.uniform(-1, 1))
    n = int(0.06 * RATE)
    ring = np.sin(2 * np.pi * freq * np.arange(n) / RATE) * decay(n, 0.0005, 0.010)
    place(out, ring, 0.004, 0.40)
    # Roce de pasto seco y hojas: mas largo y granular.
    n = int(0.22 * RATE)
    rustle = band(rng.normal(size=n + 200), 900, 4500)[:n]
    rustle *= decay(n, 0.005, 0.055) * (0.30 + 0.70 * crackle(rng, n, 55))
    place(out, rustle, 0.006, 0.55)
    return out


def land(seed: int) -> np.ndarray:
    rng = np.random.default_rng(seed)
    out = np.zeros(int(0.22 * RATE))
    # Golpe grave: seno que baja de ~190 a ~90 Hz en 40 ms.
    n = int(0.08 * RATE)
    t = np.arange(n) / RATE
    start_hz = 190 * (1 + 0.1 * rng.uniform(-1, 1))
    sweep = start_hz * (1.0 - 0.55 * np.minimum(t / 0.04, 1.0))
    thump = np.sin(2 * np.pi * np.cumsum(sweep) / RATE) * decay(n, 0.001, 0.016)
    place(out, thump, 0.0, 1.0)
    n = int(0.035 * RATE)
    tap = lowpass(rng.normal(size=n + 200), 1400)[:n] * decay(n, 0.0006, 0.010)
    place(out, tap, 0.0, 0.9)
    n = int(0.12 * RATE)
    rustle = band(rng.normal(size=n + 200), 1200, 4500)[:n]
    rustle *= decay(n, 0.007, 0.030) * (0.3 + 0.7 * crackle(rng, n, 50))
    place(out, rustle, 0.015, 0.16)
    return out


def wings(seed: int, seconds: float) -> np.ndarray:
    """Crepitacion: chasquidos de 2 a 3 ms a un ritmo irregular que sube de ~26 a ~40 por segundo, sobre un aleteo grave."""
    rng = np.random.default_rng(seed)
    n_total = int(seconds * RATE)
    out = np.zeros(n_total)
    t = 0.02
    while t < seconds - 0.04:
        rate = 26 + 14 * (t / seconds)
        n = int(rng.uniform(0.002, 0.003) * RATE)
        burst = band(rng.normal(size=n + 200), 2000, 8000)[:n] * np.hanning(n)
        place(out, burst, t, rng.uniform(0.35, 1.0))
        t += rng.uniform(0.6, 1.4) / rate
    # Aleteo grave: ruido de 80 a 320 Hz modulado por el mismo ritmo.
    flutter = band(rng.normal(size=n_total + 200), 80, 320)[:n_total]
    flutter *= 0.25 + 0.75 * crackle(rng, n_total, 33)
    out += flutter * 0.18 * np.max(np.abs(out))
    attack = np.minimum(np.arange(n_total) / RATE / 0.03, 1.0)
    tail = np.minimum((n_total - np.arange(n_total)) / RATE / 0.14, 1.0)
    return out * attack * tail


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", default="src/main/resources/assets/tinywildlife/sounds/grasshopper")
    out = Path(parser.parse_args().out)
    for i, seed in enumerate((101, 113, 127), start=1):
        write_ogg(edge_fade(normalize(jump(seed))), out / f"jump{i}.ogg")
    for i, seed in enumerate((131, 149), start=1):
        write_ogg(edge_fade(normalize(land(seed))), out / f"land{i}.ogg")
    for i, (seed, seconds) in enumerate(((163, 0.62), (181, 0.80)), start=1):
        write_ogg(edge_fade(normalize(wings(seed, seconds))), out / f"wings{i}.ogg")


if __name__ == "__main__":
    main()
