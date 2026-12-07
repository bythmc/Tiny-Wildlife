package com.tinywildlife.creature;

/**
 * Ondas sobre el agua (LIBELULA_PROMPTS F2): anillo global de 32 entradas, sin asignaciones. Cada onda crece de START_RADIUS a
 * END_RADIUS bloques en LIFE_TICKS y su alfa baja a 0; la dibuja el modelo de quien la hizo (OWNER) como un quad horizontal apenas
 * sobre la superficie, en el lote translucido. advance() corre una vez por tick (aunque la llamen varias libelulas).
 */
public final class WaterRipple {
    public static final int SIZE = 32;
    public static final int LIFE_TICKS = 24;
    public static final float START_RADIUS = 0.05f;
    public static final float END_RADIUS = 0.35f;
    /** Altura sobre la superficie del agua (para no pelear con ella). */
    public static final float LIFT = 0.01f;

    public static final double[] X = new double[SIZE];
    public static final double[] Y = new double[SIZE];
    public static final double[] Z = new double[SIZE];
    /** Ticks vividos; LIFE_TICKS o mas = libre. */
    public static final int[] AGE = new int[SIZE];
    public static final int[] OWNER = new int[SIZE];
    private static int next;
    private static long stamp = Long.MIN_VALUE;

    static {
        java.util.Arrays.fill(AGE, LIFE_TICKS);
    }

    private WaterRipple() {
    }

    static void advance(long gameTime) {
        if (gameTime == stamp) {
            return;
        }
        stamp = gameTime;
        for (int i = 0; i < SIZE; i++) {
            if (AGE[i] < LIFE_TICKS) {
                AGE[i]++;
            }
        }
    }

    /** Una onda nueva en (x, surfaceY, z); pisa la mas vieja si el anillo esta lleno. */
    static void emit(int owner, double x, double surfaceY, double z) {
        int i = next;
        next = (next + 1) % SIZE;
        X[i] = x;
        Y[i] = surfaceY + LIFT;
        Z[i] = z;
        AGE[i] = 0;
        OWNER[i] = owner;
    }

    /** Radio de una onda a la edad (en ticks, con fraccion) dada. */
    public static float radius(float age) {
        float t = Math.min(1f, Math.max(0f, age / LIFE_TICKS));
        return START_RADIUS + (END_RADIUS - START_RADIUS) * t;
    }
}
