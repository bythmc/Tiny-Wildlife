#!/usr/bin/env python3
"""Prepara las grabaciones del grillo para el mod: filtrado, recorte, normalizacion, bucle sin costura y .ogg mono.

Uso:
    python3 tools/cricket_sonido/preparar.py --song canto.mp3 [--jump salto.wav] [--land aterrizaje.wav] [--out RUTA]

Cualquier formato que lea ffmpeg (necesita ffmpeg con libvorbis). Salida (por defecto src/main/resources/assets/tinywildlife/sounds/cricket/):
    song_loop.ogg  Bucle de CHIRP_S segundos con TRES chirridos y una pausa, sacado de una tira regular de chirridos de la grabacion.
                   Dura exacto CHIRP_S, igual que HopperState.CHIRP_TICKS (24 ticks): asi los pulsos del sonido caen donde los
                   elitros vibran. El script imprime las constantes de pulso de HopperState medidas sobre el bucle final.
    jump.ogg, land.ogg  Disparos sueltos, recortados al sonido.
No sintetiza nada: eso lo hace sintetizar.py, aparte y avisando.
"""
import argparse
import subprocess
import sys
from pathlib import Path

import numpy as np
from scipy.signal import butter, hilbert, sosfiltfilt

RATE = 44100
PEAK_DB = -3.0
TRIM_DB = -45.0
TRIM_MARGIN_S = 0.02
FADE_EDGE_S = 0.004
TICK_S = 0.05

# Canto: banda del chirrido del grillo (quita el zumbido grave y el soplido agudo).
SONG_BAND_HZ = (2200.0, 10000.0)
CHIRP_S = 1.2
PULSES = 3
PRE_ROLL_S = 0.06
LOOP_CROSSFADE_S = 0.02
GAP_PIECE_CROSSFADE_S = 0.01
GAP_EDGE_S = 0.02
GAP_PIECE_S = 0.05
# Una pausa del bucle tiene que quedar al menos tan por debajo del pico (dB).
GAP_MAX_DB = -15.0
# Cada chirrido arranca con un adelanto corto antes del cuerpo y termina con una cola: ambos cuentan como del chirrido.
PRECURSOR_S = 0.09
RING_DOWN_S = 0.05
# El corte despues del tercer chirrido deja la cola y nada del adelanto del cuarto.
TAIL_S = 0.04
MIN_BURST_S = 0.12
SPACING_RANGE_S = (0.2, 0.6)
ENV_WINDOW_S = 0.005
ON_THRESHOLD = 0.55
OFF_THRESHOLD = 0.35


