package com.tinywildlife.creature;

/**
 * Proporciones del cuerpo del grillo (cabeza, torax y abdomen), en largos de cuerpo (S). Generado por tools/cricket/grillo_construir.py
 * desde las hojas de arte: la forma de cada parte sale de las siluetas, el largo y el ancho los fija el CONTEXTO y el alto es igual al
 * ancho (cuerpo cilindrico). El primer anillo del abdomen se achica al 90 % del ultimo del torax para no dejar hueco en la union.
 */
final class CricketRings {
    private CricketRings() {
    }

    static final float HEAD_LENGTH = 0.11f;
    static final float[] HEAD_RING_ALONG = {0.0517f, 0.0308f, 0.0000f, -0.0308f, -0.0517f};
    static final float[] HEAD_RING_WIDTH = {0.0343f, 0.0876f, 0.0882f, 0.0681f, 0.0364f};
    static final float[] HEAD_RING_UP = {0.0348f, 0.0860f, 0.0920f, 0.0729f, 0.0489f};
    static final float[] HEAD_RING_DOWN = {0.0812f, 0.0915f, 0.0523f, 0.0741f, 0.0414f};

    static final float THORAX_LENGTH = 0.30f;
    static final float[] THORAX_RING_ALONG = {0.1410f, 0.0840f, 0.0000f, -0.0840f, -0.1410f};
    static final float[] THORAX_RING_WIDTH = {0.0708f, 0.0916f, 0.1010f, 0.0656f, 0.0626f};
    static final float[] THORAX_RING_UP = {0.0779f, 0.1008f, 0.0884f, 0.0679f, 0.0501f};
    static final float[] THORAX_RING_DOWN = {0.0566f, 0.0733f, 0.0884f, 0.0722f, 0.0620f};

    static final float ABD_LENGTH = 0.59f;
    static final float[] ABD_RING_ALONG = {0.2773f, 0.1652f, 0.0000f, -0.1652f, -0.2773f};
    static final float[] ABD_RING_WIDTH = {0.0564f, 0.1022f, 0.1132f, 0.0950f, 0.0521f};
    static final float[] ABD_RING_UP = {0.0451f, 0.1124f, 0.1048f, 0.0760f, 0.0573f};
    static final float[] ABD_RING_DOWN = {0.0558f, 0.1066f, 0.1048f, 0.0760f, 0.0525f};
}
