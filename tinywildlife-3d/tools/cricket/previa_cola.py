#!/usr/bin/env python3
"""Previa de la parte de atras del grillo (abdomen, tapa de cola y cercos) desde varios angulos.

Uso: python3 -I previa_cola.py      ->  previa_cola.png
Usa la replica en Python de CricketModel (previa_f2.py): en reposo, sin animacion.
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import previa_f2 as base  # noqa: E402

TILE = (600, 420)
BROWN = (0.55, 0.38, 0.22)
TAIL = (-0.50, 0.0, 0.22)
BODY = (0.10, 0.0, 0.22)

# (rotulo, (giro, elevacion), foco, escala). Giro 0 = de frente, 90 = lado derecho, 180 = de atras.
ANGLES = [
    ("atras, de frente a la cola", (180, 6), TAIL, 520),
    ("atras y arriba", (180, 45), TAIL, 470),
    ("3/4 trasero derecho", (145, 22), TAIL, 470),
    ("3/4 trasero izquierdo", (-145, 22), TAIL, 470),
    ("lado derecho", (90, 4), TAIL, 430),
    ("lado izquierdo", (-90, 4), TAIL, 430),
    ("desde arriba", (0, 90), (-0.50, 0.0, 0.0), 400),
    ("atras y abajo", (160, -32), TAIL, 470),
    ("el grillo entero desde atras", (150, 32), BODY, 205),
]


def main():
    atlas = np.array(Image.open(base.ATLAS).convert("RGBA"))
    pictures = [(label, base.render(atlas, view, TILE, scale, focus, np.array(BROWN))) for label, view, focus, scale in ANGLES]
    columns = 3
    rows = (len(pictures) + columns - 1) // columns
    gap, header = 8, 26
    sheet = Image.new("RGB", (columns * TILE[0] + (columns - 1) * gap, header + rows * (TILE[1] + gap)), (0, 0, 0))
    draw = ImageDraw.Draw(sheet)
    draw.text((6, 6), "PREVIA DE LA COLA DEL GRILLO desde varios angulos (replica en Python de CricketModel: en reposo, sin animacion)",
              fill=(255, 255, 255))
    for index, (label, picture) in enumerate(pictures):
        x = (index % columns) * (TILE[0] + gap)
        y = header + (index // columns) * (TILE[1] + gap)
        sheet.paste(picture, (x, y))
        draw.text((x + 8, y + 6), label, fill=(255, 255, 255))
    sheet.save(os.path.join(HERE, "previa_cola.png"))
    print(sheet.size)


if __name__ == "__main__":
    main()
