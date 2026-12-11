"""Interfaz de línea de comandos (provisional mientras se decide la interfaz)."""
from __future__ import annotations

import argparse
import os
import sys

from .api import (Cliente, ErrorExportador, Referencia, interpretar_entrada,
                  transporte_http)
from .filtros import filtrar
from .normalizador import procesar
from .resultados import guardar_csv
from .serializador import Cabecera, guardar, serializar

VARIABLE_TOKEN = "STARTGG_TOKEN"


def _argumentos(argv):
    p = argparse.ArgumentParser(
        prog="exportador_startgg",
        description="Exporta sets de un evento de start.gg al archivo de lotes de Thumbnail Generator.")
    p.add_argument("torneo", help="URL o identificador del torneo o evento")
    p.add_argument("--evento", help="slug del evento si el torneo tiene varios")
    p.add_argument("-d", "--diminutivo", required=True,
                   help="diminutivo del torneo creado en Thumbnail Generator (p. ej. invicta)")
    p.add_argument("--fecha-evento", help="texto de la esquina inferior derecha; por defecto el nombre del evento")
    p.add_argument("--juego", default="ssbu", help="código de juego de la app (ssbu, ssbm, sf6...)")
    p.add_argument("--arte", default="render", help="arte de personajes (render o mural)")
    p.add_argument("--solo-principal", action="store_true",
                   help="un personaje por jugador: el más usado en el set")
    p.add_argument("--fase", action="append", default=[], help="filtrar por fase (repetible)")
    p.add_argument("--ronda", action="append", default=[], help="filtrar por ronda (repetible)")
    p.add_argument("--participante", help="filtrar por nombre de participante")
    p.add_argument("--salida", help="ruta del .txt; sin ella solo se muestra la vista previa")
    p.add_argument("--resultados", help="ruta de un .csv con todas las peleas y resultados")
    p.add_argument("--sobrescribir", action="store_true", help="permite reemplazar --salida")
    p.add_argument("--permitir-parcial", action="store_true",
                   help="exporta aunque falle alguna página, marcándolo como parcial")
    return p.parse_args(argv)


def ejecutar(argv=None, cliente: Cliente | None = None, err=sys.stderr, out=sys.stdout) -> int:
    a = _argumentos(argv)
    def aviso(m): print(m, file=err)
    try:
        ref = interpretar_entrada(a.torneo)
        if a.evento:
            ref = Referencia(ref.torneo, a.evento)
        if cliente is None:
            token = os.environ.get(VARIABLE_TOKEN)
            if not token:
                aviso(f"Falta la credencial: define la variable de entorno {VARIABLE_TOKEN}.")
                return 2
            cliente = Cliente(transporte_http(token))
        aviso("Estado: consultando…")
        if ref.evento is None:
            _, eventos = cliente.eventos(ref)
            if not eventos:
                aviso("El torneo no tiene eventos.")
                return 1
            if len(eventos) > 1:
                aviso("El torneo tiene varios eventos. Elige uno con --evento:")
                for ev in eventos:
                    aviso(f"  {ev['slug'].rsplit('/', 1)[-1]}  ({ev['name']})")
                return 2
            slug = eventos[0]["slug"]
        else:
            slug = ref.slug_evento
        res = cliente.sets_evento(slug)
    except ErrorExportador as e:
        aviso(f"Estado: fallido. {e}")
        return 1

    if not res.completo:
        aviso(f"Estado: incompleto. {res.error}")
        if not a.permitir_parcial:
            aviso("No se exporta. Usa --permitir-parcial para exportar lo recuperado.")
            return 1
        aviso("AVISO: exportación PARCIAL aceptada explícitamente.")

    informe = procesar(res.sets, a.juego, a.solo_principal)
    seleccion = filtrar(informe.exportados, a.fase, a.ronda, a.participante)
    cabecera = Cabecera(a.diminutivo, a.fecha_evento or res.evento, a.juego, a.arte)
    contenido = serializar(cabecera, seleccion)

    aviso(f"Sets recuperados: {informe.recuperados}"
          + (f" (start.gg declara {res.total_declarado})" if res.total_declarado is not None else ""))
    aviso(f"Duplicados eliminados: {informe.duplicados}")
    aviso(f"Exportables: {len(informe.exportados)}; tras filtros: {len(seleccion)}")
    motivos: dict[str, int] = {}
    for x in informe.excluidos:
        motivos[x.motivo] = motivos.get(x.motivo, 0) + 1
    for m, n in sorted(motivos.items()):
        aviso(f"Omitidos ({m}): {n}")
    for adv in informe.advertencias:
        aviso(f"Advertencia: {adv}")

    out.write(contenido)  # vista previa: mismo texto que el archivo (RF-09)
    if a.salida:
        try:
            guardar(a.salida, contenido, sobrescribir=a.sobrescribir)
        except FileExistsError:
            aviso(f"Estado: fallido. {a.salida} ya existe; usa --sobrescribir.")
            return 1
        aviso(f"Guardado en {a.salida}")
    if a.resultados:
        todos = filtrar(informe.todos, a.fase, a.ronda, a.participante)
        try:
            guardar_csv(a.resultados, todos, sobrescribir=a.sobrescribir)
        except FileExistsError:
            aviso(f"Estado: fallido. {a.resultados} ya existe; usa --sobrescribir.")
            return 1
        aviso(f"Resultados guardados en {a.resultados} ({len(todos)} peleas)")
    aviso("Estado: listo." if res.completo else "Estado: listo (PARCIAL).")
    return 0


def main() -> None:
    sys.exit(ejecutar())
