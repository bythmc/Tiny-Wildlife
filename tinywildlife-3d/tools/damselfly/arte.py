"""Damisela F1: arte por codigo (sin IA), copia del generador de la libelula. Escribe el atlas 256x256,
DamselflyAtlasRects.java, la plantilla rotulada y la vista de contacto.

Uso (desde tinywildlife-3d/):  python -I tools/damselfly/arte.py
Escribe:  textures/entity/damselfly.png, render/DamselflyAtlasRects.java, tools/damselfly/salida/ (no va al zip)
Pieles de 8 sectores x 4 tramos. Ademas de la de la libelula, cada variedad tiene una piel de PUNTA (el ultimo eslabon), para la
punta azul de azul_fina. La sombra es la de la mariposa y la onda la misma de la libelula (copiada en este atlas).
Retocar: PALETA y MARCAS (ARTE_DAMSELFLY.md) y regenerar. Todo es placeholder: "arte por codigo, retocar si no gusta".
"""
import os

import numpy as np
from PIL import Image, ImageDraw

AQUI = os.path.dirname(os.path.abspath(__file__))
RAIZ = os.path.normpath(os.path.join(AQUI, "..", ".."))

# --- Datos (ARTE_DAMSELFLY.md) -----------------------------------------------------------------------------
VARIEDADES = ["calopteryx", "blue", "red"]
PALETA = {
    # La foto del caloptérix es mas azul que el documento (#4C6F8E): se mezcla 30 % hacia ella.
    "calopteryx": {"thorax": (0x30, 0x7C, 0x8F), "abdomen": (0x30, 0x7C, 0x8F), "eye": (0x22, 0x26, 0x2A)},
    "blue": {"thorax": (0x4F, 0xB0, 0xE8), "abdomen": (0x1F, 0x1D, 0x11), "eye": (0x4F, 0xB0, 0xE8)},
    "red": {"thorax": (0x2B, 0x26, 0x0E), "abdomen": (0xC4, 0x3A, 0x2E), "eye": (0x7A, 0x1E, 0x1A)},
    "black": (0x1F, 0x1D, 0x11),
    "black_red": (0x2B, 0x26, 0x0E),
    "sky": (0x4F, 0xB0, 0xE8),
    "red_band": (0xC4, 0x3A, 0x2E),
    "membrane": (0xC8, 0xD4, 0xD8),
    "smoke": (0x2E, 0x2A, 0x38),
    "vein": (0x3C, 0x3E, 0x44),
    "vein_light": (0x84, 0x8C, 0x94),   # venas del ala clara: con 8 texels de alto, las oscuras la tapan
    "pterostigma": (0x3A, 0x2A, 0x1E),
    "eye_base": (0xE6, 0xE6, 0xE6),
    "glint": (255, 255, 255),
    "leg": (0x1A, 0x1A, 0x1C),
    "ripple": (0xE8, 0xF2, 0xF6),
}
MARCAS = {
    "rings": ["blue"],                    # abdomen negro con un anillo azul cielo arriba de cada tramo (4 por eslabon)
    "blue_tip": ["blue"],                 # el ultimo eslabon es azul con la punta negra
    "red_alternating": ["red"],           # tramos rojos y negros alternados
    "thorax_dorsal_band": ["blue"],       # banda negra dorsal en el torax azul
    "thorax_side_bands": {"red": (0xC4, 0x3A, 0x2E)},  # bandas laterales rojas en el torax negro
    "metallic": ["calopteryx"],           # brillo mas marcado (metalico)
    "smoky_wings": ["calopteryx"],        # alas ahumadas, damero denso (~75 %)
    "pterostigma": ["blue", "red"],       # el caloptérix no lo tiene
    "brillo": 0.06,
    "brillo_metalico": 0.14,
    "grumo": 3.0,
}

ATLAS = 256
SECTORES, TRAMOS, CELDA = 8, 4, 4
WING_W, WING_H = 40, 8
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
    """Piel de 32x16: 8 sectores (desde arriba hacia la derecha) por 4 tramos (de adelante hacia atras). Vientre mas oscuro."""
    w, h = SECTORES * CELDA, TRAMOS * CELDA
    pal = PALETA[variedad]
    base = np.zeros((h, w, 3), np.float32)
    base[:] = pal["thorax"] if parte in ("HEAD", "THORAX") else pal["abdomen"]
    if parte == "ABDOMEN":
        if variedad in MARCAS["rings"]:
            for tramo in range(TRAMOS):
                base[tramo * CELDA, :] = PALETA["sky"]
        if variedad in MARCAS["red_alternating"]:
            for tramo in (1, 3):
                base[tramo * CELDA:(tramo + 1) * CELDA, :] = PALETA["black_red"]
    if parte == "TIP":
        if variedad in MARCAS["blue_tip"]:
            base[:] = PALETA["sky"]
            base[h - 2:, :] = PALETA["black"]
            base[:, 0] = PALETA["black"]
            base[:, w - 1] = PALETA["black"]
        elif variedad in MARCAS["red_alternating"]:
            base[CELDA:2 * CELDA, :] = PALETA["black_red"]
            base[3 * CELDA:, :] = PALETA["black_red"]
    if parte == "THORAX":
        if variedad in MARCAS["thorax_dorsal_band"]:
            base[:, 0:2] = PALETA["black"]
            base[:, w - 2:w] = PALETA["black"]
        if variedad in MARCAS["thorax_side_bands"]:
            color = MARCAS["thorax_side_bands"][variedad]
            for borde in (CELDA + 2, 6 * CELDA + 1):
                base[:, borde:borde + 2] = color
    fuerza = MARCAS["brillo_metalico"] if variedad in MARCAS["metallic"] else MARCAS["brillo"]
    n = 0.65 * ruido_valor(w, h, MARCAS["grumo"], rng) + 0.35 * ruido_valor(w, h, MARCAS["grumo"] / 2, rng)
    out = base * (1 + fuerza * (2 * n - 1))[..., None]
    out[:, 3 * CELDA:6 * CELDA] *= 0.7
    return np.dstack([np.clip(out, 0, 255).astype(np.uint8), np.full((h, w), 255, np.uint8)])


