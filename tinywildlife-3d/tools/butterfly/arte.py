"""Mariposa F1: procesa las hojas de alas (IA) y arma el atlas, la sombra y ButterflyAtlasRects.java.

Uso (desde tinywildlife-3d/):  python -I tools/butterfly/arte.py [--hojas RUTA]
Lee:      tools/butterfly/hojas/mariposa_<especie>_hoja.png (una por variedad, 2x2: arriba dorsal, abajo ventral; delantera | trasera)
Escribe:  src/main/resources/assets/tinywildlife/textures/entity/butterfly.png (atlas 256x256)
          src/main/resources/assets/tinywildlife/textures/entity/butterfly_shadow.png (ovalo 16x16, 3 escalones de alfa)
          src/main/java/com/tinywildlife/render/ButterflyAtlasRects.java (constantes; no se escriben a mano)
          tools/butterfly/previas/plantilla_butterfly.png y contacto_butterfly.png (para mirar; no van al zip)
Dependencias: numpy, Pillow.

Cuerpo, antenas, patas, probóscide y sombra van por codigo (PALETA y MARCAS): retocar aca y regenerar.
"""
import argparse
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

AQUI = os.path.dirname(os.path.abspath(__file__))
RAIZ = os.path.normpath(os.path.join(AQUI, "..", ".."))

# --- Datos, no codigo -------------------------------------------------------------------------------------
# Orden de columnas del atlas = orden de variedades del JSON (butterfly.json) y del indice que usa el modelo.
VARIEDADES = [
    ("monarch", "mariposa_monarca_hoja.png"),
    ("white", "mariposa_blanca_hoja.png"),
    ("blue_morpho", "mariposa_morfo_hoja.png"),
    ("swallowtail", "mariposa_golondrina_hoja.png"),
    ("painted_lady", "mariposa_vanesa_hoja.png"),
]

# Cuerpo en grises (se tine al dibujar con el tint de la variedad): dos grises de quitina y el pelo claro.
PALETA = {
    "quitina_oscura": (70, 70, 70),
    "quitina": (120, 120, 120),
    "pelo": (200, 200, 200),
    "ojo": (150, 150, 150),
    "brillo": (255, 255, 255),
}
# Marcas del cuerpo: fraccion de celdas con pelo por parte (el torax es el mas peludo) y bandas del abdomen.
MARCAS = {
    "pelo_cabeza": 0.25,
    "pelo_torax": 0.55,
    "pelo_abdomen": 0.15,
    "bandas_abdomen": 4,
}

# --- Procesado (F1 del documento) ----------------------------------------------------------------------
ATLAS = 256
CELDA_W, CELDA_H, MARGEN = 44, 36, 2
PASO_X, PASO_Y = CELDA_W + 2 * MARGEN, CELDA_H + 2 * MARGEN
BORDE_ATAQUE = 40.0          # texels del borde de ataque del ala delantera dorsal: fija la escala de toda la hoja
TRAMO_MINIMO = 40            # tramos de la proyeccion mas cortos que esto son ruido
COLORES_POR_ALA = 12
ITERACIONES_KMEANS = 12
UMBRAL_ALFA = 0.5

# Piel del cuerpo: 8 sectores por 4 tramos, celdas de 4x4 (el cuerpo es fino: no hace falta mas).
SECTORES, TRAMOS, CELDA_PIEL = 8, 4, 4
PIEL_Y = 4 * PASO_Y + 2      # debajo de las alas
SOMBRA = 16


def fondo(rgb):
    r, g, b = rgb[..., 0].astype(int), rgb[..., 1].astype(int), rgb[..., 2].astype(int)
    return (r > 150) & (b > 150) & (g < 110) & ((r - g) > 100) & ((b - g) > 100)


def erosionar(mask):
    """Erosion de 1 px (vecindad 3x3): se come el halo rosado del borde."""
    m = mask.copy()
    p = np.pad(mask, 1, constant_values=False)
    for dy in (0, 1, 2):
        for dx in (0, 1, 2):
            m &= p[dy:dy + mask.shape[0], dx:dx + mask.shape[1]]
    return m


def tramos(perfil):
    out, inicio = [], None
    for i, v in enumerate(list(perfil) + [0]):
        if v and inicio is None:
            inicio = i
        elif not v and inicio is not None:
            if i - inicio >= TRAMO_MINIMO:
                out.append((inicio, i))
            inicio = None
    return out


