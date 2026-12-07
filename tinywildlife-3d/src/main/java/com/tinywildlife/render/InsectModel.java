package com.tinywildlife.render;

import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.Angles;
import com.tinywildlife.creature.Creature;
import com.tinywildlife.creature.InsectAnatomy;
import com.tinywildlife.creature.Noise;
import com.tinywildlife.creature.Surfaces;
import net.minecraft.util.Mth;

/**
 * Base de los insectos de cuerpo articulado (mosca, grillo): tres cuerpos torneados (cabeza, torax y abdomen, con pivotes en el torax),
 * patas de cintas que miran a la camara con rodilla por cinematica inversa, ojos elipsoidales con brillo y sombra. De cada cuerpo se
 * dibujan solo las caras que miran a la camara. Todo se arma sobre el marco del cuerpo (adelante, derecha, arriba) y no sobre el
 * eje vertical del mundo, asi la misma malla sirve en el suelo, en una pared o en un techo.
 *
 * Cada especie aporta su anatomia (InsectAnatomy: perfiles, pivotes, ojos) y su atlas (InsectAtlas) y dibuja lo propio (alas, antenas,
 * elitros, patas) en draw(). Esta clase fija la pose, el cuerpo, los ojos, las cintas y la sombra. La geometria (torneado, tapas, cintas,
 * rodilla) sigue la de SpiderModel, que no se toco.
 * El origen del dibujo es (ox, oy, oz): el centro del torax si la especie guarda ahi su posicion (la mosca) o el punto de contacto
 * (el grillo, como las aranas); contactOrigin() lo dice y pose() sube el cuerpo a su altura de apoyo.
 */
abstract class InsectModel {
    static final int LOD_FULL = 0;
    static final int LOD_SIMPLE = 1;
    static final int LOD_BODY_ONLY = 2;

    // Oscurecido por cara, igual que en las aranas: medido contra el "arriba" del cuerpo, no contra el del mundo.
    static final float SHADE_SIDE = 0.82f;
    static final float SHADE_RANGE = 0.18f;
    static final float SHADE_MIN = 0.6f;
    static final float CAP_SHADE = 0.85f;
    /** Ojo: mas oscuro mirando arriba (degrade), mas claro hacia abajo. */
    static final float EYE_SHADE_BASE = 0.80f;
    static final float EYE_SHADE_RANGE = 0.35f;
    static final float EYE_SHADE_MIN = 0.45f;

    static final float[] SECTOR_SIN = new float[Anatomy.SECTORS];
    static final float[] SECTOR_COS = new float[Anatomy.SECTORS];

    static {
        for (int k = 0; k < Anatomy.SECTORS; k++) {
            float angle = k * Angles.TAU / Anatomy.SECTORS;
            SECTOR_SIN[k] = Mth.sin(angle);
            SECTOR_COS[k] = Mth.cos(angle);
        }
    }

    /**
     * Grosor minimo en pantalla: ~2 px de ancho total con 1080p y 70 grados, por bloque de distancia. Se ensancha como mucho
     * 2.5 veces. Vale para las patas y para el cuerpo (el medio ancho mayor es el de la cabeza, ~0.14 S).
     */
    static final float MIN_HALF_WIDTH_PER_BLOCK = 0.0012f;
    static final float MAX_WIDENING = 2.5f;
    static final float WIDEST_BODY_HALF = 0.17f;

    static final float SHADOW_LIFT = 0.004f;
    /** Red de seguridad: si un pie quedo mas lejos que la pata, se acerca a la cadera en vez de estirar la pata. */
    static final float MAX_VISIBLE_REACH = 0.98f;

    /** Mas alto que esto sobre el suelo, la sombra no se dibuja (en bloques). */
    static final float SHADOW_MAX_HEIGHT = 6f;

    /** Asentamiento al aterrizar: cuanto baja el cuerpo (fraccion de la altura de posada) en el primer tick. */
    static final float LAND_SQUASH_DEPTH = 0.4f;
    /** Sombra: a SHADOW_MAX_HEIGHT queda de este tamano (fraccion) y de esta opacidad (0 a 255). */
    static final float SHADOW_MIN_SCALE = 0.4f;
    static final int SHADOW_MIN_ALPHA = 60;

    /** Agachada antes de despegar: cuanto baja el cuerpo (fraccion de la altura de posada). */
    static final float CROUCH_DEPTH = 0.35f;
    /** Zumbido del cuerpo en vuelo: amplitud (S) y velocidad angular (rad por tick). */
    static final float BUZZ_AMPLITUDE = 0.012f;
    static final float BUZZ_RATE = 4.4f;

    static final float BREATH_AMPLITUDE = 0.008f;
    static final float BREATH_RATE = 0.12f;
    static final float POSTURE_NOISE_PITCH = 0.03f;
    static final float POSTURE_NOISE_RATE = 0.1f;

