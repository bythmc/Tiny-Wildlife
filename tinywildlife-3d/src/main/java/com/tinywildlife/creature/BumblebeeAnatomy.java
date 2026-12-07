package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia del abejorro (ABEJORRO_PROMPTS F2): rechoncho. Largos 0.16 / 0.34 / 0.50 S, anchos 0.36 / 0.50 / 0.48 S (medios anchos
 * 0.18 / 0.25 / 0.24). Antenas de 0.5 S con codo, probóscide de 0.3 S, patas de 0.45 S. Las alas salen del dorso del torax; el
 * abanico de vuelo mide la media envergadura ((span - BODY_GAP) / 2).
 */
public final class BumblebeeAnatomy {
    public static final String NAME = "bumblebee";

    public static final float HEAD_LENGTH = 0.16f;
    public static final float THORAX_LENGTH = 0.34f;
    public static final float ABDOMEN_LENGTH = 0.50f;
    private static final float HEAD_HALF_WIDTH = 0.18f;
    private static final float THORAX_HALF_WIDTH = 0.25f;
    private static final float ABDOMEN_HALF_WIDTH = 0.24f;
    private static final float OVERLAP = 0.04f;
    public static final float HEAD_PIVOT = THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -THORAX_LENGTH * 0.5f + OVERLAP;

    /** Barril peludo: torax casi esfera, abdomen redondo atras. */
    private static final float[] ROUND = {0.55f, 0.92f, 1f, 0.92f, 0.55f};
    private static final float[] REAR = {0.8f, 1f, 0.98f, 0.8f, 0.4f};

    public static final Anatomy.Lathe HEAD = lathe(HEAD_LENGTH, HEAD_HALF_WIDTH, ROUND);
    public static final Anatomy.Lathe THORAX = lathe(THORAX_LENGTH, THORAX_HALF_WIDTH, ROUND);
    public static final Anatomy.Lathe ABDOMEN = lathe(ABDOMEN_LENGTH, ABDOMEN_HALF_WIDTH, REAR);

    public static final float EYE_SIDE = 0.12f, EYE_UP = 0.02f, EYE_FWD = 0.01f;
    public static final float EYE_RADIUS = 0.06f;

    /** Antena acodada: escapo (BASE_SHARE del largo) hacia adelante y arriba, flagelo hacia afuera y abajo. */
    public static final float ANTENNA_LENGTH = 0.5f;
    public static final float ANTENNA_BASE_SHARE = 0.4f;
    public static final float ANTENNA_WIDTH = 0.03f;
    public static final float PROBOSCIS_LENGTH = 0.3f;
    public static final float PROBOSCIS_WIDTH = 0.02f;
    public static final float LEG_LENGTH = 0.45f;
    public static final float LEG_WIDTH = 0.03f;
    public static final float[] HIP_FWD = {0.09f, 0f, -0.09f};
    public static final float HIP_SIDE = 0.10f;
    public static final float[] FOOT_FWD = {0.24f, 0.02f, -0.22f};
    public static final float FOOT_SIDE = 0.30f;
    /** Canasta de polen en la tibia trasera: a esta fraccion de la pata desde la rodilla. */
    public static final float BASKET_ALONG = 0.45f;

    public static final float FORE_ROOT_FWD = 0.06f;
    public static final float HIND_ROOT_FWD = -0.04f;
    public static final float WING_ROOT_SIDE = 0.12f;
    public static final float WING_ROOT_UP = 0.17f;
    /** Ancho del cuerpo que no cuenta en la envergadura. */
    public static final float BODY_GAP = 0.3f;

    private static final float STANCE_HEIGHT = 0.30f;
    private static final float NOMINAL_BODY_LENGTH = 0.20f;
    private static final float LEG_REACH_BLOCKS = LEG_LENGTH * NOMINAL_BODY_LENGTH;

    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/bumblebee.png"),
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
            // La sombra es la de la mariposa (ovalo de 3 escalones): no se duplica (ARTE_CODIGO_BASE).
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/butterfly_shadow.png"), 0.5f, 0.5f, 0f),
            Anatomy.Lod.atBlocks(10f, 24f, LEG_REACH_BLOCKS),
            null,
            null);

    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_RADIUS, EYE_RADIUS, EYE_RADIUS, 22, 20, 24));

    private BumblebeeAnatomy() {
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
