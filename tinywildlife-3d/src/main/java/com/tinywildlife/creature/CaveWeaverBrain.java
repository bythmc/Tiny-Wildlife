package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Comportamiento de la arana cueverina. Cuelga de un hilo del techo, queda quieta balanceandose, baja y sube por
 * el en rafagas lentas, y si algo se acerca se congela, se deja caer un trecho de golpe, se recoge y sube
 * enroscada hasta el techo, donde espera un buen rato antes de volver a bajar.
 *
 * Tambien puede aparecer caminando por el piso de la cueva: ahi la mueve el cerebro de la lobo (SpiderBrain) con
 * esta anatomia, mas lenta y timida. Pegada al techo, las patas van recogidas; no apoya los pies.
 */
public final class CaveWeaverBrain {
    // --- Reaccion al jugador ---
    private static final int FREEZE_MIN_TICKS = 25;
    private static final int FREEZE_EXTRA_TICKS = 35;
    /** Tras el frenazo del susto queda enroscada un momento antes de subir. */
    private static final int HOLD_MIN_TICKS = 12;
    private static final int HOLD_EXTRA_TICKS = 18;
    /** Un susto que alcanzaria a bajar menos que esto no vale la caida: sube directo. */
    private static final float MIN_STARTLE_DROP = 0.3f;
    /** Amplitud (radianes) del balanceo que le da el tiron del susto. */
    private static final float STARTLE_KICK = 0.05f;
    private static final float STARTLE_GAIN = 0.45f;
    private static final float REEL_GAIN = 0.25f;

    // --- Colgada y rappel ---
    private static final float REEL_AFTER_HANG = 0.12f;
    private static final float RAPPEL_AFTER_HANG = 0.55f;
    private static final float MIN_RAPPEL_STEP = 0.3f;
    private static final float RAPPEL_ARRIVED = 0.04f;
    /** Sobre el ultimo tramo la velocidad se limita a esta fraccion de lo que falta: llega frenando. */
    private static final float RAPPEL_SLOWDOWN = 0.1f;
    private static final float RAPPEL_MIN_SPEED = 0.003f;
    private static final float BURST_SPEED_MIN = 0.75f;
    private static final float BURST_SPEED_MAX = 1.25f;
    /** Un tironcito casi imperceptible de vez en cuando (una de cada 90 ticks) para que no cuelgue como un peso muerto. */
    private static final int FIDGET_ODDS = 90;
    private static final float FIDGET_KICK = 0.012f;
    private static final float REEL_ARRIVED = 0.08f;
    /** Al subir, la velocidad se limita a esta fraccion del hilo que queda: llega al techo frenando. */
    private static final float REEL_SLOWDOWN = 0.3f;
    private static final float REEL_MIN_SPEED = 0.02f;
    /** Si el piso sube y el hilo quedo mas largo que el permitido por mas de esto, recoge. */
    private static final float LIMIT_SLACK = 0.1f;
    private static final int CHECK_INTERVAL = 10;

    // --- Techo ---
    /** Con el jugador cerca se queda en el techo al menos esto antes de volver a bajar. */
    private static final int PERCH_HOLD_TICKS = 100;
    private static final float PERCH_NEAR_MARGIN = 1.3f;

    // --- Cuerpo colgado ---
    private static final float TILT_MIN = 0.15f;
    private static final float TILT_MAX = 0.55f;
    private static final float TILT_NOISE = 0.08f;
    private static final float TILT_NOISE_RATE = 0.02f;
    private static final float TILT_FLOOR = 0.05f;
    private static final float TILT_CEILING = 0.8f;
    /** El hilo se retuerce: la arana gira de a poco hacia un lado y hacia el otro, sin dar la vuelta. */
    private static final float SPIN_RANGE = 0.9f;
    private static final float SPIN_RATE = 0.008f;
    private static final float POSTURE_EASE = 0.2f;
    private static final float CURL_EASE = 0.12f;
    private static final float BLEND_EASE = 0.15f;
    /** Cada individuo cuelga con las patas un poco mas sueltas o mas recogidas que otro. */
    private static final float REST_CURL_MIN = 0f;
    private static final float REST_CURL_MAX = 0.3f;
    private static final float HANG_HEAD_PITCH = -0.12f;
    private static final float CURL_HEAD_PITCH = 0.2f;
    private static final float HANG_ABDOMEN_PITCH = 0.08f;
    private static final float HANG_POSTURE_NOISE = 0.05f;
    private static final float HANG_YAW_NOISE = 0.15f;
    private static final float POSTURE_NOISE_RATE = 0.025f;

