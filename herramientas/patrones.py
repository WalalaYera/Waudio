"""Genera los patrones de fondo (res/drawable/pattern_*.xml).

Cada patrón es un azulejo de 240 x 240 que se repite sin que se noten los bordes.
Para sumar uno: agregar sus dibujos a TEMAS, correr `python herramientas/patrones.py`
y agregarlo a AppBackdrop en SettingsRepository.kt y a Backdrop.kt.
Con `--svg carpeta` también deja cada azulejo en SVG, para revisarlo en el navegador.
"""
import math
import random
import sys
from pathlib import Path

LADO = 240
SALIDA = Path(__file__).parent.parent / "app/src/main/res/drawable"

CORAZON = "M12,20 C5,15 3,11.5 3,8.5 C3,3.5 9.5,3 12,7.5 C14.5,3 21,3.5 21,8.5 C21,11.5 19,15 12,20 Z"
HUELLA = ("M12,12.5 C9,12.5 6.5,16 7,18.5 C7.6,21 10,19.8 12,19.8 C14,19.8 16.4,21 17,18.5 C17.5,16 15,12.5 12,12.5 Z "
          "M5,9 C3.4,9.3 3.2,13 5,13.6 C7,14 7.2,9 5,9 Z M9,4 C7.2,4.2 7.2,9 9.2,9.2 C11.2,9.2 11,4 9,4 Z "
          "M15,4 C13,4 12.8,9.2 14.8,9.2 C16.8,9 16.8,4.2 15,4 Z M19,9 C16.8,9 17,14 19,13.6 C20.8,13 20.6,9.3 19,9 Z")


def circulo(x, y, r):
    return f"M{x - r},{y} a{r},{r} 0 1 0 {2 * r},0 a{r},{r} 0 1 0 {-2 * r},0 Z"


def copo():
    p = []
    for k in range(6):
        a = math.radians(60 * k)
        f = lambda d, da=0: f"{12 + d * math.cos(a + da):.2f},{12 + d * math.sin(a + da):.2f}"
        p.append(f"M12,12 L{f(10)} M{f(9, .32)} L{f(6)} L{f(9, -.32)}")
    return " ".join(p)


def fuegos():
    p = []
    for k in range(10):
        a = math.radians(36 * k)
        d0, d1 = (4, 10) if k % 2 else (5, 7.5)
        p.append(f"M{12 + d0 * math.cos(a):.2f},{12 + d0 * math.sin(a):.2f} L{12 + d1 * math.cos(a):.2f},{12 + d1 * math.sin(a):.2f}")
    return " ".join(p)


