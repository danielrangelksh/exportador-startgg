package exportador;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ayudas para construir datos de prueba con la forma de start.gg. */
final class Datos {
    private Datos() { }

    static Map<String, Object> m(Object... kv) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) r.put((String) kv[i], kv[i + 1]);
        return r;
    }

    static List<Object> l(Object... xs) { return new ArrayList<>(Arrays.asList(xs)); }

    static Map<String, Object> slot(long id, String tag, Object score) {
        return m("entrant", m("id", id, "name", "SPN | " + tag, "participants", l(m("id", id, "gamerTag", tag))),
                 "standing", m("stats", m("score", m("value", score))));
    }

    static Map<String, Object> juego(Object... pares) {
        List<Object> sels = new ArrayList<>();
        for (int i = 0; i < pares.length; i += 2) sels.add(m("entrant", m("id", pares[i]), "character", m("name", pares[i + 1])));
        return m("selections", sels);
    }

    static Map<String, Object> set(long id, Object slots, Object games, String ronda) {
        return m("id", id, "state", 3L, "fullRoundText", ronda, "winnerId", 10L,
                 "phaseGroup", m("phase", m("name", "Bracket")), "slots", slots, "games", games);
    }

    static Map<String, Object> setSimple(long id) {
        return set(id, l(slot(10, "Ana", 3.0), slot(20, "Beto", 1.0)), l(), "Winners Final");
    }
}
