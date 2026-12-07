package com.tinywildlife.creature;

import com.tinywildlife.client.CricketSounds;
import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Cerebro del grillo. Posado (aseo de antenas, mirada, canto), camina en rafagas de tripodes, trepa paredes con Climb, y si el
 * jugador se acerca o corre se congela unos ticks y huye en una cadena de saltos en zigzag. Solo salta desde el suelo: en una
 * pared camina, y huir desde una pared es soltarse. Si pierde el apoyo, cae.
 * La posicion es el punto de contacto con la superficie (como las aranas). Todos los tiempos, alcances y radios salen de cricket.json;
 * aca quedan solo las constantes de postura y de los temporizadores que el JSON no tiene.
 * Estados: POSADO es PERCHED, CAMINA es WALKING, TREPA es CLIMBING, AGACHA es CROUCH, SALTA es AIR; CANTA y HUYE son banderas de
 * HopperState (singing, fleeing) que conviven con esas fases.
 */
final class HopperBrain {
    // --- Posado ---
    private static final float MIN_ACTIVITY = 0.2f;
    private static final int SCAN_MIN_TICKS = 15;
    private static final int SCAN_EXTRA_TICKS = 40;
    private static final float SCAN_TURN_RANGE = 1.4f;
    private static final int GROOM_MIN_TICKS = 12;
    private static final int GROOM_EXTRA_TICKS = 20;
    private static final int GROOM_PAUSE_MIN_TICKS = 40;
    private static final int GROOM_PAUSE_EXTRA_TICKS = 90;
    private static final float SPONTANEOUS_BASE = 0.25f;
    private static final float HOP_HEADING_SPREAD = 1.2f;
    /** Tras la ultima caida de la huida se queda quieto un rato antes de volver a la rutina. */
    private static final int AFTER_FLEE_MIN_TICKS = 10;
    private static final int AFTER_FLEE_EXTRA_TICKS = 15;

    // --- Camina y trepa ---
    /** Una caminata dura esta cantidad de rafagas de la especie. */
    private static final int WALK_BURSTS = 3;
    private static final int WALL_MIN_TICKS = 120;
    private static final int WALL_EXTRA_TICKS = 200;
    private static final float DESCEND_SPREAD = 1.2f;
    private static final int STUCK_WINDOW_TICKS = 30;
    /** Sin avanzar al menos medio cuerpo en la ventana, esta atascado. */
    private static final float STUCK_PROGRESS = 0.5f;

    // --- Cuerpo ---
    private static final double STEP_DOWN = 0.25;
    private static final double CLIMB_RATE = 0.15;
    private static final double HEIGHT_EPSILON = 0.001;
    private static final int SUPPORT_CHECK_INTERVAL = 6;
    private static final double SUPPORT_SEARCH_DEPTH = 8.0;
    /** Alto del cuerpo, en S, para chocar en el aire con paredes y techos. */
    private static final float BODY_CLEARANCE = 0.5f;
    private static final double LAND_EPSILON = 1e-4;
    /** Distancia (en S) a la que mira adelante si hay un escalon que no puede caminar. */
    private static final float STEP_LOOKAHEAD = 0.65f;
    private static final int MAX_AIR_TICKS = 160;
    private static final float PUSH_DECAY = 0.6f;

    // --- Postura (solo dibujo) ---
    private static final float HEAD_ALERT_PITCH = 0.07f;
    private static final float HEAD_WALK_PITCH = -0.03f;
    private static final float ABDOMEN_ALERT_PITCH = 0.18f;
    private static final float ABDOMEN_REST_PITCH = 0.05f;
    private static final float ABDOMEN_CROUCH_PITCH = 0.3f;
    private static final float BREATH_PITCH = 0.04f;
    private static final float BREATH_RATE = 0.07f;
    private static final float BREATH_EXERTION_PITCH = 0.08f;
    private static final float BREATH_EXERTION_RATE = 0.1f;
    private static final float EXERTION_DECAY = 0.985f;

    // --- Sonido ---
    private static final float JUMP_VOLUME = 0.35f;
    private static final float LAND_VOLUME = 0.2f;
    /** La crepitacion de las alas es mas fuerte que el salto pero se apaga rapido: se mantiene baja para que no tape el resto. */
    private static final float WINGS_VOLUME = 0.3f;

