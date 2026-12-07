package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/** Preguntas sobre techo, piso y oscuridad para las especies que cuelgan de un hilo en cuevas. */
public final class CaveProbe {
    public static final int NONE = Integer.MIN_VALUE;
    /** Con luz de cielo de 7 o menos el jugador esta adentro; en la boca de una cueva todavia pasa de 8. */
    private static final int PLAYER_MAX_SKY_LIGHT = 7;
    /** Margen sobre el largo maximo del hilo y el colchon: si no hay piso hasta ahi, el piso no limita nada. */
    private static final int FLOOR_SCAN_MARGIN = 2;

    private CaveProbe() {
    }

    /**
     * Celda (y) del bloque que cierra por arriba la columna que sube desde (x, y, z), que tiene que ser aire.
     * Devuelve NONE si no hay techo dentro de "scan" bloques o si lo primero que aparece no es trepable
     * (agua, una losa, un bloque de la lista de exclusion).
     */
    public static int ceilingAbove(Level level, Lattice lattice, SpeciesDef.Climb climb,
                                   int x, int y, int z, int scan) {
        for (int i = 1; i <= scan; i++) {
            int cellY = y + i;
            if (lattice.isFree(level, x, cellY, z)) {
                continue;
            }
            return lattice.isClimbable(level, climb, x, cellY, z) ? cellY : NONE;
        }
        return NONE;
    }

    /** Celda (y) del primer bloque no libre (suelo o agua) de la columna, de startY hacia abajo; NONE si no hay. */
    public static int floorBelow(Level level, Lattice lattice, int x, int startY, int z, int scan) {
        for (int i = 0; i < scan; i++) {
            int cellY = startY - i;
            if (!lattice.isFree(level, x, cellY, z)) {
                return cellY;
            }
        }
        return NONE;
    }

    /**
     * Largo maximo del hilo colgando del techo (ceilingY es la celda del bloque techo): nunca mas que maxDrop y
     * dejando "clearance" bloques entre el extremo del hilo y el piso.
     */
    public static float maxDrop(Level level, Lattice lattice, SpeciesDef.Hang hang,
                                int x, int ceilingY, int z, float clearance) {
        int scan = Mth.ceil(hang.maxDrop() + hang.clearanceMax()) + FLOOR_SCAN_MARGIN;
        int floor = floorBelow(level, lattice, x, ceilingY - 1, z, scan);
        if (floor == NONE) {
            return hang.maxDrop();
        }
        float freeHeight = ceilingY - (floor + 1);
        return Math.min(hang.maxDrop(), freeHeight - clearance);
    }

    /** El jugador esta en un lugar sin cielo: cueva, mina, subsuelo. Solo cuenta en dimensiones con luz de cielo. */
    public static boolean isUnderground(Level level, Lattice lattice, PlayerSense player) {
        if (!level.dimensionType().hasSkyLight()) {
            return false;
        }
        return lattice.skyLight(level, Mth.floor(player.eye.x), Mth.floor(player.eye.y), Mth.floor(player.eye.z))
                <= PLAYER_MAX_SKY_LIGHT;
    }
}