def separar(mask):
    """Cuatro cajas (y0, y1, x0, x1): [delantera dorsal, trasera dorsal, delantera ventral, trasera ventral]."""
    filas = tramos(mask.any(axis=1))
    if len(filas) != 2:
        raise SystemExit(f"se esperaban 2 filas de alas, hay {len(filas)}")
    cajas = []
    for y0, y1 in filas:
        cols = tramos(mask[y0:y1].any(axis=0))
        if len(cols) != 2:
            raise SystemExit(f"se esperaban 2 alas por fila, hay {len(cols)}")
        for x0, x1 in cols:
            sub = mask[y0:y1, x0:x1]
            ys = np.where(sub.any(axis=1))[0]
            cajas.append((y0 + ys[0], y0 + ys[-1] + 1, x0, x1))
    return cajas


def borde_de_ataque(mask):
    """Del apice (arriba a la izquierda) a la base (el punto mas a la derecha): asi esta dibujada el ala dorsal."""
    ys, xs = np.nonzero(mask)
    apice = np.argmin(xs + ys)
    base = np.argmax(xs * 4 - ys)
    return float(np.hypot(xs[apice] - xs[base], ys[apice] - ys[base])), ys[base] / mask.shape[0]


def rellenar_huecos(rgb, opaco, objetivo):
    """Pixeles de la silueta dorsal sin color ventral: toman el del vecino opaco mas cercano (dilatacion iterativa)."""
    rgb = rgb.copy()
    lleno = opaco.copy()
    falta = objetivo & ~lleno
    while falta.any():
        avance = False
        for dy, dx in ((0, 1), (0, -1), (1, 0), (-1, 0)):
            fuente = np.roll(np.roll(lleno, dy, axis=0), dx, axis=1)
            color = np.roll(np.roll(rgb, dy, axis=0), dx, axis=1)
            tomar = falta & fuente
            if tomar.any():
                rgb[tomar] = color[tomar]
                lleno |= tomar
                falta &= ~tomar
                avance = True
        if not avance:
            break
    return rgb


def reducir(rgb, alfa, w, h):
    """Promedio premultiplicado por alfa y umbral de alfa 0.5."""
    a = alfa.astype(np.float32)
    pre = np.dstack([rgb.astype(np.float32) * a[..., None], a * 255.0])
    img = Image.fromarray(np.clip(pre, 0, 255).astype(np.uint8), "RGBA").resize((w, h), Image.BOX)
    arr = np.asarray(img).astype(np.float32)
    al = arr[..., 3] / 255.0
    color = np.where(al[..., None] > 1e-4, arr[..., :3] / np.maximum(al[..., None], 1e-4), 0)
    return np.clip(color, 0, 255), al >= UMBRAL_ALFA


def kmeans_rgb(rgb, mask, k):
    """Cuantiza en RGB a k colores (12 iteraciones). Centros iniciales repartidos por luminancia."""
    pts = rgb[mask].reshape(-1, 3)
    if len(pts) == 0:
        return rgb
    lum = pts @ np.array([0.299, 0.587, 0.114])
    orden = np.argsort(lum)
    centros = pts[orden[np.linspace(0, len(pts) - 1, k).astype(int)]].astype(np.float64)
    for _ in range(ITERACIONES_KMEANS):
        d = ((pts[:, None, :] - centros[None]) ** 2).sum(-1)
        etiqueta = d.argmin(1)
        for j in range(k):
            sel = pts[etiqueta == j]
            if len(sel):
                centros[j] = sel.mean(0)
    d = ((pts[:, None, :] - centros[None]) ** 2).sum(-1)
    out = rgb.copy()
    out[mask] = centros[d.argmin(1)]
    return out


