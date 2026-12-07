package com.tinywildlife.population;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.CaveProbe;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.PlayerSense;
import com.tinywildlife.ecology.Matchers;
import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Decide cuando y donde aparece algo nuevo, y se asegura de que no se note. */
final class SpawnDirector {
    /** Con el jugador quieto el ritmo sube hasta triplicarse a los 20 s: ahi es cuando mas se mira alrededor. */
    private static final float STILL_RAMP_TICKS = 400f;
    private static final float STILL_BOOST_MAX = 3f;
    /** Se apunta a donde estara el jugador dentro de 1.5 s, no a donde esta. */
    private static final float PREDICT_TICKS = 30f;
    private static final float MOVING_PLAYER_SPEED = 0.05f;
    private static final double AHEAD_SPREAD = 0.8;
    private static final int ATTEMPTS_PER_ROLL = 6;
    /** Buscar techo en una cueva falla seguido y cuesta pocas consultas: se prueba mas veces por tirada. */
    private static final int CAVE_ATTEMPTS_PER_ROLL = 16;
    private static final int IDLE_RETRY_TICKS = 40;
    private static final int MIN_RETRY_TICKS = 10;
    private static final float MIN_RATE = 0.05f;
    private static final float COOLDOWN_JITTER_MIN = 0.7f;
    private static final float COOLDOWN_JITTER_RANGE = 0.6f;
    private static final int INITIAL_COOLDOWN_TICKS = 40;

    /** Mas alla de 36 bloques una arana de este tamano no se distingue: se puede aparecer a la vista. */
    private static final double HIDDEN_DISTANCE_SQ = 36.0 * 36.0;
    /** Mitad del angulo de vision que se considera "mirando": 65 grados. */
    private static final float VIEW_HALF_ANGLE_COS = 0.4226f;
    private static final double EYE_RAY_LIFT = 0.05;
    static final double MAX_VERTICAL_OFFSET = 24.0;
    static final int SURFACE_SEARCH_DEPTH = 3;
    private static final float COMMAND_SPACING = 0.8f;
    /** Una variedad fuera de su bioma o suelo pesa 0.4: aparece, pero menos que en su lugar. */
    private static final float OFF_SITE_WEIGHT = 0.4f;

    private static final float SUMMON_MIN_DISTANCE = 2.5f;
    private static final float SUMMON_MAX_DISTANCE = 9f;
    private static final float SUMMON_HALF_ARC = 1.05f;
    private static final int SUMMON_ATTEMPTS_PER_ENTITY = 12;

    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    /** Para mirar alrededor del suelo sin perder cursor, que apunta al suelo elegido. */
    private final BlockPos.MutableBlockPos scan = new BlockPos.MutableBlockPos();
    private final double[] samplePoint = new double[2];
    private final RandomSource rng = RandomSource.create();
    /** El ultimo intento fallo por el suelo: la especie sorteada no tiene donde aparecer por aca. */
    private boolean groundMiss;
    private final CaveSpawner caves = new CaveSpawner(this);
    private final FlyerSpawner flyers = new FlyerSpawner(this);
    private final HopperSpawner hoppers = new HopperSpawner(this);
    private final ButterflySpawner butterflies = new ButterflySpawner(this);
    private final MothSpawner moths = new MothSpawner(this);
    private final BumblebeeSpawner bumblebees = new BumblebeeSpawner(this);
    private final DragonflySpawner dragonflies = new DragonflySpawner(this);
    private final FireflySpawner fireflies = new FireflySpawner(this);
    /** Variedad que pidio el comando summon (null fuera del comando o sin variedad). */
    private VarietyDef forcedVariety;
    private int cooldown = INITIAL_COOLDOWN_TICKS;
    private int nextSerial;

    RandomSource random() {
        return rng;
    }

    int nextSerial() {
        return nextSerial++;
    }

    void reset() {
        cooldown = INITIAL_COOLDOWN_TICKS;
    }

