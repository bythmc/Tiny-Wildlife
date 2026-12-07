package com.tinywildlife.creature;

/**
 * Estado de un grillo: en que fase esta, sus pies, el salto en curso y el canto. Es solo estado; las decisiones viven en
 * HopperBrain y el paso de las patas en HopperGait. Lo que es publico lo leen las animaciones (fase 5) y el sonido (fase 6).
 * Posicion: como en las aranas, x, y, z de Creature es el punto de contacto con la superficie.
 */
public final class HopperState {
    public enum Phase {
        /** Quieto sobre el suelo: aseo, mirada, canto o congelado. */
        PERCHED,
        /** Rafaga de caminata en el suelo. */
        WALKING,
        /** Sobre una pared (camina, no salta). */
        CLIMBING,
        /** Agachada previa al salto. */
        CROUCH,
        /** En el aire: salto o caida. */
        AIR
    }

    /**
     * Un trino son PULSES_PER_CHIRP chirridos, uno cada PULSE_TICKS y de PULSE_ON_TICKS de duracion, seguidos de una pausa hasta
     * cumplir CHIRP_TICKS; se repite. Son los de sounds/cricket/song_loop.ogg, medidos por tools/cricket_sonido/preparar.py (que los
     * imprime): si se cambia el bucle, actualizar estas cuatro constantes. PULSE_OFFSET_TICKS es el comienzo del primer chirrido.
     */
    public static final int PULSES_PER_CHIRP = 3;
    public static final float PULSE_OFFSET_TICKS = 1.0f;
    public static final float PULSE_TICKS = 6.9f;
    public static final float PULSE_ON_TICKS = 4.3f;
    public static final float CHIRP_TICKS = 24f;
    /** El chirrido sostiene casi todo su volumen: la envolvente sube rapido, queda arriba y baja rapido. */
    private static final float ENVELOPE_GAIN = 1.5f;

    public Phase phase = Phase.PERCHED;

    /** Pies en el mundo (x, y, z por pata; 0 a 2 izquierda, 3 a 5 derecha, de adelante hacia atras) y los del tick anterior. */
    public final double[] feet = new double[CricketAnatomy.LEGS * 3];
    public final double[] prevFeet = new double[CricketAnatomy.LEGS * 3];
    /** Progreso del paso de cada pata de 0 a 1 en el aire, o -1 si esta apoyada. */
    final float[] swing = new float[CricketAnatomy.LEGS];
    final double[] swingFrom = new double[CricketAnatomy.LEGS * 3];
    final double[] swingTo = new double[CricketAnatomy.LEGS * 3];

    /** Cuanto esta agachado antes del salto (0 a 1) y el valor del tick anterior. */
    public float crouch;
    public float prevCrouch;
    /** Empuje al despegar: 1 en el tick del salto y decae. */
    public float push;
    /** Ticks en el aire y duracion prevista del salto (de ahi sale el avance 0 a 1 de la animacion). */
    public int airTicks;
    public float airTotal;
    /** Velocidad en el aire, en bloques por tick. */
    float vx;
    float vy;
    float vz;

    /** Cuanto esta en el aire (0 a 1): delanteras y medias recogidas, traseras estiradas. Con el valor del tick anterior. */
    public float airTuck;
    public float prevAirTuck;
    /** Cuanto esta en alerta (0 a 1): antenas erguidas y quietas. */
    public float alert;
    public float prevAlert;
    /** Cuanto camina (0 a 1, de la velocidad respecto de la de caminata de la especie). */
    public float walk;
    public float prevWalk;
    /** Cuanto de la pose de aseo (0 a 1) y ticks que lleva aseando: de ahi sale que antena toca (cambia cada tanto). */
    public float groomBlend;
    public float prevGroomBlend;
    public int groomClock;
    /** Cuanto levanta los elitros para cantar (0 a 1; 1 = unos 45 grados). */
    public float singBlend;
    public float prevSingBlend;
    /** Cabeceo del cuerpo (radianes, positivo = nariz arriba): sube al saltar y baja al caer. */
    public float pitch;
    public float prevPitch;
    /** Cansancio de 0 a 1 tras huir o saltar: agita la respiracion del abdomen. */
    public float exertion;
    /** Y del suelo bajo el salto o la caida, para la sombra. */
    public double groundY;

    /** Abertura de las alas traseras (0 plegadas, 1 abiertas), con el valor del tick anterior. Las lee el modelo si la especie tiene alas. */
    public float wingSpread, prevWingSpread;
    /** El salto en curso abre las alas y planea (se decide al despegar). */
    public boolean winged;

    /** Aseo de antenas: solo posado. */
    public boolean grooming;
    /** Cantando (solo machos, posado en el suelo) y ticks que lleva el trino actual. */
    public boolean singing;
    public int songTicks;
    /** Velocidad del bucle del canto de este grillo (su tono): el sonido y la animacion corren a esta razon para seguir sincronizados. */
    public float songRate = 1f;
    /** Instancia de sonido del canto (null si no suena). La crea CricketSounds. */
    public com.tinywildlife.client.CricketSong song;
    /** Huyendo: de la congelada a la ultima caida de la cadena. */
    public boolean fleeing;
    /** Ticks que le quedan congelado. */
    int freezeTicks;

    int ticks;
    int scanTicks;
    int groomTicks;
    int groomCooldown;
    int songLength;
    int songPause;
    int chainLeft;
    float zigzagSign = 1f;
    int crouchTicks;
    int crouchTotal;
    float jumpReach;
    float jumpHeight;
    /** Salto de escalon: en el aire no pierde el avance contra el bloque que esta subiendo. */
    boolean stepHop;
    int wallTicks;
    int stuckTicks;
    float stuckProgress;
    double lastX;
    double lastY;
    double lastZ;

    public boolean isFrozen() {
        return freezeTicks > 0;
    }

    /**
     * Envolvente del canto (0 a 1) a los songTime ticks del bucle (a razon 1): vale 1 casi todo el chirrido y 0 en el silencio entre
     * chirridos y entre trinos. La usa la animacion de los elitros; el sonido es la grabacion, que ya trae estos pulsos.
     */
    public static float pulseEnvelope(float songTime) {
        float inChirp = (songTime - PULSE_OFFSET_TICKS) % CHIRP_TICKS;
        if (inChirp < 0f) {
            inChirp += CHIRP_TICKS;
        }
        if (inChirp >= PULSES_PER_CHIRP * PULSE_TICKS) {
            return 0f;
        }
        float inPulse = inChirp % PULSE_TICKS;
        if (inPulse >= PULSE_ON_TICKS) {
            return 0f;
        }
        return Math.min(1f, net.minecraft.util.Mth.sin(inPulse / PULSE_ON_TICKS * (float) Math.PI) * ENVELOPE_GAIN);
    }

    /** Pulso del canto ahora (0 si no canta), con el avance del tick entre dos ticks. */
    public float pulse(float partialTick) {
        return singing ? pulseEnvelope((songTicks + partialTick) * songRate) : 0f;
    }
}
