"""Genera el logo: una cuerda que vibra y dibuja una W (res/drawable/ic_launcher_*.xml).

El lienzo de un ícono adaptable mide 108 x 108 y cada teléfono recorta la forma que use:
cuadrado redondeado, círculo u otra. Solo se ve el cuadro central de 72 x 72.

Los colores son los de la paleta Bosque en modo oscuro (ui/theme/Palette.kt): la cuerda usa
`primary` y el fondo, `surface`, que está en res/values/colors.xml como ic_launcher_background.
"""
import math
from pathlib import Path

SALIDA = Path(__file__).parent.parent / "app/src/main/res/drawable"
VERDE = "#8CD0A3"
PERIODO, AMPLITUD, GROSOR = 17, 13, 6
PASOS = 280


def altura(x):
    """Dos ondas de coseno al centro, media onda para bajar a cada lado y después, en reposo."""
    u = abs(x) / PERIODO
    if u <= 1:
        return AMPLITUD * math.cos(2 * math.pi * u)
    if u <= 1.5:
        return AMPLITUD * (1 + math.cos(2 * math.pi * (u - 1))) / 2
    return 0


def cuerda():
    xs = [-56 + 112 * i / PASOS for i in range(PASOS + 1)]
    # En los tramos rectos bastan los extremos.
    xs = [x for x in xs if abs(x) <= 1.5 * PERIODO + 0.5 or abs(x) == 56]
    return "M" + " L".join(f"{54 + x:.1f},{54 - altura(x):.1f}" for x in xs)


def vector(nombre, color):
    (SALIDA / f"{nombre}.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generado por herramientas/logo.py; no editar a mano. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
        f'    <path android:strokeColor="{color}" android:strokeWidth="{GROSOR}" android:strokeLineCap="round"'
        f' android:strokeLineJoin="round" android:pathData="{cuerda()}" />\n</vector>\n',
        encoding="utf-8", newline="\n")


vector("ic_launcher_foreground", VERDE)
# Para los íconos temáticos de Android 13, que ponen su propio color.
vector("ic_launcher_monochrome", "#000000")
