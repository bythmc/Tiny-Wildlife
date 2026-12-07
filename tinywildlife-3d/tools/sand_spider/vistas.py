"""Fase 1 de la arenera, paso 1: limpia las dos hojas de vistas y deja cada vista recortada y orientada.

Convencion de salida (la misma para las dos partes): frente hacia ARRIBA en la vista superior y hacia la DERECHA en la
lateral; la vista de frente o de atras se deja como vino. Cada vista queda como RGBA recortada a su silueta.

Correcciones pedidas: el abdomen vino invertido. Vista superior girada 180 grados, vista lateral espejada.
No se regenera nada.
"""
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

MAGENTA = np.array([255, 0, 255])
# Distancia (suma de canales) al magenta de fondo. El fondo tiene ruido de ~15; la piel esta a 300 o mas.
BG_DISTANCE = 120


def load_views(path):
    """Devuelve las tres vistas de una hoja como RGBA recortadas, ordenadas de izquierda a derecha."""
    rgb = np.array(Image.open(path).convert("RGB")).astype(int)
    mask = np.abs(rgb - MAGENTA).sum(2) > BG_DISTANCE
    # El borde mezcla piel y fondo: se descartan los pixeles con dominante magenta.
    cast = ((rgb[..., 0] - rgb[..., 1]) > 70) & ((rgb[..., 2] - rgb[..., 1]) > 70)
    mask &= ~cast
    mask = ndi.binary_opening(mask, iterations=1)
    labels, count = ndi.label(mask)
    sizes = ndi.sum(mask, labels, range(1, count + 1))
    boxes = ndi.find_objects(labels)
    found = []
    for index, (size, box) in enumerate(zip(sizes, boxes), start=1):
        if size < 2000:
            continue
        sprite = labels[box] == index
        sprite = ndi.binary_fill_holes(sprite)
        rgba = np.zeros(sprite.shape + (4,), np.uint8)
        rgba[..., :3] = rgb[box].astype(np.uint8)
        rgba[..., 3] = sprite * 255
        found.append((box[1].start, rgba))
    found.sort(key=lambda item: item[0])
    if len(found) != 3:
        raise SystemExit(f"{path}: se esperaban 3 vistas y hay {len(found)}")
    return [rgba for _, rgba in found]


EYE_LUMINANCE = 45.0
EYE_HALO = 3


def remove_eyes(rgba):
    """Tapa los ojos pintados con el pelaje de alrededor: los ojos se estampan aparte, con posicion y tamano de texel.

    Se buscan los puntos casi negros bien adentro de la silueta (el contorno es marron oscuro, no negro).
    """
    solid = rgba[..., 3] > 0
    inner = ndi.binary_erosion(solid, iterations=4)
    rgb = rgba[..., :3].astype(float)
    lum = 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]
    eyes = ndi.binary_dilation((lum < EYE_LUMINANCE) & inner, iterations=EYE_HALO) & solid
    keep = (solid & ~eyes).astype(float)
    weight = ndi.gaussian_filter(keep, 4.0)
    out = rgba.copy()
    for channel in range(3):
        filled = ndi.gaussian_filter(rgb[..., channel] * keep, 4.0) / np.maximum(weight, 1e-6)
        out[..., channel] = np.where(eyes, np.clip(filled, 0, 255), rgb[..., channel]).astype(np.uint8)
    return out


def cephalothorax_views(path):
    top, side, front = (remove_eyes(view) for view in load_views(path))
    return {"top": top, "side": side, "front": front}


def abdomen_views(path):
    top, side, back = load_views(path)
    return {
        "top": np.ascontiguousarray(top[::-1, ::-1]),
        "side": np.ascontiguousarray(side[:, ::-1]),
        "back": back,
    }


def save_debug(views, prefix, out_dir):
    for name, rgba in views.items():
        bg = Image.new("RGBA", (rgba.shape[1], rgba.shape[0]), (255, 0, 255, 255))
        bg.alpha_composite(Image.fromarray(rgba))
        bg.convert("RGB").save(f"{out_dir}/{prefix}_{name}.png")
