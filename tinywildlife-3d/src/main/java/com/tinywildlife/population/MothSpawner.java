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
 * Aparicion natural de la polilla (POLILLA_PROMPTS F4), copia de ButterflySpawner con estos cambios: no pide cielo; la actividad de
 * la especie (la envolvente de todas) decide si se intenta y la de la variedad elegida si sale (de dia ninguna). Peso x2 con luz de
 * bloque >= 6 en el punto; fuera del bioma de toda variedad, 0.4. Nace en el suelo; MothBrain.start la sube a su altura.
 */
final class MothSpawner {
    private static final float OFF_SITE_WEIGHT = 0.4f;
    private static final int LIT_LEVEL = 6;
    private static final float LIT_FACTOR = 2f;
    /** El peso maximo (bioma propio e iluminado) es 2: se sortea contra la mitad. */
    private static final float WEIGHT_NORMALIZER = 0.5f;

    private final SpawnDirector director;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final double[] samplePoint = new double[2];

    MothSpawner(SpawnDirector director) {
        this.director = director;
    }

    boolean tryNatural(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense, SpeciesDef species,
                       float activity) {
        RandomSource rng = director.random();
        if (activity <= 0f || rng.nextFloat() >= activity) {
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
        cursor.set(bx, Mth.floor(top + 0.01), bz);
        if (level.getBrightness(LightLayer.BLOCK, cursor) >= LIT_LEVEL) {
            weight *= LIT_FACTOR;
        }
        if (rng.nextFloat() >= weight * WEIGHT_NORMALIZER) {
            return false;
        }
        VarietyDef variety = director.chooseVariety(species, biome, ground);
        float own = variety.activityOr(species.activity()).at(level.getDayTime(), level.getRainLevel(1f));
        if (own <= 0f || rng.nextFloat() >= own / Math.max(activity, own)) {
            // La variedad elegida no anda a esta hora (o anda menos que la envolvente).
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
}
