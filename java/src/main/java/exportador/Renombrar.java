package exportador;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Renombra las imágenes que generó Thumbnail Generator con el título de YouTube de su set.
 * La app guarda cada imagen en generated_thumbnails/ con el nombre
 * "J1-pj1alt1--J2-pj2alt2--Ronda-Fecha.png" (primer personaje de cada jugador, '|' y '/'
 * del jugador cambiados por '_', '/' y ':' de la fecha cambiados por '_').
 * El lote y el archivo de títulos tienen los sets en el mismo orden.
 */
public final class Renombrar {
    private Renombrar() { }

    public static final class Resultado {
        public final List<String> renombrados = new ArrayList<>();
        public final List<String> noEncontrados = new ArrayList<>();
        public int yaRenombradas;
    }

    private static String primero(String lista) {
        String[] p = lista.split(",");
        return p.length == 0 ? "" : p[0];
    }

    private static String jugador(String n) {
        return n.replace("|", "_").replace("/", "_");
    }

    /** Nombre que Thumbnail Generator le da a la imagen de una línea del lote. */
    public static String nombreDeLaApp(String linea, String fecha) {
        String[] c = linea.split(";", -1);
        if (c.length < 7) return null;
        return jugador(c[0]) + "-" + primero(c[2]) + primero(c[4]) + "--"
            + jugador(c[1]) + "-" + primero(c[3]) + primero(c[5]) + "--"
            + c[6] + "-" + fecha.replace("/", "_").replace(":", "_") + ".png";
    }

    /** Título convertido en nombre de archivo válido en Windows. */
    public static String nombreArchivo(String titulo) {
        String t = titulo.replace(": ", " - ").replace(":", " -")
            .replace(" | ", " - ").replace("|", "-")
            .replace(" / ", ", ").replace("/", ",")
            .replaceAll("[\\\\*?\"<>]", "")
            .replaceAll("\\p{Cntrl}", "")
            .replaceAll("\\s+", " ").trim()
            .replaceAll("[. ]+$", "");
        if (t.length() > 200) t = t.substring(0, 200).trim();
        return t + ".png";
    }

    static List<String> lineas(Path p) throws IOException {
        String s = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
        if (s.startsWith("﻿")) s = s.substring(1);
        List<String> r = new ArrayList<>();
        for (String l : s.split("\r?\n")) if (!l.trim().isEmpty()) r.add(l);
        return r;
    }

    /**
     * Patrón del nombre que da la app. Para algunos personajes (Bowser Jr., Kazuya, Joker,
     * Cloud, Corrin…) la app agrega al nombre el número de render antes del alt, así que
     * después del personaje se acepta cualquier número.
     */
    public static java.util.regex.Pattern patron(String linea, String fecha) {
        String[] c = linea.split(";", -1);
        if (c.length < 7) return null;
        return java.util.regex.Pattern.compile(
            java.util.regex.Pattern.quote(jugador(c[0]) + "-" + primero(c[2])) + "\\d*--"
            + java.util.regex.Pattern.quote(jugador(c[1]) + "-" + primero(c[3])) + "\\d*--"
            + java.util.regex.Pattern.quote(c[6] + "-" + fecha.replace("/", "_").replace(":", "_") + ".png"));
    }

    static List<Path> imagenes(Path carpeta) throws IOException {
        try (java.util.stream.Stream<Path> st = Files.walk(carpeta, 3)) {
            List<Path> r = new ArrayList<>();
            st.filter(x -> Files.isRegularFile(x) && x.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png"))
                .forEach(r::add);
            return r;
        }
    }

    /**
     * Renombra en la carpeta las imágenes del lote. Lanza IOException si el lote y
     * los títulos no tienen la misma cantidad de sets.
     */
    public static Resultado renombrar(Path lote, Path titulos, Path carpeta) throws IOException {
        List<String> l = lineas(lote), t = lineas(titulos);
        if (l.isEmpty()) throw new IOException("El lote está vacío.");
        String[] cab = l.get(0).split(";", -1);
        String fecha = cab.length > 2 ? cab[2] : "";
        List<String> sets = l.subList(1, l.size());
        if (sets.size() != t.size()) {
            throw new IOException("El lote tiene " + sets.size() + " sets y el archivo de títulos " + t.size()
                + ". Vuelve a guardar el lote desde el exportador.");
        }
        Resultado r = new Resultado();
        List<Path> pngs = imagenes(carpeta);
        java.util.Set<String> nombres = new java.util.HashSet<>();
        for (Path x : pngs) nombres.add(x.getFileName().toString());
        for (int k = 0; k < sets.size(); k++) {
            String nuevo = nombreArchivo(t.get(k));
            java.util.regex.Pattern pat = patron(sets.get(k), fecha);
            Path origen = null;
            if (pat != null) {
                for (Path x : pngs) {
                    if (pat.matcher(x.getFileName().toString()).matches()) { origen = x; break; }
                }
            }
            if (origen == null) {
                if (nombres.contains(nuevo)) r.yaRenombradas++;
                else r.noEncontrados.add(t.get(k));
                continue;
            }
            pngs.remove(origen);
            Path dir = origen.getParent();
            Path destino = dir.resolve(nuevo);
            for (int n = 2; Files.exists(destino); n++) {
                destino = dir.resolve(nuevo.substring(0, nuevo.length() - 4) + " (" + n + ").png");
            }
            Files.move(origen, destino);
            nombres.add(destino.getFileName().toString());
            r.renombrados.add(destino.getFileName().toString());
        }
        return r;
    }
}
