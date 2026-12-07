package com.tinywildlife.creature;

/**
 * Perfiles de anillos del cuerpo de la mosca, generados por tools/fly/construir.py (no se editan a mano; FlyAnatomy los usa).
 * Todo en largos de cuerpo (S), como las aranas. Tres partes torneadas de cinco anillos de ocho lados, de adelante hacia atras:
 * cabeza 0.20S (mas ancha que larga), torax 0.40S (la parte mas alta) y abdomen 0.40S.
 *
 * Los perfiles salen de las siluetas de las hojas con el largo fijado por la anatomia; el alto sale del promedio geometrico
 * entre lo que dan la vista de frente y la lateral (se contradicen entre si). Los extremos del torax no bajan de 55% del
 * maximo y el anillo trasero de la cabeza y el delantero del abdomen no pasan de 90% del extremo del torax al que se pegan:
 * esos dos extremos no llevan tapa y quedan metidos dentro del torax.
 */
final class FlyRings {
    private FlyRings() {
    }

    static final float HEAD_LENGTH = 0.20f;
    static final float THORAX_LENGTH = 0.40f;
    static final float ABD_LENGTH = 0.40f;
    static final float[] HEAD_RING_ALONG = {0.0940f, 0.0560f, 0.0000f, -0.0560f, -0.0940f};
    static final float[] HEAD_RING_WIDTH = {0.0254f, 0.1234f, 0.1388f, 0.1068f, 0.0145f};
    static final float[] HEAD_RING_UP = {0.0430f, 0.0848f, 0.1010f, 0.0854f, 0.0181f};
    static final float[] HEAD_RING_DOWN = {0.0274f, 0.1010f, 0.1010f, 0.0729f, 0.0193f};

    static final float[] THORAX_RING_ALONG = {0.1880f, 0.1120f, 0.0000f, -0.1120f, -0.1880f};
    static final float[] THORAX_RING_WIDTH = {0.0634f, 0.0942f, 0.1153f, 0.0871f, 0.0634f};
    static final float[] THORAX_RING_UP = {0.1384f, 0.1741f, 0.1668f, 0.1114f, 0.0958f};
    static final float[] THORAX_RING_DOWN = {0.0575f, 0.1045f, 0.1045f, 0.1045f, 0.0575f};

    static final float[] ABD_RING_ALONG = {0.1880f, 0.1120f, 0.0000f, -0.1120f, -0.1880f};
    static final float[] ABD_RING_WIDTH = {0.0206f, 0.0828f, 0.1094f, 0.0779f, 0.0206f};
    static final float[] ABD_RING_UP = {0.0728f, 0.1432f, 0.1392f, 0.1008f, 0.0192f};
    static final float[] ABD_RING_DOWN = {0.0264f, 0.1104f, 0.1104f, 0.1008f, 0.0448f};
}
