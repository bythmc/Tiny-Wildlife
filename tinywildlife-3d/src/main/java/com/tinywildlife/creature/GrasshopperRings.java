package com.tinywildlife.creature;

/**
 * Proporciones del cuerpo del saltamontes (cabeza, torax y abdomen), en largos de cuerpo (S). Generado por
 * tools/grasshopper/saltamontes_construir.py desde las hojas de arte: la forma de cada parte sale de las siluetas; el largo, el ancho
 * y el alto total los fija el script. La cabeza y el torax son mas altos que anchos; el primer anillo del abdomen se achica al 90 %
 * del ultimo del torax para no dejar hueco en la union.
 */
final class GrasshopperRings {
    private GrasshopperRings() {
    }

    static final float HEAD_LENGTH = 0.14f;
    static final float[] HEAD_RING_ALONG = {0.0658f, 0.0392f, 0.0000f, -0.0392f, -0.0658f};
    static final float[] HEAD_RING_WIDTH = {0.0352f, 0.0477f, 0.0640f, 0.0506f, 0.0352f};
    static final float[] HEAD_RING_UP = {0.0640f, 0.0770f, 0.0948f, 0.0874f, 0.0640f};
    static final float[] HEAD_RING_DOWN = {0.0640f, 0.1111f, 0.0948f, 0.0667f, 0.0640f};

    static final float THORAX_LENGTH = 0.32f;
    static final float[] THORAX_RING_ALONG = {0.1504f, 0.0896f, 0.0000f, -0.0896f, -0.1504f};
    static final float[] THORAX_RING_WIDTH = {0.0539f, 0.0603f, 0.0777f, 0.0870f, 0.0539f};
    static final float[] THORAX_RING_UP = {0.1292f, 0.1292f, 0.1292f, 0.1292f, 0.0608f};
    static final float[] THORAX_RING_DOWN = {0.0608f, 0.0608f, 0.0608f, 0.0608f, 0.0608f};

    static final float ABD_LENGTH = 0.54f;
    static final float[] ABD_RING_ALONG = {0.2538f, 0.1512f, 0.0000f, -0.1512f, -0.2538f};
    static final float[] ABD_RING_WIDTH = {0.0485f, 0.0776f, 0.0793f, 0.0665f, 0.0365f};
    static final float[] ABD_RING_UP = {0.0534f, 0.0795f, 0.0689f, 0.0532f, 0.0368f};
    static final float[] ABD_RING_DOWN = {0.0534f, 0.0728f, 0.0637f, 0.0532f, 0.0368f};
}
