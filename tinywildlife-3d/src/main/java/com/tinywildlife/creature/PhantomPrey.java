package com.tinywildlife.creature;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Presa fantasma (LIBELULA_PROMPTS F3): un punto imaginario a sallyMin..sallyMax bloques de la percha, a preyHeightMin..preyHeightMax
 * sobre la superficie, que deriva a preyDrift bl/tick con rumbo de ruido. Una por cazador, creada con el (sin asignaciones por tick).
 * No se dibuja. Se elimina cuando haya insectos reales que implementen PreyTarget.
 */
public final class PhantomPrey implements PreyTarget {
    /** Rumbo de la deriva: ruido lento (celdas por tick) y cuanto se aparta (rad). */
    private static final float DRIFT_TURN_RATE = 0.05f;
    private static final float DRIFT_TURN = 2.5f;
    private static final float VERTICAL_SHARE = 0.3f;
    /** Vida maxima: si nadie la atrapa, se desvanece. */
    private static final int LIFE_TICKS = 120;

    private double x;
    private double y;
    private double z;
    private double vx;
    private double vy;
    private double vz;
    private double floorY;
    private float baseHeading;
    private long seed;
    private int age;
    private boolean valid;

    PhantomPrey() {
    }

    /** Aparece a distance bloques de (cx, cz) en un rumbo al azar, a height sobre floor. */
    void spawn(double cx, double cz, double floor, float distance, float height, RandomSource rng) {
        float angle = rng.nextFloat() * Angles.TAU;
        x = cx + Mth.cos(angle) * distance;
        z = cz + Mth.sin(angle) * distance;
        floorY = floor;
        y = floor + height;
        baseHeading = rng.nextFloat() * Angles.TAU;
        seed = rng.nextLong();
        age = 0;
        vx = 0.0;
        vy = 0.0;
        vz = 0.0;
        valid = true;
    }

    void tick(float drift) {
        if (!valid) {
            return;
        }
        if (++age > LIFE_TICKS) {
            valid = false;
            return;
        }
        float heading = baseHeading + DRIFT_TURN * Noise.smooth(seed, age * DRIFT_TURN_RATE);
        vx = Mth.cos(heading) * drift;
        vz = Mth.sin(heading) * drift;
        vy = drift * VERTICAL_SHARE * Noise.smooth(seed + 7L, age * DRIFT_TURN_RATE);
        x += vx;
        z += vz;
        y = Math.max(floorY + 0.3, y + vy);
    }

    @Override
    public boolean valid() {
        return valid;
    }

    @Override
    public double x() {
        return x;
    }

    @Override
    public double y() {
        return y;
    }

    @Override
    public double z() {
        return z;
    }

    @Override
    public double vx() {
        return vx;
    }

    @Override
    public double vy() {
        return vy;
    }

    @Override
    public double vz() {
        return vz;
    }

    @Override
    public void consume() {
        valid = false;
    }
}
