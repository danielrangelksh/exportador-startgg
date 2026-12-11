"""Logo del torneo de start.gg en Thumbnail Generator.

La app solo dibuja un logo en su marco estándar (customForeground = false), con
logos de 200x200. Se crea o actualiza en settings/tournaments/tournaments.json un
estilo con id "startgg" copiado del estilo elegido (fondo, colores e imágenes de
personajes), con marco estándar y el logo descargado de start.gg.
"""
from __future__ import annotations

import copy
import json
import re
import shutil
import urllib.request
from pathlib import Path
from urllib.parse import urlparse

ID_ESTILO = "startgg"
TAMANO_LOGO = 200


def elegir_logo(imagenes: list[dict]) -> dict | None:
    """Imagen de perfil del torneo (su logo); si no hay, ninguna."""
    for img in imagenes or []:
        if (img or {}).get("type") == "profile" and img.get("url"):
            return img
    return None


def escala(img: dict) -> float:
    """Escala para que el lado mayor quede en 200 px (la URL ya pide 200 de ancho)."""
    w, h = img.get("width") or 0, img.get("height") or 0
    if not w or not h:
        return 1.0
    alto = h * TAMANO_LOGO / w  # tamaño de la imagen servida con width=200
    return round(TAMANO_LOGO / max(TAMANO_LOGO, alto), 4)


def ruta_relativa_logo(slug: str, url: str) -> str:
    ext = Path(urlparse(url).path).suffix.lower()
    if ext not in (".png", ".jpg", ".jpeg", ".gif"):
        ext = ".png"
    nombre = re.sub(r"[^a-z0-9-]", "", slug.lower()) or "torneo"
    return f"assets/tournaments/logos/startgg_{nombre}{ext}"


def descargar(url: str, destino: Path, timeout: float = 20.0) -> None:
    destino.parent.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "exportador-startgg"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        datos = r.read()
    destino.write_bytes(datos)


def crear_estilo(ruta_json: Path, base_id: str, logo: str, escala_logo: float,
                 nombre_torneo: str) -> str:
    """Escribe el estilo "startgg" y devuelve su id. Respalda el json la primera vez."""
    torneos = json.loads(ruta_json.read_text(encoding="utf-8"))
    base = next((t for t in torneos if t.get("id") == base_id), None)
    if base is None:
        raise ValueError(f"No existe el estilo {base_id} en Thumbnail Generator.")
    respaldo = ruta_json.with_name(ruta_json.name + ".antes-exportador")
    if not respaldo.exists():
        shutil.copyfile(ruta_json, respaldo)
    nuevo = copy.deepcopy(base)
    nuevo["id"] = ID_ESTILO
    nuevo["name"] = f"start.gg - {nombre_torneo}"[:60]
    nuevo["logo"] = logo
    for ajustes in nuevo.get("thumbnailSettings") or []:
        fg = ajustes.setdefault("foreground", {})
        fg["customForeground"] = False
        fg["foregroundImage"] = ""
        fg["logo"] = {"image": logo, "scale": escala_logo, "verticalOffset": 0,
                      "aboveForeground": True}
    torneos = [t for t in torneos if t.get("id") != ID_ESTILO] + [nuevo]
    ruta_json.write_text(json.dumps(torneos, ensure_ascii=False, indent=4), encoding="utf-8")
    return ID_ESTILO


def preparar_logo(base: Path, base_id: str, imagenes: list[dict], slug: str,
                  nombre_torneo: str) -> str:
    """Descarga el logo y crea el estilo. Devuelve el diminutivo a usar en el lote."""
    img = elegir_logo(imagenes)
    if img is None:
        raise ValueError("El torneo no tiene logo en start.gg.")
    rel = ruta_relativa_logo(slug, img["url"])
    descargar(img["url"], base / rel)
    return crear_estilo(base / "settings" / "tournaments" / "tournaments.json",
                        base_id, rel, escala(img), nombre_torneo)
