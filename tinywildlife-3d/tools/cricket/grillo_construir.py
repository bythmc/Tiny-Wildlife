#!/usr/bin/env python3
"""Fase 1 del grillo, rehecha: de las hojas de arte al atlas (cricket.png), la sombra y las constantes de anillos (CricketRings.java).

Uso (desde cualquier carpeta):
    python3 -I grillo_construir.py [--hojas RUTA_A_hojas_grillo]    (por defecto, tools/cricket/hojas)

Reusa la cadena de la arenera (tools/sand_spider: vistas, geometria, hornear, atlas): mismas pieles de 8 sectores x 4 tramos, misma
rampa de 8 grises, mismos anillos (+-0.47, +-0.28 y el centro del largo de cada parte). Lo propio del grillo:
  - los largos y los anchos mandan por el CONTEXTO (cabeza 0.11 S, torax 0.30, abdomen 0.59; medio ancho 0.095, 0.11 y 0.115) y el
    alto de cada parte es igual a su ancho (cuerpo cilindrico): la hoja da la forma, no la escala;
  - se limpian de las vistas las antenas, las piezas bucales y los cercos (apertura morfologica) antes de medir;
  - los ojos salen de la hoja (se tapan en las pieles) y se estampan aparte como un rectangulo de facetas;
  - elitro y flanco se recortan de la hoja de elitros; las patas, de la hoja de patas, cortadas por las articulaciones;
  - antenas, cercos y sombra son placeholders por codigo.
Las posiciones del atlas son las de CricketAtlasRects.java: si cambian alla, cambian aca.
"""
import argparse
import math
import os
import sys

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "sand_spider"))

import atlas as sa  # noqa: E402
import geometria  # noqa: E402
import hornear  # noqa: E402
import placeholders  # noqa: E402
import vistas  # noqa: E402