def procesar_hoja(ruta):
    rgb = np.asarray(Image.open(ruta).convert("RGB"))
    opaco = erosionar(~fondo(rgb))
    cajas = separar(opaco)
    recortes = [(rgb[y0:y1, x0:x1], opaco[y0:y1, x0:x1]) for (y0, y1, x0, x1) in cajas]
    # Ventrales: el prompt pide la base a la izquierda, pero la IA no siempre lo respeta. Se espeja solo si asi coincide mejor
    # con la silueta dorsal (IoU de las mascaras en la caja de la dorsal).
    for i in (2, 3):
        c, m = recortes[i]
        h, w = recortes[i - 2][1].shape
        tal = np.asarray(Image.fromarray(m.astype(np.uint8) * 255).resize((w, h), Image.NEAREST)) > 127
        esp = tal[:, ::-1]
        dor = recortes[i - 2][1]
        if (esp & dor).sum() / max(1, (esp | dor).sum()) > (tal & dor).sum() / max(1, (tal | dor).sum()):
            recortes[i] = (c[:, ::-1], m[:, ::-1])
    largo, _ = borde_de_ataque(recortes[0][1])
    factor = BORDE_ATAQUE / largo
    # Si un ala no entra en la celda, se achica toda la hoja con el mismo factor (y se avisa).
    for c, m in recortes[:2]:
        factor = min(factor, CELDA_W / m.shape[1], CELDA_H / m.shape[0])
    if factor < BORDE_ATAQUE / largo - 1e-6:
        print(f"  {os.path.basename(ruta)}: escala reducida a {factor * largo:.1f} texels de borde de ataque para entrar en la celda")
    alas = []
    for parte in range(2):
        cd, md = recortes[parte]
        cv, mv = recortes[parte + 2]
        h, w = md.shape
        # La ventral se ajusta a la caja de la dorsal y se recorta con su mascara.
        cv = np.asarray(Image.fromarray(cv).resize((w, h), Image.NEAREST))
        mv = np.asarray(Image.fromarray(mv.astype(np.uint8) * 255).resize((w, h), Image.NEAREST)) > 127
        cv = rellenar_huecos(cv, mv, md)
        tw, th = max(1, round(w * factor)), max(1, round(h * factor))
        _, raiz_v = borde_de_ataque(md)
        dor, alfa = reducir(cd, md, tw, th)
        ven, _ = reducir(cv, md, tw, th)
        dor = kmeans_rgb(dor, alfa, COLORES_POR_ALA)
        ven = kmeans_rgb(ven, alfa, COLORES_POR_ALA)
        alas.append((dor.astype(np.uint8), ven.astype(np.uint8), alfa, raiz_v))
    return alas


def rgba(color, alfa):
    return np.dstack([color, np.where(alfa, 255, 0).astype(np.uint8)])


def pintar_piel(atlas, x0, y0, pelo, bandas, rng):
    for j in range(TRAMOS):
        for k in range(SECTORES):
            base = PALETA["quitina_oscura"] if (bandas and j % 2 == 1) else PALETA["quitina"]
            # Vientre (sectores 3 a 5) un tono mas oscuro: el volumen sale de la paleta, no de un degradado.
            if 3 <= k <= 5:
                base = PALETA["quitina_oscura"]
            for py in range(CELDA_PIEL):
                for px in range(CELDA_PIEL):
                    c = PALETA["pelo"] if rng.random() < pelo * 0.5 else base
                    atlas[y0 + j * CELDA_PIEL + py, x0 + k * CELDA_PIEL + px] = (*c, 255)


