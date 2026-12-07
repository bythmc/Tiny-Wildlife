package com.tinywildlife.creature;

/**
 * Una presa que un cazador puede interceptar (LIBELULA_PROMPTS F3). Hoy la implementa solo PhantomPrey (un punto imaginario); cuando
 * existan insectos reales que sirvan de presa, implementan esta misma interfaz y el cerebro no cambia. La velocidad sirve para la
 * intercepcion predictiva (0 si la presa no la conoce).
 */
public interface PreyTarget {
    boolean valid();

    double x();

    double y();

    double z();

    default double vx() {
        return 0.0;
    }

    default double vy() {
        return 0.0;
    }

    default double vz() {
        return 0.0;
    }

    /** La atraparon: deja de ser valida. */
    void consume();
}
