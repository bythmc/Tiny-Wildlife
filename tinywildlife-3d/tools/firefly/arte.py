"""Luciernaga F1: arte por codigo (sin IA), sobre el generador del abejorro (pieles de 8 sectores x 4 tramos, ruido de valor).
Escribe el atlas 128x128, FireflyAtlasRects.java (coordenadas x2: AtlasRects.Rect.of normaliza contra 256), la plantilla rotulada
y la vista de contacto.

Uso (desde tinywildlife-3d/):  python -I tools/firefly/arte.py
Escribe:  textures/entity/firefly.png, render/FireflyAtlasRects.java, tools/firefly/salida/ (no va al zip)
La linterna es crema y se tine al dibujar con el color de la variedad; el halo es blanco premultiplicado (se dibuja aditivo).
Sin sombra. Retocar: PALETA y MARCAS (ARTE_LUCIERNAGA.md) y regenerar. Todo es placeholder: "arte por codigo, retocar si no gusta".
"""
import os

import numpy as np
from PIL import Image, ImageDraw

AQUI = os.path.dirname(os.path.abspath(__file__))
RAIZ = os.path.normpath(os.path.join(AQUI, "..", ".."))

# --- Datos (ARTE_LUCIERNAGA.md) ----------------------------------------------------------------------------
VARIEDADES = ["yellow", "green", "forest_blue"]
PALETA = {
    "body": (0x37, 0x28, 0x20),            # elitros y protorax
    "pronotum_sides": (0xB5, 0x45, 0x2A),  # laterales rojo anaranjado
    "pronotum_band": (0x22, 0x18, 0x12),   # franja central oscura
    "elytra_edge": (0x8F, 0x67, 0x2D),     # borde claro de 1 texel
    "lantern": (0xF2, 0xEC, 0xD2),         # crema (se tine con la luz de la variedad)
    "lantern_tip": (0xFF, 0xFB, 0xEE),     # mas claro hacia la punta
    "lantern_off": (0x8F, 0x67, 0x2D),     # apagada: marron amarillento
    "head": (0x24, 0x1B, 0x16),
    "leg": (0x2A, 0x1F, 0x19),
    "fan": (0x9A, 0x9C, 0xA2),             # gris humo
    "eye": (0x30, 0x2C, 0x2A),
    "glint": (255, 255, 255),
    # Luz por variedad (va al JSON, aca solo para el contacto).
    "light": {"yellow": (0xC8, 0xE6, 0x40), "green": (0x7C, 0xFF, 0x5A), "forest_blue": (0x7F, 0xD6, 0xFF)},
}
MARCAS = {
    "pronotum_sides": [2, 6],      # sectores laterales (desde arriba hacia la derecha)
    "pronotum_band": [0, 7],       # sectores de la franja central (la costura de arriba)
    "elytra_brillo": 0.08,         # +-8 %
    "halo_alfa": [0.12, 0.28, 0.55, 1.0],
    "grumo": 3.0,
}

ATLAS = 128
SECTORES, TRAMOS, CELDA = 8, 4, 4
PW, PH = SECTORES * CELDA, TRAMOS * CELDA
HALO = 16
FAN_W, FAN_H = 32, 16


def ruido_valor(w, h, celda, rng):
    gw, gh = int(np.ceil(w / celda)) + 2, int(np.ceil(h / celda)) + 2
    g = rng.random((gh, gw))
    ys, xs = np.mgrid[0:h, 0:w] / celda
    x0, y0 = xs.astype(int), ys.astype(int)
    fx, fy = xs - x0, ys - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = g[y0, x0] * (1 - fx) + g[y0, x0 + 1] * fx
    b = g[y0 + 1, x0] * (1 - fx) + g[y0 + 1, x0 + 1] * fx
    return a * (1 - fy) + b * fy


def opaco(rgb):
    return np.dstack([np.clip(rgb, 0, 255).astype(np.uint8), np.full(rgb.shape[:2], 255, np.uint8)])


def con_ruido(base, fuerza, rng):
    h, w = base.shape[:2]
    n = 0.65 * ruido_valor(w, h, MARCAS["grumo"], rng) + 0.35 * ruido_valor(w, h, MARCAS["grumo"] / 2, rng)
    return base * (1 + fuerza * (2 * n - 1))[..., None]


