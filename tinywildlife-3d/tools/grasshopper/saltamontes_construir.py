#!/usr/bin/env python3
"""Fase 1 del saltamontes: de las hojas de arte al atlas (grasshopper.png), la sombra y las constantes de anillos (GrasshopperRings.java).

Uso (desde cualquier carpeta):
    python3 -I saltamontes_construir.py [--hojas RUTA]    (por defecto, tools/grasshopper/hojas)

Hojas esperadas en esa carpeta:
    saltamontes_hoja.png            una sola imagen con las vistas de todas las partes (ver VISTAS)
    saltamontes_cabeza_arriba.png   la vista dorsal de la cabeza, aparte (la hoja trae una cara de frente repetida en su lugar)

Reusa la cadena del grillo (tools/cricket/grillo_construir.py) y, por debajo, la de la arenera: pieles de 8 sectores x 4 tramos, rampa de
8 grises y anillos en +-0.47, +-0.28 y el centro del largo. Lo propio del saltamontes:
  - largo, medio ancho y alto total de cada parte salen de PARTS (la hoja da la forma, no la escala); la cabeza y el torax son mas altos
    que anchos (cara vertical, lobulos del pronoto), el abdomen casi redondo;
  - de las vistas se sacan antenas, piezas bucales y cercos por apertura morfologica, y los ojos pintados (el modelo los dibuja aparte);
  - tegmina y flanco se recortan de la hoja de alas; el ala trasera abierta va entera, con recorte de alfa en su silueta;
  - las patas se cortan de la hoja por las articulaciones; antenas, cercos y sombra son placeholders por codigo.
Las posiciones del atlas son las de GrasshopperAtlasRects (fase 2): si cambian alla, cambian aca.
"""
import argparse
import os
import sys

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "cricket"))
sys.path.insert(0, os.path.join(HERE, "..", "sand_spider"))

import atlas as sa  # noqa: E402
import geometria  # noqa: E402
import grillo_construir as gc  # noqa: E402
import placeholders  # noqa: E402
import vistas  # noqa: E402