# Dibujos de línea en una caja de 24 x 24.
TEMAS = {
    "holidays": [
        "M12,2 L7,8 H9.5 L5,14 H8 L3.5,20 H20.5 L16,14 H19 L14.5,8 H17 Z M12,20 V23",
        "M4,10.5 H20 V21.5 H4 Z M3,7 H21 V10.5 H3 Z M12,7 V21.5 M12,7 C8.5,7 6,5 7,3 C8.2,1 11.6,3 12,7 C12.4,3 15.8,1 17,3 C18,5 15.5,7 12,7",
        circulo(12, 14.5, 7.5) + " M10,7.2 V4.8 H14 V7.2 M12,4.8 V3 M4.8,13 C8,16 10,10 13,13 C15.5,15.5 17,13 19.2,12.6 M6,19 C9,20.5 14,17 18.6,18",
        "M6.5,22 V8.5 C6.5,0.5 19,0.5 19,8.5 V10 H15.2 V8.5 C15.2,5 10.3,5 10.3,8.5 V22 Z M6.5,13 L10.3,10.4 M6.5,17.5 L10.3,14.9 M6.5,22 L10.3,19.4 M10.6,7 L7.6,4.8 M14.4,6.4 L16.4,3.4",
        "M8,2 H16 L15.2,10.5 C15,14.5 9,14.5 8.8,10.5 Z M12,13.5 V21.5 M8.5,21.5 H15.5 M8.4,6.5 H15.6 M11,9.5 V9.6 M13,8.6 V8.7 M12.2,11.3 V11.4",
        copo(),
        fuegos(),
        "M12,3.5 C8,3.5 7,7 7,11 C7,15 5,16 4.5,18.5 H19.5 C19,16 17,15 17,11 C17,7 16,3.5 12,3.5 Z M9.8,18.7 C10,21.8 14,21.8 14.2,18.7 M12,3.5 V1.8",
        circulo(12, 12, 9.5) + " M12,12 V5.5 M12,12 L10,7.8 M12,2.5 V3.6 M21.5,12 H20.4 M12,21.5 V20.4 M2.5,12 H3.6",
        "M12,3.5 L5,19.5 C9,22 15,22 19,19.5 Z M9.7,8.8 L15.6,11.8 M7.4,14 L17.6,16.4 M12,3.5 L10,1.6 M12,3.5 L14.2,1.8 M12,3.5 V1",
        "M12,2.8 L14.7,8.6 L21,9.4 L16.4,13.8 L17.6,20.1 L12,17 L6.4,20.1 L7.6,13.8 L3,9.4 L9.3,8.6 Z",
    ],
    "cats": [
        "M5,10 L4.4,3.4 L9,6.2 C11,5.7 13,5.7 15,6.2 L19.6,3.4 L19,10 C21,16 17,20.5 12,20.5 C7,20.5 3,16 5,10 Z M9,11.5 V12.6 M15,11.5 V12.6 "
        "M11.1,14.8 H12.9 L12,15.8 Z M12,15.8 C11.7,17.4 9.9,17.5 9.3,16.6 M12,15.8 C12.3,17.4 14.1,17.5 14.7,16.6 M5.8,14.6 L1.8,13.8 M6,16.4 L2.2,17.2 M18.2,14.6 L22.2,13.8 M18,16.4 L21.8,17.2",
        "M7.2,2.6 L7.6,8.6 C5.6,12 4.6,15 4.6,18 C4.6,21 6.5,21.6 11.5,21.6 C16.5,21.6 18,21 18,18 C18,15 17,12 15.2,8.6 L15.6,2.6 L12.9,4.8 H9.9 Z M17.8,19.8 C23,20 23,14.5 20.2,12.6",
        HUELLA,
        "M2.5,12 C7,5.5 13,5.5 17,12 C13,18.5 7,18.5 2.5,12 Z M17,12 L22,7.5 C20.8,10.5 20.8,13.5 22,16.5 Z M6.6,11 V11.1 M10.5,8.6 C12,10.8 12,13.2 10.5,15.4",
        circulo(11, 11, 8.5) + " M4,6.5 C9,7 14,12 14.8,18.6 M7.5,3.4 C13,5 17,9.5 18.6,14.4 M2.6,11.5 C6,12 9.5,15 10.5,19.4 M15.6,18.2 C17.5,21.5 20,19 22.5,21.5",
        "M3,12 H17 M7,8 V16 M10.5,7 V17 M14,8.5 V15.5 M17,12 L21.5,7.8 V16.2 Z M3,12 C1.5,9.5 4.5,8 5.2,10.4 M3,12 C1.5,14.5 4.5,16 5.2,13.6",
        CORAZON,
        "M3,17.5 C3,11 9,9 13,10 C18,11 20.5,14 21,17.5 Z M8.6,10.2 C7,6.5 12.5,5.6 12.8,9.9 M17.6,14.4 V14.5 M3,17.5 C0.5,16 1.5,12 4,12.6",
    ],
    "dogs": [
        "M7,6 C9,4.4 15,4.4 17,6 C18.2,9 18.2,13 17,16.4 C15.6,20 8.4,20 7,16.4 C5.8,13 5.8,9 7,6 Z M7,6 C3.6,4.8 1.6,8.4 2.4,13.4 C3,16 5.6,15.2 6.2,12 "
        "M17,6 C20.4,4.8 22.4,8.4 21.6,13.4 C21,16 18.4,15.2 17.8,12 M9.6,10 V11 M14.4,10 V11 M10.4,13 H13.6 L12,14.7 Z M12,14.7 V16 M9.8,16 C10.6,17 13.4,17 14.2,16 M11,16.7 C11,19.6 13,19.6 13,16.7",
        "M8,10 H16 C14.8,7 18,5.4 19.3,7.7 C22.2,7.5 22.4,11 20,12 C22.4,13 22.2,16.5 19.3,16.3 C18,18.6 14.8,17 16,14 H8 C9.2,17 6,18.6 4.7,16.3 C1.8,16.5 1.6,13 4,12 C1.6,11 1.8,7.5 4.7,7.7 C6,5.4 9.2,7 8,10 Z",
        "M2.5,12 L12,3.5 L21.5,12 M5,9.8 V21 H19 V9.8 M8.8,21 V16.4 C8.8,12 15.2,12 15.2,16.4 V21",
        circulo(12, 12, 9) + " M5.2,6.2 C9.5,9 9.5,15 5.2,17.8 M18.8,6.2 C14.5,9 14.5,15 18.8,17.8",
        "M4.5,13 H19.5 L21.5,20.5 H2.5 Z M6.2,13 C7,8.5 17,8.5 17.8,13 M9.6,11.6 V11.7 M12.4,10.8 V10.9 M14.8,11.8 V11.9",
        HUELLA,
        "M2,10.4 C2.2,7.6 5.4,6.4 8,8 L9.6,11 H18 C20.2,11 21,12.6 21,14.4 V19.4 H18.4 V16.4 H11 V19.4 H8.4 V14 C6.6,13.6 5.8,12.6 5.6,11.6 Z M8,8 C10.4,8.4 10.4,12.6 8.2,12.4 M20.4,12 C22.4,11.4 22.6,9.4 22,7.8 M5.2,9 V9.1",
        CORAZON,
    ],
}


