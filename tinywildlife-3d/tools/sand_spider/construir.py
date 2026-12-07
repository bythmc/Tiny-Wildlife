"""Fase 1 de la arenera: de las dos hojas de vistas a atlas, constantes de anillos, plantilla y vistas previas.

Uso (desde cualquier carpeta): python3 -I construir.py
Escribe el atlas y las texturas sueltas dentro del proyecto (src/main/resources) y todo lo demas en salida/.
Nada de esta carpeta entra al jar.
"""
import json
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import atlas  # noqa: E402
import geometria  # noqa: E402
import java  # noqa: E402
import ojos  # noqa: E402
import placeholders  # noqa: E402
import plantilla  # noqa: E402
import previa  # noqa: E402
import vistas  # noqa: E402

PROJECT = os.path.abspath(os.path.join(HERE, "..", ".."))
TEXTURES = os.path.join(PROJECT, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
OUT = os.path.join(HERE, "salida")
SEED = 20261019


def main():
    os.makedirs(OUT, exist_ok=True)
    ceph_views = vistas.cephalothorax_views(os.path.join(HERE, "hojas", "arenera_cefalotorax.png"))
    abd_views = vistas.abdomen_views(os.path.join(HERE, "hojas", "arenera_abdomen.png"))

    ceph = geometria.measure("cefalotorax", geometria.CEPH_LENGTH, ceph_views["top"], ceph_views["side"],
                             ceph_views["front"])
    abd = geometria.measure("abdomen", geometria.ABD_LENGTH, abd_views["top"], abd_views["side"], abd_views["back"])
    ceph_rings = geometria.ring_profile(ceph)
    abd_rings = geometria.ring_profile(abd)
    abd_rings = geometria.fit_abdomen_front(ceph_rings, abd_rings)

    ceph_skin, ceph_cap, ceph_median = atlas.part_textures(ceph, ceph_rings, SEED, ojos.stamp)
    abd_skin, abd_cap, abd_median = atlas.part_textures(abd, abd_rings, SEED + 1)
    legs_upper, legs_lower = placeholders.legs(SEED + 2)
    sheet = atlas.assemble(ceph_skin, ceph_cap, abd_skin, abd_cap, legs_upper, legs_lower, placeholders.palp(SEED + 3))

    Image.fromarray(sheet).save(os.path.join(TEXTURES, "sand_spider.png"))
    Image.fromarray(placeholders.shadow()).save(os.path.join(TEXTURES, "sand_spider_shadow.png"))
    Image.fromarray(placeholders.mound()).save(os.path.join(TEXTURES, "sand_mound.png"))
    Image.fromarray(placeholders.disturbed()).save(os.path.join(TEXTURES, "sand_disturbed.png"))

    java.write_anatomy(PROJECT, ceph_rings, abd_rings)
    with open(os.path.join(OUT, "anillos.json"), "w") as handle:
        json.dump({"cefalotorax": {"largo": geometria.CEPH_LENGTH, "anillos": _plain(ceph_rings)},
                   "abdomen": {"largo": geometria.ABD_LENGTH, "anillos": _plain(abd_rings)}}, handle, indent=1)

    plantilla.save(sheet, os.path.join(OUT, "plantilla_atlas_sand_spider.png"))
    triangles = previa.build_triangles(ceph_rings, abd_rings, geometria.CEPH_LENGTH, geometria.ABD_LENGTH)
    previa.contact_sheet(sheet, triangles).save(os.path.join(OUT, "previa_cuerpo.png"))
    report(ceph, abd, ceph_rings, abd_rings, ceph_median, abd_median)


def _plain(rings):
    return {name: [round(float(v), 4) for v in values]
            for name, values in zip(("along", "width", "up", "down"), rings)}


def report(ceph, abd, ceph_rings, abd_rings, ceph_median, abd_median):
    for part, rings, median in ((ceph, ceph_rings, ceph_median), (abd, abd_rings, abd_median)):
        height = max(u + d for u, d in zip(rings[2], rings[3]))
        print(f"{part.name}: largo {part.length} S | hoja: ancho/largo {part.measured_width_ratio:.3f}, "
              f"alto lateral/largo {part.thickness_ratio:.3f} | anillos: ancho/largo {2 * max(rings[1]) / part.length:.3f}, "
              f"alto/largo {height / part.length:.3f} | mediana dorso cruda {median:.0f}")


if __name__ == "__main__":
    main()
