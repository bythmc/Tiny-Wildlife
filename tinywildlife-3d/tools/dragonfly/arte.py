"""Libelula F1: arte por codigo (sin IA). Escribe el atlas 256x256, DragonflyAtlasRects.java, la plantilla rotulada y la vista de
contacto.

Uso (desde tinywildlife-3d/):  python -I tools/dragonfly/arte.py
Escribe:  textures/entity/dragonfly.png, render/DragonflyAtlasRects.java, tools/dragonfly/salida/ (no va al zip)
Reusa el generador del abejorro (pieles de 8 sectores x 4 tramos, ruido de valor). La sombra es la de la mariposa
(butterfly_shadow.png): no se duplica (ARTE_CODIGO_BASE). Retocar: PALETA y MARCAS (ARTE_LIBELULA.md) y regenerar.
Todo es placeholder: "arte por codigo, retocar si no gusta".
"""
import os

import numpy as np
from PIL import Image, ImageDraw

AQUI = os.path.dirname(os.path.abspath(__file__))
RAIZ = os.path.normpath(os.path.join(AQUI, "..", ".."))

# --- Datos (ARTE_LIBELULA.md) ------------------------------------------------------------------------------
VARIEDADES = ["blue", "red", "green", "four_spotted"]
PALETA = {
    "blue": {"thorax": (0x6D, 0xB0, 0x4A), "abdomen": (0x4A, 0x8F, 0xD8), "eye": (0x3F, 0xA7, 0x9A)},
    "red": {"thorax": (0xC8, 0x41, 0x2B), "abdomen": (0xD0, 0x40, 0x2A), "eye": (0x8A, 0x3B, 0x2A)},
    "green": {"thorax": (0x7C, 0xC0, 0x4A), "abdomen": (0x1F, 0x1F, 0x1A), "eye": (0x3A, 0x8C, 0xE8)},
    "four_spotted": {"thorax": (0x9A, 0x6B, 0x2E), "abdomen": (0x9A, 0x6B, 0x2E), "eye": (0x6B, 0x4A, 0x2E)},
    "black": (0x19, 0x1B, 0x1B),
    "membrane": (0xC8, 0xD4, 0xD8),
    "vein": (0x3C, 0x3E, 0x44),
    "pterostigma": (0x3A, 0x2A, 0x1E),
    "amber": (0xD9, 0xA4, 0x41),
    "spot": (0x65, 0x4A, 0x2C),
    "eye_base": (0xE6, 0xE6, 0xE6),
    "glint": (255, 255, 255),
    "leg": (0x1C, 0x1C, 0x1E),
    "ripple": (0xE8, 0xF2, 0xF6),
}
# Marcas por datos. Las bandas y manchas se pintan sobre la piel desplegada (sector, columna, tramo).
MARCAS = {
    "dorsal_line": ["blue"],                  # linea dorsal negra de 2 texels (costura de arriba)
    "thorax_side_bands": ["green"],           # 2 bandas negras laterales en el torax
    "abdomen_spot_pairs": {"green": (0x7C, 0xC0, 0x4A)},  # un par de manchas por tramo
    "black_edges": ["four_spotted"],          # bordes (vientre y costados bajos) negros
    "amber_base": ["red", "four_spotted"],    # degradado ambar de 15 % en el primer cuarto
    # Manchas de ala de four_spotted: (posicion relativa desde la raiz 0..1, posicion en la cuerda 0..1, radio en texels).
    "wing_spots": {"four_spotted": [(0.5, 0.25, 1.6), (0.93, 0.2, 1.2)]},
    "brillo": 0.06,                           # +-6 % de brillo (cuerpo liso)
    "grumo": 3.0,
}

ATLAS = 256
SECTORES, TRAMOS, CELDA = 8, 4, 4
FORE_W, FORE_H = 40, 10
HIND_W, HIND_H = 36, 14
RIPPLE = 16


def ruido_valor(w, h, celda, rng):
    """Ruido de valor (bilineal sobre una grilla al azar), sin senoidales."""
    gw, gh = int(np.ceil(w / celda)) + 2, int(np.ceil(h / celda)) + 2
    g = rng.random((gh, gw))
    ys, xs = np.mgrid[0:h, 0:w] / celda
    x0, y0 = xs.astype(int), ys.astype(int)
    fx, fy = xs - x0, ys - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = g[y0, x0] * (1 - fx) + g[y0, x0 + 1] * fx
    b = g[y0 + 1, x0] * (1 - fx) + g[y0 + 1, x0 + 1] * fx
    return a * (1 - fy) + b * fy