    void tick(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense) {
        if (--cooldown > 0) {
            return;
        }
        List<SpeciesDef> pool = manager.enabledSpecies();
        if (pool.isEmpty() || manager.size() >= ClientConfig.MAX_CREATURES.get()) {
            cooldown = IDLE_RETRY_TICKS;
            return;
        }

        // Bajo tierra solo aparecen las de cueva; en la superficie, las demas.
        boolean underground = CaveProbe.isUnderground(level, manager.lattice(), sense);
        SpeciesDef species = pickSpecies(pool, underground);
        if (species == null) {
            cooldown = IDLE_RETRY_TICKS;
            return;
        }
        float activity = species.activity().at(level.getDayTime(), level.getRainLevel(1f));
        float stillBoost = Math.min(STILL_BOOST_MAX,
                1f + (STILL_BOOST_MAX - 1f) * sense.stillTicks / STILL_RAMP_TICKS);
        float rate = Math.max(MIN_RATE, activity) * stillBoost * ClientConfig.SPAWN_RATE.get().floatValue();
        float interval = species.spawn().intervalTicks() / Math.max(MIN_RATE, rate);
        cooldown = Math.max(MIN_RETRY_TICKS,
                Math.round(interval * (COOLDOWN_JITTER_MIN + COOLDOWN_JITTER_RANGE * rng.nextFloat())));

        boolean cave = species.cave() != null;
        int attempts = cave ? CAVE_ATTEMPTS_PER_ROLL : ATTEMPTS_PER_ROLL;
        boolean everyGroundMiss = !cave;
        for (int attempt = 0; attempt < attempts; attempt++) {
            groundMiss = false;
            boolean placed = cave
                    ? caves.tryNatural(manager, level, player, sense, species)
                    : species.moth() != null
                            ? moths.tryNatural(manager, level, player, sense, species, activity)
                    : species.bumblebee() != null
                            ? bumblebees.tryNatural(manager, level, player, sense, species, activity)
                    : species.firefly() != null
                            ? fireflies.tryNatural(manager, level, player, sense, species, activity)
                    : species.dragonfly() != null || species.damselfly() != null
                            ? dragonflies.tryNatural(manager, level, player, sense, species, activity)
                    : species.butterfly() != null
                            ? butterflies.tryNatural(manager, level, player, sense, species, activity)
                    : species.flyer() != null
                            ? flyers.tryNatural(manager, level, player, sense, species, activity)
                            : species.hopper() != null
                                    ? hoppers.tryNatural(manager, level, player, sense, species, activity)
                                    : tryNatural(manager, level, player, sense, species);
            if (placed) {
                return;
            }
            everyGroundMiss &= groundMiss;
        }
        if (everyGroundMiss) {
            // Una especie de suelo raro (la arenera) sorteada donde no hay de ese suelo: no gasta el turno de las
            // demas. Se vuelve a sortear enseguida en vez de esperar el intervalo entero.
            cooldown = MIN_RETRY_TICKS;
        }
    }

    /** Para el comando: coloca hasta "amount" entidades delante del jugador, sin las reglas de aparicion natural. */
    int summon(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
               SpeciesDef species, VarietyDef variety, int amount) {
        forcedVariety = variety;
        try {
            return summonPlaced(manager, level, player, sense, species, amount);
        } finally {
            forcedVariety = null;
        }
    }

    private int summonPlaced(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                             SpeciesDef species, int amount) {
        if (species.cave() != null) {
            return caves.summon(manager, level, player, sense, species, amount);
        }
        float baseAngle = (float) Math.atan2(sense.lookZ, sense.lookX);
        int placed = 0;
        for (int n = 0; n < amount; n++) {
            for (int attempt = 0; attempt < SUMMON_ATTEMPTS_PER_ENTITY; attempt++) {
                double angle = baseAngle + (rng.nextFloat() - 0.5f) * 2f * SUMMON_HALF_ARC;
                double dist = SUMMON_MIN_DISTANCE + (SUMMON_MAX_DISTANCE - SUMMON_MIN_DISTANCE) * rng.nextFloat();
                double px = sense.x + Math.cos(angle) * dist;
                double pz = sense.z + Math.sin(angle) * dist;
                if (place(manager, level, player, sense, species, px, pz, false)) {
                    placed++;
                    break;
                }
            }
        }
        return placed;
    }

