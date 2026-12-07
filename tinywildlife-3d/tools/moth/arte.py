"""Polilla F1: procesa las hojas de alas (IA) y arma el atlas, la sombra y MothAtlasRects.java.

Uso (desde tinywildlife-3d/):  python -I tools/moth/arte.py [--hojas RUTA]
Lee:      tools/moth/hojas/polilla_<variedad>_hoja.png (gris, esfinge, tigre, luna, atlas; 2x2: arriba dorsal, abajo ventral)
Escribe:  textures/entity/moth.png (256x256), moth_shadow.png, render/MothAtlasRects.java, tools/moth/previas/ (no van al zip)
Reusa el procesado de tools/butterfly/arte.py; aca solo lo que cambia (POLILLA_PROMPTS F1):
  - gris: a grises, 8 niveles (k-means 1D, el mas claro fijado en 255); el color lo da el tinte de cada variedad gris_*.
  - ventanas (atlas): magenta en la hoja -> alfa 0; la mascara dorsal manda, los huecos interiores no se rellenan.
  - la ventral se espeja solo si asi coincide mejor con la dorsal (la IA no siempre respeta "base a la izquierda").
  - cuerpo mas peludo, antena plumosa con dientes de alfa (dos anchos: hembra y macho).
"""
import argparse
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

AQUI = os.path.dirname(os.path.abspath(__file__))
RAIZ = os.path.normpath(os.path.join(AQUI, "..", ".."))
sys.path.insert(0, os.path.join(AQUI, "..", "butterfly"))
import arte as base  # noqa: E402  (tools/butterfly/arte.py)

# --- Datos ------------------------------------------------------------------------------------------------
# Columnas del atlas. Las tres variedades gris_* del JSON usan la columna "grey".
COLUMNAS = [
    ("grey", "polilla_gris_hoja.png", True),
    ("hawk", "polilla_esfinge_hoja.png", False),
    ("tiger", "polilla_tigre_hoja.png", False),
    ("luna", "polilla_luna_hoja.png", False),
    ("atlas", "polilla_atlas_hoja.png", False),
]
# Variedad del JSON -> columna.
VARIEDADES = [
    ("grey_sand", "grey"), ("grey_forest", "grey"), ("grey_taiga", "grey"),
    ("hawk", "hawk"), ("tiger", "tiger"), ("luna", "luna"), ("atlas", "atlas"),
]
NIVELES_GRIS = 8
PALETA = dict(base.PALETA, pelo=(215, 215, 215))
MARCAS = {"pelo_cabeza": 0.7, "pelo_torax": 0.95, "pelo_abdomen": 0.6, "bandas_abdomen": 5}
ANTENA_LARGO = 16


def gris_8(rgb, mask):
    """Grises cuantizados a 8 niveles con k-means 1D; el nivel mas claro sube a 255."""
    lum = rgb @ np.array([0.299, 0.587, 0.114])
    pts = lum[mask]
    centros = np.quantile(pts, np.linspace(0, 1, NIVELES_GRIS))
    for _ in range(base.ITERACIONES_KMEANS):
        et = np.abs(pts[:, None] - centros[None]).argmin(1)
        for j in range(NIVELES_GRIS):
            if (et == j).any():
                centros[j] = pts[et == j].mean()
    centros = np.sort(centros)
    centros = centros * (255.0 / max(centros[-1], 1.0))
    q = centros[np.abs(lum[..., None] - centros[None, None]).argmin(-1)]
    out = np.repeat(q[..., None], 3, axis=2)
    return np.where(mask[..., None], out, 0)


def iou(a, b):
    return (a & b).sum() / max(1, (a | b).sum())


