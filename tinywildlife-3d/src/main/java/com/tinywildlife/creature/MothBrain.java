package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.population.SpatialGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Cerebro de la polilla (POLILLA_PROMPTS F3). Reusa el vuelo, el posado y las busquedas de ButterflyBrain (mismo ButterflyState);
 * lo propio esta en MothState. Estados: DRIFT, SEEK, FEED, ORBIT, REST, FLEE.
 *
 * Luz por gradiente, sin escanear bloques: cada light.checkTicks mira la luz de bloque (no la del cielo) en la celda actual y en las 6
 * vecinas a probeDistance. Con luz actual >= minLevel y un vecino mas brillante, el rumbo se mezcla hacia el (attract; attractNoDiet
 * en luna y atlas). Con luz >= orbitLevel la fuente queda marcada (subiendo de a una celda hacia la mas brillante) y pasa a ORBIT:
 * vuelo transversal con un angulo a la fuente que baja de 90 a 60 grados, radio final 0.4 a 1.2, un poco por debajo de la fuente.
 * Tope de polillas por fuente con la SpatialGrid. Al amanecer (la actividad baja de 0.2 despues de haber estado activa) busca
 * refugio como el ROOST de la mariposa y se va fuera de vista.
 */
final class MothBrain {
    private static final int SENSE_TICKS = 10;
    private static final double DESPAWN_DISTANCE = 64.0;
    private static final int HIDE_CHECK_TICKS = 20;
    private static final float PLAYER_BODY_HEIGHT = 1.0f;
    private static final float RUN_SPEED = 0.22f;
    private static final float CROUCH_FACTOR = 0.6f;
    /** Refugio: empieza al bajar la actividad de esto (despues de haber estado activa); se despierta por encima de WAKE. */
    private static final float SHELTER_ACTIVITY = 0.2f;
    private static final float WAKE_ACTIVITY = 0.4f;
    private static final int SHELTER_SAMPLES_PER_TICK = 2;
    private static final int SHELTER_GIVE_UP = 200;

    private static final float DRIFT_TURN_NOISE = 0.06f;
    private static final float SEEK_CHANCE = 0.5f;
    private static final int RETRY_MIN = 60;
    private static final int RETRY_EXTRA = 60;
    private static final int SEEK_TIMEOUT = 300;
    private static final int TARGET_CHECK_TICKS = 20;
    private static final float FEED_LEAVE_PER_TICK = 0.004f;
    /** Esfinge: suspendida a 0.1 bloques de la flor, con deriva de +-0.01 bl/tick (ruido). */
    private static final float HOVER_HEIGHT = 0.1f;
    private static final float HOVER_DRIFT = 0.01f;
    private static final float HOVER_DRIFT_RATE = 0.15f;

    /** Seguir la luz: mezcla del rumbo vertical hacia el vecino mas brillante. */
    private static final float LIGHT_CLIMB = 0.8f;
    private static final float ORBIT_ZIGZAG = 0.3f;
    private static final float ORBIT_HEIGHT_NOISE = 0.25f;
    private static final float ORBIT_HEIGHT_RATE = 0.05f;
    /** Dentro del radio final el angulo se abre por encima de 90 grados para no chocar con la fuente. */
    private static final float ORBIT_PUSH_OUT = 0.6f;
    private static final float ORBIT_SPEED_FACTOR = 1.1f;
    private static final int MAX_NEIGHBOURS = 32;
    private static final Creature[] NEIGHBOURS = new Creature[MAX_NEIGHBOURS];

    private static final float FLEE_CLIMB = 2.0f;
    /** El destello solo si esta posada o volando lento (fraccion del crucero). */
    private static final float FLASH_SLOW = 0.6f;
    private static final float FLASH_EASE = 0.35f;