    private boolean tryNatural(CreatureManager manager, Level level, LocalPlayer player,
                               PlayerSense sense, SpeciesDef species) {
        sampleAround(sense, species.spawn(), samplePoint);
        return place(manager, level, player, sense, species, samplePoint[0], samplePoint[1], true);
    }

    /**
     * Punto horizontal al azar a la distancia de la especie, apuntando a donde estara el jugador y, si camina,
     * sesgado hacia donde va. out recibe x y z.
     */
    void sampleAround(PlayerSense sense, SpeciesDef.Spawn spawn, double[] out) {
        double angle;
        if (sense.speed > MOVING_PLAYER_SPEED) {
            angle = Math.atan2(sense.vz, sense.vx) + rng.nextGaussian() * AHEAD_SPREAD;
        } else {
            angle = rng.nextDouble() * Math.PI * 2.0;
        }
        // Raiz del azar entre los cuadrados de los radios: reparte parejo por area y no se amontona cerca.
        double minSq = (double) spawn.minDistance() * spawn.minDistance();
        double maxSq = (double) spawn.maxDistance() * spawn.maxDistance();
        double dist = Math.sqrt(minSq + rng.nextDouble() * (maxSq - minSq));
        out[0] = sense.x + sense.vx * PREDICT_TICKS + Math.cos(angle) * dist;
        out[1] = sense.z + sense.vz * PREDICT_TICKS + Math.sin(angle) * dist;
    }

    private boolean place(CreatureManager manager, Level level, LocalPlayer player, PlayerSense sense,
                          SpeciesDef species, double px, double pz, boolean natural) {
        int blockX = Mth.floor(px);
        int blockZ = Mth.floor(pz);
        if (!manager.probe().isLoaded(level, px, pz)) {
            return false;
        }

        // El servidor no manda al cliente el heightmap NO_LEAVES: ahi devuelve el piso del mundo y no hay suelo.
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ);
        double top = manager.probe().surfaceY(level, px, pz, surface, surface - SURFACE_SEARCH_DEPTH);
        if (Double.isNaN(top) || Math.abs(top - sense.y) > MAX_VERTICAL_OFFSET) {
            return false;
        }

        if (natural && rng.nextFloat() >= species.altitude().weight(top)) {
            return false;
        }

        BlockPos ground = cursor.set(blockX, Mth.floor(top - 0.01), blockZ);
        BlockState groundState = level.getBlockState(ground);
        if (groundState.is(Blocks.SNOW)) {
            // Con nieve fina encima, el suelo de verdad es el bloque de abajo.
            ground = cursor.set(blockX, ground.getY() - 1, blockZ);
            groundState = level.getBlockState(ground);
        }
        if (!species.grounds().test(groundState)) {
            groundMiss = true;
            return false;
        }
        SpeciesDef.Ambush ambush = species.ambush();
        if (natural && ambush != null
                && !Matchers.hasColumn(level, ground, species.grounds(), ambush.minColumn(), scan)) {
            return false;
        }
        Holder<Biome> biome = level.getBiome(ground);

        float spacing = COMMAND_SPACING;
        if (natural) {
            SpeciesDef.Spawn spawn = species.spawn();
            if (!species.biomes().test(biome)) {
                return false;
            }
            if (manager.grid().count(px, pz, spawn.localRadius(), species) >= spawn.localCap()) {
                return false;
            }
            if (!isHiddenFromPlayer(level, player, sense, px, top, pz)) {
                return false;
            }
            spacing = spawn.minSpacing();
        }
        if (manager.grid().anyWithin(px, pz, spacing)) {
            return false;
        }
        // La mas cara va al final: solo se mira el agua si todo lo demas paso.
        if (natural && ambush != null && hasWaterNear(level, ground, ambush.waterRadius(), ambush.waterHeight())) {
            return false;
        }