    // --- Animacion (solo dibujo): suavizado de cada mezcla por tick ---
    private static final float AIR_EASE = 0.5f;
    /** Las alas abren y pliegan mas despacio que las patas: unos 5 ticks para abrirse. */
    private static final float WING_EASE = 0.3f;
    private static final float ALERT_EASE = 0.3f;
    private static final float WALK_EASE = 0.25f;
    private static final float GROOM_EASE = 0.2f;
    private static final float SING_EASE = 0.25f;
    private static final float PITCH_EASE = 0.4f;
    private static final float PITCH_PER_SPEED = 0.9f;
    private static final float PITCH_MAX = 0.4f;
    private static final float CROUCH_PITCH = 0.12f;

    private HopperBrain() {
    }

    static void start(Creature c) {
        HopperState s = c.hopState;
        c.surfaceBlend = 1f;
        c.prevSurfaceBlend = 1f;
        SpiderBrain.updateFrame(c, true);
        HopperGait.snap(c);
        enterPerched(c, s);
        // Escalonado para que los recien nacidos no arranquen sincronizados.
        s.ticks = 1 + c.rng.nextInt(Math.max(1, s.ticks));
        s.groomCooldown = GROOM_PAUSE_MIN_TICKS + c.rng.nextInt(GROOM_PAUSE_EXTRA_TICKS);
        s.songPause = range(c, c.species.hopper().song().pauseMin(), c.species.hopper().song().pauseMax());
        s.lastX = c.x;
        s.lastY = c.y;
        s.lastZ = c.z;
    }

    static void tick(Creature c, Level level, PlayerSense player, float activity, GroundProbe probe, Lattice lattice) {
        HopperState s = c.hopState;
        SpeciesDef.Hopper h = c.species.hopper();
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
        c.prevHeadYaw = c.headYaw;
        c.prevHeadPitch = c.headPitch;
        c.prevAbdomenYaw = c.abdomenYaw;
        c.prevAbdomenPitch = c.abdomenPitch;
        s.prevCrouch = s.crouch;
        if (c.landTicks > 0) {
            c.landTicks--;
        }
        s.push = s.push < 0.01f ? 0f : s.push * PUSH_DECAY;

        double dx = player.x - c.x;
        double dy = player.y - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        switch (s.phase) {
            case CROUCH -> crouch(c, s, h);
            case AIR -> air(c, s, h, level, player, probe, lattice);
            default -> onSurface(c, s, h, level, player, dist, probe, lattice);
        }

        animate(c, s);
        CricketSounds.updateSong(c, s);
        posture(c, s);
        SpiderBrain.updateFrame(c, false);
        if (s.phase == HopperState.Phase.CROUCH || s.phase == HopperState.Phase.AIR) {
            HopperGait.snap(c);
        } else {
            HopperGait.tick(c, level, probe, lattice);
        }
    }

    // ---------------------------------------------------------------- sobre una superficie

    private static void onSurface(Creature c, HopperState s, SpeciesDef.Hopper h, Level level, PlayerSense player,
                                  float dist, GroundProbe probe, Lattice lattice) {
        float sneak = player.crouching ? h.sneakFactor() : 1f;
        boolean threatened = threatened(c, h, player, dist, sneak);
        if (s.freezeTicks > 0) {
            c.goalSpeed = 0f;
            if (--s.freezeTicks <= 0) {
                if (threatened) {
                    beginFlee(c, s, h, player, level, probe);
                } else {
                    s.fleeing = false;
                    if (c.normal == Surfaces.UP) {
                        enterPerched(c, s);
                    }
                }
            }
        } else if (threatened) {
            startFreeze(c, s, h);
        } else {
            switch (s.phase) {
                case PERCHED -> perched(c, s, h, level, dist, sneak);
                case WALKING -> walking(c, s, h, level, lattice);
                default -> climbing(c, s, h, level, probe, lattice);
            }
        }
        if (s.phase == HopperState.Phase.PERCHED || s.phase == HopperState.Phase.WALKING
                || s.phase == HopperState.Phase.CLIMBING) {
            steer(c);
            moveBody(c, s, level, probe, lattice);
        }
    }

