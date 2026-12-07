package com.tinywildlife.creature;

import java.util.List;

/**
 * Las anatomias que existen, para elegirlas por nombre desde el JSON de la especie. all() son las que dibuja SpiderModel (las aranas);
 * la mosca, los grillos y el saltamontes se eligen por nombre pero no estan en esa lista: los dibuja InsectRenderer.
 */
public final class Anatomies {
    private static final List<Anatomy> ALL = List.of(WolfSpiderAnatomy.INSTANCE, CaveWeaverAnatomy.INSTANCE, SandSpiderAnatomy.INSTANCE);

    private Anatomies() {
    }

    public static List<Anatomy> all() {
        return ALL;
    }

    /** Anatomia por nombre, o null si no existe. */
    public static Anatomy byName(String name) {
        for (Anatomy anatomy : ALL) {
            if (anatomy.name().equals(name)) {
                return anatomy;
            }
        }
        if (FlyAnatomy.NAME.equals(name)) {
            return FlyAnatomy.BASE;
        }
        if (CricketAnatomy.NAME.equals(name)) {
            return CricketAnatomy.BASE;
        }
        if (ButterflyAnatomy.NAME.equals(name)) {
            return ButterflyAnatomy.BASE;
        }
        if (MothAnatomy.NAME.equals(name)) {
            return MothAnatomy.BASE;
        }
        if (BumblebeeAnatomy.NAME.equals(name)) {
            return BumblebeeAnatomy.BASE;
        }
        if (DragonflyAnatomy.NAME.equals(name)) {
            return DragonflyAnatomy.BASE;
        }
        if (DamselflyAnatomy.NAME.equals(name)) {
            return DamselflyAnatomy.BASE;
        }
        if (FireflyAnatomy.NAME.equals(name)) {
            return FireflyAnatomy.BASE;
        }
        if (CaveCricketAnatomy.NAME.equals(name)) {
            return CaveCricketAnatomy.BASE;
        }
        return GrasshopperAnatomy.NAME.equals(name) ? GrasshopperAnatomy.BASE : null;
    }
}
