package com.tinywildlife.creature;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Lo que las entidades "perciben" del jugador. Se actualiza una vez por tick y se reutiliza. */
public final class PlayerSense {
    /** Debajo de esto el jugador cuenta como quieto; caminar son unos 0.2 bloques por tick. */
    public static final float STILL_SPEED = 0.02f;
    /** Suaviza el cambio de velocidad para que un frenazo suelto no dispare reacciones. */
    private static final float VELOCITY_SMOOTHING = 0.3f;

    public double x;
    public double y;
    public double z;
    public float vx;
    public float vz;
    public float speed;
    public int stillTicks;
    public boolean crouching;
    public float lookX;
    public float lookZ;
    public Vec3 eye = Vec3.ZERO;

    public void update(LocalPlayer player) {
        x = player.getX();
        y = player.getY();
        z = player.getZ();
        float stepX = (float) (x - player.xo);
        float stepZ = (float) (z - player.zo);
        vx += (stepX - vx) * VELOCITY_SMOOTHING;
        vz += (stepZ - vz) * VELOCITY_SMOOTHING;
        speed = Mth.sqrt(vx * vx + vz * vz);
        stillTicks = speed < STILL_SPEED ? stillTicks + 1 : 0;
        crouching = player.isCrouching();
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        lookX = -Mth.sin(yaw);
        lookZ = Mth.cos(yaw);
        eye = player.getEyePosition();
    }
}