    /** Quieto y lejano no asusta; cerca asusta siempre y a distancia de huida, si se acerca o corre. Agachado, la mitad. */
    private static boolean threatened(Creature c, SpeciesDef.Hopper h, PlayerSense player, float dist, float sneak) {
        if (dist < h.stillIgnoreDistance() * sneak) {
            return true;
        }
        return player.speed > PlayerSense.STILL_SPEED && dist < c.hop.fleeDistance * sneak;
    }

    private static void startFreeze(Creature c, HopperState s, SpeciesDef.Hopper h) {
        s.freezeTicks = range(c, h.freezeMin(), h.freezeMax());
        s.singing = false;
        s.grooming = false;
        s.songPause = range(c, h.song().pauseMin(), h.song().pauseMax());
        c.goalSpeed = 0f;
        c.burstTicks = 0;
        c.pauseTicks = 0;
        c.mode = Creature.Mode.STALK;
        if (s.phase == HopperState.Phase.WALKING) {
            s.phase = HopperState.Phase.PERCHED;
        }
    }

    private static void perched(Creature c, HopperState s, SpeciesDef.Hopper h, Level level, float dist, float sneak) {
        c.goalSpeed = 0f;
        if (--s.scanTicks <= 0) {
            s.scanTicks = SCAN_MIN_TICKS + c.rng.nextInt(SCAN_EXTRA_TICKS);
            c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * SCAN_TURN_RANGE;
        }
        if (c.rng.nextFloat() < c.hop.hopPerTick * (SPONTANEOUS_BASE + c.activity)) {
            startSpontaneousHop(c, s, h);
            return;
        }
        song(c, s, h, level, dist, sneak);
        if (!s.singing) {
            groom(c, s);
            if (--s.ticks <= 0) {
                startWalk(c, s, h);
            }
        }
    }

    /** Aseo de antenas: tandas cortas, con pausas largas entre una y otra. */
    private static void groom(Creature c, HopperState s) {
        if (s.grooming) {
            if (--s.groomTicks <= 0) {
                s.grooming = false;
                s.groomCooldown = GROOM_PAUSE_MIN_TICKS + c.rng.nextInt(GROOM_PAUSE_EXTRA_TICKS);
            }
        } else if (--s.groomCooldown <= 0) {
            s.grooming = true;
            s.groomTicks = GROOM_MIN_TICKS + c.rng.nextInt(GROOM_EXTRA_TICKS);
        }
    }

    /**
     * Canto: solo los que cantan, posados en el suelo. Con el jugador cerca o con lluvia se callan y la pausa no corre; al
     * quedar libres esperan la pausa entera. Despues de cada trino hay otra pausa, y al terminarla cantan con probabilidad de
     * la actividad del momento.
     */
    private static void song(Creature c, HopperState s, SpeciesDef.Hopper h, Level level, float dist, float sneak) {
        if (!c.hop.sings) {
            return;
        }
        SpeciesDef.Song song = h.song();
        boolean silenced = dist < song.silenceRadius() * sneak || level.getRainLevel(1f) >= song.rainSilence();
        if (silenced) {
            s.singing = false;
            s.songPause = range(c, song.pauseMin(), song.pauseMax());
            return;
        }
        if (s.singing) {
            s.songTicks++;
            if (s.songTicks >= s.songLength) {
                s.singing = false;
                s.songPause = range(c, song.pauseMin(), song.pauseMax());
            }
            return;
        }
        if (s.songPause > 0) {
            s.songPause--;
            return;
        }
        if (c.rng.nextFloat() < c.activity) {
            s.singing = true;
            s.songTicks = 0;
            s.songRate = CricketSounds.songRate(c);
            s.songLength = range(c, song.singMin(), song.singMax());
            s.grooming = false;
        } else {
            s.songPause = range(c, song.pauseMin(), song.pauseMax());
        }
    }

    private static void startWalk(Creature c, HopperState s, SpeciesDef.Hopper h) {
        SpeciesDef.Pace pace = c.species.pace();
        s.phase = HopperState.Phase.WALKING;
        s.ticks = range(c, pace.burstMin(), pace.burstMax()) * WALK_BURSTS;
        s.grooming = false;
        s.singing = false;
        c.mode = Creature.Mode.PROWL;
        c.burstTicks = 0;
        c.pauseTicks = 0;
        resetProgress(c, s);
    }

