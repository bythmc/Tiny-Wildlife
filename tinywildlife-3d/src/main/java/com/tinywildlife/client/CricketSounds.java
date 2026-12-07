package com.tinywildlife.client;

import com.tinywildlife.TinyWildlife;
import com.tinywildlife.config.ClientConfig;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.HopperState;
import com.tinywildlife.creature.Noise;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Sonidos de los saltadores (grillo y saltamontes). Eventos propios (sin registro: mod solo de cliente), definidos en sounds.json;
 * cada especie elige su juego con `hopper.sounds`. El canto (solo del grillo) es una instancia en bucle por individuo (CricketSong)
 * con un tope de MAX_SONGS a la vez; el salto, el aterrizaje y la crepitacion de las alas son disparos sueltos que solo suenan cerca
 * del jugador y, como mucho, MAX_PER_TICK por tick de juego. El volumen general es el de la config del grillo.
 */
public final class CricketSounds {
    /** Canto en bucle: la grabacion de un trino de tres chirridos (HopperState.CHIRP_TICKS), que se repite sin costura. */
    public static final SoundEvent SONG = event("cricket.song");
    public static final SoundEvent JUMP = event("cricket.jump");
    public static final SoundEvent LAND = event("cricket.land");

    /** Un juego de disparos sueltos. wings es null si la especie no abre alas. */
    public record Set(SoundEvent jump, SoundEvent land, SoundEvent wings) {
    }

    private static final Set CRICKET = new Set(JUMP, LAND, null);
    private static final Set GRASSHOPPER = new Set(event("grasshopper.jump"), event("grasshopper.land"), event("grasshopper.wings"));
    private static final Set CAVE_CRICKET = new Set(event("cave_cricket.jump"), event("cave_cricket.land"), null);

    /** El juego de una especie (nombre ya validado al cargar: SpeciesDef.HOPPER_SOUND_SETS). */
    public static Set set(String name) {
        return switch (name) {
            case "grasshopper" -> GRASSHOPPER;
            case "cave_cricket" -> CAVE_CRICKET;
            default -> CRICKET;
        };
    }

    /** Cantos a la vez: los primeros que lo piden; el resto canta sin sonido. */
    private static final int MAX_SONGS = 8;
    private static final double HEAR_DISTANCE = 16.0;
    private static final int MAX_PER_TICK = 4;
    /** Tamano (bloques) de referencia para el tono y el volumen. */
    static final float SIZE_REFERENCE = 0.22f;
    private static final float SIZE_PITCH = 1.5f;
    /** Desvio de tono propio de cada grillo (fraccion). */
    private static final float INDIVIDUAL_PITCH = 0.08f;

    private static final List<CricketSong> ACTIVE = new ArrayList<>();
    private static long pruneStamp = Long.MIN_VALUE;
    private static long stamp = Long.MIN_VALUE;
    private static int budget;

    private CricketSounds() {
    }

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(TinyWildlife.MOD_ID, name));
    }

    /** Disparo suelto: volumen (0 a 1) y tono; el volumen se multiplica por el tamano del individuo. */
    public static void play(Creature c, SoundEvent sound, float volume, float pitch) {
        double master = ClientConfig.CRICKET_SOUND_VOLUME.get();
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
        level.playLocalSound(c.x, c.y, c.z, sound, SoundSource.NEUTRAL,
                (float) (volume * master * (0.7f + 0.3f * c.size / SIZE_REFERENCE)), pitch * sizePitch(c), false);
    }

    /** Mas chico, mas agudo. */
    static float sizePitch(Creature c) {
        return 1f + (SIZE_REFERENCE - c.size) * SIZE_PITCH;
    }

    /**
     * Tono (y velocidad) del bucle del canto de este grillo: por tamano y un desvio propio fijo. Es constante durante el canto para
     * que los chirridos del sonido y los de la animacion (HopperState.songRate) no se vayan desfasando.
     */
    public static float songRate(Creature c) {
        return Mth.clamp(sizePitch(c) * (1f + INDIVIDUAL_PITCH * Noise.smooth(c.noiseSeed + 17L, 0.5f)), 0.5f, 2f);
    }

    /**
     * Arranca (o deja seguir) el canto de un grillo que canta; se llama una vez por tick. La instancia se apaga sola al callarse
     * (con un fade), desaparecer o alejarse. Con MAX_SONGS en marcha, los demas no suenan.
     */
    public static void updateSong(Creature c, HopperState s) {
        if (!s.singing || ClientConfig.CRICKET_SOUND_VOLUME.get() <= 0.0) {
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
        if (distance > CricketSong.STOP_DISTANCE - 2f) {
            return;
        }
        long now = level.getGameTime();
        if (now != pruneStamp) {
            pruneStamp = now;
            ACTIVE.removeIf(CricketSong::isStopped);
        }
        if ((s.song == null || s.song.isStopped()) && ACTIVE.size() < MAX_SONGS) {
            CricketSong song = new CricketSong(c);
            s.song = song;
            ACTIVE.add(song);
            mc.getSoundManager().play(song);
        }
    }
}
