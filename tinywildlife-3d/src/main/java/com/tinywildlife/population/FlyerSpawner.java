package com.tinywildlife.population;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.PlayerSense;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Aparicion natural de las voladoras (la mosca). Cada intento corre las reglas de la mas barata a la mas cara y corta en la
 * primera que falla:
 *   1. superficie permitida para posarse (el suelo de la especie; vacio = cualquiera);
 *   2. actividad: se sortea contra la actividad del momento (hora y lluvia), asi de noche casi no sale ninguna;
 *   3. tope local y separacion minima (SpatialGrid);
 *   4. que no aparezca a la vista (regla del proyecto: lejos, fuera del cono de vision o tapada);
 *   5. peso por bioma (humedo o seco, con la temperatura) y, solo si hace falta, por agua cercana: el escaneo de agua es lo mas caro.
 * Salen solas o en grupitos: despues de la primera, algunas mas cerca, sin pasar el tope del grupo ni el local.
 * El comando summon no pasa por aca (usa el camino comun, sin reglas ni grupos).
 */
final class FlyerSpawner {
    /** Un integrante del grupo no sale pegado a otro: mas cerca que esto no se acepta. */
    private static final float GROUP_SPACING = 0.6f;
    private static final int GROUP_ATTEMPTS_PER_MEMBER = 6;
    /** Un integrante del grupo no sale a mas desnivel que esto del primero. */
    private static final double GROUP_MAX_STEP = 2.0;

    private final SpawnDirector director;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final double[] samplePoint = new double[2];

    FlyerSpawner(SpawnDirector director) {
        this.director = director;
    }

    boolean tryNatural(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                       SpeciesDef species, float activity) {
        RandomSource rng = director.random();
        director.sampleAround(sense, species.spawn(), samplePoint);
        double px = samplePoint[0];
        double pz = samplePoint[1];
        SpeciesDef.Spawn spawn = species.spawn();

        // Antes de las reglas: el punto tiene que estar cargado y tener superficie.
        if (!manager.probe().isLoaded(level, px, pz)) {
            return false;
        }
        double top = surfaceTop(manager, level, sense, px, pz);
        if (Double.isNaN(top)) {
            return false;
        }

        // 1. Superficie.
        BlockPos ground = groundAt(level, px, top, pz);
        BlockState groundState = level.getBlockState(ground);
        if (!species.grounds().test(groundState)) {
            return false;
        }
        // 2. Actividad.
        if (rng.nextFloat() >= activity) {
            return false;
        }
        // 3. Tope local y separacion.
        if (manager.grid().count(px, pz, spawn.localRadius(), species) >= spawn.localCap()) {
            return false;
        }
        if (manager.grid().anyWithin(px, pz, spawn.minSpacing())) {
            return false;
        }
        // 4. A la vista.
        if (!director.isHiddenFromPlayer(level, player, sense, px, top, pz)) {
            return false;
        }
        // 5. Bioma y agua.
        Holder<Biome> biome = level.getBiome(ground);
        if (!species.biomes().test(biome) || !passesBiomeWeight(level, species.flyer(), biome, ground, rng)) {
            return false;
        }

        VarietyDef variety = director.chooseVariety(species, biome, groundState);
        manager.add(new Creature(species, variety, director.nextSerial(), rng.nextLong(), px, top, pz), level);
        placeGroup(manager, level, species, px, top, pz, rng);
        return true;
    }

    /** Peso del bioma: humedo o seco, por la temperatura; con agua cerca sube, pero el escaneo solo se hace si el azar lo necesita. */
    private boolean passesBiomeWeight(Level level, SpeciesDef.Flyer flyer, Holder<Biome> biome, BlockPos ground,
                                      RandomSource rng) {
        float base = flyer.wetBiomes().test(biome) ? flyer.wetWeight() : flyer.dryWeight();
        float weight = base * warmth(flyer, biome.value().getBaseTemperature());
        float roll = rng.nextFloat();
        if (roll < weight) {
            return true;
        }
        // Con agua cerca el peso se multiplica (tope 1): solo hay que mirar si el sorteo cae en esa franja.
        if (roll < Math.min(1f, weight * flyer.waterBoost())) {
            return director.hasWaterNear(level, ground, flyer.waterRadius(), flyer.waterHeight());
        }
        return false;
    }

