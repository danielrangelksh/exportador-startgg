"""Adaptador de la API GraphQL de start.gg (RF-01..RF-04, RF-12, RNF-01/03/04).

Esquema verificado contra la referencia oficial (developer.start.gg, dic 2026):
Query.tournament(slug), Query.event(slug), Tournament.events,
Event.sets(page, perPage, filters) -> SetConnection{pageInfo{total totalPages}, nodes},
Set.slots/games/fullRoundText/state/phaseGroup, SetSlot.entrant/standing,
Standing.stats.score.value (Float), GameSelection.entrant/character.

Límites oficiales: 80 solicitudes por 60 s de media y 1000 objetos por solicitud.
"""
from __future__ import annotations

import json
import re
import time
import urllib.error
import urllib.request
from collections.abc import Callable
from dataclasses import dataclass, field
from urllib.parse import urlparse

URL_API = "https://api.start.gg/gql/alpha"
INTERVALO_MINIMO = 60 / 80  # segundos entre solicitudes
# ~50 objetos por set con la consulta de abajo; 15 por página queda bajo 1000.
SETS_POR_PAGINA = 15


class ErrorExportador(Exception):
    """Error con mensaje en español apto para mostrar al usuario."""


class ErrorEntrada(ErrorExportador):
    pass


class ErrorAutenticacion(ErrorExportador):
    pass


class ErrorNoEncontrado(ErrorExportador):
    pass


class ErrorAPI(ErrorExportador):
    pass


# --- RF-02: entrada --------------------------------------------------------

_SLUG = r"[a-z0-9][a-z0-9-]*"


@dataclass(frozen=True)
class Referencia:
    torneo: str
    evento: str | None = None

    @property
    def slug_torneo(self) -> str:
        return f"tournament/{self.torneo}"

    @property
    def slug_evento(self) -> str | None:
        return None if self.evento is None else f"tournament/{self.torneo}/event/{self.evento}"


def interpretar_entrada(texto: str) -> Referencia:
    """Acepta URL de start.gg, 'tournament/x[/event/y]' o el slug 'x'."""
    t = (texto or "").strip()
    if not t:
        raise ErrorEntrada("Indica la URL o el identificador del torneo.")
    if "://" in t:
        url = urlparse(t)
        if url.hostname not in ("start.gg", "www.start.gg", "smash.gg", "www.smash.gg"):
            raise ErrorEntrada("La URL no es de start.gg.")
        t = url.path
    partes = [p for p in t.lower().strip("/").split("/") if p]
    if partes and partes[0] == "tournament":
        partes = partes[1:]
    if not partes or not re.fullmatch(_SLUG, partes[0]):
        raise ErrorEntrada("Formato de torneo no válido.")
    evento = None
    if len(partes) >= 3 and partes[1] == "event":
        if not re.fullmatch(_SLUG, partes[2]):
            raise ErrorEntrada("Formato de evento no válido.")
        evento = partes[2]
    elif len(partes) > 1 and partes[1] not in ("details", "events", "overview"):
        raise ErrorEntrada("Formato de URL no reconocido.")
    return Referencia(partes[0], evento)


# --- Transporte HTTP --------------------------------------------------------

Transporte = Callable[[dict], tuple[int, dict]]


