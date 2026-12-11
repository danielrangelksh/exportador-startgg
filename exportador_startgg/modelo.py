"""Modelo de datos normalizado, independiente de la API."""
from __future__ import annotations

from dataclasses import dataclass, field


@dataclass(frozen=True)
class Enfrentamiento:
    """Un set entre dos participantes, ya listo para serializar.

    ``personajes`` son nombres de URL de Thumbnail Generator; vacío = sin dato
    (se exporta como "random"). ``valor1``/``valor2`` son el marcador del set:
    no se exportan (las columnas 5 y 6 del lote son alts), pero sirven para
    detectar descalificaciones.
    """

    set_id: str
    nombre1: str
    nombre2: str
    personajes1: tuple[str, ...] = ()
    personajes2: tuple[str, ...] = ()
    valor1: int | None = None
    valor2: int | None = None
    ronda: str | None = None
    fase: str | None = None
    nombres_personajes1: tuple[str, ...] = ()  # nombres tal como los da start.gg
    nombres_personajes2: tuple[str, ...] = ()
    ganador: int | None = None  # 1 o 2, según winnerId
    juegos: int | None = None  # juegos reportados
    dq: bool = False


@dataclass(frozen=True)
class Exclusion:
    set_id: str
    motivo: str


@dataclass
class Informe:
    """Resumen para RF-11: recuperados, exportados, omitidos y avisos."""

    recuperados: int = 0
    exportados: list[Enfrentamiento] = field(default_factory=list)
    excluidos: list[Exclusion] = field(default_factory=list)
    descalificados: list[Enfrentamiento] = field(default_factory=list)
    todos: list[Enfrentamiento] = field(default_factory=list)  # jugados + DQ, en orden
    duplicados: int = 0
    advertencias: list[str] = field(default_factory=list)
