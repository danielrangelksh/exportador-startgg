import json

from exportador_startgg.logo import crear_estilo, elegir_logo, escala, ruta_relativa_logo


def test_elegir_y_escala():
    imgs = [{"type": "banner", "url": "b"}, {"type": "profile", "url": "https://images.start.gg/x/logo.jpg?ehk=1",
                                               "width": 500, "height": 1000}]
    img = elegir_logo(imgs)
    assert img["type"] == "profile"
    assert escala(img) == 0.5  # 200 de ancho -> 400 de alto -> escala 0.5
    assert escala({"width": 1000, "height": 500}) == 1.0
    assert elegir_logo([{"type": "banner", "url": "b"}]) is None
    assert ruta_relativa_logo("mimbabig-express", img["url"]) == \
        "assets/tournaments/logos/startgg_mimbabig-express.jpg"


def test_crear_estilo_copia_y_respalda(tmp_path):
    ruta = tmp_path / "tournaments.json"
    base = {"id": "GG", "name": "Gamer Guild", "logo": "x.png",
            "thumbnailSettings": [{"game": "SSBU", "background": "fondo.png",
                                   "foreground": {"foregroundImage": "fg.png", "customForeground": True,
                                                  "colors": {"primary": "#333333FF"}}}]}
    ruta.write_text(json.dumps([base]), encoding="utf-8")
    assert crear_estilo(ruta, "GG", "assets/l.png", 0.5, "Copa") == "startgg"
    assert crear_estilo(ruta, "GG", "assets/l2.png", 1.0, "Copa 2") == "startgg"
    datos = json.loads(ruta.read_text(encoding="utf-8"))
    assert [t["id"] for t in datos] == ["GG", "startgg"]
    assert datos[0] == base  # el estilo original no cambia
    ts = datos[1]["thumbnailSettings"][0]
    assert ts["background"] == "fondo.png" and ts["foreground"]["colors"] == {"primary": "#333333FF"}
    assert ts["foreground"]["customForeground"] is False
    assert ts["foreground"]["logo"]["image"] == "assets/l2.png"
    assert json.loads((tmp_path / "tournaments.json.antes-exportador").read_text()) == [base]