def piel_pronotum(rng):
    base = np.zeros((PH, PW, 3), np.float32)
    base[:] = PALETA["body"]
    for s in MARCAS["pronotum_sides"]:
        base[:, s * CELDA:(s + 1) * CELDA] = PALETA["pronotum_sides"]
    for s in MARCAS["pronotum_band"]:
        base[:, s * CELDA:(s + 1) * CELDA] = PALETA["pronotum_band"]
    out = con_ruido(base, 0.06, rng)
    out[:, 3 * CELDA:6 * CELDA] *= 0.75
    return opaco(out)


def piel_elytra(rng):
    """Elitro (cuarto de cuerpo de revolucion): usa los sectores 0 a 3 y los tramos 0 y 1. Borde claro de 1 texel en la costura
    (sector 0, izquierda), en el canto exterior (sector 3, derecha) y atras (fin del tramo 1)."""
    base = np.zeros((PH, PW, 3), np.float32)
    base[:] = PALETA["body"]
    out = con_ruido(base, MARCAS["elytra_brillo"], rng)
    borde = PALETA["elytra_edge"]
    out[:, 0] = borde
    out[:, 4 * CELDA - 1] = borde
    out[2 * CELDA - 1, :4 * CELDA] = borde
    return opaco(out)


def piel_lantern(apagada, rng):
    base = np.zeros((PH, PW, 3), np.float32)
    if apagada:
        base[:] = PALETA["lantern_off"]
        return opaco(con_ruido(base, 0.05, rng))
    t = (np.arange(PH) / (PH - 1))[:, None, None]
    base[:] = np.array(PALETA["lantern"]) * (1 - t) + np.array(PALETA["lantern_tip"]) * t
    return opaco(con_ruido(base, 0.02, rng))


def piel_cabeza(rng):
    base = np.zeros((PH, PW, 3), np.float32)
    base[:] = PALETA["head"]
    return opaco(con_ruido(base, 0.05, rng))