    private static void walking(Creature c, HopperState s, SpeciesDef.Hopper h, Level level, Lattice lattice) {
        SpiderBrain.walk(c, 1f, 1f, 1f, 0f);
        if (c.rng.nextFloat() < c.hop.hopPerTick * (SPONTANEOUS_BASE + c.activity)) {
            startSpontaneousHop(c, s, h);
            return;
        }
        trackProgress(c, s, h, level, lattice);
        if (s.phase == HopperState.Phase.WALKING && --s.ticks <= 0) {
            enterPerched(c, s);
        }
    }

    private static void climbing(Creature c, HopperState s, SpeciesDef.Hopper h, Level level, GroundProbe probe,
                                 Lattice lattice) {
        SpeciesDef.Pace pace = c.species.pace();
        if (--s.wallTicks > 0) {
            SpiderBrain.walk(c, 1f, 1f, 1f, 0f);
        } else if (c.normal == Surfaces.DOWN) {
            // Cumplio su tiempo en el techo: se suelta y cae (en el techo no hay un abajo hacia el cual caminar).
            Climb.detach(c);
            startFall(c, s, level, probe);
            return;
        } else {
            // Se cumplio su tiempo en la pared: baja.
            c.goalHeading = -Angles.HALF_PI + (c.rng.nextFloat() - 0.5f) * DESCEND_SPREAD;
            c.goalSpeed = pace.prowlSpeed();
        }
        trackProgress(c, s, h, level, lattice);
    }

