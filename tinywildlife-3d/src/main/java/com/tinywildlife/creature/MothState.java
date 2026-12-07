package com.tinywildlife.creature;

import com.tinywildlife.ecology.SpeciesDef;
import com.tinywildlife.ecology.VarietyDef;

/**
 * Lo propio de la polilla, encima de ButterflyState (que lleva el vuelo, las alas, el destino y el individuo): modo, fuente de luz,
 * orbita, destello del tigre. Solo estado: decide MothBrain, dibuja MothModel.
 */
public final class MothState {
    public enum Mode {
        /** Vuelo sin destino; sigue el gradiente de luz si lo hay. */
        DRIFT,
        /** Va hacia una flor (gris, esfinge, tigre). */
        SEEK,
        /** Comiendo: posada (gris, tigre) o suspendida frente a la flor (esfinge). */
        FEED,
        /** Vuelo transversal alrededor de una fuente de luz, en espiral que se cierra. */
        ORBIT,
        /** Posada con la pose de reposo (junto a la luz, o refugiada al amanecer). */
        REST,
        /** Huye del jugador (el tigre muestra antes el destello). */
        FLEE
    }

    public final SpeciesDef.MothVariety mv;
    public Mode mode = Mode.DRIFT;
    int ticks;

    // Luz: fuente (centro de la celda mas brillante encontrada) y desde donde empezo a seguirla.
    boolean hasSource;
    double sourceX;
    double sourceY;
    double sourceZ;
    double trailX;
    double trailZ;
    boolean following;
    int lightNow;
    /** Direccion (indice 0..5 de las 6 vecinas) del vecino mas brillante del ultimo chequeo; -1 sin gradiente. */
    int lightDir = -1;
    /** Luz en la celda de la fuente marcada (si baja de orbitLevel, la apagaron o la taparon). */
    int sourceLight;
    /** Estuvo activa alguna vez: el refugio del amanecer solo empieza despues (una invocada de dia no se esconde enseguida). */
    boolean wasActive;
    double fleeBaseY;
    /** Fuente que dejo hace poco (clave de BlockPos) y cuanto falta para poder volver. */
    long avoidSource = Long.MIN_VALUE;
    int avoidTicks;
    int orbitAge;
    float orbitRadius;
    float orbitSide;

    // Reposo: refugio al amanecer (se queda hasta desaparecer fuera de vista).
    boolean sheltering;

    // Destello del tigre (0 a 1, interpolado al dibujar) y si ya lo uso en esta huida.
    public float flash;
    public float prevFlash;
    int flashTicks;
    boolean flashedThisFlee;

    MothState(SpeciesDef species, VarietyDef variety) {
        this.mv = species.moth().varieties().get(variety.id());
    }
}
