package com.tinywildlife.creature;

/**
 * Polen del zumbido de polinizacion (ABEJORRO_PROMPTS F2): anillo global de 128 particulas, sin asignaciones. Cada rafaga suelta 4 a
 * 6 que caen con gravedad 0.002 bl/tick^2 durante 20 a 30 ticks. Avanza una vez por tick de juego (lo llama el primer abejorro que
 * piensa en ese tick); las dibuja BumblebeeModel junto a su dueno, en el mismo lote.
 */
public final class PollenPuff {
    public static final int SIZE = 128;
    private static final float GRAVITY = 0.002f;
    private static final float SPREAD = 0.012f;
    private static final float DRAG = 0.92f;
    private static final int LIFE_MIN = 20;
    private static final int LIFE_EXTRA = 11;
    private static final int EMIT_MIN = 4;
    private static final int EMIT_EXTRA = 3;

    public static final double[] X = new double[SIZE];
    public static final double[] Y = new double[SIZE];
    public static final double[] Z = new double[SIZE];
    public static final double[] PREV_X = new double[SIZE];
    public static final double[] PREV_Y = new double[SIZE];
    public static final double[] PREV_Z = new double[SIZE];
    private static final float[] VX = new float[SIZE];
    private static final float[] VY = new float[SIZE];
    private static final float[] VZ = new float[SIZE];
    /** Ticks de vida restantes (0 = libre), duracion total, dueno (serial) y color (RGB). */
    public static final int[] LIFE = new int[SIZE];
    public static final int[] SPAN = new int[SIZE];
    public static final int[] OWNER = new int[SIZE];
    public static final int[] COLOR = new int[SIZE];
    private static int next;
    private static long stamp = Long.MIN_VALUE;

    private PollenPuff() {
    }

    /** Suelta 4 a 6 granos en (x, y, z) con el color del polen. */
    static void emit(Creature c, double x, double y, double z, int color) {
        int n = EMIT_MIN + c.rng.nextInt(EMIT_EXTRA);
        for (int k = 0; k < n; k++) {
            int i = next;
            next = (next + 1) % SIZE;
            X[i] = x;
            Y[i] = y;
            Z[i] = z;
            PREV_X[i] = x;
            PREV_Y[i] = y;
            PREV_Z[i] = z;
            VX[i] = (c.rng.nextFloat() * 2f - 1f) * SPREAD;
            VY[i] = c.rng.nextFloat() * SPREAD;
            VZ[i] = (c.rng.nextFloat() * 2f - 1f) * SPREAD;
            SPAN[i] = LIFE_MIN + c.rng.nextInt(LIFE_EXTRA);
            LIFE[i] = SPAN[i];
            OWNER[i] = c.serial;
            COLOR[i] = color;
        }
    }

    /** Un paso de simulacion por tick de juego, aunque haya varios abejorros. */
    static void advance(long gameTime) {
        if (gameTime == stamp) {
            return;
        }
        stamp = gameTime;
        for (int i = 0; i < SIZE; i++) {
            if (LIFE[i] <= 0) {
                continue;
            }
            PREV_X[i] = X[i];
            PREV_Y[i] = Y[i];
            PREV_Z[i] = Z[i];
            VX[i] *= DRAG;
            VZ[i] *= DRAG;
            VY[i] -= GRAVITY;
            X[i] += VX[i];
            Y[i] += VY[i];
            Z[i] += VZ[i];
            LIFE[i]--;
        }
    }

    public static void clear() {
        for (int i = 0; i < SIZE; i++) {
            LIFE[i] = 0;
        }
    }
}
