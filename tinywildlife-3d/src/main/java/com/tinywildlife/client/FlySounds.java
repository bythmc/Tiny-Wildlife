package com.tinywildlife.client;

import com.tinywildlife.TinyWildlife;
import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Creature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * Sonidos de la mosca. Eventos propios (sin registro: mod solo de cliente), definidos en sounds.json. Solo suenan las que estan
 * cerca del jugador y, como mucho, MAX_PER_TICK por tick de juego, para que un enjambre no sature el mezclador.
 */
public final class FlySounds {
    /** Zumbido en bucle (capa base) y su capa de cercania; los maneja FlyBuzz. */
    public static final SoundEvent BUZZ = event("fly.buzz");
    public static final SoundEvent HIT = event("fly.hit");
    public static final SoundEvent TAKEOFF = event("fly.takeoff");
    public static final SoundEvent LAND = event("fly.land");
    public static final SoundEvent TWITCH = event("fly.twitch");

    /** Zumbidos continuos a la vez (un bucle por mosca): se reparten entre las primeras que lo piden. */
    private static final int MAX_BASE_LOOPS = 8;
    private static final int MAX_NEAR_LOOPS = 3;
    private static final float NEAR_START_DISTANCE = 8f;
    private static final java.util.List<FlyBuzz> ACTIVE = new java.util.ArrayList<>();
    private static long pruneStamp = Long.MIN_VALUE;

    private static final double HEAR_DISTANCE = 16.0;
    private static final int MAX_PER_TICK = 4;
    private static long stamp = Long.MIN_VALUE;
    private static int budget;

    private FlySounds() {
    }

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(TinyWildlife.MOD_ID, name));
    }

    /** Volumen (0 a 1) y tono; el volumen se multiplica por el tamano del individuo (mas chica, mas tenue y aguda). */
    public static void play(Creature c, SoundEvent sound, float volume, float pitch) {
        double master = ClientConfig.FLY_SOUND_VOLUME.get();
        if (master <= 0.0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null) {
            return;
        }
        double dx = c.x - player.getX();
        double dy = c.y - player.getY();
        double dz = c.z - player.getZ();
        if (dx * dx + dy * dy + dz * dz > HEAR_DISTANCE * HEAR_DISTANCE) {
            return;
        }
        long now = level.getGameTime();
        if (now != stamp) {
            stamp = now;
            budget = MAX_PER_TICK;
        }
        if (budget-- <= 0) {
            return;
        }
        float sizePitch = 1f + (0.17f - c.size) * 1.5f;
        level.playLocalSound(c.x, c.y, c.z, sound, SoundSource.NEUTRAL,
                (float) (volume * master * (0.7f + 0.3f * c.size / 0.17f)), pitch * sizePitch, false);
    }

    /**
     * Arranca (o deja seguir) el zumbido continuo de una mosca que vuela; se llama una vez por tick. Las instancias se apagan solas
     * al posarse la mosca, desaparecer o alejarse. La capa de cercania solo arranca cerca del jugador.
     */
    public static void updateBuzz(Creature c, com.tinywildlife.creature.FlyState s, boolean buzzing) {
        if (!buzzing || ClientConfig.FLY_SOUND_VOLUME.get() <= 0.0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        double dx = c.x - mc.player.getX();
        double dy = c.y - mc.player.getEyeY();
        double dz = c.z - mc.player.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > FlyBuzz.STOP_DISTANCE - 2f) {
            return;
        }
        long now = level.getGameTime();
        if (now != pruneStamp) {
            pruneStamp = now;
            ACTIVE.removeIf(FlyBuzz::isStopped);
        }
        if (s.buzz == null || s.buzz.isStopped()) {
            if (count(FlyBuzz.Layer.BASE) < MAX_BASE_LOOPS) {
                s.buzz = start(c, FlyBuzz.Layer.BASE);
            }
        }
        // Capa de cercania (buzz_near) desactivada: ya no hay muestra para ella (NEAR_START_DISTANCE, MAX_NEAR_LOOPS y FlyBuzz.Layer.NEAR quedan sin uso).
    }

    private static FlyBuzz start(Creature c, FlyBuzz.Layer layer) {
        FlyBuzz buzz = new FlyBuzz(c, layer);
        ACTIVE.add(buzz);
        Minecraft.getInstance().getSoundManager().play(buzz);
        return buzz;
    }

    private static int count(FlyBuzz.Layer layer) {
        int n = 0;
        for (FlyBuzz b : ACTIVE) {
            if (b.layer() == layer && !b.isStopped()) {
                n++;
            }
        }
        return n;
    }
}
