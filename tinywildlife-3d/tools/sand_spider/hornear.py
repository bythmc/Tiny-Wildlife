"""Fase 1 de la arenera, paso 3: hornea las pieles y las tapas desde las vistas.

Cada celda de una piel (14 x 12 texels) es una cara plana del cuerpo torneado: sector k (45 grados cada uno, desde "arriba"
hacia la derecha) por tramo j (entre los anillos j y j+1, del frente hacia atras). Para cada texel se calcula el punto 3D
de esa cara con la misma triangulacion que usa el modelo (SpiderModel.latheFace) y se toma el color de la vista superior
cerca del dorso, de la lateral en los flancos, y un tono liso con ruido en el vientre (sin vista de abajo).
El resultado es luminancia: el color lo pone el tinte del bloque de abajo al dibujar.
"""
import math

import numpy as np
from scipy import ndimage as ndi

SECTORS = 8
SEGMENTS = 4
CELL_W = 14
CELL_H = 12
SUBSAMPLES = 3

TOP_FROM_COS = 0.35
TOP_FULL_COS = 0.85
BELLY_FROM_DEG = 118.0
BELLY_FULL_DEG = 146.0
# El vientre sale mas oscuro que el dorso; el modelo ya lo oscurece por cara (0.64), asi que solo un poco.
BELLY_TONE = 0.88
BELLY_NOISE = 0.05


def luminance(rgba):
    rgb = rgba[..., :3].astype(float)
    return 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]


def extend(rgba):
    """Luminancia con el fondo rellenado con el pixel de silueta mas cercano: sin bordes de fondo al muestrear."""
    lum = luminance(rgba)
    solid = rgba[..., 3] > 0
    _, (iy, ix) = ndi.distance_transform_edt(~solid, return_indices=True)
    return lum[iy, ix]


def smoothstep(edge0, edge1, x):
    t = np.clip((x - edge0) / (edge1 - edge0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def ring_points(rings):
    """Puntos de los anillos como el modelo: (along, side, up) por anillo y sector."""
    along, width, up, down = rings
    points = np.zeros((len(along), SECTORS, 3))
    for i in range(len(along)):
        for k in range(SECTORS):
            angle = k * 2.0 * math.pi / SECTORS
            sin, cos = math.sin(angle), math.cos(angle)
            points[i, k] = (along[i], width[i] * sin, (up[i] if cos >= 0 else down[i]) * cos)
    return points


def face_points(points, j, k, u, v):
    """Punto 3D de la cara (j, k) en (u, v) normalizados, con las dos mitades de triangulo del dibujo."""
    k1 = (k + 1) % SECTORS
    p0, p1, p2, p3 = points[j, k], points[j, k1], points[j + 1, k1], points[j + 1, k]
    lower = (u >= v)[..., None]
    first = p0 + u[..., None] * (p1 - p0) + v[..., None] * (p2 - p1)
    second = p0 + u[..., None] * (p2 - p3) + v[..., None] * (p3 - p0)
    return np.where(lower, first, second)


def interpolate_ring(values, along_ring, a):
    """Valor de un perfil (ancho, alto...) a la posicion a, entre anillos; along_ring decrece."""
    order = np.argsort(along_ring)
    return np.interp(a, np.asarray(along_ring)[order], np.asarray(values)[order])


def bake_skin(part, rings):
    """Devuelve la piel (luminancia cruda 0..255), el peso de vientre por texel y la mediana del dorso."""
    along, width, up, down = rings
    points = ring_points(rings)
    top_lum = extend(part.top)
    side_lum = extend(part.side)
    rows_t = top_lum.shape[0]

    skin = np.zeros((SEGMENTS * CELL_H, SECTORS * CELL_W))
    belly = np.zeros_like(skin)
    dorsal = []
    sub = (np.arange(SUBSAMPLES) + 0.5) / SUBSAMPLES
    shape = (CELL_H, CELL_W, SUBSAMPLES, SUBSAMPLES)
    u = np.broadcast_to((np.arange(CELL_W)[None, :, None, None] + sub[None, None, :, None]) / CELL_W, shape).reshape(-1)
    v = np.broadcast_to((np.arange(CELL_H)[:, None, None, None] + sub[None, None, None, :]) / CELL_H, shape).reshape(-1)
    for j in range(SEGMENTS):
        for k in range(SECTORS):
            p = face_points(points, j, k, u, v)
            a, y, z = p[:, 0], p[:, 1], p[:, 2]

            w_at = interpolate_ring(width, along, a)
            yn = y / np.maximum(w_at, 1e-6)
            zn = np.where(z >= 0, z / np.maximum(interpolate_ring(up, along, a), 1e-6),
                          z / np.maximum(interpolate_ring(down, along, a), 1e-6))
            psi = np.arctan2(np.abs(yn), zn)

            # vista superior: filas de adelante hacia atras, columnas con el centro de cada fila
            row_t = (0.5 * part.length - a) / part.top_scale - 0.5
            row_idx = np.clip(np.round(row_t).astype(int), 0, rows_t - 1)
            col_t = part.top_centers[row_idx] + y / part.top_scale - 0.5
            from_top = ndi.map_coordinates(top_lum, [row_t, col_t], order=1, mode="nearest")
            col_s = (a + 0.5 * part.length) / part.side_scale_x - 0.5
            row_s = part.side_axis_row - z / part.side_scale_z - 0.5
            from_side = ndi.map_coordinates(side_lum, [row_s, col_s], order=1, mode="nearest")

            w_top = smoothstep(TOP_FROM_COS, TOP_FULL_COS, np.cos(psi))
            color = w_top * from_top + (1.0 - w_top) * from_side
            w_belly = smoothstep(math.radians(BELLY_FROM_DEG), math.radians(BELLY_FULL_DEG), psi)

            texel = color.reshape(CELL_H, CELL_W, -1).mean(axis=2)
            weight = w_belly.reshape(CELL_H, CELL_W, -1).mean(axis=2)
            rows = slice(j * CELL_H, (j + 1) * CELL_H)
            cols = slice(k * CELL_W, (k + 1) * CELL_W)
            skin[rows, cols] = texel
            belly[rows, cols] = weight
            if k in (7, 0, 1, 6):
                dorsal.append(texel[weight < 0.05])
    return skin, belly, float(np.median(np.concatenate(dorsal)))
