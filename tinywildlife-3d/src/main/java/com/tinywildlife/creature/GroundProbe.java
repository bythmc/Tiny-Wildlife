package com.tinywildlife.creature;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Consultas de suelo con la forma de colision real del bloque (losas, alfombras, nieve).
 * Una sola instancia, solo hilo del cliente: reutiliza cursores para no asignar memoria.
 */
public final class GroundProbe {
    /** Alfombras y nieve, no losas: 0.2 son ~1.3 largos de una arana de 0.15; una losa seria trepar una pared. */
    public static final double STEP_UP = 0.2;
    /** Un bloque entero de bajada se camina; mas que eso es un precipicio. */
    public static final double MAX_DROP = 1.2;
    private static final double FEET_EPSILON = 0.001;

    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final TopFinder finder = new TopFinder();
    // El bloque donde apoyo la ultima consulta de suelo, para comparar sin volver a mirar el mundo.
    private BlockState lastState;
    private int lastX;
    private int lastY;
    private int lastZ;
    private boolean queried;

    /**
     * Altura de la superficie caminable bajo (x, z), buscando de fromY hacia abajo hasta minY.
     * Devuelve NaN si no hay suelo, si el chunk no esta cargado o si hay un fluido en los pies.
     */
    public double surfaceY(Level level, double x, double z, double fromY, double minY) {
        queried = true;
        lastState = null;
        int blockX = Mth.floor(x);
        int blockZ = Mth.floor(z);
        if (!level.hasChunkAt(cursor.set(blockX, level.getMinBuildHeight(), blockZ))) {
            return Double.NaN;
        }
        int top = Math.min(Mth.floor(fromY), level.getMaxBuildHeight() - 1);
        int bottom = Math.max(Mth.floor(minY), level.getMinBuildHeight());
        double localX = x - blockX;
        double localZ = z - blockZ;

        for (int blockY = top; blockY >= bottom; blockY--) {
            cursor.set(blockX, blockY, blockZ);
            BlockState state = level.getBlockState(cursor);
            double height = heightAt(level, state, localX, localZ);
            if (height <= 0.0) {
                continue;
            }
            double surface = blockY + height;
            // Una laguna tiene fondo solido: lo que cuenta es lo que hay a la altura de los pies.
            cursor.set(blockX, Mth.floor(surface + FEET_EPSILON), blockZ);
            if (!level.getFluidState(cursor).isEmpty()) {
                return Double.NaN;
            }
            lastState = state;
            lastX = blockX;
            lastY = blockY;
            lastZ = blockZ;
            return surface;
        }
        return Double.NaN;
    }

    /** Borra lo recordado: despues, surfaceChecked dice si hubo una consulta de suelo desde este punto. */
    void forgetSurface() {
        lastState = null;
        queried = false;
    }

    boolean surfaceChecked() {
        return queried;
    }

    /** Bloque donde apoyo la ultima consulta, o null si no hubo suelo. */
    BlockState surfaceState() {
        return lastState;
    }

    int surfaceBlockX() {
        return lastX;
    }

    int surfaceBlockY() {
        return lastY;
    }

    int surfaceBlockZ() {
        return lastZ;
    }

    public boolean isLoaded(Level level, double x, double z) {
        return level.hasChunkAt(cursor.set(Mth.floor(x), level.getMinBuildHeight(), Mth.floor(z)));
    }

    private double heightAt(Level level, BlockState state, double localX, double localZ) {
        if (state.isAir()) {
            return -1.0;
        }
        if (state.is(Blocks.SNOW)) {
            // La nieve fina se dibuja mas alta que su colision (la capa 1 ni tiene): se pisa la altura visible,
            // si no la arana camina enterrada y no se ve.
            return state.getValue(SnowLayerBlock.LAYERS) * 0.125;
        }
        if (state.isCollisionShapeFullBlock(level, cursor)) {
            return 1.0;
        }
        VoxelShape shape = state.getCollisionShape(level, cursor);
        if (shape.isEmpty()) {
            return -1.0;
        }
        finder.reset(localX, localZ);
        shape.forAllBoxes(finder);
        return finder.top;
    }

    /** Techo mas alto de las cajas de la forma que contienen el punto (x, z). */
    private static final class TopFinder implements Shapes.DoubleLineConsumer {
        private double x;
        private double z;
        double top;

        void reset(double x, double z) {
            this.x = x;
            this.z = z;
            this.top = -1.0;
        }

        @Override
        public void consume(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
            if (x >= minX && x <= maxX && z >= minZ && z <= maxZ && maxY > top) {
                top = maxY;
            }
        }
    }
}
