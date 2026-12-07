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
 * Sonido de la libelula (LIBELULA_PROMPTS F4), como el abejorro: evento propio sin registro de Forge (mod solo de cliente), declarado
 * en sounds.json con 3 variantes, categoria ambiente. Crepitacion seca solo en la persecucion (cada ~20 ticks) y al atrapar la presa.
 * Volumen bajo (rango ~8 bloques), tono propio +-8 % por individuo, maximo 2 sonando a la vez.
 */
public final class DragonflySounds {
    public static final SoundEvent CLATTER = SoundEvent.createVariableRangeEvent(new ResourceLocation(TinyWildlife.MOD_ID,
            "dragonfly.clatter"));

    /** Con un evento de rango variable el sonido llega a 16 x volumen bloques: 0.5 = 8 bloques con el volumen de la config en 1. */
    private static final float BASE_VOLUME = 0.5f;
    private static final double HEAR_DISTANCE = 8.0;
    private static final int MAX_PLAYING = 2;
    /** La variante mas larga dura 0.48 s: un lugar queda ocupado 10 ticks. */
    private static final int PLAY_TICKS = 10;
    private static final float PITCH_JITTER = 0.08f;
    private static final long[] BUSY_UNTIL = new long[MAX_PLAYING];

    private DragonflySounds() {
    }

    /** Tono propio del individuo (fijo, sale de su semilla de ruido): 0.92 a 1.08. */
    private static float ownPitch(Creature c) {
        float unit = ((c.noiseSeed >>> 16) & 0xFFFF) / 65535f;
        return 1f + (unit * 2f - 1f) * PITCH_JITTER;
    }

    public static void clatter(Creature c) {
        double master = ClientConfig.DRAGONFLY_SOUND_VOLUME.get();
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
        double dy = c.y - player.getEyeY();
        double dz = c.z - player.getZ();
        if (dx * dx + dy * dy + dz * dz > HEAR_DISTANCE * HEAR_DISTANCE) {
            return;
        }
        long now = level.getGameTime();
        int slot = -1;
        for (int i = 0; i < MAX_PLAYING; i++) {
            if (BUSY_UNTIL[i] <= now) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            return;
        }
        BUSY_UNTIL[slot] = now + PLAY_TICKS;
        level.playLocalSound(c.x, c.y, c.z, CLATTER, SoundSource.AMBIENT, (float) (BASE_VOLUME * master), ownPitch(c), false);
    }
}
