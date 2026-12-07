"""Abejorro F1: arte por codigo (sin IA). Escribe el atlas 128x128, BumblebeeAtlasRects.java y las previas.

Uso (desde tinywildlife-3d/):  python -I tools/bumblebee/arte.py
Escribe:  textures/entity/bumblebee.png, render/BumblebeeAtlasRects.java, tools/bumblebee/previas/ (no van al zip)
La sombra es la de la mariposa (butterfly_shadow.png): no se duplica (ARTE_CODIGO_BASE).
Retocar: PALETA y MARCAS (ARTE_ABEJORRO.md) y regenerar. Todo es placeholder: "arte por codigo, retocar si no gusta".
"""
import os

import numpy as np
from PIL import Image, ImageDraw

AQUI = os.path.dirname(os.path.abspath(__file__))
RAIZ = os.path.normpath(os.path.join(AQUI, "..", ".."))

# --- Datos (ARTE_ABEJORRO.md) ------------------------------------------------------------------------------
PALETA = {
    "black_body": (0x15, 0x14, 0x1A),
    "black_hair": (0x34, 0x30, 0x34),
    "red_body": (0x1D, 0x1B, 0x1F),
    "red_tail": (0xC7, 0x6C, 0x40),
    "membrane": (0x8F, 0x8B, 0x86),
    "vein": (0x51, 0x47, 0x44),
    "pollen": (255, 255, 255),
    "eye": (0x10, 0x10, 0x12),
    "glint": (255, 255, 255),
    "leg": (0x18, 0x16, 0x1A),
}
# Bandas por datos: (variedad, parte, tramo desde, tramo hasta, color). black sin bandas; red_tailed los 2 ultimos tramos.
MARCAS = {
    "bands": [("red_tailed", "ABDOMEN", 2, 3, "red_tail")],
    "pelo_brillo": 0.12,      # +-12 % de brillo, ruido de valor en 2 octavas
    "pelo_grumo": 3.5,        # tamano del grumo (texels)
    "pelo_claro": 0.05,       # texels claros sueltos
}
VARIEDADES = ["black", "red_tailed"]
CUERPO = {"black": "black_body", "red_tailed": "red_body"}

ATLAS = 128
ESCALA = 256 // ATLAS
SECTORES, TRAMOS, CELDA = 8, 4, 4   # piel de 8 sectores x 4 tramos (malla de 5 anillos de InsectModel), celdas de 4x4
ALA_W, ALA_H = 24, 10
ABANICO_W, ABANICO_H = 32, 16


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
    w, h = SECTORES * CELDA, TRAMOS * CELDA
    base = np.zeros((h, w, 3), np.float32)
    base[:] = PALETA[CUERPO[variedad]]
    if parte == "THORAX":
        base[:] = PALETA["black_hair"] if variedad == "black" else PALETA[CUERPO[variedad]]
    for v, p, desde, hasta, color in MARCAS["bands"]:
        if v == variedad and p == parte:
            base[desde * CELDA:(hasta + 1) * CELDA] = PALETA[color]
    n = 0.65 * ruido_valor(w, h, MARCAS["pelo_grumo"], rng) + 0.35 * ruido_valor(w, h, MARCAS["pelo_grumo"] / 2, rng)
    brillo = 1 + MARCAS["pelo_brillo"] * (2 * n - 1)
    out = base * brillo[..., None]
    claros = rng.random((h, w)) < MARCAS["pelo_claro"]
    out[claros] = np.minimum(255, out[claros] * 1.2 + 30)
    # Vientre (sectores 3 a 5) un tono mas oscuro (-35 %): volumen por paleta.
    out[:, 3 * CELDA:6 * CELDA] *= 0.65
    return np.dstack([np.clip(out, 0, 255).astype(np.uint8), np.full((h, w), 255, np.uint8)])