def grupo(d, x, y, giro, escala, grosor):
    """Un dibujo centrado en (x, y), repetido al otro lado si se sale del azulejo."""
    # 28 cubre también las rosetas del jaguar, que se salen de la caja de 24.
    r = 28 * escala
    for dx in (-LADO, 0, LADO):
        for dy in (-LADO, 0, LADO):
            if -r < x + dx < LADO + r and -r < y + dy < LADO + r:
                yield dict(d=d, x=round(x + dx, 1), y=round(y + dy, 1), g=round(giro), e=round(escala, 2), w=grosor)


def dibujos(iconos, semilla):
    azar = random.Random(semilla)
    n = 5
    paso = LADO / n
    anteriores = {}
    for fila in range(n):
        for col in range(n):
            # No repetir el dibujo de los vecinos, contando los que quedan al otro lado del borde.
            vecinos = {anteriores.get(((fila + a) % n, (col + b) % n)) for a in (-2, -1, 0, 1, 2) for b in (-1, 0, 1)}
            libres = [i for i in range(len(iconos)) if i not in vecinos]
            usados = list(anteriores.values())
            i = min(libres or range(len(iconos)), key=lambda k: (usados.count(k), azar.random()))
            anteriores[(fila, col)] = i
            x = (col + 0.5 + 0.4 * fila + azar.uniform(-.06, .06)) * paso % LADO
            y = (fila + 0.5 + azar.uniform(-.08, .08)) * paso
            yield from grupo(iconos[i], x, y, azar.uniform(-24, 24), azar.uniform(1.2, 1.4), 1.25)
            # Relleno chico en el hueco entre cuatro dibujos.
            chico = azar.choice([circulo(12, 12, 2), "M12,9.5 V14.5 M9.5,12 H14.5", circulo(12, 12, .5)])
            yield from grupo(chico, (x + paso / 2) % LADO, (y + paso / 2) % LADO, azar.uniform(0, 45), 1.0, 1.4)


