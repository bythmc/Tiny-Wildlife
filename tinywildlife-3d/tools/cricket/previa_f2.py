"""Fase 2 del grillo: previa 3D del modelo en reposo, sin abrir el juego.

Replica en Python la geometria de CricketModel (cuerpo torneado con el atlas, ojos, patas con rodilla, antenas, cercos y elitros) con
las constantes que lee de CricketAnatomy.java y CricketRings.java, asi que si cambian alla se ve aca. Proyeccion ortogonal, mismo
marco que previa.py (x adelante, y derecha, z arriba). Lo que no replica: respiracion y ruido de postura, el ensanchado de lejos, el
minimo en pantalla de las cintas y la sombra. Sirve para comprobar orientacion, proporciones y pose, no para juzgar el acabado.

Uso: python3 -I previa_f2.py   ->  previa_f2.png (arriba, lado, frente y tres cuartos)
"""
import math
import os
import re
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "sand_spider"))
import previa  # noqa: E402

PROJECT = os.path.abspath(os.path.join(HERE, "..", ".."))
JAVA = os.path.join(PROJECT, "src", "main", "java", "com", "tinywildlife", "creature")
ATLAS = os.path.join(PROJECT, "src", "main", "resources", "assets", "tinywildlife", "textures", "entity", "cricket.png")
SIZE = 256
INSET = 0.02


def read_constants():
    values = {}
    for name in ("CricketRings.java", "CricketAnatomy.java"):
        text = re.sub(r"//.*", "", open(os.path.join(JAVA, name)).read())
        text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
        for match in re.finditer(r"\b([A-Z][A-Z0-9_]+)\s*=\s*\{([^}]*)\}", text):
            values[match.group(1)] = [float(x) for x in re.findall(r"-?\d+\.?\d*(?=f)", match.group(2))]
        for match in re.finditer(r"\b([A-Z][A-Z0-9_]+)\s*=\s*(-?\d+\.?\d*)f?\b", text):
            values.setdefault(match.group(1), float(match.group(2)))
    return values


K = read_constants()
HEAD_PIVOT = K["THORAX_LENGTH"] * 0.5 - K["OVERLAP"]
ABDOMEN_PIVOT = -K["THORAX_LENGTH"] * 0.5 + K["OVERLAP"]

# Rectangulos del atlas (x, y, ancho, alto): los mismos de CricketAtlasRects.java.
RECT = {
    "head_skin": (0, 0), "thorax_skin": (0, 52), "abd_skin": (0, 104),
    "head_cap": (116, 0, 28, 28), "abd_cap": (116, 30, 28, 28), "eye": (148, 0, 16, 16),
    "elytron": (116, 62, 84, 18), "flank": (116, 82, 84, 8),
    "antenna": [(116, 94, 16, 2), (132, 94, 16, 2), (148, 94, 16, 2), (164, 94, 16, 2)],
    "cercus": [(116, 98, 16, 3), (132, 98, 16, 3)],
    "upper": [(52, 176, 26, 8), (52, 158, 26, 7), (0, 158, 48, 12)],
    "lower": [(52, 186, 38, 8), (52, 167, 38, 7), (0, 172, 46, 11)],
    "tarsus": (0, 185, 22, 5),
}


def rect_uv(r):
    x, y, w, h = r
    return ((x + INSET) / SIZE, (y + INSET) / SIZE, (x + w - INSET) / SIZE, (y + h - INSET) / SIZE)


def slice_uv(uv, a, b):
    u0, v0, u1, v1 = uv
    return (u0 + (u1 - u0) * a, v0, u0 + (u1 - u0) * b, v1)


def unit(v):
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else v


def lathe(prefix):
    return [K[f"{prefix}_RING_{n}"] for n in ("ALONG", "WIDTH", "UP", "DOWN")]


def quad_triangles(p, uv, shade, color=None):
    u0, v0, u1, v1 = uv
    t = [(np.array([p[0], p[1], p[2]]), np.array([(u0, v0), (u1, v0), (u1, v1)]), shade, color),
         (np.array([p[0], p[2], p[3]]), np.array([(u0, v0), (u1, v1), (u0, v1)]), shade, color)]
    return t


