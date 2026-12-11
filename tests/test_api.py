import io

import pytest

from exportador_startgg.api import (Cliente, ErrorAPI, ErrorAutenticacion, ErrorEntrada,
                                    ErrorNoEncontrado, interpretar_entrada)
from exportador_startgg.cli import ejecutar

TOKEN = "secreto-123"


def test_interpretar_entrada():
    r = interpretar_entrada("https://www.start.gg/tournament/genesis-x/event/melee-singles/overview")
    assert (r.torneo, r.evento) == ("genesis-x", "melee-singles")
    assert r.slug_evento == "tournament/genesis-x/event/melee-singles"
    assert interpretar_entrada("tournament/copa-1/details").evento is None
    assert interpretar_entrada("copa-1").torneo == "copa-1"
    for malo in ["", "https://example.com/tournament/x", "x/foo/bar", "Copa!!"]:
        with pytest.raises(ErrorEntrada):
            interpretar_entrada(malo)


def set_(sid):
    return {"id": sid, "state": 3, "fullRoundText": "R1", "phaseGroup": {"phase": {"name": "Pools"}},
            "slots": [{"entrant": {"id": 1, "name": "X | Ana", "participants": [{"id": 1, "gamerTag": "Ana"}]},
                       "standing": {"stats": {"score": {"value": 2.0}}}},
                      {"entrant": {"id": 2, "name": "Beto", "participants": [{"id": 2, "gamerTag": "Beto"}]},
                       "standing": {"stats": {"score": {"value": 1.0}}}}],
            "games": []}


class Falso:
    """Transporte simulado: responde según la consulta y la página."""

    def __init__(self, paginas=3, por_pagina=2, fallar_en=None, eventos=None, estado_auth=None):
        self.paginas, self.por_pagina = paginas, por_pagina
        self.fallar_en, self.estado_auth = fallar_en, estado_auth
        self.eventos = eventos if eventos is not None else [
            {"id": 1, "name": "Singles", "slug": "tournament/copa/event/singles"}]
        self.llamadas = []

    def __call__(self, cuerpo):
        self.llamadas.append(cuerpo)
        if self.estado_auth:
            return self.estado_auth, {"success": False, "message": "Invalid authentication token"}
        v = cuerpo["variables"]
        if "tournament(" in cuerpo["query"]:
            return 200, {"data": {"tournament": {"id": 1, "name": "Copa", "slug": v["slug"],
                                                 "events": self.eventos}}}
        p = v["page"]
        if p == self.fallar_en:
            return 503, {}
        # La página 2 repite un set de la 1 (los sets pueden moverse entre páginas).
        ids = [(p - 1) * self.por_pagina + i for i in range(self.por_pagina)]
        if p == 2:
            ids[0] = 0
        return 200, {"data": {"event": {"id": 9, "name": "Singles", "slug": v["slug"],
                                        "tournament": {"name": "Copa"},
                                        "sets": {"pageInfo": {"total": self.paginas * self.por_pagina,
                                                              "totalPages": self.paginas},
                                                 "nodes": [set_(i) for i in ids]}}}}


def cliente(t):
    return Cliente(t, espera=lambda s: None)


def test_paginacion_recorre_todo_y_sin_duplicados():
    t = Falso(paginas=3)
    res = cliente(t).sets_evento("tournament/copa/event/singles")
    assert [c["variables"]["page"] for c in t.llamadas] == [1, 2, 3]
    assert len(res.sets) == 6 and res.completo
    out, err = io.StringIO(), io.StringIO()
    assert ejecutar(["copa", "--evento", "singles", "-d", "copa"], cliente(Falso(paginas=3)), err, out) == 0
    assert len(out.getvalue().splitlines()) == 1 + 5  # 6 recuperados, 1 duplicado
    assert "Duplicados eliminados: 1" in err.getvalue()


def test_fallo_intermedio_bloquea_exportacion(tmp_path):
    salida = tmp_path / "x.txt"
    err = io.StringIO()
    codigo = ejecutar(["copa/event/singles", "-d", "copa", "--salida", str(salida)],
                      cliente(Falso(fallar_en=2)), err, io.StringIO())
    assert codigo == 1 and not salida.exists()
    assert "incompleto" in err.getvalue()
    err = io.StringIO()
    codigo = ejecutar(["copa/event/singles", "-d", "copa", "--salida", str(salida), "--permitir-parcial"],
                      cliente(Falso(fallar_en=2)), err, io.StringIO())
    assert codigo == 0 and salida.exists() and "PARCIAL" in err.getvalue()


def test_reintentos_limitados_en_fallo_transitorio():
    t = Falso(fallar_en=1)
    with pytest.raises(ErrorAPI):
        Cliente(t, reintentos=2, espera=lambda s: None).sets_evento("e")
    assert len(t.llamadas) == 3


def test_credencial_invalida_no_reintenta_ni_revela():
    t = Falso(estado_auth=200)
    with pytest.raises(ErrorAutenticacion) as e:
        cliente(t).eventos(interpretar_entrada("copa"))
    assert len(t.llamadas) == 1 and TOKEN not in str(e.value)


def test_cli_sin_token(monkeypatch):
    monkeypatch.delenv("STARTGG_TOKEN", raising=False)
    err = io.StringIO()
    assert ejecutar(["copa", "-d", "copa"], None, err, io.StringIO()) == 2
    assert "STARTGG_TOKEN" in err.getvalue()


def test_varios_eventos_exige_elegir():
    t = Falso(eventos=[{"id": 1, "name": "Singles", "slug": "tournament/copa/event/singles"},
                       {"id": 2, "name": "Doubles", "slug": "tournament/copa/event/doubles"}])
    err = io.StringIO()
    assert ejecutar(["copa", "-d", "copa"], cliente(t), err, io.StringIO()) == 2
    assert "singles" in err.getvalue() and "doubles" in err.getvalue()


def test_torneo_inexistente():
    class Vacio(Falso):
        def __call__(self, c):
            return 200, {"data": {"tournament": None}}
    with pytest.raises(ErrorNoEncontrado):
        cliente(Vacio()).eventos(interpretar_entrada("nada"))


def test_espera_respeta_limite_de_solicitudes():
    esperas, reloj = [], iter([0.0, 0.0, 0.1, 0.1, 0.2, 0.2, 0.3, 0.3])
    c = Cliente(Falso(paginas=2), espera=esperas.append, reloj=lambda: next(reloj))
    c.sets_evento("e")
    assert esperas and all(e > 0 for e in esperas)


def test_filtros_y_vista_previa_igual_al_archivo(tmp_path):
    salida = tmp_path / "s.txt"
    out = io.StringIO()
    ejecutar(["copa/event/singles", "-d", "invicta", "--participante", "ana", "--fase", "pools",
              "--salida", str(salida)], cliente(Falso(paginas=1)), io.StringIO(), out)
    assert salida.read_text(encoding="utf-8") == out.getvalue()
    assert out.getvalue().splitlines() == ["invicta;ssbu;Singles;render"] + [
        "Ana;Beto;random;random;1;1;R1"] * 2