def jaguar(semilla):
    azar = random.Random(semilla)
    puestos = []

    def cabe(x, y, r):
        for a, b, s in puestos:
            dx, dy = abs(x - a), abs(y - b)
            if math.hypot(min(dx, LADO - dx), min(dy, LADO - dy)) < r + s:
                return False
        return True

    for r, intentos in ((21, 1500), (16, 1500), (11, 1500), (5, 1200)):
        for _ in range(intentos):
            x, y = azar.uniform(0, LADO), azar.uniform(0, LADO)
            if cabe(x, y, r):
                puestos.append((x, y, r))
    for x, y, r in puestos:
        e = 1.0
        if r <= 5:
            yield from grupo(f"M11,12 L{azar.uniform(12, 14):.1f},{azar.uniform(11, 14):.1f}", x, y, azar.uniform(0, 180), e, 4.5)
            continue
        # Roseta: un anillo irregular cortado en manchas, a veces con puntos adentro.
        radio = r * .72
        estira, eje = azar.uniform(.78, 1), azar.uniform(0, math.pi)
        n = {21: azar.choice([4, 5, 6]), 16: azar.choice([3, 4, 5]), 11: 3}[r]
        a = azar.uniform(0, 6.28)
        for k in range(n):
            ancho = 6.283 / n
            hueco = azar.uniform(.4, .75) * (21 / r) ** .5
            pts = []
            for t in range(9):
                b = a + k * ancho + (ancho - hueco) * t / 8
                q = radio * (1 + .09 * math.sin(2 * b + r) + .05 * math.sin(5 * b))
                u, v = q * math.cos(b), q * estira * math.sin(b)
                pts.append((12 + u * math.cos(eje) - v * math.sin(eje), 12 + u * math.sin(eje) + v * math.cos(eje)))
            d = "M" + " L".join(f"{p:.1f},{q:.1f}" for p, q in pts)
            yield from grupo(d, x, y, 0, e, round(azar.uniform(4.6, 6.6) * (r / 21) ** .4, 1))
        for _ in range({21: 2, 16: 1, 11: 0}[r]):
            u, v = azar.uniform(-.25, .25) * r, azar.uniform(-.25, .25) * r
            yield from grupo(f"M{12 + u:.1f},{12 + v:.1f} l.6,.8", x, y, 0, e, 4)


def vector(piezas):
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           "<!-- Generado por herramientas/patrones.py; no editar a mano. -->",
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           f'    android:width="{LADO}dp" android:height="{LADO}dp"',
           f'    android:viewportWidth="{LADO}" android:viewportHeight="{LADO}">']
    for p in piezas:
        out.append(f'    <group android:translateX="{p["x"] - 12:.1f}" android:translateY="{p["y"] - 12:.1f}" android:pivotX="12" android:pivotY="12"'
                   f' android:rotation="{p["g"]}" android:scaleX="{p["e"]}" android:scaleY="{p["e"]}">')
        out.append(f'        <path android:strokeColor="#000000" android:strokeWidth="{p["w"]}" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="{p["d"]}" />')
        out.append("    </group>")
    return "\n".join(out + ["</vector>", ""])


def svg(piezas):
    g = "".join(f'<path transform="translate({p["x"] - 12:.1f} {p["y"] - 12:.1f}) rotate({p["g"]} 12 12) translate(12 12) scale({p["e"]}) translate(-12 -12)" stroke-width="{p["w"]}" d="{p["d"]}"/>'
                for p in piezas)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{LADO}" height="{LADO}" viewBox="0 0 {LADO} {LADO}">'
            f'<g fill="none" stroke="#000" stroke-linecap="round" stroke-linejoin="round">{g}</g></svg>')


if __name__ == "__main__":
    patrones = {k: list(dibujos(v, 7)) for k, v in TEMAS.items()}
    patrones["jaguar"] = list(jaguar(3))
    for nombre, piezas in patrones.items():
        (SALIDA / f"pattern_{nombre}.xml").write_text(vector(piezas), encoding="utf-8", newline="\n")
        if "--svg" in sys.argv:
            (Path(sys.argv[sys.argv.index("--svg") + 1]) / f"{nombre}.svg").write_text(svg(piezas), encoding="utf-8")
