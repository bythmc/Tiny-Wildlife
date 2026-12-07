package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia de la mariposa. Todo en largos de cuerpo (S), sobre el eje del cuerpo desde el centro del torax (positivo = adelante,
 * derecha, dorso). Cuerpo por codigo (sin IA): tres partes torneadas finas, cabeza 0.12 / torax 0.30 / abdomen 0.58 S de largo y
 * 0.14 / 0.16 / 0.12 S de ancho (MARIPOSA_PROMPTS F2). Los perfiles usan los 5 anillos de InsectModel (el documento pedia 3: se reusa
 * la malla existente). La posicion de la criatura es el centro del torax, como la mosca.
 */
public final class ButterflyAnatomy {
    public static final String NAME = "butterfly";

    public static final float HEAD_LENGTH = 0.12f;
    public static final float THORAX_LENGTH = 0.30f;
    public static final float ABDOMEN_LENGTH = 0.58f;
    private static final float HEAD_HALF_WIDTH = 0.07f;
    private static final float THORAX_HALF_WIDTH = 0.08f;
    private static final float ABDOMEN_HALF_WIDTH = 0.06f;
    /** Cabeza y abdomen se meten esto en el torax para tapar la union. */
    private static final float OVERLAP = 0.02f;
    public static final float HEAD_PIVOT = THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -THORAX_LENGTH * 0.5f + OVERLAP;

    /** Perfil de 5 anillos de adelante hacia atras: fraccion del medio ancho en cada anillo (punta, hombro, centro, hombro, punta). */
    private static final float[] ROUND = {0.35f, 0.85f, 1f, 0.85f, 0.35f};
    /** El abdomen se afina hacia la cola. */
    private static final float[] TAPER = {0.8f, 1f, 0.9f, 0.6f, 0.25f};

    public static final Anatomy.Lathe HEAD = lathe(HEAD_LENGTH, HEAD_HALF_WIDTH, ROUND);
    public static final Anatomy.Lathe THORAX = lathe(THORAX_LENGTH, THORAX_HALF_WIDTH, ROUND);
    public static final Anatomy.Lathe ABDOMEN = lathe(ABDOMEN_LENGTH, ABDOMEN_HALF_WIDTH, TAPER);

    /** Ojos oscuros, casi del ancho de la cabeza: en la mariposa son grandes y redondos. */
    public static final float EYE_SIDE = 0.055f, EYE_UP = 0.01f, EYE_FWD = 0.01f;
    public static final float EYE_RADIUS = 0.04f;

    /** Antenas con maza: largo, raiz sobre el frente de la cabeza y abertura hacia afuera y arriba (fraccion de la direccion). */
    public static final float ANTENNA_LENGTH = 0.8f;
    public static final float ANTENNA_WIDTH = 0.012f;
    public static final float ANTENNA_SPREAD = 0.45f;
    public static final float ANTENNA_RISE = 0.55f;
    /** Probóscide: largo extendida y ancho. */
    public static final float PROBOSCIS_LENGTH = 0.35f;
    public static final float PROBOSCIS_WIDTH = 0.008f;
    /** Patas: 3 por lado, cortas, solo posada; caderas bajo el torax. */
    public static final float LEG_LENGTH = 0.5f;
    public static final float LEG_WIDTH = 0.012f;
    public static final float[] HIP_FWD = {0.08f, 0f, -0.08f};
    public static final float HIP_SIDE = 0.05f;
    public static final float[] FOOT_FWD = {0.28f, 0.02f, -0.24f};
    public static final float FOOT_SIDE = 0.32f;

    /** Pivotes de las alas en el torax (F2): delantero 0.10 S del eje y 0.05 S adelante; trasero 0.10 S del eje y 0.10 S atras. */
    public static final float FORE_ROOT_FWD = 0.05f;
    public static final float HIND_ROOT_FWD = -0.10f;
    public static final float WING_ROOT_SIDE = 0.10f;
    public static final float WING_ROOT_UP = 0.06f;
    /** El largo del ala sale de la envergadura: (span - BODY_GAP) / 2. */
    public static final float BODY_GAP = 0.2f;

    /** Altura del centro del torax sobre la superficie posada: las patas de 0.5 S dejan el vientre a ~0.12 S. */
    private static final float STANCE_HEIGHT = 0.2f;
    /** Igual que body_length de butterfly.json: fija el LOD en bloques (10 y 24, F2). */
    private static final float NOMINAL_BODY_LENGTH = 0.16f;
    private static final float LEG_REACH_BLOCKS = LEG_LENGTH * NOMINAL_BODY_LENGTH;

    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/butterfly.png"),
            STANCE_HEIGHT,
            0f,
            THORAX,
            ABDOMEN,
            0f,
            0f,
            0f,
            new Anatomy.Legs(HIP_FWD, new float[] {HIP_SIDE, HIP_SIDE, HIP_SIDE}, FOOT_FWD,
                    new float[] {FOOT_SIDE, FOOT_SIDE, FOOT_SIDE}, LEG_LENGTH * 0.5f, LEG_LENGTH * 0.5f, LEG_WIDTH, LEG_WIDTH,
                    Anatomy.Knee.RAISED),
            null,
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/butterfly_shadow.png"), 0.5f, 0.5f, 0f),
            Anatomy.Lod.atBlocks(10f, 24f, LEG_REACH_BLOCKS),
            null,
            null);

    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_RADIUS, EYE_RADIUS, EYE_RADIUS, 40, 34, 30));

    private ButterflyAnatomy() {
    }

    private static Anatomy.Lathe lathe(float length, float halfWidth, float[] profile) {
        float[] along = new float[profile.length];
        float[] width = new float[profile.length];
        for (int i = 0; i < profile.length; i++) {
            along[i] = length * (0.5f - i / (float) (profile.length - 1));
            width[i] = halfWidth * profile[i];
        }
        return new Anatomy.Lathe(length, along, width, width.clone(), width.clone());
    }
}
