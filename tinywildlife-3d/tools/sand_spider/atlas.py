"""Fase 1 de la arenera, paso 4: tonos, tapas y armado del atlas de 256 x 256.

Las posiciones son las de AtlasRects.java (el mismo reparto para todas las aranas). Si cambia alla, cambia aca.
"""
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

import hornear

ATLAS_SIZE = 256

CEPH_SKIN = (0, 0)
ABD_SKIN = (0, 52)
CEPH_CAP = (0, 104, 28, 32)
ABD_CAP = (32, 104, 28, 26)
LEG_UPPER = (0, 164, 20, 4)
LEG_LOWER = (0, 170, 20, 3)
PALP = (0, 176, 10, 3)

# Una sola rampa de 8 grises para todo el atlas (en las otras aranas cada sprite tenia la suya).
# El gris se multiplica por el tinte del bloque de abajo (MapColor): la mediana del dorso queda en 214 / 255 = 0.84,
# un poco bajo el color del mapa, que es mas claro que la textura real de la arena. El nivel mas oscuro es para los ojos.
RAMP = np.array([28, 64, 100, 136, 172, 200, 226, 250], dtype=float)
DORSAL_TARGET = 214.0


def quantize(lum):
    index = np.abs(lum[..., None] - RAMP).argmin(axis=-1)
    return RAMP[index]


def normalize(lum, dorsal_median):
    return np.clip(lum * (DORSAL_TARGET / dorsal_median), 0.0, 255.0)


def bake_cap(view_rgba, size):
    """La vista de frente o de atras, achicada a la fuerza al rectangulo de la tapa (como en las otras aranas)."""
    lum = hornear.extend(view_rgba).astype(np.float32)
    image = Image.fromarray(lum, mode="F").resize(size, Image.BOX)
    return np.asarray(image, dtype=float)


def belly_texture(shape, seed):
    rng = np.random.default_rng(seed)
    noise = ndi.gaussian_filter(rng.standard_normal(shape), 0.8)
    noise /= max(noise.std(), 1e-6)
    return DORSAL_TARGET * hornear.BELLY_TONE * (1.0 + hornear.BELLY_NOISE * noise)


def part_textures(part, rings, seed, decorate=None):
    """Piel y tapa de una parte, ya en la rampa de grises. decorate(piel) agrega detalles estampados (los ojos)."""
    skin, belly, dorsal_median = hornear.bake_skin(part, rings)
    skin = normalize(skin, dorsal_median)
    skin = (1.0 - belly) * skin + belly * belly_texture(skin.shape, seed)
    cap_size = (CEPH_CAP[2], CEPH_CAP[3]) if part.name == "cefalotorax" else (ABD_CAP[2], ABD_CAP[3])
    cap = normalize(bake_cap(part.cap, cap_size), dorsal_median)
    skin = quantize(skin)
    return (decorate(skin) if decorate else skin), quantize(cap), dorsal_median


def paste_gray(atlas, gray, x, y):
    h, w = gray.shape
    value = np.clip(np.round(gray), 0, 255).astype(np.uint8)
    atlas[y:y + h, x:x + w, :3] = value[..., None]
    atlas[y:y + h, x:x + w, 3] = 255


def assemble(ceph_skin, ceph_cap, abd_skin, abd_cap, legs_upper, legs_lower, palp):
    atlas = np.zeros((ATLAS_SIZE, ATLAS_SIZE, 4), np.uint8)
    paste_gray(atlas, ceph_skin, *CEPH_SKIN)
    paste_gray(atlas, abd_skin, *ABD_SKIN)
    paste_gray(atlas, ceph_cap, *CEPH_CAP[:2])
    paste_gray(atlas, abd_cap, *ABD_CAP[:2])
    paste_gray(atlas, legs_upper, *LEG_UPPER[:2])
    paste_gray(atlas, legs_lower, *LEG_LOWER[:2])
    paste_gray(atlas, palp, *PALP[:2])
    return atlas