    /** 0 a 1: 1 desde warmFrom, coldFloor por debajo de coldBelow, parejo entre medio. */
    private static float warmth(SpeciesDef.Flyer flyer, float temperature) {
        float t = Mth.clamp((temperature - flyer.coldBelow()) / (flyer.warmFrom() - flyer.coldBelow()), 0f, 1f);
        return flyer.coldFloor() + (1f - flyer.coldFloor()) * t;
    }

    /** Hasta groupMax - 1 mas, con la probabilidad del grupo, alrededor de la primera. */
    private void placeGroup(CreatureManager manager, Level level, SpeciesDef species,
                            double x, double y, double z, RandomSource rng) {
        SpeciesDef.Flyer flyer = species.flyer();
        if (flyer.groupMax() < 2 || rng.nextFloat() >= flyer.groupChance()) {
            return;
        }
        SpeciesDef.Spawn spawn = species.spawn();
        int members = 1 + rng.nextInt(flyer.groupMax() - 1);
        for (int n = 0; n < members; n++) {
            if (manager.size() >= ClientConfig.MAX_CREATURES.get()
                    || manager.grid().count(x, z, spawn.localRadius(), species) >= spawn.localCap()) {
                return;
            }
            for (int attempt = 0; attempt < GROUP_ATTEMPTS_PER_MEMBER; attempt++) {
                double angle = rng.nextDouble() * Math.PI * 2.0;
                double dist = Mth.lerp(rng.nextFloat(), GROUP_SPACING, flyer.groupRadius());
                double px = x + Math.cos(angle) * dist;
                double pz = z + Math.sin(angle) * dist;
                if (placeMember(manager, level, species, px, pz, y, rng)) {
                    break;
                }
            }
        }
    }

    private boolean placeMember(CreatureManager manager, Level level, SpeciesDef species,
                                double px, double pz, double firstY, RandomSource rng) {
        if (!manager.probe().isLoaded(level, px, pz)) {
            return false;
        }
        int blockX = Mth.floor(px);
        int blockZ = Mth.floor(pz);
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ);
        double top = manager.probe().surfaceY(level, px, pz, surface, surface - SpawnDirector.SURFACE_SEARCH_DEPTH);
        if (Double.isNaN(top) || Math.abs(top - firstY) > GROUP_MAX_STEP) {
            return false;
        }
        BlockPos ground = groundAt(level, px, top, pz);
        BlockState groundState = level.getBlockState(ground);
        if (!species.grounds().test(groundState) || manager.grid().anyWithin(px, pz, GROUP_SPACING)) {
            return false;
        }
        VarietyDef variety = director.chooseVariety(species, level.getBiome(ground), groundState);
        manager.add(new Creature(species, variety, director.nextSerial(), rng.nextLong(), px, top, pz), level);
        return true;
    }

    /** Y de la superficie en (px, pz), o NaN si no hay o queda muy lejos en vertical del jugador. */
    private double surfaceTop(CreatureManager manager, Level level, PlayerSense sense, double px, double pz) {
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(px), Mth.floor(pz));
        double top = manager.probe().surfaceY(level, px, pz, surface, surface - SpawnDirector.SURFACE_SEARCH_DEPTH);
        if (Double.isNaN(top) || Math.abs(top - sense.y) > SpawnDirector.MAX_VERTICAL_OFFSET) {
            return Double.NaN;
        }
        return top;
    }

    /** El bloque de suelo bajo la superficie; con nieve fina encima, el de abajo. */
    private BlockPos groundAt(Level level, double px, double top, double pz) {
        BlockPos ground = cursor.set(Mth.floor(px), Mth.floor(top - 0.01), Mth.floor(pz));
        if (level.getBlockState(ground).is(Blocks.SNOW)) {
            ground = cursor.set(ground.getX(), ground.getY() - 1, ground.getZ());
        }
        return ground;
    }
}
