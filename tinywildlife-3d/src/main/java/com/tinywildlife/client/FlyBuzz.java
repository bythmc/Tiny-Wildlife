package com.tinywildlife.client;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.FlyState;
import com.tinywildlife.creature.Noise;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Zumbido continuo de una mosca: una instancia en bucle que sigue a la mosca y cambia de volumen y tono cada tick
 * (fase, velocidad, distancia, efecto Doppler, temblor propio). Dos capas: BASE (el zumbido) y NEAR (mas brillante,
 * entra al acercarse al jugador: sonido de proximidad). Se apaga sola cuando la mosca se posa, desaparece o se aleja.
 */
public final class FlyBuzz extends AbstractTickableSoundInstance {
    public enum Layer {
        BASE,
        NEAR
    }

    /** Distancia a partir de la cual se corta, y distancia a la que el volumen propio llega a cero (el motor atenua aparte, lineal hasta 16). */
    static final float STOP_DISTANCE = 13f;
    private static final float FADE_FROM = 3f;
    private static final float FADE_TO = 12f;
    /** Cercania: 1 a PROX_NEAR bloques o menos, 0 a PROX_FAR o mas. */
    private static final float PROX_NEAR = 0.8f;
    private static final float PROX_FAR = 7f;
    /** Cuanto sube el zumbido base al tener la mosca encima (1 = el doble). */
    private static final float PROX_BOOST = 1.0f;
    private static final float NEAR_LAYER_GAIN = 0.55f;
    /** Velocidad ficticia del sonido en bloques por segundo: chica a proposito para que el Doppler se note. */
    private static final float DOPPLER_SPEED = 25f;
    private static final float GAIN_EASE = 0.30f;
    private static final float PITCH_EASE = 0.25f;
    private static final float SILENT = 0.01f;
    private static final int STALE_TICKS = 3;

    private final Creature creature;
    private final Layer layer;
    private int lastAge = Integer.MIN_VALUE;
    private int stale;
    private float lastDistance = -1f;
    private float gain;
    private float doppler = 1f;
    private float pitchNow = 1f;

    public FlyBuzz(Creature creature, Layer layer) {
        super(FlySounds.BUZZ, SoundSource.NEUTRAL,
                RandomSource.create(creature.noiseSeed + layer.ordinal()));
        this.creature = creature;
        this.layer = layer;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.001f;
        this.pitch = 1f;
        this.relative = false;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        this.x = creature.x;
        this.y = creature.y;
        this.z = creature.z;
    }

    Layer layer() {
        return layer;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        FlyState state = creature.flight;
        if (mc.level == null || mc.player == null || creature.removed || state == null) {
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
        float distance = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > STOP_DISTANCE) {
            stop();
            return;
        }

        // Doppler: velocidad radial (bloques por segundo, negativa si se acerca) -> tono.
        float radial = lastDistance < 0f ? 0f : (distance - lastDistance) * 20f;
        lastDistance = distance;
        float dopplerTarget = Mth.clamp(1f - radial / DOPPLER_SPEED, 0.82f, 1.22f);
        doppler += (dopplerTarget - doppler) * PITCH_EASE;

        float phaseGain = phaseGain(state.phase);
        float speed = Mth.sqrt(state.velocity[0] * state.velocity[0] + state.velocity[1] * state.velocity[1]
                + state.velocity[2] * state.velocity[2]);
        float proximity = 1f - smoothstep(PROX_NEAR, PROX_FAR, distance);
        boolean proximityOn = ClientConfig.FLY_PROXIMITY_SOUND.get();

        float target;
        if (layer == Layer.NEAR) {
            target = proximityOn ? phaseGain * NEAR_LAYER_GAIN * proximity * (float) Math.sqrt(proximity) : 0f;
        } else {
            target = phaseGain * (1f + (proximityOn ? PROX_BOOST * proximity : 0f));
        }
        // Temblor lento propio de cada mosca.
        float wobble = 1f + 0.12f * Noise.smooth(creature.noiseSeed + 3L, creature.age * 0.07f);
        float nearField = 1f - smoothstep(FADE_FROM, FADE_TO, distance);
        float sizeGain = 0.7f + 0.3f * (creature.size / SIZE_REFERENCE);
        gain += (target * wobble - gain) * GAIN_EASE;
        if (phaseGain <= 0f && gain < SILENT) {
            stop();
            return;
        }
        this.volume = (float) (ClientConfig.FLY_SOUND_VOLUME.get() * gain * nearField * sizeGain);

        // Tono: mas agudo al acelerar y al huir, algo mas grave las grandes, con deriva propia y Doppler.
        float speedPitch = 0.92f + 0.30f * Mth.clamp(speed / SPEED_REFERENCE, 0f, 1f);
        float sizePitch = 1f + (SIZE_REFERENCE - creature.size) * 1.5f;
        float drift = 1f + 0.03f * Noise.smooth(creature.noiseSeed + 5L, creature.age * 0.11f);
        float pitchTarget = speedPitch * (state.phase == FlyState.Phase.FLEEING ? 1.12f : 1f) * sizePitch * drift * doppler;
        pitchNow += (pitchTarget - pitchNow) * PITCH_EASE;
        this.pitch = Mth.clamp(pitchNow, 0.5f, 2f);
    }

    /** Cuanto suena en cada fase (0 = posada o caminando: la instancia se apaga). */
    private static float phaseGain(FlyState.Phase phase) {
        return switch (phase) {
            case FLYING, ORBITING -> 0.20f;
            case FLEEING -> 0.32f;
            case TAKEOFF -> 0.26f;
            case LANDING -> 0.14f;
            default -> 0f;
        };
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /** Tamano (bloques) y velocidad (bloques por tick) de referencia para el tono. */
    private static final float SIZE_REFERENCE = 0.17f;
    private static final float SPEED_REFERENCE = 0.10f;
}
