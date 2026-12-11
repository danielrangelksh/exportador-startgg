from exportador_startgg.api import interpretar_entrada
from exportador_startgg.normalizador import procesar
from exportador_startgg.resultados import a_csv, guardar_csv


def slot(eid, nombre, score):
    return {"entrant": {"id": eid, "name": "SP | " + nombre, "participants": [{"gamerTag": nombre}]},
            "standing": {"stats": {"score": {"value": score}}}}


def s(sid, a, b, winner, ronda="Winners Final", games=None):
    return {"id": sid, "state": 3, "fullRoundText": ronda, "winnerId": winner,
            "phaseGroup": {"phase": {"name": "Bracket"}},
            "slots": [slot(10, "Peña", a), slot(20, "Beto", b)], "games": games}


def test_csv_con_resultados_personajes_y_dq(tmp_path):
    juegos = [{"selections": [{"entrant": {"id": 10}, "character": {"name": "Pokémon Trainer"}},
                              {"entrant": {"id": 20}, "character": {"name": "Fox"}}]}] * 3
    inf = procesar([s(1, 3, 1, 10, games=juegos), s(2, -1, 0, 20, ronda="Losers Final")])
    assert [e.dq for e in inf.todos] == [False, True]
    lineas = a_csv(inf.todos).splitlines()
    assert lineas[0].startswith("Fase;Ronda;Jugador 1;Jugador 2;Marcador 1")
    assert lineas[1] == "Bracket;Winners Final;Peña;Beto;3;1;Peña;Pokémon Trainer;Fox;3;Jugado"
    assert lineas[2] == "Bracket;Losers Final;Peña;Beto;DQ;;Beto;;;;Descalificación"
    ruta = tmp_path / "r.csv"
    guardar_csv(ruta, inf.todos)
    assert ruta.read_bytes().startswith(b"\xef\xbb\xbf")


def test_url_de_bracket():
    r = interpretar_entrada("https://www.start.gg/tournament/gamer-guild-torneo-ssbu-1/event/"
                            "singles-ssbu/brackets/1913380/2846431")
    assert (r.torneo, r.evento) == ("gamer-guild-torneo-ssbu-1", "singles-ssbu")
