#!/usr/bin/env python3
"""Atlas del grillo de cueva (cave_cricket.png) a partir de salida/cricket_base.png: mismas zonas que el grillo de campo, otra piel.

Uso (desde tinywildlife-3d): python3 -I tools/cricket/cueva_colores.py
Idempotente y determinista (SEED). Cambios sobre la base: sin elitros (alfa 0), manchas pardas irregulares y simetricas en cabeza,
torax y abdomen (el color lo ponen los tintes de cave_cricket.json, esto solo oscurece), vientre liso y claro, bandas suaves en el
abdomen, y anillos oscuros en tibias, femures y tarsos. Cada piel se lleva a mediana MEDIAN (gris) en el dorso sin manchas: los tintes
del JSON = color objetivo / MEDIAN. Imprime los grises medios.
"""
import os

import numpy as np
from PIL import Image, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(HERE, "salida", "cricket_base.png")
OUT = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "tinywildlife", "textures", "entity", "cave_cricket.png")

SEED = 20261106
MEDIAN = 0.80          # gris de las zonas sin mancha (el tinte lo divide)
SHARPEN = 0.7
BELLY = (40, 73)       # columnas de la piel que son vientre (ruido)
BELLY_GRAY = 0.92      # el vientre queda liso y claro
BLOTCH = 0.52          # factor de las manchas grandes
HALO = 0.78            # borde claro-medio alrededor de cada mancha grande
SPOT = 0.70            # factor de las manchas chicas
BAND_PERIOD = 8        # filas por segmento del abdomen
BAND_DARK = 0.90
SEAM_DARK = 0.78

HEAD_SKIN = (0, 0, 112, 48)
THORAX_SKIN = (0, 52, 112, 48)
ABD_SKIN = (0, 104, 112, 48)
ELYTRA = [(116, 62, 84, 18), (116, 82, 84, 8)]
KEEP = [(148, 0, 16, 16), (166, 0, 8, 8)]        # ojo y brillo: sin tocar
CAPS = [(116, 0, 28, 28), (116, 30, 28, 28)]     # tapas: sin tocar
# Patas: (rect, periodo de anillo, ancho del anillo oscuro, factor, desfase)
LEGS = {
    "hind_femur": ((0, 158, 48, 12), 14, 4, 0.60, 6),
    "hind_tibia": ((0, 172, 46, 11), 9, 3, 0.55, 3),
    "hind_tarsus": ((0, 185, 22, 5), 7, 2, 0.60, 2),
    "mid_femur": ((52, 158, 26, 7), 10, 3, 0.62, 4),
    "mid_lower": ((52, 167, 38, 7), 9, 3, 0.55, 3),
    "front_femur": ((52, 176, 26, 8), 10, 3, 0.62, 4),
    "front_lower": ((52, 186, 38, 8), 9, 3, 0.55, 3),
}


def box(a, rect):
    x, y, w, h = rect
    return a[y:y + h, x:x + w]


def smooth_noise(rng, h, w, cells_y, cells_x, mirror):
    """Ruido de valor bilineal h x w; con mirror, simetrico respecto del centro de las columnas (mas un poco de asimetria)."""
    grid = rng.random((cells_y + 1, cells_x + 1))
    if mirror:
        grid = 0.5 * (grid + grid[:, ::-1]) * 0.85 + 0.15 * rng.random(grid.shape)
    ys = np.linspace(0, cells_y, h)
    xs = np.linspace(0, cells_x, w)
    y0 = np.minimum(ys.astype(int), cells_y - 1)
    x0 = np.minimum(xs.astype(int), cells_x - 1)
    fy = (ys - y0)[:, None]
    fx = (xs - x0)[None, :]
    g = grid
    top = g[y0][:, x0] * (1 - fx) + g[y0][:, x0 + 1] * fx
    bot = g[y0 + 1][:, x0] * (1 - fx) + g[y0 + 1][:, x0 + 1] * fx
    return top * (1 - fy) + bot * fy


def level(region, mask, target):
    """Gamma que lleva la mediana de region[mask] a target (0..1); conserva los extremos 0 y 255."""
    med = np.median(region[mask]) / 255.0
    med = min(max(med, 0.05), 0.95)
    g = np.log(target) / np.log(med)
    return 255.0 * (np.clip(region, 0, 255) / 255.0) ** g


