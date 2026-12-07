package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia de la polilla (POLILLA_PROMPTS F2): la de la mariposa con cuerpo mas grueso y peludo. Largos 0.14 / 0.34 / 0.52 S, anchos
 * 0.20 / 0.26 / 0.22 S; el grosor de cada variedad (body_girth, 1.0 a 1.25) lo multiplica al dibujar. Antenas plumosas de 0.9 S sin
 * maza. Mismos pivotes de alas que la mariposa.
 */
public final class MothAnatomy {
    public static final String NAME = "moth";

    public static final float HEAD_LENGTH = 0.14f;
    public static final float THORAX_LENGTH = 0.34f;
    public static final float ABDOMEN_LENGTH = 0.52f;
    private static final float HEAD_HALF_WIDTH = 0.10f;
    private static final float THORAX_HALF_WIDTH = 0.13f;
    private static final float ABDOMEN_HALF_WIDTH = 0.11f;
    private static final float OVERLAP = 0.03f;
    public static final float HEAD_PIVOT = THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -THORAX_LENGTH * 0.5f + OVERLAP;

    /** Mas redondeado que la mariposa: el pelo denso le da forma de barril. */
    private static final float[] ROUND = {0.45f, 0.9f, 1f, 0.9f, 0.45f};
    private static final float[] TAPER = {0.85f, 1f, 0.95f, 0.7f, 0.35f};

    public static final Anatomy.Lathe HEAD = lathe(HEAD_LENGTH, HEAD_HALF_WIDTH, ROUND);
    public static final Anatomy.Lathe THORAX = lathe(THORAX_LENGTH, THORAX_HALF_WIDTH, ROUND);
    public static final Anatomy.Lathe ABDOMEN = lathe(ABDOMEN_LENGTH, ABDOMEN_HALF_WIDTH, TAPER);

    public static final float EYE_SIDE = 0.07f, EYE_UP = 0.01f, EYE_FWD = 0.02f;
    public static final float EYE_RADIUS = 0.045f;

    /** Antena plumosa: cinta ancha (la textura trae los dientes de alfa); el macho la usa mas ancha (ANTENNA_MALE). */
    public static final float ANTENNA_LENGTH = 0.9f;
    public static final float ANTENNA_WIDTH = 0.07f;
    public static final float ANTENNA_MALE_WIDTH = 0.10f;
    public static final float ANTENNA_SPREAD = 0.6f;
    public static final float ANTENNA_RISE = 0.35f;
    public static final float PROBOSCIS_WIDTH = 0.01f;
    public static final float LEG_LENGTH = 0.5f;
    public static final float LEG_WIDTH = 0.016f;
    public static final float[] HIP_FWD = {0.08f, 0f, -0.08f};
    public static final float HIP_SIDE = 0.07f;
    public static final float[] FOOT_FWD = {0.26f, 0.02f, -0.22f};
    public static final float FOOT_SIDE = 0.32f;

    public static final float FORE_ROOT_FWD = 0.05f;
    public static final float HIND_ROOT_FWD = -0.10f;
    public static final float WING_ROOT_SIDE = 0.10f;
    public static final float WING_ROOT_UP = 0.08f;
    public static final float BODY_GAP = 0.2f;

    private static final float STANCE_HEIGHT = 0.22f;
    private static final float NOMINAL_BODY_LENGTH = 0.16f;
    private static final float LEG_REACH_BLOCKS = LEG_LENGTH * NOMINAL_BODY_LENGTH;

    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/moth.png"),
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
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/moth_shadow.png"), 0.5f, 0.5f, 0f),
            Anatomy.Lod.atBlocks(10f, 24f, LEG_REACH_BLOCKS),
            null,
            null);

    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_RADIUS, EYE_RADIUS, EYE_RADIUS, 30, 26, 24));

    private MothAnatomy() {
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
