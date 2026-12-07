package com.tinywildlife.creature;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;

/**
 * Lo propio del abejorro, encima de ButterflyState (vuelo, alas, destino, individuo): modo, carga y color del polen, constancia
 * floral, rafagas de zumbido, amenaza y despegue. Solo estado: decide BumblebeeBrain, dibuja BumblebeeModel.
 */
public final class BumblebeeState {
    public enum Mode {
        /** Vuelo sin destino. */
        DRIFT,
        /** Busca flor (16 muestras, pesos de constancia y color). */
        SEEK,
        /** Va hacia la flor elegida en trayecto casi recto; al llegar queda suspendida 8 a 15 ticks y se posa. */
        APPROACH,
        /** Posado en la flor, con la probóscide afuera. */
        FEED,
        /** Rafaga de zumbido de polinizacion (dentro de FEED): el cuerpo vibra y suelta polen. */
        BUZZ,
        /** Posado, jugador cerca: levanta la pata del medio. */
        THREAT,
        /** Cargado (o lluvia, o se hace de noche): vuelve al nido, recto y alejandose. */
        HOME,
        /** Huye del jugador en zigzag. */
        FLEE
    }

    private static final float FAN_JITTER = 0.10f;

    public Mode mode = Mode.DRIFT;
    int ticks;
    /** Carga de polen (0 a 1) y color del ultimo polen (RGB). */
    public float load;
    public int pollenColor = 0xE0A21B;
    /** Constancia: tipo de la ultima flor, visitas seguidas a ese tipo y la racha objetivo antes de cambiar. */
    Block lastFlower;
    int streak;
    int streakTarget;
    /** Flor reservada en FlowerClaims (clave de BlockPos) o Long.MIN_VALUE. */
    long claim = Long.MIN_VALUE;
    /** Flor elegida en SEEK: su tipo y si es alta (siempre zumba). */
    Block targetFlower;
    boolean tallFlower;
    int hoverTicks;
    int dipTicks;
    /** Lo que le queda a la visita (FEED, BUZZ y THREAT descuentan del mismo). */
    int feedTicks;
    int burstsLeft;
    int burstGap;
    /** THREAT: distancia al jugador al entrar (si se acerca, huye). */
    float threatDistance;
    /** Pata del medio levantada (0 a 1) y vibracion de polinizacion (0 a 1), interpoladas al dibujar. */
    public float legRaise;
    public float prevLegRaise;
    public float shake;
    public float prevShake;
    /** Frecuencia del abanico propia (+-10 %). */
    public final float fanFactor;
    /** Bucle de vuelo (lo crea y suelta BumbleSounds); null si no suena. */
    public Object flightLoop;
    /** Sonido de enojo ya hecho en esta amenaza o huida. */
    boolean angrySounded;

    BumblebeeState(RandomSource rng) {
        this.fanFactor = 1f + (rng.nextFloat() * 2f - 1f) * FAN_JITTER;
    }
}