def ribbon(a, b, half, rect, toward, shade=1.0):
    d = unit(b - a)
    side = np.cross(d, toward)
    if np.linalg.norm(side) < 1e-6:
        side = np.cross(d, np.array([0.0, 0.0, 1.0]))
    side = unit(side) * half
    return quad_triangles([a - side, b - side, b + side, a + side], rect_uv(rect), shade)


def solve_knee(hip, foot, upper, lower, pole):
    chord = foot - hip
    dist = np.linalg.norm(chord)
    axis = chord / dist
    along = (upper * upper - lower * lower + dist * dist) / (2.0 * dist)
    height = math.sqrt(max(upper * upper - along * along, 0.0))
    off = pole - axis * np.dot(pole, axis)
    return hip + axis * along + unit(off) * height


def eye_triangles(center, tint):
    along = np.array([1.0, 0.7, 0.0, -0.7, -1.0]) * K["EYE_HALF_LENGTH"]
    width = np.array([0.25, 0.72, 1.0, 0.72, 0.25]) * K["EYE_HALF_WIDTH"]
    height = np.array([0.25, 0.72, 1.0, 0.72, 0.25]) * K["EYE_HALF_HEIGHT"]
    uv = rect_uv(RECT["eye"])
    tris = []
    pts = np.zeros((5, 8, 3))
    for i in range(5):
        for k in range(8):
            ang = k * 2 * math.pi / 8
            pts[i, k] = center + np.array([along[i], width[i] * math.sin(ang), height[i] * math.cos(ang)])
    for j in range(4):
        for k in range(8):
            k1 = (k + 1) % 8
            p = [pts[j, k], pts[j, k1], pts[j + 1, k1], pts[j + 1, k]]
            tris += quad_triangles(p, uv, 0.9, tint)
    return tris