    private static final float FLAP_BLEND_RATE = 0.25f;
    private static final float HOLD_EASE = 0.2f;
    private static final float FLEE_FREQ = 1.25f;
    private static final int TICKS_PER_SECOND = 20;

    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();
    private static final int[] DX = {0, 0, 1, -1, 0, 0};
    private static final int[] DY = {1, -1, 0, 0, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    private MothBrain() {
    }

    static void start(Creature c) {
        ButterflyBrain.start(c);
        c.moth.mode = MothState.Mode.DRIFT;
        c.moth.ticks = ButterflyBrain.driftTicks(c, c.butterfly);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe, Lattice lattice) {
        ButterflyState s = c.butterfly;
        MothState m = c.moth;
        SpeciesDef.Butterfly b = c.species.butterfly();
        SpeciesDef.Moth rules = c.species.moth();
        c.age++;
        c.activity = activity;
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.prevHeading = c.heading;
        c.prevSurfaceBlend = c.surfaceBlend;
        c.prevOffsetX = c.offsetX;
        c.prevOffsetY = c.offsetY;
        c.prevOffsetZ = c.offsetZ;
        c.prevAbdomenPitch = c.abdomenPitch;
        c.prevHeadPitch = c.headPitch;
        s.prevWingPhase = s.wingPhase;
        s.prevFlap = s.flap;
        s.prevHoldAngle = s.holdAngle;
        s.prevAmplitudeScale = s.amplitudeScale;
        m.prevFlash = m.flash;

        if (!probe.isLoaded(level, c.x, c.z)) {
            SpiderBrain.updateFrame(c, false);
            return;
        }
        if ((c.age + c.serial) % SENSE_TICKS == 0) {
            senseGround(c, s, level, probe);
        }
        if (m.avoidTicks > 0 && --m.avoidTicks == 0) {
            m.avoidSource = Long.MIN_VALUE;
        }

        double dx = player.x - c.x;
        double dy = player.y + PLAYER_BODY_HEIGHT - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > DESPAWN_DISTANCE) {
            c.removed = true;
            return;
        }
        if (activity >= SHELTER_ACTIVITY) {
            m.wasActive = true;
        }
        if (m.sheltering && (c.age + c.serial) % HIDE_CHECK_TICKS == 0 && ButterflyBrain.hidden(c, player)
                && (s.perched || s.leaving)) {
            c.removed = true;
            return;
        }
        if (!m.sheltering && m.wasActive && activity < SHELTER_ACTIVITY && m.mode != MothState.Mode.FLEE) {
            startShelter(c, s, m);
        }
        if (m.mode != MothState.Mode.FLEE && threatened(c, s, m, b, rules, player, dist)) {
            startFlee(c, s, m, rules);
        }
        if (m.mode != MothState.Mode.FEED && (c.age + c.serial) % rules.light().checkTicks() == 0) {
            senseLight(c, s, m, rules, level);
        }

        switch (m.mode) {
            case DRIFT -> drift(c, s, m, b, level);
            case SEEK -> seek(c, s, m, b, level);
            case FEED -> feed(c, s, m, b, level);
            case ORBIT -> orbit(c, s, m, b, rules, level);
            case REST -> rest(c, s, m, b, rules, level, player, activity);
            case FLEE -> flee(c, s, m, b, level, player);
        }
        wings(c, s, m, b, rules);
        ButterflyBrain.posture(c, s, b);
        SpiderBrain.updateFrame(c, false);
    }

    // ---------------------------------------------------------------- sentidos

