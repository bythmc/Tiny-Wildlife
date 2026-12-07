"""Fase 1 de la arenera, paso 7: plantilla rotulada del atlas (fuera del jar), para repintar respetando las posiciones."""
import numpy as np
from PIL import Image, ImageDraw, ImageFont

import atlas

SCALE = 6
SECTOR_NAMES = ("arriba der", "der alta", "der baja", "vientre der", "vientre izq", "izq baja", "izq alta", "arriba izq")
SEGMENT_NAMES = ("frente", "", "", "atras")


def _font(size):
    try:
        return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSansCondensed.ttf", size)
    except OSError:
        return ImageFont.load_default()


def save(sheet, path):
    size = atlas.ATLAS_SIZE * SCALE
    checker = np.zeros((atlas.ATLAS_SIZE, atlas.ATLAS_SIZE, 3), np.uint8)
    checker[:] = 38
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

    for title, (x0, y0) in (("CEFALOTORAX  piel", atlas.CEPH_SKIN), ("ABDOMEN  piel", atlas.ABD_SKIN)):
        for j in range(4):
            for k in range(8):
                x, y = x0 + k * 14, y0 + j * 12
                belly = k in (3, 4)
                box(x, y, 14, 12, (255, 150, 60, 255) if belly else (90, 200, 255, 255))
                draw.text((x * SCALE + 5, y * SCALE + 4), f"k{k} j{j}", fill=(255, 255, 255, 255), font=small)
        draw.text(((x0 + 116) * SCALE, y0 * SCALE + 2), title, fill=(255, 255, 255, 255), font=big)
        draw.text(((x0 + 116) * SCALE, y0 * SCALE + 40), "8 sectores (k) x 4 tramos (j), celdas de 14x12", fill=(200, 200, 200, 255), font=mid)
        draw.text(((x0 + 116) * SCALE, y0 * SCALE + 66), "k0 arranca arriba y sigue hacia la derecha del animal", fill=(200, 200, 200, 255), font=mid)
        draw.text(((x0 + 116) * SCALE, y0 * SCALE + 92), "j0 = frente ... j3 = atras;  vientre = k3 y k4 (naranja)", fill=(255, 170, 90, 255), font=mid)
        draw.text(((x0 + 116) * SCALE, y0 * SCALE + 118), "dorso = bordes (k7 y k0)", fill=(200, 200, 200, 255), font=mid)

    for label, rect, note in (
            ("CEFALOTORAX tapa de frente", atlas.CEPH_CAP, "vista de frente; derecha del animal a la IZQUIERDA"),
            ("ABDOMEN tapa de atras", atlas.ABD_CAP, "vista de atras; derecha del animal a la DERECHA"),
            ("pata arriba", atlas.LEG_UPPER, "placeholder"),
            ("pata abajo", atlas.LEG_LOWER, "placeholder"),
            ("palpo", atlas.PALP, "placeholder")):
        x, y, w, h = rect
        box(x, y, w, h, (120, 255, 140, 255))
        draw.text(((x + w + 2) * SCALE if w < 24 else x * SCALE, (y + h + 1) * SCALE if w >= 24 else y * SCALE),
                  f"{label} ({w}x{h}) {note}", fill=(160, 255, 170, 255), font=small)
    draw.text((4, 4 * SCALE + 4 * 0 + (atlas.ATLAS_SIZE - 14) * SCALE), "Atlas 256x256 de la arenera. Posiciones = AtlasRects.java. El gris se multiplica por el tinte del bloque.", fill=(255, 255, 255, 255), font=mid)
    base.convert("RGB").save(path)