def ala(variedad, rng):
    """Ala de 40x8 con la raiz a la derecha (u1) y el borde de ataque arriba (v0). Peciolo largo (base angosta, el primer 20 %),
    contorno solido (para que el ala fina no desaparezca), 1 nervadura longitudinal, transversales cada 4 a 6 texels al 40 %,
    pterostigma 2x1 en la punta (no en el caloptérix). Membrana: damero ralo (~33 %) clara, o denso (~75 %) ahumada."""
    w, h = WING_W, WING_H
    img = np.zeros((h, w, 4), np.uint8)
    yy, xx = np.mgrid[0:h, 0:w]
    t = (w - 0.5 - xx) / (w - 1)
    perfil = np.sqrt(np.clip(1 - (2 * t - 1) ** 2 * 0.9, 0, 1))
    # Peciolo: muy angosto hasta el 20 % y despues se abre.
    perfil *= np.clip(0.18 + (t - 0.05) * 5, 0.18, 1)
    asim = 1 + 0.06 * (ruido_valor(w, 1, 6, rng)[0] * 2 - 1)
    alto = (h - 1.2) * perfil * asim[None, :]
    dentro = (yy >= 0.5) & (yy <= 0.5 + alto)
    ahumada = variedad in MARCAS["smoky_wings"]
    if ahumada:
        damero = ((xx + yy) % 4) != 0
        img[dentro & damero] = (*PALETA["smoke"], 255)
    else:
        damero = ((xx * 2 + yy) % 3) == 0
        img[dentro & damero] = (*PALETA["membrane"], 255)
    vena_color = PALETA["vein"] if ahumada else PALETA["vein_light"]
    # Contorno: borde de ataque y de fuga solidos.
    borde_fuga = np.round(0.5 + alto).astype(int)
    img[dentro & (yy == borde_fuga)] = (*vena_color, 255)
    img[dentro & (yy == 1)] = (*PALETA["vein"], 255)
    # Una nervadura longitudinal al medio, solo donde la cuerda pasa los 4 texels.
    y = np.round(0.5 + alto * 0.5).astype(int)
    img[dentro & (yy == y) & (t <= 0.92) & (alto >= 4)] = (*vena_color, 255)
    x = w - 9
    while x > 2:
        col = dentro[:, x]
        img[col & (rng.random(h) < 0.4), x] = (*vena_color, 255)
        x -= int(rng.integers(4, 7))
    if variedad in MARCAS["pterostigma"]:
        px = int(round(w * 0.05)) + 1
        img[1, px:px + 2] = (*PALETA["pterostigma"], 255)
        img[2, px:px + 2] = (*PALETA["pterostigma"], 255)
    return img


def onda():
    """Anillo de 16x16 con 3 escalones de alfa (el de la libelula)."""
    img = np.zeros((RIPPLE, RIPPLE, 4), np.uint8)
    yy, xx = np.mgrid[0:RIPPLE, 0:RIPPLE]
    r = np.hypot(xx + 0.5 - RIPPLE / 2, yy + 0.5 - RIPPLE / 2)
    for r0, r1, alfa in ((6.5, 7.6, 230), (5.5, 6.5, 140), (4.5, 5.5, 60)):
        img[(r >= r0) & (r < r1)] = (*PALETA["ripple"], alfa)
    return img


