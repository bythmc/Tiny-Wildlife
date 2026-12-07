"""Fase 1 de la arenera, paso 5: partes hechas por codigo. TODAS SON PLACEHOLDER (ver PENDIENTES.md).

Patas, palpos, sombra, monticulo de arena y marca de arena removida. Van en gris (el tinte del bloque las colorea) salvo
la sombra, que es negra con alfa.
"""
import numpy as np
from scipy import ndimage as ndi

import atlas

# Niveles de la rampa del atlas
_D, _M, _L = atlas.RAMP[1], atlas.RAMP[5], atlas.RAMP[6]


def leg_segment(width, height, seed):
    """Pata: pelo del tono del dorso con algo de ruido y el borde de arriba mas claro. Eje largo = horizontal.

    Sin bandas oscuras en las articulaciones: en una pata tan larga y fina de arana de arena se leian como manchas
    sueltas en la cadera, la rodilla y la punta.
    """
    rng = np.random.default_rng(seed)
    tex = np.full((height, width), _M)
    tex += rng.choice([-1, 0, 0, 1], size=tex.shape) * 26.0
    tex[: height // 2 + 1, 2:width - 2] = np.maximum(tex[: height // 2 + 1, 2:width - 2], _L)
    return atlas.quantize(tex)


def legs(seed):
    return leg_segment(20, 4, seed), leg_segment(20, 3, seed + 1)


def palp(seed):
    rng = np.random.default_rng(seed)
    tex = np.full((3, 10), _L)
    tex += rng.choice([-1, 0, 0, 1], size=tex.shape) * 26.0
    tex[:, -2:] = _D
    return atlas.quantize(tex)


def shadow(size=32):
    """Sombra chata: elipse suave, negra con alfa. Mas ancha que larga la da el quad, no la textura."""
    axis = (np.arange(size) + 0.5) / size * 2.0 - 1.0
    x, y = np.meshgrid(axis, axis)
    radius = np.sqrt(x * x + y * y)
    alpha = np.clip((1.0 - radius) / 0.55, 0.0, 1.0) ** 1.4 * 0.55
    rgba = np.zeros((size, size, 4), np.uint8)
    rgba[..., 3] = np.round(alpha * 255)
    return rgba


def _grain_noise(size, seed):
    """Granos de 1 texel, claros y de poco contraste: el monticulo tiene que confundirse con la arena que lo rodea."""
    rng = np.random.default_rng(seed)
    return atlas.RAMP[rng.choice([5, 6, 6, 6, 6], size=(size, size))]


def mound(size=32, seed=7):
    """Monticulo plano de arena: disco irregular de granos (gris claro, el tinte lo pinta). El alfa baja de a poco desde
    el centro y el borde se deshace en granos sueltos: sin aro marcado."""
    rng = np.random.default_rng(seed)
    axis = (np.arange(size) + 0.5) / size * 2.0 - 1.0
    x, y = np.meshgrid(axis, axis)
    wobble = ndi.gaussian_filter(rng.standard_normal((size, size)), 2.0)
    wobble /= max(abs(wobble).max(), 1e-6)
    radius = np.sqrt(x * x + y * y) * (1.0 + 0.10 * wobble)
    alpha = np.clip((1.0 - radius) / 0.6, 0.0, 1.0) ** 1.5 * 0.9
    alpha *= 0.7 + 0.3 * rng.random((size, size))
    # en el borde faltan granos al azar
    edge = np.clip((radius - 0.7) / 0.3, 0.0, 1.0)
    alpha[rng.random((size, size)) < edge * 0.5] = 0.0
    # un poco mas alto al centro: mas claro; los granos sueltos son 1 texel
    base = _grain_noise(size, seed)
    base = base * (0.94 + 0.06 * np.clip(1.0 - radius, 0.0, 1.0))
    return _to_rgba(base, alpha)


def disturbed(size=32, seed=11):
    """Marca de arena removida: surcos radiales irregulares y un hueco al centro. El alfa lo anima el juego."""
    rng = np.random.default_rng(seed)
    axis = (np.arange(size) + 0.5) / size * 2.0 - 1.0
    x, y = np.meshgrid(axis, axis)
    radius = np.sqrt(x * x + y * y)
    angle = np.arctan2(y, x)
    spokes = 0.5 + 0.5 * np.cos(angle * 9.0 + 3.0 * ndi.gaussian_filter(rng.standard_normal((size, size)), 3.0))
    ring = np.exp(-((radius - 0.55) / 0.22) ** 2)
    core = np.exp(-(radius / 0.28) ** 2)
    strength = np.clip(0.75 * ring * (0.35 + 0.65 * spokes) + 0.55 * core, 0.0, 1.0)
    alpha = strength * np.clip((0.98 - radius) / 0.4, 0.0, 1.0) ** 1.2
    tone = atlas.RAMP[np.clip(np.round(2 + 3 * spokes + 1.5 * rng.random((size, size))).astype(int), 1, 6)]
    return _to_rgba(tone, alpha)


def _to_rgba(gray, alpha):
    rgba = np.zeros(gray.shape + (4,), np.uint8)
    value = np.clip(np.round(gray), 0, 255).astype(np.uint8)
    rgba[..., :3] = value[..., None]
    rgba[..., 3] = np.round(np.clip(alpha, 0.0, 1.0) * 255).astype(np.uint8)
    return rgba
