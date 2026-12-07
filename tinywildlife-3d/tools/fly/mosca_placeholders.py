"""Fase 1 de la mosca, paso 3: partes hechas por codigo. TODAS SON PLACEHOLDER (ver PENDIENTES.md).

Patas (reusa las de la arenera), sombra y borron de ala (vuelo lejano). El ala ya sale de su hoja (mosca_ala.py).
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "sand_spider"))
import atlas as base  # noqa: E402
import placeholders as spider  # noqa: E402

RAMP = base.RAMP


def legs(seed):
    return spider.legs(seed)


def shadow():
    return spider.shadow(32)


def _rgba(gray, alpha):
    out = np.zeros(gray.shape + (4,), np.uint8)
    out[..., :3] = np.clip(np.round(gray), 0, 255).astype(np.uint8)[..., None]
    out[..., 3] = np.clip(np.round(alpha), 0, 255).astype(np.uint8)
    return out


def wing_blur():
    """Borron del ala batiendo, para el vuelo lejano: elipse suave y translucida, mas densa hacia la raiz."""
    w, h = 32, 16
    x, y = np.meshgrid((np.arange(w) + 0.5) / w, (np.arange(h) + 0.5) / h * 2.0 - 1.0)
    radius = np.sqrt(((x - 0.45) / 0.55) ** 2 + (y / 0.9) ** 2)
    strength = np.clip(1.0 - radius, 0.0, 1.0) ** 1.3 * (1.0 - 0.45 * x)
    return _rgba(np.full((h, w), RAMP[6]), strength * 150.0)
