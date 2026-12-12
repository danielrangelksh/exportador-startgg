package exportador;

import exportador.Modelo.Enfrentamiento;
import exportador.Modelo.Exclusion;
import exportador.Modelo.Informe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Reglas sobre los sets de start.gg: solo completados 1 contra 1, sin byes,
 * DQ informados aparte, personajes asociados por ID del participante y
 * duplicados eliminados por ID del set.
 */
public final class Normalizador {
    /** Valor de Set.state para "completado" (orden de ActivityState). */
    public static final long COMPLETADO = 3;

    private Normalizador() { }

    private static String nombre(Map<String, Object> entrant) {
        List<Object> ps = Json.arr(entrant.get("participants"));
        if (ps.size() == 1) {
            String tag = Json.str(Json.obj(ps.get(0)).get("gamerTag"));
            if (tag != null && !tag.isEmpty()) return tag; // sin sponsor
        }
        return Json.str(entrant.get("name"));
    }

    private static Integer marcador(Map<String, Object> slot) {
        Object v = Json.ruta(slot, "standing.stats.score.value");
        if (!(v instanceof Number)) return null;
        return (int) Math.round(((Number) v).doubleValue());
    }

    public static Object normalizar(Map<String, Object> set, List<String> avisos, String juego, boolean soloPrincipal) {
        String setId = Json.id(set.get("id"));
        Object estado = set.get("state");
        if (!(estado instanceof Number) || ((Number) estado).longValue() != COMPLETADO) {
            return new Exclusion(setId, "no completado");
        }
        List<Object> slots = Json.arr(set.get("slots"));
        if (slots.size() != 2) return new Exclusion(setId, "bye o sin dos participantes");
        Map<String, Object> s1 = Json.obj(slots.get(0)), s2 = Json.obj(slots.get(1));
        if (!(s1.get("entrant") instanceof Map) || !(s2.get("entrant") instanceof Map)) {
            return new Exclusion(setId, "bye o sin dos participantes");
        }
        Map<String, Object> e1 = Json.obj(s1.get("entrant")), e2 = Json.obj(s2.get("entrant"));
        if (Json.arr(e1.get("participants")).size() > 1 || Json.arr(e2.get("participants")).size() > 1) {
            return new Exclusion(setId, "modalidad por equipos fuera de alcance");
        }
        String id1 = Json.id(e1.get("id")), id2 = Json.id(e2.get("id"));
        Enfrentamiento e = new Enfrentamiento();
        e.setId = setId;
        e.nombre1 = nombre(e1);
        e.nombre2 = nombre(e2);
        if (e.nombre1 == null || e.nombre2 == null) return new Exclusion(setId, "nombre de participante ausente");
        e.marcador1 = marcador(s1);
        e.marcador2 = marcador(s2);
        e.dq = (e.marcador1 != null && e.marcador1 < 0) || (e.marcador2 != null && e.marcador2 < 0);
        String ganador = Json.id(set.get("winnerId"));
        e.ganador = Objects.equals(ganador, id1) ? Integer.valueOf(1) : Objects.equals(ganador, id2) ? Integer.valueOf(2) : null;
        e.ronda = Json.str(set.get("fullRoundText"));
        if (e.ronda != null && e.ronda.isEmpty()) e.ronda = null;
        e.fase = Json.str(Json.ruta(set, "phaseGroup.phase.name"));
        if (e.dq) return e;

        List<Object> juegos = Json.arr(set.get("games"));
        e.juegos = juegos.isEmpty() ? null : juegos.size();
        Map<String, List<String>> urls = new LinkedHashMap<>(), originales = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> conteo = new LinkedHashMap<>(), conteoNombres = new LinkedHashMap<>();
        for (String id : new String[]{id1, id2}) {
            urls.put(id, new ArrayList<>()); originales.put(id, new ArrayList<>()); conteo.put(id, new LinkedHashMap<>());
            conteoNombres.put(id, new LinkedHashMap<>());
        }
        int sinDatos = 0;
        for (Object j : juegos) {
            List<Object> sels = Json.arr(Json.obj(j).get("selections"));
            if (sels.isEmpty()) { sinDatos++; continue; }
            for (Object so : sels) {
                Map<String, Object> sel = Json.obj(so);
                String eid = Json.id(Json.ruta(sel, "entrant.id"));
                String nom = Json.str(Json.ruta(sel, "character.name"));
                if (eid == null || !urls.containsKey(eid)) {
                    avisos.add("Set " + setId + ": selección de personaje sin participante verificable; se ignora.");
                    continue;
                }
                if (nom == null || nom.isEmpty()) continue;
                if (!originales.get(eid).contains(nom)) originales.get(eid).add(nom);
                conteoNombres.get(eid).merge(nom, 1, Integer::sum);
                String url = Personajes.convertir(nom, juego, avisos);
                conteo.get(eid).merge(url, 1, Integer::sum);
                if (!urls.get(eid).contains(url)) urls.get(eid).add(url);
            }
        }
        if (!juegos.isEmpty() && sinDatos > 0 && sinDatos < juegos.size()) {
            avisos.add("Set " + setId + ": personajes registrados solo en algunos juegos.");
        }
        if (soloPrincipal) {
            for (String id : urls.keySet()) {
                List<String> l = urls.get(id);
                if (l.isEmpty()) continue;
                String mejor = l.get(0);
                for (String u : l) if (conteo.get(id).get(u) > conteo.get(id).get(mejor)) mejor = u;
                l.clear(); l.add(mejor);
            }
        }
        e.personajes1 = urls.get(id1);
        e.personajes2 = urls.get(id2);
        e.nombresPersonajes1 = originales.get(id1);
        e.nombresPersonajes2 = originales.get(id2);
        e.principal1 = masUsado(conteoNombres.get(id1));
        e.principal2 = masUsado(conteoNombres.get(id2));
        if (e.personajes1.isEmpty() || e.personajes2.isEmpty()) {
            avisos.add("Set " + setId + ": sin personajes para algún participante; random.");
        }
        if (e.marcador1 == null || e.marcador2 == null) avisos.add("Set " + setId + ": marcador ausente.");
        if (e.ronda == null) avisos.add("Set " + setId + ": ronda ausente; queda vacía.");
        return e;
    }

    /** Clave con más usos; en empate, la primera que apareció. */
    static String masUsado(Map<String, Integer> conteo) {
        String mejor = null;
        for (Map.Entry<String, Integer> x : conteo.entrySet()) {
            if (mejor == null || x.getValue() > conteo.get(mejor)) mejor = x.getKey();
        }
        return mejor;
    }

    /** Normaliza, elimina duplicados por ID y mantiene el orden de llegada. */
    public static Informe procesar(List<Map<String, Object>> sets, String juego, boolean soloPrincipal) {
        Informe inf = new Informe();
        Set<String> vistos = new HashSet<>();
        for (Map<String, Object> set : sets) {
            inf.recuperados++;
            String id = Json.id(set.get("id"));
            if (!vistos.add(id)) { inf.duplicados++; continue; }
            Object r = normalizar(set, inf.advertencias, juego, soloPrincipal);
            if (r instanceof Enfrentamiento) {
                Enfrentamiento e = (Enfrentamiento) r;
                inf.todos.add(e);
                if (e.dq) inf.excluidos.add(new Exclusion(e.setId, "descalificación"));
                else inf.exportados.add(e);
            } else {
                inf.excluidos.add((Exclusion) r);
            }
        }
        return inf;
    }
}
