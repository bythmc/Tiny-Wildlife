package com.tinywildlife.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tinywildlife.creature.Creature;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/**
 * Escribe quads en el buffer sin crear objetos por vertice: aplica la matriz de la camara a mano.
 * Las posiciones llegan relativas a la camara, que es como las espera esa matriz.
 */
final class Emitter {
    private VertexConsumer consumer;
    private float m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32;

    static final int ZONE_HEAD = 0;
    static final int ZONE_THORAX = 1;
    static final int ZONE_ABDOMEN = 2;
    static final int ZONE_LEGS = 3;

    /** Mosca: tinte por zona y tornasol del individuo (null si no los tiene); baseRed/Green/Blue es el color de la zona actual. */
    private float[] zoneTint;
    private float[] sheenColor;
    private float sheenStrength;
    private int baseRed;
    private int baseGreen;
    private int baseBlue;

    private int light;
    private int red;
    private int green;
    private int blue;
    private int savedRed;
    private int savedGreen;
    private int savedBlue;
    private float normalX;
    private float normalY;
    private float normalZ;
    private float shade = 1f;
    private int alpha = 255;

    void begin(VertexConsumer target, Matrix4f pose) {
        consumer = target;
        m00 = pose.m00();
        m01 = pose.m01();
        m02 = pose.m02();
        m10 = pose.m10();
        m11 = pose.m11();
        m12 = pose.m12();
        m20 = pose.m20();
        m21 = pose.m21();
        m22 = pose.m22();
        m30 = pose.m30();
        m31 = pose.m31();
        m32 = pose.m32();
    }

    /**
     * La normal apunta del individuo hacia la camara: todos sus quads se iluminan igual y ninguna cara
     * queda oscura por mirar "al reves", que es lo que pasaria con una normal fija en superficies de doble cara.
     */
    void setCreature(Creature c, float ox, float oy, float oz, float dist) {
        setPlain(c.light, Math.round(c.red * 255f), Math.round(c.green * 255f), Math.round(c.blue * 255f),
                ox, oy, oz, dist);
        zoneTint = c.zoneTint;
        sheenColor = c.sheenTint;
        sheenStrength = c.sheenStrength;
        baseRed = red;
        baseGreen = green;
        baseBlue = blue;
    }

    /** Pasa al color de una zona del cuerpo (ZONE_*); sin tinte por zona queda el tinte base. */
    void useZone(int zone) {
        if (zoneTint == null) {
            return;
        }
        baseRed = Math.round(zoneTint[zone * 3] * 255f);
        baseGreen = Math.round(zoneTint[zone * 3 + 1] * 255f);
        baseBlue = Math.round(zoneTint[zone * 3 + 2] * 255f);
        red = baseRed;
        green = baseGreen;
        blue = baseBlue;
    }

    /** Tornasol: mezcla el color de la zona hacia el del tornasol; amount de 0 (de frente) a 1 (de canto). */
    void setSheen(float amount) {
        if (sheenColor == null) {
            return;
        }
        float t = Math.min(1f, amount * sheenStrength);
        red = Math.round(baseRed + (sheenColor[0] * 255f - baseRed) * t);
        green = Math.round(baseGreen + (sheenColor[1] * 255f - baseGreen) * t);
        blue = Math.round(baseBlue + (sheenColor[2] * 255f - baseBlue) * t);
    }

    /** Color fijo para lo que sigue (alas), hasta la proxima setCreature o setPlain. */
    void setColor(int r, int g, int b) {
        red = r;
        green = g;
        blue = b;
    }

    /** Para objetos que no son entidades (las telaranas): luz y color propios; la normal mira a la camara. */
    void setPlain(int packedLight, int r, int g, int b, float ox, float oy, float oz, float dist) {
        zoneTint = null;
        sheenColor = null;
        light = packedLight;
        alpha = 255;
        red = r;
        green = g;
        blue = b;
        float inv = dist > 1e-4f ? 1f / dist : 0f;
        float nx = -ox * inv;
        float ny = -oy * inv;
        float nz = -oz * inv;
        normalX = m00 * nx + m10 * ny + m20 * nz;
        normalY = m01 * nx + m11 * ny + m21 * nz;
        normalZ = m02 * nx + m12 * ny + m22 * nz;
    }

    /** Color rojizo fijo (ojos de mosca) hasta restoreCreature(); guarda el tinte actual. */
    void setEyeColor() {
        setEyeColor(215, 55, 35);
    }

