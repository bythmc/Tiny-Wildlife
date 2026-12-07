package com.tinywildlife.creature;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Efectos de arena de la arenera: granos que saltan al enterrarse o emerger y marcas de arena removida en el suelo.
 * Pools de tamano fijo: ni se crean objetos ni se pasa del tope. Hay un tope por individuo y otro global; si no hay
 * lugar, el grano no se crea (no se pisa uno vivo). Solo el hilo del cliente. El render lo lee de los arreglos publicos.
 */
public final class SandFx {
    public static final SandFx INSTANCE = new SandFx();

    public static final int MAX_GRAINS = 160;
    public static final int GRAINS_PER_CREATURE = 20;
    public static final int MAX_MARKS = 12;

    private static final float GRAVITY = 0.035f;
    private static final float DRAG = 0.94f;
    private static final int GRAIN_MIN_LIFE = 12;
    private static final int GRAIN_EXTRA_LIFE = 14;
    /** Un grano que toca el suelo se queda unos ticks y se va. */
    private static final int GRAIN_LANDED_LIFE = 4;
    private static final float GRAIN_MIN_HALF_SIZE = 0.014f;
    private static final float GRAIN_EXTRA_HALF_SIZE = 0.016f;
    private static final float GRAIN_SPAWN_RADIUS = 0.5f;
    private static final float TINT_JITTER_MIN = 0.85f;
    private static final float TINT_JITTER_RANGE = 0.3f;
    /** 8 a 15 s. */
    private static final int MARK_MIN_LIFE = 160;
    private static final int MARK_EXTRA_LIFE = 140;
    /** Lado de la marca, en largos de cuerpo. */
    private static final float MARK_SIZE = 2.2f;
    /** Cada cuantos ticks se mira si el bloque bajo una marca sigue ahi (parejo entre las marcas). */
    private static final int MARK_SUPPORT_INTERVAL = 5;
    /** La marca esta justo en la cara de arriba del bloque: se baja un poco para caer dentro de el. */
    private static final double MARK_SURFACE_DEPTH = 0.01;

    // Granos: posicion en el mundo (double: lejos del origen un float no alcanza), velocidad por tick, tinte y luz.
    public final double[] grainX = new double[MAX_GRAINS];
    public final double[] grainY = new double[MAX_GRAINS];
    public final double[] grainZ = new double[MAX_GRAINS];
    public final float[] grainVx = new float[MAX_GRAINS];
    public final float[] grainVy = new float[MAX_GRAINS];
    public final float[] grainVz = new float[MAX_GRAINS];
    public final float[] grainHalfSize = new float[MAX_GRAINS];
    public final float[] grainRed = new float[MAX_GRAINS];
    public final float[] grainGreen = new float[MAX_GRAINS];
    public final float[] grainBlue = new float[MAX_GRAINS];
    public final int[] grainLight = new int[MAX_GRAINS];
    /** Ticks que le quedan; 0 = lugar libre. */
    public final int[] grainLife = new int[MAX_GRAINS];
    private final double[] grainFloor = new double[MAX_GRAINS];
    private final int[] grainOwner = new int[MAX_GRAINS];
    private int grainCursor;

    // Marcas: centro, giro, lado, tinte, luz y edad.
    public final double[] markX = new double[MAX_MARKS];
    public final double[] markY = new double[MAX_MARKS];
    public final double[] markZ = new double[MAX_MARKS];
    public final float[] markAngle = new float[MAX_MARKS];
    public final float[] markSize = new float[MAX_MARKS];
    public final float[] markRed = new float[MAX_MARKS];
    public final float[] markGreen = new float[MAX_MARKS];
    public final float[] markBlue = new float[MAX_MARKS];
    public final int[] markLight = new int[MAX_MARKS];
    public final int[] markAge = new int[MAX_MARKS];
    /** Ticks de vida total; 0 = lugar libre. */
    public final int[] markLife = new int[MAX_MARKS];
    private int markCursor;
    private int ticks;
    private final BlockPos.MutableBlockPos supportCursor = new BlockPos.MutableBlockPos();

    private boolean active;

    private SandFx() {
    }

    /** Si hay algo vivo que dibujar (el render no pide nada mas cuando no). */
    public boolean active() {
        return active;
    }

