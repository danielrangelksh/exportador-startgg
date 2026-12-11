"""Datos de prueba ficticios con la forma provisional del esquema de start.gg."""
from exportador_startgg.normalizador import procesar
from exportador_startgg.serializador import Cabecera, serializar

CAB = Cabecera("t", "e")


def slot(eid, nombre, score, participantes=1):
    return {"entrant": {"id": eid, "name": "SPN | " + nombre,
                        "participants": [{"gamerTag": nombre}] * participantes},
            "standing": {"stats": {"score": {"value": score}}}}


def juego(*sel):
    return {"selections": [{"entrant": {"id": e}, "character": {"name": c}} for e, c in sel]}


def set_(sid=1, state=3, slots=None, games=None, ronda="Winners Final"):
    return {"id": sid, "state": state, "fullRoundText": ronda,
            "slots": slots if slots is not None else [slot(10, "Ana", 3), slot(20, "Beto", 1)],
            "games": games}


def test_personajes_por_id_no_por_orden():
    # El orden de las selecciones viene invertido respecto a los slots.
    s = set_(games=[juego((20, "Marth"), (10, "Fox")), juego((20, "Sheik"), (10, "Fox"))])
    e = procesar([s]).exportados[0]
    assert e.personajes1 == ("fox",)
    assert e.personajes2 == ("marth", "sheik")
    assert (e.valor1, e.valor2) == (3, 1)


def test_orden_de_slots_se_conserva_aunque_gane_el_segundo():
    s = set_(slots=[slot(10, "Ana", 0), slot(20, "Beto", 3)])
    e = procesar([s]).exportados[0]
    assert (e.nombre1, e.valor1, e.nombre2, e.valor2) == ("Ana", 0, "Beto", 3)


def test_sin_personajes_desconocido_con_aviso():
    inf = procesar([set_(games=None)])
    assert serializar(CAB, inf.exportados).splitlines()[1] == (
        "Ana;Beto;random;random;1;1;Winners Final")
    assert any("sin personajes" in a for a in inf.advertencias)


def test_personajes_parciales_avisa():
    inf = procesar([set_(games=[juego((10, "Fox"), (20, "Marth")), {"selections": []}])])
    assert inf.exportados[0].personajes1 == ("fox",)
    assert any("solo en algunos juegos" in a for a in inf.advertencias)


def test_seleccion_sin_participante_verificable_no_se_adivina():
    inf = procesar([set_(games=[{"selections": [{"entrant": None, "character": {"name": "Fox"}}]}])])
    e = inf.exportados[0]
    assert e.personajes1 == () and e.personajes2 == ()
    assert any("verificable" in a for a in inf.advertencias)


def test_exclusiones():
    inf = procesar([
        set_(sid=1, state=1),
        set_(sid=2, slots=[slot(10, "Ana", None), {"entrant": None}]),
        set_(sid=3, slots=[slot(10, "Ana", -1), slot(20, "Beto", 0)]),
        set_(sid=4, slots=[slot(10, "A", 2, 2), slot(20, "B", 0, 2)]),
    ])
    assert inf.exportados == []
    assert [x.motivo for x in inf.excluidos] == [
        "no completado", "bye o sin dos participantes", "descalificación",
        "modalidad por equipos fuera de alcance"]


def test_marcador_ausente_y_ronda_ausente():
    inf = procesar([set_(slots=[slot(10, "Ana", None), slot(20, "Beto", 2)], ronda=None)])
    e = inf.exportados[0]
    assert e.valor1 is None and e.ronda is None
    assert serializar(CAB, [e]).splitlines()[1] == "Ana;Beto;random;random;1;1;"


def test_duplicados_por_id_y_orden_estable():
    inf = procesar([set_(sid=5), set_(sid=2), set_(sid=5), set_(sid=9)])
    assert [e.set_id for e in inf.exportados] == ["5", "2", "9"]
    assert inf.recuperados == 4 and inf.duplicados == 1


def test_final_y_reinicio_no_se_confunden():
    inf = procesar([set_(sid=1, ronda="Grand Final"), set_(sid=2, ronda="Grand Final Reset")])
    assert [e.ronda for e in inf.exportados] == ["Grand Final", "Grand Final Reset"]


def test_nombre_sin_sponsor_y_personaje_url():
    s = set_(games=[juego((10, "Pokémon Trainer"), (20, "Mr. Game & Watch"))])
    e = procesar([s]).exportados[0]
    assert (e.nombre1, e.nombre2) == ("Ana", "Beto")
    assert (e.personajes1, e.personajes2) == (("pokemon_trainer",), ("mr_game_and_watch",))


def test_personaje_no_reconocido_random_con_aviso():
    inf = procesar([set_(games=[juego((10, "Inventado"), (20, "Fox"))])])
    assert inf.exportados[0].personajes1 == ("random",)
    assert any("no reconocido" in a for a in inf.advertencias)


def test_solo_principal_el_mas_usado():
    s = set_(games=[juego((10, "Fox"), (20, "Marth")), juego((10, "Falco"), (20, "Sheik")),
                    juego((10, "Falco"), (20, "Marth"))])
    e = procesar([s], solo_principal=True).exportados[0]
    assert (e.personajes1, e.personajes2) == (("falco",), ("marth",))