def procesar_hoja(ruta, gris):
    rgb = np.asarray(Image.open(ruta).convert("RGB"))
    opaco = base.erosionar(~base.fondo(rgb))
    cajas = base.separar(opaco)
    recortes = [(rgb[y0:y1, x0:x1], opaco[y0:y1, x0:x1]) for (y0, y1, x0, x1) in cajas]
    largo, _ = base.borde_de_ataque(recortes[0][1])
    factor = base.BORDE_ATAQUE / largo
    for c, m in recortes[:2]:
        factor = min(factor, base.CELDA_W / m.shape[1], base.CELDA_H / m.shape[0])
    if factor < base.BORDE_ATAQUE / largo - 1e-6:
        print(f"  {os.path.basename(ruta)}: escala reducida a {factor * largo:.1f} texels de borde de ataque para entrar en la celda")
    alas, espejos = [], []
    for parte in range(2):
        cd, md = recortes[parte]
        cv, mv = recortes[parte + 2]
        h, w = md.shape

        def ajustar(c, m):
            c2 = np.asarray(Image.fromarray(c).resize((w, h), Image.NEAREST))
            m2 = np.asarray(Image.fromarray(m.astype(np.uint8) * 255).resize((w, h), Image.NEAREST)) > 127
            return c2, m2

        tal, tal_m = ajustar(cv, mv)
        esp, esp_m = ajustar(cv[:, ::-1], mv[:, ::-1])
        espejar = iou(esp_m, md) > iou(tal_m, md)
        espejos.append(espejar)
        cv, mv = (esp, esp_m) if espejar else (tal, tal_m)
        # Solo se rellena dentro de la silueta dorsal: las ventanas (fuera de ella) quedan transparentes.
        cv = base.rellenar_huecos(cv, mv & md, md)
        tw, th = max(1, round(w * factor)), max(1, round(h * factor))
        _, raiz_v = base.borde_de_ataque(md)
        dor, alfa = base.reducir(cd, md, tw, th)
        ven, _ = base.reducir(cv, md, tw, th)
        if gris:
            dor, ven = gris_8(dor, alfa), gris_8(ven, alfa)
        else:
            dor = base.kmeans_rgb(dor, alfa, base.COLORES_POR_ALA)
            ven = base.kmeans_rgb(ven, alfa, base.COLORES_POR_ALA)
        alas.append((dor.astype(np.uint8), ven.astype(np.uint8), alfa, raiz_v))
    print(f"  ventral espejada: delantera {espejos[0]}, trasera {espejos[1]}")
    return alas


def antena_plumosa(ancho):
    """Tira de ANTENA_LARGO x (2*ancho+1): raquis en el medio y dientes alternados de alfa que se afinan hacia la punta (u0 = base)."""
    alto = 2 * ancho + 1
    tira = np.zeros((alto, ANTENA_LARGO, 4), np.uint8)
    tira[ancho, :, :] = (*PALETA["quitina_oscura"], 255)
    for x in range(ANTENA_LARGO):
        largo = max(0, round(ancho * (1.0 - x / ANTENA_LARGO)))
        if x % 2 == 0:
            for d in range(1, largo + 1):
                tira[ancho - d, x] = (*PALETA["quitina"], 255)
                tira[ancho + d, x] = (*PALETA["quitina"], 255)
    return tira