    /** Color fijo de ojo (0 a 255) hasta restoreCreature(); guarda el tinte actual. */
    void setEyeColor(int r, int g, int b) {
        savedRed = red;
        savedGreen = green;
        savedBlue = blue;
        red = r;
        green = g;
        blue = b;
    }

    /** Blanco puro (el destello del ojo) hasta restoreCreature(); guarda el color actual. */
    void setGlintColor() {
        savedRed = red;
        savedGreen = green;
        savedBlue = blue;
        red = 255;
        green = 255;
        blue = 255;
    }

    void restoreCreature() {
        red = savedRed;
        green = savedGreen;
        blue = savedBlue;
    }

    /** Luz empaquetada de lo que sigue (la linterna usa LightTexture.FULL_BRIGHT); vuelve a la propia con setCreature o setPlain. */
    void setLight(int packedLight) {
        light = packedLight;
    }

    /** Opacidad (0 a 255) de lo que sigue; vuelve a 255 con la proxima setCreature o setPlain. */
    void setAlpha(int value) {
        alpha = value;
    }

    /** Cuatro esquinas (x, y, z) en orden: (u0,v0), (u1,v0), (u1,v1), (u0,v1). */
    void quad(float[] p, AtlasRects.Rect uv) {
        quad(p, uv, 1f);
    }

    /** Igual, con un oscurecido fijo por cara: da volumen al cuerpo sin depender de la luz del juego. */
    void quad(float[] p, AtlasRects.Rect uv, float faceShade) {
        shade = faceShade;
        vertex(p[0], p[1], p[2], uv.u0(), uv.v0());
        vertex(p[3], p[4], p[5], uv.u1(), uv.v0());
        vertex(p[6], p[7], p[8], uv.u1(), uv.v1());
        vertex(p[9], p[10], p[11], uv.u0(), uv.v1());
    }

    /** El mismo quad visto por el reves: mismas esquinas y mismo uv, pero con los vertices en el otro sentido. */
    void quadBack(float[] p, AtlasRects.Rect uv, float faceShade) {
        shade = faceShade;
        vertex(p[0], p[1], p[2], uv.u0(), uv.v0());
        vertex(p[9], p[10], p[11], uv.u0(), uv.v1());
        vertex(p[6], p[7], p[8], uv.u1(), uv.v1());
        vertex(p[3], p[4], p[5], uv.u1(), uv.v0());
    }

    /** Cuatro esquinas con su uv propio (u0, v0, u1, v1, ...): para las tapas, que no son rectangulares. */
    void quadUv(float[] p, float[] uv, float faceShade) {
        shade = faceShade;
        vertex(p[0], p[1], p[2], uv[0], uv[1]);
        vertex(p[3], p[4], p[5], uv[2], uv[3]);
        vertex(p[6], p[7], p[8], uv[4], uv[5]);
        vertex(p[9], p[10], p[11], uv[6], uv[7]);
    }

    /**
     * Cuatro esquinas en sentido antihorario visto desde arriba (por si el tipo de dibujo descarta caras).
     * La textura de sombra es simetrica, asi que el uv es fijo; la fuerza la da su propio alfa.
     */
    void shadowQuad(float[] p) {
        shadowQuad(p, 255);
    }

    /** La sombra con su opacidad (0 a 255): mas tenue cuanto mas alto esta quien la proyecta. */
    void shadowQuad(float[] p, int alpha) {
        shadowVertex(p[0], p[1], p[2], 0f, 0f, alpha);
        shadowVertex(p[3], p[4], p[5], 0f, 1f, alpha);
        shadowVertex(p[6], p[7], p[8], 1f, 1f, alpha);
        shadowVertex(p[9], p[10], p[11], 1f, 0f, alpha);
    }

    private void shadowVertex(float x, float y, float z, float u, float v, int alpha) {
        float tx = m00 * x + m10 * y + m20 * z + m30;
        float ty = m01 * x + m11 * y + m21 * z + m31;
        float tz = m02 * x + m12 * y + m22 * z + m32;
        consumer.vertex(tx, ty, tz)
                .color(255, 255, 255, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(0f, 1f, 0f)
                .endVertex();
    }

    private void vertex(float x, float y, float z, float u, float v) {
        float tx = m00 * x + m10 * y + m20 * z + m30;
        float ty = m01 * x + m11 * y + m21 * z + m31;
        float tz = m02 * x + m12 * y + m22 * z + m32;
        consumer.vertex(tx, ty, tz)
                .color(Math.round(red * shade), Math.round(green * shade), Math.round(blue * shade), alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(normalX, normalY, normalZ)
                .endVertex();
    }
}