def build(toward, tint_eye=(38 / 255, 30 / 255, 28 / 255)):
    stance = K["STANCE_HEIGHT"]
    centre = np.array([0.0, 0.0, stance])
    tris = []
    head_len, thorax_len, abd_len = K["HEAD_LENGTH"], K["THORAX_LENGTH"], K["ABD_LENGTH"]
    head_center = HEAD_PIVOT + head_len / 2.0
    abd_center = ABDOMEN_PIVOT - abd_len / 2.0
    lift = np.array([0.0, 0.0, stance])

    def shifted(triangles):
        return [(pts + lift, uv, shade, None) for pts, uv, shade in triangles]

    tris += shifted(previa.part_triangles(lathe("HEAD"), head_center, RECT["head_skin"], RECT["head_cap"], 0, 1, 0.0))
    tris += shifted(previa.part_triangles(lathe("THORAX"), 0.0, RECT["thorax_skin"], None, 0, 1, 0.0))
    tris += shifted(previa.part_triangles(lathe("ABD"), abd_center, RECT["abd_skin"], RECT["abd_cap"], 4, -1, 0.0))

    head_c = centre + np.array([head_center, 0, 0])
    for side in (-1, 1):
        tris += eye_triangles(head_c + np.array([K["EYE_FWD"], side * K["EYE_SIDE"], K["EYE_UP"]]), tint_eye)

    # Elitros y flancos (marco del cuerpo: x adelante, y derecha, z arriba).
    def corner(f, r, u):
        return centre + np.array([f, r, u])
    root_f = K["ELYTRON_FWD"]
    tip_f = K["ELYTRON_FWD"] - K["ELYTRON_LENGTH"]
    root_u = K["ELYTRON_UP"]
    knee_f = K["ELYTRON_FWD"] - K["ELYTRON_KNEE"]
    knee_u = K["ELYTRON_COVER_UP"]
    tip_u = K["ELYTRON_COVER_UP"] - K["ELYTRON_TIP_DROP"]
    fwds, ups = [root_f, knee_f, tip_f], [root_u, knee_u, tip_u]
    cuts = [0.0, K["ELYTRON_KNEE"] / K["ELYTRON_LENGTH"], 1.0]
    drop, gap, outer = K["ELYTRON_DROP"], K["ELYTRON_GAP"], K["ELYTRON_WIDTH"]
    for side in (-1, 1):
        fl = K["ELYTRON_FLANK_HEIGHT"]
        for k in range(2):
            a, b = k, k + 1
            q = [corner(fwds[a], gap * side, ups[a]), corner(fwds[b], gap * side, ups[b]),
                 corner(fwds[b], outer * side, ups[b] - drop), corner(fwds[a], outer * side, ups[a] - drop)]
            if side > 0:
                q = [q[3], q[2], q[1], q[0]]
            tris += quad_triangles(q, slice_uv(rect_uv(RECT["elytron"]), cuts[a], cuts[b]), 1.0)
            q = [corner(fwds[a], outer * side, ups[a] - drop), corner(fwds[b], outer * side, ups[b] - drop),
                 corner(fwds[b], outer * side, ups[b] - drop - fl), corner(fwds[a], outer * side, ups[a] - drop - fl)]
            tris += quad_triangles(q, slice_uv(rect_uv(RECT["flank"]), cuts[a], cuts[b]), 0.85)

    # Patas: pies en reposo sobre la superficie (z = 0).
    hip_drop = K["HIP_DROP"]
    for leg in range(6):
        along = leg % 3
        hind = along == 2
        side = -1.0 if leg < 3 else 1.0
        upper, lower = K["UPPER_LENGTH"][along], K["LOWER_LENGTH"][along]
        hip = centre + np.array([K["HIP_FWD"][along], K["HIP_SIDE"][along] * side, -hip_drop])
        foot = np.array([K["REST_FWD"][along], K["REST_SIDE"][along] * side, 0.0])
        target = foot.copy()
        if hind:
            target = foot + np.array([-K["TARSUS_BACK"], 0.0, K["TARSUS_UP"]])
        gap_v = target - hip
        reach = (upper + lower) * K["MAX_VISIBLE_REACH"]
        if np.linalg.norm(gap_v) > reach:
            target = hip + gap_v * (reach / np.linalg.norm(gap_v))
        pole = np.array([K["KNEE_FWD"][along], side * K["KNEE_OUT"][along], K["KNEE_UP"][along]])
        knee = solve_knee(hip, target, upper, lower, pole)
        tris += ribbon(hip, knee, K["UPPER_WIDTH"][along] / 2, RECT["upper"][along], toward)
        tris += ribbon(knee, target, K["LOWER_WIDTH"][along] / 2, RECT["lower"][along], toward)
        if hind:
            tris += ribbon(target, foot, K["HIND_TARSUS_WIDTH"] / 2, RECT["tarsus"], toward)

    # Antenas: raiz sobre el frente de la cabeza, cuatro tramos que caen un poco.
    seg_len = K["ANTENNA_LENGTH"] / K["ANTENNA_SEGMENTS"]
    for side in (-1, 1):
        p = head_c + np.array([K["ANTENNA_FWD"], side * K["ANTENNA_SIDE"], K["ANTENNA_UP"]])
        d = unit(np.array([K["ANTENNA_AIM_FWD"], side * K["ANTENNA_AIM_SIDE"], K["ANTENNA_AIM_UP"]]))
        for seg in range(int(K["ANTENNA_SEGMENTS"])):
            n = p + d * seg_len
            tris += ribbon(p, n, K["ANTENNA_WIDTH"] / 2, RECT["antenna"][seg], toward)
            p = n
            d = unit(d - np.array([0, 0, 1.0]) * K["ANTENNA_DROOP"])

    # Cercos: desde la cola, hacia atras.
    tail = centre + np.array([ABDOMEN_PIVOT - abd_len + K["CERCUS_INSET"], 0.0, 0.0])
    seg_len = K["CERCUS_LENGTH"] / K["CERCUS_SEGMENTS"]
    for side in (-1, 1):
        p = tail + np.array([0.0, K["CERCUS_SIDE"] * side, 0.0])
        d = unit(np.array([-1.0, K["CERCUS_SPREAD"] * side, K["CERCUS_RISE"]]))
        for seg in range(int(K["CERCUS_SEGMENTS"])):
            n = p + d * seg_len
            tris += ribbon(p, n, K["CERCUS_WIDTH"] / 2 * (1.0 - K["CERCUS_TAPER"] * seg), RECT["cercus"][seg], toward)
            p = n
    return tris


