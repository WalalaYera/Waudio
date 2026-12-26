"""Escribe versiones.json, la lista que lee la app para saber si hay una versión nueva.

Se corre después de publicar una Release, y el archivo se sube a main. La app no consulta la API de
GitHub directamente porque permite solo 60 consultas por hora a cada red, sumando todos sus equipos.

Uso: python herramientas/versiones.py   (necesita GitHub CLI con la sesión iniciada)
"""
import json
import pathlib
import shutil
import subprocess

REPO = "WalalaYera/Waudio"
CUANTAS = 3
GH = shutil.which("gh") or r"C:\Program Files\GitHub CLI\gh.exe"

respuesta = subprocess.run(
    [GH, "api", f"repos/{REPO}/releases?per_page=10"], check=True, capture_output=True
).stdout

# Mismos nombres que usa GitHub: la app lee igual este archivo y la API.
lista = []
for r in json.loads(respuesta):
    apks = [a for a in r["assets"] if a["name"].endswith("-arm64.apk") and a.get("digest")]
    if r["draft"] or not apks:
        continue
    campos = ("name", "size", "digest", "browser_download_url")
    lista.append({"tag_name": r["tag_name"], "assets": [{c: apks[0][c] for c in campos}]})

if not lista:
    raise SystemExit("No hay ninguna versión con APK: no se cambia el archivo.")
destino = pathlib.Path(__file__).resolve().parent.parent / "versiones.json"
destino.write_text(json.dumps(lista[:CUANTAS], indent=2) + "\n", encoding="utf-8", newline="\n")
print("versiones.json:", ", ".join(r["tag_name"] for r in lista[:CUANTAS]))
