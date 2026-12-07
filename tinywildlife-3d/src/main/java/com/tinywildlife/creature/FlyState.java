package com.tinywildlife.creature;

import net.minecraft.util.RandomSource;

/**
 * Estado de una mosca: en que fase esta, su velocidad, sus pies y lo que necesita cada fase (orbita, aterrizaje, caminata).
 * Es solo estado; las decisiones viven en FlyBrain, FlyFlight y FlyLanding, y el paso de las patas en FlyGait.
 * Posicion: para la mosca, x, y, z de Creature es el CENTRO del cuerpo (no el punto de contacto), en vuelo y posada.
 */
public final class FlyState {
    public enum Phase {
        /** Quieta sobre una superficie (suelo, pared o techo). */
        PERCHED,
        /** Rafaga corta de caminata sobre la misma superficie. */
        WALKING,
        /** Salto y arranque: se despega de la superficie. */
        TAKEOFF,
        /** Vuelo erratico. */
        FLYING,
        /** Circulos irregulares sobre un punto. */
        ORBITING,
        /** Se acerca a la superficie elegida, frenando. */
        LANDING,
        /** Vuelo rapido en zigzag, lejos del jugador. */
        FLEEING
    }

    public Phase phase = Phase.PERCHED;
    /** Ticks que quedan en la fase (o que lleva, en el aterrizaje). */
    int ticks;

    /** Bloques por tick, y la del tick anterior (de ahi sale la aceleracion que inclina el cuerpo). */
    public final float[] velocity = new float[3];
    public final float[] prevVelocity = new float[3];

    /** Pies en el mundo (x, y, z por pata), y los del tick anterior para interpolar al dibujar. */
    public final double[] feet = new double[FlyAnatomy.LEGS * 3];
    public final double[] prevFeet = new double[FlyAnatomy.LEGS * 3];
    /** Progreso del paso de cada pata de 0 a 1 en el aire, o -1 si esta apoyada. */
    final float[] swing = new float[FlyAnatomy.LEGS];
    final double[] swingFrom = new double[FlyAnatomy.LEGS * 3];
    final double[] swingTo = new double[FlyAnatomy.LEGS * 3];

    /** Y de la superficie de abajo (para la altura de vuelo y la sombra). */
    public double groundY;
    int groundTicks;

    /** Altura de vuelo preferida de este individuo, de 0 a 1 dentro del rango de la especie. */
    final float altitudePref;
    int turnTicks;
    float targetSpeed;
    float climbIntent;
    int stuckTicks;

    double orbitX;
    double orbitY;
    double orbitZ;
    float orbitAngle;
    float orbitRadius;
    float orbitSpin;

    boolean hasTarget;
    double landX;
    double landY;
    double landZ;
    int landNormal;

    float walkHeading;

    /** Distancia al jugador del tick anterior (negativa si no hay) y acercamiento suavizado, en bloques por tick. */
    float lastDist = -1f;
    float approach;
    boolean startled;
    int supportTicks;

    /** Inclinacion del cuerpo en vuelo (radianes): cabeceo (positivo = nariz arriba) y alabeo (positivo = hacia la derecha). */
    public float tiltPitch;
    public float prevTiltPitch;
    public float tiltRoll;
    public float prevTiltRoll;
    /** Cuanto estiran las patas hacia adelante para aterrizar (0 a 1) y cuanto empujan al despegar (1 al saltar, decae). */
    public float landReach;
    public float takeoffPush;
    /** Aleteo corto estando posada: 1 mientras dura. */
    public float twitch;
    int twitchTicks;
    int twitchCooldown;
    /** Fase del batido de alas (radianes) y reloj (en ticks) del ultimo cuadro: el batido avanza por cuadro, no por tick. */
    public double wingPhase;
    public double wingClock;

    /** Aseo: lo leen las animaciones. */
    public boolean grooming;
    int groomTicks;
    int groomCooldown;
    float headTarget;
    int headTicks;

    /** Aseo: 0 = patas delanteras frente a la cabeza, 1 = traseras sobre alas y abdomen. groomBlend: cuanto de la pose (0 a 1). */
    public int groomMode;
    public float groomBlend;
    public float prevGroomBlend;
    /** Agachada antes de despegar: ticks que faltan, si es huida, y cuanto esta agachada (0 a 1). */
    int windup;
    boolean windupStartled;
    public float crouch;
    public float prevCrouch;
    /** Zumbido continuo (capa base y capa de cercania); null si no suena. Los crea FlySounds. */
    public com.tinywildlife.client.FlyBuzz buzz;
    public com.tinywildlife.client.FlyBuzz buzzNear;
    /** Enfriamientos de sonido, en ticks. */
    int groomSoundCooldown;
    int hitCooldown;

    FlyState(RandomSource rng) {
        this.altitudePref = rng.nextFloat();
    }
}