def ala(trasera):
    """Ala plegada 24x10: membrana humo con alfa en damero (lee translucida en cutout) y nervaduras solidas. Raiz a la derecha."""
    img = np.zeros((ALA_H, ALA_W, 4), np.uint8)
    yy, xx = np.mgrid[0:ALA_H, 0:ALA_W]
    largo = ALA_W - (4 if trasera else 0)
    # Silueta: elipse alargada, la raiz contra el borde derecho.
    cx, cy = ALA_W - largo / 2, ALA_H / 2
    dentro = ((xx + 0.5 - cx) / (largo / 2)) ** 2 + ((yy + 0.5 - cy) / (ALA_H / 2 - (1.5 if trasera else 0.5))) ** 2 <= 1
    damero = (xx + yy) % 2 == 0
    img[dentro & damero] = (*PALETA["membrane"], 255)
    # Nervaduras: borde de ataque y dos venas desde la raiz.
    borde = dentro & (yy == np.clip(np.round(cy - (ALA_H / 2 - 1.5) * np.sqrt(np.clip(1 - ((xx + 0.5 - cx) / (largo / 2)) ** 2, 0, 1))), 0, ALA_H - 1))
    img[borde] = (*PALETA["vein"], 255)
    for pendiente in (0.15, 0.32):
        y = np.round(cy - 1 + (ALA_W - 1 - xx) * pendiente).astype(int)
        vena = dentro & (yy == y) & (xx > ALA_W - largo * 0.8)
        img[vena] = (*PALETA["vein"], 255)
    return img


def abanico():
    """Desenfoque de las alas en vuelo: sector de circulo 32x16 con estrias radiales, alfa en damero. Vertice (raiz) a la derecha."""
    img = np.zeros((ABANICO_H, ABANICO_W, 4), np.uint8)
    yy, xx = np.mgrid[0:ABANICO_H, 0:ABANICO_W]
    dx = ABANICO_W - 0.5 - xx
    dy = yy + 0.5 - ABANICO_H / 2
    r = np.hypot(dx, dy)
    ang = np.arctan2(dy, dx)
    dentro = (r <= ABANICO_W - 1) & (np.abs(ang) <= 0.5) & (r > 2)
    estria = (np.floor((ang + 0.5) / 0.1).astype(int) % 2 == 0)
    damero = (xx + yy) % 2 == 0
    img[dentro & (damero | estria)] = (*PALETA["membrane"], 255)
    img[dentro & estria & ~damero] = (*PALETA["vein"], 255)
    return img


