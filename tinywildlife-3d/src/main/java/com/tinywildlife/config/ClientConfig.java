package com.tinywildlife.config;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.IntValue RENDER_DISTANCE;
    public static final ForgeConfigSpec.IntValue MAX_CREATURES;
    public static final ForgeConfigSpec.DoubleValue SPAWN_RATE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED_SPECIES;
    public static final ForgeConfigSpec.BooleanValue WEBS_ENABLED;
    public static final ForgeConfigSpec.IntValue MAX_WEBS;
    public static final ForgeConfigSpec.IntValue WEB_RENDER_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue FLY_SOUND_VOLUME;
    public static final ForgeConfigSpec.BooleanValue FLY_PROXIMITY_SOUND;
    public static final ForgeConfigSpec.DoubleValue CRICKET_SOUND_VOLUME;
    public static final ForgeConfigSpec.DoubleValue BUMBLEBEE_SOUND_VOLUME;
    public static final ForgeConfigSpec.DoubleValue DRAGONFLY_SOUND_VOLUME;
    public static final ForgeConfigSpec.DoubleValue GLOW_SCALE;
    public static final ForgeConfigSpec.BooleanValue FIREFLY_HALO;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        ENABLED = builder
                .comment("Apaga todo el mod sin desinstalarlo.")
                .define("enabled", true);

        RENDER_DISTANCE = builder
                .comment("Distancia maxima de dibujo, en bloques. A este tamano, mas lejos no se distingue nada.")
                .defineInRange("renderDistance", 48, 16, 128);

        MAX_CREATURES = builder
                .comment("Tope de entidades vivas al mismo tiempo.")
                .defineInRange("maxCreatures", 48, 0, 200);

        SPAWN_RATE = builder
                .comment("Multiplicador del ritmo de aparicion. 1.0 es el ritmo de cada especie.")
                .defineInRange("spawnRate", 1.0, 0.0, 3.0);

        DISABLED_SPECIES = builder
                .comment("Especies apagadas, por id. Ejemplo: [\"tinywildlife:wolf_spider\", \"tinywildlife:fly\"]")
                .defineListAllowEmpty("disabledSpecies", List.of(), entry -> entry instanceof String);

        WEBS_ENABLED = builder
                .comment("Apaga las telaranas de esquina.")
                .define("websEnabled", true);

        MAX_WEBS = builder
                .comment("Tope de telaranas al mismo tiempo.")
                .defineInRange("maxWebs", 40, 0, 200);

        WEB_RENDER_DISTANCE = builder
                .comment("Distancia maxima de dibujo de las telaranas, en bloques.")
                .defineInRange("webRenderDistance", 32, 8, 96);

        FLY_SOUND_VOLUME = builder
                .comment("Volumen de los sonidos de la mosca (zumbido, despegue, aseo). 0 los apaga.")
                .defineInRange("flySoundVolume", 0.6, 0.0, 1.0);

        FLY_PROXIMITY_SOUND = builder
                .comment("Sonido de proximidad: el zumbido sube de volumen y gana una capa mas brillante cuando la mosca pasa cerca del jugador.")
                .define("flyProximitySound", true);

        CRICKET_SOUND_VOLUME = builder
                .comment("Volumen de los sonidos del grillo (canto, salto, aterrizaje). 0 los apaga.")
                .defineInRange("cricketSoundVolume", 0.6, 0.0, 1.0);

        BUMBLEBEE_SOUND_VOLUME = builder
                .comment("Volumen de los sonidos del abejorro (vuelo, zumbido de polinizacion, enojo). 0 los apaga.")
                .defineInRange("bumblebeeSoundVolume", 0.6, 0.0, 1.0);

        DRAGONFLY_SOUND_VOLUME = builder
                .comment("Volumen de la crepitacion de la libelula (persecucion y caza). 0 la apaga.")
                .defineInRange("dragonflySoundVolume", 0.6, 0.0, 1.0);

        GLOW_SCALE = builder
                .comment("Tamano del halo de las luciernagas (multiplica). 1.0 es el del documento.")
                .defineInRange("glowScale", 1.0, 0.5, 1.5);

        FIREFLY_HALO = builder
                .comment("Halo aditivo alrededor de la linterna de las luciernagas. Apagado, solo se ve la linterna.")
                .define("fireflyHalo", true);

        SPEC = builder.build();
    }

    private ClientConfig() {
    }
}
