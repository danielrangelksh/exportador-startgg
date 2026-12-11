"""Conversión del nombre de personaje de start.gg al "nombre de URL" que usa
Thumbnail Generator (p. ej. "Pokemon Trainer" -> "pokemon_trainer").

Las listas válidas salen de settings/thumbnails/images/*.json de la app v4.6.2.
Verificado (dic 2026) contra los 87 personajes de Ultimate y 28 de Melee en start.gg.
"""
from __future__ import annotations

import re
import unicodedata

ALEATORIO = "random"

VALIDOS = {
    "ssbu": frozenset("""
banjo_and_kazooie bayonetta bowser bowser_jr byleth captain_falcon chrom cloud corrin
daisy dark_pit dark_samus diddy_kong donkey_kong dq_hero dr_mario duck_hunt falco fox
ganondorf greninja ice_climbers ike incineroar inkling isabelle jigglypuff joker kazuya
ken king_dedede king_k_rool kirby link little_mac lucario lucas lucina luigi mario marth
mega_man meta_knight mewtwo mii_brawler mii_gunner mii_swordfighter minmin
mr_game_and_watch ness olimar pac_man palutena peach pichu pikachu piranha_plant pit
pokemon_trainer pyra random richter ridley rob robin rosalina_and_luma roy ryu samus
sephiroth sheik shulk simon snake sonic sora steve terry toon_link villager wario
wii_fit_trainer wolf yoshi young_link zelda zero_suit_samus
""".split()),
    "ssbm": frozenset("""
bowser captain_falcon donkey_kong dr_mario falco fox ganondorf ice_climbers jigglypuff
kirby link luigi mario marth mewtwo mr_game_and_watch ness peach pichu pikachu random
roy samus sheik yoshi young_link zelda
""".split()),
}

# Nombres de start.gg que no coinciden tras normalizar.
ALIAS = {
    "banjo_kazooie": "banjo_and_kazooie",
    "hero": "dq_hero",
    "min_min": "minmin",
    "pyra_and_mythra": "pyra",
    "pyra_mythra": "pyra",
    "mythra": "pyra",
    "rosalina": "rosalina_and_luma",
    "random_character": "random",
    "game_and_watch": "mr_game_and_watch",
    "simon_belmont": "simon",
    # Melee en start.gg tiene "Sheik / Zelda" como un solo personaje.
    "sheik_zelda": "sheik",
}


def a_nombre_url(nombre: str) -> str:
    t = unicodedata.normalize("NFKD", nombre).encode("ascii", "ignore").decode()
    t = t.lower().replace("&", " and ")
    t = re.sub(r"[.'’]", "", t)
    t = re.sub(r"[^a-z0-9]+", "_", t).strip("_")
    return ALIAS.get(t, t)


def convertir(nombre: str, juego: str, avisos: list[str]) -> str:
    """Devuelve el nombre de URL; si no es reconocido para el juego, 'random' y aviso."""
    url = a_nombre_url(nombre)
    validos = VALIDOS.get(juego.lower())
    if validos is not None and url not in validos:
        avisos.append(f"Personaje '{nombre}' no reconocido para {juego}; se usa random.")
        return ALEATORIO
    return url