def construir(dir_hojas):
    atlas = np.zeros((ATLAS, ATLAS, 4), np.uint8)
    rects, raices, aspectos = [], [], []
    for col, (vid, archivo) in enumerate(VARIEDADES):
        print(vid)
        alas = procesar_hoja(os.path.join(dir_hojas, archivo))
        fila_rects = [None] * 4
        fila_raiz, fila_aspecto = [], []
        for parte, (dor, ven, alfa, raiz_v) in enumerate(alas):
            th, tw = alfa.shape
            for lado, color in ((0, dor), (1, ven)):
                fila = parte + 2 * lado
                x = col * PASO_X + MARGEN + (CELDA_W - tw)   # base contra el borde derecho de la celda
                y = fila * PASO_Y + MARGEN
                atlas[y:y + th, x:x + tw] = rgba(color, alfa)
                fila_rects[fila] = (x, y, tw, th)
            fila_raiz.append(raiz_v)
            fila_aspecto.append(th / tw)
        rects.append(fila_rects)
        raices.append(fila_raiz)
        aspectos.append(fila_aspecto)

    rng = np.random.default_rng(1234)
    ancho_piel = SECTORES * CELDA_PIEL
    alto_piel = TRAMOS * CELDA_PIEL
    pieles = {}
    for n, (nombre, pelo, bandas) in enumerate((("HEAD", MARCAS["pelo_cabeza"], 0), ("THORAX", MARCAS["pelo_torax"], 0),
                                               ("ABDOMEN", MARCAS["pelo_abdomen"], MARCAS["bandas_abdomen"]))):
        x0 = n * (ancho_piel + 2)
        pintar_piel(atlas, x0, PIEL_Y, pelo, bandas, rng)
        pieles[nombre] = (x0, PIEL_Y)
    x = 3 * (ancho_piel + 2)
    extras = {}
    # Tapas, ojo y brillo: 8x8 cada uno.
    for nombre, color in (("HEAD_FRONT_CAP", PALETA["quitina"]), ("ABDOMEN_BACK_CAP", PALETA["quitina_oscura"]),
                          ("EYE", PALETA["ojo"])):
        atlas[PIEL_Y:PIEL_Y + 8, x:x + 8] = (*color, 255)
        extras[nombre] = (x, PIEL_Y, 8, 8)
        x += 10
    brillo = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    ImageDraw.Draw(brillo).ellipse((1, 1, 6, 6), fill=(*PALETA["brillo"], 255))
    atlas[PIEL_Y:PIEL_Y + 8, x:x + 8] = np.asarray(brillo)
    extras["EYE_GLINT"] = (x, PIEL_Y, 8, 8)
    # Tiras: antena con maza (16x2, la punta a la derecha mas ancha en color), probóscide (16x1), pata (12x2).
    y = PIEL_Y + alto_piel + 2
    antena = np.zeros((3, 16, 4), np.uint8)
    antena[1, :, :] = (*PALETA["quitina_oscura"], 255)
    antena[:, 12:, :] = (*PALETA["quitina_oscura"], 255)
    antena[1, 13:15, :] = (*PALETA["quitina"], 255)
    atlas[y:y + 3, 0:16] = antena
    extras["ANTENNA"] = (0, y, 16, 3)
    atlas[y:y + 1, 18:34] = (*PALETA["quitina_oscura"], 255)
    extras["PROBOSCIS"] = (18, y, 16, 1)
    atlas[y:y + 2, 36:48] = (*PALETA["quitina_oscura"], 255)
    extras["LEG"] = (36, y, 12, 2)

    tex = os.path.join(RAIZ, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity")
    os.makedirs(tex, exist_ok=True)
    Image.fromarray(atlas, "RGBA").save(os.path.join(tex, "butterfly.png"))
    guardar_sombra(os.path.join(tex, "butterfly_shadow.png"))
    escribir_java(rects, raices, aspectos, pieles, extras)
    previas(atlas, rects)


def guardar_sombra(ruta):
    """Ovalo de 16x16 en tres escalones de alfa (centro mas oscuro): sin degradado limpio."""
    img = np.zeros((SOMBRA, SOMBRA, 4), np.uint8)
    yy, xx = np.mgrid[0:SOMBRA, 0:SOMBRA]
    r = np.hypot((xx + 0.5 - SOMBRA / 2) / (SOMBRA / 2), (yy + 0.5 - SOMBRA / 2) / (SOMBRA / 2))
    for limite, alfa in ((1.0, 70), (0.7, 130), (0.4, 190)):
        img[r <= limite] = (0, 0, 0, alfa)
    Image.fromarray(img, "RGBA").save(ruta)


def escribir_java(rects, raices, aspectos, pieles, extras):
    def rect(t):
        return f"AtlasRects.Rect.of({t[0]}, {t[1]}, {t[2]}, {t[3]})"

    lineas = [
        "package com.tinywildlife.render;",
        "",
        "/**",
        " * Zonas del atlas de la mariposa (256x256), en texels. GENERADO por tools/butterfly/arte.py: no editar a mano, regenerar.",
        " * Alas: WING[variedad][parte], parte 0 delantera dorsal, 1 trasera dorsal, 2 delantera ventral, 3 trasera ventral. Todas con la",
        " * base (raiz) contra el borde derecho (u1) y el borde de ataque arriba (v0); la ventral esta espejada para compartir marco con la dorsal.",
        " * ROOT_V: altura de la raiz dentro del rectangulo (0 arriba, 1 abajo). ASPECT: alto / ancho del ala (cuerda / envergadura).",
        " * Pieles del cuerpo en celdas de 4x4 (8 sectores por 4 tramos), en grises: el tinte lo pone la variedad.",
        " */",
        "final class ButterflyAtlasRects {",
        "    /** Orden de variedades: el mismo que las columnas del atlas. */",
        "    static final String[] VARIETIES = {" + ", ".join(f'"{v}"' for v, _ in VARIEDADES) + "};",
        "    static final AtlasRects.Rect[][] WING = {",
    ]
    for fila in rects:
        lineas.append("            {" + ", ".join(rect(r) for r in fila) + "},")
    lineas.append("    };")
    lineas.append("    static final float[][] ROOT_V = {")
    for f in raices:
        lineas.append("            {" + ", ".join(f"{v:.3f}f" for v in f) + "},")
    lineas.append("    };")
    lineas.append("    static final float[][] ASPECT = {")
    for f in aspectos:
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
        "    private ButterflyAtlasRects() {",
        "    }",
        "",
        f"    /** Piel de {SECTORES} sectores por {TRAMOS} tramos con celdas de {CELDA_PIEL} texels. */",
        "    private static AtlasRects.Skin skin(int x, int y) {",
        "        AtlasRects.Rect[][] cells = new AtlasRects.Rect[" + str(TRAMOS) + "][" + str(SECTORES) + "];",
        "        for (int j = 0; j < cells.length; j++) {",
        "            for (int k = 0; k < cells[j].length; k++) {",
        f"                cells[j][k] = AtlasRects.Rect.of(x + k * {CELDA_PIEL}, y + j * {CELDA_PIEL}, {CELDA_PIEL}, {CELDA_PIEL});",
        "            }",
        "        }",
        "        return new AtlasRects.Skin(cells);",
        "    }",
        "}",
        "",
    ]
    ruta = os.path.join(RAIZ, "src", "main", "java", "com", "tinywildlife", "render", "ButterflyAtlasRects.java")
    with open(ruta, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lineas))


