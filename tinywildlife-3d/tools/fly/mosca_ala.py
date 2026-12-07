"""Fase 1 de la mosca, paso 3: el ala, de la hoja mosca_ala.png a su rectangulo del atlas (112 x 40, RGBA).

La hoja trae fondo transparente (no magenta) y dos dibujos: el ala entera a la izquierda y un detalle de la raiz a la derecha.
Se usa solo el ala entera. Orientacion, la de la hoja y la del atlas: raiz a la IZQUIERDA, borde de ataque ARRIBA.

Se hornea lo que hace falta para el lote translucido: el color es una rampa de grises (la membrana en el gris mas claro de uso,
las nervaduras mas oscuras) y el alfa es la membrana (MEMBRANE_ALPHA) subiendo a opaco con lo oscuro de las nervaduras y el borde.
El lote normal (recorte) dibuja solo lo opaco; el lote translucido, la membrana.

Tamano: 112 x 40 texels, ~1 texel por pixel de arte de la hoja (888 x 342 px, ~8 px de arte), con el alto de la proporcion 1.1 x 0.4 S.
Las cerdas del borde de ataque se sacan de la silueta (un texel de saliente no se lee y ensucia el contorno).
"""
import os
import sys
import warnings

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "sand_spider"))
import atlas as base  # noqa: E402

WIDTH, HEIGHT = 112, 40
SUPERSAMPLE = 4
MEMBRANE_GRAY = base.RAMP[6]
MEMBRANE_ALPHA = 80
VEIN_FLOOR = 90.0
BRISTLE_RADIUS = 6
MIN_COVERAGE = 0.35
# Entre los subtexels de un texel se toma un percentil bajo de la luminancia: una nervadura de un pixel de arte, repartida entre
# dos texels por la rejilla, se promediaria con la membrana y casi desapareceria. Con 4 x 4 subtexels por texel, el percentil 12 la conserva.
DARK_PERCENTILE = 12


def _disk(radius):
    y, x = np.ogrid[-radius:radius + 1, -radius:radius + 1]
    return x * x + y * y <= radius * radius


def load_wing(path):
    """El ala entera (la pieza mas grande de la hoja) como RGBA recortada, sin cerdas."""
    rgba = np.array(Image.open(path).convert("RGBA"))
    solid = rgba[..., 3] > 128
    labels, count = ndi.label(solid)
    if count == 0:
        raise SystemExit(f"{path}: no hay ala")
    sizes = ndi.sum(solid, labels, range(1, count + 1))
    wing = labels == (1 + int(np.argmax(sizes)))
    pad = BRISTLE_RADIUS + 2
    wing = ndi.binary_opening(np.pad(wing, pad), structure=_disk(BRISTLE_RADIUS))[pad:-pad, pad:-pad]
    wing = ndi.binary_fill_holes(wing)
    rows, cols = np.where(wing)
    box = (slice(rows.min(), rows.max() + 1), slice(cols.min(), cols.max() + 1))
    out = rgba[box].copy()
    out[..., 3] = wing[box] * 255
    return out


def bake(path):
    wing = load_wing(path)
    mask = wing[..., 3] > 0
    rgb = wing[..., :3].astype(float)
    lum = 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]
    membrane = float(np.median(lum[ndi.binary_erosion(mask, iterations=30)]))
    lum = np.clip(lum * (MEMBRANE_GRAY / membrane), 0.0, 255.0)

    big = (WIDTH * SUPERSAMPLE, HEIGHT * SUPERSAMPLE)
    lum_big = np.asarray(Image.fromarray((lum * mask).astype(np.float32), mode="F").resize(big, Image.BOX), dtype=float)
    cov_big = np.asarray(Image.fromarray(mask.astype(np.float32), mode="F").resize(big, Image.BOX), dtype=float)
    lum_big = np.where(cov_big > 0.5, lum_big / np.maximum(cov_big, 1e-6), np.nan)
    blocks = lum_big.reshape(HEIGHT, SUPERSAMPLE, WIDTH, SUPERSAMPLE).transpose(0, 2, 1, 3).reshape(HEIGHT, WIDTH, -1)
    coverage = (cov_big.reshape(HEIGHT, SUPERSAMPLE, WIDTH, SUPERSAMPLE).mean(axis=(1, 3)))
    with warnings.catch_warnings():
        warnings.simplefilter("ignore", RuntimeWarning)  # texels fuera del ala: todos NaN
        dark = np.nanpercentile(blocks, DARK_PERCENTILE, axis=2)
    dark = np.where(np.isnan(dark), MEMBRANE_GRAY, dark)

    vein = np.clip((MEMBRANE_GRAY - dark) / (MEMBRANE_GRAY - VEIN_FLOOR), 0.0, 1.0)
    alpha = np.where(coverage >= MIN_COVERAGE, MEMBRANE_ALPHA + (255 - MEMBRANE_ALPHA) * vein, 0.0)
    gray = base.quantize(dark)
    out = np.zeros((HEIGHT, WIDTH, 4), np.uint8)
    out[..., :3] = gray.astype(np.uint8)[..., None]
    out[..., 3] = np.round(alpha).astype(np.uint8)
    return out
