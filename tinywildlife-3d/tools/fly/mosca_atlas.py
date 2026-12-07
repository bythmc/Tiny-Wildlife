"""Fase 1 de la mosca, paso 2: tonos, tapas, ojo y armado del atlas de 256 x 256.

Reparto del atlas (x, y, ancho, alto en texels). Fase 2 lo copia a la clase de rectangulos del render:
    cabeza piel (0,0)  torax piel (0,52)  abdomen piel (0,104)     cada piel 112 x 48 (8 sectores de 14 x 4 tramos de 12)
    tapa frontal de la cabeza (116,0,32,24)      tapa trasera del abdomen (116,28,28,30)
    ala (116,62,112,40)   borron de ala (116,106,32,16)   ojo (152,0,16,16)
    pata arriba (0,160,20,4)   pata abajo (0,166,20,3)
    abdomen de tablero (0,172) piel 112 x 48   destello del ojo (170,0,8,8, disco con alfa)
El torax no lleva tapas: la cabeza y el abdomen se meten en sus extremos.
"""
import os
import sys

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "sand_spider"))
import atlas as base  # noqa: E402
import hornear  # noqa: E402

ATLAS_SIZE = base.ATLAS_SIZE
RAMP = base.RAMP

HEAD_SKIN = (0, 0)
THORAX_SKIN = (0, 52)
ABD_SKIN = (0, 104)
HEAD_CAP = (116, 0, 32, 24)
ABD_CAP = (116, 28, 28, 30)
WING = (116, 62, 112, 40)
WING_BLUR = (116, 106, 32, 16)
EYE = (152, 0, 16, 16)
LEG_UPPER = (0, 160, 20, 4)
LEG_LOWER = (0, 166, 20, 3)
ABD_CHECK_SKIN = (0, 172)
EYE_GLINT = (170, 0, 8, 8)

# Parche del ojo en la lateral de la cabeza: desde el destello hacia el centro del ojo (px de la hoja) y su lado (16 texels = 16 px de arte).
EYE_FROM_GLINT = (-40, 52)
EYE_PATCH_PX = 128
GLINT_LUMINANCE = 220.0


def belly_texture(shape, seed, level):
    rng = np.random.default_rng(seed)
    noise = ndi.gaussian_filter(rng.standard_normal(shape), 0.8)
    noise /= max(noise.std(), 1e-6)
    return level * (1.0 + hornear.BELLY_NOISE * noise)


def bake_part(part, rings, factor, seed, decorate=None):
    """Piel y mediana cruda del dorso. factor: el mismo para las tres partes, asi conservan el brillo relativo de las hojas.
    decorate(piel, seed): estampado (rayas, bandas, cerdas) sobre la luminancia, antes de la rampa."""
    skin, belly, median = hornear.bake_skin(part, rings)
    skin = np.clip(skin * factor, 0.0, 255.0)
    level = np.clip(median * factor * hornear.BELLY_TONE, 0.0, 255.0)
    skin = (1.0 - belly) * skin + belly * belly_texture(skin.shape, seed, level)
    if decorate is not None:
        skin = decorate(skin, seed)
    return base.quantize(skin), median


def bake_cap(view, size, factor):
    return base.quantize(np.clip(base.bake_cap(view, size) * factor, 0.0, 255.0))


def eye_patch(head_side, factor):
    """Ojo compuesto de 16 x 16 sacado de la lateral de la cabeza (una faceta por texel). El destello va aparte (EYE_GLINT)."""
    lum = hornear.extend(head_side)
    solid = head_side[..., 3] > 0
    glint = (lum > GLINT_LUMINANCE) & solid
    labels, count = ndi.label(glint)
    if count == 0:
        raise SystemExit("No encuentro el destello del ojo en la lateral de la cabeza")
    sizes = ndi.sum(glint, labels, range(1, count + 1))
    cy, cx = ndi.center_of_mass(glint, labels, 1 + int(np.argmax(sizes)))
    cx += EYE_FROM_GLINT[0]
    cy += EYE_FROM_GLINT[1]
    half = EYE_PATCH_PX // 2
    y0 = int(np.clip(round(cy) - half, 0, lum.shape[0] - EYE_PATCH_PX))
    x0 = int(np.clip(round(cx) - half, 0, lum.shape[1] - EYE_PATCH_PX))
    patch = lum[y0:y0 + EYE_PATCH_PX, x0:x0 + EYE_PATCH_PX].astype(np.float32)
    small = np.asarray(Image.fromarray(patch, mode="F").resize((EYE[2], EYE[3]), Image.BOX), dtype=float)
    small = base.quantize(np.clip(small * factor, 0.0, 255.0))
    return small


def paste_gray(image, gray, rect):
    x, y = rect[0], rect[1]
    h, w = gray.shape
    value = np.clip(np.round(gray), 0, 255).astype(np.uint8)
    image[y:y + h, x:x + w, :3] = value[..., None]
    image[y:y + h, x:x + w, 3] = 255


def paste_rgba(image, rgba, rect):
    x, y = rect[0], rect[1]
    h, w = rgba.shape[:2]
    image[y:y + h, x:x + w] = rgba


def glint_disc():
    """Disco blanco de 8 x 8 con alfa 0 fuera del circulo (el recorte lo hace redondo)."""
    w, h = EYE_GLINT[2], EYE_GLINT[3]
    y, x = np.mgrid[0:h, 0:w]
    inside = (x - (w - 1) / 2.0) ** 2 + (y - (h - 1) / 2.0) ** 2 <= (w / 2.0 - 0.3) ** 2
    out = np.zeros((h, w, 4), np.uint8)
    out[..., :3] = int(RAMP[7])
    out[..., 3] = inside * 255
    return out


def assemble(head_skin, thorax_skin, abd_skin, head_cap, abd_cap, wing, blur, eye, legs_upper, legs_lower, abd_check=None):
    image = np.zeros((ATLAS_SIZE, ATLAS_SIZE, 4), np.uint8)
    paste_gray(image, head_skin, HEAD_SKIN)
    paste_gray(image, thorax_skin, THORAX_SKIN)
    paste_gray(image, abd_skin, ABD_SKIN)
    paste_gray(image, head_cap, HEAD_CAP)
    paste_gray(image, abd_cap, ABD_CAP)
    paste_rgba(image, wing, WING)
    paste_rgba(image, blur, WING_BLUR)
    paste_gray(image, eye, EYE)
    paste_gray(image, legs_upper, LEG_UPPER)
    paste_gray(image, legs_lower, LEG_LOWER)
    paste_rgba(image, glint_disc(), EYE_GLINT)
    if abd_check is not None:
        paste_gray(image, abd_check, ABD_CHECK_SKIN)
    return image
