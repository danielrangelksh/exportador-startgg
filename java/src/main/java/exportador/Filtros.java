package exportador;

import exportador.Modelo.Enfrentamiento;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Filtros locales por fase, ronda y jugador (null o vacío = sin filtro). */
public final class Filtros {
    private Filtros() { }

    private static String n(String s) { return s == null ? "" : s.trim().toLowerCase(Locale.ROOT); }

    public static List<Enfrentamiento> filtrar(List<Enfrentamiento> lista, String fase, String ronda, String jugador) {
        List<Enfrentamiento> out = new ArrayList<>();
        for (Enfrentamiento e : lista) {
            if (!n(fase).isEmpty() && !n(e.fase).equals(n(fase))) continue;
            if (!n(ronda).isEmpty() && !n(e.ronda).equals(n(ronda))) continue;
            String j = n(jugador);
            if (!j.isEmpty() && !n(e.nombre1).contains(j) && !n(e.nombre2).contains(j)) continue;
            out.add(e);
        }
        return out;
    }
}
