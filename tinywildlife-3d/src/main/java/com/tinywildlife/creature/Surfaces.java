package com.tinywildlife.creature;

import net.minecraft.util.Mth;

/**
 * Las seis normales posibles de una superficie en un mundo de bloques, con la base tangente de cada una.
 * El rumbo de una entidad es un angulo en el plano tangente: adelante = T1 * cos + T2 * sen.
 * Sobre el suelo (UP) T1 = +X y T2 = +Z, igual que antes de existir el trepado.
 */
public final class Surfaces {
    public static final int UP = 0;
    public static final int DOWN = 1;
    public static final int EAST = 2;
    public static final int WEST = 3;
    public static final int SOUTH = 4;
    public static final int NORTH = 5;

    public static final float[] NX = {0f, 0f, 1f, -1f, 0f, 0f};
    public static final float[] NY = {1f, -1f, 0f, 0f, 0f, 0f};
    public static final float[] NZ = {0f, 0f, 0f, 0f, 1f, -1f};

    // En las paredes T2 apunta siempre hacia arriba: un rumbo de +90 grados es "subir".
    private static final float[][] T1 = {
            {1f, 0f, 0f}, {1f, 0f, 0f}, {0f, 0f, 1f}, {0f, 0f, 1f}, {1f, 0f, 0f}, {1f, 0f, 0f}};
    private static final float[][] T2 = {
            {0f, 0f, 1f}, {0f, 0f, 1f}, {0f, 1f, 0f}, {0f, 1f, 0f}, {0f, 1f, 0f}, {0f, 1f, 0f}};

    private Surfaces() {
    }

    public static int normalFor(int axis, int sign) {
        return switch (axis) {
            case 0 -> sign > 0 ? EAST : WEST;
            case 1 -> sign > 0 ? UP : DOWN;
            default -> sign > 0 ? SOUTH : NORTH;
        };
    }

    /** Eje de la normal: 0 = X, 1 = Y, 2 = Z. */
    public static int axisOf(int normal) {
        return normal < 2 ? 1 : normal < 4 ? 0 : 2;
    }

    public static int signOf(int normal) {
        return (normal & 1) == 0 ? 1 : -1;
    }

    public static void forward(int normal, float heading, float[] out) {
        float cos = Mth.cos(heading);
        float sin = Mth.sin(heading);
        float[] t1 = T1[normal];
        float[] t2 = T2[normal];
        out[0] = t1[0] * cos + t2[0] * sin;
        out[1] = t1[1] * cos + t2[1] * sin;
        out[2] = t1[2] * cos + t2[2] * sin;
    }

    /** Rumbo (angulo en el plano de esa normal) que corresponde a un vector tangente. */
    public static float headingFor(int normal, float x, float y, float z) {
        float[] t1 = T1[normal];
        float[] t2 = T2[normal];
        float along1 = x * t1[0] + y * t1[1] + z * t1[2];
        float along2 = x * t2[0] + y * t2[1] + z * t2[2];
        return (float) Math.atan2(along2, along1);
    }
}
