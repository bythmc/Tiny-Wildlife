package com.tinywildlife.population;

import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Tinte de una emboscadora tomado del bloque donde aparece: el color del mapa del bloque, para que se camufle. */
final class GroundTint {
    /**
     * El dorso del atlas es gris 214 de 255 (0.84), y el color del mapa es algo mas claro que la textura del bloque
     * (arena: 247, 233, 163 en el mapa contra ~219, 207, 163 en el bloque). Con 1.05 el cuerpo queda ~12 % mas
     * oscuro que el mapa, cerca del color de la textura.
     */
    private static final float GAIN = 1.05f;

    private GroundTint() {
    }

    /** La variedad con el tinte del bloque; si el bloque no tiene color de mapa, la variedad tal cual. */
    static VarietyDef apply(VarietyDef base, BlockGetter level, BlockPos pos, BlockState state) {
        int color = state.getMapColor(level, pos).col;
        if (color == 0) {
            return base;
        }
        return base.withTint(
                channel(color >> 16),
                channel(color >> 8),
                channel(color));
    }

    private static float channel(int packed) {
        return Math.min(1f, (packed & 0xFF) / 255f * GAIN);
    }
}