PROJECT = os.path.abspath(os.path.join(HERE, "..", ".."))
TEXTURES = os.path.join(PROJECT, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
JAVA = os.path.join(PROJECT, "src", "main", "java", "com", "tinywildlife", "creature", "CricketRings.java")
OUT = os.path.join(HERE, "salida")
SEED = 20261101

# (largo, medio ancho) en S de cada parte; el alto total es igual al ancho total.
HEAD = (0.11, 0.095)
THORAX = (0.30, 0.110)
ABDOMEN = (0.59, 0.115)
# Ningun anillo del torax ni del abdomen baja de esta fraccion de su mayor ancho (la cola cierra redonda, no en punta).
THORAX_END_FLOOR = 0.62
ABDOMEN_END_FLOOR = 0.58
OPEN_RADIUS = {"cabeza": 16, "torax": 10, "abdomen": 14}
# Cierre redondo de la cola: de la mitad trasera del abdomen hacia atras el ancho sigue una superelipse (exponente TAIL_POWER) y el
# ultimo anillo no baja de TAIL_END_SHARE del mayor ancho (la tapa de cola queda chica, no un octogono plano).
TAIL_POWER = 2.2
TAIL_END_SHARE = 0.46

# Atlas de 256 x 256 (CricketAtlasRects.java)
ATLAS = 256
HEAD_SKIN, THORAX_SKIN, ABD_SKIN = (0, 0), (0, 52), (0, 104)
HEAD_CAP, ABD_CAP = (116, 0, 28, 28), (116, 30, 28, 28)
EYE, GLINT = (148, 0, 16, 16), (166, 0, 8, 8)
ELYTRON, FLANK = (116, 62, 84, 18), (116, 82, 84, 8)
ANTENNA = [(116 + 16 * i, 94, 16, 2) for i in range(4)]
CERCUS = [(116, 98, 16, 3), (132, 98, 16, 3)]
HIND_FEMUR, HIND_TIBIA, HIND_TARSUS = (0, 158, 48, 12), (0, 172, 46, 11), (0, 185, 22, 5)
MID_FEMUR, MID_LOWER = (52, 158, 26, 7), (52, 167, 38, 7)
FRONT_FEMUR, FRONT_LOWER = (52, 176, 26, 8), (52, 186, 38, 8)

# Recorte del elitro izquierdo en la vista superior de la hoja de elitros, y banda del flanco en la lateral (x, y en la vista).
ELYTRON_BOX = (270, 498, 10, 118)  # filas desde, hasta; columnas desde, hasta
FLANK_PATH = [(330, 160), (190, 290), (60, 410)]
FLANK_HALF = 62

# Patas: articulaciones en la hoja (coordenadas de la imagen entera, 1774 x 887): raiz, rodilla, tobillo y punta.
LEG_SCALE = 1774.0 / 1568.0
LEGS = {
    "hind": [(95, 105), (455, 285), (338, 600), (505, 715)],
    "mid": [(705, 235), (935, 350), (808, 545), (920, 712)],
    "front": [(1180, 290), (1352, 365), (1275, 545), (1362, 712)],
}
LEG_HALF = {"hind": (50, 30, 26), "mid": (30, 26, 22), "front": (26, 22, 22)}  # femur, tibia, tarso


def disk(radius):
    y, x = np.ogrid[-radius:radius + 1, -radius:radius + 1]
    return x * x + y * y <= radius * radius


def all_views(path, min_size=2000):
    """Todas las vistas de una hoja, de izquierda a derecha, como RGBA recortadas."""
    rgb = np.array(Image.open(path).convert("RGB")).astype(int)
    mask = np.abs(rgb - vistas.MAGENTA).sum(2) > vistas.BG_DISTANCE
    cast = ((rgb[..., 0] - rgb[..., 1]) > 70) & ((rgb[..., 2] - rgb[..., 1]) > 70)
    mask = ndi.binary_opening(mask & ~cast, iterations=1)
    labels, count = ndi.label(mask)
    sizes = ndi.sum(mask, labels, range(1, count + 1))
    found = []
    for index, (size, box) in enumerate(zip(sizes, ndi.find_objects(labels)), start=1):
        if size < min_size:
            continue
        sprite = ndi.binary_fill_holes(labels[box] == index)
        rgba = np.zeros(sprite.shape + (4,), np.uint8)
        rgba[..., :3] = rgb[box].astype(np.uint8)
        rgba[..., 3] = sprite * 255
        found.append((box[1].start, rgba))
    found.sort(key=lambda item: item[0])
    return [rgba for _, rgba in found]


def sheet_rgba(path):
    """La hoja entera como RGBA (alfa 255 donde hay figura): para cortar patas por coordenadas de la imagen."""
    rgb = np.array(Image.open(path).convert("RGB")).astype(int)
    mask = np.abs(rgb - vistas.MAGENTA).sum(2) > vistas.BG_DISTANCE
    cast = ((rgb[..., 0] - rgb[..., 1]) > 70) & ((rgb[..., 2] - rgb[..., 1]) > 70)
    mask = ndi.binary_opening(mask & ~cast, iterations=1)
    out = np.zeros(mask.shape + (4,), np.uint8)
    out[..., :3] = rgb.astype(np.uint8)
    out[..., 3] = mask * 255
    return out


def clean(view, radius, eyes=False):
    """Quita lo fino (antenas, piezas bucales, cercos) y, si se pide, los ojos; recorta a la silueta que queda."""
    if eyes:
        view = vistas.remove_eyes(view)
    opened = ndi.binary_opening(view[..., 3] > 0, structure=disk(radius))
    labels, count = ndi.label(opened)
    if count > 1:
        sizes = ndi.sum(opened, labels, range(1, count + 1))
        opened = labels == (1 + int(np.argmax(sizes)))
    box = ndi.find_objects(opened.astype(int))[0]
    out = view[box].copy()
    out[..., 3] = opened[box] * 255
    return out


def fill_background(rgba):
    """Rellena el fondo con el pixel de figura mas cercano (sin magenta al reescalar)."""
    solid = rgba[..., 3] > 0
    _, (iy, ix) = ndi.distance_transform_edt(~solid, return_indices=True)
    out = rgba.copy()
    out[..., :3] = rgba[iy, ix, :3]
    return out


def stretch_top(top, length, half):
    """Lleva el ancho de la vista superior a la proporcion ancho/largo que pide la parte (los anillos miden con escala unica)."""
    rows = top.shape[0]
    width = max(8, int(round(rows * 2.0 * half / length)))
    filled = fill_background(top)
    rgb = Image.fromarray(filled[..., :3]).resize((width, rows), Image.LANCZOS)
    alpha = Image.fromarray(top[..., 3]).resize((width, rows), Image.BILINEAR)
    out = np.zeros((rows, width, 4), np.uint8)
    out[..., :3] = np.asarray(rgb)
    out[..., 3] = (np.asarray(alpha) > 127) * 255
    return out


def make_part(name, length, half, top, side, cap):
    top = stretch_top(top, length, half)
    return geometria.measure(name, length, top, side, cap, height_fraction=2.0 * half / length)


def regularize(rings, end_floor):
    """Cuerpo cilindrico: ningun anillo baja de end_floor veces el mayor ancho (el torax y la cola no se afinan a una cuchilla) y el
    alto de arriba y de abajo de cada anillo queda entre 0.8 y 1.1 veces su ancho (alto ~ ancho)."""
    along, width, up, down = (np.array(r, float) for r in rings)
    width = np.maximum(width, end_floor * width.max())
    up = np.clip(up, 0.8 * width, 1.1 * width)
    down = np.clip(down, 0.8 * width, 1.1 * width)
    return along, width, up, down


def round_tail(rings):
    """Redondea la cola: ancho de superelipse en los anillos de atras y alto de arriba y de abajo entre 0.8 y 1.1 veces el ancho."""
    along, width, up, down = (np.array(r, float) for r in rings)
    widest = width.max()
    tail = along.min()
    for index in range(len(along)):
        if along[index] < 0.0:
            t = along[index] / tail
            width[index] = widest * max(1.0 - t ** TAIL_POWER, 0.0) ** (1.0 / TAIL_POWER)
    width[-1] = max(width[-1], TAIL_END_SHARE * widest)
    up = np.clip(up, 0.8 * width, 1.1 * width)
    down = np.clip(down, 0.8 * width, 1.1 * width)
    return along, width, up, down


def part_gray(part, rings, seed, cap_size):
    skin, belly, median = hornear.bake_skin(part, rings)
    skin = sa.normalize(skin, median)
    skin = (1.0 - belly) * skin + belly * sa.belly_texture(skin.shape, seed)
    cap = sa.normalize(sa.bake_cap(part.cap, cap_size), median) if cap_size else None
    return sa.quantize(skin), (sa.quantize(cap) if cap is not None else None), median


def luminance_filled(rgba):
    return hornear.extend(rgba)


def paste(atlas, gray, x, y, alpha=None):
    h, w = gray.shape
    atlas[y:y + h, x:x + w, :3] = np.clip(np.round(gray), 0, 255).astype(np.uint8)[..., None]
    atlas[y:y + h, x:x + w, 3] = 255 if alpha is None else alpha


def sample_band(rgba, points, half, out_w, out_h):
    """Corta una banda curva (poligonal) de la imagen y la deja recta: raiz a la izquierda. Devuelve gris crudo y alfa 0 o 255."""
    lum = luminance_filled(rgba)
    solid = (rgba[..., 3] > 0).astype(float)
    pts = np.asarray(points, float)
    seg = np.hypot(*np.diff(pts, axis=0).T)
    cum = np.concatenate([[0.0], np.cumsum(seg)])
    u = (np.arange(out_w) + 0.5) / out_w * cum[-1]
    v = ((np.arange(out_h) + 0.5) / out_h - 0.5) * 2.0 * half
    idx = np.clip(np.searchsorted(cum, u, side="right") - 1, 0, len(seg) - 1)
    t = (u - cum[idx]) / np.maximum(seg[idx], 1e-6)
    base = pts[idx] + (pts[idx + 1] - pts[idx]) * t[:, None]
    tangent = (pts[idx + 1] - pts[idx]) / np.maximum(seg[idx], 1e-6)[:, None]
    normal = np.stack([tangent[:, 1], -tangent[:, 0]], axis=1)
    xs = base[None, :, 0] + v[:, None] * normal[None, :, 0]
    ys = base[None, :, 1] + v[:, None] * normal[None, :, 1]
    gray = ndi.map_coordinates(lum, [ys, xs], order=1, mode="nearest")
    alpha = ndi.map_coordinates(solid, [ys, xs], order=1, mode="constant", cval=0.0)
    return gray, (alpha > 0.5) * 255


def shade(gray, alpha, target=206.0):
    """Gris de rampa: la mediana de lo visible va a target (el tinte multiplica despues)."""
    seen = gray[alpha > 0]
    median = float(np.median(seen)) if seen.size else 1.0
    return sa.quantize(np.clip(gray * (target / max(median, 1.0)), 0, 255))


def antenna_piece(index):
    x = np.arange(16) + index * 16
    ring = (x // 2) % 2
    gray = np.where(ring[None, :] == 0, sa.RAMP[6], sa.RAMP[3]) * np.ones((2, 1))
    gray[0] = np.minimum(gray[0] + 12, 255)
    return gray


def cercus_piece(index):
    x = np.arange(16) + index * 16
    ring = (x // 3) % 2
    gray = np.where(ring[None, :] == 0, sa.RAMP[6], sa.RAMP[4]) * np.ones((3, 1))
    alpha = np.full((3, 16), 255)
    outer_open = x < 22  # la tira se afina hacia la punta: las filas de arriba y de abajo se apagan
    alpha[0] = np.where(outer_open, 255, 0)
    alpha[2] = np.where(outer_open, 255, 0)
    return gray, alpha


def eye_texture():
    y, x = np.mgrid[0:16, 0:16]
    facets = ((x // 2 + y // 2) % 2).astype(float)
    radius = np.hypot((x - 7.5) / 8.0, (y - 7.5) / 8.0)
    gray = (118.0 + 34.0 * facets) * (1.0 - 0.35 * np.clip(radius, 0, 1) ** 2)
    return sa.quantize(gray)


def glint():
    y, x = np.mgrid[0:8, 0:8]
    alpha = (np.hypot(x - 3.5, y - 3.5) <= 3.6) * 255
    return np.full((8, 8), 255.0), alpha


def write_java(rings_by_part):
    def array(name, values):
        return f"    static final float[] {name} = {{{', '.join(f'{float(v):.4f}f' for v in values)}}};"

    lines = []
    for prefix, length, rings in rings_by_part:
        lines.append(f"    static final float {prefix}_LENGTH = {length:.2f}f;")
        for label, values in zip(("ALONG", "WIDTH", "UP", "DOWN"), rings):
            lines.append(array(f"{prefix}_RING_{label}", values))
        lines.append("")
    text = ("package com.tinywildlife.creature;\n\n"
            "/**\n * Proporciones del cuerpo del grillo (cabeza, torax y abdomen), en largos de cuerpo (S). Generado por tools/cricket/grillo_construir.py\n"
            " * desde las hojas de arte: la forma de cada parte sale de las siluetas, el largo y el ancho los fija el CONTEXTO y el alto es igual al\n"
            " * ancho (cuerpo cilindrico). El primer anillo del abdomen se achica al 90 % del ultimo del torax para no dejar hueco en la union.\n */\n"
            "final class CricketRings {\n    private CricketRings() {\n    }\n\n" + "\n".join(lines).rstrip() + "\n}\n")
    with open(JAVA, "w") as handle:
        handle.write(text)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--hojas", default=os.path.join(HERE, "hojas"))
    args = parser.parse_args()
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    sheets = args.hojas

    head_top, head_side, head_front = (clean(v, OPEN_RADIUS["cabeza"], eyes=True) for v in all_views(f"{sheets}/grillo_cabeza.png"))
    thorax_top = clean(all_views(f"{sheets}/grillo_torax.png")[0], OPEN_RADIUS["torax"])
    thorax_side = clean(all_views(f"{sheets}/grillo_torax_lateral.png")[0], OPEN_RADIUS["torax"])
    abd_views = all_views(f"{sheets}/grillo_abdomen.png")
    abd_top = clean(abd_views[0], OPEN_RADIUS["abdomen"])
    abd_back = clean(abd_views[2], OPEN_RADIUS["abdomen"])
    abd_side = clean(all_views(f"{sheets}/grillo_abdomen_lateral.png")[0], OPEN_RADIUS["abdomen"])

    head = make_part("cabeza", *HEAD, head_top, head_side, head_front)
    thorax = make_part("torax", *THORAX, thorax_top, thorax_side, thorax_top)
    abd = make_part("abdomen", *ABDOMEN, abd_top, abd_side, abd_back)
    head_rings = geometria.ring_profile(head)
    thorax_rings = regularize(geometria.ring_profile(thorax), THORAX_END_FLOOR)
    abd_rings = round_tail(geometria.fit_abdomen_front(thorax_rings, regularize(geometria.ring_profile(abd), ABDOMEN_END_FLOOR)))

    head_skin, head_cap, _ = part_gray(head, head_rings, SEED, (HEAD_CAP[2], HEAD_CAP[3]))
    thorax_skin, _, _ = part_gray(thorax, thorax_rings, SEED + 1, None)
    abd_skin, abd_cap, _ = part_gray(abd, abd_rings, SEED + 2, (ABD_CAP[2], ABD_CAP[3]))

    sheet = np.zeros((ATLAS, ATLAS, 4), np.uint8)
    paste(sheet, head_skin, *HEAD_SKIN)
    paste(sheet, thorax_skin, *THORAX_SKIN)
    paste(sheet, abd_skin, *ABD_SKIN)
    paste(sheet, head_cap, *HEAD_CAP[:2])
    paste(sheet, abd_cap, *ABD_CAP[:2])
    paste(sheet, eye_texture(), *EYE[:2])
    glint_gray, glint_alpha = glint()
    paste(sheet, glint_gray, *GLINT[:2], alpha=glint_alpha)

    # Elitro: recorte de la placa izquierda, raiz a la izquierda y sutura arriba; opaco.
    elytra_top = all_views(f"{sheets}/grillo_elitros_y_pronoto.png")
    plate_view, flank_view = elytra_top[0], elytra_top[1]
    r0, r1, c0, c1 = ELYTRON_BOX
    plate = plate_view[r0:r1, c0:c1]
    plate_lum = luminance_filled(plate)[:, ::-1].T
    plate_alpha = (plate[..., 3][:, ::-1].T > 0)
    elytron_gray = np.asarray(Image.fromarray(plate_lum.astype(np.float32), mode="F").resize((ELYTRON[2], ELYTRON[3]), Image.BOX))
    paste(sheet, shade(elytron_gray, np.full(elytron_gray.shape, 255)), *ELYTRON[:2],
          alpha=np.where(np.asarray(Image.fromarray(plate_alpha.astype(np.uint8) * 255).resize((ELYTRON[2], ELYTRON[3]), Image.BOX)) > 127, 255, 0))
    gray, alpha = sample_band(flank_view, FLANK_PATH, FLANK_HALF, FLANK[2], FLANK[3])
    paste(sheet, shade(gray, alpha) * 0.85, *FLANK[:2], alpha=alpha)

    for index, rect in enumerate(ANTENNA):
        paste(sheet, antenna_piece(index), *rect[:2])
    for index, rect in enumerate(CERCUS):
        gray, alpha = cercus_piece(index)
        paste(sheet, gray, *rect[:2], alpha=alpha)

    # Patas: cortadas de la hoja por las articulaciones.
    legs = sheet_rgba(f"{sheets}/grillo_patas.png")
    def leg(name, joints, half, rect, last=None):
        points = [(x * LEG_SCALE, y * LEG_SCALE) for x, y in joints]
        gray, alpha = sample_band(legs, points, half * LEG_SCALE, rect[2], rect[3])
        paste(sheet, shade(gray, alpha), *rect[:2], alpha=alpha)
    h, m, f = LEGS["hind"], LEGS["mid"], LEGS["front"]
    hh, mh, fh = LEG_HALF["hind"], LEG_HALF["mid"], LEG_HALF["front"]
    leg("hind femur", h[0:2], hh[0], HIND_FEMUR)
    leg("hind tibia", h[1:3], hh[1], HIND_TIBIA)
    leg("hind tarsus", h[2:4], hh[2], HIND_TARSUS)
    leg("mid femur", m[0:2], mh[0], MID_FEMUR)
    leg("mid lower", m[1:4], mh[1], MID_LOWER)
    leg("front femur", f[0:2], fh[0], FRONT_FEMUR)
    leg("front lower", f[1:4], fh[1], FRONT_LOWER)

    Image.fromarray(sheet).save(os.path.join(TEXTURES, "cricket.png"))
    Image.fromarray(placeholders.shadow()).save(os.path.join(TEXTURES, "cricket_shadow.png"))
    write_java([("HEAD", HEAD[0], head_rings), ("THORAX", THORAX[0], thorax_rings), ("ABD", ABDOMEN[0], abd_rings)])
    Image.fromarray(sheet).resize((ATLAS * 3, ATLAS * 3), Image.NEAREST).save(os.path.join(OUT, "atlas_x3.png"))
    for part, rings in ((head, head_rings), (thorax, thorax_rings), (abd, abd_rings)):
        height = max(u + d for u, d in zip(rings[2], rings[3]))
        print(f"{part.name}: largo {part.length} S | anillos: ancho/largo {2 * max(rings[1]) / part.length:.3f}, "
              f"alto/largo {height / part.length:.3f} | hoja: ancho/largo {part.measured_width_ratio:.3f}, alto/largo {part.thickness_ratio:.3f}")


if __name__ == "__main__":
    main()
