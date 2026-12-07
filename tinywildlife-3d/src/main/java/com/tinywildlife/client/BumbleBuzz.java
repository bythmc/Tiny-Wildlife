package com.tinywildlife.client;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.Noise;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Bucle de vuelo de un abejorro: sigue a la criatura (posicion interpolada del ultimo tick), sube en 6 ticks al volar y baja a cero en
 * 6 al posarse, y se suelta. Volumen propio que cae de 3 a 12 bloques (rango de ~12) y se corta a 14. Tono propio, +15 % al huir.
 */
final class BumbleBuzz extends AbstractTickableSoundInstance {
    private static final float STOP_DISTANCE = 14f;
    private static final float FADE_FROM = 3f;
    private static final float FADE_TO = 12f;
    /** 6 ticks de 0 a 1 (y de 1 a 0). */
    private static final float GAIN_STEP = 1f / 6f;
    private static final float BASE_GAIN = 0.55f;
    private static final float PITCH_EASE = 0.2f;
    private static final float WOBBLE = 0.08f;
    private static final float WOBBLE_RATE = 0.09f;
    private static final int STALE_TICKS = 3;

    private final Creature creature;
    private final float ownPitch;
    private boolean flying = true;
    private boolean fleeing;
    private boolean released;
    private float gain;
    private float pitchNow;
    private float distance;
    private int lastAge = Integer.MIN_VALUE;
    private int stale;

    BumbleBuzz(Creature creature, float ownPitch, float distance) {
        super(BumbleSounds.FLY, SoundSource.AMBIENT, RandomSource.create(creature.noiseSeed));
        this.creature = creature;
        this.ownPitch = ownPitch;
        this.distance = distance;
        this.pitchNow = ownPitch;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.001f;
        this.pitch = ownPitch;
        this.relative = false;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        this.x = creature.x;
        this.y = creature.y;
        this.z = creature.z;
    }

    float distance() {
        return distance;
    }

    void setFlying(boolean flying, boolean fleeing) {
        this.flying = flying;
        this.fleeing = fleeing;
    }

    /** Otro abejorro mas cercano tomo el lugar: se apaga en 6 ticks. */
    void release() {
        released = true;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || creature.removed) {
            stop();
            return;
        }
        if (creature.age == lastAge) {
            if (++stale > STALE_TICKS) {
                stop();
                return;
            }
        } else {
            stale = 0;
            lastAge = creature.age;
        }
        x = creature.x;
        y = creature.y;
        z = creature.z;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        float dx = (float) (creature.x - ear.x);
        float dy = (float) (creature.y - ear.y);
        float dz = (float) (creature.z - ear.z);
        distance = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > STOP_DISTANCE) {
            stop();
            return;
        }
        boolean on = flying && !released;
        gain = Mth.clamp(gain + (on ? GAIN_STEP : -GAIN_STEP), 0f, 1f);
        if (!on && gain <= 0f) {
            stop();
            return;
        }
        float wobble = 1f + WOBBLE * Noise.smooth(creature.noiseSeed + 7L, creature.age * WOBBLE_RATE);
        float nearField = 1f - smoothstep(FADE_FROM, FADE_TO, distance);
        volume = (float) (ClientConfig.BUMBLEBEE_SOUND_VOLUME.get() * BASE_GAIN * gain * wobble * nearField);
        float target = ownPitch * (fleeing ? BumbleSounds.FLEE_PITCH : 1f);
        pitchNow += (target - pitchNow) * PITCH_EASE;
        pitch = Mth.clamp(pitchNow, 0.5f, 2f);
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
