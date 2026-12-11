from exportador_startgg.personajes import a_nombre_url, convertir


def test_nombres_de_url():
    casos = {
        "Pokemon Trainer": "pokemon_trainer", "Pokémon Trainer": "pokemon_trainer",
        "Mr. Game & Watch": "mr_game_and_watch", "R.O.B.": "rob",
        "King K. Rool": "king_k_rool", "Bowser Jr.": "bowser_jr", "Dr. Mario": "dr_mario",
        "Pac-Man": "pac_man", "Banjo & Kazooie": "banjo_and_kazooie",
        "Rosalina": "rosalina_and_luma", "Hero": "dq_hero", "Min Min": "minmin",
        "Pyra & Mythra": "pyra", "Young Link": "young_link", "Zero Suit Samus": "zero_suit_samus", "Simon Belmont": "simon", "Sheik / Zelda": "sheik",
    }
    for nombre, url in casos.items():
        assert a_nombre_url(nombre) == url, nombre


def test_desconocido_es_random_con_aviso():
    avisos = []
    assert convertir("Personaje Inventado", "ssbu", avisos) == "random"
    assert avisos
    avisos = []
    assert convertir("Fox", "SSBM", avisos) == "fox" and not avisos


def test_juego_sin_lista_no_valida():
    avisos = []
    assert convertir("Chun-Li", "sf6", avisos) == "chun_li" and not avisos