    /** Anti-atasco: con ganas de avanzar y sin avanzar, en el suelo trepa lo que le corta el paso o salta; en la pared gira. */
    private static void trackProgress(Creature c, HopperState s, SpeciesDef.Hopper h, Level level, Lattice lattice) {
        if (c.goalSpeed <= 0f) {
            return;
        }
        double dx = c.x - s.lastX;
        double dy = c.y - s.lastY;
        double dz = c.z - s.lastZ;
        s.lastX = c.x;
        s.lastY = c.y;
        s.lastZ = c.z;
        s.stuckProgress += (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (++s.stuckTicks < STUCK_WINDOW_TICKS) {
            return;
        }
        boolean stuck = s.stuckProgress < c.size * STUCK_PROGRESS;
        s.stuckTicks = 0;
        s.stuckProgress = 0f;
        if (!stuck) {
            return;
        }
        if (c.normal != Surfaces.UP) {
            c.goalHeading = c.heading + (c.rng.nextFloat() - 0.5f) * 2f * Angles.PI;
        } else if (Climb.tryStartFromFloor(c, level, lattice, 1f)) {
            startWall(c, s);
        } else {
            startSpontaneousHop(c, s, h);
        }
    }

    private static void resetProgress(Creature c, HopperState s) {
        s.stuckTicks = 0;
        s.stuckProgress = 0f;
        s.lastX = c.x;
        s.lastY = c.y;
        s.lastZ = c.z;
    }

    private static void startWall(Creature c, HopperState s) {
        s.phase = HopperState.Phase.CLIMBING;
        s.wallTicks = WALL_MIN_TICKS + c.rng.nextInt(WALL_EXTRA_TICKS);
        s.grooming = false;
        s.singing = false;
        c.burstTicks = 0;
        c.pauseTicks = 0;
        resetProgress(c, s);
    }

    /**
     * La deja caminando bajo el bloque techo (cara de abajo en ceilingY), ya con su tiempo de techo. Lo llama quien la crea, justo
     * despues de construirla (el constructor la dejo parada en el suelo de ese punto).
     */
    static void perchOnCeiling(Creature c, double ax, double ceilingY, double az) {
        HopperState s = c.hopState;
        c.x = ax;
        c.y = ceilingY;
        c.z = az;
        c.prevX = ax;
        c.prevY = ceilingY;
        c.prevZ = az;
        c.normal = Surfaces.DOWN;
        c.surfaceBlend = 1f;
        c.prevSurfaceBlend = 1f;
        c.climbLimitY = ceilingY + c.species.climb().maxHeight();
        c.heading = c.rng.nextFloat() * Angles.PI * 2f;
        c.goalHeading = c.heading;
        c.prevHeading = c.heading;
        s.phase = HopperState.Phase.CLIMBING;
        s.wallTicks = WALL_MIN_TICKS + c.rng.nextInt(WALL_EXTRA_TICKS);
        s.grooming = false;
        s.singing = false;
        c.mode = Creature.Mode.PROWL;
        resetProgress(c, s);
        SpiderBrain.updateFrame(c, true);
        HopperGait.snap(c);
    }

    private static void enterPerched(Creature c, HopperState s) {
        SpeciesDef.Pace pace = c.species.pace();
        float calm = 1f / Math.max(c.activity, MIN_ACTIVITY);
        s.phase = HopperState.Phase.PERCHED;
        s.ticks = Math.round(range(c, pace.stalkMin(), pace.stalkMax()) * calm);
        s.scanTicks = SCAN_MIN_TICKS + c.rng.nextInt(SCAN_EXTRA_TICKS);
        c.mode = Creature.Mode.STALK;
        c.goalSpeed = 0f;
        c.burstTicks = 0;
        c.pauseTicks = 0;
    }

    // ---------------------------------------------------------------- cuerpo en superficie

    private static void steer(Creature c) {
        float rate = c.speed > SpiderBrain.MOVING_EPSILON ? SpiderBrain.TURN_WALKING : SpiderBrain.TURN_IDLE;
        SpiderBrain.turnToward(c, rate);
        // Sobre una pared la marcha es mas lenta (factor de la especie).
        SpiderBrain.accelerate(c, c.normal == Surfaces.UP ? c.goalSpeed : c.goalSpeed * c.species.climb().speedFactor());
    }

    private static void moveBody(Creature c, HopperState s, Level level, GroundProbe probe, Lattice lattice) {
        if (c.normal != Surfaces.UP) {
            Climb.moveOnSurface(c, level, lattice);
            if (c.normal == Surfaces.UP) {
                // Llego a la cima (o se solto): vuelve a caminar en el suelo.
                s.phase = HopperState.Phase.WALKING;
                s.ticks = c.species.pace().burstMin() * WALK_BURSTS;
                c.mode = Creature.Mode.PROWL;
                resetProgress(c, s);
            }
            return;
        }
        if (c.speed > 0f) {
            if (tryStepHop(c, s, level, probe, lattice)) {
                return;
            }
            if (Climb.tryStartFromFloor(c, level, lattice)) {
                startWall(c, s);
                return;
            }
            if (!SpiderBrain.stepAlong(c, level, probe, c.heading)) {
                // Un borde de bloque se trepa siempre; si no se puede, gira.
                if (Climb.tryStartFromFloor(c, level, lattice, 1f)) {
                    startWall(c, s);
                    return;
                }
                SpiderBrain.blocked(c);
            }
        }
        settle(c, s, level, probe);
    }

    /**
     * Un escalon mas alto de lo que camina (hasta jump.step.max_rise) con aire libre encima: agacha y salta mas alto que de costumbre,
     * lo justo para pasar el borde. Mas alto que eso no hay superficie y sigue el trepado.
     */
    private static boolean tryStepHop(Creature c, HopperState s, Level level, GroundProbe probe, Lattice lattice) {
        SpeciesDef.Jump jump = c.species.hopper().jump();
        double reach = STEP_LOOKAHEAD * c.size;
        double aheadX = c.x + Mth.cos(c.heading) * reach;
        double aheadZ = c.z + Mth.sin(c.heading) * reach;
        double top = probe.surfaceY(level, aheadX, aheadZ, c.y + jump.stepRiseMax(), c.y + GroundProbe.STEP_UP);
        if (Double.isNaN(top) || top - c.y <= GroundProbe.STEP_UP) {
            return false;
        }
        float height = (float) (top - c.y) + Mth.lerp(c.rng.nextFloat(), jump.stepLiftMin(), jump.stepLiftMax());
        int fromRow = Mth.floor(c.y + GroundProbe.STEP_UP) + 1;
        int toRow = Mth.floor(c.y + height + c.size);
        int aheadCellX = Mth.floor(aheadX);
        int aheadCellZ = Mth.floor(aheadZ);
        for (int row = fromRow; row <= toRow; row++) {
            if (!lattice.isFree(level, Mth.floor(c.x), row, Mth.floor(c.z)) || !lattice.isFree(level, aheadCellX, row, aheadCellZ)) {
                return false;
            }
        }
        startCrouch(c, s, c.heading, Mth.lerp(c.rng.nextFloat(), jump.stepReachMin(), jump.stepReachMax()), height,
                range(c, jump.crouchMin(), jump.crouchMax()));
        s.stepHop = true;
        return true;
    }

    /** Ajusta la altura al suelo; si no hay apoyo o la bajada es de mas de un escalon, cae. */
    private static void settle(Creature c, HopperState s, Level level, GroundProbe probe) {
        if (c.speed == 0f && (c.age + c.serial) % SUPPORT_CHECK_INTERVAL != 0) {
            return;
        }
        double support = probe.surfaceY(level, c.x, c.z, c.y + GroundProbe.STEP_UP, c.y - SUPPORT_SEARCH_DEPTH);
        if (Double.isNaN(support) || c.y - support > STEP_DOWN) {
            startFall(c, s, level, probe);
            return;
        }
        if (support > c.y + HEIGHT_EPSILON) {
            c.y = Math.min(support, c.y + CLIMB_RATE);
        } else {
            c.y = support;
        }
    }

    // ---------------------------------------------------------------- salto

    private static void startSpontaneousHop(Creature c, HopperState s, SpeciesDef.Hopper h) {
        if (c.normal != Surfaces.UP) {
            return;
        }
        SpeciesDef.Jump jump = h.jump();
        float heading = c.heading + (c.rng.nextFloat() - 0.5f) * HOP_HEADING_SPREAD;
        startCrouch(c, s, heading, Mth.lerp(c.rng.nextFloat(), jump.reachMin(), jump.reachMax()),
                Mth.lerp(c.rng.nextFloat(), jump.heightMin(), jump.heightMax()),
                range(c, jump.crouchMin(), jump.crouchMax()));
    }

    /** Empieza la huida: en el suelo, la cadena de saltos; en una pared, soltarse. */
    private static void beginFlee(Creature c, HopperState s, SpeciesDef.Hopper h, PlayerSense player, Level level,
                                  GroundProbe probe) {
        s.fleeing = true;
        if (c.normal != Surfaces.UP) {
            Climb.detach(c);
            startFall(c, s, level, probe);
            return;
        }
        SpeciesDef.FleeChain chain = h.chain();
        s.chainLeft = range(c, chain.jumpsMin(), chain.jumpsMax());
        s.zigzagSign = c.rng.nextBoolean() ? 1f : -1f;
        startFleeJump(c, s, h, player);
    }

    /** Un salto de la cadena: lejos del jugador, desviado a un lado y luego al otro, con la agachada mas corta. */
    private static void startFleeJump(Creature c, HopperState s, SpeciesDef.Hopper h, PlayerSense player) {
        SpeciesDef.Jump jump = h.jump();
        s.chainLeft--;
        s.zigzagSign = -s.zigzagSign;
        float away = Surfaces.headingFor(Surfaces.UP, (float) (c.x - player.x), 0f, (float) (c.z - player.z));
        float strength = 0.5f + 0.5f * c.rng.nextFloat();
        startCrouch(c, s, away + s.zigzagSign * h.chain().zigzag(), Mth.lerp(strength, jump.reachMin(), jump.reachMax()),
                Mth.lerp(c.rng.nextFloat(), jump.heightMin(), jump.heightMax()), jump.crouchMin());
    }

    private static void startCrouch(Creature c, HopperState s, float heading, float reach, float height, int ticks) {
        s.phase = HopperState.Phase.CROUCH;
        s.stepHop = false;
        s.jumpReach = reach;
        s.jumpHeight = height;
        s.crouchTicks = ticks;
        s.crouchTotal = ticks;
        s.grooming = false;
        s.singing = false;
        c.goalHeading = heading;
        c.goalSpeed = 0f;
        c.speed = 0f;
        c.burstTicks = 0;
        c.pauseTicks = 0;
        c.mode = Creature.Mode.STALK;
    }

    private static void crouch(Creature c, HopperState s, SpeciesDef.Hopper h) {
        c.speed = 0f;
        SpiderBrain.turnToward(c, SpiderBrain.TURN_SNAP);
        s.crouchTicks--;
        s.crouch = Mth.clamp(1f - (float) s.crouchTicks / s.crouchTotal, 0f, 1f);
        if (s.crouchTicks <= 0) {
            launch(c, s, h);
        }
    }

    /** Despega: de la altura sale la velocidad vertical, del tiempo de vuelo la horizontal. */
    private static void launch(Creature c, HopperState s, SpeciesDef.Hopper h) {
        float gravity = h.jump().gravity();
        float vy0 = Mth.sqrt(2f * gravity * s.jumpHeight);
        float flight = 2f * vy0 / gravity;
        float horizontal = s.jumpReach / flight;
        s.vx = Mth.cos(c.heading) * horizontal;
        s.vz = Mth.sin(c.heading) * horizontal;
        s.vy = vy0;
        s.airTicks = 0;
        s.airTotal = flight;
        s.crouch = 0f;
        s.push = 1f;
        s.groundY = c.y;
        s.winged = h.glide() != null && c.hop.glider && s.jumpReach >= h.glide().minReach();
        s.phase = HopperState.Phase.AIR;
        CricketSounds.Set sounds = CricketSounds.set(h.sounds());
        CricketSounds.play(c, sounds.jump(), JUMP_VOLUME, 0.9f + c.rng.nextFloat() * 0.25f);
        if (s.winged && sounds.wings() != null) {
            CricketSounds.play(c, sounds.wings(), WINGS_VOLUME, 0.92f + c.rng.nextFloat() * 0.16f);
        }
    }

    /** Sin apoyo: cae desde donde esta, sin velocidad horizontal. */
    private static void startFall(Creature c, HopperState s, Level level, GroundProbe probe) {
        // El suelo de abajo, para la sombra; si no hay a la vista, queda tan lejos que la sombra no se dibuja.
        double below = probe.surfaceY(level, c.x, c.z, c.y + GroundProbe.STEP_UP, c.y - SUPPORT_SEARCH_DEPTH);
        s.groundY = Double.isNaN(below) ? c.y - SUPPORT_SEARCH_DEPTH * 2.0 : below;
        s.phase = HopperState.Phase.AIR;
        s.winged = false;
        s.stepHop = false;
        s.vx = 0f;
        s.vy = 0f;
        s.vz = 0f;
        s.airTicks = 0;
        s.airTotal = 0f;
        s.grooming = false;
        s.singing = false;
        c.speed = 0f;
        c.goalSpeed = 0f;
        c.mode = Creature.Mode.STALK;
    }

    private static void air(Creature c, HopperState s, SpeciesDef.Hopper h, Level level, PlayerSense player,
                            GroundProbe probe, Lattice lattice) {
        s.airTicks++;
        // Planeando: pasado el punto mas alto la gravedad pesa menos y la caida tiene un tope.
        boolean gliding = s.winged && s.vy <= 0f;
        s.vy -= gliding ? h.jump().gravity() * h.glide().gravityFactor() : h.jump().gravity();
        if (gliding && s.vy < -h.glide().sinkSpeed()) {
            s.vy = -h.glide().sinkSpeed();
        }
        double bodyY = c.y + c.size * BODY_CLEARANCE;
        double nextX = c.x + s.vx;
        if (s.vx != 0f && !lattice.isFree(level, Mth.floor(nextX), Mth.floor(bodyY), Mth.floor(c.z))) {
            if (!s.stepHop) {
                s.vx = 0f;
            }
            nextX = c.x;
        }
        double nextZ = c.z + s.vz;
        if (s.vz != 0f && !lattice.isFree(level, Mth.floor(nextX), Mth.floor(bodyY), Mth.floor(nextZ))) {
            if (!s.stepHop) {
                s.vz = 0f;
            }
            nextZ = c.z;
        }
        double nextY = c.y + s.vy;
        if (s.vy > 0f && !lattice.isFree(level, Mth.floor(nextX), Mth.floor(nextY + c.size), Mth.floor(nextZ))) {
            s.vy = 0f;
            nextY = c.y;
        }
        if (s.vy <= 0f) {
            double top = probe.surfaceY(level, nextX, nextZ, c.y + GroundProbe.STEP_UP, nextY);
            if (!Double.isNaN(top) && top >= nextY - LAND_EPSILON && top <= c.y + GroundProbe.STEP_UP) {
                c.x = nextX;
                c.y = top;
                c.z = nextZ;
                land(c, s, h, player);
                return;
            }
        }
        c.x = nextX;
        c.y = nextY;
        c.z = nextZ;
        if (s.airTicks > MAX_AIR_TICKS || c.y < level.getMinBuildHeight() || !probe.isLoaded(level, c.x, c.z)) {
            c.removed = true;
        }
    }

    private static void land(Creature c, HopperState s, SpeciesDef.Hopper h, PlayerSense player) {
        s.stepHop = false;
        s.winged = false;
        s.vx = 0f;
        s.vy = 0f;
        s.vz = 0f;
        s.airTicks = 0;
        c.speed = 0f;
        c.goalSpeed = 0f;
        c.fallSpeed = 0f;
        c.fallTicks = 0;
        c.landTicks = Creature.LAND_SQUASH_TICKS;
        CricketSounds.play(c, CricketSounds.set(h.sounds()).land(), LAND_VOLUME, 0.9f + c.rng.nextFloat() * 0.3f);
        HopperGait.snap(c);
        resetProgress(c, s);
        if (s.fleeing && s.chainLeft > 0) {
            startFleeJump(c, s, h, player);
            return;
        }
        enterPerched(c, s);
        if (s.fleeing) {
            s.fleeing = false;
            s.ticks = AFTER_FLEE_MIN_TICKS + c.rng.nextInt(AFTER_FLEE_EXTRA_TICKS);
        }
    }

    // ---------------------------------------------------------------- postura (solo dibujo)

    /** Mezclas suaves que lee el modelo: cada una con el valor del tick anterior para interpolar entre ticks. */
    private static void animate(Creature c, HopperState s) {
        s.prevAirTuck = s.airTuck;
        s.prevAlert = s.alert;
        s.prevWalk = s.walk;
        s.prevGroomBlend = s.groomBlend;
        s.prevSingBlend = s.singBlend;
        s.prevPitch = s.pitch;
        s.prevWingSpread = s.wingSpread;

        boolean airborne = s.phase == HopperState.Phase.AIR;
        s.airTuck += ((airborne ? 1f : 0f) - s.airTuck) * AIR_EASE;
        s.wingSpread += ((airborne && s.winged ? 1f : 0f) - s.wingSpread) * WING_EASE;
        boolean alert = s.freezeTicks > 0 || s.fleeing || s.phase == HopperState.Phase.CROUCH || airborne;
        s.alert += ((alert ? 1f : 0f) - s.alert) * ALERT_EASE;
        float walkTarget = Mth.clamp(c.speed / c.species.pace().prowlSpeed(), 0f, 1f);
        s.walk += (walkTarget - s.walk) * WALK_EASE;
        s.groomBlend += ((s.grooming ? 1f : 0f) - s.groomBlend) * GROOM_EASE;
        if (s.grooming) {
            s.groomClock++;
        } else if (s.groomBlend < 0.02f) {
            s.groomClock = 0;
        }
        s.singBlend += ((s.singing ? 1f : 0f) - s.singBlend) * SING_EASE;

        float pitchTarget = airborne ? Mth.clamp(s.vy * PITCH_PER_SPEED, -PITCH_MAX, PITCH_MAX)
                : s.phase == HopperState.Phase.CROUCH ? CROUCH_PITCH * s.crouch : 0f;
        s.pitch += (pitchTarget - s.pitch) * PITCH_EASE;
        s.exertion = airborne || s.fleeing ? 1f : s.exertion * EXERTION_DECAY;
    }

    private static void posture(Creature c, HopperState s) {
        boolean alert = s.freezeTicks > 0 || s.fleeing;
        float headTarget = alert ? HEAD_ALERT_PITCH : s.phase == HopperState.Phase.WALKING ? HEAD_WALK_PITCH : 0f;
        float abdomenTarget = s.phase == HopperState.Phase.CROUCH ? ABDOMEN_CROUCH_PITCH
                : alert ? ABDOMEN_ALERT_PITCH : ABDOMEN_REST_PITCH;
        // Respiracion: ruido de valor, mas amplio y mas rapido cuanto mas cansado.
        float amplitude = BREATH_PITCH + BREATH_EXERTION_PITCH * s.exertion;
        float rate = BREATH_RATE + BREATH_EXERTION_RATE * s.exertion;
        abdomenTarget += amplitude * Noise.smooth(c.noiseSeed + 401L, c.age * rate);
        SpiderBrain.posture(c, headTarget, abdomenTarget);
    }

    private static int range(Creature c, int min, int max) {
        return min + c.rng.nextInt(max - min + 1);
    }
}
