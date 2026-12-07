"""Fase 1 de la mosca, paso 1: limpia las tres hojas (cabeza, torax, abdomen) y deja cada vista recortada y orientada.

Convencion de salida, la de las aranas: frente hacia ARRIBA en la vista superior y hacia la DERECHA en la lateral; la vista
de frente o de atras se deja como vino.

Que se corrige (medido, no a ojo: se compara el perfil de ancho de la vista superior con el de alto de la lateral, con el
frente en cada uno de los dos sentidos, y gana el par que mas se parece):
  - cabeza: ya viene en la convencion (correlacion 0.96 contra 0.84 al revés).
  - torax: la lateral viene con el frente a la IZQUIERDA (corte abrupto a la izquierda, bajada larga a la derecha, igual que la
    superior: abrupto arriba, punta del escudete abajo). Se espeja la lateral.
  - abdomen: la superior viene al reves (corte abrupto abajo, igual que la lateral con el frente a la derecha). Se gira 180 grados.

Limpieza: las hojas traen cerdas de un pixel de arte (~8 px) pegadas al contorno y, en la cabeza, la probóscide. Una apertura
morfologica con disco las saca de la silueta: la malla torneada es el cuerpo liso, y el ancho no se infla con las cerdas.
La probóscide y las antenas no entran en la malla (pendiente, ver PENDIENTES.md).
"""
import os
import sys

import numpy as np
from scipy import ndimage as ndi

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "sand_spider"))
import vistas as base  # noqa: E402

# Radio (px de la hoja) de la apertura. Cerdas: ~8 px de lado. Probóscide de la cabeza: hasta ~45 px de ancho en la lateral.
CLEAN_RADIUS = {"cabeza": 32, "torax": 6, "abdomen": 6}


def _disk(radius):
    y, x = np.ogrid[-radius:radius + 1, -radius:radius + 1]
    return x * x + y * y <= radius * radius


def clean(rgba, radius):
    """Silueta sin cerdas ni apendices finos, recortada a su caja. El color sale de la hoja original."""
    solid = rgba[..., 3] > 0
    pad = radius + 2
    opened = ndi.binary_opening(np.pad(solid, pad), structure=_disk(radius))[pad:-pad, pad:-pad]
    labels, count = ndi.label(opened)
    if count > 1:
        sizes = ndi.sum(opened, labels, range(1, count + 1))
        opened = labels == (1 + int(np.argmax(sizes)))
    rows, cols = np.where(opened)
    box = (slice(rows.min(), rows.max() + 1), slice(cols.min(), cols.max() + 1))
    out = rgba[box].copy()
    out[..., 3] = opened[box] * 255
    return out


def load(path, part):
    """Devuelve top, side y cap (frente en la cabeza, atras en el abdomen) limpias y orientadas."""
    top, side, cap = (clean(view, CLEAN_RADIUS[part]) for view in base.load_views(path))
    if part == "torax":
        side = side[:, ::-1]
    elif part == "abdomen":
        top = top[::-1, ::-1]
    return {"top": np.ascontiguousarray(top), "side": np.ascontiguousarray(side), "cap": np.ascontiguousarray(cap)}


def profile_match(views):
    """Para el informe: correlacion entre el ancho (superior) y el alto (lateral) con el frente alineado, y al reves."""
    width = (views["top"][..., 3] > 0).sum(axis=1).astype(float)
    height = (views["side"][..., 3] > 0).sum(axis=0).astype(float)[::-1]
    n = 40
    w = np.interp(np.linspace(0, len(width) - 1, n), np.arange(len(width)), width)
    h = np.interp(np.linspace(0, len(height) - 1, n), np.arange(len(height)), height)
    return float(np.corrcoef(w, h)[0, 1]), float(np.corrcoef(w, h[::-1])[0, 1])
