"""Fase 1 de la mosca, paso 5: plantilla rotulada del atlas (fuera del jar), para repintar respetando las posiciones."""
import numpy as np
from PIL import Image, ImageDraw, ImageFont

import mosca_atlas as atlas

SCALE = 6
GREEN = (120, 255, 140, 255)


def _font(size):
    try:
        return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSansCondensed.ttf", size)
    except OSError:
        return ImageFont.load_default()


def save(sheet, path):
    size = atlas.ATLAS_SIZE * SCALE
    checker = np.full((atlas.ATLAS_SIZE, atlas.ATLAS_SIZE, 3), 38, np.uint8)
    checker[(np.indices(checker.shape[:2]).sum(axis=0) % 2) == 0] = 46
    base = Image.fromarray(checker).resize((size, size), Image.NEAREST).convert("RGBA")
    art = Image.fromarray(sheet).resize((size, size), Image.NEAREST)
    faded = art.copy()
    faded.putalpha(art.getchannel("A").point(lambda a: int(a * 0.62)))
    base.alpha_composite(faded)
    draw = ImageDraw.Draw(base)
    small, mid, big = _font(15), _font(19), _font(26)

    def box(x, y, w, h, color):
        draw.rectangle([x * SCALE, y * SCALE, (x + w) * SCALE - 1, (y + h) * SCALE - 1], outline=color, width=2)

    for title, (x0, y0) in (("CABEZA  piel", atlas.HEAD_SKIN), ("TORAX  piel", atlas.THORAX_SKIN),
                            ("ABDOMEN  piel", atlas.ABD_SKIN)):
        for j in range(4):
            for k in range(8):
                x, y = x0 + k * 14, y0 + j * 12
                box(x, y, 14, 12, (255, 150, 60, 255) if k in (3, 4) else (90, 200, 255, 255))
                draw.text((x * SCALE + 5, y * SCALE + 4), f"k{k} j{j}", fill=(255, 255, 255, 255), font=small)
        draw.text((x0 * SCALE + 4, (y0 + 48) * SCALE - 2), f"{title}: 8 sectores (k) x 4 tramos (j), celdas 14x12; "
                  "j0 = frente; vientre = k3 y k4 (naranja)", fill=(255, 255, 255, 255), font=small)

    for label, rect, note in (
            ("CABEZA tapa de frente", atlas.HEAD_CAP, "derecha del animal a la IZQUIERDA"),
            ("ABDOMEN tapa de atras", atlas.ABD_CAP, "derecha del animal a la DERECHA"),
            ("ALA", atlas.WING, "raiz izq, borde de ataque arriba; membrana = alfa 80"),
            ("BORRON (PLACEHOLDER)", atlas.WING_BLUR, "vuelo lejano"),
            ("OJO", atlas.EYE, "reservado, 1 faceta por texel"),
            ("pata arriba (PLACEHOLDER)", atlas.LEG_UPPER, ""),
            ("pata abajo (PLACEHOLDER)", atlas.LEG_LOWER, "")):
        x, y, w, h = rect
        box(x, y, w, h, GREEN)
        draw.text((x * SCALE, (y + h + 1) * SCALE), f"{label} {w}x{h} {note}", fill=(160, 255, 170, 255), font=small)
    draw.text((4, (atlas.ATLAS_SIZE - 14) * SCALE), "Atlas 256x256 de la mosca. El gris se multiplica por el tinte del individuo.",
              fill=(255, 255, 255, 255), font=mid)
    base.convert("RGB").save(path)
