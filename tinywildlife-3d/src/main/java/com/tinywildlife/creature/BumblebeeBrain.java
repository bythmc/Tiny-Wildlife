package com.tinywildlife.creature;

import com.tinywildlife.client.BumbleSounds;
import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Cerebro del abejorro (ABEJORRO_PROMPTS F3). Reusa el vuelo, el posado y los sentidos de ButterflyBrain (mismo ButterflyState); lo
 * propio esta en BumblebeeState. Estados: DRIFT, SEEK, APPROACH, FEED, BUZZ, THREAT, HOME, FLEE.
 *
 * Vuelo pesado: la velocidad se acerca a la buscada con accel al acelerar y brake al frenar; trayectos casi rectos entre flores con un
 * arco lateral de ruido; suspendido 8 a 15 ticks con vaiven antes de posarse; al despegar baja 0.15 bloques en 6 ticks y recien despues
 * sube. Constancia floral (racha de 3 a 6 visitas al mismo tipo), flores azules preferidas y FlowerClaims para repartirse un campo.
 * Sin asignaciones por tick.
 */
final class BumblebeeBrain {
    private static final int SENSE_TICKS = 10;
    private static final double DESPAWN_DISTANCE = 64.0;
    private static final float PLAYER_BODY_HEIGHT = 1.0f;
    private static final float CROUCH_FACTOR = 0.6f;
    /** Actividad por debajo de la cual es noche o lluvia (rain 0): vuelve al nido. */
    private static final float HOME_ACTIVITY = 0.05f;
    private static final float VIEW_HALF_ANGLE_COS = 0.4226f;

    private static final float DRIFT_TURN_NOISE = 0.04f;
    private static final int DRIFT_MIN = 30;
    private static final int DRIFT_EXTRA = 60;
    private static final int RETRY_MIN = 40;
    private static final int RETRY_EXTRA = 40;
    /** Despues de una flor sigue buscando (no deriva) casi siempre. */
    private static final float NEXT_FLOWER_CHANCE = 0.8f;
    private static final float SEEK_VERTICAL = 3f;
    private static final float FLOWER_DEFAULT_TOP = 0.6f;
    private static final float TARGET_JITTER = 0.12f;
    private static final int APPROACH_TIMEOUT = 300;
    private static final int TARGET_CHECK_TICKS = 20;

    /** Llegada: frena desde ARRIVAL_DISTANCE; a HOVER_START del punto queda suspendido. */
    private static final float ARRIVAL_DISTANCE = 1.5f;
    private static final float ARRIVAL_MIN_SPEED = 0.2f;
    private static final float HOVER_START = 0.3f;
    private static final float HOVER_UP = 0.12f;
    private static final float HOVER_SWAY = 0.05f;
    private static final float HOVER_SWAY_RATE = 0.12f;
    private static final float HOVER_STEP = 0.025f;
    /** Arco lateral: ruido lento, angulo maximo. */
    private static final float ARC_RATE = 0.03f;
    private static final float ARC_MAX_ANGLE = 0.5f;
    private static final float TRAVEL_ZIGZAG = 0.25f;

    private static final int BURST_GAP_MIN = 10;
    private static final int BURST_GAP_EXTRA = 30;
    private static final float THREAT_CLOSER = 0.05f;
    private static final float HOME_CLIMB = 1.0f;
    private static final float HOME_ZIGZAG = 0.2f;
    private static final float FLEE_CLIMB = 1.5f;

    private static final float ABDOMEN_REST = -0.06f;
    private static final float ABDOMEN_SWAY = 0.05f;
    private static final float ABDOMEN_SWAY_RATE = 0.08f;
    private static final float POSTURE_EASE = 0.3f;
    private static final float FLAP_BLEND_RATE = 0.3f;
    private static final float HOLD_EASE = 0.2f;
    private static final float LEG_EASE = 0.3f;
    private static final float SHAKE_EASE = 0.5f;
    private static final float FLEE_FREQ = 1.15f;
    private static final int TICKS_PER_SECOND = 20;
    private static final float ANGRY_THREAT_VOLUME = 0.35f;
    private static final float ANGRY_FLEE_VOLUME = 0.7f;
    private static final float BUZZ_VOLUME = 0.6f;

