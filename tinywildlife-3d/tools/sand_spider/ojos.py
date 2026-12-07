"""Fase 1 de la arenera, paso 4b: los seis ojos, estampados por codigo sobre la piel del cefalotorax.

Tres pares (el central en el frente, uno a cada lado), como en la hoja de frente. Cada ojo es de 4 x 3 texels (~0.02 S, como en la hoja): en el
frente del cefalotorax un texel mide ~0.005 S de ancho y ~0.007 S de alto, asi que sale casi redondo. El central cruza la costura
del dorso (columnas 13 y 0 de la piel): por eso se escribe con modulo.
"""
import numpy as np

import atlas
import hornear

EYE_W = 4
EYE_H = 3
DARK = atlas.RAMP[0]
GLINT = atlas.RAMP[4]
# (x, y) de la esquina de cada ojo en la piel (112 x 48); fila 0 = borde del frente.
SKIN_W = hornear.SECTORS * hornear.CELL_W
CENTER_Y = 3
SIDE_Y = 5
EYES = (
    (SKIN_W - 5, CENTER_Y), (1, CENTER_Y),  # central: a ambos lados de la costura, con 2 texels entre los dos
    (16, SIDE_Y), (22, SIDE_Y),  # lateral derecho (sector 1)
    (SKIN_W - 1 - (16 + EYE_W - 1), SIDE_Y), (SKIN_W - 1 - (22 + EYE_W - 1), SIDE_Y),  # lateral izquierdo, espejado
)


def stamp(skin):
    out = skin.copy()
    for x, y in EYES:
        for dy in range(EYE_H):
            for dx in range(EYE_W):
                out[y + dy, (x + dx) % SKIN_W] = DARK
        out[y, x % SKIN_W] = GLINT
    return out
