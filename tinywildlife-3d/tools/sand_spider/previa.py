"""Vista previa del cuerpo: dibuja el atlas sobre el cuerpo torneado, igual que SpiderModel, en proyeccion ortogonal.

Sirve para comprobar orientacion, escala y costuras sin abrir el juego. Marco: x = adelante, y = derecha del animal,
z = arriba (izquierdo: la derecha de la camara se calcula como arriba x adelante).
"""
import math

import numpy as np
from PIL import Image

SECTORS = 8
SIZE = 256
INSET = 0.02
CAP_SHADE = 0.85
SAND_TINT = np.array([247, 233, 163]) / 255.0  # MapColor.SAND


def _ring_vertices(center, rings):
    along, width, up, down = rings
    pts = np.zeros((len(along), SECTORS, 3))
    centers = np.zeros((len(along), 3))
    for i in range(len(along)):
        centers[i] = (center + along[i], 0.0, 0.0)
        for k in range(SECTORS):
            angle = k * 2.0 * math.pi / SECTORS
            sin, cos = math.sin(angle), math.cos(angle)
            pts[i, k] = (center + along[i], width[i] * sin, (up[i] if cos >= 0 else down[i]) * cos)
    return pts, centers


def _rect_uv(x, y, w, h):
    return ((x + INSET) / SIZE, (y + INSET) / SIZE, (x + w - INSET) / SIZE, (y + h - INSET) / SIZE)


def part_triangles(rings, center, skin, cap, cap_ring, facing, lift):
    """Triangulos de una parte: las dos mitades de cada cara y, si hay tapa (cap no es None), el abanico de la tapa.

    center: posicion del centro de la parte sobre el eje; cap_ring: anillo que se cierra (0 = frente, 4 = atras);
    facing: +1 si la tapa mira hacia adelante, -1 si hacia atras.
    """
    triangles = []
    pts, centers = _ring_vertices(center, rings)
    pts[..., 2] += lift
    centers[:, 2] += lift
    for j in range(4):
        for k in range(SECTORS):
            k1 = (k + 1) % SECTORS
            p0, p1, p2, p3 = pts[j, k], pts[j, k1], pts[j + 1, k1], pts[j + 1, k]
            u0, v0, u1, v1 = _rect_uv(skin[0] + k * 14, skin[1] + j * 12, 14, 12)
            mid = (p0 + p1 + p2 + p3) / 4.0
            axis_mid = (centers[j] + centers[j + 1]) / 2.0
            normal = np.cross(p1 - p0, p3 - p0)
            if np.dot(normal, mid - axis_mid) < 0:
                normal = -normal
            shade = float(np.clip(0.82 + 0.18 * normal[2] / max(np.linalg.norm(normal), 1e-9), 0.6, 1.0))
            triangles.append((np.array([p0, p1, p2]), np.array([(u0, v0), (u1, v0), (u1, v1)]), shade))
            triangles.append((np.array([p0, p2, p3]), np.array([(u0, v0), (u1, v1), (u0, v1)]), shade))
    if cap is None:
        return triangles
    up, down = rings[2][cap_ring], rings[3][cap_ring]
    total = up + down
    cu0, cv0, cu1, cv1 = _rect_uv(*cap)
    center_pt = centers[cap_ring]
    centre_uv = (0.5 * (cu0 + cu1), cv0 + (cv1 - cv0) * (up / total))
    for k in range(SECTORS):
        k1 = (k + 1) % SECTORS
        rim = []
        for kk in (k, k1):
            angle = kk * 2.0 * math.pi / SECTORS
            sin, cos = math.sin(angle), math.cos(angle)
            horizontal = 0.5 - 0.5 * facing * sin
            y = (up if cos >= 0 else down) * cos
            vertical = (up - y) / total
            rim.append((cu0 + (cu1 - cu0) * horizontal, cv0 + (cv1 - cv0) * vertical))
        triangles.append((np.array([center_pt, pts[cap_ring, k], pts[cap_ring, k1]]),
                          np.array([centre_uv, rim[0], rim[1]]), CAP_SHADE))
    return triangles


def build_triangles(ceph_rings, abd_rings, ceph_len, abd_len, ceph_back=-0.02, abd_front=0.02, abd_lift=0.0,
                    ceph_skin=(0, 0), abd_skin=(0, 52), ceph_cap=(0, 104, 28, 32), abd_cap=(32, 104, 28, 26)):
    """Lista de (puntos 3x3, uv 3x2, sombra) con las dos mitades de cada cara y las tapas."""
    triangles = part_triangles(ceph_rings, ceph_back + ceph_len / 2.0, ceph_skin, ceph_cap, 0, 1, 0.0)
    triangles += part_triangles(abd_rings, abd_front - abd_len / 2.0, abd_skin, abd_cap, 4, -1, abd_lift)
    return triangles


def render(atlas_rgba, triangles, yaw_deg, pitch_deg, scale=700, size=(760, 460), focus=(-0.03, 0.0, 0.05),
           tint=SAND_TINT, background=(60, 78, 96)):
    yaw, pitch = math.radians(yaw_deg), math.radians(pitch_deg)
    toward = np.array([math.cos(pitch) * math.cos(yaw), math.cos(pitch) * math.sin(yaw), math.sin(pitch)])
    forward = -toward
    world_up = np.array([0.0, 0.0, 1.0]) if abs(toward[2]) < 0.999 else np.array([1.0, 0.0, 0.0])
    right = np.cross(world_up, forward)
    right /= np.linalg.norm(right)
    up = np.cross(forward, right)
    width, height = size
    image = np.zeros((height, width, 3), float)
    image[:] = background
    depth = np.full((height, width), np.inf)
    focus = np.array(focus)
    for pts, uv, shade in triangles:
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
        texel = atlas_rgba[ty, tx]
        visible = inside & (texel[..., 3] > 0) & (pz < depth[y0:y1 + 1, x0:x1 + 1])
        if not visible.any():
            continue
        color = texel[..., :3] / 255.0 * tint * shade * 255.0
        region = image[y0:y1 + 1, x0:x1 + 1]
        region[visible] = color[visible]
        depth[y0:y1 + 1, x0:x1 + 1][visible] = pz[visible]
    return Image.fromarray(np.clip(image, 0, 255).astype(np.uint8))


VIEWS = (
    ("arriba", 0, 90), ("costado (derecha)", 90, 0), ("frente", 0, 0),
    ("3/4 delantero", 40, 30), ("3/4 trasero", 140, 30), ("atras", 180, 0),
)


def contact_sheet(atlas_rgba, triangles, scale=430, tile=(620, 460), tint=SAND_TINT, focus=(-0.03, 0.0, 0.05)):
    from PIL import ImageDraw
    sheet = Image.new("RGB", (tile[0] * 3, tile[1] * 2), (0, 0, 0))
    draw = ImageDraw.Draw(sheet)
    for index, (label, yaw, pitch) in enumerate(VIEWS):
        picture = render(atlas_rgba, triangles, yaw, pitch, scale=scale, size=tile, tint=tint, focus=focus)
        x, y = (index % 3) * tile[0], (index // 3) * tile[1]
        sheet.paste(picture, (x, y))
        draw.text((x + 8, y + 6), label, fill=(255, 255, 255))
    return sheet
