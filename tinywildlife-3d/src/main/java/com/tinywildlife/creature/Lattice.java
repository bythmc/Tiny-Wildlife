package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Preguntas por celda de bloque para el trepado. Fuera del mundo o en un chunk sin cargar, la celda cuenta como
 * solida y no trepable: la entidad se frena en vez de aventurarse. Un solo cursor reutilizado, solo hilo del cliente.
 */
public final class Lattice {
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    private boolean inside(Level level, int x, int y, int z) {
        return y >= level.getMinBuildHeight() && y < level.getMaxBuildHeight() && level.hasChunkAt(cursor.set(x, y, z));
    }

    /** Tiene colision (cualquier forma). */
    public boolean isSolid(Level level, int x, int y, int z) {
        if (!inside(level, x, y, z)) {
            return true;
        }
        BlockState state = level.getBlockState(cursor);
        return !state.getCollisionShape(level, cursor).isEmpty();
    }

    /** Sin colision y sin fluido: la entidad puede ocupar esa celda. */
    public boolean isFree(Level level, int x, int y, int z) {
        if (!inside(level, x, y, z)) {
            return false;
        }
        BlockState state = level.getBlockState(cursor);
        return state.getCollisionShape(level, cursor).isEmpty() && level.getFluidState(cursor).isEmpty();
    }

    /** Bloque entero y sin fluido, salvo los excluidos: una superficie donde se puede tender una tela. */
    public boolean isFullSurface(Level level, Predicate<BlockState> excluded, int x, int y, int z) {
        if (!inside(level, x, y, z)) {
            return false;
        }
        BlockState state = level.getBlockState(cursor);
        return state.isCollisionShapeFullBlock(level, cursor)
                && level.getFluidState(cursor).isEmpty()
                && !excluded.test(state);
    }

    /** Bloque entero, sin fluido, y permitido por la especie. Las losas, escaleras y vallas no se trepan. */
    public boolean isClimbable(Level level, SpeciesDef.Climb climb, int x, int y, int z) {
        if (!inside(level, x, y, z)) {
            return false;
        }
        BlockState state = level.getBlockState(cursor);
        return state.isCollisionShapeFullBlock(level, cursor)
                && level.getFluidState(cursor).isEmpty()
                && climb.surfaces().test(state)
                && !climb.excluded().test(state);
    }

    /** Luz de cielo de la celda (0 si esta fuera del mundo o sin cargar). */
    public int skyLight(Level level, int x, int y, int z) {
        return inside(level, x, y, z) ? level.getBrightness(LightLayer.SKY, cursor) : 0;
    }

    /** Luz de bloque (antorchas, lava) de la celda; 15 si esta fuera del mundo, para que cuente como iluminada. */
    public int blockLight(Level level, int x, int y, int z) {
        return inside(level, x, y, z) ? level.getBrightness(LightLayer.BLOCK, cursor) : 15;
    }
}
