package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Lo propio de la luciernaga: modo, vuelo, luz de alrededor, la maquina del destello (capa aparte del movimiento), dialogo,
 * fase de sincronia y lo que dibuja el modelo (intensidad, elitros, abanico, cabeceo). Solo estado: decide FireflyBrain, dibuja
 * FireflyModel.
 */
public final class FireflyState {
    public enum Mode {
        /** Vuelo lento con el patron de luz de su variedad. */
        DRIFT,
        /** Posada: las hembras siempre; los machos al amanecer, con lluvia o tras el susto. */
        PERCH,
        /** Susto: se apaga y cae hasta el suelo o la vegetacion; queda quieta y vuelve a volar. */
        DROP,
        /** Macho que vio la respuesta de una hembra: va hacia ella sin dejar de destellar. */
        APPROACH,
        /** Macho posado cerca de la hembra (nunca encima), sin luz. */
        LAND_NEAR
    }

    /** Etapas de la maquina del destello. */
    static final int STAGE_DARK = 0;
    static final int STAGE_ON = 1;
    static final int STAGE_GAP = 2;

    /** Sexo pedido por el comando: -1 al azar, 0 macho, 1 hembra. Solo del hilo del cliente, mientras corre el comando. */
    private static int forcedSex = -1;

    /** Lo fija el comando summon alrededor de la creacion; -1 lo devuelve al azar. */
    public static void forceSex(int sex) {
        forcedSex = sex;
    }

    public final SpeciesDef.FireflyVariety fv;
    public final boolean female;
    /** Individuo: brillo de la linterna (0.9 a 1.0), duracion de destello (x0.9 a 1.1), coraje e inquietud (0.7 a 1.3). */
    final float glow;
    final float flashScale;
    final float boldness;
    final float restlessness;
    final float altitudePref;
    /** Sincronia: periodo propio en ticks. */
    final float periodTicks;

    public Mode mode = Mode.DRIFT;
    int ticks;
    /** Posada (amanecer, lluvia, susto o hembra): se elimina fuera de vista si esta descansando. */
    boolean resting;
    public boolean perched;
    /** Hembra: ya eligio percha (se hace en el primer tick, con el mundo a mano). */
    boolean seated;
    /** Altura del cuerpo donde termina la caida o el descenso del amanecer. */
    double settleY;

    // Vuelo.
    float speed;
    float vy;
    float wanderBase;
    public double groundY;

    // Luz de bloque de alrededor.
    int lightLevel;
    int lightDir = -1;
    float lightFactor = 1f;

    // Destello.
    int stage = STAGE_DARK;
    /** ms que le quedan a la etapa actual (DARK sin tope si sincroniza: lo dispara la fase). */
    float stageMs;
    int pulsesLeft;
    float env;
    float riseStep;
    float fallFactor;
    /** Ticks desde que empezo el ultimo destello (arco en J). */
    int sinceFlash = Integer.MAX_VALUE / 2;
    /** Este tick empezo un destello / termino una rafaga (dialogo). */
    boolean flashStarted;
    boolean burstEnded;
    /** Apagado del susto: de 1 a 0 en fade_ticks. */
    float fade = 1f;

    // Dialogo.
    /** Hembra: ticks hasta el destello de respuesta (0 = ninguno) y a quien responde. */
    int answerTicks;
    Creature answerTo;
    /** Hembra: ticks sin responder (refractario, tras un aterrizaje cerca, o asustada). */
    int quietTicks;
    /** Macho: la hembra hacia la que va o junto a la que esta. */
    public Creature target;
    double landX;
    double landY;
    double landZ;

    // Sincronia (verde).
    float phase;
    boolean skipBurst;

    // Para dibujar.
    public float intensity;
    public float prevIntensity;
    public float elytra;
    public float prevElytra;
    public float flap;
    public float prevFlap;
    public float wingPhase;
    public float prevWingPhase;
    public float pitch;
    public float prevPitch;

    FireflyState(SpeciesDef species, VarietyDef variety, RandomSource rng) {
        SpeciesDef.Firefly rules = species.firefly();
        this.fv = rules.varieties().get(variety.id());
        boolean wantsFemale = forcedSex >= 0 ? forcedSex == 1 : rng.nextFloat() < rules.femaleShare();
        this.female = fv.females() && wantsFemale;
        this.glow = Mth.lerp(rng.nextFloat(), 0.9f, 1f);
        this.flashScale = Mth.lerp(rng.nextFloat(), 0.9f, 1.1f);
        this.boldness = Mth.lerp(rng.nextFloat(), 0.7f, 1.3f);
        this.restlessness = Mth.lerp(rng.nextFloat(), 0.7f, 1.3f);
        this.altitudePref = rng.nextFloat();
        SpeciesDef.Sync sync = rules.sync();
        float seconds = Mth.lerp(rng.nextFloat(), sync.periodMin(), sync.periodMax())
                * (1f + (rng.nextFloat() * 2f - 1f) * sync.periodJitter());
        this.periodTicks = seconds * 20f;
        this.phase = rng.nextFloat();
        this.wanderBase = rng.nextFloat() * Angles.TAU - Angles.PI;
    }
}
