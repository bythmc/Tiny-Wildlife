package com.tinywildlife.population;

import com.tinywildlife.creature.Behavior;
import com.tinywildlife.creature.Brains;
import com.tinywildlife.creature.CaveProbe;
import com.tinywildlife.creature.CaveWeaverBrain;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.Lattice;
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
 * Aparicion de las especies de cueva. No hay mapa de superficie que consultar: se sortea un punto cerca del
 * jugador, se busca aire y, segun como toque aparecer (colgando de un hilo, pegada al techo o caminando por el
 * piso), el techo que lo cierra y el piso de abajo. Se verifica que sea una cueva (sin luz de cielo, poca luz de
 * bloque, techo hondo) dentro de la franja de altura de la especie.
 */
final class CaveSpawner {
    /** Alrededor del jugador se sortea la altura a +-12 bloques: una cueva se extiende en las tres direcciones. */
    private static final float VERTICAL_RANGE = 12f;
    /** Si la celda sorteada es roca se sube hasta cuatro celdas buscando aire. */
    private static final int SEED_CELL_SEARCH = 4;
    /** El hilo no sale justo del centro ni del borde de la celda. */
    private static final double ANCHOR_INSET = 0.25;
    private static final float COMMAND_SPACING = 0.8f;

    private static final float SUMMON_MIN_DISTANCE = 2.5f;
    private static final float SUMMON_MAX_DISTANCE = 9f;
    private static final float SUMMON_HALF_ARC = 1.05f;
    private static final float SUMMON_VERTICAL_MIN = -1f;
    private static final float SUMMON_VERTICAL_MAX = 4f;
    private static final int SUMMON_ATTEMPTS_PER_ENTITY = 24;
    /** Cuanto se baja desde la celda sorteada buscando piso. */
    private static final int GROUND_SCAN = 12;
    /** En el piso no aparece justo en el borde de la celda. */
    private static final double GROUND_INSET = 0.15;

    private enum Kind { HANG, PERCH, GROUND }

    private final SpawnDirector director;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final double[] samplePoint = new double[2];

    CaveSpawner(SpawnDirector director) {
        this.director = director;
    }

    boolean tryNatural(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                       SpeciesDef species) {
        RandomSource rng = director.random();
        director.sampleAround(sense, species.spawn(), samplePoint);
        double py = sense.y + (rng.nextFloat() * 2f - 1f) * VERTICAL_RANGE;
        return place(manager, level, player, sense, species, samplePoint[0], py, samplePoint[1], true);
    }

    /** Para el comando: delante del jugador, sin las reglas de la aparicion natural. */
    int summon(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
               SpeciesDef species, int amount) {
        RandomSource rng = director.random();
        float baseAngle = (float) Math.atan2(sense.lookZ, sense.lookX);
        int placed = 0;
        for (int n = 0; n < amount; n++) {
            for (int attempt = 0; attempt < SUMMON_ATTEMPTS_PER_ENTITY; attempt++) {
                double angle = baseAngle + (rng.nextFloat() - 0.5f) * 2f * SUMMON_HALF_ARC;
                double dist = Mth.lerp(rng.nextFloat(), SUMMON_MIN_DISTANCE, SUMMON_MAX_DISTANCE);
                double py = sense.y + Mth.lerp(rng.nextFloat(), SUMMON_VERTICAL_MIN, SUMMON_VERTICAL_MAX);
                if (place(manager, level, player, sense, species,
                        sense.x + Math.cos(angle) * dist, py, sense.z + Math.sin(angle) * dist, false)) {
                    placed++;
                    break;
                }
            }
        }
        return placed;
    }

