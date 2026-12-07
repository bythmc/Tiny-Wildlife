package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia de la luciernaga (LUCIERNAGA_PROMPTS F2), copia de MothAnatomy con otras medidas. Protorax de 0.22 S de largo y 0.32 S de
 * ancho, chato, con la cabeza escondida debajo (pivote atras del borde delantero). Abdomen de 0.48 S bajo los elitros (0.58 S de
 * largo, 0.36 S de ancho) y la linterna de 0.20 S de largo y 0.28 S de ancho que sobresale atras. Hembra: abdomen y linterna mas
 * anchos. Antenas de 0.4 S, patas de 0.35 S. Alas traseras: el abanico del abejorro, de 0.6 S, solo en vuelo.
 */
public final class FireflyAnatomy {
    public static final String NAME = "firefly";

    public static final float HEAD_LENGTH = 0.08f;
    private static final float HEAD_HALF_WIDTH = 0.07f;
    public static final float PRONOTUM_LENGTH = 0.22f;
    private static final float PRONOTUM_HALF_WIDTH = 0.16f;
    private static final float PRONOTUM_UP = 0.05f;
    private static final float PRONOTUM_DOWN = 0.06f;
    public static final float ABDOMEN_LENGTH = 0.48f;
    private static final float ABDOMEN_HALF_WIDTH = 0.13f;
    private static final float ABDOMEN_UP = 0.08f;
    private static final float ABDOMEN_DOWN = 0.08f;
    public static final float LANTERN_LENGTH = 0.20f;
    private static final float LANTERN_HALF_WIDTH = 0.14f;
    private static final float LANTERN_UP = 0.08f;
    private static final float LANTERN_DOWN = 0.10f;
    /** Centro de la linterna, atras del pivote del abdomen (sobresale 0.08 S de los elitros). */
    public static final float LANTERN_CENTER = 0.56f;
    /** La hembra: abdomen y linterna mas anchos. */
    private static final float FEMALE_WIDTH = 1.15f;
    private static final float OVERLAP = 0.02f;
    /** La cabeza queda debajo del protorax: el pivote esta atras del borde delantero. */
    private static final float HEAD_TUCK = 0.05f;
    public static final float HEAD_PIVOT = PRONOTUM_LENGTH * 0.5f - HEAD_TUCK;
    public static final float ABDOMEN_PIVOT = -PRONOTUM_LENGTH * 0.5f + OVERLAP;

    /** Escudo chato y redondo. */
    private static final float[] SHIELD = {0.55f, 0.92f, 1f, 0.95f, 0.8f};
    private static final float[] ROUND = {0.5f, 0.9f, 1f, 0.9f, 0.5f};
    private static final float[] BODY = {0.9f, 1f, 1f, 0.95f, 0.85f};
    /** La linterna cierra redonda atras. */
    private static final float[] LANTERN_PROFILE = {0.95f, 1f, 0.95f, 0.75f, 0.35f};

    public static final Anatomy.Lathe HEAD = lathe(HEAD_LENGTH, HEAD_HALF_WIDTH, HEAD_HALF_WIDTH * 0.8f, HEAD_HALF_WIDTH * 0.8f, ROUND);
    public static final Anatomy.Lathe PRONOTUM = lathe(PRONOTUM_LENGTH, PRONOTUM_HALF_WIDTH, PRONOTUM_UP, PRONOTUM_DOWN, SHIELD);
    public static final Anatomy.Lathe ABDOMEN = lathe(ABDOMEN_LENGTH, ABDOMEN_HALF_WIDTH, ABDOMEN_UP, ABDOMEN_DOWN, BODY);
    public static final Anatomy.Lathe ABDOMEN_FEMALE = lathe(ABDOMEN_LENGTH, ABDOMEN_HALF_WIDTH * FEMALE_WIDTH,
            ABDOMEN_UP * FEMALE_WIDTH, ABDOMEN_DOWN * FEMALE_WIDTH, BODY);
    public static final Anatomy.Lathe LANTERN = lathe(LANTERN_LENGTH, LANTERN_HALF_WIDTH, LANTERN_UP, LANTERN_DOWN, LANTERN_PROFILE);
    public static final Anatomy.Lathe LANTERN_FEMALE = lathe(LANTERN_LENGTH, LANTERN_HALF_WIDTH * FEMALE_WIDTH,
            LANTERN_UP * FEMALE_WIDTH, LANTERN_DOWN * FEMALE_WIDTH, LANTERN_PROFILE);

    /** Elitros: largo y medio ancho (S); alto relativo al ancho (chatos); separacion sobre el abdomen. */
    public static final float ELYTRA_LENGTH = 0.58f;
    public static final float ELYTRA_HALF_WIDTH = 0.18f;
    public static final float ELYTRA_FLATNESS = 0.6f;

    public static final float EYE_SIDE = 0.05f, EYE_UP = -0.005f, EYE_FWD = 0.01f;
    public static final float EYE_RADIUS = 0.028f;

    public static final float ANTENNA_LENGTH = 0.4f;
    public static final float ANTENNA_WIDTH = 0.02f;
    public static final float LEG_LENGTH = 0.35f;
    public static final float LEG_WIDTH = 0.022f;
    public static final float[] HIP_FWD = {0.02f, -0.07f, -0.15f};
    public static final float HIP_SIDE = 0.06f;
    public static final float[] FOOT_FWD = {0.16f, -0.05f, -0.26f};
    public static final float FOOT_SIDE = 0.22f;

    /** Alas traseras (abanico): raiz bajo el borde delantero de los elitros. */
    public static final float WING_ROOT_FWD = -0.13f;
    public static final float WING_ROOT_SIDE = 0.07f;
    public static final float WING_ROOT_UP = 0.08f;
    public static final float WING_LENGTH = 0.6f;

    private static final float STANCE_HEIGHT = 0.12f;
    private static final float NOMINAL_BODY_LENGTH = 0.20f;
    private static final float LEG_REACH_BLOCKS = LEG_LENGTH * NOMINAL_BODY_LENGTH;

    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/firefly.png"),
            STANCE_HEIGHT,
            0f,
            PRONOTUM,
            ABDOMEN,
            0f,
            0f,
            0f,
            new Anatomy.Legs(HIP_FWD, new float[] {HIP_SIDE, HIP_SIDE, HIP_SIDE}, FOOT_FWD,
                    new float[] {FOOT_SIDE, FOOT_SIDE, FOOT_SIDE}, LEG_LENGTH * 0.5f, LEG_LENGTH * 0.5f, LEG_WIDTH, LEG_WIDTH,
                    Anatomy.Knee.RAISED),
            null,
            // Sin sombra (pedido): FireflyModel no la dibuja; la textura solo completa el registro.
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/butterfly_shadow.png"), 0.5f, 0.5f, 0f),
            Anatomy.Lod.atBlocks(6f, 10f, LEG_REACH_BLOCKS),
            null,
            null);

    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, PRONOTUM, ABDOMEN, HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_RADIUS, EYE_RADIUS, EYE_RADIUS, 40, 36, 30));

    private FireflyAnatomy() {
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
