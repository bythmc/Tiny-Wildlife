package com.tinywildlife.web;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Una telarana de esquina. Es una entidad de cliente puro: no es un bloque, no existe en el servidor ni se guarda.
 * Vive en una celda de aire con un bloque entero sobre cada eje; "sx, sy, sz" dicen de que lado esta cada uno
 * (+1 o -1). El vertice es la esquina de esa celda donde se juntan los tres bloques.
 *
 * La tela cruza la esquina en diagonal: sus tres puntas se prenden de las tres aristas que salen del vertice, a
 * "tip[eje]" bloques de el.
 */
public final class Web {
    /** Una tela con puntas a menos de 0.55 parece un detalle perdido; de mas de 0.9, una cortina. */
    private static final float MIN_RADIUS = 0.55f;
    private static final float MAX_RADIUS = 0.9f;
    /** Cada punta se aparta un poco del radio, para que el triangulo no salga parejo. */
    private static final float TIP_SPREAD_MIN = 0.8f;
    private static final float TIP_SPREAD_MAX = 1.1f;
    /** La arista de la celda mide 1: una punta mas alla de esto saldria del aire. */
    private static final float MAX_TIP = 0.95f;
    public static final int VARIANTS = 4;

    public final int vertexX;
    public final int vertexY;
    public final int vertexZ;
    public final int airX;
    public final int airY;
    public final int airZ;
    public final int signX;
    public final int signY;
    public final int signZ;
    public final int serial;
    /** La punta mas lejana; sirve para descartar la tela por distancia y por campo de vision. */
    public final float radius;
    /** Distancia del vertice a la punta que se prende de la arista de cada eje (X, Y, Z). */
    public final float[] tip = new float[3];
    /** Variante del dibujo y espejado de cada uno de los tres sectores de la tela. */
    public final int[] variant = new int[3];
    public final boolean[] flip = new boolean[3];
    public int light = LightTexture.FULL_BRIGHT;

    public Web(int airX, int airY, int airZ, int signX, int signY, int signZ, int serial, long seed) {
        this.airX = airX;
        this.airY = airY;
        this.airZ = airZ;
        this.signX = signX;
        this.signY = signY;
        this.signZ = signZ;
        this.vertexX = airX + (signX > 0 ? 1 : 0);
        this.vertexY = airY + (signY > 0 ? 1 : 0);
        this.vertexZ = airZ + (signZ > 0 ? 1 : 0);
        this.serial = serial;
        RandomSource rng = RandomSource.create(seed);
        float base = Mth.lerp(rng.nextFloat(), MIN_RADIUS, MAX_RADIUS);
        float longest = 0f;
        for (int axis = 0; axis < 3; axis++) {
            tip[axis] = Math.min(MAX_TIP, base * Mth.lerp(rng.nextFloat(), TIP_SPREAD_MIN, TIP_SPREAD_MAX));
            longest = Math.max(longest, tip[axis]);
            variant[axis] = rng.nextInt(VARIANTS);
            flip[axis] = rng.nextBoolean();
        }
        this.radius = longest;
    }

    /** Lado (+1 o -1) del bloque solido en un eje: 0 = X, 1 = Y, 2 = Z. */
    public int sign(int axis) {
        return axis == 0 ? signX : axis == 1 ? signY : signZ;
    }

    public long vertexKey() {
        return net.minecraft.core.BlockPos.asLong(vertexX, vertexY, vertexZ);
    }
}