    final float[] quad = new float[12];
    final float[] ringPoints = new float[Anatomy.RING_COUNT * Anatomy.SECTORS * 3];
    final float[] ringCenters = new float[Anatomy.RING_COUNT * 3];
    final float[] capUv = new float[8];
    final float[] knee = new float[3];
    // Ejes: adelante (0-2), derecha (3-5) y arriba (6-8). "base" es el del cuerpo y el del torax; las otras dos, las de cada parte.
    final float[] base = new float[9];
    final float[] headAxes = new float[9];
    final float[] abdAxes = new float[9];
    // Centro del torax (relativo a la camara) y ensanchado de lejos del cuerpo: los fija pose().
    float cx;
    float cy;
    float cz;
    float inflate;
    /** Tornasol activo en los cuerpos torneados (no en los ojos) y sombreado de ojo (mas oscuro arriba). */
    boolean sheenOn;
    boolean eyeShading;
    /** LOD solo cuerpo: anillos de a dos (la mitad de caras), sin tapas, sin destellos. */
    boolean farLod;
    int ringStep = 1;
    // Posicion del cuerpo en el mundo, interpolada: sirve para pasar los pies (en el mundo) a relativos a la camara.
    double worldX;
    double worldY;
    double worldZ;

    final InsectAnatomy anatomy;
    final InsectAtlas atlas;
    final InsectAnatomy.Eye eyeSpec;
    final Anatomy.Lathe eyeLathe;
    final AtlasRects.Skin eyeSkin;

    InsectModel(InsectAnatomy anatomy, InsectAtlas atlas) {
        this.anatomy = anatomy;
        this.atlas = atlas;
        this.eyeSpec = anatomy.eye();
        this.eyeLathe = new Anatomy.Lathe(2f * eyeSpec.halfLength(), mul(EYE_T, eyeSpec.halfLength()),
                mul(EYE_R, eyeSpec.halfWidth()), mul(EYE_R, eyeSpec.halfHeight()), mul(EYE_R, eyeSpec.halfHeight()));
        this.eyeSkin = buildEyeSkin(atlas.eye());
    }

    /** Cuerpo y patas (y lo propio de la especie, como antenas o elitros). (ox, oy, oz): origen del dibujo, relativo a la camara. */
    abstract void draw(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod);

    /** Lote translucido (alas). Las especies sin alas no dibujan nada. */
    void drawWings(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist, int lod) {
    }

    boolean hasWings() {
        return false;
    }

    /** Lote aditivo de halos (luciernaga). Las especies sin luz no dibujan nada. */
    boolean hasHalos() {
        return false;
    }

    /** Una vez por cuadro, antes del lote de halos (lee la config). */
    void prepareHalos() {
    }

    /** Intensidad del halo de c (0 = sin halo): sirve para elegir los que se dibujan. */
    float haloIntensity(Creature c, float partialTick) {
        return 0f;
    }

    void drawHalo(Emitter em, Creature c, float partialTick, float ox, float oy, float oz, float dist) {
    }

    /** true si la posicion de la criatura es el punto de contacto con la superficie; false si es el centro del torax. */
    boolean contactOrigin() {
        return false;
    }

    /** Medio ancho mayor del cuerpo en S: fija cuanto se ensancha de lejos para no desaparecer. */
    float widestBodyHalf() {
        return WIDEST_BODY_HALF;
    }

    float tiltPitch(Creature c, float partialTick) {
        return 0f;
    }

    float tiltRoll(Creature c, float partialTick) {
        return 0f;
    }

    float crouch(Creature c, float partialTick) {
        return 0f;
    }

    /** Punto de brillo del ojo: posicion (fraccion del radio del ojo en cada eje), tamano y minimo en pantalla. */
    static final float GLINT_FWD = 0.25f;
    static final float GLINT_UP = 0.70f;
    static final float GLINT_OUT = 0.50f;
    /** Diametro del brillo = esta fraccion del diametro del ojo (alto). */
    static final float GLINT_EYE_FRACTION = 0.125f;
    static final float GLINT_MIN_HALF_PER_BLOCK = 0.0004f;
    static final float GLINT_MIN_FACING = 0.2f;
    static final float[] EYE_T = {1f, 0.7f, 0f, -0.7f, -1f};
    static final float[] EYE_R = {0.25f, 0.72f, 1f, 0.72f, 0.25f};

