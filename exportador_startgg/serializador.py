"""Serializador del archivo de lotes de Thumbnail Generator v4.6.2.

Formato (archivo de ejemplo y salida de la propia app; el README de la app
muestra juego y fecha invertidos, pero la app genera y lee este orden):

    diminutivo;juego;fecha_o_evento;arte
    jugador1;jugador2;pj1;pj2;alt1;alt2;ronda        (una línea por set)

- Personajes: nombre de URL; varios se separan con coma sin espacio.
- start.gg no informa alts: se usa 1 (como hace la propia app).
- Personaje desconocido: "random" (convención de la app).
- La app no admite escapes: ';' y saltos de línea se reemplazan por espacio.

La vista previa (RF-09) y el archivo (RF-10) usan ``serializar``.
"""
from __future__ import annotations

import os
import re
from collections.abc import Iterable
from dataclasses import dataclass

from .modelo import Enfrentamiento
from .personajes import ALEATORIO

ALT_POR_DEFECTO = "1"


@dataclass(frozen=True)
class Cabecera:
    diminutivo: str
    fecha_evento: str
    juego: str = "ssbu"
    arte: str = "render"


def limpiar(texto: str | None) -> str:
    """Quita lo que rompería el formato: ';' y saltos de línea."""
    return re.sub(r"\s+", " ", re.sub(r"[;\r\n]", " ", texto or "")).strip()


def _personajes(lista: tuple[str, ...]) -> str:
    return ",".join(limpiar(p).replace(",", "") for p in lista) if lista else ALEATORIO


def linea_set(e: Enfrentamiento) -> str:
    return ";".join((
        limpiar(e.nombre1), limpiar(e.nombre2),
        _personajes(e.personajes1), _personajes(e.personajes2),
        ALT_POR_DEFECTO, ALT_POR_DEFECTO,
        limpiar(e.ronda),
    ))


def linea_cabecera(c: Cabecera) -> str:
    return ";".join(limpiar(x) for x in (c.diminutivo, c.juego, c.fecha_evento, c.arte))


def serializar(cabecera: Cabecera, enfrentamientos: Iterable[Enfrentamiento]) -> str:
    lineas = [linea_cabecera(cabecera)] + [linea_set(e) for e in enfrentamientos]
    return "\n".join(lineas) + "\n"


def guardar(ruta: str | os.PathLike, contenido: str, sobrescribir: bool = False) -> None:
    """Escribe UTF-8 sin BOM con LF. No sobrescribe salvo autorización."""
    with open(ruta, "wb" if sobrescribir else "xb") as f:
        f.write(contenido.encode("utf-8"))
