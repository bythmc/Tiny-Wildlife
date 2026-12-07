package com.tinywildlife.population;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.PlayerSense;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lo comun de las que aparecen sobre el suelo de la superficie: buscar la superficie y su bloque de suelo, y repartir los
 * integrantes de un grupo alrededor del primero. Lo usa HopperSpawner; FlyerSpawner tiene su propia copia, sin tocar.
 */
final class SurfaceSpots {
    private static final int GROUP_ATTEMPTS_PER_MEMBER = 6;
    /** Un integrante del grupo no sale a mas desnivel que esto del primero. */
    private static final double GROUP_MAX_STEP = 2.0;

    private final SpawnDirector director;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    SurfaceSpots(SpawnDirector director) {
        this.director = director;
    }

    /** Y de la superficie en (px, pz), o NaN si no hay o queda muy lejos en vertical del jugador. */
    double surfaceTop(CreatureManager manager, Level level, PlayerSense sense, double px, double pz) {
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(px), Mth.floor(pz));
        double top = manager.probe().surfaceY(level, px, pz, surface, surface - SpawnDirector.SURFACE_SEARCH_DEPTH);
        if (Double.isNaN(top) || Math.abs(top - sense.y) > SpawnDirector.MAX_VERTICAL_OFFSET) {
            return Double.NaN;
        }
        return top;
    }

    /** El bloque de suelo bajo la superficie; con nieve fina encima, el de abajo. El cursor se pisa en la proxima llamada. */
    BlockPos groundAt(Level level, double px, double top, double pz) {
        BlockPos ground = cursor.set(Mth.floor(px), Mth.floor(top - 0.01), Mth.floor(pz));
        if (level.getBlockState(ground).is(Blocks.SNOW)) {
            ground = cursor.set(ground.getX(), ground.getY() - 1, ground.getZ());
        }
        return ground;
    }

    /**
     * Con la probabilidad del grupo, entre 1 y max - 1 mas alrededor del primero (x, y, z), a no menos de spacing entre si ni
     * mas de radius del primero. No pasa el tope local ni el global.
     */
    void placeGroup(CreatureManager manager, Level level, SpeciesDef species, double x, double y, double z,
                    SpeciesDef.Group group, float spacing) {
        RandomSource rng = director.random();
        if (group.max() < 2 || rng.nextFloat() >= group.chance()) {
            return;
        }
        SpeciesDef.Spawn spawn = species.spawn();
        int members = 1 + rng.nextInt(group.max() - 1);
        for (int n = 0; n < members; n++) {
            if (manager.size() >= ClientConfig.MAX_CREATURES.get()
                    || manager.grid().count(x, z, spawn.localRadius(), species) >= spawn.localCap()) {
                return;
            }
            for (int attempt = 0; attempt < GROUP_ATTEMPTS_PER_MEMBER; attempt++) {
                double angle = rng.nextDouble() * Math.PI * 2.0;
                double dist = Mth.lerp(rng.nextFloat(), spacing, Math.max(spacing, group.radius()));
                if (placeMember(manager, level, species, x + Math.cos(angle) * dist, z + Math.sin(angle) * dist, y,
                        spacing)) {
                    break;
                }
            }
        }
    }

    private boolean placeMember(CreatureManager manager, Level level, SpeciesDef species, double px, double pz,
                                double firstY, float spacing) {
        if (!manager.probe().isLoaded(level, px, pz)) {
            return false;
        }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(px), Mth.floor(pz));
        double top = manager.probe().surfaceY(level, px, pz, surface, surface - SpawnDirector.SURFACE_SEARCH_DEPTH);
        if (Double.isNaN(top) || Math.abs(top - firstY) > GROUP_MAX_STEP) {
            return false;
        }
        BlockPos ground = groundAt(level, px, top, pz);
        BlockState groundState = level.getBlockState(ground);
        if (!species.grounds().test(groundState) || manager.grid().anyWithin(px, pz, spacing)) {
            return false;
        }
        VarietyDef variety = director.chooseVariety(species, level.getBiome(ground), groundState);
        manager.add(new Creature(species, variety, director.nextSerial(), director.random().nextLong(), px, top, pz),
                level);
        return true;
    }
}
