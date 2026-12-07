package com.tinywildlife.creature;

/**
 * Registro global de flores tomadas (ABEJORRO_PROMPTS F3): 64 entradas fijas (clave de BlockPos, dueno, hasta que tick). Una flor
 * ocupada queda reservada mientras su dueno esta (con tope OCCUPY_TICKS); al irse, queda marcada claimTicks ticks como visitada. SEEK
 * descarta las tomadas. Sin asignaciones: arreglos fijos; si se llena, pisa la entrada que vence antes.
 *
 * Pensado para compartir: hoy solo lo usa el abejorro; mariposa y polilla lo pueden adoptar despues (PENDIENTES_ABEJORRO.md).
 */
public final class FlowerClaims {
    private static final int SIZE = 64;
    private static final int FREE_OWNER = -1;
    /**
     * Una reserva vence sola a los 600 ticks (mas que la visita mas larga: 180 de FEED, rafagas y amenaza): si el dueno desaparece
     * sin soltarla (clear, salir del mundo), la flor no queda tomada para siempre.
     */
    private static final long OCCUPY_TICKS = 600L;

    private static final long[] KEY = new long[SIZE];
    private static final int[] OWNER = new int[SIZE];
    private static final long[] UNTIL = new long[SIZE];

    static {
        clear();
    }

    private FlowerClaims() {
    }

    public static void clear() {
        for (int i = 0; i < SIZE; i++) {
            KEY[i] = Long.MIN_VALUE;
            OWNER[i] = FREE_OWNER;
            UNTIL[i] = Long.MIN_VALUE;
        }
    }

    /** Tomada por otro (ocupada o visitada hace poco). */
    static boolean taken(long key, int serial, long now) {
        for (int i = 0; i < SIZE; i++) {
            if (KEY[i] == key && UNTIL[i] > now && OWNER[i] != serial) {
                return true;
            }
        }
        return false;
    }

    /** Reserva la flor para este individuo mientras este en ella. */
    static void occupy(long key, int serial, long now) {
        put(key, serial, now + OCCUPY_TICKS, now);
    }

    /** Suelta la reserva y deja la flor marcada como visitada por claimTicks. */
    static void release(long key, int serial, long now, int claimTicks) {
        if (key == Long.MIN_VALUE) {
            return;
        }
        for (int i = 0; i < SIZE; i++) {
            if (KEY[i] == key && OWNER[i] == serial) {
                OWNER[i] = FREE_OWNER;
                UNTIL[i] = now + claimTicks;
                return;
            }
        }
        put(key, FREE_OWNER, now + claimTicks, now);
    }

    private static void put(long key, int serial, long until, long now) {
        int slot = -1;
        long soonest = Long.MAX_VALUE;
        for (int i = 0; i < SIZE; i++) {
            if (KEY[i] == key) {
                slot = i;
                break;
            }
            long expires = UNTIL[i] <= now ? Long.MIN_VALUE : UNTIL[i];
            if (expires < soonest) {
                soonest = expires;
                slot = i;
            }
        }
        KEY[slot] = key;
        OWNER[slot] = serial;
        UNTIL[slot] = until;
    }
}