    static float[] mul(float[] a, float f) {
        float[] r = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            r[i] = a[i] * f;
        }
        return r;
    }

    static AtlasRects.Skin buildEyeSkin(AtlasRects.Rect eye) {
        AtlasRects.Rect[][] cells = new AtlasRects.Rect[Anatomy.RING_COUNT - 1][Anatomy.SECTORS];
        for (AtlasRects.Rect[] row : cells) {
            java.util.Arrays.fill(row, eye);
        }
        return new AtlasRects.Skin(cells);
    }

    /**
     * Distancia en bloques del cuerpo al suelo de abajo si no esta apoyado, o NaN si esta apoyado (la sombra va pegada al cuerpo).
     * Por defecto es la de la mosca: apoyada con mas de la mitad de apoyo, y si no, la altura sobre el suelo de su vuelo
     * (infinito, es decir sin sombra, si no vuela).
     */
    float shadowDrop(Creature c, float partialTick, float blend) {
        if (blend > 0.5f) {
            return Float.NaN;
        }
        if (c.flight == null) {
            return Float.POSITIVE_INFINITY;
        }
        double bodyY = Mth.lerp((double) partialTick, c.prevY, c.y);
        return (float) (bodyY - c.flight.groundY);
    }

    /**
     * La sombra va sobre la superficie: posada, justo bajo el cuerpo (con la normal de esa superficie); en vuelo, en el suelo de abajo,
     * y no se dibuja si esta muy lejos. (sx, sy, sz): centro del cuerpo relativo a la camara.
     */
    void drawShadow(Emitter em, Creature c, float partialTick, float sx, float sy, float sz) {
        float s = c.size;
        Anatomy.Shadow shadow = c.species.anatomy().shadow();
        float blend = Mth.lerp(partialTick, c.prevSurfaceBlend, c.surfaceBlend);
        float drop = shadowDrop(c, partialTick, blend);
        boolean grounded = Float.isNaN(drop);
        int normalIndex = grounded ? c.normal : Surfaces.UP;
        float nx = Surfaces.NX[normalIndex];
        float ny = Surfaces.NY[normalIndex];
        float nz = Surfaces.NZ[normalIndex];
        float contactX = sx;
        float contactY = sy;
        float contactZ = sz;
        float height = 0f;
        if (grounded) {
            if (!contactOrigin()) {
                float stance = c.species.anatomy().stanceHeight() * s;
                contactX -= nx * stance;
                contactY -= ny * stance;
                contactZ -= nz * stance;
            }
        } else {
            if (drop > SHADOW_MAX_HEIGHT || drop < 0f) {
                return;
            }
            contactY -= drop;
            height = drop / SHADOW_MAX_HEIGHT;
        }
        float fx = c.forward[0];
        float fy = c.forward[1];
        float fz = c.forward[2];
        // derecha = adelante x normal
        float rx = fy * nz - fz * ny;
        float ry = fz * nx - fx * nz;
        float rz = fx * ny - fy * nx;

        float px = contactX + fx * s * shadow.offset() + nx * SHADOW_LIFT;
        float py = contactY + fy * s * shadow.offset() + ny * SHADOW_LIFT;
        float pz = contactZ + fz * s * shadow.offset() + nz * SHADOW_LIFT;
        // Mas alto, mas chica y mas tenue.
        float shrink = Mth.lerp(height, 1f, SHADOW_MIN_SCALE);
        float hl = s * shadow.halfLength() * shrink;
        float hw = s * shadow.halfWidth() * shrink;
        // delante-izquierda, atras-izquierda, atras-derecha, delante-derecha: antihorario visto desde la normal
        quad[0] = px + fx * hl - rx * hw;
        quad[1] = py + fy * hl - ry * hw;
        quad[2] = pz + fz * hl - rz * hw;
        quad[3] = px - fx * hl - rx * hw;
        quad[4] = py - fy * hl - ry * hw;
        quad[5] = pz - fz * hl - rz * hw;
        quad[6] = px - fx * hl + rx * hw;
        quad[7] = py - fy * hl + ry * hw;
        quad[8] = pz - fz * hl + rz * hw;
        quad[9] = px + fx * hl + rx * hw;
        quad[10] = py + fy * hl + ry * hw;
        quad[11] = pz + fz * hl + rz * hw;
        em.shadowQuad(quad, Math.round(Mth.lerp(height, 255f, SHADOW_MIN_ALPHA)));
    }

    /** Marco del cuerpo y de las partes articuladas, centro del torax y ensanchado de lejos. */
    void pose(Creature c, float partialTick, float ox, float oy, float oz, float dist) {
        final float s = c.size;
        baseFrame(c, partialTick);
        applyTilt(tiltPitch(c, partialTick), tiltRoll(c, partialTick));
        float time = c.age + partialTick;
        float breath = s * BREATH_AMPLITUDE * Noise.smooth(c.noiseSeed, time * BREATH_RATE);
        // Al aterrizar el cuerpo se asienta: baja de golpe y se recupera en LAND_SQUASH_TICKS.
        float settle = c.landTicks > 0 ? Math.min(1f, (c.landTicks - partialTick) / Creature.LAND_SQUASH_TICKS) : 0f;
        settle = Math.max(0f, settle);
        float crouch = crouch(c, partialTick);
        float buzz = (1f - Mth.lerp(partialTick, c.prevSurfaceBlend, c.surfaceBlend)) * s * BUZZ_AMPLITUDE
                * Mth.sin(time * BUZZ_RATE);
        float lift = breath + buzz - c.species.anatomy().stanceHeight() * s
                * (LAND_SQUASH_DEPTH * settle * settle + CROUCH_DEPTH * crouch);
        if (contactOrigin()) {
            lift += c.species.anatomy().stanceHeight() * s;
        }
        cx = ox + base[6] * lift;
        cy = oy + base[7] * lift;
        cz = oz + base[8] * lift;
        worldX = Mth.lerp((double) partialTick, c.prevX, c.x);
        worldY = Mth.lerp((double) partialTick, c.prevY, c.y);
        worldZ = Mth.lerp((double) partialTick, c.prevZ, c.z);

        float headYaw = Mth.lerp(partialTick, c.prevHeadYaw, c.headYaw);
        float headPitch = Mth.lerp(partialTick, c.prevHeadPitch, c.headPitch)
                + POSTURE_NOISE_PITCH * Noise.smooth(c.noiseSeed + 101L, time * POSTURE_NOISE_RATE);
        float abdomenYaw = Mth.lerp(partialTick, c.prevAbdomenYaw, c.abdomenYaw);
        // En el abdomen el eje "adelante" apunta hacia el torax: para subirlo hay que bajar ese extremo.
        float abdomenPitch = Mth.lerp(partialTick, c.prevAbdomenPitch, c.abdomenPitch)
                + POSTURE_NOISE_PITCH * Noise.smooth(c.noiseSeed + 211L, time * POSTURE_NOISE_RATE);
        partFrame(headYaw, headPitch, headAxes);
        partFrame(abdomenYaw, -abdomenPitch, abdAxes);

        inflate = Mth.clamp(dist * MIN_HALF_WIDTH_PER_BLOCK / (s * widestBodyHalf()), 1f, MAX_WIDENING);
    }

    /** Marco del cuerpo interpolado entre ticks: adelante ortogonalizado contra "arriba", derecha = adelante x arriba. */
    void baseFrame(Creature c, float partialTick) {
        for (int i = 0; i < 3; i++) {
            base[i] = Mth.lerp(partialTick, c.prevVisualForward[i], c.visualForward[i]);
            base[6 + i] = Mth.lerp(partialTick, c.prevVisualUp[i], c.visualUp[i]);
        }
        normalize(base, 6);
        float dot = base[0] * base[6] + base[1] * base[7] + base[2] * base[8];
        base[0] -= base[6] * dot;
        base[1] -= base[7] * dot;
        base[2] -= base[8] * dot;
        normalize(base, 0);
        base[3] = base[1] * base[8] - base[2] * base[7];
        base[4] = base[2] * base[6] - base[0] * base[8];
        base[5] = base[0] * base[7] - base[1] * base[6];
    }

    /** Ejes de una parte: giro (yaw) alrededor del "arriba" del cuerpo y cabeceo (pitch, positivo = nariz arriba). */
    void partFrame(float yaw, float pitch, float[] out) {
        float cosYaw = Mth.cos(yaw);
        float sinYaw = Mth.sin(yaw);
        float cp = Mth.cos(pitch);
        float sp = Mth.sin(pitch);
        for (int i = 0; i < 3; i++) {
            float f1 = base[i] * cosYaw + base[3 + i] * sinYaw;
            float r1 = base[3 + i] * cosYaw - base[i] * sinYaw;
            out[i] = f1 * cp + base[6 + i] * sp;
            out[3 + i] = r1;
            out[6 + i] = base[6 + i] * cp - f1 * sp;
        }
    }

    /** Inclina el marco del cuerpo: cabeceo (nariz arriba si es positivo) alrededor de la derecha, y alabeo alrededor del adelante. */
    void applyTilt(float pitch, float roll) {
        if (Math.abs(pitch) < 1e-4f && Math.abs(roll) < 1e-4f) {
            return;
        }
        float cosPitch = Mth.cos(pitch);
        float sinPitch = Mth.sin(pitch);
        float cosRoll = Mth.cos(roll);
        float sinRoll = Mth.sin(roll);
        for (int i = 0; i < 3; i++) {
            float forward = base[i];
            float right = base[3 + i];
            float up = base[6 + i];
            float tiltedForward = forward * cosPitch + up * sinPitch;
            float tiltedUp = up * cosPitch - forward * sinPitch;
            base[i] = tiltedForward;
            // Alabeo positivo: el arriba se inclina hacia la derecha, el lado derecho baja.
            base[6 + i] = tiltedUp * cosRoll + right * sinRoll;
            base[3 + i] = right * cosRoll - tiltedUp * sinRoll;
        }
    }

    static void normalize(float[] v, int offset) {
        float len = Mth.sqrt(v[offset] * v[offset] + v[offset + 1] * v[offset + 1] + v[offset + 2] * v[offset + 2]);
        if (len > 1e-6f) {
            v[offset] /= len;
            v[offset + 1] /= len;
            v[offset + 2] /= len;
        }
    }

    void drawBody(Emitter em, float s, AtlasRects.Skin abdomenSkin) {
        sheenOn = true;
        // Torax: su centro es el del cuerpo.
        em.useZone(Emitter.ZONE_THORAX);
        drawLathe(em, s, cx, cy, cz, base, anatomy.thorax(), atlas.thorax(), -1, 0, null);
        // Tapas del torax (extremos abiertos): sellan el hueco entre torax, cabeza y abdomen.
        AtlasRects.Rect thoraxCap = atlas.thorax().cell(1, 2);
        int last = Anatomy.RING_COUNT - 1;
        if (!farLod) {
            drawCap(em, s, 0, 1, base, anatomy.thorax().up()[0], anatomy.thorax().down()[0], thoraxCap);
            drawCap(em, s, last, -1, base, anatomy.thorax().up()[last], anatomy.thorax().down()[last], thoraxCap);
        }

        // Cabeza: el pivote queda en el frente del torax y la cabeza crece hacia adelante.
        em.useZone(Emitter.ZONE_HEAD);
        float headHalf = s * anatomy.head().length() * 0.5f;
        float pivotX = cx + base[0] * s * anatomy.headPivot();
        float pivotY = cy + base[1] * s * anatomy.headPivot();
        float pivotZ = cz + base[2] * s * anatomy.headPivot();
        float hcx = pivotX + headAxes[0] * headHalf;
        float hcy = pivotY + headAxes[1] * headHalf;
        float hcz = pivotZ + headAxes[2] * headHalf;
        drawLathe(em, s, hcx, hcy, hcz, headAxes, anatomy.head(), atlas.head(), 0, 1, atlas.headFrontCap());
        drawEyes(em, s, hcx, hcy, hcz);

        // Abdomen: el pivote queda atras del torax y el abdomen cuelga hacia atras.
        em.useZone(Emitter.ZONE_ABDOMEN);
        float abdHalf = s * anatomy.abdomen().length() * 0.5f;
        pivotX = cx + base[0] * s * anatomy.abdomenPivot();
        pivotY = cy + base[1] * s * anatomy.abdomenPivot();
        pivotZ = cz + base[2] * s * anatomy.abdomenPivot();
        drawLathe(em, s, pivotX - abdAxes[0] * abdHalf, pivotY - abdAxes[1] * abdHalf, pivotZ - abdAxes[2] * abdHalf,
                abdAxes, anatomy.abdomen(), abdomenSkin, Anatomy.RING_COUNT - 1, -1,
                atlas.abdomenBackCap());
    }

    /** Ojos compuestos rojizos: dos elipsoides a los lados de la cabeza, con color propio (no toman el tinte del individuo). */
    void drawEyes(Emitter em, float s, float hx, float hy, float hz) {
        em.setEyeColor(eyeSpec.red(), eyeSpec.green(), eyeSpec.blue());
        sheenOn = false;
        eyeShading = true;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float off = eyeSpec.side() * s * side;
            float up = eyeSpec.up() * s;
            float fw = eyeSpec.fwd() * s;
            drawLathe(em, s, hx + headAxes[3] * off + headAxes[6] * up + headAxes[0] * fw,
                    hy + headAxes[4] * off + headAxes[7] * up + headAxes[1] * fw,
                    hz + headAxes[5] * off + headAxes[8] * up + headAxes[2] * fw,
                    headAxes, eyeLathe, eyeSkin, -1, 0, null);
        }
        eyeShading = false;
        em.restoreCreature();
        if (!farLod) {
            drawGlints(em, s, hx, hy, hz);
        }
        sheenOn = true;
    }

    /**
     * Un punto de brillo por ojo, arriba, afuera y adelante: un quad chico que mira a la camara, pegado a la superficie del ojo.
     * Solo se dibuja si ese punto da la cara a la camara (si no, se veria a traves de la cabeza).
     */
    void drawGlints(Emitter em, float s, float hx, float hy, float hz) {
        em.setGlintColor();
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1f : 1f;
            float off = eyeSpec.side() * s * side;
            float ex = hx + headAxes[3] * off + headAxes[6] * eyeSpec.up() * s + headAxes[0] * eyeSpec.fwd() * s;
            float ey = hy + headAxes[4] * off + headAxes[7] * eyeSpec.up() * s + headAxes[1] * eyeSpec.fwd() * s;
            float ez = hz + headAxes[5] * off + headAxes[8] * eyeSpec.up() * s + headAxes[2] * eyeSpec.fwd() * s;
            float fwd = GLINT_FWD * eyeSpec.halfLength() * s;
            float up = GLINT_UP * eyeSpec.halfHeight() * s;
            float out = GLINT_OUT * eyeSpec.halfWidth() * s * side;
            float gx = ex + headAxes[0] * fwd + headAxes[6] * up + headAxes[3] * out;
            float gy = ey + headAxes[1] * fwd + headAxes[7] * up + headAxes[4] * out;
            float gz = ez + headAxes[2] * fwd + headAxes[8] * up + headAxes[5] * out;
            float dist = Mth.sqrt(gx * gx + gy * gy + gz * gz);
            if (dist < 1e-6f) {
                continue;
            }
            float dx = gx / dist;
            float dy = gy / dist;
            float dz = gz / dist;
            // Normal de la superficie en ese punto, aprox. la direccion desde el centro del ojo; mira a la camara si apunta contra la vista.
            float nx = gx - ex;
            float ny = gy - ey;
            float nz = gz - ez;
            float nlen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
            if (nlen < 1e-9f || -(nx * dx + ny * dy + nz * dz) / nlen < GLINT_MIN_FACING) {
                continue;
            }
            // Ejes del quad perpendiculares a la vista (la camara esta en el origen).
            float rx = -dz;
            float rz = dx;
            float rlen = Mth.sqrt(rx * rx + rz * rz);
            if (rlen < 1e-3f) {
                rx = 1f;
                rz = 0f;
            } else {
                rx /= rlen;
                rz /= rlen;
            }
            float ux = dy * rz;
            float uy = dz * rx - dx * rz;
            float uz = -dy * rx;
            float half = Math.max(eyeSpec.halfHeight() * s * GLINT_EYE_FRACTION, dist * GLINT_MIN_HALF_PER_BLOCK);
            // Un poco hacia la camara para no pelear con la superficie.
            float px = gx - dx * half * 0.5f;
            float py = gy - dy * half * 0.5f;
            float pz = gz - dz * half * 0.5f;
            quad[0] = px - rx * half - ux * half;
            quad[1] = py - uy * half;
            quad[2] = pz - rz * half - uz * half;
            quad[3] = px + rx * half - ux * half;
            quad[4] = py - uy * half;
            quad[5] = pz + rz * half - uz * half;
            quad[6] = px + rx * half + ux * half;
            quad[7] = py + uy * half;
            quad[8] = pz + rz * half + uz * half;
            quad[9] = px - rx * half + ux * half;
            quad[10] = py + uy * half;
            quad[11] = pz - rz * half + uz * half;
            em.quad(quad, atlas.eyeGlint(), 1f);
        }
        em.restoreCreature();
    }

    /**
     * Cuerpo de revolucion de 8 lados: en cada anillo el sector k sale a k * 45 grados desde "arriba" hacia la derecha.
     * Una cara se dibuja solo si mira hacia la camara. capRing < 0: sin tapa.
     */
    void drawLathe(Emitter em, float s, float centerX, float centerY, float centerZ, float[] axes,
                           Anatomy.Lathe lathe, AtlasRects.Skin skin, int capRing, int capFacing,
                           AtlasRects.Rect capRect) {
        float fx = axes[0], fy = axes[1], fz = axes[2];
        float rx = axes[3], ry = axes[4], rz = axes[5];
        float ux = axes[6], uy = axes[7], uz = axes[8];
        int sectors = Anatomy.SECTORS;
        float[] along = lathe.along();
        float[] width = lathe.width();
        float[] up = lathe.up();
        float[] down = lathe.down();

        for (int i = 0; i < Anatomy.RING_COUNT; i++) {
            float a = along[i] * s;
            int c = i * 3;
            ringCenters[c] = centerX + fx * a;
            ringCenters[c + 1] = centerY + fy * a;
            ringCenters[c + 2] = centerZ + fz * a;
            for (int k = 0; k < sectors; k++) {
                float sideOffset = width[i] * s * inflate * SECTOR_SIN[k];
                float cos = SECTOR_COS[k];
                float upOffset = (cos >= 0f ? up[i] : down[i]) * s * inflate * cos;
                int o = (i * sectors + k) * 3;
                ringPoints[o] = ringCenters[c] + rx * sideOffset + ux * upOffset;
                ringPoints[o + 1] = ringCenters[c + 1] + ry * sideOffset + uy * upOffset;
                ringPoints[o + 2] = ringCenters[c + 2] + rz * sideOffset + uz * upOffset;
            }
        }

        for (int j = 0; j < Anatomy.RING_COUNT - 1; j += ringStep) {
            for (int k = 0; k < sectors; k++) {
                latheFace(em, j, k, (k + 1) % sectors, skin.cell(j, k), skin.cell(j + ringStep - 1, k));
            }
        }
        if (sheenOn) {
            em.setSheen(0f);
        }
        if (capRing >= 0 && !farLod) {
            drawCap(em, s, capRing, capFacing, axes, up[capRing], down[capRing], capRect);
        }
    }

    /**
     * Cara entre los anillos j y j + ringStep, sectores k y k1. Orden: (anillo j, k), (j, k1), (j+paso, k1), (j+paso, k).
     * top y bottom: la celda de piel del primer y del ultimo tramo que cubre (la misma si el paso es 1).
     */
    void latheFace(Emitter em, int j, int k, int k1, AtlasRects.Rect top, AtlasRects.Rect bottom) {
        int sectors = Anatomy.SECTORS;
        int next = j + ringStep;
        copyPoint(0, (j * sectors + k) * 3);
        copyPoint(3, (j * sectors + k1) * 3);
        copyPoint(6, (next * sectors + k1) * 3);
        copyPoint(9, (next * sectors + k) * 3);

        float e1x = quad[3] - quad[0];
        float e1y = quad[4] - quad[1];
        float e1z = quad[5] - quad[2];
        float e2x = quad[9] - quad[0];
        float e2y = quad[10] - quad[1];
        float e2z = quad[11] - quad[2];
        float nx = e1y * e2z - e1z * e2y;
        float ny = e1z * e2x - e1x * e2z;
        float nz = e1x * e2y - e1y * e2x;

        float mx = 0.25f * (quad[0] + quad[3] + quad[6] + quad[9]);
        float my = 0.25f * (quad[1] + quad[4] + quad[7] + quad[10]);
        float mz = 0.25f * (quad[2] + quad[5] + quad[8] + quad[11]);
        // Hacia afuera: el lado donde queda el centro de la cara respecto del eje de esos dos anillos.
        float outX = mx - 0.5f * (ringCenters[j * 3] + ringCenters[next * 3]);
        float outY = my - 0.5f * (ringCenters[j * 3 + 1] + ringCenters[next * 3 + 1]);
        float outZ = mz - 0.5f * (ringCenters[j * 3 + 2] + ringCenters[next * 3 + 2]);
        if (nx * outX + ny * outY + nz * outZ < 0f) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        // La camara esta en el origen: la cara se ve si su normal apunta hacia ahi.
        if (-(nx * mx + ny * my + nz * mz) <= 0f) {
            return;
        }
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-12f) {
            return;
        }
        float facing = (nx * base[6] + ny * base[7] + nz * base[8]) / len;
        float shade = eyeShading ? Mth.clamp(EYE_SHADE_BASE - EYE_SHADE_RANGE * facing, EYE_SHADE_MIN, 1f)
                : Mth.clamp(SHADE_SIDE + SHADE_RANGE * facing, SHADE_MIN, 1f);
        if (sheenOn) {
            // Tornasol: 0 de frente a la camara, 1 de canto.
            float cosView = -(nx * mx + ny * my + nz * mz) / (len * Mth.sqrt(mx * mx + my * my + mz * mz));
            em.setSheen(1f - Mth.clamp(cosView, 0f, 1f));
        }
        if (ringStep == 1) {
            em.quad(quad, top, shade);
        } else {
            // Una cara de dos tramos: del borde de arriba de la celda de arriba al borde de abajo de la de abajo.
            capUv[0] = top.u0();
            capUv[1] = top.v0();
            capUv[2] = top.u1();
            capUv[3] = top.v0();
            capUv[4] = top.u1();
            capUv[5] = bottom.v1();
            capUv[6] = top.u0();
            capUv[7] = bottom.v1();
            em.quadUv(quad, capUv, shade);
        }
    }

    /** Tapa del extremo: abanico de 8 triangulos desde el centro del anillo, con la vista frontal o trasera. */
    void drawCap(Emitter em, float s, int ring, int facing, float[] axes,
                         float up, float down, AtlasRects.Rect rect) {
        int sectors = Anatomy.SECTORS;
        int c = ring * 3;
        float outward = axes[0] * facing * -ringCenters[c]
                + axes[1] * facing * -ringCenters[c + 1]
                + axes[2] * facing * -ringCenters[c + 2];
        if (outward <= 0f) {
            return;
        }
        float upSize = up * s;
        float total = (up + down) * s;
        float centerV = rect.v0() + (rect.v1() - rect.v0()) * (upSize / total);
        float centerU = 0.5f * (rect.u0() + rect.u1());
        for (int k = 0; k < sectors; k++) {
            int k1 = (k + 1) % sectors;
            quad[0] = ringCenters[c];
            quad[1] = ringCenters[c + 1];
            quad[2] = ringCenters[c + 2];
            copyPoint(3, (ring * sectors + k) * 3);
            copyPoint(6, (ring * sectors + k1) * 3);
            quad[9] = ringCenters[c];
            quad[10] = ringCenters[c + 1];
            quad[11] = ringCenters[c + 2];
            capUv[0] = centerU;
            capUv[1] = centerV;
            capUv(2, k, facing, up, down, total / s, rect);
            capUv(4, k1, facing, up, down, total / s, rect);
            capUv[6] = centerU;
            capUv[7] = centerV;
            em.quadUv(quad, capUv, CAP_SHADE);
        }
    }

    /**
     * Uv de un vertice de la tapa. Visto de frente, la derecha del animal queda a la izquierda de la imagen;
     * visto de atras, a la derecha.
     */
    void capUv(int slot, int sector, int facing, float up, float down, float total, AtlasRects.Rect rect) {
        float horizontal = 0.5f - 0.5f * facing * SECTOR_SIN[sector];
        float cos = SECTOR_COS[sector];
        float y = (cos >= 0f ? up : down) * cos;
        float vertical = (up - y) / total;
        capUv[slot] = rect.u0() + (rect.u1() - rect.u0()) * horizontal;
        capUv[slot + 1] = rect.v0() + (rect.v1() - rect.v0()) * vertical;
    }

    void copyPoint(int target, int source) {
        quad[target] = ringPoints[source];
        quad[target + 1] = ringPoints[source + 1];
        quad[target + 2] = ringPoints[source + 2];
    }

    static float legHalfWidth(float base, float dist) {
        return Math.min(Math.max(base, dist * MIN_HALF_WIDTH_PER_BLOCK), base * MAX_WIDENING);
    }

    /** Cinta de A a B que gira sobre su propio eje para mostrar siempre la cara a la camara (en el origen). */
    void ribbon(Emitter em, float ax, float ay, float az, float bx, float by, float bz,
                        float halfWidth, AtlasRects.Rect uv) {
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float toCamX = -(ax + bx) * 0.5f;
        float toCamY = -(ay + by) * 0.5f;
        float toCamZ = -(az + bz) * 0.5f;
        float sx = dy * toCamZ - dz * toCamY;
        float sy = dz * toCamX - dx * toCamZ;
        float sz = dx * toCamY - dy * toCamX;
        float len = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-7f) {
            // La pata apunta justo a la camara: cualquier perpendicular sirve.
            sx = 0f;
            sy = 1f;
            sz = 0f;
            len = 1f;
        }
        float k = halfWidth / len;
        sx *= k;
        sy *= k;
        sz *= k;

        quad[0] = ax - sx;
        quad[1] = ay - sy;
        quad[2] = az - sz;
        quad[3] = bx - sx;
        quad[4] = by - sy;
        quad[5] = bz - sz;
        quad[6] = bx + sx;
        quad[7] = by + sy;
        quad[8] = bz + sz;
        quad[9] = ax + sx;
        quad[10] = ay + sy;
        quad[11] = az + sz;
        em.quad(quad, uv);
    }

    /** Rodilla de una cadena de dos huesos entre cadera y pie; el polo indica hacia donde se dobla. */
    void solveKnee(float hx, float hy, float hz, float ex, float ey, float ez,
                           float upper, float lower, float poleX, float poleY, float poleZ) {
        float dx = ex - hx;
        float dy = ey - hy;
        float dz = ez - hz;
        float dist = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1e-6f) {
            knee[0] = hx + base[6] * upper;
            knee[1] = hy + base[7] * upper;
            knee[2] = hz + base[8] * upper;
            return;
        }
        // Si el pie queda fuera de alcance la cadena se estira al maximo; el pie se dibuja donde esta igual.
        float reach = Mth.clamp(dist, Math.abs(upper - lower) + 1e-4f, upper + lower - 1e-4f);
        float along = (upper * upper - lower * lower + reach * reach) / (2f * reach);
        float height = Mth.sqrt(Math.max(upper * upper - along * along, 0f));

        float ux = dx / dist;
        float uy = dy / dist;
        float uz = dz / dist;
        float dot = poleX * ux + poleY * uy + poleZ * uz;
        float px = poleX - ux * dot;
        float py = poleY - uy * dot;
        float pz = poleZ - uz * dot;
        float pl = Mth.sqrt(px * px + py * py + pz * pz);
        if (pl < 1e-5f) {
            px = base[6];
            py = base[7];
            pz = base[8];
            pl = 1f;
        }
        knee[0] = hx + ux * along + px / pl * height;
        knee[1] = hy + uy * along + py / pl * height;
        knee[2] = hz + uz * along + pz / pl * height;
    }
}