        VarietyDef variety = chooseVariety(species, biome, groundState);
        if (ambush != null) {
            variety = GroundTint.apply(variety, level, ground, groundState);
        }
        manager.add(new Creature(species, variety, nextSerial++, rng.nextLong(), px, top, pz), level);
        return true;
    }

    /** Agua dentro del cuadrado de lado 2 * radius + 1 alrededor del suelo, y de height bloques arriba y abajo. */
    boolean hasWaterNear(Level level, BlockPos center, int radius, int height) {
        for (int dy = -height; dy <= height; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    scan.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (level.getFluidState(scan).is(FluidTags.WATER)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Oculto = lejos, fuera del cono de vision o tapado por un bloque. Cualquiera de las tres alcanza. */
    boolean isHiddenFromPlayer(Level level, LocalPlayer player, PlayerSense sense,
                                       double x, double y, double z) {
        double dx = x - sense.x;
        double dz = z - sense.z;
        double distSq = dx * dx + dz * dz;
        if (distSq > HIDDEN_DISTANCE_SQ) {
            return true;
        }
        double dist = Math.sqrt(distSq);
        if (dist > 1e-4) {
            double cos = (dx * sense.lookX + dz * sense.lookZ) / dist;
            if (cos < VIEW_HALF_ANGLE_COS) {
                return true;
            }
        }
        Vec3 target = new Vec3(x, y + EYE_RAY_LIFT, z);
        ClipContext context = new ClipContext(sense.eye, target, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player);
        return level.clip(context).getType() == HitResult.Type.BLOCK;
    }

    /** Elige entre las que corresponden al lugar (cueva o superficie), ponderando por peso; null si no hay ninguna. */
    private SpeciesDef pickSpecies(List<SpeciesDef> pool, boolean underground) {
        float total = 0f;
        for (int i = 0; i < pool.size(); i++) {
            if (fitsPlace(pool.get(i), underground)) {
                total += pool.get(i).spawn().weight();
            }
        }
        if (total <= 0f) {
            return null;
        }
        float roll = rng.nextFloat() * total;
        SpeciesDef last = null;
        for (int i = 0; i < pool.size(); i++) {
            SpeciesDef candidate = pool.get(i);
            if (!fitsPlace(candidate, underground)) {
                continue;
            }
            last = candidate;
            roll -= candidate.spawn().weight();
            if (roll <= 0f) {
                return candidate;
            }
        }
        return last;
    }

    /** Una especie de peso 0 no se sortea nunca por si sola (solo con el comando summon). */
    private static boolean fitsPlace(SpeciesDef species, boolean underground) {
        return species.spawn().weight() > 0f && (species.cave() != null) == underground;
    }

    /** Todas las variedades pueden salir en cualquier lado; las que encajan con el bioma y el suelo, mas seguido. */
    VarietyDef chooseVariety(SpeciesDef species, Holder<Biome> biome, BlockState ground) {
        if (forcedVariety != null) {
            return forcedVariety;
        }
        List<VarietyDef> all = species.varieties();
        float total = 0f;
        for (int i = 0; i < all.size(); i++) {
            total += weightAt(all.get(i), biome, ground);
        }
        float roll = rng.nextFloat() * total;
        for (int i = 0; i < all.size(); i++) {
            VarietyDef v = all.get(i);
            roll -= weightAt(v, biome, ground);
            if (roll <= 0f) {
                return v;
            }
        }
        return all.get(all.size() - 1);
    }

    private static float weightAt(VarietyDef v, Holder<Biome> biome, BlockState ground) {
        return fits(v, biome, ground) ? v.weight() : v.weight() * OFF_SITE_WEIGHT;
    }

    private static boolean fits(VarietyDef v, Holder<Biome> biome, BlockState ground) {
        return v.biomes().test(biome) && v.grounds().test(ground);
    }
}