PROJECT = os.path.abspath(os.path.join(HERE, "..", ".."))
TEXTURES = os.path.join(PROJECT, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
JAVA = os.path.join(PROJECT, "src", "main", "java", "com", "tinywildlife", "creature", "GrasshopperRings.java")
OUT = os.path.join(HERE, "salida")
SEED = 20261106

# (largo, medio ancho, alto total) en S. Suman 1.0 de largo.
HEAD = (0.14, 0.064, 0.20)
THORAX = (0.32, 0.088, 0.19)
ABDOMEN = (0.54, 0.086, 0.16)
# Ningun anillo baja de esta fraccion del mayor ancho (que no cierre en cuchilla); el alto de arriba y de abajo de cada anillo queda
# entre HEIGHT_MIN y HEIGHT_MAX del alto total de la parte, repartido a cada lado del eje.
END_FLOOR = {"cabeza": 0.55, "torax": 0.62}
HEIGHT_MIN, HEIGHT_MAX = 0.32, 0.68
# Radios de apertura (px, a la escala de la hoja): quitan antenas (~5 px), piezas bucales (~12) y cercos (~8) y dejan la masa.
# Ojos: luminancia bajo la cual un pixel interior cuenta como ojo, y area minima (fraccion de la silueta) de una mancha para serlo.
EYE_LUMINANCE = 90.0
EYE_MIN_AREA_SHARE = 0.02
# Ancho (px de la hoja) del contorno pintado que se quita de las vistas antes de hornear.
OUTLINE_WIDTH = 3
OPEN_RADIUS = {"cabeza": 6, "cabeza_arriba": 10, "torax": 4, "abdomen": 5}

# Atlas de 256 x 256 (x, y, ancho, alto)
ATLAS = 256
HEAD_SKIN, THORAX_SKIN, ABD_SKIN = (0, 0), (0, 52), (0, 104)
HEAD_CAP, ABD_CAP = (116, 0, 28, 28), (116, 30, 28, 28)
EYE, GLINT = (148, 0, 16, 16), (166, 0, 8, 8)
TEGMEN, FLANK = (116, 62, 104, 16), (116, 80, 104, 6)
ANTENNA = [(116 + 16 * i, 88, 16, 2) for i in range(4)]
CERCUS = [(116, 92, 16, 3), (132, 92, 16, 3)]
HINDWING = (116, 96, 96, 62)
HIND_FEMUR, HIND_TIBIA, HIND_TARSUS = (0, 158, 64, 14), (0, 174, 60, 8), (0, 184, 18, 5)
MID_FEMUR, MID_LOWER = (68, 158, 36, 7), (68, 167, 50, 7)
FRONT_FEMUR, FRONT_LOWER = (68, 176, 36, 7), (68, 185, 50, 7)

# Vistas en la hoja: caja (x0, x1, y0, y1) donde cae el centro de cada componente.
VISTAS = {
    "cabeza_lado": (449, 564, 340, 545),
    "cabeza_frente": (786, 948, 340, 557),
    "torax_arriba": (76, 224, 585, 724),
    "torax_lado": (420, 628, 602, 722),
    "abdomen_arriba": (109, 190, 768, 944),
    "abdomen_lado": (374, 660, 795, 903),
    "abdomen_atras": (823, 911, 776, 939),
    "tegmen_izquierdo": (74, 144, 979, 1239),
    "tegmen_lado": (430, 475, 980, 1242),
    "ala": (581, 950, 988, 1236),
}
# Articulaciones de las patas en la hoja (px): cadera, rodilla, tobillo, punta del tarso. Medio ancho del tramo: femur, tibia, tarso.
LEGS = {
    "hind": [(300, 1309), (96, 1332), (163, 1462), (92, 1502)],
    "mid": [(620, 1316), (456, 1345), (505, 1458), (434, 1487)],
    "front": [(927, 1327), (792, 1345), (826, 1451), (767, 1484)],
}
LEG_HALF = {"hind": (28, 12, 11), "mid": (20, 10, 9), "front": (17, 9, 9)}


def grab(rgb, labels, count, box):
    """La silueta cuyo centro cae en box = (x0, x1, y0, y1), como RGBA recortada."""
    x0, x1, y0, y1 = box
    for index, found in enumerate(ndi.find_objects(labels), start=1):
        cy = (found[0].start + found[0].stop) / 2.0
        cx = (found[1].start + found[1].stop) / 2.0
        if x0 <= cx <= x1 and y0 <= cy <= y1 and (labels[found] == index).sum() > 1500:
            sprite = ndi.binary_fill_holes(labels[found] == index)
            rgba = np.zeros(sprite.shape + (4,), np.uint8)
            rgba[..., :3] = rgb[found].astype(np.uint8)
            rgba[..., 3] = sprite * 255
            return rgba
    raise SystemExit(f"no hay una vista con el centro en {box}")


def sheet_views(path):
    rgb = np.array(Image.open(path).convert("RGB")).astype(int)
    mask = np.abs(rgb - vistas.MAGENTA).sum(2) > vistas.BG_DISTANCE
    cast = ((rgb[..., 0] - rgb[..., 1]) > 70) & ((rgb[..., 2] - rgb[..., 1]) > 70)
    mask = ndi.binary_opening(mask & ~cast, iterations=1)
    labels, count = ndi.label(mask)
    return {name: grab(rgb, labels, count, box) for name, box in VISTAS.items()}


def without_outline(view, width=OUTLINE_WIDTH):
    """Quita el contorno oscuro pintado: lo que queda a menos de `width` px del borde toma el color del pixel interior mas cercano.

    Sin esto, el relleno de fondo que usa el horneado (el pixel de silueta mas cercano) estira el contorno casi negro por los
    lugares donde el anillo sobresale de la silueta, y salen triangulos negros en la piel."""
    solid = view[..., 3] > 0
    inner = ndi.binary_erosion(solid, iterations=width)
    _, (iy, ix) = ndi.distance_transform_edt(~inner, return_indices=True)
    out = view.copy()
    out[..., :3] = view[iy, ix, :3]
    return out


def remove_eyes(view):
    """Tapa los ojos pintados con el pelaje de alrededor: el modelo los dibuja aparte (elipsoides con su color y su destello).

    Aca los ojos son gris oscuro (no casi negro): se toma lo oscuro bien adentro de la silueta, se descartan las lineas finas por
    apertura, se rellenan los huecos (el destello blanco) y se agranda un poco. El radio sigue a la escala de la vista."""
    solid = view[..., 3] > 0
    inner = ndi.binary_erosion(solid, iterations=4)
    rgb = view[..., :3].astype(float)
    lum = 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]
    radius = max(2, int(round(min(view.shape[:2]) / 40.0)))
    dark = ndi.binary_opening((lum < EYE_LUMINANCE) & inner, structure=gc.disk(radius))
    labels, count = ndi.label(dark)
    keep = np.zeros_like(dark)
    for index in range(1, count + 1):
        if (labels == index).sum() >= EYE_MIN_AREA_SHARE * solid.sum():
            keep |= labels == index
    eyes = ndi.binary_dilation(ndi.binary_fill_holes(keep), iterations=radius) & solid
    weight = ndi.gaussian_filter((solid & ~eyes).astype(float), 4.0)
    out = view.copy()
    for channel in range(3):
        filled = ndi.gaussian_filter(rgb[..., channel] * (solid & ~eyes), 4.0) / np.maximum(weight, 1e-6)
        out[..., channel] = np.where(eyes, np.clip(filled, 0, 255), rgb[..., channel]).astype(np.uint8)
    return out


