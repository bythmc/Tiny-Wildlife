package com.tinywildlife.population;

import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.PlayerSense;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Aparicion natural de la libelula (LIBELULA_PROMPTS F3), copia de BumblebeeSpawner con la regla de agua dulce: tiene que haber agua
 * (MOTION_BLOCKING cuenta los fluidos) a water.maxDistance bloques en un bioma que no sea oceano ni playa; puede aparecer sobre el agua.
 * Sin aparicion con lluvia (la actividad ya lo trae, rain 0). Fuera del bioma de sus variedades, peso 0.4; la variedad elegida no sale
 * en un bioma mas frio que su temperatura minima. Nace en la superficie; DragonflyBrain.start la sube.
 */
final class DragonflySpawner {
    private static final float OFF_SITE_WEIGHT = 0.4f;
    private static final int WATER_SAMPLES = 10;
    private static final float WATER_TOP = 0.89f;

    private final SpawnDirector director;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final double[] samplePoint = new double[2];

    DragonflySpawner(SpawnDirector director) {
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
        cursor.set(bx, surface - 1, bz);
        boolean water = level.getBlockState(cursor).getFluidState().is(FluidTags.WATER);
        double top = water ? surface - 1 + WATER_TOP
                : manager.probe().surfaceY(level, px, pz, surface, surface - SpawnDirector.SURFACE_SEARCH_DEPTH);
        if (Double.isNaN(top) || Math.abs(top - sense.y) > SpawnDirector.MAX_VERTICAL_OFFSET) {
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
        // Reuso: la damisela tiene la misma regla de agua dulce y la misma tabla de temperaturas minimas.
        SpeciesDef.Water rule = species.dragonfly() != null ? species.dragonfly().water() : species.damselfly().water();
        if (!species.biomes().test(biome) || rule.excluded().test(biome)) {
            return false;
        }
        if (!water && !freshWaterNear(level, rule, bx, bz, rng)) {
            return false;
        }
        float weight = inHomeBiome(species, biome) ? 1f : OFF_SITE_WEIGHT;
        if (rng.nextFloat() >= weight) {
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

    /** Agua (no de oceano ni de playa) en alguna de WATER_SAMPLES muestras a maxDistance bloques. */
    private boolean freshWaterNear(Level level, SpeciesDef.Water rule, int bx, int bz, RandomSource rng) {
        int r = rule.maxDistance();
        for (int i = 0; i < WATER_SAMPLES; i++) {
            int x = bx + rng.nextInt(2 * r + 1) - r;
            int z = bz + rng.nextInt(2 * r + 1) - r;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
            cursor.set(x, y, z);
            if (level.getBlockState(cursor).getFluidState().is(FluidTags.WATER) && !rule.excluded().test(level.getBiome(cursor))) {
                return true;
            }
        }
        return false;
    }
}
