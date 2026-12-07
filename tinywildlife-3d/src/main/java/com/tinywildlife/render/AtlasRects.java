package com.tinywildlife.render;

import com.tinywildlife.creature.Anatomy;

/**
 * Zonas de los atlas de arana (256x256, el mismo reparto para todas las especies), en texels.
 * Cada parte del cuerpo tiene una piel desplegada: 8 columnas (los sectores alrededor, empezando por arriba a la derecha y siguiendo hacia abajo) por 4 filas
 * (los tramos entre anillos, del frente hacia atras). Si se repinta el atlas hay que mantener estas posiciones.
 */
final class AtlasRects {
    static final int SIZE = 256;
    /** Se recorta una fraccion de texel por borde para que el muestreo no tome el pixel de la celda vecina. */
    private static final float INSET = 0.02f;

    static final int SKIN_SECTOR_WIDTH = 14;
    static final int SKIN_SEGMENT_HEIGHT = 12;

    static final Skin CEPHALOTHORAX = Skin.of(0, 0);
    static final Skin ABDOMEN = Skin.of(0, 52);
    static final Rect CEPHALOTHORAX_FRONT_CAP = Rect.of(0, 104, 28, 32);
    static final Rect ABDOMEN_BACK_CAP = Rect.of(32, 104, 28, 26);

    static final Rect LEG_UPPER = Rect.of(0, 164, 20, 4);
    static final Rect LEG_LOWER = Rect.of(0, 170, 20, 3);
    static final Rect PALP = Rect.of(0, 176, 10, 3);
    /** Hilo de seda: solo lo usan las especies que cuelgan. */
    static final Rect SILK = Rect.of(24, 164, 3, 12);

    private AtlasRects() {
    }

    record Rect(float u0, float v0, float u1, float v1) {
        static Rect of(int x, int y, int w, int h) {
            return new Rect((x + INSET) / SIZE, (y + INSET) / SIZE, (x + w - INSET) / SIZE, (y + h - INSET) / SIZE);
        }
    }

    /** cells[tramo][sector]. */
    record Skin(Rect[][] cells) {
        static Skin of(int x, int y) {
            int segments = Anatomy.RING_COUNT - 1;
            Rect[][] cells = new Rect[segments][Anatomy.SECTORS];
            for (int j = 0; j < segments; j++) {
                for (int k = 0; k < Anatomy.SECTORS; k++) {
                    cells[j][k] = Rect.of(x + k * SKIN_SECTOR_WIDTH, y + j * SKIN_SEGMENT_HEIGHT,
                            SKIN_SECTOR_WIDTH, SKIN_SEGMENT_HEIGHT);
                }
            }
            return new Skin(cells);
        }

        Rect cell(int segment, int sector) {
            return cells[segment][sector];
        }
    }
}