    private static final BlockPos.MutableBlockPos SCAN = new BlockPos.MutableBlockPos();

    private BumblebeeBrain() {
    }

    static void start(Creature c) {
        ButterflyBrain.start(c);
        BumblebeeState m = c.bumblebee;
        SpeciesDef.BeeFlowers fl = c.species.bumblebee().flowers();
        m.mode = BumblebeeState.Mode.DRIFT;
        m.ticks = driftTicks(c, c.butterfly);
        m.streakTarget = fl.streakMin() + c.rng.nextInt(fl.streakMax() - fl.streakMin() + 1);
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe) {
        ButterflyState s = c.butterfly;
        BumblebeeState m = c.bumblebee;
        SpeciesDef.Butterfly b = c.species.butterfly();
        SpeciesDef.Bumblebee rules = c.species.bumblebee();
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
        m.prevLegRaise = m.legRaise;
        m.prevShake = m.shake;

        if (!probe.isLoaded(level, c.x, c.z)) {
            SpiderBrain.updateFrame(c, false);
            return;
        }
        long now = level.getGameTime();
        PollenPuff.advance(now);
        if ((c.age + c.serial) % SENSE_TICKS == 0) {
            senseGround(c, s, level, probe);
        }

        double dx = player.x - c.x;
        double dy = player.y + PLAYER_BODY_HEIGHT - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > DESPAWN_DISTANCE) {
            remove(c, m, now, rules);
            return;
        }
        if (activity <= HOME_ACTIVITY && m.mode != BumblebeeState.Mode.HOME && m.mode != BumblebeeState.Mode.FLEE) {
            // Noche o lluvia: los vivos vuelven al nido.
            startHome(c, s, m, player, now, rules);
        }
        react(c, s, m, b, rules, player, dist, now);

