#!/usr/bin/env python3
"""Contraste y patron del atlas del grillo (piel del cuerpo, elitros, patas) a partir de salida/cricket_base.png -> cricket.png.

Uso (desde tinywildlife-3d): python3 -I tools/cricket/grillo_colores.py
Idempotente: siempre parte de salida/cricket_base.png (el atlas de grillo_construir.py). Si se regenera el atlas con grillo_construir.py,
copiarlo a salida/cricket_base.png antes de correr esto. Los tintes del JSON asumen el gris medio que deja GAMMA (ver cricket.json).
"""
import os

import numpy as np
from PIL import Image, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(HERE, "salida", "cricket_base.png")
OUT = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "tinywildlife", "textures", "entity", "cricket.png")

GAMMA = 1.25          # oscurece sombras y medios tonos; las luces casi no se tocan
SHARPEN = 0.9         # realce de detalle: venas de elitros, costuras y lineas del abdomen
BAND_PERIOD = 8       # filas por segmento del abdomen en la piel
BAND_DARK = 0.80      # factor de las bandas oscuras
SEAM_DARK = 0.68      # factor de la costura entre segmentos
RIM_LIGHT = 1.22      # borde claro del pronoto (primeras filas de la piel del torax)
ELYTRON_EDGE = 0.72   # borde inferior del elitro
SEED = 20261104

HEAD_SKIN = (0, 0, 112, 48)
THORAX_SKIN = (0, 52, 112, 48)
ABD_SKIN = (0, 104, 112, 48)
ELYTRON = (116, 62, 84, 18)
FLANK = (116, 82, 84, 8)
# Sin tocar: ojos y brillo del ojo (no toman el tinte del individuo).
KEEP = [(148, 0, 16, 16), (166, 0, 8, 8)]
# Punta redonda del elitro: el recorte alfa de la placa (84 x 18, raiz a la izquierda, sutura arriba) sigue un cuarto de elipse de
# TIP_COLS columnas de profundidad que arranca TIP_INNER filas abajo de la sutura; el flanco baja siguiendo ese borde.
TIP_COLS = 18
TIP_INNER = 3
FLANK_SLOPE = 3       # columnas que retrocede el flanco por fila
BELLY = (40, 73)      # columnas de la piel que son vientre (ruido): sin bandas ni borde


def box(a, rect):
    x, y, w, h = rect
    return a[y:y + h, x:x + w]


def main():
    img = Image.open(BASE).convert("RGBA")
    arr = np.array(img).astype(float)
    alpha = arr[..., 3]
    gray = arr[..., 0].copy()
    keep = np.zeros(gray.shape, bool)
    for rect in KEEP:
        x, y, w, h = rect
        keep[y:y + h, x:x + w] = True
    opaque = (alpha > 0) & ~keep

    blur = np.array(Image.fromarray(gray.astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.0))).astype(float)
    out = 255.0 * (np.clip(gray, 0, 255) / 255.0) ** GAMMA
    blur_g = 255.0 * (blur / 255.0) ** GAMMA
    out = out + SHARPEN * (out - blur_g)

    rng = np.random.default_rng(SEED)
    # Abdomen: bandas claras y oscuras por segmento, con costura; solo en el dorso.
    x0, y0, w, h = ABD_SKIN
    rows = np.arange(h)
    jitter = rng.uniform(-0.04, 0.04, h // BAND_PERIOD + 2)
    seg = rows // BAND_PERIOD
    factor = np.where(seg % 2 == 0, 1.0, BAND_DARK) + jitter[seg]
    factor = np.where(rows % BAND_PERIOD == 0, SEAM_DARK, factor)
    cols = np.ones(w)
    cols[BELLY[0]:BELLY[1]] = 0.0
    weight = np.outer(np.ones(h), cols)
    region = out[y0:y0 + h, x0:x0 + w]
    region *= 1.0 - weight * (1.0 - factor[:, None])
    # Pronoto: borde claro en las primeras filas de la piel del torax (solo dorso).
    x1, y1, w1, _ = THORAX_SKIN
    for row, gain in ((0, RIM_LIGHT), (1, RIM_LIGHT), (2, 1.0 + (RIM_LIGHT - 1.0) * 0.5)):
        seg_row = out[y1 + row, x1:x1 + w1]
        seg_row[:BELLY[0]] *= gain
        seg_row[BELLY[1]:] *= gain
    # Elitros: borde inferior mas oscuro (donde se apoyan sobre el cuerpo).
    ex, ey, ew, eh = ELYTRON
    out[ey + eh - 2:ey + eh, ex:ex + ew] *= ELYTRON_EDGE

    # Punta redonda: alfa 0 fuera de la elipse (placa) y del borde inclinado (flanco).
    ex, ey, ew, eh = ELYTRON
    for row in range(eh):
        t = max(0.0, (row - TIP_INNER) / (eh - 1 - TIP_INNER))
        last = ew - 1 - TIP_COLS * (1.0 - np.sqrt(max(0.0, 1.0 - t * t)))
        if row < TIP_INNER:
            last -= 2.0 * (1.0 - row / TIP_INNER)
        arr[ey + row, ex + int(round(last)) + 1:ex + ew, 3] = 0
    fx, fy, fw, fh = FLANK
    edge = ew - 1 - TIP_COLS
    for row in range(fh):
        arr[fy + row, fx + edge - FLANK_SLOPE * row + 1:fx + fw, 3] = 0
    alpha = arr[..., 3]
    opaque = (alpha > 0) & ~keep
    result = np.where(opaque, np.clip(out, 0, 255), arr[..., 0])
    arr[..., 0] = arr[..., 1] = arr[..., 2] = result
    Image.fromarray(arr.round().astype(np.uint8), "RGBA").save(OUT)
    for name, rect in (("cabeza", HEAD_SKIN), ("torax", THORAX_SKIN), ("abdomen", ABD_SKIN), ("elitro", ELYTRON), ("flanco", FLANK)):
        sub = box(arr[..., 0], rect)[box(alpha, rect) > 0]
        print(f"{name}: gris medio {sub.mean() / 255.0:.2f}")


if __name__ == "__main__":
    main()
