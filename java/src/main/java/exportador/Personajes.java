package exportador;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Nombre de personaje de start.gg al "nombre de URL" de Thumbnail Generator.
 * Verificado contra los 87 personajes de Ultimate y 28 de Melee en start.gg.
 */
public final class Personajes {
    public static final String ALEATORIO = "random";

    private static final Map<String, Set<String>> VALIDOS = new HashMap<>();
    private static final Map<String, String> ALIAS = new HashMap<>();

    static {
        VALIDOS.put("ssbu", conjunto("banjo_and_kazooie bayonetta bowser bowser_jr byleth captain_falcon chrom cloud corrin "
            + "daisy dark_pit dark_samus diddy_kong donkey_kong dq_hero dr_mario duck_hunt falco fox "
            + "ganondorf greninja ice_climbers ike incineroar inkling isabelle jigglypuff joker kazuya "
            + "ken king_dedede king_k_rool kirby link little_mac lucario lucas lucina luigi mario marth "
            + "mega_man meta_knight mewtwo mii_brawler mii_gunner mii_swordfighter minmin "
            + "mr_game_and_watch ness olimar pac_man palutena peach pichu pikachu piranha_plant pit "
            + "pokemon_trainer pyra random richter ridley rob robin rosalina_and_luma roy ryu samus "
            + "sephiroth sheik shulk simon snake sonic sora steve terry toon_link villager wario "
            + "wii_fit_trainer wolf yoshi young_link zelda zero_suit_samus"));
        VALIDOS.put("ssbm", conjunto("bowser captain_falcon donkey_kong dr_mario falco fox ganondorf ice_climbers jigglypuff "
            + "kirby link luigi mario marth mewtwo mr_game_and_watch ness peach pichu pikachu random "
            + "roy samus sheik yoshi young_link zelda"));
        String[][] alias = {
            {"banjo_kazooie", "banjo_and_kazooie"}, {"hero", "dq_hero"}, {"min_min", "minmin"},
            {"pyra_and_mythra", "pyra"}, {"pyra_mythra", "pyra"}, {"mythra", "pyra"},
            {"rosalina", "rosalina_and_luma"}, {"random_character", "random"},
            {"game_and_watch", "mr_game_and_watch"}, {"simon_belmont", "simon"},
            {"sheik_zelda", "sheik"},
        };
        for (String[] a : alias) ALIAS.put(a[0], a[1]);
    }

    private Personajes() { }

    private static Set<String> conjunto(String s) {
        return new HashSet<>(Arrays.asList(s.trim().split(" +")));
    }

    public static String aNombreUrl(String nombre) {
        String t = Normalizer.normalize(nombre, Normalizer.Form.NFKD).replaceAll("[^\\p{ASCII}]", "");
        t = t.toLowerCase(Locale.ROOT).replace("&", " and ");
        t = t.replaceAll("[.'’]", "");
        t = t.replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return ALIAS.getOrDefault(t, t);
    }

    /** Nombre de URL; si no se reconoce para el juego, "random" y un aviso. */
    public static String convertir(String nombre, String juego, List<String> avisos) {
        String url = aNombreUrl(nombre);
        Set<String> validos = VALIDOS.get(juego == null ? "" : juego.toLowerCase(Locale.ROOT));
        if (validos != null && !validos.contains(url)) {
            avisos.add("Personaje '" + nombre + "' no reconocido para " + juego + "; se usa random.");
            return ALEATORIO;
        }
        return url;
    }
}
