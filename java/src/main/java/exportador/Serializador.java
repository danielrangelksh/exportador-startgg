package exportador;

import exportador.Modelo.Cabecera;
import exportador.Modelo.Enfrentamiento;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Lote de Thumbnail Generator: cabecera "diminutivo;juego;fecha_o_evento;arte" y
 * una línea por set "j1;j2;pj1;pj2;alt1;alt2;ronda". Alts en 1 (start.gg no los
 * informa), "random" si falta el personaje y sin escapes: ';' y saltos de línea
 * se reemplazan por espacio. UTF-8 sin BOM, saltos LF.
 */
public final class Serializador {
    public static final String ALT = "1";

    private Serializador() { }

    public static String limpiar(String t) {
        if (t == null) return "";
        return t.replaceAll("[;\r\n]", " ").replaceAll("\\s+", " ").trim();
    }

    private static String personajes(List<String> l) {
        if (l == null || l.isEmpty()) return Personajes.ALEATORIO;
        StringBuilder b = new StringBuilder();
        for (String p : l) {
            if (b.length() > 0) b.append(',');
            b.append(limpiar(p).replace(",", ""));
        }
        return b.toString();
    }

    public static String linea(Enfrentamiento e) {
        return String.join(";", limpiar(e.nombre1), limpiar(e.nombre2), personajes(e.personajes1),
                personajes(e.personajes2), ALT, ALT, limpiar(e.ronda));
    }

    public static String serializar(Cabecera c, List<Enfrentamiento> sets) {
        StringBuilder b = new StringBuilder();
        b.append(String.join(";", limpiar(c.diminutivo), limpiar(c.juego), limpiar(c.fechaEvento), limpiar(c.arte))).append('\n');
        for (Enfrentamiento e : sets) b.append(linea(e)).append('\n');
        return b.toString();
    }

    public static void guardar(Path ruta, String contenido) throws IOException {
        Files.write(ruta, contenido.getBytes(StandardCharsets.UTF_8));
    }
}
