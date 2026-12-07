package com.tinywildlife.creature;

import net.minecraft.util.Mth;

/**
 * Campo medio de la sincronia de las luciernagas verdes (LUCIERNAGA_PROMPTS F4), por celda de lado fijo en x-z. Cada tick las que
 * sincronizan suman su fase (cos y sen) y su posicion en la tabla "actual" y leen la del tick anterior: asi todas ven el mismo campo.
 * Dos tablas de direccionamiento abierto de tamano fijo que se intercambian al cambiar el tick del juego: sin asignaciones.
 * Solo del hilo del cliente.
 */
final class PhaseField {
    private static final int CAPACITY = 256;
    private static final int MASK = CAPACITY - 1;
    private static final long EMPTY = Long.MIN_VALUE;

    private static final class Table {
        final long[] keys = new long[CAPACITY];
        final float[] sumCos = new float[CAPACITY];
        final float[] sumSin = new float[CAPACITY];
        final double[] sumX = new double[CAPACITY];
        final double[] sumY = new double[CAPACITY];
        final double[] sumZ = new double[CAPACITY];
        final int[] count = new int[CAPACITY];

        Table() {
            java.util.Arrays.fill(keys, EMPTY);
        }

        void clear() {
            java.util.Arrays.fill(keys, EMPTY);
        }

        /** Ranura de la clave (la crea si hace falta), o -1 si la tabla esta llena. */
        int slot(long key, boolean create) {
            int i = (int) (mix(key) & MASK);
            for (int n = 0; n < CAPACITY; n++) {
                long k = keys[i];
                if (k == key) {
                    return i;
                }
                if (k == EMPTY) {
                    if (!create) {
                        return -1;
                    }
                    keys[i] = key;
                    sumCos[i] = 0f;
                    sumSin[i] = 0f;
                    sumX[i] = 0.0;
                    sumY[i] = 0.0;
                    sumZ[i] = 0.0;
                    count[i] = 0;
                    return i;
                }
                i = (i + 1) & MASK;
            }
            return -1;
        }
    }

    private static Table current = new Table();
    private static Table previous = new Table();
    private static long stamp = Long.MIN_VALUE;

    /** Resultado de la ultima read(): orden R (0 a 1), fase media psi (0 a 1), centroide y cantidad. */
    static float order;
    static float meanPhase;
    static double centerX;
    static double centerY;
    static double centerZ;
    static int members;

    private PhaseField() {
    }

    /** Al primer llamado de cada tick del juego, lo de este tick pasa a ser "el anterior". */
    static void begin(long gameTime) {
        if (gameTime == stamp) {
            return;
        }
        stamp = gameTime;
        Table t = previous;
        previous = current;
        current = t;
        current.clear();
    }

    static void add(double x, double y, double z, float cell, float phase) {
        int slot = current.slot(key(x, z, cell), true);
        if (slot < 0) {
            return;
        }
        float angle = phase * Angles.TAU;
        current.sumCos[slot] += Mth.cos(angle);
        current.sumSin[slot] += Mth.sin(angle);
        current.sumX[slot] += x;
        current.sumY[slot] += y;
        current.sumZ[slot] += z;
        current.count[slot]++;
    }

    /** Campo del tick anterior en la celda de (x, z); false si no habia nadie. Deja el resultado en los campos estaticos. */
    static boolean read(double x, double z, float cell) {
        int slot = previous.slot(key(x, z, cell), false);
        if (slot < 0 || previous.count[slot] == 0) {
            members = 0;
            order = 0f;
            return false;
        }
        int n = previous.count[slot];
        float c = previous.sumCos[slot] / n;
        float s = previous.sumSin[slot] / n;
        order = Mth.sqrt(c * c + s * s);
        float psi = (float) Math.atan2(s, c) / Angles.TAU;
        meanPhase = psi < 0f ? psi + 1f : psi;
        centerX = previous.sumX[slot] / n;
        centerY = previous.sumY[slot] / n;
        centerZ = previous.sumZ[slot] / n;
        members = n;
        return true;
    }

    static void reset() {
        current.clear();
        previous.clear();
        stamp = Long.MIN_VALUE;
    }

    private static long key(double x, double z, float cell) {
        int cx = Mth.floor(x / cell);
        int cz = Mth.floor(z / cell);
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    private static long mix(long h) {
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return h;
    }
}
