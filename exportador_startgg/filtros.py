"""RF-05: filtros locales por fase, ronda y participante.

El estado se aplica en el normalizador (solo sets completados, RN-04).
"""
from __future__ import annotations

from collections.abc import Iterable

from .modelo import Enfrentamiento


def _norm(s: str | None) -> str:
    return (s or "").casefold().strip()


def filtrar(enfrentamientos: Iterable[Enfrentamiento], fases: Iterable[str] = (),
            rondas: Iterable[str] = (), participante: str | None = None) -> list[Enfrentamiento]:
    fases_n = {_norm(f) for f in fases}
    rondas_n = {_norm(r) for r in rondas}
    p = _norm(participante)
    salida = []
    for e in enfrentamientos:
        if fases_n and _norm(e.fase) not in fases_n:
            continue
        if rondas_n and _norm(e.ronda) not in rondas_n:
            continue
        if p and p not in _norm(e.nombre1) and p not in _norm(e.nombre2):
            continue
        salida.append(e)
    return salida
