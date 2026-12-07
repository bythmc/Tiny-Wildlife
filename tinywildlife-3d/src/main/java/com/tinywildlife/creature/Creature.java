package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Un individuo. Solo estado: las decisiones viven en SpiderBrain y el dibujo en render. */
public final class Creature {
    public enum Mode {
        STALK, PROWL, DASH, RELOCATE, FREEZE, FLEE,
        // Los que usa la que cuelga de un hilo: quieta, cambiando el largo, caida de susto, subida, quieta en el techo, caida libre.
        HANG, RAPPEL, DROP, REEL, PERCH, FALL,
        // La arenera: enterrada, saliendo, embistiendo, comiendo, merodeando y enterrandose (ademas de RELOCATE y FLEE).
        BURIED, EMERGE, STRIKE, FEED, ROAM, BURY
    }

    /** Con +-12 % de brillo y +-7 % por canal se distinguen dos vecinas de la misma variedad. */
    private static final float TINT_BRIGHTNESS_JITTER = 0.12f;
    private static final float TINT_CHANNEL_JITTER = 0.07f;

    public final SpeciesDef species;
    public final VarietyDef variety;
    public final float size;
    public final float red;
    public final float green;
    public final float blue;
    /** Mosca: tinte por zona (cabeza, torax, abdomen, patas; 3 floats cada una) y color del tornasol. null si la variedad no los define. */
    public final float[] zoneTint;
    public final float[] sheenTint;
    public final float sheenStrength;
    public final long noiseSeed;
    public final int serial;
    /** Solo la emboscadora: si nace enterrada (sorteado al aparecer) y cuanto aguanta enterrada (multiplica el tiempo). */
    public final boolean startsBuried;
    public final float patience;
    public final Gait gait = new Gait();
    /** Nerviosismo y estado de vuelo de este individuo; solo las voladoras (null en el resto). */
    public final FlyTraits fly;
    public final FlyState flight;
    /** Nerviosismo y canto de este individuo; solo las saltadoras (null en el resto). */
    public final HopperTraits hop;
    /** Fase, pies, salto y canto del grillo; solo las saltadoras (null en el resto). */
    public final HopperState hopState;
    /** Vuelo, alas, calor y cortejo de la mariposa; solo esa especie (null en el resto). */
    public final ButterflyState butterfly;
    /** Luz, orbita, destello y pose de la polilla; solo esa especie (null en el resto). Vuela con butterfly. */
    public final MothState moth;
    /** Carga, polen, constancia y estados del abejorro; solo esa especie (null en el resto). Vuela con butterfly. */
    public final BumblebeeState bumblebee;
    /** Territorio, caza, puesta, eslabones del abdomen y estados de la libelula; solo esa especie (null en el resto). */
    public final DragonflyState dragonfly;
    /** Percha, exhibicion, puesta posada y alas plegadas de la damisela; solo esa especie (null en el resto). */
    public final DamselflyState damselfly;
    /** Destello, vuelo, dialogo y sincronia de la luciernaga; solo esa especie (null en el resto). */
    public final FireflyState firefly;

    public double x;
    public double y;
    public double z;
    public double prevX;
    public double prevY;
    public double prevZ;
    public float heading;
    public float prevHeading;
    public float speed;
    public int age;
    public int light = LightTexture.FULL_BRIGHT;
    public boolean removed;

    // Superficie sobre la que esta: normal discreta (Surfaces.UP en el suelo) y punto de contacto en x, y, z.
    public int normal = Surfaces.UP;
    /** Adelante en el plano de la normal (lo que mueve la entidad). */
    public final float[] forward = new float[3];
    // Marco que se dibuja: persigue al logico durante una esquina para que el giro se vea fluido.
    public final float[] visualForward = new float[3];
    public final float[] prevVisualForward = new float[3];
    public final float[] visualUp = new float[3];
    public final float[] prevVisualUp = new float[3];
    public double offsetX;
    public double offsetY;
    public double offsetZ;
    public double prevOffsetX;
    public double prevOffsetY;
    public double prevOffsetZ;
    public double climbLimitY;

