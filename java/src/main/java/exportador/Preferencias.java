package exportador;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Token, preferencias y torneos de Thumbnail Generator, en su carpeta settings. */
public final class Preferencias {
    private Preferencias() { }

    static Path rutaToken(Path base) { return base.resolve("settings").resolve("startgg").resolve("auth-token.txt"); }
    static Path rutaPrefs(Path base) { return base.resolve("settings").resolve("startgg").resolve("exportador.json"); }

    public static String leerToken(Path base) {
        try { return new String(Files.readAllBytes(rutaToken(base)), StandardCharsets.UTF_8).trim(); }
        catch (Exception e) { String v = System.getenv("STARTGG_TOKEN"); return v == null ? "" : v; }
    }

    public static void guardarToken(Path base, String token) {
        try {
            Files.createDirectories(rutaToken(base).getParent());
            Files.write(rutaToken(base), token.trim().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }

    public static Map<String, Object> leer(Path base) {
        try { return Json.obj(Json.parse(new String(Files.readAllBytes(rutaPrefs(base)), StandardCharsets.UTF_8))); }
        catch (Exception e) { return new LinkedHashMap<>(); }
    }

    public static void guardar(Path base, Map<String, Object> prefs) {
        try {
            Files.createDirectories(rutaPrefs(base).getParent());
            Files.write(rutaPrefs(base), Json.escribir(prefs).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }

    /** {diminutivo, nombre} de los torneos creados en Thumbnail Generator. */
    public static List<String[]> torneosApp(Path base) {
        List<String[]> out = new ArrayList<>();
        try {
            Path p = base.resolve("settings").resolve("tournaments").resolve("tournaments.json");
            for (Object t : Json.arr(Json.parse(new String(Files.readAllBytes(p), StandardCharsets.UTF_8)))) {
                Map<String, Object> m = Json.obj(t);
                String id = Json.str(m.get("id"));
                if (id == null || id.isEmpty()) continue;
                String nombre = m.get("name") == null ? id : Json.str(m.get("name"));
                out.add(new String[]{id, nombre});
            }
        } catch (Exception ignored) { }
        return out;
    }
}