    private boolean place(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                          SpeciesDef species, double px, double py, double pz, boolean natural) {
        if (!manager.probe().isLoaded(level, px, pz)) {
            return false;
        }
        RandomSource rng = director.random();
        Lattice lattice = manager.lattice();
        SpeciesDef.Cave cave = species.cave();
        SpeciesDef.Hang hang = species.hang();
        int blockX = Mth.floor(px);
        int blockZ = Mth.floor(pz);
        Kind kind = pickKind(cave, rng);

        int seedY = Integer.MIN_VALUE;
        int startY = Mth.floor(py);
        for (int i = 0; i <= SEED_CELL_SEARCH; i++) {
            if (lattice.isFree(level, blockX, startY + i, blockZ)) {
                seedY = startY + i;
                break;
            }
        }
        if (seedY == Integer.MIN_VALUE) {
            return false;
        }
        if (kind == Kind.GROUND) {
            return placeOnGround(manager, level, player, sense, species, px, pz, seedY, natural);
        }
        int ceilingY = CaveProbe.ceilingAbove(level, lattice, species.climb(), blockX, seedY, blockZ,
                cave.ceilingScan());
        if (ceilingY == CaveProbe.NONE) {
            return false;
        }
        if (hang == null) {
            return placeOnCeiling(manager, level, player, sense, species, blockX, blockZ, ceilingY, natural);
        }

        float clearance = Mth.lerp(rng.nextFloat(), hang.clearanceMin(), hang.clearanceMax());
        float limit = CaveProbe.maxDrop(level, lattice, hang, blockX, ceilingY, blockZ, clearance);
        if (limit < hang.minDrop()) {
            return false;
        }
        float length = Mth.lerp(rng.nextFloat(), hang.minDrop(), limit);
        double span = 1.0 - 2.0 * ANCHOR_INSET;
        double anchorX = blockX + ANCHOR_INSET + span * rng.nextDouble();
        double anchorZ = blockZ + ANCHOR_INSET + span * rng.nextDouble();
        double bodyY = ceilingY - length;
        int bodyCellY = Mth.floor(bodyY);

        BlockState ceilingState = level.getBlockState(cursor.set(blockX, ceilingY, blockZ));
        Holder<Biome> biome = level.getBiome(cursor.set(blockX, bodyCellY, blockZ));

        float spacing = COMMAND_SPACING;
        if (natural) {
            SpeciesDef.Spawn spawn = species.spawn();
            if (!species.biomes().test(biome)
                    || !isDarkCave(level, lattice, cave, blockX, bodyCellY, blockZ, ceilingY)
                    || rng.nextFloat() >= species.altitude().weight(bodyY)
                    || manager.grid().count(anchorX, bodyY, anchorZ, spawn.localRadius(), species) >= spawn.localCap()
                    || !director.isHiddenFromPlayer(level, player, sense, anchorX, bodyY, anchorZ)) {
                return false;
            }
            spacing = spawn.minSpacing();
        }
        if (manager.grid().anyWithin(anchorX, bodyY, anchorZ, spacing)) {
            return false;
        }

        VarietyDef variety = director.chooseVariety(species, biome, ceilingState);
        if (kind == Kind.PERCH) {
            Creature creature = new Creature(species, variety, director.nextSerial(), rng.nextLong(),
                    anchorX, ceilingY, anchorZ);
            CaveWeaverBrain.perchAt(creature, anchorX, ceilingY, anchorZ, clearance);
            manager.add(creature, level);
            return true;
        }
        Creature creature = new Creature(species, variety, director.nextSerial(), rng.nextLong(),
                anchorX, bodyY, anchorZ);
        CaveWeaverBrain.hangFrom(creature, anchorX, ceilingY, anchorZ, length, limit, clearance);
        manager.add(creature, level);
        return true;
    }

    /** Una saltadora de cueva (sin hilo) camina bajo el techo: anclada en la cara de abajo del bloque, sin hilo ni piso que medir. */
    private boolean placeOnCeiling(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                                   SpeciesDef species, int blockX, int blockZ, int ceilingY, boolean natural) {
        RandomSource rng = director.random();
        Lattice lattice = manager.lattice();
        double span = 1.0 - 2.0 * ANCHOR_INSET;
        double anchorX = blockX + ANCHOR_INSET + span * rng.nextDouble();
        double anchorZ = blockZ + ANCHOR_INSET + span * rng.nextDouble();
        int bodyCellY = ceilingY - 1;
        BlockState ceilingState = level.getBlockState(cursor.set(blockX, ceilingY, blockZ));
        Holder<Biome> biome = level.getBiome(cursor.set(blockX, bodyCellY, blockZ));

        float spacing = COMMAND_SPACING;
        if (natural) {
            SpeciesDef.Spawn spawn = species.spawn();
            if (!species.biomes().test(biome)
                    || !isDarkCave(level, lattice, species.cave(), blockX, bodyCellY, blockZ, ceilingY)
                    || rng.nextFloat() >= species.altitude().weight(ceilingY)
                    || manager.grid().count(anchorX, ceilingY, anchorZ, spawn.localRadius(), species) >= spawn.localCap()
                    || !director.isHiddenFromPlayer(level, player, sense, anchorX, ceilingY, anchorZ)) {
                return false;
            }
            spacing = spawn.minSpacing();
        }
        if (manager.grid().anyWithin(anchorX, ceilingY, anchorZ, spacing)) {
            return false;
        }
        VarietyDef variety = director.chooseVariety(species, biome, ceilingState);
        Creature creature = new Creature(species, variety, director.nextSerial(), rng.nextLong(), anchorX, ceilingY, anchorZ);
        Brains.perchOnCeiling(creature, anchorX, ceilingY, anchorZ);
        manager.add(creature, level);
        return true;
    }