def previas(atlas, rects):
    """Plantilla rotulada (atlas x3 con nombres) y vista de contacto (las 5 variedades armadas, x4, fondo magenta)."""
    out = os.path.join(AQUI, "previas")
    os.makedirs(out, exist_ok=True)
    grande = Image.fromarray(atlas, "RGBA").resize((ATLAS * 3, ATLAS * 3), Image.NEAREST)
    fondo_img = Image.new("RGBA", grande.size, (255, 0, 255, 255))
    fondo_img.alpha_composite(grande)
    d = ImageDraw.Draw(fondo_img)
    nombres = ["fore dorsal", "hind dorsal", "fore ventral", "hind ventral"]
    for col, fila in enumerate(rects):
        for parte, (x, y, w, h) in enumerate(fila):
            d.rectangle((x * 3, y * 3, (x + w) * 3 - 1, (y + h) * 3 - 1), outline=(0, 255, 0, 255))
            d.text((x * 3 + 2, y * 3 + 2), f"{VARIEDADES[col][0]}\n{nombres[parte]}", fill=(255, 255, 255, 255))
    fondo_img.save(os.path.join(out, "plantilla_butterfly.png"))

    contacto = Image.new("RGBA", (5 * 110 * 4 // 2, 90 * 4 // 2 * 2), (255, 0, 255, 255))
    img = Image.fromarray(atlas, "RGBA")
    for col, fila in enumerate(rects):
        for lado in range(2):
            x0 = col * 110
            y0 = lado * 90
            for parte in range(2):
                x, y, w, h = fila[parte + 2 * lado]
                ala = img.crop((x, y, x + w, y + h))
                dy = 0 if parte == 0 else 30
                contacto.alpha_composite(ala.resize((w * 2, h * 2), Image.NEAREST), (x0 * 2 + 110 - w * 2, y0 * 2 + dy * 2))
                contacto.alpha_composite(ala.transpose(Image.FLIP_LEFT_RIGHT).resize((w * 2, h * 2), Image.NEAREST),
                                         (x0 * 2 + 110, y0 * 2 + dy * 2))
    contacto.save(os.path.join(out, "contacto_butterfly.png"))


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--hojas", default=os.path.join(AQUI, "hojas"))
    a = p.parse_args()
    if not os.path.isdir(a.hojas):
        sys.exit(f"no existe {a.hojas}")
    construir(a.hojas)


if __name__ == "__main__":
    main()
