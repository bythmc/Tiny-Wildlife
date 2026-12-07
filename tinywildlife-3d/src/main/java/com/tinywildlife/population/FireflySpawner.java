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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Aparicion natural de la luciernaga (LUCIERNAGA_PROMPTS F3), copia de MothSpawner con estos cambios: la variedad elegida decide la
 * temperatura minima del bioma (fuera de ella no sale), su tope local (contado por variedad en la grilla) y su actividad (de dia
 * ninguna). Peso 1 en su bioma y 0.4 fuera; x2 con pasto alto, helechos o flores a 3 bloques; x1.5 con agua a 8 (verde). Nace en el
 * suelo; FireflyBrain.start la sube a su altura (los machos) o la posa (las hembras).
 */
final class FireflySpawner {
    private static final float OFF_SITE_WEIGHT = 0.4f;
    /** Vegetacion: una capa abajo y otra arriba del suelo. */
    private static final int PLANT_LAYERS = 1;
    private static final int WATER_HEIGHT = 2;
    private static final int MAX_LOCAL = 64;
    /**
     * De dia no aparecen: la actividad se suaviza entre el dia (0) y el atardecer (1) y a media tarde ya pasa de 0.5. Solo se
     * intenta desde la puesta del sol (12300) hasta antes del alba (23500).
     */
    private static final long DUSK_FROM = 12300L;
    private static final long DAWN_AT = 23500L;
    private static final long DAY_TICKS = 24000L;

    private final SpawnDirector director;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos scan = new BlockPos.MutableBlockPos();
    private final double[] samplePoint = new double[2];
    private final Creature[] nearby = new Creature[MAX_LOCAL];

    FireflySpawner(SpawnDirector director) {
        this.director = director;
    }

    boolean tryNatural(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense, SpeciesDef species,
                       float activity) {
        RandomSource rng = director.random();
        long time = level.getDayTime() % DAY_TICKS;
        if (activity <= 0f || time < DUSK_FROM || time > DAWN_AT || rng.nextFloat() >= activity) {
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
        if (manager.grid().anyWithin(px, pz, spawn.minSpacing())) {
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
        VarietyDef variety = director.chooseVariety(species, biome, ground);
        SpeciesDef.Firefly rules = species.firefly();
        SpeciesDef.FireflyVariety fv = rules.varieties().get(variety.id());
        if (biome.value().getBaseTemperature() < fv.minTemperature()) {
            return false;
        }
        if (countVariety(manager, px, top, pz, spawn.localRadius(), species, variety) >= fv.localCap()) {
            return false;
        }
        SpeciesDef.Habitat habitat = rules.habitat();
        float weight = variety.biomes().test(biome) ? 1f : OFF_SITE_WEIGHT;
        float best = 1f;
        if (plantsNear(level, cursor, habitat)) {
            weight *= habitat.plantFactor();
        }
        best *= habitat.plantFactor();
        if (habitat.waterVarieties().contains(variety.id())) {
            best *= habitat.waterFactor();
            if (director.hasWaterNear(level, cursor, habitat.waterRadius(), WATER_HEIGHT)) {
                weight *= habitat.waterFactor();
            }
        }
        // El mejor lugar posible sale siempre; el resto en proporcion.
        if (rng.nextFloat() >= weight / best) {
            return false;
        }
        float own = variety.activityOr(species.activity()).at(level.getDayTime(), level.getRainLevel(1f));
        if (own <= 0f || rng.nextFloat() >= own / Math.max(activity, own)) {
            return false;
        }
        manager.add(new Creature(species, variety, director.nextSerial(), rng.nextLong(), px, top, pz), level);
        return true;
    }

    private int countVariety(CreatureManager manager, double x, double y, double z, int radius, SpeciesDef species,
                             VarietyDef variety) {
        int n = manager.grid().collect(x, y, z, radius, species, nearby);
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (nearby[i].variety == variety) {
                count++;
            }
            nearby[i] = null;
        }
        return count;
    }

    /** Pasto alto, helechos o flores (habitat.plants) a plantRadius del suelo, en la capa del suelo y la de arriba. */
    private boolean plantsNear(Level level, BlockPos ground, SpeciesDef.Habitat habitat) {
        int r = habitat.plantRadius();
        for (int dy = 0; dy <= PLANT_LAYERS; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    scan.set(ground.getX() + dx, ground.getY() + 1 + dy, ground.getZ() + dz);
                    if (habitat.plants().test(level.getBlockState(scan))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