    /** Camina por el piso de la cueva: busca suelo bajo la celda sorteada y la deja ahi (la de hilo, con la marcha de la lobo; la saltadora arranca sola). */
    private boolean placeOnGround(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                                  SpeciesDef species, double px, double pz, int seedY, boolean natural) {
        RandomSource rng = director.random();
        Lattice lattice = manager.lattice();
        SpeciesDef.Cave cave = species.cave();
        double x = Mth.floor(px) + GROUND_INSET + (1.0 - 2.0 * GROUND_INSET) * rng.nextDouble();
        double z = Mth.floor(pz) + GROUND_INSET + (1.0 - 2.0 * GROUND_INSET) * rng.nextDouble();
        int blockX = Mth.floor(x);
        int blockZ = Mth.floor(z);

        double top = manager.probe().surfaceY(level, x, z, seedY + 1.0, seedY - GROUND_SCAN);
        if (Double.isNaN(top)) {
            return false;
        }
        // La celda de aire que pisa y la de arriba tienen que estar libres; el piso puede ser una losa o una alfombra.
        int airY = Mth.ceil(top - 1e-6);
        if (!lattice.isFree(level, blockX, airY, blockZ) || !lattice.isFree(level, blockX, airY + 1, blockZ)) {
            return false;
        }

        BlockState groundState = level.getBlockState(cursor.set(blockX, Mth.floor(top - 0.01), blockZ));
        Holder<Biome> biome = level.getBiome(cursor.set(blockX, airY, blockZ));

        float spacing = COMMAND_SPACING;
        if (natural) {
            SpeciesDef.Spawn spawn = species.spawn();
            if (!species.grounds().test(groundState)
                    || !species.biomes().test(biome)
                    || !isDarkCave(level, lattice, cave, blockX, airY, blockZ, airY + 1)
                    || rng.nextFloat() >= species.altitude().weight(top)
                    || manager.grid().count(x, top, z, spawn.localRadius(), species) >= spawn.localCap()
                    || !director.isHiddenFromPlayer(level, player, sense, x, top, z)) {
                return false;
            }
            spacing = spawn.minSpacing();
        }
        if (manager.grid().anyWithin(x, top, z, spacing)) {
            return false;
        }

        VarietyDef variety = director.chooseVariety(species, biome, groundState);
        Creature creature = new Creature(species, variety, director.nextSerial(), rng.nextLong(), x, top, z);
        if (species.behavior() == Behavior.DANGLER) {
            CaveWeaverBrain.standOn(creature);
        }
        manager.add(creature, level);
        return true;
    }

    private static Kind pickKind(SpeciesDef.Cave cave, RandomSource rng) {
        float roll = rng.nextFloat() * (cave.hangWeight() + cave.perchWeight() + cave.groundWeight());
        if (roll < cave.hangWeight()) {
            return Kind.HANG;
        }
        return roll < cave.hangWeight() + cave.perchWeight() ? Kind.PERCH : Kind.GROUND;
    }

    /** Sin luz de cielo, con poca luz de bloque, y con el techo hondo bajo la superficie. */
    private static boolean isDarkCave(Level level, Lattice lattice, SpeciesDef.Cave cave,
                                      int x, int bodyY, int z, int ceilingY) {
        if (!level.dimensionType().hasSkyLight()) {
            return false;
        }
        if (lattice.skyLight(level, x, bodyY, z) > 0 || lattice.skyLight(level, x, ceilingY - 1, z) > 0) {
            return false;
        }
        if (lattice.blockLight(level, x, bodyY, z) > cave.maxBlockLight()
                || lattice.blockLight(level, x, ceilingY - 1, z) > cave.maxBlockLight()) {
            return false;
        }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return ceilingY <= surface - cave.minDepth();
    }
}
