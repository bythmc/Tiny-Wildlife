"""Fase 1 de la mosca: vista previa del cuerpo de tres partes (reusa el renderizador de la arenera)."""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "sand_spider"))
import previa  # noqa: E402

import mosca_atlas as atlas  # noqa: E402

# Solo para la vista previa: cuanto se meten la cabeza y el abdomen en el torax. Los pivotes reales son de la fase 2.
OVERLAP = 0.02


def build_triangles(head, thorax, abd, lengths):
    head_len, thorax_len, abd_len = lengths
    head_center = thorax_len / 2.0 - OVERLAP + head_len / 2.0
    abd_center = -thorax_len / 2.0 + OVERLAP - abd_len / 2.0
    triangles = previa.part_triangles(head, head_center, atlas.HEAD_SKIN, atlas.HEAD_CAP, 0, 1, 0.0)
    triangles += previa.part_triangles(thorax, 0.0, atlas.THORAX_SKIN, None, 0, 1, 0.0)
    triangles += previa.part_triangles(abd, abd_center, atlas.ABD_SKIN, atlas.ABD_CAP, 4, -1, 0.0)
    return triangles


def contact_sheet(sheet, triangles, tint):
    return previa.contact_sheet(sheet, triangles, scale=420, tint=tint, focus=(0.0, 0.0, 0.0))