def render(atlas, view, size, scale, focus, tint):
    yaw, pitch = math.radians(view[0]), math.radians(view[1])
    toward = np.array([math.cos(pitch) * math.cos(yaw), math.cos(pitch) * math.sin(yaw), math.sin(pitch)])
    triangles = build(toward)
    forward = -toward
    world_up = np.array([0.0, 0.0, 1.0]) if abs(toward[2]) < 0.999 else np.array([1.0, 0.0, 0.0])
    right = unit(np.cross(world_up, forward))
    up = np.cross(forward, right)
    width, height = size
    image = np.zeros((height, width, 3))
    image[:] = (60, 78, 96)
    depth = np.full((height, width), np.inf)
    focus = np.array(focus)
    for pts, uv, shade, color in triangles:
        rel = pts - focus
        sx = rel @ right * scale + width / 2.0
        sy = -(rel @ up) * scale + height / 2.0
        z = rel @ forward
        x0, x1 = int(max(0, math.floor(sx.min()))), int(min(width - 1, math.ceil(sx.max())))
        y0, y1 = int(max(0, math.floor(sy.min()))), int(min(height - 1, math.ceil(sy.max())))
        if x0 > x1 or y0 > y1:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        d = (sx[1] - sx[0]) * (sy[2] - sy[0]) - (sx[2] - sx[0]) * (sy[1] - sy[0])
        if abs(d) < 1e-9:
            continue
        w1 = ((gx - sx[0]) * (sy[2] - sy[0]) - (sx[2] - sx[0]) * (gy - sy[0])) / d
        w2 = ((sx[1] - sx[0]) * (gy - sy[0]) - (gx - sx[0]) * (sy[1] - sy[0])) / d
        w0 = 1.0 - w1 - w2
        inside = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
        if not inside.any():
            continue
        pz = w0 * z[0] + w1 * z[1] + w2 * z[2]
        pu = w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]
        pv = w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]
        tx = np.clip((pu * SIZE).astype(int), 0, SIZE - 1)
        ty = np.clip((pv * SIZE).astype(int), 0, SIZE - 1)
        texel = atlas[ty, tx]
        visible = inside & (texel[..., 3] > 0) & (pz < depth[y0:y1 + 1, x0:x1 + 1])
        if not visible.any():
            continue
        paint = np.array(color) if color is not None else tint
        pixel = texel[..., :3] / 255.0 * paint * shade * 255.0
        image[y0:y1 + 1, x0:x1 + 1][visible] = pixel[visible]
        depth[y0:y1 + 1, x0:x1 + 1][visible] = pz[visible]
    return Image.fromarray(np.clip(image, 0, 255).astype(np.uint8))


def main():
    atlas = np.array(Image.open(ATLAS).convert("RGBA"))
    tint = np.array([0.55, 0.38, 0.22])
    tiles = [
        ("arriba", (0, 90), (520, 760), 300, (0.45, 0.0, 0.0)),
        ("lado (derecha)", (90, 0), (900, 520), 330, (0.35, 0.0, 0.28)),
        ("frente", (0, 0), (520, 520), 330, (0.0, 0.0, 0.25)),
        ("3/4 delantero", (40, 30), (760, 520), 330, (0.35, 0.0, 0.2)),
    ]
    pictures = [(label, render(atlas, view, size, scale, focus, tint)) for label, view, size, scale, focus in tiles]
    width = sum(p.width for _, p in pictures[:2]) + 10
    height = max(pictures[0][1].height, pictures[1][1].height) + max(p.height for _, p in pictures[2:]) + 40
    sheet = Image.new("RGB", (max(width, sum(p.width for _, p in pictures[2:]) + 10), height), (0, 0, 0))
    draw = ImageDraw.Draw(sheet)
    x = 0
    for label, picture in pictures[:2]:
        sheet.paste(picture, (x, 20))
        draw.text((x + 6, 24), label, fill=(255, 255, 255))
        x += picture.width + 10
    y = 20 + max(pictures[0][1].height, pictures[1][1].height) + 10
    x = 0
    for label, picture in pictures[2:]:
        sheet.paste(picture, (x, y))
        draw.text((x + 6, y + 4), label, fill=(255, 255, 255))
        x += picture.width + 10
    draw.text((6, 4), "PREVIA F2: modelo del grillo en reposo (replica en Python de CricketModel, sin respiracion ni minimo en pantalla)",
              fill=(255, 255, 255))
    sheet.save(os.path.join(HERE, "previa_f2.png"))


if __name__ == "__main__":
    main()
