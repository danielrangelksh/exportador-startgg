package exportador;

import exportador.Modelo.Enfrentamiento;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Resultados completos en CSV para Excel en español: ';' y UTF-8 con BOM. */
public final class Resultados {
    public static final String[] COLUMNAS = {"Fase", "Ronda", "Jugador 1", "Jugador 2", "Marcador 1",
        "Marcador 2", "Ganador", "Personajes J1", "Personajes J2", "Juegos", "Estado"};

    private Resultados() { }

    private static String celda(String v) {
        if (v == null) return "";
        if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static String marcador(Enfrentamiento e, Integer v) {
        if (e.dq) return v != null && v < 0 ? "DQ" : "";
        return v == null ? "" : String.valueOf(v);
    }

    public static String aCsv(List<Enfrentamiento> lista) {
        StringBuilder b = new StringBuilder(String.join(";", COLUMNAS)).append("\r\n");
        for (Enfrentamiento e : lista) {
            String ganador = e.ganador == null ? "" : e.ganador == 1 ? e.nombre1 : e.nombre2;
            String[] fila = {e.fase, e.ronda, e.nombre1, e.nombre2, marcador(e, e.marcador1), marcador(e, e.marcador2),
                ganador, String.join(", ", e.nombresPersonajes1), String.join(", ", e.nombresPersonajes2),
                e.juegos == null ? "" : String.valueOf(e.juegos), e.dq ? "Descalificación" : "Jugado"};
            for (int k = 0; k < fila.length; k++) {
                if (k > 0) b.append(';');
                b.append(celda(fila[k]));
            }
            b.append("\r\n");
        }
        return b.toString();
    }

    public static void guardar(Path ruta, List<Enfrentamiento> lista) throws IOException {
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] datos = aCsv(lista).getBytes(StandardCharsets.UTF_8);
        byte[] todo = new byte[bom.length + datos.length];
        System.arraycopy(bom, 0, todo, 0, bom.length);
        System.arraycopy(datos, 0, todo, bom.length, datos.length);
        Files.write(ruta, todo);
    }
}
