#!/usr/bin/env python3
"""Previa del grillo desde varios angulos y en sus tres tintes: usa la replica en Python de CricketModel (previa_f2.py).

Uso: python3 -I previa_angulos.py      ->  previa_angulos.png
El modelo se ve en reposo, sin animacion ni respiracion; los colores son los de las variedades del cricket.json.
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import previa_f2 as base  # noqa: E402
TILE = (600, 420)
SCALE = 215
BROWN = (0.55, 0.38, 0.22)
BLACK = (0.30, 0.30, 0.32)
REDDISH = (0.60, 0.29, 0.20)
BODY = (0.40, 0.0, 0.25)

# (rotulo, (giro, elevacion) de la camara, foco, escala, tinte). Giro 0 = de frente; 90 = lado derecho; 180 = de atras.
ANGLES = [
    ("3/4 delantero derecho", (35, 25), BODY, SCALE, BROWN),
    ("3/4 delantero izquierdo", (-35, 25), BODY, SCALE, BROWN),
    ("lado derecho", (90, 0), BODY, SCALE, BROWN),
    ("3/4 trasero", (145, 25), BODY, SCALE, BROWN),
    ("atras", (180, 5), (0.3, 0.0, 0.25), SCALE * 1.2, BROWN),
    ("arriba", (0, 90), (0.42, 0.0, 0.0), 150, BROWN),
    ("frente", (0, 0), (0.5, 0.0, 0.25), SCALE * 1.2, BROWN),
    ("desde abajo", (25, -22), BODY, SCALE, BROWN),
    ("primer plano de la cabeza", (30, 10), (0.55, 0.0, 0.20), 430, BROWN),
    ("variedad negra", (35, 25), BODY, SCALE, BLACK),
    ("variedad marron", (35, 25), BODY, SCALE, BROWN),
    ("variedad rojiza", (35, 25), BODY, SCALE, REDDISH),
]


def main():
    atlas = np.array(Image.open(base.ATLAS).convert("RGBA"))
    pictures = [(label, base.render(atlas, view, TILE, scale, focus, np.array(tint))) for label, view, focus, scale, tint in ANGLES]
    columns = 3
    rows = (len(pictures) + columns - 1) // columns
    gap, header = 8, 26
    sheet = Image.new("RGB", (columns * TILE[0] + (columns - 1) * gap, header + rows * (TILE[1] + gap)), (0, 0, 0))
    draw = ImageDraw.Draw(sheet)
    draw.text((6, 6), "PREVIA DEL GRILLO desde varios angulos (replica en Python de CricketModel: en reposo, sin animacion)", fill=(255, 255, 255))
    for index, (label, picture) in enumerate(pictures):
        x = (index % columns) * (TILE[0] + gap)
        y = header + (index // columns) * (TILE[1] + gap)
        sheet.paste(picture, (x, y))
        draw.text((x + 8, y + 6), label, fill=(255, 255, 255))
    sheet.save(os.path.join(HERE, "previa_angulos.png"))
    print(sheet.size)


if __name__ == "__main__":
    main()