def shape_rings(rings, end_floor, total_height):
    """Anillos con piso de ancho y alto repartido a cada lado del eje dentro de [HEIGHT_MIN, HEIGHT_MAX] del alto total."""
    along, width, up, down = (np.array(r, float) for r in rings)
    width = np.maximum(width, end_floor * width.max())
    up = np.clip(up, HEIGHT_MIN * total_height, HEIGHT_MAX * total_height)
    down = np.clip(down, HEIGHT_MIN * total_height, HEIGHT_MAX * total_height)
    return along, width, up, down


def make_part(name, spec, top, side, cap):
    length, half, height = spec
    return geometria.measure(name, length, gc.stretch_top(top, length, half), side, cap, height_fraction=height / length)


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
            "/**\n * Proporciones del cuerpo del saltamontes (cabeza, torax y abdomen), en largos de cuerpo (S). Generado por\n"
            " * tools/grasshopper/saltamontes_construir.py desde las hojas de arte: la forma de cada parte sale de las siluetas; el largo, el ancho\n"
            " * y el alto total los fija el script. La cabeza y el torax son mas altos que anchos; el primer anillo del abdomen se achica al 90 %\n"
            " * del ultimo del torax para no dejar hueco en la union.\n */\n"
            "final class GrasshopperRings {\n    private GrasshopperRings() {\n    }\n\n" + "\n".join(lines).rstrip() + "\n}\n")
    with open(JAVA, "w") as handle:
        handle.write(text)


