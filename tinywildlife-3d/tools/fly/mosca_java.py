"""Fase 1 de la mosca, paso 4: escribe las constantes de anillos como clase Java (FlyRings). FlyAnatomy, a mano, las usa."""
import os

TEMPLATE = '''package com.tinywildlife.creature;

/**
 * Perfiles de anillos del cuerpo de la mosca, generados por tools/fly/construir.py (no se editan a mano; FlyAnatomy los usa).
 * Todo en largos de cuerpo (S), como las aranas. Tres partes torneadas de cinco anillos de ocho lados, de adelante hacia atras:
 * cabeza %(head_length)sS (mas ancha que larga), torax %(thorax_length)sS (la parte mas alta) y abdomen %(abd_length)sS.
 *
 * Los perfiles salen de las siluetas de las hojas con el largo fijado por la anatomia; el alto sale del promedio geometrico
 * entre lo que dan la vista de frente y la lateral (se contradicen entre si). Los extremos del torax no bajan de %(floor)s del
 * maximo y el anillo trasero de la cabeza y el delantero del abdomen no pasan de %(fit)s del extremo del torax al que se pegan:
 * esos dos extremos no llevan tapa y quedan metidos dentro del torax.
 */
final class FlyRings {
    private FlyRings() {
    }

    static final float HEAD_LENGTH = %(head_length)sf;
    static final float THORAX_LENGTH = %(thorax_length)sf;
    static final float ABD_LENGTH = %(abd_length)sf;
%(head)s

%(thorax)s

%(abd)s
}
'''


def _array(name, values):
    body = ", ".join(f"{float(v):.4f}f" for v in values)
    return f"    static final float[] {name} = {{{body}}};"


def _rings(prefix, rings):
    names = ("ALONG", "WIDTH", "UP", "DOWN")
    return "\n".join(_array(f"{prefix}_RING_{n}", values) for n, values in zip(names, rings))


def write_anatomy(project, lengths, head, thorax, abd, floor, fit):
    text = TEMPLATE % {
        "head_length": f"{lengths[0]:.2f}", "thorax_length": f"{lengths[1]:.2f}", "abd_length": f"{lengths[2]:.2f}",
        "floor": f"{floor:.0%}", "fit": f"{fit:.0%}",
        "head": _rings("HEAD", head), "thorax": _rings("THORAX", thorax), "abd": _rings("ABD", abd),
    }
    path = os.path.join(project, "src", "main", "java", "com", "tinywildlife", "creature", "FlyRings.java")
    with open(path, "w") as handle:
        handle.write(text)
