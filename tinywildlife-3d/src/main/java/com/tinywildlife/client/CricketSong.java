package com.tinywildlife.client;

import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.HopperState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Canto continuo de un grillo: una instancia en bucle que sigue al grillo y cambia de volumen y tono cada tick. El bucle es la
 * grabacion de un trino de tres chirridos (HopperState.CHIRP_TICKS de largo) y arranca junto con el canto, asi que sus chirridos
 * caen donde la animacion hace vibrar los elitros (HopperState.pulseEnvelope); el tono es constante (HopperState.songRate) para
 * que no se desfasen. Al callarse el grillo (jugador cerca, lluvia, huida) el volumen baja con un fade y la instancia se apaga sola;
 * tambien al desaparecer o alejarse.
 */
public final class CricketSong extends AbstractTickableSoundInstance {
    /** Distancia a partir de la cual se corta; el volumen propio llega a cero en FADE_TO (el motor atenua aparte, lineal hasta 16). */
    static final float STOP_DISTANCE = 15f;
    private static final float FADE_FROM = 4f;
    private static final float FADE_TO = 14f;
    private static final float FADE_IN = 0.5f;
    private static final float FADE_OUT = 0.15f;
    private static final float SILENT = 0.01f;
    private static final int STALE_TICKS = 3;

    private final Creature creature;
    private int lastAge = Integer.MIN_VALUE;
    private int stale;
    private float gain;

    public CricketSong(Creature creature) {
        super(CricketSounds.SONG, SoundSource.NEUTRAL, RandomSource.create(creature.noiseSeed));
        this.creature = creature;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.001f;
        this.pitch = creature.hopState.songRate;
        this.relative = false;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        this.x = creature.x;
        this.y = creature.y;
        this.z = creature.z;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        HopperState state = creature.hopState;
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

        float target = state.singing ? 1f : 0f;
        gain += (target - gain) * (state.singing ? FADE_IN : FADE_OUT);
        if (!state.singing && gain < SILENT) {
            stop();
            return;
        }
        float nearField = 1f - smoothstep(FADE_FROM, FADE_TO, distance);
        float sizeGain = 0.7f + 0.3f * (creature.size / CricketSounds.SIZE_REFERENCE);
        this.volume = (float) (ClientConfig.CRICKET_SOUND_VOLUME.get() * gain * nearField * sizeGain);
        this.pitch = Mth.clamp(state.songRate, 0.5f, 2f);
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