def piel(variedad, parte, rng):
    """Piel de 32x16: 8 sectores (desde arriba hacia la derecha) por 4 tramos. Vientre (sectores 3 a 5) mas oscuro."""
    w, h = SECTORES * CELDA, TRAMOS * CELDA
    pal = PALETA[variedad]
    base = np.zeros((h, w, 3), np.float32)
    base[:] = pal["abdomen"] if parte == "ABDOMEN" else pal["thorax"]
    negro = PALETA["black"]
    if parte == "ABDOMEN":
        if variedad in MARCAS["dorsal_line"]:
            base[:, 0] = negro
            base[:, w - 1] = negro
        if variedad in MARCAS["abdomen_spot_pairs"]:
            color = MARCAS["abdomen_spot_pairs"][variedad]
            for tramo in range(TRAMOS):
                y = tramo * CELDA + 1
                # Un par por tramo, a cada lado de la linea dorsal (sectores 0 y 7, cerca de la costura).
                base[y:y + 2, 1:3] = color
                base[y:y + 2, w - 3:w - 1] = color
        if variedad in MARCAS["black_edges"]:
            base[:, 2 * CELDA:6 * CELDA] = negro
    if parte == "THORAX" and variedad in MARCAS["thorax_side_bands"]:
        for borde in (2 * CELDA, 6 * CELDA):
            base[:, borde - 1:borde + 1] = negro
    n = 0.65 * ruido_valor(w, h, MARCAS["grumo"], rng) + 0.35 * ruido_valor(w, h, MARCAS["grumo"] / 2, rng)
    out = base * (1 + MARCAS["brillo"] * (2 * n - 1))[..., None]
    out[:, 3 * CELDA:6 * CELDA] *= 0.7
    return np.dstack([np.clip(out, 0, 255).astype(np.uint8), np.full((h, w), 255, np.uint8)])


def ala(variedad, trasera, rng):
    """Ala con la raiz a la derecha (u1) y el borde de ataque arriba (v0). Contorno eliptico con asimetria por ruido, 6 nervaduras
    longitudinales, transversales cada 3 a 5 texels (+-1), pterostigma 2x1 en el extremo del borde de ataque, membrana en damero ralo
    (~33 %), base ambar y manchas por datos."""
    w, h = (HIND_W, HIND_H) if trasera else (FORE_W, FORE_H)
    img = np.zeros((h, w, 4), np.uint8)
    yy, xx = np.mgrid[0:h, 0:w]
    # Distancia desde la raiz (0 en la raiz, 1 en la punta) y cuerda local con asimetria de ruido.
    t = (w - 0.5 - xx) / (w - 1)
    perfil = np.sqrt(np.clip(1 - (2 * t - 1) ** 2 * 0.95, 0, 1))
    # Peciolo: base angosta.
    perfil *= np.clip(0.35 + t * 4, 0, 1)
    asim = 1 + 0.08 * (ruido_valor(w, 1, 6, rng)[0] * 2 - 1)
    alto = (h - 1) * perfil * asim[None, :]
    # Borde de ataque casi recto arriba; el de fuga curvo (las traseras mas anchas abajo).
    dentro = (yy >= 0.5) & (yy <= 0.5 + alto)
    damero = ((xx * 2 + yy) % 3) == 0
    img[dentro & damero] = (*PALETA["membrane"], 255)
    # Base ambar: degradado en el primer cuarto (alfa en damero denso para que se lea).
    if variedad in MARCAS["amber_base"]:
        cuarto = dentro & (t < 0.25)
        fuerza = 1 - t / 0.25
        tinte = cuarto & (((xx + yy) % 2) == 0) & (rng.random((h, w)) < 0.15 + 0.85 * fuerza)
        img[tinte] = (*PALETA["amber"], 255)
    # Nervaduras longitudinales: 6 (la costa y 5 repartidas en la cuerda), desde la raiz hacia la punta, cada vez mas cortas.
    for i in range(1, 6):
        y = np.round(0.5 + alto * i / 6).astype(int)
        # Donde la cuerda es angosta (peciolo) las venas se juntarian en una mancha: solo con 4 texels o mas de cuerda.
        vena = dentro & (yy == y) & (t <= 1.0 - i * 0.1) & (y < np.round(0.5 + alto)) & (alto >= 4)
        img[vena] = (*PALETA["vein"], 255)
    # Borde de ataque (costa) solido.
    img[dentro & (yy == 1)] = (*PALETA["vein"], 255)
    # Transversales irregulares: cada 3 a 5 texels (+-1), cortadas (la mitad de los texels): lee como red, no como mancha.
    x = w - 3
    while x > 2:
        col = dentro[:, x]
        img[col & (rng.random(h) < 0.5), x] = (*PALETA["vein"], 255)
        x -= int(rng.integers(3, 6)) + int(rng.integers(-1, 2))
    # Pterostigma 2x1 cerca de la punta, en el borde de ataque.
    px = int(round(w * 0.06)) + 1
    img[1, px:px + 2] = (*PALETA["pterostigma"], 255)
    # Manchas de cuatro_manchas (nodo y pterostigma): discos en texels.
    for tt, cc, r in MARCAS["wing_spots"].get(variedad, []):
        sx = w - 0.5 - tt * (w - 1)
        sy = 0.5 + cc * (h - 1) * 0.6
        disco = dentro & ((xx - sx) ** 2 + (yy - sy) ** 2 <= r * r)
        img[disco] = (*PALETA["spot"], 255)
    return img


