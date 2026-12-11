"""Archivo de resultados completos (.csv para Excel).

Incluye todos los sets jugados y las descalificaciones, con marcador, ganador,
personajes (nombres de start.gg), juegos, fase y ronda.
Formato: UTF-8 con BOM y ';' como separador, para que Excel en español
lo abra directamente con tildes y columnas correctas.
"""
from __future__ import annotations

import csv
import io
import os
from collections.abc import Iterable

from .modelo import Enfrentamiento

COLUMNAS = ["Fase", "Ronda", "Jugador 1", "Jugador 2", "Marcador 1", "Marcador 2",
            "Ganador", "Personajes J1", "Personajes J2", "Juegos", "Estado"]


def _marcador(e: Enfrentamiento, v: int | None) -> str:
    if e.dq:
        return "DQ" if v is not None and v < 0 else ""
    return "" if v is None else str(v)


def filas(enfrentamientos: Iterable[Enfrentamiento]) -> list[list[str]]:
    salida = []
    for e in enfrentamientos:
        ganador = {1: e.nombre1, 2: e.nombre2}.get(e.ganador, "")
        salida.append([
            e.fase or "", e.ronda or "", e.nombre1, e.nombre2,
            _marcador(e, e.valor1), _marcador(e, e.valor2), ganador,
            ", ".join(e.nombres_personajes1), ", ".join(e.nombres_personajes2),
            "" if e.juegos is None else str(e.juegos),
            "Descalificación" if e.dq else "Jugado",
        ])
    return salida


def a_csv(enfrentamientos: Iterable[Enfrentamiento]) -> str:
    buf = io.StringIO()
    w = csv.writer(buf, delimiter=";", lineterminator="\r\n")
    w.writerow(COLUMNAS)
    w.writerows(filas(enfrentamientos))
    return buf.getvalue()


def guardar_csv(ruta: str | os.PathLike, enfrentamientos: Iterable[Enfrentamiento],
                sobrescribir: bool = False) -> None:
    with open(ruta, "wb" if sobrescribir else "xb") as f:
        f.write(a_csv(enfrentamientos).encode("utf-8-sig"))