    private static final int MAX_FALL_TICKS = 80;
    /** Aterriza cuando el extremo del hilo queda a esta distancia de una superficie. */
    private static final double LANDING_REACH = 0.5;

    // --- Caida libre ---
    /** Cabeceo maximo del vuelco (radianes) y su ritmo; el giro sobre el eje, en radianes por tick. */
    private static final float TUMBLE_PITCH = 0.7f;
    private static final float TUMBLE_PITCH_RATE = 0.28f;
    private static final float TUMBLE_ROLL_RATE = 0.22f;
    private static final int LAND_STUN_MIN_TICKS = 20;
    private static final int LAND_STUN_EXTRA_TICKS = 16;

    private static final float[] thread = new float[3];
    private static final float[] landForward = new float[3];
    private static final float[] landUp = new float[3];
    private static final float[] pole = new float[3];
    private static final float[] side = new float[3];
    private static final double[] pos = new double[3];
    private static final float[] fwd = new float[3];

    private CaveWeaverBrain() {
    }

    static void start(Creature c) {
        c.mode = Creature.Mode.PERCH;
        c.normal = Surfaces.DOWN;
        c.hangTilt = Mth.lerp(c.rng.nextFloat(), TILT_MIN, TILT_MAX);
        c.restCurl = Mth.lerp(c.rng.nextFloat(), REST_CURL_MIN, REST_CURL_MAX);
        c.floorClearance = Mth.lerp(c.rng.nextFloat(), c.species.hang().clearanceMin(), c.species.hang().clearanceMax());
        c.surfaceBlend = 0f;
        c.prevSurfaceBlend = 0f;
        SpiderBrain.updateFrame(c, true);
    }

    /** La deja caminando sobre el piso, con la marcha y el cerebro de la lobo. */
    public static void standOn(Creature c) {
        c.normal = Surfaces.UP;
        c.surfaceBlend = 1f;
        c.prevSurfaceBlend = 1f;
        c.gait.reset(c);
        SpiderBrain.start(c);
        SpiderBrain.updateFrame(c, true);
    }

    /** La deja quieta bajo el bloque techo (cara de abajo en ceilingY), con ganas de bajar mas adelante. */
    public static void perchAt(Creature c, double ax, double ceilingY, double az, float clearance) {
        c.x = ax;
        c.y = ceilingY;
        c.z = az;
        c.prevX = ax;
        c.prevY = ceilingY;
        c.prevZ = az;
        c.floorClearance = clearance;
        c.silk = null;
        c.normal = Surfaces.DOWN;
        c.mode = Creature.Mode.PERCH;
        c.modeTicks = range(c, c.species.hang().perchMin(), c.species.hang().perchMax());
        c.surfaceBlend = 0f;
        c.prevSurfaceBlend = 0f;
        c.curl = 1f;
        c.prevCurl = 1f;
        SpiderBrain.updateFrame(c, true);
    }

    /**
     * Deja a la entidad colgando del techo (ax, ceilingY, az) con el largo dado y ya en reposo. ceilingY es la
     * cara de abajo del bloque techo. Lo llama quien la crea, justo despues de construirla.
     */
    public static void hangFrom(Creature c, double ax, double ceilingY, double az,
                                float length, float limit, float clearance) {
        SpeciesDef.Hang hang = c.species.hang();
        c.floorClearance = clearance;
        c.lengthLimit = limit;
        c.silk = new SilkLine(ax, ceilingY, az, length, hang.maxDrop(), c.rng);
        c.silk.place(c);
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.normal = Surfaces.DOWN;
        c.surfaceBlend = 0f;
        c.prevSurfaceBlend = 0f;
        c.goalHeading = c.heading;
        enterHang(c);
        hangFrame(c, true);
    }

