package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia de la damisela (DAMSELFLY_PROMPTS F2), copia de DragonflyAnatomy mas fina. Cabeza 0.10 S de largo y 0.20 S de ancho con
 * los ojos separados a los lados (no se tocan); torax 0.18 S; abdomen en 3 eslabones de 0.24 S, anchos 0.045 / 0.035 / 0.035 S.
 * Patas de 0.30 S (solo posada). Alas: 4 iguales, raices a +-0.04 S del centro del torax; largo (span - BODY_GAP) / 2.
 */
public final class DamselflyAnatomy {
    public static final String NAME = "damselfly";

    public static final float HEAD_LENGTH = 0.10f;
    public static final float THORAX_LENGTH = 0.18f;
    public static final float SEGMENT_LENGTH = 0.24f;
    public static final int SEGMENTS = 3;
    /** La cabeza propia es angosta; el ancho de 0.20 S lo dan los ojos a los costados. */
    private static final float HEAD_HALF_WIDTH = 0.05f;
    private static final float THORAX_HALF_WIDTH = 0.045f;
    private static final float THORAX_UP = 0.055f;
    private static final float THORAX_DOWN = 0.05f;
    /** Medio ancho de cada eslabon (0.045 / 0.035 / 0.035 S de ancho). */
    public static final float[] SEGMENT_HALF_WIDTH = {0.0225f, 0.0175f, 0.0175f};
    private static final float OVERLAP = 0.01f;
    public static final float HEAD_PIVOT = THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -THORAX_LENGTH * 0.5f + OVERLAP;

    /** Cabeza ancha y corta (martillo): casi el mismo ancho de punta a punta. */
    private static final float[] HEAD_PROFILE = {0.7f, 0.95f, 1f, 0.95f, 0.7f};
    private static final float[] THORAX_PROFILE = {0.75f, 0.97f, 1f, 0.95f, 0.7f};
    private static final float[] SEGMENT_PROFILE = {0.88f, 1f, 1f, 0.97f, 0.9f};
    /** La punta se ensancha apenas (los apendices) antes de cerrar. */
    private static final float[] TIP_PROFILE = {0.95f, 1f, 1.05f, 0.95f, 0.6f};

    public static final Anatomy.Lathe HEAD = lathe(HEAD_LENGTH, HEAD_HALF_WIDTH, HEAD_HALF_WIDTH * 0.8f, HEAD_HALF_WIDTH * 0.8f,
            HEAD_PROFILE);
    public static final Anatomy.Lathe THORAX = lathe(THORAX_LENGTH, THORAX_HALF_WIDTH, THORAX_UP, THORAX_DOWN, THORAX_PROFILE);
    public static final Anatomy.Lathe[] SEGMENT = {
            lathe(SEGMENT_LENGTH, SEGMENT_HALF_WIDTH[0], SEGMENT_HALF_WIDTH[0], SEGMENT_HALF_WIDTH[0], SEGMENT_PROFILE),
            lathe(SEGMENT_LENGTH, SEGMENT_HALF_WIDTH[1], SEGMENT_HALF_WIDTH[1], SEGMENT_HALF_WIDTH[1], SEGMENT_PROFILE),
            lathe(SEGMENT_LENGTH, SEGMENT_HALF_WIDTH[2], SEGMENT_HALF_WIDTH[2], SEGMENT_HALF_WIDTH[2], TIP_PROFILE)};

    /** Ojos: esferas a los costados de la cabeza, separadas (0.065 + 0.035 = 0.10 S de cada lado: 0.20 S de ancho). */
    public static final float EYE_SIDE = 0.065f, EYE_UP = 0.008f, EYE_FWD = 0.005f;
    public static final float EYE_RADIUS = 0.035f;

    public static final float LEG_LENGTH = 0.30f;
    public static final float LEG_WIDTH = 0.010f;
    public static final float[] HIP_FWD = {0.04f, 0.0f, -0.04f};
    public static final float HIP_SIDE = 0.022f;
    public static final float[] FOOT_FWD = {0.14f, 0.04f, -0.06f};
    public static final float FOOT_SIDE = 0.11f;

    public static final float FORE_ROOT_FWD = 0.04f;
    public static final float HIND_ROOT_FWD = -0.03f;
    public static final float WING_ROOT_SIDE = 0.04f;
    public static final float WING_ROOT_UP = 0.05f;
    /** Ancho del cuerpo que no cuenta en la envergadura: largo del ala = (span - BODY_GAP) / 2. */
    public static final float BODY_GAP = 0.09f;
    /** Ala de 40x8 texels. */
    public static final float WING_ASPECT = 8f / 40f;

    private static final float STANCE_HEIGHT = 0.10f;
    private static final float NOMINAL_BODY_LENGTH = 0.34f;
    private static final float LEG_REACH_BLOCKS = LEG_LENGTH * NOMINAL_BODY_LENGTH;

    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/damselfly.png"),
            STANCE_HEIGHT,
            0f,
            THORAX,
            SEGMENT[0],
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

    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, SEGMENT[0], HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_RADIUS, EYE_RADIUS, EYE_RADIUS, 79, 176, 232));

    private DamselflyAnatomy() {
    }

    private static Anatomy.Lathe lathe(float length, float halfWidth, float up, float down, float[] profile) {
        float[] along = new float[profile.length];
        float[] width = new float[profile.length];
        float[] ups = new float[profile.length];
        float[] downs = new float[profile.length];
        for (int i = 0; i < profile.length; i++) {
            along[i] = length * (0.5f - i / (float) (profile.length - 1));
            width[i] = halfWidth * profile[i];
            ups[i] = up * profile[i];
            downs[i] = down * profile[i];
        }
        return new Anatomy.Lathe(length, along, width, ups, downs);
    }
}