        switch (m.mode) {
            case DRIFT -> drift(c, s, m, b, rules, level, now);
            case SEEK -> seek(c, s, m, b, rules, level, now);
            case APPROACH -> approach(c, s, m, b, rules, level, now);
            case FEED -> feed(c, s, m, b, rules, level, player, now);
            case BUZZ -> buzz(c, s, m, b, rules, level, now);
            case THREAT -> threat(c, s, m, b, rules, dist, now);
            case HOME -> home(c, s, m, b, rules, level, player, now);
            case FLEE -> flee(c, s, m, b, rules, level, player);
        }
        if (c.removed) {
            return;
        }
        wings(c, s, m, b);
        posture(c, s);
        m.legRaise += ((m.mode == BumblebeeState.Mode.THREAT ? 1f : 0f) - m.legRaise) * LEG_EASE;
        m.shake += ((m.mode == BumblebeeState.Mode.BUZZ ? 1f : 0f) - m.shake) * SHAKE_EASE;
        BumbleSounds.updateFlight(c, m, !s.perched);
        SpiderBrain.updateFrame(c, false);
    }

    // ---------------------------------------------------------------- sentidos y reaccion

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

    /** Posado: panico huye, amenaza levanta la pata. En vuelo: los radios de la mariposa (alerta 3, 5 si corre; panico 0.8). */
    private static void react(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                              PlayerSense player, float dist, long now) {
        if (m.mode == BumblebeeState.Mode.FLEE || m.mode == BumblebeeState.Mode.HOME) {
            return;
        }
        float crouch = player.crouching ? CROUCH_FACTOR : 1f;
        float panic = c.species.pace().panicRadius() / s.boldness * crouch;
        if (s.perched) {
            if (dist < panic) {
                startFlee(c, s, m, b, rules, now);
                return;
            }
            float radius = (player.crouching ? rules.threat().crouchRadius() : rules.threat().radius()) / s.boldness;
            if (m.mode != BumblebeeState.Mode.THREAT && dist < radius) {
                m.mode = BumblebeeState.Mode.THREAT;
                m.ticks = rules.threat().ticks();
                m.threatDistance = dist;
                s.feeding = false;
                BumbleSounds.play(c, BumbleSounds.ANGRY, ANGRY_THREAT_VOLUME, 1f);
                m.angrySounded = true;
            }
            return;
        }
        if (ButterflyBrain.threatened(c, s, b, player, dist)) {
            startFlee(c, s, m, b, rules, now);
        }
    }

    // ---------------------------------------------------------------- estados

    private static void drift(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                              Level level, long now) {
        if (s.perched) {
            takeOff(c, s, m, rules);
        }
        s.hasTarget = false;
        s.goalHeading = Angles.wrap(s.goalHeading + DRIFT_TURN_NOISE * Noise.smooth(c.noiseSeed + 53L, c.age * 0.05f));
        flyBee(c, s, m, b, rules, level, s.goalHeading, s.v.cruise(), s.groundY + ButterflyBrain.altitude(c, s), 1f);
        if (--m.ticks <= 0) {
            m.mode = BumblebeeState.Mode.SEEK;
            m.ticks = 0;
        }
    }

    private static void seek(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                             Level level, long now) {
        if (!findFlower(c, s, m, b, rules, level, now)) {
            m.mode = BumblebeeState.Mode.DRIFT;
            m.ticks = RETRY_MIN + c.rng.nextInt(RETRY_EXTRA);
            return;
        }
        FlowerClaims.occupy(m.claim, c.serial, now);
        m.mode = BumblebeeState.Mode.APPROACH;
        m.ticks = 0;
        m.hoverTicks = 0;
        // Ya en camino: un tick de vuelo para no quedar quieto.
        approach(c, s, m, b, rules, level, now);
    }

    private static void approach(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b,
                                 SpeciesDef.Bumblebee rules, Level level, long now) {
        if (s.perched) {
            takeOff(c, s, m, rules);
        }
        m.ticks++;
        if (m.ticks > APPROACH_TIMEOUT || (m.ticks % TARGET_CHECK_TICKS == 0 && !ButterflyBrain.targetStillFood(s, b, level))) {
            abandon(c, s, m, rules, now);
            return;
        }
        float stance = ButterflyBrain.stance(c);
        double gx = s.tx;
        double gy = s.ty + stance;
        double gz = s.tz;
        SpeciesDef.BeeFlight fl = rules.flight();
        if (m.hoverTicks > 0) {
            // Suspendido sobre la flor con vaiven de ruido; al terminar, baja y se posa.
            float t = c.age * HOVER_SWAY_RATE;
            double hx = gx + HOVER_SWAY * Noise.smooth(c.noiseSeed + 211L, t);
            double hy = gy + HOVER_UP + HOVER_SWAY * 0.5f * Noise.smooth(c.noiseSeed + 223L, t);
            double hz = gz + HOVER_SWAY * Noise.smooth(c.noiseSeed + 227L, t);
            c.x += Mth.clamp(hx - c.x, -HOVER_STEP, HOVER_STEP);
            c.y += Mth.clamp(hy - c.y, -HOVER_STEP, HOVER_STEP);
            c.z += Mth.clamp(hz - c.z, -HOVER_STEP, HOVER_STEP);
            c.speed = 0f;
            s.vx = 0f;
            s.vy = 0f;
            s.vz = 0f;
            if (--m.hoverTicks <= 0) {
                ButterflyBrain.perch(c, s, s.tx, s.ty, s.tz, Surfaces.UP);
                startFeed(c, s, m, b, rules, level);
            }
            return;
        }
        double dx = gx - c.x;
        double dy = gy + HOVER_UP - c.y;
        double dz = gz - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < HOVER_START) {
            m.hoverTicks = fl.hoverMin() + c.rng.nextInt(fl.hoverMax() - fl.hoverMin() + 1);
            s.flySpeed = 0f;
            return;
        }
        float horizontal = (float) Math.sqrt(dx * dx + dz * dz);
        float toward = horizontal > 1e-4f ? (float) Math.atan2(dz, dx) : c.heading;
        if (dist < ARRIVAL_DISTANCE * 0.5f) {
            // Tramo final: derecho al punto de suspension, sin pasarse.
            float step = Math.min(Math.max(s.flySpeed, s.v.cruise() * ARRIVAL_MIN_SPEED), dist);
            c.x += dx / dist * step;
            c.y += dy / dist * step;
            c.z += dz / dist * step;
            c.heading = Angles.wrap(c.heading + Mth.clamp(Angles.wrap(toward - c.heading), -0.3f, 0.3f));
            s.flySpeed += (s.v.cruise() * ARRIVAL_MIN_SPEED - s.flySpeed) * fl.brake();
            c.speed = step;
            return;
        }
        // Arco lateral: el desvio en bloques se pasa a angulo segun la distancia (se apaga al llegar).
        float arc = fl.arc() * Noise.smooth(c.noiseSeed + 331L, c.age * ARC_RATE);
        float heading = toward + Mth.clamp(arc / Math.max(dist, 0.5f), -ARC_MAX_ANGLE, ARC_MAX_ANGLE);
        float speed = s.v.cruise() * Mth.clamp(dist / ARRIVAL_DISTANCE, ARRIVAL_MIN_SPEED, 1f);
        flyBee(c, s, m, b, rules, level, heading, speed, gy + HOVER_UP, TRAVEL_ZIGZAG * Mth.clamp(dist / 4f, 0f, 1f));
    }

    private static void startFeed(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                                  Level level) {
        SpeciesDef.BeeFlowers fl = rules.flowers();
        SpeciesDef.Buzz bz = rules.buzz();
        m.mode = BumblebeeState.Mode.FEED;
        s.feeding = true;
        SpeciesDef.Diet diet = b.diet();
        m.feedTicks = Math.round((diet.feedMin() + c.rng.nextInt(diet.feedMax() - diet.feedMin() + 1)) * s.restlessness);
        m.load = Math.min(1f, m.load + Mth.lerp(c.rng.nextFloat(), fl.loadMin(), fl.loadMax()));
        SCAN.set(s.tx, s.ty - 0.01, s.tz);
        m.pollenColor = rules.pollenColor(level.getBlockState(SCAN));
        if (m.targetFlower == m.lastFlower) {
            m.streak++;
        } else {
            m.lastFlower = m.targetFlower;
            m.streak = 1;
            m.streakTarget = fl.streakMin() + c.rng.nextInt(fl.streakMax() - fl.streakMin() + 1);
        }
        boolean buzzes = m.tallFlower || c.rng.nextFloat() < bz.chance();
        m.burstsLeft = buzzes ? bz.burstsMin() + c.rng.nextInt(bz.burstsMax() - bz.burstsMin() + 1) : 0;
        m.burstGap = BURST_GAP_MIN + c.rng.nextInt(BURST_GAP_EXTRA);
        m.angrySounded = false;
    }

    private static void feed(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                             Level level, PlayerSense player, long now) {
        s.feeding = true;
        if (--m.feedTicks <= 0 || (c.age % TARGET_CHECK_TICKS == 0 && !ButterflyBrain.targetStillFood(s, b, level))) {
            endVisit(c, s, m, rules, player, now);
            return;
        }
        if (m.burstsLeft > 0 && --m.burstGap <= 0) {
            SpeciesDef.Buzz bz = rules.buzz();
            m.burstsLeft--;
            m.mode = BumblebeeState.Mode.BUZZ;
            m.ticks = bz.ticksMin() + c.rng.nextInt(bz.ticksMax() - bz.ticksMin() + 1);
            PollenPuff.emit(c, s.tx, s.ty + 0.02, s.tz, m.pollenColor);
            BumbleSounds.play(c, BumbleSounds.BUZZ, BUZZ_VOLUME, 1f);
        }
    }

    private static void buzz(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                             Level level, long now) {
        s.feeding = true;
        m.feedTicks--;
        if (--m.ticks <= 0) {
            m.mode = BumblebeeState.Mode.FEED;
            m.burstGap = BURST_GAP_MIN + c.rng.nextInt(BURST_GAP_EXTRA);
        }
    }

    private static void threat(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                               float dist, long now) {
        if (--m.ticks > 0) {
            return;
        }
        float radius = rules.threat().radius() / s.boldness;
        if (dist < radius && dist <= m.threatDistance + THREAT_CLOSER) {
            // Sigue ahi o se acerco: huye (no persigue ni ataca).
            startFlee(c, s, m, b, rules, now);
            return;
        }
        m.mode = BumblebeeState.Mode.FEED;
        s.feeding = true;
    }

    private static void startHome(Creature c, ButterflyState s, BumblebeeState m, PlayerSense player, long now,
                                  SpeciesDef.Bumblebee rules) {
        FlowerClaims.release(m.claim, c.serial, now, rules.flowers().claimTicks());
        m.claim = Long.MIN_VALUE;
        if (s.perched) {
            takeOff(c, s, m, rules);
        }
        s.feeding = false;
        s.hasTarget = false;
        m.mode = BumblebeeState.Mode.HOME;
        // Rumbo fijo alejandose del jugador: el nido "esta por alla".
        s.goalHeading = (float) Math.atan2(c.z - player.z, c.x - player.x);
    }

    private static void home(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                             Level level, PlayerSense player, long now) {
        SpeciesDef.BeeFlight fl = rules.flight();
        double goalY = s.groundY + s.v.altitudeMax() + HOME_CLIMB;
        flyBee(c, s, m, b, rules, level, s.goalHeading, fl.homeSpeed(), goalY, HOME_ZIGZAG);
        double dx = c.x - player.x;
        double dz = c.z - player.z;
        double d = Math.sqrt(dx * dx + dz * dz);
        boolean outOfView = d > 1e-3 && (dx * player.lookX + dz * player.lookZ) / d < VIEW_HALF_ANGLE_COS;
        if (d > fl.homeFar() || (d > fl.homeHidden() && outOfView)) {
            remove(c, m, now, rules);
        }
    }

    private static void startFlee(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                                  long now) {
        FlowerClaims.release(m.claim, c.serial, now, rules.flowers().claimTicks());
        m.claim = Long.MIN_VALUE;
        if (s.perched) {
            takeOff(c, s, m, rules);
        }
        s.feeding = false;
        s.hasTarget = false;
        m.mode = BumblebeeState.Mode.FLEE;
        SpeciesDef.ButterflyFlight f = b.flight();
        m.ticks = f.fleeMin() + c.rng.nextInt(f.fleeMax() - f.fleeMin() + 1);
        s.courtBaseY = c.y;
        BumbleSounds.play(c, BumbleSounds.ANGRY, ANGRY_FLEE_VOLUME, BumbleSounds.FLEE_PITCH);
    }

    private static void flee(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                             Level level, PlayerSense player) {
        float away = (float) Math.atan2(c.z - player.z, c.x - player.x);
        SpeciesDef.ButterflyFlight f = b.flight();
        double goalY = Math.min(s.courtBaseY + FLEE_CLIMB, s.groundY + s.v.altitudeMax() + FLEE_CLIMB);
        flyBee(c, s, m, b, rules, level, away, s.v.cruise() * f.fleeFactor(), goalY, f.fleeZigzag() / f.zigzag());
        if (--m.ticks <= 0) {
            m.mode = BumblebeeState.Mode.DRIFT;
            m.ticks = driftTicks(c, s);
            s.goalHeading = c.heading;
        }
    }

    private static void endVisit(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Bumblebee rules, PlayerSense player,
                                 long now) {
        if (m.load >= 1f) {
            // Cargada: al nido.
            startHome(c, s, m, player, now, rules);
            return;
        }
        FlowerClaims.release(m.claim, c.serial, now, rules.flowers().claimTicks());
        m.claim = Long.MIN_VALUE;
        s.feeding = false;
        s.hasTarget = false;
        takeOff(c, s, m, rules);
        if (c.rng.nextFloat() < NEXT_FLOWER_CHANCE) {
            m.mode = BumblebeeState.Mode.SEEK;
            m.ticks = 0;
        } else {
            m.mode = BumblebeeState.Mode.DRIFT;
            m.ticks = driftTicks(c, s);
        }
    }

    private static void abandon(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Bumblebee rules, long now) {
        FlowerClaims.release(m.claim, c.serial, now, rules.flowers().claimTicks());
        m.claim = Long.MIN_VALUE;
        s.hasTarget = false;
        m.hoverTicks = 0;
        m.mode = BumblebeeState.Mode.DRIFT;
        m.ticks = RETRY_MIN + c.rng.nextInt(RETRY_EXTRA);
    }

    private static void remove(Creature c, BumblebeeState m, long now, SpeciesDef.Bumblebee rules) {
        FlowerClaims.release(m.claim, c.serial, now, rules.flowers().claimTicks());
        m.claim = Long.MIN_VALUE;
        c.removed = true;
    }

    // ---------------------------------------------------------------- vuelo

    /** Despega como la mariposa, pero primero se deja caer takeoffDip bloques en dipTicks (flyBee lo aplica). */
    private static void takeOff(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Bumblebee rules) {
        if (!s.perched) {
            return;
        }
        ButterflyBrain.takeOff(c, s);
        s.vy = 0f;
        m.dipTicks = rules.flight().dipTicks();
    }

    /**
     * Un tick de vuelo pesado: la velocidad persigue goalSpeed con accel (subiendo) o brake (bajando) y despues vuela como la
     * mariposa (sin planeo). Durante el bajon del despegue, la altura la fija el bajon.
     */
    private static void flyBee(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b, SpeciesDef.Bumblebee rules,
                               Level level, float heading, float goalSpeed, double goalY, float zigzagScale) {
        SpeciesDef.BeeFlight fl = rules.flight();
        float rate = goalSpeed > s.flySpeed ? fl.accel() : fl.brake();
        s.flySpeed += (goalSpeed - s.flySpeed) * rate;
        ButterflyBrain.fly(c, s, b, level, heading, s.flySpeed, goalY, zigzagScale, false);
        if (m.dipTicks > 0) {
            m.dipTicks--;
            double y = c.prevY - fl.takeoffDip() / fl.dipTicks();
            if (y > s.groundY + 0.05 && !ButterflyBrain.solidAt(level, c.x, y, c.z)) {
                c.y = y;
            }
            s.vy = 0f;
        }
    }

    // ---------------------------------------------------------------- busqueda

    /**
     * SEEK: diet.samples muestras al azar en diet.radius, sin cache. Peso 1/(1+d), por constancy si es del tipo de la ultima flor (mientras
     * dura la racha) y por favoredFactor si es azul o violeta. Eleccion por sorteo ponderado en una pasada (sin listas). Descarta las
     * flores tomadas en FlowerClaims.
     */
    private static boolean findFlower(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b,
                                      SpeciesDef.Bumblebee rules, Level level, long now) {
        SpeciesDef.Diet diet = b.diet();
        SpeciesDef.BeeFlowers fl = rules.flowers();
        float total = 0f;
        boolean found = false;
        for (int i = 0; i < diet.samples(); i++) {
            int x = Mth.floor(c.x + (c.rng.nextFloat() * 2f - 1f) * diet.radius());
            int y = Mth.floor(s.groundY + (c.rng.nextFloat() * 2f - 1f) * SEEK_VERTICAL);
            int z = Mth.floor(c.z + (c.rng.nextFloat() * 2f - 1f) * diet.radius());
            SCAN.set(x, y, z);
            BlockState state = level.getBlockState(SCAN);
            if (!diet.flowers().test(state)) {
                continue;
            }
            boolean tall = state.hasProperty(DoublePlantBlock.HALF);
            if (tall && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER) {
                y++;
                SCAN.set(x, y, z);
                state = level.getBlockState(SCAN);
            }
            long key = BlockPos.asLong(x, y, z);
            if (FlowerClaims.taken(key, c.serial, now)) {
                continue;
            }
            double dx = x + 0.5 - c.x;
            double dy = y + 0.5 - c.y;
            double dz = z + 0.5 - c.z;
            float weight = 1f / (1f + (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            Block block = state.getBlock();
            if (m.lastFlower != null && m.streak < m.streakTarget && block == m.lastFlower) {
                weight *= fl.constancy();
            }
            if (fl.favored().test(state)) {
                weight *= fl.favoredFactor();
            }
            total += weight;
            if (c.rng.nextFloat() * total >= weight) {
                continue;
            }
            // Se apoya en la forma visible (las flores no tienen colision).
            VoxelShape shape = state.getShape(level, SCAN);
            double top = shape.isEmpty() ? FLOWER_DEFAULT_TOP : shape.max(Direction.Axis.Y);
            s.tx = x + 0.5 + (c.rng.nextFloat() * 2f - 1f) * TARGET_JITTER;
            s.ty = y + top;
            s.tz = z + 0.5 + (c.rng.nextFloat() * 2f - 1f) * TARGET_JITTER;
            s.targetNormal = Surfaces.UP;
            m.claim = key;
            m.targetFlower = block;
            m.tallFlower = tall;
            found = true;
        }
        s.hasTarget = found;
        return found;
    }

    private static int driftTicks(Creature c, ButterflyState s) {
        return Math.round((DRIFT_MIN + c.rng.nextInt(DRIFT_EXTRA)) * s.restlessness);
    }

    // ---------------------------------------------------------------- alas y postura

    /**
     * El abdomen pivota en el torax y cabecea poco: inclinacion de reposo y un vaiven lento de ruido en vuelo. No sigue la fase del
     * aleteo (a 10 Hz con 20 ticks se veria a saltos).
     */
    private static void posture(Creature c, ButterflyState s) {
        float target = ABDOMEN_REST + ABDOMEN_SWAY * s.flap * Noise.smooth(c.noiseSeed + 557L, c.age * ABDOMEN_SWAY_RATE);
        c.abdomenPitch += (target - c.abdomenPitch) * POSTURE_EASE;
        c.headPitch += (-c.abdomenPitch * 0.3f - c.headPitch) * POSTURE_EASE;
        c.surfaceBlend = 1f;
    }

    /** Abanico en vuelo (flap 1, frecuencia propia +-10 %), alas plegadas posado (flap 0). La fase la usa el modelo para el ruido. */
    private static void wings(Creature c, ButterflyState s, BumblebeeState m, SpeciesDef.Butterfly b) {
        SpeciesDef.ButterflyWings w = b.wings();
        float hzFactor = m.mode == BumblebeeState.Mode.FLEE ? FLEE_FREQ : 1f;
        float flapTarget = s.perched ? 0f : 1f;
        s.flapHz += (s.baseHz * m.fanFactor * hzFactor - s.flapHz) * w.freqSmoothing();
        s.wingPhase += s.flapHz / TICKS_PER_SECOND;
        s.flap += (flapTarget - s.flap) * FLAP_BLEND_RATE;
        s.holdAngle += ((s.perched ? w.rest() : w.glide()) - s.holdAngle) * HOLD_EASE;
        s.amplitudeScale += (1f - s.amplitudeScale) * HOLD_EASE;
    }
}