def onda():
    """Anillo de 16x16 con 3 escalones de alfa (para el lote translucido)."""
    img = np.zeros((RIPPLE, RIPPLE, 4), np.uint8)
    yy, xx = np.mgrid[0:RIPPLE, 0:RIPPLE]
    r = np.hypot(xx + 0.5 - RIPPLE / 2, yy + 0.5 - RIPPLE / 2)
    for r0, r1, alfa in ((6.5, 7.6, 230), (5.5, 6.5, 140), (4.5, 5.5, 60)):
        anillo = (r >= r0) & (r < r1)
        img[anillo] = (*PALETA["ripple"], alfa)
    return img


def construir():
    rng = np.random.default_rng(4141)
    atlas = np.zeros((ATLAS, ATLAS, 4), np.uint8)
    rects, pieles = {}, {}
    pw, ph = SECTORES * CELDA, TRAMOS * CELDA
    x, y = 0, 0
    for v in VARIEDADES:
        for parte in ("HEAD", "THORAX", "ABDOMEN"):
            if x + pw > ATLAS:
                x, y = 0, y + ph + 2
            atlas[y:y + ph, x:x + pw] = piel(v, "THORAX" if parte == "HEAD" else parte, rng)
            pieles[f"{parte}_{v.upper()}"] = (x, y)
            x += pw + 2
    y += ph + 4
    for v in VARIEDADES:
        atlas[y:y + FORE_H, 0:FORE_W] = ala(v, False, rng)
        rects[f"WING_FORE_{v.upper()}"] = (0, y, FORE_W, FORE_H)
        atlas[y:y + HIND_H, FORE_W + 2:FORE_W + 2 + HIND_W] = ala(v, True, rng)
        rects[f"WING_HIND_{v.upper()}"] = (FORE_W + 2, y, HIND_W, HIND_H)
        y += HIND_H + 2
    y += 2
    x = 0
    for nombre, color in (("HEAD_FRONT_CAP", (0x30, 0x34, 0x2C)), ("ABDOMEN_BACK_CAP", PALETA["black"]),
                          ("EYE", PALETA["eye_base"])):
        atlas[y:y + 8, x:x + 8] = (*color, 255)
        rects[nombre] = (x, y, 8, 8)
        x += 10
    brillo = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    ImageDraw.Draw(brillo).ellipse((1, 1, 6, 6), fill=(*PALETA["glint"], 255))
    atlas[y:y + 8, x:x + 8] = np.asarray(brillo)
    rects["EYE_GLINT"] = (x, y, 8, 8)
    x += 10
    atlas[y:y + RIPPLE, x:x + RIPPLE] = onda()
    rects["RIPPLE"] = (x, y, RIPPLE, RIPPLE)
    x += RIPPLE + 2
    atlas[y:y + 2, x:x + 12] = (*PALETA["leg"], 255)
    rects["LEG"] = (x, y, 12, 2)
    atlas[y + 4:y + 6, x:x + 6] = (*PALETA["black"], 255)
    rects["CERCUS"] = (x, y + 4, 6, 2)

    tex = os.path.join(RAIZ, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
    Image.fromarray(atlas, "RGBA").save(os.path.join(tex, "dragonfly.png"))
    escribir_java(rects, pieles)
    salidas(atlas, rects, pieles)


def escribir_java(rects, pieles):
    def rect(t):
        return f"AtlasRects.Rect.of({t[0]}, {t[1]}, {t[2]}, {t[3]})"

    lineas = [
        "package com.tinywildlife.render;",
        "",
        "/**",
        " * Zonas del atlas de la libelula (256x256). GENERADO por tools/dragonfly/arte.py: no editar a mano, regenerar.",
        " * Pieles a color final por variedad (cabeza, torax y un abdomen que repiten los 3 eslabones); alas con la raiz en u1 y el borde",
        " * de ataque en v0; onda de agua para el lote translucido. Los ojos van en gris claro: el color por variedad lo pone el modelo.",
        " */",
        "final class DragonflyAtlasRects {",
    ]
    for nombre, (x, y) in pieles.items():
        lineas.append(f"    static final AtlasRects.Skin {nombre} = skin({x}, {y});")
    for nombre, t in rects.items():
        lineas.append(f"    static final AtlasRects.Rect {nombre} = {rect(t)};")
    tabla = lambda prefijo: ", ".join(f"{prefijo}_{v.upper()}" for v in VARIEDADES)
    lineas += [
        "",
        "    /** Orden de las variedades en las tablas de abajo (ids del JSON). */",
        "    static final String[] VARIETIES = {" + ", ".join(f'"{v}"' for v in VARIEDADES) + "};",
        f"    static final AtlasRects.Skin[] HEADS = {{{tabla('HEAD')}}};",
        f"    static final AtlasRects.Skin[] THORAXES = {{{tabla('THORAX')}}};",
        f"    static final AtlasRects.Skin[] ABDOMENS = {{{tabla('ABDOMEN')}}};",
        f"    static final AtlasRects.Rect[] WINGS_FORE = {{{tabla('WING_FORE')}}};",
        f"    static final AtlasRects.Rect[] WINGS_HIND = {{{tabla('WING_HIND')}}};",
        "    /** Color de ojo por variedad (RGB 0 a 255), en el mismo orden. */",
        "    static final int[][] EYE_COLORS = {" + ", ".join(
            "{" + ", ".join(str(c) for c in PALETA[v]["eye"]) + "}" for v in VARIEDADES) + "};",
        "",
        f"    static final InsectAtlas SPEC = new InsectAtlas(HEAD_{VARIEDADES[0].upper()}, THORAX_{VARIEDADES[0].upper()}, "
        f"ABDOMEN_{VARIEDADES[0].upper()}, HEAD_FRONT_CAP,",
        "            ABDOMEN_BACK_CAP, EYE, EYE_GLINT);",
        "",
        "    private DragonflyAtlasRects() {",
        "    }",
        "",
        "    /** Columna de la variedad en las tablas, o 0 si no esta. */",
        "    static int column(String variety) {",
        "        for (int i = 0; i < VARIETIES.length; i++) {",
        "            if (VARIETIES[i].equals(variety)) {",
        "                return i;",
        "            }",
        "        }",
        "        return 0;",
        "    }",
        "",
        "    private static AtlasRects.Skin skin(int x, int y) {",
        f"        AtlasRects.Rect[][] cells = new AtlasRects.Rect[{TRAMOS}][{SECTORES}];",
        "        for (int j = 0; j < cells.length; j++) {",
        "            for (int k = 0; k < cells[j].length; k++) {",
        f"                cells[j][k] = AtlasRects.Rect.of(x + k * {CELDA}, y + j * {CELDA}, {CELDA}, {CELDA});",
        "            }",
        "        }",
        "        return new AtlasRects.Skin(cells);",
        "    }",
        "}",
        "",
    ]
    ruta = os.path.join(RAIZ, "src", "main", "java", "com", "tinywildlife", "render", "DragonflyAtlasRects.java")
    with open(ruta, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lineas))