def decode(path: Path) -> np.ndarray:
    """Mono, 44100 Hz, float64, sin continua."""
    cmd = ["ffmpeg", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"]
    raw = subprocess.run(cmd, check=True, capture_output=True).stdout
    x = np.frombuffer(raw, dtype="<f4").astype(np.float64)
    if x.size == 0:
        sys.exit(f"{path}: sin audio")
    return x - x.mean()


def trim(x: np.ndarray) -> np.ndarray:
    peak = np.max(np.abs(x))
    if peak <= 0:
        sys.exit("silencio total")
    loud = np.flatnonzero(np.abs(x) > peak * 10 ** (TRIM_DB / 20))
    margin = int(TRIM_MARGIN_S * RATE)
    return x[max(0, loud[0] - margin): min(x.size, loud[-1] + margin + 1)]


def normalize(x: np.ndarray) -> np.ndarray:
    return x * (10 ** (PEAK_DB / 20) / np.max(np.abs(x)))


def edge_fade(x: np.ndarray) -> np.ndarray:
    n = min(int(FADE_EDGE_S * RATE), x.size // 2)
    ramp = np.linspace(0.0, 1.0, n)
    y = x.copy()
    y[:n] *= ramp
    y[-n:] *= ramp[::-1]
    return y


def envelope(x: np.ndarray) -> np.ndarray:
    """Envolvente por ventanas de ENV_WINDOW_S, suavizada (un valor cada ENV_WINDOW_S)."""
    w = int(ENV_WINDOW_S * RATE)
    n = x.size // w
    e = np.abs(hilbert(x))[: n * w].reshape(n, w).mean(axis=1)
    return np.convolve(e, np.ones(3) / 3, mode="same")


def find_bursts(x: np.ndarray):
    """Lista de (inicio, fin) en segundos de cada chirrido."""
    e = envelope(x)
    ref = np.percentile(e, 90)
    bursts, on, start = [], False, 0
    for i, value in enumerate(e):
        if not on and value > ON_THRESHOLD * ref:
            on, start = True, i
        elif on and value < OFF_THRESHOLD * ref:
            on = False
            if (i - start) * ENV_WINDOW_S >= MIN_BURST_S:
                bursts.append((start * ENV_WINDOW_S, i * ENV_WINDOW_S))
    return bursts


def triplets(bursts, x: np.ndarray):
    """Grupos de tres chirridos seguidos (mas un cuarto que marca el final), del mas parejo en espaciado y fuerza al menos."""
    found = []
    for i in range(len(bursts) - PULSES):
        group = bursts[i:i + PULSES + 1]
        onsets = [b[0] for b in group]
        spacings = np.diff(onsets)
        if spacings.min() < SPACING_RANGE_S[0] or spacings.max() > SPACING_RANGE_S[1]:
            continue
        levels = [np.sqrt(np.mean(x[int(a * RATE):int(b * RATE)] ** 2)) for a, b in group]
        found.append((np.ptp(spacings) / spacings.mean() + np.ptp(levels) / np.mean(levels), group))
    if not found:
        sys.exit("no se encontraron tres chirridos regulares seguidos en la grabacion")
    found.sort(key=lambda item: item[0])
    return [group for _, group in found]


def gap_filler(x: np.ndarray, gap: tuple, length: int) -> np.ndarray:
    """Relleno de pausa hecho con el fondo de la propia grabacion (una pausa real), repetido con cruces y en espejo."""
    a = int((gap[0] + GAP_EDGE_S) * RATE)
    b = int((gap[1] - GAP_EDGE_S) * RATE)
    size = int(GAP_PIECE_S * RATE)
    if b - a < size:
        raise ValueError("la pausa entre chirridos es demasiado corta para sacar el fondo")
    levels = [np.sqrt(np.mean(x[i:i + size] ** 2)) for i in range(a, b - size + 1, 32)]
    start = a + 32 * int(np.argmin(levels))
    piece = x[start:start + size]
    xf = min(int(GAP_PIECE_CROSSFADE_S * RATE), piece.size // 3)
    t = np.linspace(0.0, np.pi / 2, xf)
    out = piece.copy()
    flip = True
    while out.size < length + xf:
        nxt = piece[::-1] if flip else piece
        flip = not flip
        blended = out[-xf:] * np.cos(t) + nxt[:xf] * np.sin(t)
        out = np.concatenate([out[:-xf], blended, nxt[xf:]])
    return out[:length]


def make_loop(x: np.ndarray, crossfade_s: float) -> np.ndarray:
    """El final se mezcla con el principio (igual potencia): la ultima muestra enlaza con la primera sin salto."""
    xf = min(int(crossfade_s * RATE), x.size // 4)
    t = np.linspace(0.0, np.pi / 2, xf)
    out = x[: x.size - xf].copy()
    out[:xf] = x[:xf] * np.sin(t) + x[x.size - xf:] * np.cos(t)
    return out


def loud_gap_db(loop: np.ndarray) -> float:
    """Nivel mas alto (dB respecto del pico) fuera de los tres chirridos del bucle, con un margen en cada borde."""
    e = envelope(loop)
    ref = e.max()
    bursts = find_bursts(loop)[:PULSES]
    mask = np.ones(e.size, dtype=bool)
    for a, b in bursts:
        mask[max(0, int((a - PRECURSOR_S) / ENV_WINDOW_S)):int((b + RING_DOWN_S) / ENV_WINDOW_S) + 1] = False
    edge = int(0.03 / ENV_WINDOW_S)
    mask[:edge] = False
    mask[-edge:] = False
    return 20 * np.log10(e[mask].max() / ref + 1e-9) if mask.any() else -99.0


def build_song_loop(x: np.ndarray) -> np.ndarray:
    sos = butter(4, SONG_BAND_HZ, btype="band", fs=RATE, output="sos")
    y = sosfiltfilt(sos, x)
    for group in triplets(find_bursts(y), y):
        try:
            loop = loop_from(y, group)
        except ValueError:
            continue
        level = loud_gap_db(loop)
        if level < GAP_MAX_DB:
            print(f"grupo elegido a los {group[0][0]:.2f} s; pausas hasta {level:.0f} dB del pico")
            return loop
    sys.exit(f"ningun grupo de tres chirridos deja las pausas por debajo de {GAP_MAX_DB:.0f} dB")


def loop_from(y: np.ndarray, group) -> np.ndarray:
    onsets = [b[0] for b in group]
    period = float(np.mean(np.diff(onsets)))
    total = int(round(CHIRP_S * RATE))
    start = int((onsets[0] - PRE_ROLL_S) * RATE)
    end = int((group[PULSES - 1][1] + TAIL_S) * RATE)
    run = end - start
    if run >= total - int(0.1 * RATE):
        raise ValueError(f"tres chirridos de {PULSES * period:.2f} s no dejan lugar a la pausa en {CHIRP_S} s")
    segment = y[start:end].copy()
    xf = int(LOOP_CROSSFADE_S * RATE)
    n = int(GAP_PIECE_CROSSFADE_S * RATE)
    filler = gap_filler(y, (group[0][1], group[1][0]), total + xf - run + n)
    t = np.linspace(0.0, np.pi / 2, n)
    segment[-n:] = segment[-n:] * np.cos(t) + filler[:n] * np.sin(t)
    loop = np.concatenate([segment, filler[n:]])
    return make_loop(loop, LOOP_CROSSFADE_S)


def seam_report(x: np.ndarray) -> str:
    jump = abs(x[0] - x[-1])
    typical = np.mean(np.abs(np.diff(x))) + 1e-12
    return f"salto en la costura {jump:.5f} (paso tipico {typical:.5f}): " + ("ok" if jump < 6 * typical else "REVISAR")


def pulse_constants(loop: np.ndarray) -> None:
    """Mide los chirridos del bucle final y los imprime como constantes de HopperState (en ticks)."""
    bursts = find_bursts(loop)[:PULSES]
    if len(bursts) < PULSES:
        print("AVISO: no se pudieron medir los pulsos del bucle final")
        return
    onsets = np.array([b[0] for b in bursts])
    ons = np.array([b[1] - b[0] for b in bursts])
    print("Constantes para HopperState (ticks de 0.05 s):")
    print(f"  PULSE_OFFSET_TICKS = {onsets[0] / TICK_S:.2f}f;  PULSE_TICKS = {np.mean(np.diff(onsets)) / TICK_S:.2f}f;"
          f"  PULSE_ON_TICKS = {ons.mean() / TICK_S:.2f}f;  CHIRP_TICKS = {loop.size / RATE / TICK_S:.2f}f")


def write_ogg(x: np.ndarray, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    pcm = np.clip(x, -1.0, 1.0).astype("<f4").tobytes()
    cmd = ["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-",
           "-c:a", "libvorbis", "-q:a", "5", str(path)]
    subprocess.run(cmd, input=pcm, check=True)
    print(f"{path}  {x.size / RATE:.3f} s")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--song")
    parser.add_argument("--jump")
    parser.add_argument("--land")
    parser.add_argument("--out", default="src/main/resources/assets/tinywildlife/sounds/cricket")
    args = parser.parse_args()
    if not (args.song or args.jump or args.land):
        parser.error("pasa al menos una grabacion")
    out = Path(args.out)
    if args.song:
        loop = normalize(build_song_loop(decode(Path(args.song))))
        print("canto:", seam_report(loop))
        pulse_constants(loop)
        write_ogg(loop, out / "song_loop.ogg")
    for name, source in (("jump", args.jump), ("land", args.land)):
        if source:
            write_ogg(edge_fade(normalize(trim(decode(Path(source))))), out / f"{name}.ogg")


if __name__ == "__main__":
    main()