def construir(dir_hojas):
    base.PALETA = PALETA
    atlas = np.zeros((base.ATLAS, base.ATLAS, 4), np.uint8)
    rects, raices, aspectos = [], [], []
    for col, (cid, archivo, gris) in enumerate(COLUMNAS):
        print(cid)
        alas = procesar_hoja(os.path.join(dir_hojas, archivo), gris)
        fila_rects = [None] * 4
        fila_raiz, fila_aspecto = [], []
        for parte, (dor, ven, alfa, raiz_v) in enumerate(alas):
            th, tw = alfa.shape
            for lado, color in ((0, dor), (1, ven)):
                fila = parte + 2 * lado
                x = col * base.PASO_X + base.MARGEN + (base.CELDA_W - tw)
                y = fila * base.PASO_Y + base.MARGEN
                atlas[y:y + th, x:x + tw] = base.rgba(color, alfa)
                fila_rects[fila] = (x, y, tw, th)
            fila_raiz.append(raiz_v)
            fila_aspecto.append(th / tw)
        rects.append(fila_rects)
        raices.append(fila_raiz)
        aspectos.append(fila_aspecto)

    rng = np.random.default_rng(4321)
    ancho_piel = base.SECTORES * base.CELDA_PIEL
    alto_piel = base.TRAMOS * base.CELDA_PIEL
    pieles = {}
    for n, (nombre, pelo, bandas) in enumerate((("HEAD", MARCAS["pelo_cabeza"], 0), ("THORAX", MARCAS["pelo_torax"], 0),
                                               ("ABDOMEN", MARCAS["pelo_abdomen"], MARCAS["bandas_abdomen"]))):
        x0 = n * (ancho_piel + 2)
        base.pintar_piel(atlas, x0, base.PIEL_Y, pelo, bandas, rng)
        pieles[nombre] = (x0, base.PIEL_Y)
    x = 3 * (ancho_piel + 2)
    extras = {}
    for nombre, color in (("HEAD_FRONT_CAP", PALETA["pelo"]), ("ABDOMEN_BACK_CAP", PALETA["quitina"]), ("EYE", (40, 40, 40))):
        atlas[base.PIEL_Y:base.PIEL_Y + 8, x:x + 8] = (*color, 255)
        extras[nombre] = (x, base.PIEL_Y, 8, 8)
        x += 10
    brillo = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    ImageDraw.Draw(brillo).ellipse((1, 1, 6, 6), fill=(*PALETA["brillo"], 255))
    atlas[base.PIEL_Y:base.PIEL_Y + 8, x:x + 8] = np.asarray(brillo)
    extras["EYE_GLINT"] = (x, base.PIEL_Y, 8, 8)
    y = base.PIEL_Y + alto_piel + 2
    hembra, macho = antena_plumosa(2), antena_plumosa(3)
    atlas[y:y + hembra.shape[0], 0:ANTENA_LARGO] = hembra
    extras["ANTENNA"] = (0, y, ANTENA_LARGO, hembra.shape[0])
    atlas[y:y + macho.shape[0], 18:18 + ANTENA_LARGO] = macho
    extras["ANTENNA_MALE"] = (18, y, ANTENA_LARGO, macho.shape[0])
    atlas[y:y + 1, 36:52] = (*PALETA["quitina_oscura"], 255)
    extras["PROBOSCIS"] = (36, y, 16, 1)
    atlas[y:y + 2, 54:66] = (*PALETA["quitina_oscura"], 255)
    extras["LEG"] = (54, y, 12, 2)

    tex = os.path.join(RAIZ, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
    Image.fromarray(atlas, "RGBA").save(os.path.join(tex, "moth.png"))
    base.guardar_sombra(os.path.join(tex, "moth_shadow.png"))
    escribir_java(rects, raices, aspectos, pieles, extras)
    previas(atlas, rects)


def escribir_java(rects, raices, aspectos, pieles, extras):
    def rect(t):
        return f"AtlasRects.Rect.of({t[0]}, {t[1]}, {t[2]}, {t[3]})"

    columnas = [c for c, _, _ in COLUMNAS]
    lineas = [
        "package com.tinywildlife.render;",
        "",
        "/**",
        " * Zonas del atlas de la polilla (256x256), en texels. GENERADO por tools/moth/arte.py: no editar a mano, regenerar.",
        " * Igual que ButterflyAtlasRects: WING[columna][parte] (0 delantera dorsal, 1 trasera dorsal, 2 delantera ventral, 3 trasera",
        " * ventral), raiz en u1 y borde de ataque en v0. COLUMN_OF_VARIETY: columna de cada variedad del JSON (las gris_* comparten).",
        " */",
        "final class MothAtlasRects {",
        "    static final String[] VARIETIES = {" + ", ".join(f'"{v}"' for v, _ in VARIEDADES) + "};",
        "    static final int[] COLUMN_OF_VARIETY = {" + ", ".join(str(columnas.index(c)) for _, c in VARIEDADES) + "};",
        "    static final AtlasRects.Rect[][] WING = {",
    ]
    for fila in rects:
        lineas.append("            {" + ", ".join(rect(r) for r in fila) + "},")
    lineas.append("    };")
    for nombre, tabla in (("ROOT_V", raices), ("ASPECT", aspectos)):
        lineas.append(f"    static final float[][] {nombre} = {{")
        for f in tabla:
            lineas.append("            {" + ", ".join(f"{v:.3f}f" for v in f) + "},")
        lineas.append("    };")
    for nombre, (x, y) in pieles.items():
        lineas.append(f"    static final AtlasRects.Skin {nombre} = skin({x}, {y});")
    for nombre, t in extras.items():
        lineas.append(f"    static final AtlasRects.Rect {nombre} = {rect(t)};")
    lineas += [
        "",
        "    static final InsectAtlas SPEC = new InsectAtlas(HEAD, THORAX, ABDOMEN, HEAD_FRONT_CAP, ABDOMEN_BACK_CAP, EYE, EYE_GLINT);",
        "",
        "    private MothAtlasRects() {",
        "    }",
        "",
        "    private static AtlasRects.Skin skin(int x, int y) {",
        f"        AtlasRects.Rect[][] cells = new AtlasRects.Rect[{base.TRAMOS}][{base.SECTORES}];",
        "        for (int j = 0; j < cells.length; j++) {",
        "            for (int k = 0; k < cells[j].length; k++) {",
        f"                cells[j][k] = AtlasRects.Rect.of(x + k * {base.CELDA_PIEL}, y + j * {base.CELDA_PIEL}, {base.CELDA_PIEL}, {base.CELDA_PIEL});",
        "            }",
        "        }",
        "        return new AtlasRects.Skin(cells);",
        "    }",
        "}",
        "",
    ]
    ruta = os.path.join(RAIZ, "src", "main", "java", "com", "tinywildlife", "render", "MothAtlasRects.java")
    with open(ruta, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lineas))


