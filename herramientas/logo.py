"""Genera el logo: una cuerda que vibra y dibuja una W (res/drawable/ic_launcher_*.xml).

El lienzo de un ícono adaptable mide 108 x 108 y cada teléfono recorta la forma que use:
cuadrado redondeado, círculo u otra. Solo se ve el cuadro central de 72 x 72.
"""
import math
from pathlib import Path

SALIDA = Path(__file__).parent.parent / "app/src/main/res/drawable"
VERDE, NARANJO, AMARILLO = "#8BD5A5", "#C4541A", "#F2B632"
PASOS = 120


def cuerda(amplitud, desfase=0.0):
    """Entra y sale por la línea de reposo; al centro baja dos veces y forma la W."""
    periodo, medio, reposo = 0.45, 0.75, 0.45
    puntos = []
    for i in range(PASOS + 1):
        x = -1.08 + 2.16 * i / PASOS
        u = abs(x - desfase) / periodo
        c = math.cos(2 * math.pi * u)
        if u <= 0.5:
            y = c * (medio + 1) / 2 + (medio - 1) / 2
        elif u <= 1:
            y = c
        else:
            y = reposo + (1 - reposo) * (1 + math.cos(math.pi * min((u - 1) / 0.62, 1))) / 2
        puntos.append(f"{54 + 50 * x:.1f},{54 - 19 * (reposo + (y - reposo) * amplitud):.1f}")
    return "M" + " L".join(puntos)


def vector(nombre, lineas):
    rutas = "\n".join(
        f'    <path android:strokeColor="{color}" android:strokeWidth="{ancho}" android:strokeLineCap="round"'
        f' android:strokeLineJoin="round" android:pathData="{d}" />'
        for d, color, ancho in lineas
    )
    (SALIDA / f"{nombre}.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generado por herramientas/logo.py; no editar a mano. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
        f"{rutas}\n</vector>\n", encoding="utf-8", newline="\n")


vector("ic_launcher_foreground", [
    (cuerda(0.78, 0.12), AMARILLO, 2.6), (cuerda(0.78, -0.12), NARANJO, 2.6), (cuerda(1.05), VERDE, 6)])
# Para los íconos temáticos de Android 13: un solo color, sin las cuerdas de atrás.
vector("ic_launcher_monochrome", [(cuerda(1.05), "#000000", 6)])
