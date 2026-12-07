package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Anatomia de la libelula (LIBELULA_PROMPTS F2): larga y fina. Cabeza 0.08 S de largo y 0.14 S de ancho (ojos grandes que se tocan
 * arriba); torax 0.20 S, 0.13 S de ancho y mas alto que ancho; abdomen en 3 eslabones articulados de 0.24 S, anchos 0.07 / 0.05 /
 * 0.05 S. Patas de 0.30 S, cercos de 0.06 S. Alas: raices a +-0.06 S del centro del torax y a 0.065 S del eje; largo
 * (span - BODY_GAP) / 2.
 */
public final class DragonflyAnatomy {
    public static final String NAME = "dragonfly";

    public static final float HEAD_LENGTH = 0.08f;
    public static final float THORAX_LENGTH = 0.20f;
    public static final float SEGMENT_LENGTH = 0.24f;
    public static final int SEGMENTS = 3;
    private static final float HEAD_HALF_WIDTH = 0.07f;
    private static final float THORAX_HALF_WIDTH = 0.065f;
    /** Torax mas alto que ancho: alto sobre el eje y bajo el eje. */
    private static final float THORAX_UP = 0.085f;
    private static final float THORAX_DOWN = 0.075f;
    /** Medio ancho de cada eslabon (0.07 / 0.05 / 0.05 S de ancho). */
    public static final float[] SEGMENT_HALF_WIDTH = {0.035f, 0.025f, 0.025f};
    private static final float OVERLAP = 0.01f;
    public static final float HEAD_PIVOT = THORAX_LENGTH * 0.5f - OVERLAP;
    public static final float ABDOMEN_PIVOT = -THORAX_LENGTH * 0.5f + OVERLAP;

    private static final float[] ROUND = {0.55f, 0.92f, 1f, 0.92f, 0.55f};
    private static final float[] THORAX_PROFILE = {0.75f, 0.97f, 1f, 0.95f, 0.7f};
    /** Eslabones: casi cilindros que se angostan un poco en las juntas; el ultimo termina en punta roma. */
    private static final float[] SEGMENT_PROFILE = {0.85f, 1f, 1f, 0.97f, 0.88f};
    private static final float[] TIP_PROFILE = {0.95f, 1f, 0.95f, 0.8f, 0.5f};

    public static final Anatomy.Lathe HEAD = lathe(HEAD_LENGTH, HEAD_HALF_WIDTH, HEAD_HALF_WIDTH * 0.9f, HEAD_HALF_WIDTH * 0.8f, ROUND);
    public static final Anatomy.Lathe THORAX = lathe(THORAX_LENGTH, THORAX_HALF_WIDTH, THORAX_UP, THORAX_DOWN, THORAX_PROFILE);
    public static final Anatomy.Lathe[] SEGMENT = {
            lathe(SEGMENT_LENGTH, SEGMENT_HALF_WIDTH[0], SEGMENT_HALF_WIDTH[0], SEGMENT_HALF_WIDTH[0], SEGMENT_PROFILE),
            lathe(SEGMENT_LENGTH, SEGMENT_HALF_WIDTH[1], SEGMENT_HALF_WIDTH[1], SEGMENT_HALF_WIDTH[1], SEGMENT_PROFILE),
            lathe(SEGMENT_LENGTH, SEGMENT_HALF_WIDTH[2], SEGMENT_HALF_WIDTH[2], SEGMENT_HALF_WIDTH[2], TIP_PROFILE)};

    /** Ojos: dos esferas grandes a los lados de la cabeza que se tocan arriba. */
    public static final float EYE_SIDE = 0.034f, EYE_UP = 0.022f, EYE_FWD = 0.004f;
    public static final float EYE_RADIUS = 0.046f;

    public static final float LEG_LENGTH = 0.30f;
    public static final float LEG_WIDTH = 0.012f;
    /** Caderas bajo el torax, de adelante hacia atras; pies (posada) adelante y a los costados. */
    public static final float[] HIP_FWD = {0.05f, 0.0f, -0.05f};
    public static final float HIP_SIDE = 0.03f;
    public static final float[] FOOT_FWD = {0.16f, 0.06f, -0.04f};
    public static final float FOOT_SIDE = 0.12f;
    public static final float CERCUS_LENGTH = 0.06f;
    public static final float CERCUS_WIDTH = 0.012f;

    public static final float FORE_ROOT_FWD = 0.06f;
    public static final float HIND_ROOT_FWD = -0.06f;
    public static final float WING_ROOT_SIDE = 0.065f;
    public static final float WING_ROOT_UP = 0.07f;
    /** Ancho del cuerpo que no cuenta en la envergadura: largo del ala = (span - BODY_GAP) / 2. */
    public static final float BODY_GAP = 0.13f;
    /** Las traseras miden 36/40 de las delanteras (atlas) y son mas anchas. */
    public static final float HIND_LENGTH_SHARE = 0.9f;
    public static final float FORE_ASPECT = 10f / 40f;
    public static final float HIND_ASPECT = 14f / 36f;

    private static final float STANCE_HEIGHT = 0.12f;
    private static final float NOMINAL_BODY_LENGTH = 0.45f;
    private static final float LEG_REACH_BLOCKS = LEG_LENGTH * NOMINAL_BODY_LENGTH;

    public static final Anatomy BASE = new Anatomy(
            NAME,
            new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/dragonfly.png"),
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
            // La sombra es la de la mariposa (ovalo de 3 escalones): no se duplica (ARTE_CODIGO_BASE).
            new Anatomy.Shadow(new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/butterfly_shadow.png"), 0.5f, 0.5f, 0f),
            Anatomy.Lod.atBlocks(10f, 24f, LEG_REACH_BLOCKS),
            null,
            null);

    public static final InsectAnatomy SPEC = new InsectAnatomy(BASE, HEAD, THORAX, SEGMENT[0], HEAD_PIVOT, ABDOMEN_PIVOT,
            new InsectAnatomy.Eye(EYE_SIDE, EYE_UP, EYE_FWD, EYE_RADIUS, EYE_RADIUS, EYE_RADIUS, 63, 167, 154));

    private DragonflyAnatomy() {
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
