package com.tinywildlife.creature;

/** Que cerebro mueve a la especie. Se elige por nombre en el JSON. */
public enum Behavior {
    /** Acecha quieta, sale en rafagas y se congela o huye (arana lobo). */
    STALKER("stalker"),
    /** Cuelga de un hilo del techo, baja y sube por el, y se recoge si algo se acerca (arana cueverina). */
    DANGLER("dangler"),
    /** Casi siempre enterrada en la arena; sale, embiste, come, merodea y se vuelve a enterrar (arana arenera). */
    AMBUSHER("ambusher"),
    /** Insecto volador: pasa el tiempo posado y despega cuando algo cambia (mosca). */
    FLYER("flyer"),
    /** Insecto saltador de suelo y paredes rugosas: posado, camina, salta y, de noche, canta (grillo). */
    HOPPER("hopper"),
    /** Mariposa: vuelo con aleteo y planeo, flores, sol, charcos, refugio y cortejo en espiral. */
    BUTTERFLY("butterfly"),
    /** Polilla: vuelo nocturno atraido por la luz (gradiente), orbita alrededor de la fuente, flores (esfinge suspendida), reposo. */
    MOTH("moth"),
    /** Abejorro: vuelo pesado de flor en flor con constancia, zumbido de polinizacion, amenaza posado y vuelta al nido cargado. */
    BUMBLEBEE("bumblebee"),
    /** Libelula: caza desde la percha, patrulla y persecucion territorial, puesta sobre el agua y guardia. */
    DRAGONFLY("dragonfly"),
    DAMSELFLY("damselfly"),
    /** Luciernaga: vuelo lento con destellos por variedad, dialogo macho-hembra, sincronia (verde) y caida de susto. */
    FIREFLY("firefly");

    private final String id;

    Behavior(String id) {
        this.id = id;
    }

    /** El cerebro por nombre, o null si no existe. */
    public static Behavior byName(String name) {
        for (Behavior behavior : values()) {
            if (behavior.id.equals(name)) {
                return behavior;
            }
        }
        return null;
    }
}
