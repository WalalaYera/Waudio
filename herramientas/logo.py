"""Genera el logo: una cuerda que vibra y dibuja una W (res/drawable/logo_*.xml).

El lienzo de un ícono adaptable mide 108 x 108 y cada teléfono recorta la forma que use:
cuadrado redondeado, círculo u otra. Solo se ve el cuadro central de 72 x 72.

También genera un ícono por cada fila de ICONOS. Para sumar uno: agregarlo ahí, ejecutar este
script, y agregar su alias en AndroidManifest.xml y su entrada en LogoIcon.kt. Nunca quitar ni
renombrar un alias publicado: quien lo tenga elegido se quedaría sin ícono para abrir la app.
"""
import math
from pathlib import Path

RES = Path(__file__).parent.parent / "app/src/main/res"
SALIDA = RES / "drawable"
# Nombre: fondo y cuerda. El primero es el predeterminado: Bosque en modo oscuro (ui/theme/Palette.kt).
ICONOS = {
    "bosque": ("#0D1610", "#8CD0A3"),
    "bosque_naranjo": ("#1E4630", "#FF9E57"),
    "coral": ("#A8320F", "#FFD9CC"),
    "oceano_coral": ("#0B3A52", "#FF9279"),
    "indigo_ambar": ("#2A2F75", "#FFC857"),
    "ciruela_menta": ("#5A1F4C", "#8FE3C4"),
    "grafito": ("#1B1D21", "#C9CDD3"),
    "negro_verde": ("#000000", "#4CE08A"),
    "claro": ("#F3F7F3", "#1F7A4A"),
}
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


# Para los íconos temáticos de Android 13, que ponen su propio color, y para dibujarlo en la app.
vector("logo_monocromo", "#000000")

AVISO = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generado por herramientas/logo.py; no editar a mano. -->\n'
colores = ""
for i, (nombre, (fondo, color)) in enumerate(ICONOS.items()):
    # El predeterminado conserva sus nombres originales.
    sufijo = "" if i == 0 else f"_{nombre}"
    colores += f'    <color name="logo_fondo{sufijo}">{fondo}</color>\n'
    colores += f'    <color name="logo_color{sufijo}">{color}</color>\n'
    vector(f"logo_cuerda{sufijo}", f"@color/logo_color{sufijo}")
    (RES / "drawable-anydpi-v26" / f"logo_app{sufijo}.xml").write_text(
        AVISO + '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        f'    <background android:drawable="@color/logo_fondo{sufijo}" />\n'
        f'    <foreground android:drawable="@drawable/logo_cuerda{sufijo}" />\n'
        '    <monochrome android:drawable="@drawable/logo_monocromo" />\n</adaptive-icon>\n',
        encoding="utf-8", newline="\n")
(RES / "values" / "logo.xml").write_text(AVISO + f"<resources>\n{colores}</resources>\n", encoding="utf-8", newline="\n")