def salidas(atlas, rects, pieles):
    out = os.path.join(AQUI, "salida")
    os.makedirs(out, exist_ok=True)
    k = 4
    grande = Image.fromarray(atlas, "RGBA").resize((ATLAS * k, ATLAS * k), Image.NEAREST)
    lienzo = Image.new("RGBA", grande.size, (255, 0, 255, 255))
    lienzo.alpha_composite(grande)
    d = ImageDraw.Draw(lienzo)
    pw, ph = SECTORES * CELDA, TRAMOS * CELDA
    for nombre, (x, y) in pieles.items():
        d.rectangle((x * k, y * k, (x + pw) * k - 1, (y + ph) * k - 1), outline=(0, 255, 0, 255))
        d.text((x * k + 2, y * k + 2), nombre, fill=(255, 255, 255, 255))
    for nombre, (x, y, w, h) in rects.items():
        d.rectangle((x * k, y * k, (x + w) * k - 1, (y + h) * k - 1), outline=(0, 255, 0, 255))
        d.text((x * k + 2, y * k + 2), nombre, fill=(255, 255, 255, 255))
    lienzo.save(os.path.join(out, "plantilla_dragonfly.png"))
    # Contacto: vista de arriba plana de cada variedad (cabeza, torax, 3 eslabones, ojos y 4 alas) a 4x, sobre fondo de agua.
    img = Image.fromarray(atlas, "RGBA")
    ancho = 110
    contacto = Image.new("RGBA", (len(VARIEDADES) * ancho * 4, 60 * 4), (0x3A, 0x5A, 0x70, 255))
    for i, v in enumerate(VARIEDADES):
        x0 = i * ancho
        cy = 30
        # Alas: delantera y trasera a cada lado (espejadas a la izquierda).
        for nombre, dy in ((f"WING_FORE_{v.upper()}", -4), (f"WING_HIND_{v.upper()}", 4)):
            wx, wy, ww, wh = rects[nombre]
            ala_img = img.crop((wx, wy, wx + ww, wy + wh))
            # Raiz en u1 (derecha) y borde de ataque arriba: tal cual es el ala izquierda; espejada, la derecha.
            izq = ala_img
            der = ala_img.transpose(Image.FLIP_LEFT_RIGHT)
            fila = cy - 8 if dy < 0 else cy - 1
            contacto.alpha_composite(der.resize((der.width * 4, der.height * 4), Image.NEAREST), ((x0 + 57) * 4, fila * 4))
            contacto.alpha_composite(izq.resize((izq.width * 4, izq.height * 4), Image.NEAREST),
                                     ((x0 + 53 - izq.width) * 4, fila * 4))
        # Cuerpo de arriba: sectores 7 y 0 (el dorso), en tiras.
        tiras = [(pieles[f"HEAD_{v.upper()}"], 3, 6), (pieles[f"THORAX_{v.upper()}"], 8, 6)] + \
                [(pieles[f"ABDOMEN_{v.upper()}"], 10, w) for w in (3, 2, 2)]
        y = cy - 14
        for (px, py), largo, anchop in tiras:
            dorso = Image.new("RGBA", (2 * CELDA, TRAMOS * CELDA))
            dorso.alpha_composite(img.crop((px + 7 * CELDA, py, px + 8 * CELDA, py + TRAMOS * CELDA)), (0, 0))
            dorso.alpha_composite(img.crop((px, py, px + CELDA, py + TRAMOS * CELDA)), (CELDA, 0))
            parte = dorso.resize((anchop, largo), Image.NEAREST)
            contacto.alpha_composite(parte.resize((anchop * 4, largo * 4), Image.NEAREST), ((x0 + 55 - anchop // 2) * 4, y * 4))
            y += largo
        ojo = PALETA[v]["eye"]
        dd = ImageDraw.Draw(contacto)
        for lado in (-1, 1):
            ex = (x0 + 55 + lado * 2) * 4
            dd.ellipse((ex - 9, (cy - 16) * 4 - 6, ex + 9, (cy - 16) * 4 + 12), fill=(*ojo, 255))
    contacto.save(os.path.join(out, "contacto_dragonfly.png"))


if __name__ == "__main__":
    construir()