    public void tick(Level level) {
        ticks++;
        boolean any = false;
        for (int i = 0; i < MAX_GRAINS; i++) {
            if (grainLife[i] <= 0) {
                continue;
            }
            grainLife[i]--;
            grainVy[i] -= GRAVITY;
            grainVx[i] *= DRAG;
            grainVz[i] *= DRAG;
            grainX[i] += grainVx[i];
            grainY[i] += grainVy[i];
            grainZ[i] += grainVz[i];
            if (grainY[i] <= grainFloor[i]) {
                grainY[i] = grainFloor[i];
                grainVx[i] = 0f;
                grainVy[i] = 0f;
                grainVz[i] = 0f;
                grainLife[i] = Math.min(grainLife[i], GRAIN_LANDED_LIFE);
            }
            any |= grainLife[i] > 0;
        }
        for (int i = 0; i < MAX_MARKS; i++) {
            if (markLife[i] <= 0) {
                continue;
            }
            if (++markAge[i] >= markLife[i] || ((ticks + i) % MARK_SUPPORT_INTERVAL == 0 && !hasSupport(level, i))) {
                markLife[i] = 0;
            } else {
                any = true;
            }
        }
        active = any;
    }

    /** Una marca sobre un bloque roto (o inundado) no se queda flotando: desaparece. */
    private boolean hasSupport(Level level, int mark) {
        supportCursor.set(Mth.floor(markX[mark]), Mth.floor(markY[mark] - MARK_SURFACE_DEPTH), Mth.floor(markZ[mark]));
        BlockState state = level.getBlockState(supportCursor);
        return !state.isAir() && state.getFluidState().isEmpty();
    }

    public void clear() {
        Arrays.fill(grainLife, 0);
        Arrays.fill(markLife, 0);
        active = false;
    }

    /** Granos que saltan del cuerpo: hasta "count", sin pasar del tope del individuo ni del global. */
    void burst(Creature c, int count, float speed, float lift) {
        RandomSource rng = c.rng;
        int owned = 0;
        for (int i = 0; i < MAX_GRAINS; i++) {
            if (grainLife[i] > 0 && grainOwner[i] == c.serial) {
                owned++;
            }
        }
        for (int n = 0; n < count && owned < GRAINS_PER_CREATURE; n++) {
            int slot = freeGrain();
            if (slot < 0) {
                return;
            }
            float angle = rng.nextFloat() * Angles.TAU;
            float radius = rng.nextFloat() * GRAIN_SPAWN_RADIUS * c.size;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            float out = speed * (0.4f + 0.8f * rng.nextFloat());
            grainX[slot] = c.x + cos * radius;
            grainY[slot] = c.y + 0.01f * c.size;
            grainZ[slot] = c.z + sin * radius;
            grainVx[slot] = cos * out;
            grainVy[slot] = lift * (0.6f + 0.8f * rng.nextFloat());
            grainVz[slot] = sin * out;
            grainHalfSize[slot] = GRAIN_MIN_HALF_SIZE + GRAIN_EXTRA_HALF_SIZE * rng.nextFloat();
            float tint = TINT_JITTER_MIN + TINT_JITTER_RANGE * rng.nextFloat();
            grainRed[slot] = Math.min(1f, c.red * tint);
            grainGreen[slot] = Math.min(1f, c.green * tint);
            grainBlue[slot] = Math.min(1f, c.blue * tint);
            grainLight[slot] = c.light;
            grainFloor[slot] = c.y;
            grainOwner[slot] = c.serial;
            grainLife[slot] = GRAIN_MIN_LIFE + rng.nextInt(GRAIN_EXTRA_LIFE + 1);
            owned++;
            active = true;
        }
    }

    /** Marca de arena removida donde estaba: si no hay lugar, pisa la mas vieja. */
    void mark(Creature c) {
        int slot = markCursor;
        markCursor = (markCursor + 1) % MAX_MARKS;
        markX[slot] = c.x;
        markY[slot] = c.y;
        markZ[slot] = c.z;
        markAngle[slot] = c.rng.nextFloat() * Angles.TAU;
        markSize[slot] = MARK_SIZE * c.size;
        markRed[slot] = c.red;
        markGreen[slot] = c.green;
        markBlue[slot] = c.blue;
        markLight[slot] = c.light;
        markAge[slot] = 0;
        markLife[slot] = MARK_MIN_LIFE + c.rng.nextInt(MARK_EXTRA_LIFE + 1);
        active = true;
    }

    private int freeGrain() {
        for (int n = 0; n < MAX_GRAINS; n++) {
            int i = (grainCursor + n) % MAX_GRAINS;
            if (grainLife[i] <= 0) {
                grainCursor = (i + 1) % MAX_GRAINS;
                return i;
            }
        }
        return -1;
    }
}