    public static void tick(Creature c, Level level, PlayerSense player, float activity,
                            GroundProbe probe, Lattice lattice) {
        boolean onSurface = c.silk == null && c.mode != Creature.Mode.FALL;
        if (onSurface && c.normal != Surfaces.DOWN) {
            // Piso o pared: camina y trepa con el cerebro de la lobo.
            if (c.landTicks > 0) {
                c.landTicks--;
            }
            SpiderBrain.tick(c, level, player, activity, probe, lattice);
            c.surfaceBlend = 1f;
            c.prevSurfaceBlend = 1f;
            return;
        }
        if (onSurface && c.mode != Creature.Mode.PERCH) {
            // Llego al techo trepando: se posa y mas adelante baja a colgar.
            c.mode = Creature.Mode.PERCH;
            c.modeTicks = range(c, c.species.hang().perchMin(), c.species.hang().perchMax());
            c.speed = 0f;
            c.startled = false;
        }
        c.age++;
        c.prevX = c.x;
        c.prevY = c.y;
        c.prevZ = c.z;
        c.prevHeading = c.heading;
        c.prevOffsetX = c.offsetX;
        c.prevOffsetY = c.offsetY;
        c.prevOffsetZ = c.offsetZ;
        c.prevSurfaceBlend = c.surfaceBlend;
        c.prevCurl = c.curl;

        double dx = player.x - c.x;
        double dy = player.y - c.y;
        double dz = player.z - c.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (c.mode == Creature.Mode.FALL) {
            fall(c, level, probe);
        } else if (c.silk != null) {
            hangTick(c, level, dist, player, lattice);
        } else {
            perchTick(c, level, dist, player, lattice);
        }

        // Sin marcha: las patas pasan de los pies apoyados a la postura de colgada o de posada.
        c.surfaceBlend += (0f - c.surfaceBlend) * BLEND_EASE;
        c.curl += (curlGoal(c) - c.curl) * CURL_EASE;
    }

    // ---------------------------------------------------------------- colgada

    private static void hangTick(Creature c, Level level, float dist, PlayerSense player, Lattice lattice) {
        reactToPlayer(c, dist, player);
        switch (c.mode) {
            case HANG -> hang(c);
            case RAPPEL -> rappel(c);
            case DROP -> drop(c);
            case REEL -> reel(c);
            case FREEZE -> freeze(c, dist, player);
            default -> enterHang(c);
        }
        if (c.silk == null) {
            // Llego al techo en este tick: el marco sigue su transicion a la superficie.
            SpiderBrain.updateFrame(c, false);
            return;
        }
        c.silk.tick(c, level, lattice);
        if ((c.age + c.serial) % CHECK_INTERVAL == 0 && !checkSupport(c, level, lattice)) {
            return;
        }
        c.heading = Angles.wrap(c.goalHeading + SPIN_RANGE * Noise.smooth(c.noiseSeed + 53L, c.age * SPIN_RATE));
        hangPosture(c);
        hangFrame(c, false);
    }

    private static void reactToPlayer(Creature c, float dist, PlayerSense player) {
        if (c.startled) {
            return;
        }
        float crouch = player.crouching ? SpiderBrain.CROUCH_FACTOR : 1f;
        if (dist < c.species.pace().panicRadius() * crouch) {
            startle(c);
            return;
        }
        if (c.mode != Creature.Mode.FREEZE && dist < SpiderBrain.alertRadius(c, player) * crouch) {
            enterFreeze(c);
        }
    }

    private static void hang(Creature c) {
        c.silk.goalSpeed = 0f;
        if (c.rng.nextInt(FIDGET_ODDS) == 0) {
            c.silk.kick(FIDGET_KICK, c.rng);
        }
        if (--c.modeTicks > 0) {
            return;
        }
        float roll = c.rng.nextFloat();
        if (roll < REEL_AFTER_HANG) {
            enterReel(c);
        } else if (roll >= REEL_AFTER_HANG + RAPPEL_AFTER_HANG || !startRappel(c, pickTarget(c))) {
            enterHang(c);
        }
    }

