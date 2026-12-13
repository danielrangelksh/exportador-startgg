package exportador;

import exportador.Modelo.Enfrentamiento;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Títulos de YouTube, uno por set y en el mismo orden que el lote:
 * "Torneo: Jugador1 (Personaje) Vs Jugador2 (Personaje) | Ronda".
 * Entre paréntesis van todos los personajes que usó cada jugador en el set, en el orden
 * en que aparecieron y separados por " / "; si no hay datos se omite el paréntesis.
 * La ronda va con su nombre completo (start.gg ya la da así; las siglas se expanden).
 */
public final class Titulos {
    /** Límite de caracteres de un título de YouTube. */
    public static final int LIMITE_YOUTUBE = 100;

    private static final Map<String, String> SIGLAS = new HashMap<>();

    /** Abreviaciones de personajes de nombre largo, para no pasar el límite de YouTube. */
    private static final Map<String, String> CORTOS = new HashMap<>();

    static {
        String[][] s = {
            {"GF", "Grand Final"}, {"GFR", "Grand Final Reset"}, {"GF2", "Grand Final Reset"},
            {"WF", "Winners Final"}, {"WSF", "Winners Semi-Final"}, {"WQF", "Winners Quarter-Final"},
            {"LF", "Losers Final"}, {"LSF", "Losers Semi-Final"}, {"LQF", "Losers Quarter-Final"},
        };
        for (String[] x : s) SIGLAS.put(x[0], x[1]);
        // Según títulos reales de sets en YouTube (VGBootCamp, S Factor, Collision...) y lo pedido por Daniel.
        String[][] c = {
            {"Donkey Kong", "DK"}, {"Zero Suit Samus", "ZSS"}, {"Captain Falcon", "C.Falcon"},
            {"Pyra & Mythra", "Aegis"}, {"Pyra/Mythra", "Aegis"},
            {"Mr. Game & Watch", "Game & Watch"}, {"King K. Rool", "KKR"}, {"R.O.B.", "ROB"},
            {"Rosalina & Luma", "Rosalina"}, {"Banjo & Kazooie", "Banjo"},
        };
        for (String[] x : c) CORTOS.put(x[0].toLowerCase(Locale.ROOT), x[1]);
    }

    private Titulos() { }

    private static String limpiar(String t) {
        return t == null ? "" : t.replaceAll("\\s+", " ").trim();
    }

    /** Nombre completo de la ronda: expande siglas como "LF" o "WR1". */
    public static String rondaCompleta(String ronda) {
        String r = limpiar(ronda);
        String clave = r.toUpperCase(Locale.ROOT).replace(" ", "");
        if (SIGLAS.containsKey(clave)) return SIGLAS.get(clave);
        if (clave.matches("[WL]R\\d+")) {
            return (clave.charAt(0) == 'W' ? "Winners" : "Losers") + " Round " + clave.substring(2);
        }
        return r;
    }

    /** Nombre corto del personaje si tiene abreviación; si no, el mismo nombre. */
    public static String personajeCorto(String nombre) {
        String n = limpiar(nombre);
        return CORTOS.getOrDefault(n.toLowerCase(Locale.ROOT), n);
    }

    private static String jugador(String nombre, List<String> personajes) {
        StringBuilder p = new StringBuilder();
        if (personajes != null) {
            for (String x : personajes) {
                String c = personajeCorto(x);
                if (c.isEmpty()) continue;
                if (p.length() > 0) p.append(" / ");
                p.append(c);
            }
        }
        String n = limpiar(nombre);
        return p.length() == 0 ? n : n + " (" + p + ")";
    }

    public static String titulo(String torneo, Enfrentamiento e) {
        StringBuilder b = new StringBuilder();
        String t = limpiar(torneo);
        if (!t.isEmpty()) b.append(t).append(": ");
        b.append(jugador(e.nombre1, e.nombresPersonajes1)).append(" Vs ").append(jugador(e.nombre2, e.nombresPersonajes2));
        String r = rondaCompleta(e.ronda);
        if (!r.isEmpty()) b.append(" | ").append(r);
        return b.toString();
    }

    /** Un título por línea, en el mismo orden que los sets del lote. */
    public static String generar(String torneo, List<Enfrentamiento> sets) {
        StringBuilder b = new StringBuilder();
        for (Enfrentamiento e : sets) b.append(titulo(torneo, e)).append("\r\n");
        return b.toString();
    }

    /** Cuántos títulos superan el límite de YouTube. */
    public static int largos(String torneo, List<Enfrentamiento> sets) {
        int n = 0;
        for (Enfrentamiento e : sets) if (titulo(torneo, e).length() > LIMITE_YOUTUBE) n++;
        return n;
    }

    /**
     * Ruta del archivo de títulos junto al lote: "lote X.txt" → "titulos YouTube X.txt".
     * El nombre no empieza con "lote" para no confundirlo con el lote al cargarlo en
     * Thumbnail Generator.
     */
    public static Path rutaJunto(Path lote) {
        String n = lote.getFileName().toString();
        String base = n.toLowerCase(Locale.ROOT).endsWith(".txt") ? n.substring(0, n.length() - 4) : n;
        if (base.toLowerCase(Locale.ROOT).startsWith("lote")) base = base.substring(4).replaceAll("^[ _-]+", "");
        return lote.resolveSibling(base.isEmpty() ? "titulos YouTube.txt" : "titulos YouTube " + base + ".txt");
    }

    public static void guardar(Path ruta, String contenido) throws IOException {
        Files.write(ruta, contenido.getBytes(StandardCharsets.UTF_8));
    }
}