def construir():
    rng = np.random.default_rng(4242)
    atlas = np.zeros((ATLAS, ATLAS, 4), np.uint8)
    rects, pieles = {}, {}
    pw, ph = SECTORES * CELDA, TRAMOS * CELDA
    x, y = 0, 0
    for v in VARIEDADES:
        for parte in ("HEAD", "THORAX", "ABDOMEN", "TIP"):
            if x + pw > ATLAS:
                x, y = 0, y + ph + 2
            atlas[y:y + ph, x:x + pw] = piel(v, parte, rng)
            pieles[f"{parte}_{v.upper()}"] = (x, y)
            x += pw + 2
    y += ph + 4
    for v in VARIEDADES:
        atlas[y:y + WING_H, 0:WING_W] = ala(v, rng)
        rects[f"WING_{v.upper()}"] = (0, y, WING_W, WING_H)
        y += WING_H + 2
    y += 2
    x = 0
    for nombre, color in (("HEAD_FRONT_CAP", (0x26, 0x28, 0x24)), ("ABDOMEN_BACK_CAP", PALETA["black"]),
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

    tex = os.path.join(RAIZ, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
    Image.fromarray(atlas, "RGBA").save(os.path.join(tex, "damselfly.png"))
    escribir_java(rects, pieles)
    salidas(atlas, rects, pieles)


def escribir_java(rects, pieles):
    def rect(t):
        return f"AtlasRects.Rect.of({t[0]}, {t[1]}, {t[2]}, {t[3]})"

    lineas = [
        "package com.tinywildlife.render;",
        "",
        "/**",
        " * Zonas del atlas de la damisela (256x256). GENERADO por tools/damselfly/arte.py: no editar a mano, regenerar.",
        " * Pieles a color final por variedad (cabeza, torax, abdomen de los eslabones 1 y 2, y punta del 3); un ala por variedad (las 4",
        " * son iguales) con la raiz en u1 y el borde de ataque en v0; onda de agua. Los ojos van en gris claro: el color lo pone el modelo.",
        " */",
        "final class DamselflyAtlasRects {",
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
        f"    static final AtlasRects.Skin[] TIPS = {{{tabla('TIP')}}};",
        f"    static final AtlasRects.Rect[] WINGS = {{{tabla('WING')}}};",
        "    /** Color de ojo por variedad (RGB 0 a 255), en el mismo orden. */",
        "    static final int[][] EYE_COLORS = {" + ", ".join(
            "{" + ", ".join(str(c) for c in PALETA[v]["eye"]) + "}" for v in VARIEDADES) + "};",
        "",
        f"    static final InsectAtlas SPEC = new InsectAtlas(HEAD_{VARIEDADES[0].upper()}, THORAX_{VARIEDADES[0].upper()}, "
        f"ABDOMEN_{VARIEDADES[0].upper()}, HEAD_FRONT_CAP,",
        "            ABDOMEN_BACK_CAP, EYE, EYE_GLINT);",
        "",
        "    private DamselflyAtlasRects() {",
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
    ruta = os.path.join(RAIZ, "src", "main", "java", "com", "tinywildlife", "render", "DamselflyAtlasRects.java")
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
    lienzo.save(os.path.join(out, "plantilla_damselfly.png"))
    # Contacto: de arriba, cada variedad con las 4 alas abiertas y, al lado, plegadas sobre el abdomen; fondo de agua.
    img = Image.fromarray(atlas, "RGBA")
    ancho = 100
    contacto = Image.new("RGBA", (len(VARIEDADES) * ancho * 4, 64 * 4), (0x3A, 0x5A, 0x70, 255))
    for i, v in enumerate(VARIEDADES):
        x0 = i * ancho
        cy = 26
        wx, wy, ww, wh = rects[f"WING_{v.upper()}"]
        ala_img = img.crop((wx, wy, wx + ww, wy + wh))
        for fila in (cy - 7, cy + 1):
            der = ala_img.transpose(Image.FLIP_LEFT_RIGHT)
            contacto.alpha_composite(der.resize((der.width * 4, der.height * 4), Image.NEAREST), ((x0 + 52) * 4, fila * 4))
            contacto.alpha_composite(ala_img.resize((ala_img.width * 4, ala_img.height * 4), Image.NEAREST),
                                     ((x0 + 48 - ala_img.width) * 4, fila * 4))
        tiras = [(pieles[f"HEAD_{v.upper()}"], 3, 7), (pieles[f"THORAX_{v.upper()}"], 6, 4),
                 (pieles[f"ABDOMEN_{v.upper()}"], 8, 2), (pieles[f"ABDOMEN_{v.upper()}"], 8, 2), (pieles[f"TIP_{v.upper()}"], 8, 2)]
        y = cy - 12
        for (px, py), largo, anchop in tiras:
            dorso = Image.new("RGBA", (2 * CELDA, TRAMOS * CELDA))
            dorso.alpha_composite(img.crop((px + 7 * CELDA, py, px + 8 * CELDA, py + TRAMOS * CELDA)), (0, 0))
            dorso.alpha_composite(img.crop((px, py, px + CELDA, py + TRAMOS * CELDA)), (CELDA, 0))
            parte = dorso.resize((anchop, largo), Image.NEAREST)
            contacto.alpha_composite(parte.resize((anchop * 4, largo * 4), Image.NEAREST), ((x0 + 50 - anchop // 2) * 4, y * 4))
            y += largo
        ojo = PALETA[v]["eye"]
        dd = ImageDraw.Draw(contacto)
        for lado in (-1, 1):
            ex = (x0 + 50 + lado * 4) * 4
            dd.ellipse((ex - 6, (cy - 12) * 4 - 2, ex + 6, (cy - 12) * 4 + 10), fill=(*ojo, 255))
    contacto.save(os.path.join(out, "contacto_damselfly.png"))


if __name__ == "__main__":
    construir()