    /** Un largo nuevo dentro de lo que permite el piso, o NaN si no hay margen para moverse. */
    private static float pickTarget(Creature c) {
        SpeciesDef.Hang hang = c.species.hang();
        float low = hang.minDrop();
        float high = Math.min(c.lengthLimit, hang.maxDrop());
        if (high - low < MIN_RAPPEL_STEP) {
            return Float.NaN;
        }
        float current = c.silk.length;
        float target = low + (high - low) * c.rng.nextFloat();
        if (Math.abs(target - current) < MIN_RAPPEL_STEP) {
            // El sorteo cayo casi donde ya esta: va al extremo mas lejano del rango.
            target = current - low > high - current ? low : high;
        }
        return Math.abs(target - current) < MIN_RAPPEL_STEP ? Float.NaN : target;
    }

    private static boolean startRappel(Creature c, float target) {
        if (Float.isNaN(target)) {
            return false;
        }
        c.rappelTarget = target;
        c.mode = Creature.Mode.RAPPEL;
        c.burstTicks = 0;
        c.pauseTicks = 0;
        c.silk.gain = SilkLine.NORMAL_GAIN;
        return true;
    }

    /** Rafagas de largo con pausas colgada quieta, como las del merodeo de la lobo pero sobre el hilo. */
    private static void rappel(Creature c) {
        SilkLine silk = c.silk;
        SpeciesDef.Pace pace = c.species.pace();
        float remaining = c.rappelTarget - silk.length;
        if (Math.abs(remaining) < RAPPEL_ARRIVED) {
            enterHang(c);
            return;
        }
        if (c.burstTicks > 0) {
            c.burstTicks--;
            float cap = Math.max(RAPPEL_MIN_SPEED, Math.abs(remaining) * RAPPEL_SLOWDOWN);
            silk.goalSpeed = Math.signum(remaining) * Math.min(c.burstSpeed, cap);
            if (c.burstTicks == 0) {
                c.pauseTicks = range(c, pace.pauseMin(), pace.pauseMax());
            }
        } else if (c.pauseTicks > 0) {
            c.pauseTicks--;
            silk.goalSpeed = 0f;
        } else {
            c.burstTicks = range(c, pace.burstMin(), pace.burstMax());
            float variation = BURST_SPEED_MIN + (BURST_SPEED_MAX - BURST_SPEED_MIN) * c.rng.nextFloat();
            c.burstSpeed = c.species.hang().rappelSpeed() * variation;
        }
    }

    private static void drop(Creature c) {
        c.silk.goalSpeed = c.species.hang().startleSpeed();
        if (c.silk.length >= c.startleTarget) {
            c.silk.brake();
            enterHold(c);
        }
    }

    private static void reel(Creature c) {
        SilkLine silk = c.silk;
        silk.gain = REEL_GAIN;
        float speed = Math.min(c.species.hang().reelSpeed(), Math.max(REEL_MIN_SPEED, silk.length * REEL_SLOWDOWN));
        silk.goalSpeed = -speed;
        if (silk.length <= REEL_ARRIVED) {
            arrive(c);
        }
    }

    private static void freeze(Creature c, float dist, PlayerSense player) {
        c.silk.goalSpeed = 0f;
        if (--c.modeTicks > 0) {
            return;
        }
        if (c.startled) {
            enterReel(c);
            return;
        }
        float crouch = player.crouching ? SpiderBrain.CROUCH_FACTOR : 1f;
        if (dist < SpiderBrain.alertRadius(c, player) * crouch) {
            startle(c);
        } else {
            enterHang(c);
        }
    }

    /** Se deja caer un trecho de golpe; el hilo frena en seco y rebota. Sin lugar para caer, sube directo. */
    private static void startle(Creature c) {
        SpeciesDef.Hang hang = c.species.hang();
        SilkLine silk = c.silk;
        float drop = hang.startleMin() + (hang.startleMax() - hang.startleMin()) * c.rng.nextFloat();
        float target = Math.min(silk.length + drop, c.lengthLimit);
        silk.kick(STARTLE_KICK, c.rng);
        c.startled = true;
        if (target - silk.length < MIN_STARTLE_DROP) {
            enterReel(c);
            return;
        }
        c.startleTarget = target;
        c.mode = Creature.Mode.DROP;
        silk.gain = STARTLE_GAIN;
    }