    /** El hilo del que cuelga, o null si esta sobre una superficie. */
    public SilkLine silk;
    /** 1 con los pies apoyados en una superficie, 0 colgada: mezcla entre la marcha y la postura de colgada. */
    public float surfaceBlend = 1f;
    public float prevSurfaceBlend = 1f;
    /** 0 patas sueltas, 1 patas recogidas contra el cuerpo (alerta). */
    public float curl;
    public float prevCurl;
    /** Cuanto se aparta el cuerpo de la direccion del hilo; cada individuo cuelga con el suyo. */
    public float hangTilt;
    /** Recogimiento de las patas aun en reposo, por individuo. */
    public float restCurl;
    /** Duracion del agachon de un aterrizaje, en ticks. */
    public static final int LAND_SQUASH_TICKS = 8;
    /** Ticks que le quedan al agachon; el modelo baja el cuerpo mientras dura. */
    public int landTicks;

    // Postura del cuerpo articulado: solo se usa para dibujar. Se suaviza cada tick y se interpola al dibujar.
    public float headYaw;
    public float prevHeadYaw;
    public float headPitch;
    public float prevHeadPitch;
    public float abdomenYaw;
    public float prevAbdomenYaw;
    public float abdomenPitch;
    public float prevAbdomenPitch;

    final RandomSource rng;
    Mode mode = Mode.STALK;
    int modeTicks;
    int scanTicks;
    int burstTicks;
    int pauseTicks;
    int unfedStalks;
    int fallTicks;
    int detourTicks;
    int fleeTicks;
    int transitionTicks;
    int climbCooldown;
    float goalHeading;
    float goalSpeed;
    float burstSpeed;
    float fallSpeed;
    float detour;
    float activity = 1f;
    // Solo la arenera: rumbo del movimiento respecto de adonde mira (lo que hace andar de costado) y su madriguera.
    /** Cuanto esta enterrada, de 0 a 1, y el valor del tick anterior (para interpolar al dibujar). */
    public float buried;
    public float prevBuried;
    /** Desde cuanto sale (si la interrumpen a medio enterrar) y la duracion del estado actual. */
    float emergeFrom;
    int modeDuration;
    /** Curva del entierro por tramos: (tiempo, profundidad) de dos puntos intermedios. */
    float digT1;
    float digD1;
    float digT2;
    float digD2;
    float courseOffset;
    float goalCourse;
    boolean emergeToFlee;
    /** El bloque de arena donde se enterro y donde esta; si cambia o desaparece, se asusta. */
    BlockState burrowState;
    int burrowX;
    int burrowY;
    int burrowZ;
    // Solo la que cuelga.
    float floorClearance;
    /** Largo maximo del hilo segun el piso de ahora (el de SilkLine es solo el tope duro). */
    float lengthLimit;
    float rappelTarget;
    float startleTarget;
    boolean startled;

