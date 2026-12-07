"""Fase 1 de la arenera, paso 2: perfil de anillos de cada parte, sacado de las siluetas de las vistas.

Las hojas no comparten escala (ni siquiera entre vistas de una misma hoja), asi que nada se mide en pixeles absolutos:
  - el largo de la parte lo fija la anatomia (cefalotorax 0.45 S, abdomen 0.55 S);
  - el ancho sale de la vista superior con la misma escala del largo (se respeta lo que muestra la hoja);
  - el alto se fija en 1/3 del largo: la lateral da 0.27 (cefalotorax) y 0.31 (abdomen), las de frente y de atras ~0.4,
    y 1/3 es el termino medio. Se estira la lateral en vertical para llegar a ese alto.
Los anillos van en las mismas posiciones que las otras aranas: +-0.47 y +-0.28 del largo, y el centro.
"""
from dataclasses import dataclass

import numpy as np

CEPH_LENGTH = 0.45
ABD_LENGTH = 0.55
RING_FRACTIONS = (0.47, 0.28, 0.0, -0.28, -0.47)
HEIGHT_FRACTION = 1.0 / 3.0
# El primer anillo del abdomen no lleva tapa: se achica hasta entrar bajo el ultimo del cefalotorax.
ABD_FRONT_FIT = 0.9
# Fraccion minima del alto de un anillo que debe quedar sobre el eje: con el eje en el medio del centro, los extremos
# de un cuerpo plano (domo arriba, base plana) quedan enteros bajo el eje y el "arriba" saldria negativo.
MIN_UP_SHARE = 0.30
# Ventana (en fracciones del largo) donde se busca el ancho maximo para el anillo central.
WIDEST_WINDOW = 0.06


@dataclass
class PartView:
    """Una parte con sus vistas y la escala que la lleva a largos de cuerpo (S)."""
    name: str
    length: float
    top: np.ndarray
    side: np.ndarray
    cap: np.ndarray
    # vista superior: S por pixel y centro horizontal por fila
    top_scale: float = 0.0
    top_centers: np.ndarray = None
    top_half: np.ndarray = None
    # vista lateral: S por pixel en horizontal y en vertical, fila del eje por columna
    side_scale_x: float = 0.0
    side_scale_z: float = 0.0
    side_axis_row: float = 0.0
    side_top: np.ndarray = None
    side_bottom: np.ndarray = None
    thickness_ratio: float = 0.0
    measured_width_ratio: float = 0.0
    measured_height_ratio: float = 0.0


def _extents(alpha, axis):
    """Primer y ultimo pixel opaco a lo largo del eje, por cada fila (axis=1) o columna (axis=0)."""
    solid = alpha > 0
    first = solid.argmax(axis=axis)
    flipped = solid[:, ::-1] if axis == 1 else solid[::-1]
    last = solid.shape[axis] - 1 - flipped.argmax(axis=axis)
    return first.astype(float), last.astype(float)


def measure(name, length, top, side, cap, height_fraction=HEIGHT_FRACTION):
    part = PartView(name, length, top, side, cap)
    rows, cols = top.shape[0], top.shape[1]
    left, right = _extents(top[..., 3], 1)
    part.top_scale = length / rows
    part.top_centers = (left + right) / 2.0 + 0.5
    part.top_half = (right - left + 1.0) / 2.0
    part.measured_width_ratio = part.top_half.max() * 2.0 / rows

    s_rows, s_cols = side.shape[0], side.shape[1]
    top_edge, bottom_edge = _extents(side[..., 3], 0)
    part.side_top = top_edge
    part.side_bottom = bottom_edge + 1.0
    thickness = part.side_bottom - part.side_top
    part.thickness_ratio = thickness.max() / s_cols
    part.measured_height_ratio = part.thickness_ratio
    part.side_scale_x = length / s_cols
    part.side_scale_z = (length * height_fraction) / thickness.max()
    center_col = int(round((s_cols - 1) / 2.0))
    axis = (part.side_top[center_col] + part.side_bottom[center_col]) / 2.0
    for fraction in RING_FRACTIONS:
        col = _side_col(part, fraction)
        top_edge_px, bottom_edge_px = part.side_top[col], part.side_bottom[col]
        axis = max(axis, top_edge_px + MIN_UP_SHARE * (bottom_edge_px - top_edge_px))
    part.side_axis_row = axis
    return part


def _side_col(part, fraction):
    s_cols = part.side.shape[1]
    return int(np.clip(round((fraction + 0.5) * s_cols - 0.5), 0, s_cols - 1))


def _top_row(part, fraction):
    rows = part.top.shape[0]
    return int(np.clip(round((0.5 - fraction) * rows - 0.5), 0, rows - 1))


def ring_profile(part):
    """Devuelve along, width (medio ancho), up y down de los 5 anillos, en S."""
    along = [round(f * part.length, 4) for f in RING_FRACTIONS]
    width, up, down = [], [], []
    rows = part.top.shape[0]
    for fraction in RING_FRACTIONS:
        row = _top_row(part, fraction)
        half = part.top_half[row]
        if fraction == 0.0:
            reach = int(round(WIDEST_WINDOW * rows))
            half = part.top_half[max(0, row - reach):row + reach + 1].max()
        width.append(half * part.top_scale)
        col = _side_col(part, fraction)
        up.append((part.side_axis_row - part.side_top[col]) * part.side_scale_z)
        down.append((part.side_bottom[col] - part.side_axis_row) * part.side_scale_z)
    return along, [round(v, 4) for v in width], [round(v, 4) for v in up], [round(v, 4) for v in down]


def fit_abdomen_front(ceph_rings, abd_rings):
    """El primer anillo del abdomen queda al 90 % del ultimo del cefalotorax en ancho, alto y bajo."""
    fitted = [list(r) for r in abd_rings]
    for index in (1, 2, 3):
        fitted[index][0] = round(ceph_rings[index][4] * ABD_FRONT_FIT, 4)
    return tuple(fitted)
