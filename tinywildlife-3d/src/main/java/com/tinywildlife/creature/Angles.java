package com.tinywildlife.creature;

public final class Angles {
    public static final float PI = (float) Math.PI;
    public static final float TAU = PI * 2f;
    public static final float HALF_PI = PI / 2f;

    private Angles() {
    }

    public static float wrap(float radians) {
        while (radians > PI) {
            radians -= TAU;
        }
        while (radians < -PI) {
            radians += TAU;
        }
        return radians;
    }
}