    public Creature(SpeciesDef species, VarietyDef variety, int serial, long seed, double x, double y, double z) {
        this.species = species;
        this.variety = variety;
        this.serial = serial;
        this.rng = RandomSource.create(seed);
        this.noiseSeed = rng.nextLong();
        this.size = species.bodyLength() * Mth.lerp(rng.nextFloat(), variety.sizeMin(), variety.sizeMax());

        float brightness = 1f + (rng.nextFloat() - 0.5f) * 2f * TINT_BRIGHTNESS_JITTER;
        this.red = tint(variety.red(), brightness);
        this.green = tint(variety.green(), brightness);
        this.blue = tint(variety.blue(), brightness);
        VarietyDef.Look look = variety.look();
        this.zoneTint = look == null ? null : zoneTints(look, variety);
        this.sheenTint = look == null || look.sheen() == null ? null : jittered(look.sheen(), variety);
        this.sheenStrength = look == null ? 0f : look.sheenStrength();

        this.x = x;
        this.y = y;
        this.z = z;
        this.prevX = x;
        this.prevY = y;
        this.prevZ = z;
        this.heading = rng.nextFloat() * Angles.TAU - Angles.PI;
        this.prevHeading = heading;
        this.goalHeading = heading;

        SpeciesDef.Ambush ambush = species.ambush();
        this.startsBuried = ambush != null && rng.nextFloat() < ambush.buriedChance();
        this.patience = ambush == null ? 1f : Mth.lerp(rng.nextFloat(), ambush.patienceMin(), ambush.patienceMax());

        this.fly = species.flyer() == null ? null : FlyTraits.roll(species.flyer().nerves(), rng);
        this.flight = species.flyer() == null ? null : new FlyState(rng);
        this.hop = species.hopper() == null ? null : HopperTraits.roll(species.hopper(), rng);
        this.hopState = species.hopper() == null ? null : new HopperState();
        this.butterfly = species.butterfly() == null ? null : new ButterflyState(species, variety, rng);
        this.moth = species.moth() == null ? null : new MothState(species, variety);
        this.bumblebee = species.bumblebee() == null ? null : new BumblebeeState(rng);
        this.dragonfly = species.dragonfly() == null ? null : new DragonflyState(species.dragonfly(), rng);
        this.damselfly = species.damselfly() == null ? null : new DamselflyState(species.damselfly(), rng);
        this.firefly = species.firefly() == null ? null : new FireflyState(species, variety, rng);

        if (species.behavior() != Behavior.FLYER && species.behavior() != Behavior.HOPPER
                && species.behavior() != Behavior.BUTTERFLY && species.behavior() != Behavior.MOTH
                && species.behavior() != Behavior.BUMBLEBEE && species.behavior() != Behavior.DRAGONFLY
                && species.behavior() != Behavior.DAMSELFLY && species.behavior() != Behavior.FIREFLY) {
            // La marcha de las aranas lee cuatro pares de patas: la mosca y el grillo (tres pares) no la usan.
            gait.reset(this);
        }
        Brains.start(this);
    }

    public boolean isStalking() {
        return mode == Mode.STALK;
    }

    public boolean isFalling() {
        return mode == Mode.FALL;
    }

    /** Cayendo porque le falto el piso (la arenera cuando le rompen el bloque). */
    public boolean lostGround() {
        return fallSpeed > 0f;
    }

    /** Colgada de un hilo o cayendo: el cuerpo se arma con la postura de colgada y no apoyado en una superficie. */
    public boolean isDangling() {
        return silk != null || mode == Mode.FALL;
    }

    /** El mismo desvio de brillo y de canal que recibio el tinte base, aplicado a otro color. */
    private float[] jittered(float[] rgb, VarietyDef v) {
        float kr = v.red() > 1e-4f ? red / v.red() : 1f;
        float kg = v.green() > 1e-4f ? green / v.green() : 1f;
        float kb = v.blue() > 1e-4f ? blue / v.blue() : 1f;
        return new float[] {Math.min(1f, rgb[0] * kr), Math.min(1f, rgb[1] * kg), Math.min(1f, rgb[2] * kb)};
    }

    private float[] zoneTints(VarietyDef.Look look, VarietyDef v) {
        float[] base = {v.red(), v.green(), v.blue()};
        float[][] zones = {look.head(), look.thorax(), look.abdomen(), look.legs()};
        float[] out = new float[zones.length * 3];
        for (int i = 0; i < zones.length; i++) {
            float[] zone = jittered(zones[i] == null ? base : zones[i], v);
            System.arraycopy(zone, 0, out, i * 3, 3);
        }
        return out;
    }

    private float tint(float base, float brightness) {
        float channel = 1f + (rng.nextFloat() - 0.5f) * 2f * TINT_CHANNEL_JITTER;
        return Math.min(1f, base * brightness * channel);
    }
}
