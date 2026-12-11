"""Normalización de sets de start.gg y reglas de negocio RN-01..RN-05.

AVISO: la forma de los diccionarios de entrada sigue el esquema GraphQL de
start.gg tal como se conoce (slots/entrant, games/selections, standing.stats
.score.value, fullRoundText, state). NO se ha verificado contra el esquema
vigente: la API no es accesible desde este entorno. Verificar antes de
conectar el adaptador real.
"""
from __future__ import annotations

from collections.abc import Iterable
from typing import Any

from .modelo import Enfrentamiento, Exclusion, Informe
from .personajes import convertir

# Valor de ActivityState para "completado" en start.gg (pendiente de verificar).
ESTADO_COMPLETADO = 3


def _personajes_por_entrant(set_: dict, ids: tuple[str, str], avisos: list[str], juego: str,
                            solo_principal: bool = False):
    """RN-02: personajes únicos por participante, asociados por ID de entrant."""
    resultado: dict[str, list[str]] = {i: [] for i in ids}
    originales: dict[str, list[str]] = {i: [] for i in ids}
    conteo: dict[str, dict[str, int]] = {i: {} for i in ids}
    juegos = set_.get("games") or []
    juegos_sin_datos = 0
    for partida in juegos:
        selecciones = (partida or {}).get("selections") or []
        if not selecciones:
            juegos_sin_datos += 1
            continue
        for sel in selecciones:
            entrant_id = _id((sel.get("entrant") or {}).get("id"))
            nombre = (sel.get("character") or {}).get("name")
            if entrant_id not in resultado:
                avisos.append(
                    f"Set {set_.get('id')}: selección de personaje sin participante "
                    "verificable; se ignora."
                )
                continue
            if nombre:
                if nombre not in originales[entrant_id]:
                    originales[entrant_id].append(nombre)
                url = convertir(nombre, juego, avisos)
                conteo[entrant_id][url] = conteo[entrant_id].get(url, 0) + 1
                if url not in resultado[entrant_id]:
                    resultado[entrant_id].append(url)
    if juegos and 0 < juegos_sin_datos < len(juegos):
        avisos.append(
            f"Set {set_.get('id')}: personajes registrados solo en algunos juegos."
        )
    if solo_principal:
        # Personaje con más juegos; en empate, el que apareció primero.
        for i in ids:
            if resultado[i]:
                resultado[i] = [max(resultado[i], key=lambda u: conteo[i][u])]
    return (tuple(resultado[ids[0]]), tuple(resultado[ids[1]]),
            tuple(originales[ids[0]]), tuple(originales[ids[1]]))


def _id(valor: Any) -> str | None:
    return None if valor is None else str(valor)


def _nombre(entrant: dict) -> str | None:
    """RN-06: gamerTag de la inscripción al torneo (sin sponsor), como la app.

    Si el entrant no tiene exactamente un participante con gamerTag, se usa
    Entrant.name, que es el nombre en el bracket.
    """
    participantes = entrant.get("participants") or []
    if len(participantes) == 1 and (participantes[0] or {}).get("gamerTag"):
        return participantes[0]["gamerTag"]
    return entrant.get("name")


def _marcador(slot: dict) -> int | None:
    valor = (((slot.get("standing") or {}).get("stats") or {}).get("score") or {}).get("value")
    if valor is None:
        return None
    return int(valor)


def normalizar_set(set_: dict, avisos: list[str], juego: str = "ssbu",
                   solo_principal: bool = False) -> Enfrentamiento | Exclusion:
    set_id = _id(set_.get("id")) or ""
    if set_.get("state") != ESTADO_COMPLETADO:
        return Exclusion(set_id, "no completado")

    slots = set_.get("slots") or []
    entrants = [(s or {}).get("entrant") for s in slots]
    if len(slots) != 2 or any(e is None for e in entrants):
        return Exclusion(set_id, "bye o sin dos participantes")
    if any(len(e.get("participants") or [None]) > 1 for e in entrants):
        return Exclusion(set_id, "modalidad por equipos fuera de alcance")

    # RN-01: se mantiene el orden de los slots recibido; nombre, personajes y
    # marcador salen siempre del mismo slot.
    ids = (_id(entrants[0].get("id")), _id(entrants[1].get("id")))
    marcadores = (_marcador(slots[0]), _marcador(slots[1]))
    dq = any(m is not None and m < 0 for m in marcadores)

    nombres = (_nombre(entrants[0]), _nombre(entrants[1]))
    if not all(nombres):
        return Exclusion(set_id, "nombre de participante ausente")

    p1, p2, o1, o2 = _personajes_por_entrant(set_, ids, avisos, juego, solo_principal)
    ganador_id = _id(set_.get("winnerId"))
    ganador = 1 if ganador_id == ids[0] else 2 if ganador_id == ids[1] else None
    juegos = len(set_.get("games") or []) or None
    if dq:
        return Enfrentamiento(set_id=set_id, nombre1=nombres[0], nombre2=nombres[1],
                              valor1=marcadores[0], valor2=marcadores[1],
                              ronda=set_.get("fullRoundText") or None,
                              fase=((set_.get("phaseGroup") or {}).get("phase") or {}).get("name"),
                              ganador=ganador, dq=True)
    if not p1 or not p2:
        avisos.append(f"Set {set_id}: sin personajes para algún participante; random.")
    if None in marcadores:
        avisos.append(f"Set {set_id}: marcador ausente.")
    ronda = set_.get("fullRoundText") or None
    if ronda is None:
        avisos.append(f"Set {set_id}: ronda ausente; queda vacía.")
    fase = ((set_.get("phaseGroup") or {}).get("phase") or {}).get("name")

    return Enfrentamiento(
        set_id=set_id,
        nombre1=nombres[0],
        nombre2=nombres[1],
        personajes1=p1,
        personajes2=p2,
        valor1=marcadores[0],
        valor2=marcadores[1],
        ronda=ronda,
        fase=fase,
        nombres_personajes1=o1,
        nombres_personajes2=o2,
        ganador=ganador,
        juegos=juegos,
    )


def procesar(sets: Iterable[dict], juego: str = "ssbu", solo_principal: bool = False) -> Informe:
    """Normaliza, deduplica por ID (RN-05) y conserva el orden de llegada.

    El orden de salida es el orden en que la API entrega los sets (primera
    aparición). No se presenta como cronológico.
    """
    informe = Informe()
    vistos: set[str] = set()
    for set_ in sets:
        informe.recuperados += 1
        set_id = _id(set_.get("id"))
        if set_id in vistos:
            informe.duplicados += 1
            continue
        vistos.add(set_id)
        r = normalizar_set(set_, informe.advertencias, juego, solo_principal)
        if isinstance(r, Enfrentamiento):
            informe.todos.append(r)
        if isinstance(r, Enfrentamiento) and r.dq:
            informe.descalificados.append(r)
            informe.excluidos.append(Exclusion(r.set_id, "descalificación"))
        elif isinstance(r, Exclusion):
            informe.excluidos.append(r)
        else:
            informe.exportados.append(r)
    return informe
