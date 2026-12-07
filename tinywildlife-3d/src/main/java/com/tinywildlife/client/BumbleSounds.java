package com.tinywildlife.client;

import com.tinywildlife.TinyWildlife;
import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.BumblebeeState;
import com.tinywildlife.creature.Creature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * Sonidos del abejorro (ABEJORRO_PROMPTS F4), como los de la mosca: eventos propios sin registro de Forge (mod solo de cliente),
 * declarados en sounds.json, categoria ambiente. Bucle de vuelo (BumbleBuzz) para los 3 mas cercanos hasta 14 bloques; zumbido de
 * polinizacion al empezar cada rafaga; enojo al amenazar (bajo) y al huir. Tono propio +-8 % por individuo, +15 % al huir.
 */
public final class BumbleSounds {
    public static final SoundEvent FLY = event("bumblebee.fly");
    public static final SoundEvent BUZZ = event("bumblebee.buzz");
    public static final SoundEvent ANGRY = event("bumblebee.angry");
    public static final float FLEE_PITCH = 1.15f;

    private static final int MAX_LOOPS = 3;
    private static final double LOOP_DISTANCE = 14.0;
    private static final double HEAR_DISTANCE = 16.0;
    private static final int MAX_PER_TICK = 3;
    private static final float PITCH_JITTER = 0.08f;
    private static final BumbleBuzz[] LOOPS = new BumbleBuzz[MAX_LOOPS];
    private static long stamp = Long.MIN_VALUE;
    private static int budget;

    private BumbleSounds() {
    }

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(TinyWildlife.MOD_ID, name));
    }

    /** Tono propio del individuo (fijo, sale de su semilla de ruido): 0.92 a 1.08. */
    static float ownPitch(Creature c) {
        float unit = (c.noiseSeed & 0xFFFF) / 65535f;
        return 1f + (unit * 2f - 1f) * PITCH_JITTER;
    }

    public static void play(Creature c, SoundEvent sound, float volume, float pitch) {
        double master = ClientConfig.BUMBLEBEE_SOUND_VOLUME.get();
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
        if (now != stamp) {
            stamp = now;
            budget = MAX_PER_TICK;
        }
        if (budget-- <= 0) {
            return;
        }
        level.playLocalSound(c.x, c.y, c.z, sound, SoundSource.AMBIENT, (float) (volume * master), pitch * ownPitch(c), false);
    }

    /**
     * Un tick del bucle de vuelo. Volando cerca, pide lugar: si los 3 estan ocupados, desplaza al mas lejano si este esta mas cerca.
     * Posado, su bucle baja a cero en 6 ticks y se suelta solo (BumbleBuzz).
     */
    public static void updateFlight(Creature c, BumblebeeState m, boolean flying) {
        BumbleBuzz own = m.flightLoop instanceof BumbleBuzz loop && !loop.isStopped() ? loop : null;
        if (own != null) {
            own.setFlying(flying, m.mode == BumblebeeState.Mode.FLEE);
            return;
        }
        m.flightLoop = null;
        if (!flying || ClientConfig.BUMBLEBEE_SOUND_VOLUME.get() <= 0.0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        double dx = c.x - mc.player.getX();
        double dy = c.y - mc.player.getEyeY();
        double dz = c.z - mc.player.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > LOOP_DISTANCE - 1.0) {
            return;
        }
        int slot = -1;
        double farthest = distance;
        for (int i = 0; i < MAX_LOOPS; i++) {
            BumbleBuzz loop = LOOPS[i];
            if (loop == null || loop.isStopped()) {
                slot = i;
                farthest = Double.MAX_VALUE;
                break;
            }
            if (loop.distance() > farthest) {
                farthest = loop.distance();
                slot = i;
            }
        }
        if (slot < 0) {
            return;
        }
        if (LOOPS[slot] != null && !LOOPS[slot].isStopped()) {
            LOOPS[slot].release();
        }
        BumbleBuzz loop = new BumbleBuzz(c, ownPitch(c), (float) distance);
        LOOPS[slot] = loop;
        m.flightLoop = loop;
        mc.getSoundManager().play(loop);
    }
}