def construir():
    rng = np.random.default_rng(777)
    atlas = np.zeros((ATLAS, ATLAS, 4), np.uint8)
    rects, pieles = {}, {}
    pw, ph = SECTORES * CELDA, TRAMOS * CELDA
    # Pieles: cabeza y torax compartidos (negro), abdomen por variedad.
    pos = {"HEAD": (0, 0), "THORAX": (pw + 2, 0), "ABDOMEN_BLACK": (2 * (pw + 2), 0), "ABDOMEN_RED_TAILED": (0, ph + 2)}
    for nombre, (x, y) in pos.items():
        variedad = "red_tailed" if nombre.endswith("RED_TAILED") else "black"
        parte = "ABDOMEN" if nombre.startswith("ABDOMEN") else nombre
        atlas[y:y + ph, x:x + pw] = piel(variedad, parte, rng)
        pieles[nombre] = (x, y)
    y = 2 * (ph + 2)
    atlas[y:y + ALA_H, 0:ALA_W] = ala(False)
    rects["WING_FORE"] = (0, y, ALA_W, ALA_H)
    atlas[y:y + ALA_H, ALA_W + 2:2 * ALA_W + 2] = ala(True)
    rects["WING_HIND"] = (ALA_W + 2, y, ALA_W, ALA_H)
    y2 = y + ALA_H + 2
    atlas[y2:y2 + ABANICO_H, 0:ABANICO_W] = abanico()
    rects["FAN"] = (0, y2, ABANICO_W, ABANICO_H)
    x = ABANICO_W + 2
    for nombre, color, tam in (("HEAD_FRONT_CAP", PALETA["black_hair"], 8), ("ABDOMEN_BACK_CAP", PALETA["black_body"], 8),
                               ("EYE", PALETA["eye"], 8)):
        atlas[y2:y2 + tam, x:x + tam] = (*color, 255)
        rects[nombre] = (x, y2, tam, tam)
        x += tam + 2
    brillo = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    ImageDraw.Draw(brillo).ellipse((1, 1, 6, 6), fill=(*PALETA["glint"], 255))
    atlas[y2:y2 + 8, x:x + 8] = np.asarray(brillo)
    rects["EYE_GLINT"] = (x, y2, 8, 8)
    x += 10
    atlas[y2:y2 + 2, x:x + 2] = (*PALETA["pollen"], 255)
    rects["POLLEN"] = (x, y2, 2, 2)
    y3 = y2 + 10
    atlas[y3:y3 + 2, x - 10:x + 2] = (*PALETA["leg"], 255)
    rects["ANTENNA"] = (x - 10, y3, 12, 2)
    atlas[y3 + 4:y3 + 5, x - 10:x + 2] = (*PALETA["leg"], 255)
    rects["PROBOSCIS"] = (x - 10, y3 + 4, 12, 1)
    atlas[y3 + 7:y3 + 9, x - 10:x + 2] = (*PALETA["leg"], 255)
    rects["LEG"] = (x - 10, y3 + 7, 12, 2)

    tex = os.path.join(RAIZ, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
    Image.fromarray(atlas, "RGBA").save(os.path.join(tex, "bumblebee.png"))
    escribir_java(rects, pieles)
    previas(atlas, rects, pieles)


def escribir_java(rects, pieles):
    # AtlasRects.Rect.of normaliza contra 256: con un atlas de 128 cada coordenada va por 2 (ESCALA).
    def rect(t):
        return f"AtlasRects.Rect.of({t[0] * ESCALA}, {t[1] * ESCALA}, {t[2] * ESCALA}, {t[3] * ESCALA})"

    lineas = [
        "package com.tinywildlife.render;",
        "",
        "/**",
        " * Zonas del atlas del abejorro (128x128). GENERADO por tools/bumblebee/arte.py: no editar a mano, regenerar.",
        " * AtlasRects.Rect.of normaliza contra 256, asi que las coordenadas van en texels x2. Pieles a color final (cabeza y torax",
        " * comunes, abdomen por variedad); alas plegadas y abanico con la raiz en u1 y el borde de ataque en v0.",
        " */",
        "final class BumblebeeAtlasRects {",
    ]
    for nombre, (x, y) in pieles.items():
        lineas.append(f"    static final AtlasRects.Skin {nombre} = skin({x * ESCALA}, {y * ESCALA});")
    for nombre, t in rects.items():
        lineas.append(f"    static final AtlasRects.Rect {nombre} = {rect(t)};")
    lineas += [
        "",
        "    static final InsectAtlas SPEC = new InsectAtlas(HEAD, THORAX, ABDOMEN_BLACK, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);",
        "",
        "    private BumblebeeAtlasRects() {",
        "    }",
        "",
        "    private static AtlasRects.Skin skin(int x, int y) {",
        f"        AtlasRects.Rect[][] cells = new AtlasRects.Rect[{TRAMOS}][{SECTORES}];",
        "        for (int j = 0; j < cells.length; j++) {",
        "            for (int k = 0; k < cells[j].length; k++) {",
        f"                cells[j][k] = AtlasRects.Rect.of(x + k * {CELDA * ESCALA}, y + j * {CELDA * ESCALA}, {CELDA * ESCALA}, "
        f"{CELDA * ESCALA});",
        "            }",
        "        }",
        "        return new AtlasRects.Skin(cells);",
        "    }",
        "}",
        "",
    ]
    ruta = os.path.join(RAIZ, "src", "main", "java", "com", "tinywildlife", "render", "BumblebeeAtlasRects.java")
    with open(ruta, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lineas))


def previas(atlas, rects, pieles):
    out = os.path.join(AQUI, "previas")
    os.makedirs(out, exist_ok=True)
    k = 6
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
    lienzo.save(os.path.join(out, "plantilla_bumblebee.png"))
    # Contacto: perfil plano de cada variedad (cabeza, torax, abdomen) con el ala plegada encima, a 4x.
    img = Image.fromarray(atlas, "RGBA")
    contacto = Image.new("RGBA", (2 * 60 * 4, 30 * 4), (255, 0, 255, 255))
    for i, v in enumerate(VARIEDADES):
        x0 = i * 60
        ab = pieles["ABDOMEN_BLACK" if v == "black" else "ABDOMEN_RED_TAILED"]
        tiras = [(pieles["HEAD"], 8), (pieles["THORAX"], 16), (ab, 20)]
        x = x0 + 52
        for (px, py), largo in tiras:
            parte = img.crop((px, py, px + CELDA * 3, py + TRAMOS * CELDA)).resize((largo, 12), Image.NEAREST)
            x -= largo
            contacto.alpha_composite(parte.rotate(0).resize((largo * 4, 48), Image.NEAREST), (x * 4, 40))
        w = rects["WING_FORE"]
        contacto.alpha_composite(img.crop((w[0], w[1], w[0] + w[2], w[1] + w[3])).resize((w[2] * 4, w[3] * 4), Image.NEAREST),
                                 ((x0 + 22) * 4, 20))
    contacto.save(os.path.join(out, "contacto_bumblebee.png"))


if __name__ == "__main__":
    construir()