def debug_sheet(views, path):
    """Contacto de las vistas ya limpias, sobre magenta, para revisar a ojo."""
    tiles = [(name, v) for name, v in views.items()]
    scale = 1.0
    height = max(v.shape[0] for _, v in tiles)
    width = sum(v.shape[1] + 12 for _, v in tiles)
    canvas = Image.new("RGBA", (width, height + 8), (255, 0, 255, 255))
    x = 6
    for _, v in tiles:
        canvas.alpha_composite(Image.fromarray(v), (x, 4))
        x += v.shape[1] + 12
    canvas.convert("RGB").save(path)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--hojas", default=os.path.join(HERE, "hojas"))
    args = parser.parse_args()
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    sheets = args.hojas
    raw = sheet_views(f"{sheets}/saltamontes_hoja.png")

    head_top = gc.clean(remove_eyes(gc.all_views(f"{sheets}/saltamontes_cabeza_arriba.png")[0]), OPEN_RADIUS["cabeza_arriba"])
    head_side = gc.clean(remove_eyes(raw["cabeza_lado"]), OPEN_RADIUS["cabeza"])
    head_front = gc.clean(remove_eyes(raw["cabeza_frente"]), OPEN_RADIUS["cabeza"])
    thorax_top = gc.clean(raw["torax_arriba"], OPEN_RADIUS["torax"])
    # La lateral del torax vino con el frente a la izquierda: se espeja.
    thorax_side = gc.clean(np.ascontiguousarray(raw["torax_lado"][:, ::-1]), OPEN_RADIUS["torax"])
    abd_top = gc.clean(raw["abdomen_arriba"], OPEN_RADIUS["abdomen"])
    abd_side = gc.clean(raw["abdomen_lado"], OPEN_RADIUS["abdomen"])
    abd_back = gc.clean(raw["abdomen_atras"], OPEN_RADIUS["abdomen"])
    head_top, head_side, head_front, thorax_top, thorax_side, abd_top, abd_side, abd_back = (
        without_outline(v) for v in (head_top, head_side, head_front, thorax_top, thorax_side, abd_top, abd_side, abd_back))
    debug_sheet({"ct": head_top, "cl": head_side, "cf": head_front, "tt": thorax_top, "tl": thorax_side,
                 "at": abd_top, "al": abd_side, "ab": abd_back}, os.path.join(OUT, "vistas_limpias.png"))

    head = make_part("cabeza", HEAD, head_top, head_side, head_front)
    thorax = make_part("torax", THORAX, thorax_top, thorax_side, thorax_top)
    abd = make_part("abdomen", ABDOMEN, abd_top, abd_side, abd_back)
    head_rings = shape_rings(geometria.ring_profile(head), END_FLOOR["cabeza"], HEAD[2])
    thorax_rings = shape_rings(geometria.ring_profile(thorax), END_FLOOR["torax"], THORAX[2])
    abd_rings = gc.round_tail(geometria.fit_abdomen_front(thorax_rings, gc.regularize(geometria.ring_profile(abd), gc.ABDOMEN_END_FLOOR)))

    head_skin, head_cap, _ = gc.part_gray(head, head_rings, SEED, (HEAD_CAP[2], HEAD_CAP[3]))
    thorax_skin, _, _ = gc.part_gray(thorax, thorax_rings, SEED + 1, None)
    abd_skin, abd_cap, _ = gc.part_gray(abd, abd_rings, SEED + 2, (ABD_CAP[2], ABD_CAP[3]))

    sheet = np.zeros((ATLAS, ATLAS, 4), np.uint8)
    gc.paste(sheet, head_skin, *HEAD_SKIN)
    gc.paste(sheet, thorax_skin, *THORAX_SKIN)
    gc.paste(sheet, abd_skin, *ABD_SKIN)
    gc.paste(sheet, head_cap, *HEAD_CAP[:2])
    gc.paste(sheet, abd_cap, *ABD_CAP[:2])
    gc.paste(sheet, gc.eye_texture(), *EYE[:2])
    glint_gray, glint_alpha = gc.glint()
    gc.paste(sheet, glint_gray, *GLINT[:2], alpha=glint_alpha)

    # Tegmen: la placa izquierda, raiz a la izquierda y sutura arriba; opaca. Flanco: la tira lateral, de la raiz a la punta.
    plate = raw["tegmen_izquierdo"]
    plate_lum = gc.luminance_filled(plate)[:, ::-1].T
    plate_alpha = plate[..., 3][:, ::-1].T > 0
    size = (TEGMEN[2], TEGMEN[3])
    tegmen_gray = np.asarray(Image.fromarray(plate_lum.astype(np.float32), mode="F").resize(size, Image.BOX))
    tegmen_alpha = np.asarray(Image.fromarray(plate_alpha.astype(np.uint8) * 255).resize(size, Image.BOX)) > 127
    gc.paste(sheet, gc.shade(tegmen_gray, np.full(tegmen_gray.shape, 255)), *TEGMEN[:2], alpha=np.where(tegmen_alpha, 255, 0))
    side = raw["tegmen_lado"]
    cx = side.shape[1] / 2.0
    gray, alpha = gc.sample_band(side, [(cx, 0.0), (cx, side.shape[0] - 1.0)], side.shape[1] / 2.0 + 1.0, FLANK[2], FLANK[3])
    gc.paste(sheet, gc.shade(gray, alpha) * 0.85, *FLANK[:2], alpha=alpha)

    # Ala trasera abierta: raiz a la derecha, punta a la izquierda, borde de ataque arriba. Alfa por la silueta.
    wing = raw["ala"]
    wing_size = (HINDWING[2], HINDWING[3])
    wing_gray = np.asarray(Image.fromarray(gc.luminance_filled(wing).astype(np.float32), mode="F").resize(wing_size, Image.BOX))
    wing_alpha = np.asarray(Image.fromarray(wing[..., 3]).resize(wing_size, Image.BOX)) > 127
    gc.paste(sheet, gc.shade(wing_gray, np.full(wing_gray.shape, 255)), *HINDWING[:2], alpha=np.where(wing_alpha, 255, 0))

    for index, rect in enumerate(ANTENNA):
        gc.paste(sheet, gc.antenna_piece(index), *rect[:2])
    for index, rect in enumerate(CERCUS):
        gray, alpha = gc.cercus_piece(index)
        gc.paste(sheet, gray, *rect[:2], alpha=alpha)

    legs = gc.sheet_rgba(f"{sheets}/saltamontes_hoja.png")

    def leg(joints, half, rect):
        gray, alpha = gc.sample_band(legs, joints, half, rect[2], rect[3])
        gc.paste(sheet, gc.shade(gray, alpha), *rect[:2], alpha=alpha)

    h, m, f = LEGS["hind"], LEGS["mid"], LEGS["front"]
    hh, mh, fh = LEG_HALF["hind"], LEG_HALF["mid"], LEG_HALF["front"]
    leg(h[0:2], hh[0], HIND_FEMUR)
    leg(h[1:3], hh[1], HIND_TIBIA)
    leg(h[2:4], hh[2], HIND_TARSUS)
    leg(m[0:2], mh[0], MID_FEMUR)
    leg(m[1:4], mh[1], MID_LOWER)
    leg(f[0:2], fh[0], FRONT_FEMUR)
    leg(f[1:4], fh[1], FRONT_LOWER)

    Image.fromarray(sheet).save(os.path.join(TEXTURES, "grasshopper.png"))
    Image.fromarray(placeholders.shadow()).save(os.path.join(TEXTURES, "grasshopper_shadow.png"))
    write_java([("HEAD", HEAD[0], head_rings), ("THORAX", THORAX[0], thorax_rings), ("ABD", ABDOMEN[0], abd_rings)])
    preview = Image.fromarray(sheet)
    backdrop = Image.new("RGBA", preview.size, (255, 0, 255, 255))
    backdrop.alpha_composite(preview)
    backdrop.resize((ATLAS * 3, ATLAS * 3), Image.NEAREST).convert("RGB").save(os.path.join(OUT, "atlas_x3.png"))
    for part, rings, spec in ((head, head_rings, HEAD), (thorax, thorax_rings, THORAX), (abd, abd_rings, ABDOMEN)):
        height = max(u + d for u, d in zip(rings[2], rings[3]))
        print(f"{part.name}: largo {part.length} S | anillos: ancho/largo {2 * max(rings[1]) / part.length:.3f}, "
              f"alto/largo {height / part.length:.3f} | objetivo alto {spec[2]}")


if __name__ == "__main__":
    main()