def main():
    rng = np.random.default_rng(SEED)
    img = Image.open(BASE).convert("RGBA")
    arr = np.array(img).astype(float)
    alpha = arr[..., 3]
    gray = arr[..., 0].copy()
    blur = np.array(Image.fromarray(gray.astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.0))).astype(float)
    out = gray + SHARPEN * (gray - blur)

    for rect in ELYTRA:
        x, y, w, h = rect
        arr[y:y + h, x:x + w, 3] = 0

    stats = {}
    for name, rect in (("cabeza", HEAD_SKIN), ("torax", THORAX_SKIN), ("abdomen", ABD_SKIN)):
        x, y, w, h = rect
        region = out[y:y + h, x:x + w]
        dorsal = np.ones((h, w), bool)
        dorsal[:, BELLY[0]:BELLY[1]] = False
        region[:] = level(region, dorsal & (alpha[y:y + h, x:x + w] > 0), MEDIAN)
        # Manchas: grandes (parches) y chicas (puntos), simetricas; mas densas en torax y abdomen.
        big = smooth_noise(rng, h, w, 8, 18, True)
        small = smooth_noise(rng, h, w, 16, 36, True)
        thr_big = 0.56 if name != "cabeza" else 0.66
        factor = np.ones((h, w))
        factor = np.where(big > thr_big - 0.07, HALO, factor)
        factor = np.where(big > thr_big, BLOTCH, factor)
        factor = np.where((small > 0.68) & (factor == 1.0), SPOT, factor)
        factor[:, BELLY[0]:BELLY[1]] = 1.0
        region *= factor
        if name == "abdomen":
            rows = np.arange(h)
            seg = rows // BAND_PERIOD
            band = np.where(seg % 2 == 0, 1.0, BAND_DARK)
            band = np.where(rows % BAND_PERIOD == 0, SEAM_DARK, band)
            mask = np.ones(w)
            mask[BELLY[0]:BELLY[1]] = 0.0
            region *= 1.0 - np.outer(1.0 - band, mask)
        # Vientre: liso y claro.
        belly = region[:, BELLY[0]:BELLY[1]]
        belly[:] = 255.0 * BELLY_GRAY - 6.0 * rng.random(belly.shape)
        stats[name] = factor

    # Patas: anillos oscuros transversales (raiz a la izquierda) donde hay alfa.
    for name, (rect, period, width, factor, phase) in LEGS.items():
        x, y, w, h = rect
        region = out[y:y + h, x:x + w]
        solid = alpha[y:y + h, x:x + w] > 0
        region[:] = level(region, solid, MEDIAN)
        cols = np.arange(w)
        ring = ((cols + phase) % period) < width
        jitter = 0.9 + 0.2 * rng.random(w)
        region *= np.where(ring, factor * jitter, 1.0)[None, :]

    keep = np.zeros(gray.shape, bool)
    for rect in KEEP + CAPS:
        x, y, w, hh = rect
        keep[y:y + hh, x:x + w] = True
    arr[..., 3] = np.where(np.zeros(alpha.shape, bool), 0, arr[..., 3])
    alpha = arr[..., 3]
    opaque = (alpha > 0) & ~keep
    result = np.where(opaque, np.clip(out, 0, 255), arr[..., 0])
    arr[..., 0] = arr[..., 1] = arr[..., 2] = result
    Image.fromarray(arr.round().astype(np.uint8), "RGBA").save(OUT)
    for name, rect in (("cabeza", HEAD_SKIN), ("torax", THORAX_SKIN), ("abdomen", ABD_SKIN)):
        sub = box(arr[..., 0], rect)
        a = box(alpha, rect) > 0
        dorsal = np.ones(sub.shape, bool)
        dorsal[:, BELLY[0]:BELLY[1]] = False
        print(f"{name}: mediana dorsal {np.median(sub[a & dorsal]) / 255.0:.2f}, media {sub[a].mean() / 255.0:.2f}, manchas {1.0 - (stats[name] == 1.0).mean():.0%}")
    for name, (rect, *_rest) in LEGS.items():
        sub = box(arr[..., 0], rect)[box(alpha, rect) > 0]
        print(f"{name}: media {sub.mean() / 255.0:.2f}")


if __name__ == "__main__":
    main()