    private static void senseGround(Creature c, ButterflyState s, Level level, GroundProbe probe) {
        if (s.perched) {
            return;
        }
        double ground = probe.surfaceY(level, c.x, c.z, c.y, c.y - 16.0);
        if (Double.isNaN(ground)) {
            ground = Math.min(c.y, level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(c.x), Mth.floor(c.z)));
        }
        s.groundY = ground;
    }

    /** Gradiente de luz de bloque: 7 lecturas de getBrightness por chequeo, sin recorrer bloques ni mirar emisiones. */
    private static void senseLight(Creature c, ButterflyState s, MothState m, SpeciesDef.Moth rules, Level level) {
        SpeciesDef.MothLight light = rules.light();
        int bx = Mth.floor(c.x);
        int by = Mth.floor(c.y);
        int bz = Mth.floor(c.z);
        CURSOR.set(bx, by, bz);
        m.lightNow = level.getBrightness(LightLayer.BLOCK, CURSOR);
        if (m.mode == MothState.Mode.ORBIT || m.mode == MothState.Mode.REST && !m.sheltering && m.hasSource) {
            climbToSource(m, level);
            return;
        }
        if (m.sheltering || m.mode == MothState.Mode.FLEE) {
            return;
        }
        int best = m.lightNow;
        int bestDir = -1;
        for (int d = 0; d < 6; d++) {
            CURSOR.set(bx + DX[d] * light.probeDistance(), by + DY[d] * light.probeDistance(), bz + DZ[d] * light.probeDistance());
            int value = level.getBrightness(LightLayer.BLOCK, CURSOR);
            if (value > best) {
                best = value;
                bestDir = d;
            }
        }
        if (m.lightNow >= light.orbitLevel()) {
            long key = BlockPos.asLong(bx, by, bz);
            if (key != m.avoidSource) {
                m.sourceX = bx + 0.5;
                m.sourceY = by + 0.5;
                m.sourceZ = bz + 0.5;
                m.hasSource = true;
                climbToSource(m, level);
                startOrbit(c, s, m, rules);
            }
            return;
        }
        if (m.lightNow < light.minLevel() || bestDir < 0) {
            m.following = false;
            return;
        }
        if (!m.following) {
            m.following = true;
            m.trailX = c.x;
            m.trailZ = c.z;
        }
        double tx = c.x - m.trailX;
        double tz = c.z - m.trailZ;
        if (tx * tx + tz * tz > light.range() * light.range()) {
            // Tope duro de busqueda desde donde empezo a seguirla.
            m.following = false;
            return;
        }
        m.lightDir = bestDir;
    }

    /** Sube de a una celda hacia la vecina mas brillante: la fuente marcada converge sin escanear (la luz cambia sin saltos). */
    private static void climbToSource(MothState m, Level level) {
        int x = Mth.floor(m.sourceX);
        int y = Mth.floor(m.sourceY);
        int z = Mth.floor(m.sourceZ);
        CURSOR.set(x, y, z);
        int best = level.getBrightness(LightLayer.BLOCK, CURSOR);
        int bestDir = -1;
        for (int d = 0; d < 6; d++) {
            CURSOR.set(x + DX[d], y + DY[d], z + DZ[d]);
            int value = level.getBrightness(LightLayer.BLOCK, CURSOR);
            if (value > best) {
                best = value;
                bestDir = d;
            }
        }
        if (bestDir >= 0) {
            m.sourceX += DX[bestDir];
            m.sourceY += DY[bestDir];
            m.sourceZ += DZ[bestDir];
        }
        m.sourceLight = best;
    }

    private static boolean threatened(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, SpeciesDef.Moth rules,
                                      PlayerSense player, float dist) {
        boolean dazzled = m.mode == MothState.Mode.ORBIT;
        float crouch = player.crouching ? CROUCH_FACTOR : 1f;
        float panic = c.species.pace().panicRadius() / s.boldness * crouch * (dazzled ? rules.orbit().panicFactor() : 1f);
        if (dist < panic) {
            return true;
        }
        if (player.speed < PlayerSense.STILL_SPEED) {
            return false;
        }
        float alert = (player.speed > RUN_SPEED ? b.alertRunRadius() : c.species.pace().alertRadius()) / s.boldness * crouch
                * (dazzled ? rules.orbit().alertFactor() : 1f);
        return dist < alert;
    }

    // ---------------------------------------------------------------- estados

    private static void drift(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, Level level) {
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        s.goalHeading = Angles.wrap(s.goalHeading + DRIFT_TURN_NOISE * Noise.smooth(c.noiseSeed + 53L, c.age * 0.05f));
        float heading = s.goalHeading;
        double goalY = s.groundY + ButterflyBrain.altitude(c, s);
        if (m.following && m.lightDir >= 0) {
            SpeciesDef.MothLight light = c.species.moth().light();
            float attract = m.mv.eats() ? light.attract() : light.attractNoDiet();
            if (DY[m.lightDir] == 0) {
                float toward = (float) Math.atan2(DZ[m.lightDir], DX[m.lightDir]);
                heading = Angles.wrap(heading + Angles.wrap(toward - heading) * attract);
                s.goalHeading = heading;
            } else {
                goalY = Mth.lerp(LIGHT_CLIMB * attract, goalY, c.y + DY[m.lightDir] * light.probeDistance());
            }
        }
        ButterflyBrain.fly(c, s, b, level, heading, s.v.cruise(), goalY, 1f, true);
        if (--m.ticks <= 0) {
            if (m.mv.eats() && c.rng.nextFloat() < SEEK_CHANCE) {
                m.mode = MothState.Mode.SEEK;
                s.hasTarget = false;
                m.ticks = 0;
            } else {
                m.ticks = ButterflyBrain.driftTicks(c, s);
            }
        }
    }

    private static void seek(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, Level level) {
        if (!s.hasTarget) {
            if (!ButterflyBrain.findFood(c, s, b, level)) {
                m.mode = MothState.Mode.DRIFT;
                m.ticks = RETRY_MIN + c.rng.nextInt(RETRY_EXTRA);
                return;
            }
            if (m.mv.hover()) {
                // La esfinge no se posa: el destino queda encima de la flor (approach suma la altura de posada).
                s.ty += HOVER_HEIGHT;
            }
            m.ticks = 0;
        }
        m.ticks++;
        if (m.ticks > SEEK_TIMEOUT || (m.ticks % TARGET_CHECK_TICKS == 0 && !stillFood(c, s, m, b, level))) {
            ButterflyBrain.remember(s, s.tx, s.ty, s.tz);
            s.hasTarget = false;
            m.mode = MothState.Mode.DRIFT;
            m.ticks = RETRY_MIN + c.rng.nextInt(RETRY_EXTRA);
            return;
        }
        if (ButterflyBrain.approach(c, s, b, level)) {
            if (!m.mv.hover()) {
                ButterflyBrain.perch(c, s, s.tx, s.ty, s.tz, s.targetNormal);
            } else {
                s.vx = 0f;
                s.vy = 0f;
                s.vz = 0f;
                s.flySpeed = 0f;
            }
            m.mode = MothState.Mode.FEED;
            SpeciesDef.Diet diet = b.diet();
            m.ticks = Math.round((diet.feedMin() + c.rng.nextInt(diet.feedMax() - diet.feedMin() + 1)) * s.restlessness);
        }
    }

    private static boolean stillFood(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, Level level) {
        if (!m.mv.hover()) {
            return ButterflyBrain.targetStillFood(s, b, level);
        }
        CURSOR.set(s.tx, s.ty - HOVER_HEIGHT - 0.01, s.tz);
        return b.diet().flowers().test(level.getBlockState(CURSOR));
    }

    private static void feed(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, Level level) {
        s.feeding = true;
        if (m.mv.hover()) {
            // Suspendida frente a la flor, con deriva de ruido alrededor del punto.
            float t = c.age * HOVER_DRIFT_RATE;
            float stance = ButterflyBrain.stance(c);
            double hx = s.tx + HOVER_DRIFT * 4f * Noise.smooth(c.noiseSeed + 211L, t);
            double hy = s.ty + stance + HOVER_DRIFT * 4f * Noise.smooth(c.noiseSeed + 223L, t);
            double hz = s.tz + HOVER_DRIFT * 4f * Noise.smooth(c.noiseSeed + 227L, t);
            c.x += Mth.clamp(hx - c.x, -HOVER_DRIFT, HOVER_DRIFT);
            c.y += Mth.clamp(hy - c.y, -HOVER_DRIFT, HOVER_DRIFT);
            c.z += Mth.clamp(hz - c.z, -HOVER_DRIFT, HOVER_DRIFT);
            c.speed = 0f;
        }
        if (--m.ticks <= 0 || c.rng.nextFloat() < FEED_LEAVE_PER_TICK
                || (c.age % TARGET_CHECK_TICKS == 0 && !stillFood(c, s, m, b, level))) {
            s.feeding = false;
            ButterflyBrain.remember(s, s.tx, s.ty, s.tz);
            s.hasTarget = false;
            ButterflyBrain.takeOff(c, s);
            m.mode = MothState.Mode.DRIFT;
            m.ticks = ButterflyBrain.driftTicks(c, s);
        }
    }

    private static void startOrbit(Creature c, ButterflyState s, MothState m, SpeciesDef.Moth rules) {
        SpeciesDef.MothOrbit o = rules.orbit();
        if (orbitingNear(c, m, o) >= o.maxPerSource()) {
            // Fuente llena: sigue de largo y no vuelve por un rato.
            avoid(c, m, o);
            return;
        }
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        s.feeding = false;
        s.hasTarget = false;
        m.following = false;
        m.mode = MothState.Mode.ORBIT;
        m.orbitAge = 0;
        m.ticks = o.ticksMin() + c.rng.nextInt(o.ticksMax() - o.ticksMin() + 1);
        m.orbitRadius = Mth.lerp(c.rng.nextFloat(), o.radiusMin(), o.radiusMax());
        m.orbitSide = c.rng.nextBoolean() ? 1f : -1f;
    }

    private static int orbitingNear(Creature c, MothState m, SpeciesDef.MothOrbit o) {
        SpatialGrid grid = ButterflyCourtship.grid();
        if (grid == null) {
            return 0;
        }
        int n = grid.collect(m.sourceX, m.sourceY, m.sourceZ, o.sourceRadius(), c.species, NEIGHBOURS);
        int count = 0;
        for (int i = 0; i < n; i++) {
            Creature other = NEIGHBOURS[i];
            if (other != c && other.moth != null && other.moth.mode == MothState.Mode.ORBIT) {
                count++;
            }
            NEIGHBOURS[i] = null;
        }
        return count;
    }

    private static void avoid(Creature c, MothState m, SpeciesDef.MothOrbit o) {
        m.avoidSource = BlockPos.asLong(Mth.floor(m.sourceX), Mth.floor(m.sourceY), Mth.floor(m.sourceZ));
        m.avoidTicks = o.cooldownMin() + c.rng.nextInt(o.cooldownMax() - o.cooldownMin() + 1);
        m.hasSource = false;
        m.following = false;
        m.mode = MothState.Mode.DRIFT;
        m.ticks = m.avoidTicks;
    }

    private static void orbit(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, SpeciesDef.Moth rules,
                              Level level) {
        SpeciesDef.MothOrbit o = rules.orbit();
        if (m.sourceLight < rules.light().orbitLevel()) {
            // Apagaron o taparon la fuente: suelta la orbita sin saltos (sigue volando desde donde esta).
            m.hasSource = false;
            m.mode = MothState.Mode.DRIFT;
            m.ticks = ButterflyBrain.driftTicks(c, s);
            return;
        }
        m.orbitAge++;
        double dx = m.sourceX - c.x;
        double dz = m.sourceZ - c.z;
        float dist = (float) Math.sqrt(dx * dx + dz * dz);
        float toSource = (float) Math.atan2(dz, dx);
        float angle = Mth.lerp(Math.min(1f, m.orbitAge / (float) o.tighten()), o.angleStart(), o.angleEnd());
        if (dist < m.orbitRadius) {
            angle = Angles.HALF_PI + ORBIT_PUSH_OUT * (m.orbitRadius - dist) / m.orbitRadius;
        }
        float heading = Angles.wrap(toSource - m.orbitSide * angle);
        double goalY = m.sourceY - o.below() + ORBIT_HEIGHT_NOISE * Noise.smooth(c.noiseSeed + 307L, c.age * ORBIT_HEIGHT_RATE);
        ButterflyBrain.fly(c, s, b, level, heading, s.v.cruise() * ORBIT_SPEED_FACTOR, goalY, ORBIT_ZIGZAG, false);

        if (c.rng.nextFloat() < o.restChance() && findRestNearSource(c, s, m, level)) {
            m.mode = MothState.Mode.REST;
            m.ticks = o.restMin() + c.rng.nextInt(o.restMax() - o.restMin() + 1);
            return;
        }
        if (--m.ticks <= 0) {
            avoid(c, m, o);
        }
    }

    /** Un bloque solido a 1 de la fuente con una cara libre: ahi roza o se posa un rato. */
    private static boolean findRestNearSource(Creature c, ButterflyState s, MothState m, Level level) {
        int x = Mth.floor(m.sourceX) + c.rng.nextInt(3) - 1;
        int y = Mth.floor(m.sourceY) + c.rng.nextInt(3) - 1;
        int z = Mth.floor(m.sourceZ) + c.rng.nextInt(3) - 1;
        CURSOR.set(x, y, z);
        BlockState state = level.getBlockState(CURSOR);
        if (state.isAir() || !state.isCollisionShapeFullBlock(level, CURSOR)) {
            return false;
        }
        int first = c.rng.nextInt(6);
        for (int n = 0; n < 6; n++) {
            int normal = (first + n) % 6;
            CURSOR.set(x + (int) Surfaces.NX[normal], y + (int) Surfaces.NY[normal], z + (int) Surfaces.NZ[normal]);
            if (level.getBlockState(CURSOR).isAir()) {
                ButterflyBrain.setFaceTarget(c, s, x, y, z, normal);
                return true;
            }
        }
        return false;
    }

    private static void startShelter(Creature c, ButterflyState s, MothState m) {
        if (s.perched && m.mode == MothState.Mode.REST) {
            // Ya posada: se queda ahi como refugio.
            m.sheltering = true;
            return;
        }
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        s.feeding = false;
        s.hasTarget = false;
        s.leaving = false;
        s.roostSearch = 0;
        m.hasSource = false;
        m.following = false;
        m.sheltering = true;
        m.mode = MothState.Mode.REST;
        m.ticks = 0;
    }

    private static void rest(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, SpeciesDef.Moth rules,
                             Level level, PlayerSense player, float activity) {
        if (s.perched) {
            if (m.sheltering) {
                if (activity >= WAKE_ACTIVITY) {
                    m.sheltering = false;
                    m.ticks = 0;
                }
                return;
            }
            if (--m.ticks <= 0) {
                ButterflyBrain.takeOff(c, s);
                if (m.hasSource && m.sourceLight >= rules.light().orbitLevel()) {
                    m.mode = MothState.Mode.ORBIT;
                    m.ticks = rules.orbit().ticksMin();
                } else {
                    m.mode = MothState.Mode.DRIFT;
                    m.ticks = ButterflyBrain.driftTicks(c, s);
                }
            }
            return;
        }
        if (s.leaving) {
            float away = (float) Math.atan2(c.z - player.z, c.x - player.x);
            ButterflyBrain.fly(c, s, b, level, away, s.v.cruise(), s.groundY + ButterflyBrain.altitude(c, s), 0.5f, true);
            return;
        }
        if (!s.hasTarget) {
            if (!m.sheltering) {
                m.mode = MothState.Mode.DRIFT;
                m.ticks = ButterflyBrain.driftTicks(c, s);
                return;
            }
            for (int i = 0; i < SHELTER_SAMPLES_PER_TICK && !s.hasTarget; i++) {
                ButterflyBrain.findCover(c, s, level);
            }
            if (!s.hasTarget) {
                ButterflyBrain.fly(c, s, b, level, s.goalHeading, s.v.cruise(), s.groundY + ButterflyBrain.altitude(c, s), 1f, true);
                if (++s.roostSearch >= SHELTER_GIVE_UP) {
                    s.leaving = true;
                }
                return;
            }
        }
        if (ButterflyBrain.approach(c, s, b, level)) {
            ButterflyBrain.perch(c, s, s.tx, s.ty, s.tz, s.targetNormal);
        }
    }

    private static void startFlee(Creature c, ButterflyState s, MothState m, SpeciesDef.Moth rules) {
        s.feeding = false;
        s.hasTarget = false;
        m.following = false;
        m.sheltering = false;
        m.mode = MothState.Mode.FLEE;
        SpeciesDef.ButterflyFlight f = c.species.butterfly().flight();
        m.ticks = f.fleeMin() + c.rng.nextInt(f.fleeMax() - f.fleeMin() + 1);
        m.flashedThisFlee = false;
        m.flashTicks = 0;
        if (m.mv.flash() && (s.perched || s.flySpeed < s.v.cruise() * FLASH_SLOW)) {
            // El tigre primero muestra las traseras (12 a 20 ticks) y recien despues huye; una vez por huida.
            SpeciesDef.Flash flash = rules.flash();
            m.flashTicks = flash.ticksMin() + c.rng.nextInt(flash.ticksMax() - flash.ticksMin() + 1);
            m.flashedThisFlee = true;
            return;
        }
        if (s.perched) {
            ButterflyBrain.takeOff(c, s);
        }
        m.fleeBaseY = c.y;
    }

    private static void flee(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, Level level, PlayerSense player) {
        if (m.flashTicks > 0) {
            m.flashTicks--;
            if (!s.perched) {
                s.vx *= 0.8f;
                s.vy *= 0.8f;
                s.vz *= 0.8f;
                c.x += s.vx;
                c.y += s.vy;
                c.z += s.vz;
            }
            if (m.flashTicks == 0) {
                if (s.perched) {
                    ButterflyBrain.takeOff(c, s);
                }
                m.fleeBaseY = c.y;
            }
            return;
        }
        float away = (float) Math.atan2(c.z - player.z, c.x - player.x);
        SpeciesDef.ButterflyFlight f = b.flight();
        double goalY = Math.min(m.fleeBaseY + FLEE_CLIMB, s.groundY + s.v.altitudeMax() + FLEE_CLIMB);
        ButterflyBrain.fly(c, s, b, level, away, s.v.cruise() * f.fleeFactor(), goalY, f.fleeZigzag() / f.zigzag(), false);
        if (--m.ticks <= 0) {
            m.mode = MothState.Mode.DRIFT;
            m.ticks = ButterflyBrain.driftTicks(c, s);
            s.goalHeading = c.heading;
        }
    }

    // ---------------------------------------------------------------- alas

    /**
     * Posada: en techo (rest, alas caidas) o planas (bask: luna y atlas); comiendo posada, aleteo lento. La esfinge comiendo sigue
     * aleteando a frecuencia plena (vibracion). El destello del tigre se mezcla aparte (flash, lo usa el modelo).
     */
    private static void wings(Creature c, ButterflyState s, MothState m, SpeciesDef.Butterfly b, SpeciesDef.Moth rules) {
        SpeciesDef.ButterflyWings w = b.wings();
        float hzFactor = 1f;
        float flapTarget;
        float amplitude = 1f;
        float holdTarget = w.glide();
        float restHold = m.mv.flatRest() ? w.bask() : w.rest();
        if (s.perched) {
            flapTarget = 0f;
            holdTarget = restHold;
            if (m.mode == MothState.Mode.FEED) {
                flapTarget = 1f;
                hzFactor = w.feedFreq();
                amplitude = w.feedAmplitude();
            }
        } else {
            flapTarget = s.glideTicks > 0 ? 0f : 1f;
            if (m.mode == MothState.Mode.FLEE) {
                hzFactor = FLEE_FREQ;
            }
        }
        boolean flashing = m.mode == MothState.Mode.FLEE && m.flashTicks > 0;
        if (flashing) {
            flapTarget = 0f;
        }
        m.flash += ((flashing ? 1f : 0f) - m.flash) * FLASH_EASE;
        s.flapHz += (s.baseHz * hzFactor - s.flapHz) * w.freqSmoothing();
        s.wingPhase += s.flapHz / TICKS_PER_SECOND;
        s.flap += (flapTarget - s.flap) * FLAP_BLEND_RATE;
        s.holdAngle += (holdTarget - s.holdAngle) * HOLD_EASE;
        s.amplitudeScale += (amplitude - s.amplitudeScale) * HOLD_EASE;
    }
}