def halo():
    """Radial en 4 escalones de alfa con damero en los bordes de cada escalon. Blanco premultiplicado (se dibuja aditivo: el
    tipo de dibujo ignora el alfa y suma el color)."""
    img = np.zeros((HALO, HALO, 4), np.uint8)
    yy, xx = np.mgrid[0:HALO, 0:HALO]
    r = np.hypot(xx + 0.5 - HALO / 2, yy + 0.5 - HALO / 2) / (HALO / 2)
    bordes = [1.0, 0.75, 0.5, 0.25]
    for i, (radio, alfa) in enumerate(zip(bordes, MARCAS["halo_alfa"])):
        dentro = r < radio
        # Damero en el ultimo 12 % de cada escalon: el paso al siguiente no queda como un anillo duro.
        borde = dentro & (r > radio - 0.12) & (((xx + yy) % 2) == 0)
        v = int(round(255 * alfa))
        # En el damero del borde queda el escalon de afuera (el de antes); en el primero, la mitad.
        prev = img[..., 0].copy() if i > 0 else np.full((HALO, HALO), v // 2, np.uint8)
        img[dentro & ~borde] = (v, v, v, v)
        img[borde] = np.stack([prev[borde]] * 4, axis=-1)
    return img


def abanico(rng):
    """Desenfoque de alas (como el del abejorro) en gris humo: damero cada vez mas ralo hacia la punta y los bordes. Va en el lote
    de corte del cuerpo (sin alfa parcial). Raiz en u1, borde de ataque en v0."""
    img = np.zeros((FAN_H, FAN_W, 4), np.uint8)
    yy, xx = np.mgrid[0:FAN_H, 0:FAN_W]
    t = (FAN_W - 0.5 - xx) / FAN_W
    v = np.abs((yy + 0.5) / FAN_H - 0.5) * 2
    dentro = v < np.sqrt(np.clip(1 - t * t, 0, 1)) * (0.6 + 0.4 * (1 - t))
    densidad = 0.55 * (1 - 0.6 * t) * (1 - 0.5 * v)
    pinta = dentro & (rng.random((FAN_H, FAN_W)) < densidad)
    img[pinta] = (*PALETA["fan"], 255)
    return img


def construir():
    rng = np.random.default_rng(5151)
    atlas = np.zeros((ATLAS, ATLAS, 4), np.uint8)
    pieles = {
        "PRONOTUM": ((0, 0), piel_pronotum(rng)),
        "ELYTRA": ((34, 0), piel_elytra(rng)),
        "LANTERN": ((68, 0), piel_lantern(False, rng)),
        "LANTERN_OFF": ((0, 18), piel_lantern(True, rng)),
        "HEAD": ((34, 18), piel_cabeza(rng)),
    }
    for (x, y), img in pieles.values():
        atlas[y:y + PH, x:x + PW] = img
    rects = {}
    atlas[36:36 + FAN_H, 0:FAN_W] = abanico(rng)
    rects["FAN"] = (0, 36, FAN_W, FAN_H)
    atlas[36:36 + HALO, 34:34 + HALO] = halo()
    rects["HALO"] = (34, 36, HALO, HALO)
    x = 52
    for nombre, color in (("HEAD_FRONT_CAP", PALETA["head"]), ("ABDOMEN_BACK_CAP", PALETA["lantern"]),
                          ("EYE", PALETA["eye"])):
        atlas[36:44, x:x + 8] = (*color, 255)
        rects[nombre] = (x, 36, 8, 8)
        x += 10
    brillo = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    ImageDraw.Draw(brillo).ellipse((1, 1, 6, 6), fill=(*PALETA["glint"], 255))
    atlas[36:44, x:x + 8] = np.asarray(brillo)
    rects["EYE_GLINT"] = (x, 36, 8, 8)
    atlas[46:48, 52:64] = (*PALETA["leg"], 255)
    rects["LEG"] = (52, 46, 12, 2)
    atlas[50:52, 52:64] = (*PALETA["leg"], 255)
    rects["ANTENNA"] = (52, 50, 12, 2)
    # Tapa clara de la linterna (la de atras) y punto de la linterna lejana.
    tex = os.path.join(RAIZ, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
    Image.fromarray(atlas, "RGBA").save(os.path.join(tex, "firefly.png"))
    escribir_java(rects, {k: v[0] for k, v in pieles.items()})
    salidas(atlas, rects, {k: v[0] for k, v in pieles.items()})


def escribir_java(rects, pieles):
    def r2(t):
        return f"AtlasRects.Rect.of({t[0] * 2}, {t[1] * 2}, {t[2] * 2}, {t[3] * 2})"

    lineas = [
        "package com.tinywildlife.render;",
        "",
        "/**",
        " * Zonas del atlas de la luciernaga (128x128). GENERADO por tools/firefly/arte.py: no editar a mano, regenerar.",
        " * AtlasRects.Rect.of normaliza contra 256: las coordenadas van en texels x2. Pieles: protorax, elitro (cuarto de cuerpo de",
        " * revolucion: sectores 0 a 3, tramos 0 y 1), linterna crema (se tine) y apagada, cabeza. HALO: blanco premultiplicado, aditivo.",
        " */",
        "final class FireflyAtlasRects {",
    ]
    for nombre, (x, y) in pieles.items():
        lineas.append(f"    static final AtlasRects.Skin {nombre} = skin({x * 2}, {y * 2});")
    for nombre, t in rects.items():
        lineas.append(f"    static final AtlasRects.Rect {nombre} = {r2(t)};")
    lineas += [
        "",
        "    static final InsectAtlas SPEC = new InsectAtlas(HEAD, PRONOTUM, LANTERN, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);",
        "",
        "    private FireflyAtlasRects() {",
        "    }",
        "",
        "    private static AtlasRects.Skin skin(int x, int y) {",
        f"        AtlasRects.Rect[][] cells = new AtlasRects.Rect[{TRAMOS}][{SECTORES}];",
        "        for (int j = 0; j < cells.length; j++) {",
        "            for (int k = 0; k < cells[j].length; k++) {",
        f"                cells[j][k] = AtlasRects.Rect.of(x + k * {CELDA * 2}, y + j * {CELDA * 2}, {CELDA * 2}, {CELDA * 2});",
        "            }",
        "        }",
        "        return new AtlasRects.Skin(cells);",
        "    }",
        "}",
        "",
    ]
    ruta = os.path.join(RAIZ, "src", "main", "java", "com", "tinywildlife", "render", "FireflyAtlasRects.java")
    with open(ruta, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lineas))


def salidas(atlas, rects, pieles):
    out = os.path.join(AQUI, "salida")
    os.makedirs(out, exist_ok=True)
    k = 6
    grande = Image.fromarray(atlas, "RGBA").resize((ATLAS * k, ATLAS * k), Image.NEAREST)
    lienzo = Image.new("RGBA", grande.size, (255, 0, 255, 255))
    lienzo.alpha_composite(grande)
    d = ImageDraw.Draw(lienzo)
    for nombre, (x, y) in pieles.items():
        d.rectangle((x * k, y * k, (x + PW) * k - 1, (y + PH) * k - 1), outline=(0, 255, 0, 255))
        d.text((x * k + 2, y * k + 2), nombre, fill=(255, 255, 255, 255))
    for nombre, (x, y, w, h) in rects.items():
        d.rectangle((x * k, y * k, (x + w) * k - 1, (y + h) * k - 1), outline=(0, 255, 0, 255))
        d.text((x * k + 2, y * k + 2), nombre, fill=(255, 255, 255, 255))
    lienzo.save(os.path.join(out, "plantilla_firefly.png"))
    # Contacto: de arriba, cada variedad de dia (apagada, fondo pasto) y de noche (encendida con halo, fondo oscuro).
    img = Image.fromarray(atlas, "RGBA")
    esc = 6
    contacto = Image.new("RGBA", (len(VARIEDADES) * 2 * 40 * esc, 40 * esc), (0, 0, 0, 255))
    for i, v in enumerate(VARIEDADES):
        for noche in (False, True):
            x0 = (i * 2 + (1 if noche else 0)) * 40
            fondo = Image.new("RGBA", (40, 40), (0x10, 0x14, 0x1C, 255) if noche else (0x5E, 0x8C, 0x3A, 255))
            luz = PALETA["light"][v]
            if noche:
                hx, hy, hw, hh = rects["HALO"]
                h = np.asarray(img.crop((hx, hy, hx + hw, hy + hh))).astype(np.float32)[..., :3] / 255
                h = h * np.array(luz) / 255
                halo_img = Image.fromarray((np.clip(h, 0, 1) * 255).astype(np.uint8), "RGB").resize((22, 22), Image.NEAREST)
                # Suma aditiva del halo alrededor de la linterna (como el lote aditivo del juego).
                ha = np.asarray(halo_img).astype(np.int32)
                arr2 = np.asarray(fondo).astype(np.int32).copy()
                arr2[16:38, 9:31, :3] = np.clip(arr2[16:38, 9:31, :3] + ha, 0, 255)
                fondo = Image.fromarray(arr2.astype(np.uint8), "RGBA")
            # Cuerpo: protorax (6), elitros (14), linterna (5); 6 de ancho.
            tiras = [("PRONOTUM", 4, 7), ("ELYTRA", 12, 7), ("LANTERN" if noche else "LANTERN_OFF", 5, 6)]
            y = 8
            for nombre, largo, ancho in tiras:
                px, py = pieles[nombre]
                dorso = img.crop((px, py, px + 2 * CELDA, py + 2 * CELDA)).resize((ancho, largo), Image.NEAREST)
                if nombre == "LANTERN":
                    a = np.asarray(dorso).astype(np.float32)
                    a[..., :3] = a[..., :3] * np.array(luz) / 255
                    dorso = Image.fromarray(a.astype(np.uint8), "RGBA")
                fondo.alpha_composite(dorso, (20 - ancho // 2, y))
                y += largo
            contacto.alpha_composite(fondo.resize((40 * esc, 40 * esc), Image.NEAREST), (x0 * esc, 0))
    contacto.save(os.path.join(out, "contacto_firefly.png"))


if __name__ == "__main__":
    construir()
