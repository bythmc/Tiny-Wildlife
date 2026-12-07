package com.tinywildlife.creature;

import com.tinywildlife.TinyWildlife;
import net.minecraft.resources.ResourceLocation;

/**
 * Proporciones de una arana. Todo en largos de cuerpo (S): se multiplica por el tamano de cada individuo.
 * En "side" lo positivo es el lado derecho; en "fwd", hacia adelante; en "up", hacia el dorso.
 * Cada especie define la suya (WolfSpiderAnatomy, CaveWeaverAnatomy, SandSpiderAnatomy); Anatomies las junta y el JSON elige por nombre.
 *
 * El cuerpo son dos partes torneadas de RING_COUNT anillos de SECTORS lados. El perfil sale de las siluetas
 * de los sprites (ancho de la vista de arriba, alto de la de costado), asi la malla coincide con ellos.
 */
public record Anatomy(
        String name,
        ResourceLocation texture,
        float stanceHeight,
        float hipDrop,
        Lathe cephalothorax,
        Lathe abdomen,
        float cephBack,
        float abdFront,
        float abdLift,
        Legs legs,
        Palps palps,
        Shadow shadow,
        Lod lod,
        Burrow burrow,
        Dangle dangle) {

    public static final int RING_COUNT = 5;
    public static final int SECTORS = 8;

    /**
     * Una parte del cuerpo, de adelante hacia atras.
     * along: posicion sobre el eje, relativa al centro de la parte (positivo = adelante).
     * width: medio ancho. up y down: alto sobre y bajo el eje.
     */
    public record Lathe(float length, float[] along, float[] width, float[] up, float[] down) {
    }

    /** Patas 0 a 3, de adelante hacia atras; se repiten espejadas del otro lado. */
    public record Legs(
            float[] hipFwd,
            float[] hipSide,
            float[] restFwd,
            float[] restSide,
            float upper,
            float lower,
            float upperWidth,
            float lowerWidth,
            Knee knee) {

        public float reach() {
            return upper + lower;
        }
    }

    /**
     * Hacia donde se dobla la rodilla: el polo de la cinematica inversa. Se arma con el arriba del cuerpo (up),
     * el afuera de la pata (out) y el adelante del cuerpo (fwd, uno por pata, de adelante hacia atras; positivo =
     * hacia adelante). Con la pata abierta a un costado, "afuera" queda paralelo a la pata y casi no dobla:
     * para una pata baja y abierta la rodilla se dobla hacia adelante o hacia atras (fwd).
     */
    public record Knee(float[] fwd, float up, float out) {
        /** Rodilla alta con un poco de sesgo hacia afuera: se ve la pata de arana y no un tubo recto. */
        public static final Knee RAISED = new Knee(new float[] {0f, 0f, 0f, 0f}, 1f, 0.35f);
    }

    public record Palps(float baseFwd, float baseSide, float reach, float splay, float droop, float width) {
    }

    /**
     * Sombra de contacto: un cuadrado con su textura, bajo el cuerpo. Medio largo y medio ancho en S; offset es
     * cuanto se corre sobre el eje (negativo = hacia atras: el abdomen es lo mas pesado).
     */
    public record Shadow(ResourceLocation texture, float halfLength, float halfWidth, float offset) {
        public static final Shadow STANDARD = new Shadow(
                new ResourceLocation(TinyWildlife.MOD_ID, "textures/entity/spider_shadow.png"), 0.60f, 0.42f, -0.10f);
    }

    /**
     * Distancias de detalle medidas en alcances de pata (largo de la pata por el tamano del individuo), asi lo que
     * se ve depende de cuanto mide la pata y no de una cantidad fija de bloques. Hasta fullReaches se ven las patas
     * con rodilla y los palpos; hasta simpleReaches, patas de un segmento; mas lejos, solo el cuerpo.
     */
    public record Lod(float fullReaches, float simpleReaches) {
        /** ~10 y ~24 bloques en la lobo. Con patas largas, un corte fijo en bloques las dibujaba rectas desde lejos. */
        public static final Lod STANDARD = new Lod(35f, 85f);

        /** Los mismos cortes pero fijados en bloques para un individuo de tamano 1 con ese alcance de pata en bloques. */
        public static Lod atBlocks(float fullBlocks, float simpleBlocks, float legReachBlocks) {
            return new Lod(fullBlocks / legReachBlocks, simpleBlocks / legReachBlocks);
        }
    }

    /**
     * Como se entierra (solo la emboscadora; null en las demas): cuanto baja el cuerpo bajo su altura de apoyo (en S)
     * y cuanto cabecea el cefalotorax y el abdomen (radianes, positivo = nariz arriba) con el 100 % enterrada. El
     * cuerpo hundido queda tapado por el propio bloque; con el frente levantado asoma la cara y los ojos.
     */
    public record Burrow(float sink, float headPitch, float abdomenPitch) {
    }

    /**
     * Postura colgada de un hilo (solo especies que cuelgan; null en el resto). Donde queda cada pie respecto de
     * su cadera, en el marco del cefalotorax, y a cuanto queda el centro del cuerpo de donde sale el hilo.
     */
    public record Dangle(float[] fwd, float[] side, float[] lift, float tailAhead) {
    }
}
