"""Fase 1 de la mosca: de las tres hojas de vistas (cabeza, torax, abdomen) a atlas, constantes de anillos, plantilla y previas.

Uso (desde cualquier carpeta): python3 -I construir.py
Escribe el atlas y las texturas sueltas dentro del proyecto (src/main/resources) y FlyAnatomy.java; todo lo demas va a salida/.
Nada de esta carpeta entra al jar. Reusa los modulos genericos de ../sand_spider (hornear, geometria, previa, atlas).

Proporciones (S = largo del cuerpo). Largos por anatomia: cabeza 0.20, torax 0.40, abdomen 0.40.
  - Ancho: de la vista superior, a la misma escala del largo (se respeta lo que muestra la hoja).
  - Alto: las hojas se contradicen (la lateral da un cuerpo alto; la de frente, uno bajo y ancho), asi que se toma el promedio
    geometrico de las dos, y el abdomen no pasa de 0.92 del torax (el torax es la parte mas alta).
  - Extremos del torax: la hoja termina en punta (escudete) y una punta no recibe a nadie. Ningun anillo extremo del torax baja
    de 0.55 del maximo, y la cabeza (atras) y el abdomen (adelante) bajan, si hace falta, hasta el 0.90 de ese extremo para quedar metidos adentro (solo achica, nunca agranda).
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "sand_spider"))

import geometria  # noqa: E402
import mosca_ala as ala  # noqa: E402
import mosca_atlas as atlas  # noqa: E402
import mosca_java as java  # noqa: E402
import mosca_piel as piel  # noqa: E402
import mosca_placeholders as placeholders  # noqa: E402
import mosca_plantilla as plantilla  # noqa: E402
import mosca_previa as previa  # noqa: E402
import mosca_vistas as vistas  # noqa: E402

PROJECT = os.path.abspath(os.path.join(HERE, "..", ".."))
TEXTURES = os.path.join(PROJECT, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
OUT = os.path.join(HERE, "salida")
SEED = 20261022

LENGTHS = {"cabeza": 0.20, "torax": 0.40, "abdomen": 0.40}
THORAX_END_FLOOR = 0.55
JOIN_FIT = 0.90
ABD_MAX_VS_THORAX = 0.92
TINTS = {"gris": (0.62, 0.66, 0.70), "negro_azulado": (0.30, 0.34, 0.46), "verde_metalico": (0.30, 0.62, 0.42)}


def heights(views):
    """Alto de cada parte en S y las dos estimaciones de las que sale."""
    result = {}
    for name, v in views.items():
        length = LENGTHS[name]
        scale = length / v["top"].shape[0]
        width = (v["top"][..., 3] > 0).sum(axis=1).max() * scale
        from_cap = width * v["cap"].shape[0] / v["cap"].shape[1]
        from_side = length * v["side"].shape[0] / v["side"].shape[1]
        result[name] = [from_cap, from_side, math.sqrt(from_cap * from_side), width]
    result["abdomen"][2] = min(result["abdomen"][2], ABD_MAX_VS_THORAX * result["torax"][2])
    return result


def clamp_thorax_ends(rings):
    out = [list(r) for r in rings]
    for index in (1, 2, 3):
        floor = THORAX_END_FLOOR * max(out[index])
        for end in (0, 4):
            out[index][end] = round(max(out[index][end], floor), 4)
    return out


def fit(rings, index, thorax_end):
    out = [list(r) for r in rings]
    for k in (1, 2, 3):
        out[k][index] = round(min(out[k][index], thorax_end[k] * JOIN_FIT), 4)
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    views = {name: vistas.load(os.path.join(HERE, "hojas", f"mosca_{name}.png"), name) for name in LENGTHS}
    h = heights(views)
    parts = {name: geometria.measure(name, LENGTHS[name], v["top"], v["side"], v["cap"], h[name][2] / LENGTHS[name])
             for name, v in views.items()}
    rings = {name: geometria.ring_profile(part) for name, part in parts.items()}
    rings["torax"] = clamp_thorax_ends(rings["torax"])
    rings["cabeza"] = fit(rings["cabeza"], 4, [r[0] for r in rings["torax"]])
    rings["abdomen"] = fit(rings["abdomen"], 0, [r[4] for r in rings["torax"]])

    seeds = {"cabeza": SEED, "torax": SEED + 1, "abdomen": SEED + 2}
    _, _, torax_median = atlas.hornear.bake_skin(parts["torax"], rings["torax"])
    factor = atlas.base.DORSAL_TARGET / torax_median
    skins, medians = {}, {}
    decor = {"cabeza": piel.head, "torax": piel.thorax, "abdomen": piel.abdomen}
    for name in LENGTHS:
        skins[name], medians[name] = atlas.bake_part(parts[name], rings[name], factor, seeds[name], decor[name])
    abd_check, _ = atlas.bake_part(parts["abdomen"], rings["abdomen"], factor, seeds["abdomen"], piel.checker)
    head_cap = atlas.bake_cap(views["cabeza"]["cap"], (atlas.HEAD_CAP[2], atlas.HEAD_CAP[3]), factor)
    abd_cap = atlas.bake_cap(views["abdomen"]["cap"], (atlas.ABD_CAP[2], atlas.ABD_CAP[3]), factor)
    eye = atlas.eye_patch(views["cabeza"]["side"], factor)
    legs_upper, legs_lower = placeholders.legs(SEED + 3)
    wing = piel.darken_leading_edge(ala.bake(os.path.join(HERE, "hojas", "mosca_ala.png")))
    sheet = atlas.assemble(skins["cabeza"], skins["torax"], skins["abdomen"], head_cap, abd_cap,
                           wing, placeholders.wing_blur(), eye, legs_upper, legs_lower, abd_check)

    Image.fromarray(sheet).save(os.path.join(TEXTURES, "fly.png"))
    Image.fromarray(placeholders.shadow()).save(os.path.join(TEXTURES, "fly_shadow.png"))
    java.write_anatomy(PROJECT, (LENGTHS["cabeza"], LENGTHS["torax"], LENGTHS["abdomen"]),
                       rings["cabeza"], rings["torax"], rings["abdomen"], THORAX_END_FLOOR, JOIN_FIT)
    with open(os.path.join(OUT, "anillos.json"), "w") as handle:
        json.dump({name: {"largo": LENGTHS[name], "anillos": {k: [round(float(x), 4) for x in v] for k, v in
                          zip(("along", "width", "up", "down"), rings[name])}} for name in LENGTHS}, handle, indent=1)

    plantilla.save(sheet, os.path.join(OUT, "plantilla_atlas_fly.png"))
    triangles = previa.build_triangles(rings["cabeza"], rings["torax"], rings["abdomen"],
                                       (LENGTHS["cabeza"], LENGTHS["torax"], LENGTHS["abdomen"]))
    for tint_name, tint in TINTS.items():
        previa.contact_sheet(sheet, triangles, np.array(tint)).save(os.path.join(OUT, f"previa_cuerpo_{tint_name}.png"))
    checker = np.full((ala.HEIGHT * 8, ala.WIDTH * 8, 4), 150, np.uint8)
    checker[..., 3] = 255
    preview = Image.fromarray(checker)
    preview.alpha_composite(Image.fromarray(wing).resize((ala.WIDTH * 8, ala.HEIGHT * 8), Image.NEAREST))
    preview.convert("RGB").save(os.path.join(OUT, "previa_ala.png"))
    for name, v in views.items():
        vistas.base.save_debug(v, name, OUT)
    report(views, parts, rings, h, medians, factor)


def report(views, parts, rings, h, medians, factor):
    print(f"factor de brillo comun {factor:.3f}")
    for name in LENGTHS:
        part = parts[name]
        match = vistas.profile_match(views[name])
        height_total = max(u + d for u, d in zip(rings[name][2], rings[name][3]))
        print(f"{name}: largo {LENGTHS[name]} S | ancho {h[name][3]:.3f} S | alto por frente {h[name][0]:.3f}, por lateral "
              f"{h[name][1]:.3f}, usado {h[name][2]:.3f} | anillos: ancho max {2 * max(rings[name][1]):.3f}, alto max {height_total:.3f}"
              f" | mediana dorso cruda {medians[name]:.0f} | correlacion perfiles alineado/invertido {match[0]:.2f}/{match[1]:.2f}")


if __name__ == "__main__":
    main()