def previas(atlas, rects):
    out = os.path.join(AQUI, "previas")
    os.makedirs(out, exist_ok=True)
    grande = Image.fromarray(atlas, "RGBA").resize((base.ATLAS * 3, base.ATLAS * 3), Image.NEAREST)
    lienzo = Image.new("RGBA", grande.size, (255, 0, 255, 255))
    lienzo.alpha_composite(grande)
    d = ImageDraw.Draw(lienzo)
    nombres = ["fore dorsal", "hind dorsal", "fore ventral", "hind ventral"]
    for col, fila in enumerate(rects):
        for parte, (x, y, w, h) in enumerate(fila):
            d.rectangle((x * 3, y * 3, (x + w) * 3 - 1, (y + h) * 3 - 1), outline=(0, 255, 0, 255))
            d.text((x * 3 + 2, y * 3 + 2), f"{COLUMNAS[col][0]}\n{nombres[parte]}", fill=(255, 255, 255, 255))
    lienzo.save(os.path.join(out, "plantilla_moth.png"))
    contacto = Image.new("RGBA", (5 * 110 * 2, 90 * 4), (255, 0, 255, 255))
    img = Image.fromarray(atlas, "RGBA")
    for col, fila in enumerate(rects):
        for lado in range(2):
            for parte in range(2):
                x, y, w, h = fila[parte + 2 * lado]
                ala = img.crop((x, y, x + w, y + h))
                pos = (col * 220 + 110 - w * 2, lado * 180 + (0 if parte == 0 else 60))
                contacto.alpha_composite(ala.resize((w * 2, h * 2), Image.NEAREST), pos)
                contacto.alpha_composite(ala.transpose(Image.FLIP_LEFT_RIGHT).resize((w * 2, h * 2), Image.NEAREST),
                                         (col * 220 + 110, pos[1]))
    contacto.save(os.path.join(out, "contacto_moth.png"))


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--hojas", default=os.path.join(AQUI, "hojas"))
    a = p.parse_args()
    if not os.path.isdir(a.hojas):
        sys.exit(f"no existe {a.hojas}")
    construir(a.hojas)


if __name__ == "__main__":
    main()
