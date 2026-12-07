package com.tinywildlife.creature;

import net.minecraft.util.Mth;

/** Ruido de valor en 1D, de -1 a 1. Sirve para temblores y respiracion sin senoidales limpias. */
public final class Noise {
    private Noise() {
    }

    public static float smooth(long seed, float t) {
        int cell = Mth.floor(t);
        float f = t - cell;
        float a = hash(seed, cell);
        float b = hash(seed, cell + 1);
        float s = f * f * f * (f * (f * 6f - 15f) + 10f);
        return a + (b - a) * s;
    }

    private static float hash(long seed, int cell) {
        long h = seed * 0x9E3779B97F4A7C15L + cell * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return ((h >>> 40) / 16777216f) * 2f - 1f;
    }
}