def transporte_http(token: str, timeout: float = 20.0) -> Transporte:
    def enviar(cuerpo: dict) -> tuple[int, dict]:
        req = urllib.request.Request(
            URL_API,
            data=json.dumps(cuerpo).encode("utf-8"),
            headers={"Content-Type": "application/json",
                     "Authorization": f"Bearer {token}"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return r.status, json.loads(r.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            try:
                datos = json.loads(e.read().decode("utf-8"))
            except ValueError:
                datos = {}
            return e.code, datos
    return enviar


# --- Cliente ----------------------------------------------------------------

CONSULTA_TORNEO = """
query Torneo($slug: String!) {
  tournament(slug: $slug) { id name slug events { id name slug } }
}"""

CONSULTA_SETS = """
query Sets($slug: String!, $page: Int!, $perPage: Int!) {
  event(slug: $slug) {
    id name slug
    tournament { name slug images { type width height url(width: 200) } }
    sets(page: $page, perPage: $perPage) {
      pageInfo { total totalPages }
      nodes {
        id state fullRoundText winnerId
        phaseGroup { phase { name } }
        slots {
          entrant { id name participants { id gamerTag } }
          standing { stats { score { value } } }
        }
        games { selections { entrant { id } character { name } } }
      }
    }
  }
}"""


@dataclass
class ResultadoSets:
    torneo: str
    evento: str
    sets: list[dict] = field(default_factory=list)
    total_declarado: int | None = None
    completo: bool = True
    error: str | None = None
    slug_torneo: str = ""
    imagenes: list[dict] = field(default_factory=list)


class Cliente:
    def __init__(self, transporte: Transporte, reintentos: int = 3,
                 espera: Callable[[float], None] = time.sleep,
                 reloj: Callable[[], float] = time.monotonic):
        self._enviar = transporte
        self._reintentos = reintentos
        self._espera = espera
        self._reloj = reloj
        self._ultima: float | None = None

    def _consultar(self, consulta: str, variables: dict) -> dict:
        intento = 0
        while True:
            if self._ultima is not None:
                restante = INTERVALO_MINIMO - (self._reloj() - self._ultima)
                if restante > 0:
                    self._espera(restante)
            self._ultima = self._reloj()
            try:
                estado, datos = self._enviar({"query": consulta, "variables": variables})
            except (TimeoutError, OSError):
                estado, datos = None, {}
            mensaje = str((datos or {}).get("message") or "")
            if estado in (401, 403) or "authentication" in mensaje.lower():
                raise ErrorAutenticacion("Credencial de start.gg no válida o sin permiso.")
            transitorio = estado is None or estado == 429 or estado >= 500 or "rate limit" in mensaje.lower()
            if transitorio:
                intento += 1
                if intento > self._reintentos:
                    raise ErrorAPI("start.gg no respondió tras varios intentos.")
                self._espera(2 ** intento)
                continue
            if estado != 200 or datos.get("errors") or "data" not in datos:
                detalle = mensaje or "; ".join(
                    str(e.get("message")) for e in datos.get("errors") or [])
                raise ErrorAPI(f"Consulta rechazada por start.gg: {detalle or estado}")
            return datos["data"]

    def eventos(self, ref: Referencia) -> tuple[str, list[dict]]:
        """RF-03: nombre del torneo y sus eventos."""
        t = self._consultar(CONSULTA_TORNEO, {"slug": ref.slug_torneo}).get("tournament")
        if not t:
            raise ErrorNoEncontrado("El torneo no existe o no es accesible.")
        return t["name"], list(t.get("events") or [])

    def sets_evento(self, slug_evento: str, por_pagina: int = SETS_POR_PAGINA) -> ResultadoSets:
        """RF-04: recorre todas las páginas. RF-12: marca el resultado incompleto si falla una."""
        pagina, total_paginas = 1, 1
        resultado: ResultadoSets | None = None
        while pagina <= total_paginas:
            try:
                datos = self._consultar(CONSULTA_SETS, {"slug": slug_evento, "page": pagina,
                                                        "perPage": por_pagina})
            except ErrorAutenticacion:
                raise
            except ErrorAPI as e:
                if resultado is None:
                    raise
                resultado.completo = False
                resultado.error = f"Falló la página {pagina} de {total_paginas}: {e}"
                return resultado
            ev = datos.get("event")
            if not ev:
                raise ErrorNoEncontrado("El evento no existe o no es accesible.")
            conexion = ev.get("sets") or {}
            info = conexion.get("pageInfo") or {}
            if resultado is None:
                t = ev.get("tournament") or {}
                resultado = ResultadoSets(torneo=t.get("name") or "",
                                          evento=ev.get("name") or "",
                                          total_declarado=info.get("total"),
                                          slug_torneo=(t.get("slug") or "").rsplit("/", 1)[-1],
                                          imagenes=list(t.get("images") or []))
            total_paginas = info.get("totalPages") or 0
            resultado.sets.extend(conexion.get("nodes") or [])
            pagina += 1
        assert resultado is not None
        return resultado
