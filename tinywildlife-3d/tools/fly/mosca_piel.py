"""Detalle de piel de la mosca: rayas del torax, bandas y manchas del abdomen, cerdas, tablero y borde de ataque del ala.

Trabaja sobre las pieles en luminancia (112 x 48: 8 sectores de 14 texels por 4 tramos de 12), antes de la rampa de grises.
Mapeo: el sector k cubre k * 45 grados desde el dorso hacia la derecha, asi que el eje del dorso es la costura entre el sector 7
y el sector 0 (angulo 0) y los flancos estan en +-90. Las filas van del frente hacia atras. El color lo pone el tinte por zona al dibujar.
"""
import numpy as np

SECTORS = 8
SECTOR_W = 14
CELL_H = 12
SEGMENTS = 4
ROWS = SEGMENTS * CELL_H
COLS = SECTORS * SECTOR_W


def _smooth(edge0, edge1, x):
    t = np.clip((x - edge0) / (edge1 - edge0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def _grids():
    """Angulo (-180..180, 0 = dorso) y fila de cada texel de la piel."""
    x = np.arange(COLS)
    angle = (x // SECTOR_W) * 45.0 + ((x % SECTOR_W) + 0.5) * 45.0 / SECTOR_W
    angle = (angle + 180.0) % 360.0 - 180.0
    a = np.broadcast_to(angle[None, :], (ROWS, COLS))
    r = np.broadcast_to(np.arange(ROWS)[:, None], (ROWS, COLS)).astype(float)
    return a, r


def _bristles(skin, seed, probability, tone=0.42):
    """Puntos oscuros sueltos (cerdas) donde probability (por texel) lo pide."""
    rng = np.random.default_rng(seed)
    hit = rng.random(skin.shape) < probability
    return np.where(hit, skin * tone, skin)


def head(skin, seed):
    a, _ = _grids()
    return _bristles(skin, seed + 101, 0.015 * (1.0 - _smooth(100.0, 140.0, np.abs(a))))


def thorax(skin, seed):
    """Cuatro rayas longitudinales oscuras en el dorso (dos a cada lado del eje), que se afinan hacia atras; cerdas y una mancha clara en cada flanco."""
    a, r = _grids()
    mag = np.abs(a)
    stripe = np.zeros_like(skin)
    for center, width in ((6.5, 3.2), (21.0, 3.6)):
        stripe = np.maximum(stripe, np.exp(-((mag - center) / width) ** 2))
    fade = 1.0 - 0.55 * _smooth(30.0, 48.0, r)
    skin = skin * (1.0 - 0.58 * stripe * fade)
    for side in (-1.0, 1.0):
        spot = np.exp(-((a - side * 95.0) / 12.0) ** 2 - ((r - 22.0) / 4.5) ** 2)
        skin = skin * (1.0 + 0.30 * spot)
    return _bristles(skin, seed + 102, 0.016 * (1.0 - _smooth(110.0, 150.0, mag)))


def abdomen(skin, seed):
    """Bandas alternadas: claras al frente de cada segmento y oscuras hacia su borde trasero (con el borde mas marcado), manchas claras en los flancos y cerdas en el borde."""
    a, r = _grids()
    mag = np.abs(a)
    phase = ((r % CELL_H) + 0.5) / CELL_H
    dark = _smooth(0.50, 0.72, phase)
    seam = _smooth(0.82, 0.96, phase)
    lateral = 1.0 - _smooth(110.0, 150.0, mag)
    factor = 1.10 - 0.50 * dark - 0.15 * seam
    skin = skin * (1.0 + (factor - 1.0) * lateral)
    for side in (-1.0, 1.0):
        for row in (18.0, 30.0):
            spot = np.exp(-((a - side * 88.0) / 11.0) ** 2 - ((r - row) / 3.0) ** 2)
            skin = skin * (1.0 + 0.38 * spot)
    return _bristles(skin, seed + 103, lateral * (0.006 + 0.045 * dark))


def checker(skin, seed):
    """Abdomen de tablero (mosca de la carne): cuadros alineados con los sectores (7 columnas x 6 filas: 2 por sector, 2 por tramo), con borde suave entre claros y oscuros, que se apagan hacia el vientre."""
    a, r = _grids()
    cols = np.broadcast_to(np.arange(COLS)[None, :], (ROWS, COLS)).astype(float)
    wave = np.sin(np.pi * (cols + 0.5) / 7.0) * np.sin(np.pi * (r + 0.5) / 6.0)
    blend = _smooth(-0.30, 0.30, wave)
    lateral = 1.0 - _smooth(110.0, 150.0, np.abs(a))
    factor = 0.66 + (1.08 - 0.66) * blend
    skin = skin * (1.0 + (factor - 1.0) * lateral)
    return _bristles(skin, seed + 104, lateral * 0.003)


def darken_leading_edge(wing, rows=3, tone=0.55, alpha=200):
    """Borde de ataque (arriba en la hoja): en cada columna, las primeras filas del ala quedan mas oscuras y opacas."""
    out = wing.copy()
    for x in range(out.shape[1]):
        solid = np.nonzero(out[:, x, 3] > 0)[0]
        if solid.size == 0:
            continue
        for y in range(int(solid[0]), min(int(solid[0]) + rows, out.shape[0])):
            if out[y, x, 3] > 0:
                out[y, x, :3] = np.round(out[y, x, :3] * tone).astype(np.uint8)
                out[y, x, 3] = max(int(out[y, x, 3]), alpha)
    return out
