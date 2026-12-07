"""Fase 1 de la arenera, paso 6: escribe las constantes de anillos como clase Java (SandSpiderAnatomy)."""
import os

TEMPLATE = '''package com.tinywildlife.creature;

/**
 * Proporciones de la arana arenera, solo el cuerpo (patas, palpos y el registro de la anatomia llegan en la fase 2):
 * cefalotorax chato y ancho (casi tan ancho como largo) y abdomen oval, los dos de alto ~1/3 de su largo.
 * Todo en largos de cuerpo (S), como las otras anatomias.
 *
 * Los perfiles de anillos salen de las siluetas de las hojas de vistas, con el largo fijado por la anatomia y el alto en
 * 1/3 del largo. En los anillos de los extremos el eje queda bajo la mitad del alto (domo arriba, base plana).
 * El primer anillo del abdomen se achica al 90 %% del ultimo del cefalotorax: el frente del abdomen no lleva tapa y sin
 * eso se ve hueco en la union.
 */
final class SandSpiderAnatomy {
    private SandSpiderAnatomy() {
    }

    private static final float CEPH_LENGTH = %(ceph_length)sf;
    private static final float ABD_LENGTH = %(abd_length)sf;
%(ceph_rings)s
%(abd_rings)s
}
'''


def _array(name, values):
    body = ", ".join(f"{v:.4f}f" for v in values)
    return f"    private static final float[] {name} = {{{body}}};"


def _rings(prefix, rings):
    names = ("ALONG", "WIDTH", "UP", "DOWN")
    return "\n".join(_array(f"{prefix}_RING_{n}", [float(v) for v in values]) for n, values in zip(names, rings))


def write_anatomy(project, ceph_rings, abd_rings):
    import geometria
    text = TEMPLATE % {
        "ceph_length": f"{geometria.CEPH_LENGTH:.2f}",
        "abd_length": f"{geometria.ABD_LENGTH:.2f}",
        "ceph_rings": _rings("CEPH", ceph_rings),
        "abd_rings": "\n" + _rings("ABD", abd_rings),
    }
    path = os.path.join(project, "src", "main", "java", "com", "tinywildlife", "creature", "SandSpiderAnatomy.java")
    with open(path, "w") as handle:
        handle.write(text)
