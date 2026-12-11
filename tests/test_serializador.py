import pytest

from exportador_startgg.modelo import Enfrentamiento
from exportador_startgg.serializador import Cabecera, guardar, serializar

CAB = Cabecera("invicta", "20/02/20XX", "SSBU", "render")


def _e(**kw):
    base = dict(set_id="1", nombre1="UrQte", nombre2="Arjay",
                personajes1=("robin", "sephiroth"), personajes2=("byleth",),
                valor1=3, valor2=1, ronda="Losers")
    base.update(kw)
    return Enfrentamiento(**base)


def test_formato_de_lote_de_la_app():
    txt = serializar(CAB, [_e(), _e(set_id="2", nombre1="Chime", nombre2="Toaster",
                                   personajes1=("rob",), personajes2=("marth",),
                                   ronda="Grand Final")])
    assert txt == (
        "invicta;SSBU;20/02/20XX;render\n"
        "UrQte;Arjay;robin,sephiroth;byleth;1;1;Losers\n"
        "Chime;Toaster;rob;marth;1;1;Grand Final\n"
    )


def test_siete_campos_y_sin_lineas_vacias():
    txt = serializar(CAB, [_e(set_id=str(i)) for i in range(3)])
    lineas = txt.splitlines()
    assert len(lineas) == 4 and "\n\n" not in txt and txt.endswith("\n")
    assert all(len(l.split(";")) == 7 for l in lineas[1:])


def test_faltantes_random_y_ronda_vacia():
    txt = serializar(CAB, [_e(personajes1=(), ronda=None)])
    assert txt.splitlines()[1] == "UrQte;Arjay;random;byleth;1;1;"


def test_punto_y_coma_y_saltos_no_rompen_el_formato():
    txt = serializar(Cabecera("inv;icta", "Copa\nÑuñoa"),
                     [_e(nombre1="Peña;Lo", nombre2="José\r\nX")])
    l0, l1 = txt.splitlines()
    assert l0 == "inv icta;ssbu;Copa Ñuñoa;render"
    assert l1.startswith("Peña Lo;José X;")
    assert len(l1.split(";")) == 7


def test_solo_cabecera_si_no_hay_sets():
    assert serializar(CAB, []) == "invicta;SSBU;20/02/20XX;render\n"


def test_guardar_utf8_sin_bom_lf_y_no_sobrescribe(tmp_path):
    ruta = tmp_path / "salida.txt"
    contenido = serializar(CAB, [_e(nombre1="Teikō")])
    guardar(ruta, contenido)
    datos = ruta.read_bytes()
    assert not datos.startswith(b"\xef\xbb\xbf") and b"\r\n" not in datos
    assert datos.decode("utf-8") == contenido
    with pytest.raises(FileExistsError):
        guardar(ruta, "otro\n")
    guardar(ruta, "otro\n", sobrescribir=True)
    assert ruta.read_text(encoding="utf-8") == "otro\n"


def test_reproducible():
    sets = [_e(set_id=str(i)) for i in range(5)]
    assert serializar(CAB, sets).encode() == serializar(CAB, sets).encode()