    private static void enterHang(Creature c) {
        c.mode = Creature.Mode.HANG;
        SpeciesDef.Pace pace = c.species.pace();
        c.modeTicks = range(c, pace.stalkMin(), pace.stalkMax());
        if (c.silk != null) {
            c.silk.goalSpeed = 0f;
            c.silk.gain = SilkLine.NORMAL_GAIN;
        }
    }

    private static void enterFreeze(Creature c) {
        c.mode = Creature.Mode.FREEZE;
        c.modeTicks = FREEZE_MIN_TICKS + c.rng.nextInt(FREEZE_EXTRA_TICKS);
        c.silk.goalSpeed = 0f;
        c.silk.gain = SilkLine.NORMAL_GAIN;
    }

    private static void enterHold(Creature c) {
        c.mode = Creature.Mode.FREEZE;
        c.modeTicks = HOLD_MIN_TICKS + c.rng.nextInt(HOLD_EXTRA_TICKS);
        c.silk.gain = SilkLine.NORMAL_GAIN;
    }

    private static void enterReel(Creature c) {
        c.mode = Creature.Mode.REEL;
        c.silk.gain = REEL_GAIN;
    }

    /** El hilo termino de recogerse: la arana queda pegada al techo, con los pies apoyados. */
    private static void arrive(Creature c) {
        SilkLine silk = c.silk;
        pos[0] = silk.anchorX;
        pos[1] = silk.anchorY;
        pos[2] = silk.anchorZ;
        fwd[0] = Mth.cos(c.heading);
        fwd[1] = 0f;
        fwd[2] = Mth.sin(c.heading);
        c.silk = null;
        Climb.reorient(c, Surfaces.DOWN, pos, fwd);
        c.speed = 0f;
        c.startled = false;
        c.mode = Creature.Mode.PERCH;
        SpeciesDef.Hang hang = c.species.hang();
        c.modeTicks = range(c, hang.perchMin(), hang.perchMax());
    }

    /**
     * Cada tanto comprueba que el techo siga ahi y que el piso no haya subido. Devuelve false si se solto y
     * empezo a caer.
     */
    private static boolean checkSupport(Creature c, Level level, Lattice lattice) {
        SilkLine silk = c.silk;
        SpeciesDef.Hang hang = c.species.hang();
        int ax = Mth.floor(silk.anchorX);
        int az = Mth.floor(silk.anchorZ);
        int ceilingY = (int) Math.round(silk.anchorY);
        if (!lattice.isClimbable(level, c.species.climb(), ax, ceilingY, az)
                || !lattice.isFree(level, ax, ceilingY - 1, az)) {
            startFall(c);
            return false;
        }
        c.lengthLimit = CaveProbe.maxDrop(level, lattice, hang, ax, ceilingY, az, c.floorClearance);
        boolean fleeing = c.mode == Creature.Mode.REEL || c.mode == Creature.Mode.DROP;
        if (fleeing) {
            return true;
        }
        if (c.lengthLimit < hang.minDrop()) {
            // Taparon el piso o subieron el suelo: no queda lugar para colgar.
            enterReel(c);
        } else if (silk.length > c.lengthLimit + LIMIT_SLACK
                && !(c.mode == Creature.Mode.RAPPEL && c.rappelTarget <= c.lengthLimit + LIMIT_SLACK)) {
            startRappel(c, c.lengthLimit);
        }
        return true;
    }

    // ---------------------------------------------------------------- techo

    private static void perchTick(Creature c, Level level, float dist, PlayerSense player, Lattice lattice) {
        if ((c.age + c.serial) % CHECK_INTERVAL == 0) {
            int cx = Mth.floor(c.x);
            int cz = Mth.floor(c.z);
            int cy = (int) Math.round(c.y);
            if (!lattice.isClimbable(level, c.species.climb(), cx, cy, cz)) {
                startFall(c);
                return;
            }
        }
        float crouch = player.crouching ? SpiderBrain.CROUCH_FACTOR : 1f;
        boolean near = dist < SpiderBrain.alertRadius(c, player) * crouch * PERCH_NEAR_MARGIN;
        if (near) {
            c.modeTicks = Math.max(c.modeTicks, PERCH_HOLD_TICKS);
        } else if (--c.modeTicks <= 0) {
            lower(c, level, lattice);
        }
        SpiderBrain.updateFrame(c, false);
    }

