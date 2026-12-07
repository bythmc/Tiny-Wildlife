package com.tinywildlife.population;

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
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Aparicion natural del abejorro (ABEJORRO_PROMPTS F3), copia de ButterflySpawner con estos cambios: cielo abierto (luz de cielo
 * >= 12; no hay warmth), sin aparicion con lluvia (la actividad ya lo trae, rain 0), flores: x2 con 3 o mas en 6 muestras y x0.2 sin
 * ninguna; la variedad elegida no sale en un bioma mas frio que su temperatura minima. Nace en el suelo; BumblebeeBrain.start la sube.
 */
final class BumblebeeSpawner {
    private static final int SKY_LIGHT = 12;
    private static final float OFF_SITE_WEIGHT = 0.4f;
    private static final int FLOWER_SAMPLES = 6;
    private static final int FLOWER_RADIUS = 4;
    private static final int FLOWER_RICH = 3;
    private static final float FLOWER_RICH_FACTOR = 2f;
    private static final float FLOWER_NONE_FACTOR = 0.2f;
    private static final float WEIGHT_NORMALIZER = 0.5f;

    private final SpawnDirector director;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final double[] samplePoint = new double[2];

    BumblebeeSpawner(SpawnDirector director) {
        this.director = director;
    }

    boolean tryNatural(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense, SpeciesDef species,
                       float activity) {
        RandomSource rng = director.random();
        if (activity <= 0f || level.isRaining() || rng.nextFloat() >= activity) {
            return false;
        }
        director.sampleAround(sense, species.spawn(), samplePoint);
        double px = samplePoint[0];
        double pz = samplePoint[1];
        if (!manager.probe().isLoaded(level, px, pz)) {
            return false;
        }
        int bx = Mth.floor(px);
        int bz = Mth.floor(pz);
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        double top = manager.probe().surfaceY(level, px, pz, surface, surface - SpawnDirector.SURFACE_SEARCH_DEPTH);
        if (Double.isNaN(top) || Math.abs(top - sense.y) > SpawnDirector.MAX_VERTICAL_OFFSET) {
            return false;
        }
        cursor.set(bx, Mth.floor(top + 0.01), bz);
        if (level.getBrightness(LightLayer.SKY, cursor) < SKY_LIGHT) {
            return false;
        }
        SpeciesDef.Spawn spawn = species.spawn();
        if (manager.grid().count(px, pz, spawn.localRadius(), species) >= spawn.localCap()
                || manager.grid().anyWithin(px, pz, spawn.minSpacing())) {
            return false;
        }
        if (!director.isHiddenFromPlayer(level, player, sense, px, top, pz)) {
            return false;
        }
        cursor.set(bx, Mth.floor(top - 0.01), bz);
        BlockState ground = level.getBlockState(cursor);
        Holder<Biome> biome = level.getBiome(cursor);
        if (!species.biomes().test(biome)) {
            return false;
        }
        float weight = inHomeBiome(species, biome) ? 1f : OFF_SITE_WEIGHT;
        int flowers = countFlowers(level, species, bx, bz, rng);
        weight *= flowers >= FLOWER_RICH ? FLOWER_RICH_FACTOR : flowers == 0 ? FLOWER_NONE_FACTOR : 1f;
        if (rng.nextFloat() >= weight * WEIGHT_NORMALIZER) {
            return false;
        }
        VarietyDef variety = director.chooseVariety(species, biome, ground);
        SpeciesDef.ButterflyVariety row = species.butterfly().varieties().get(variety.id());
        if (biome.value().getBaseTemperature() < row.minTemperature()) {
            return false;
        }
        manager.add(new Creature(species, variety, director.nextSerial(), rng.nextLong(), px, top, pz), level);
        return true;
    }

    private static boolean inHomeBiome(SpeciesDef species, Holder<Biome> biome) {
        for (int i = 0; i < species.varieties().size(); i++) {
            if (species.varieties().get(i).biomes().test(biome)) {
                return true;
            }
        }
        return false;
    }

    private int countFlowers(Level level, SpeciesDef species, int bx, int bz, RandomSource rng) {
        int found = 0;
        for (int i = 0; i < FLOWER_SAMPLES; i++) {
            int x = bx + rng.nextInt(2 * FLOWER_RADIUS + 1) - FLOWER_RADIUS;
            int z = bz + rng.nextInt(2 * FLOWER_RADIUS + 1) - FLOWER_RADIUS;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            cursor.set(x, y, z);
            if (species.butterfly().diet().flowers().test(level.getBlockState(cursor))) {
                found++;
            }
        }
        return found;
    }
}