    /** Tiende un hilo desde donde esta y empieza a bajar, si el piso deja lugar. Si no, espera otro rato. */
    private static void lower(Creature c, Level level, Lattice lattice) {
        SpeciesDef.Hang hang = c.species.hang();
        int ax = Mth.floor(c.x);
        int az = Mth.floor(c.z);
        int ceilingY = (int) Math.round(c.y);
        float limit = CaveProbe.maxDrop(level, lattice, hang, ax, ceilingY, az, c.floorClearance);
        if (limit < hang.minDrop()) {
            c.modeTicks = range(c, hang.perchMin(), hang.perchMax());
            return;
        }
        c.lengthLimit = limit;
        c.silk = new SilkLine(c.x, c.y, c.z, 0f, hang.maxDrop(), c.rng);
        c.silk.place(c);
        c.transitionTicks = Climb.TRANSITION_TICKS;
        c.goalHeading = c.heading;
        c.startled = false;
        if (!startRappel(c, pickTarget(c))) {
            enterHang(c);
        }
    }

    // ---------------------------------------------------------------- caida libre

    /** Sin techo: cae con las patas abiertas y desaparece al tocar una superficie. */
    private static void startFall(Creature c) {
        c.silk = null;
        c.mode = Creature.Mode.FALL;
        c.normal = Surfaces.UP;
        c.fallSpeed = 0f;
        c.fallTicks = 0;
        c.transitionTicks = Climb.TRANSITION_TICKS;
    }

    private static void fall(Creature c, Level level, GroundProbe probe) {
        c.fallSpeed += SpiderBrain.GRAVITY;
        c.y -= c.fallSpeed;
        c.fallTicks++;
        double support = probe.surfaceY(level, c.x, c.z, c.y + c.fallSpeed + LANDING_REACH, c.y - LANDING_REACH);
        // Una superficie por encima de donde estaba hace un instante es un techo, no el piso.
        boolean landed = !Double.isNaN(support) && support <= c.y + c.fallSpeed;
        if (landed) {
            land(c, support);
            return;
        }
        if (c.fallTicks > MAX_FALL_TICKS || c.y < level.getMinBuildHeight()) {
            c.removed = true;
            return;
        }
        tumbleFrame(c);
    }

    /**
     * Marco del cuerpo mientras cae: cabeza hacia abajo, cabeceando de un lado a otro y rodando sobre su eje.
     * El cabeceo y el giro tienen fase propia de cada individuo, asi dos que caen juntas no giran igual.
     */
    private static void tumbleFrame(Creature c) {
        float t = c.fallTicks;
        float phase = (c.noiseSeed & 63L) * 0.1f;
        float pitch = TUMBLE_PITCH * Mth.sin(t * TUMBLE_PITCH_RATE + phase);
        float roll = t * TUMBLE_ROLL_RATE + phase;
        float hx = Mth.cos(c.heading);
        float hz = Mth.sin(c.heading);
        float sinPitch = Mth.sin(pitch);
        float cosPitch = Mth.cos(pitch);
        c.forward[0] = sinPitch * hx;
        c.forward[1] = -cosPitch;
        c.forward[2] = sinPitch * hz;
        // Un arriba de referencia perpendicular al cuerpo, girado alrededor de el.
        float rx = cosPitch * hx;
        float ry = sinPitch;
        float rz = cosPitch * hz;
        float cx = c.forward[1] * rz - c.forward[2] * ry;
        float cy = c.forward[2] * rx - c.forward[0] * rz;
        float cz = c.forward[0] * ry - c.forward[1] * rx;
        float cosRoll = Mth.cos(roll);
        float sinRoll = Mth.sin(roll);
        SpiderBrain.easeFrame(c, rx * cosRoll + cx * sinRoll, ry * cosRoll + cy * sinRoll,
                rz * cosRoll + cz * sinRoll, false);
    }

    /**
     * Toca el piso: se agacha un instante, queda quieta aturdida y despues sigue caminando como cualquier otra del
     * piso. El cuerpo vuelve de la postura de caida a la de pie con el mismo suavizado de las esquinas.
     */
    private static void land(Creature c, double support) {
        System.arraycopy(c.visualForward, 0, landForward, 0, 3);
        System.arraycopy(c.visualUp, 0, landUp, 0, 3);
        Anatomy anatomy = c.species.anatomy();
        c.y = support;
        c.prevY = support;
        standOn(c);
        System.arraycopy(landForward, 0, c.visualForward, 0, 3);
        System.arraycopy(landForward, 0, c.prevVisualForward, 0, 3);
        System.arraycopy(landUp, 0, c.visualUp, 0, 3);
        System.arraycopy(landUp, 0, c.prevVisualUp, 0, 3);
        c.transitionTicks = Climb.TRANSITION_TICKS;
        // El centro del cuerpo caido esta mas abajo que el de pie: el desplazamiento se va deshaciendo solo.
        c.offsetY = -(anatomy.dangle().tailAhead() + anatomy.stanceHeight()) * c.size;
        c.prevOffsetY = c.offsetY;
        c.mode = Creature.Mode.FREEZE;
        c.modeTicks = LAND_STUN_MIN_TICKS + c.rng.nextInt(LAND_STUN_EXTRA_TICKS);
        c.landTicks = Creature.LAND_SQUASH_TICKS;
        c.speed = 0f;
    }

    // ---------------------------------------------------------------- cuerpo

    /**
     * Marco del cuerpo colgado. El hilo sale de la cola del abdomen, asi que el cuerpo cuelga cabeza abajo a lo
     * largo del hilo, apartado un angulo propio de cada individuo. El dorso mira hacia el rumbo.
     */
    private static void hangFrame(Creature c, boolean snap) {
        c.silk.direction(thread);
        float hx = Mth.cos(c.heading);
        float hz = Mth.sin(c.heading);
        float along = hx * thread[0] + hz * thread[2];
        pole[0] = hx - thread[0] * along;
        pole[1] = -thread[1] * along;
        pole[2] = hz - thread[2] * along;
        SpiderBrain.normalize(pole);

        float tilt = Mth.clamp(c.hangTilt + TILT_NOISE * Noise.smooth(c.noiseSeed + 41L, c.age * TILT_NOISE_RATE),
                TILT_FLOOR, TILT_CEILING);
        float cosTilt = Mth.cos(tilt);
        float sinTilt = Mth.sin(tilt);
        for (int i = 0; i < 3; i++) {
            c.forward[i] = cosTilt * thread[i] + sinTilt * pole[i];
            side[i] = cosTilt * pole[i] - sinTilt * thread[i];
        }
        SpiderBrain.easeFrame(c, side[0], side[1], side[2], snap);
    }

    private static void hangPosture(Creature c) {
        c.prevHeadYaw = c.headYaw;
        c.prevHeadPitch = c.headPitch;
        c.prevAbdomenYaw = c.abdomenYaw;
        c.prevAbdomenPitch = c.abdomenPitch;
        float time = c.age * POSTURE_NOISE_RATE;
        float headYawTarget = HANG_YAW_NOISE * Noise.smooth(c.noiseSeed + 61L, time);
        float headPitchTarget = HANG_HEAD_PITCH + HANG_POSTURE_NOISE * Noise.smooth(c.noiseSeed + 67L, time)
                - CURL_HEAD_PITCH * c.curl;
        float abdomenYawTarget = HANG_YAW_NOISE * Noise.smooth(c.noiseSeed + 71L, time);
        float abdomenPitchTarget = HANG_ABDOMEN_PITCH + HANG_POSTURE_NOISE * Noise.smooth(c.noiseSeed + 73L, time);
        c.headYaw += (headYawTarget - c.headYaw) * POSTURE_EASE;
        c.headPitch += (headPitchTarget - c.headPitch) * POSTURE_EASE;
        c.abdomenYaw += (abdomenYawTarget - c.abdomenYaw) * POSTURE_EASE;
        c.abdomenPitch += (abdomenPitchTarget - c.abdomenPitch) * POSTURE_EASE;
    }

    private static float curlGoal(Creature c) {
        return switch (c.mode) {
            case FREEZE, DROP, REEL, PERCH -> 1f;
            default -> 0f;
        };
    }

    private static int range(Creature c, int min, int max) {
        return min + c.rng.nextInt(max - min + 1);
    }
}
