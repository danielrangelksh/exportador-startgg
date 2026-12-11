package exportador;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Logo del torneo de start.gg en Thumbnail Generator. La app solo dibuja logo en
 * su marco estándar, así que se crea el estilo "startgg": copia del estilo
 * elegido (fondo, colores, personajes) con marco estándar y el logo descargado.
 */
public final class Logo {
    public static final String ID_ESTILO = "startgg";
    public static final int TAMANO = 200;

    private Logo() { }

    public static Map<String, Object> elegir(List<Map<String, Object>> imagenes) {
        for (Map<String, Object> img : imagenes) {
            if ("profile".equals(img.get("type")) && img.get("url") != null) return img;
        }
        return null;
    }

    public static double escala(Map<String, Object> img) {
        Object w = img.get("width"), h = img.get("height");
        if (!(w instanceof Number) || !(h instanceof Number)) return 1.0;
        double ancho = ((Number) w).doubleValue(), alto = ((Number) h).doubleValue();
        if (ancho <= 0 || alto <= 0) return 1.0;
        double altoServido = alto * TAMANO / ancho; // la URL pide 200 de ancho
        return Math.round(TAMANO / Math.max(TAMANO, altoServido) * 10000) / 10000.0;
    }

    public static String rutaRelativa(String slug, String url) {
        String ruta;
        try { ruta = new URI(url).getPath(); } catch (Exception e) { ruta = ""; }
        String ext = ruta.contains(".") ? ruta.substring(ruta.lastIndexOf('.')).toLowerCase(Locale.ROOT) : "";
        if (!ext.matches("[.](png|jpg|jpeg|gif)")) ext = ".png";
        String nombre = slug == null ? "" : slug.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
        if (nombre.isEmpty()) nombre = "torneo";
        return "assets/tournaments/logos/startgg_" + nombre + ext;
    }

    public static void descargar(String url, Path destino) throws IOException {
        Files.createDirectories(destino.getParent());
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "exportador-startgg");
        try (InputStream in = c.getInputStream()) {
            Files.copy(in, destino, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    @SuppressWarnings("unchecked")
    private static Object copiaProfunda(Object o) {
        if (o instanceof Map) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet()) m.put(e.getKey(), copiaProfunda(e.getValue()));
            return m;
        }
        if (o instanceof List) {
            List<Object> l = new ArrayList<>();
            for (Object x : (List<Object>) o) l.add(copiaProfunda(x));
            return l;
        }
        return o;
    }

    /** Escribe el estilo "startgg" y devuelve su id. Respalda tournaments.json la primera vez. */
    public static String crearEstilo(Path json, String baseId, String logo, double escala, String nombreTorneo) throws IOException {
        List<Object> torneos = Json.arr(Json.parse(new String(Files.readAllBytes(json), StandardCharsets.UTF_8)));
        Map<String, Object> base = null;
        for (Object t : torneos) if (baseId.equals(Json.str(Json.obj(t).get("id")))) base = Json.obj(t);
        if (base == null) throw new IOException("No existe el estilo " + baseId + " en Thumbnail Generator.");
        Path respaldo = json.resolveSibling(json.getFileName() + ".antes-exportador");
        if (!Files.exists(respaldo)) Files.copy(json, respaldo);
        Map<String, Object> nuevo = Json.obj(copiaProfunda(base));
        nuevo.put("id", ID_ESTILO);
        String nombre = "start.gg - " + nombreTorneo;
        nuevo.put("name", nombre.length() > 60 ? nombre.substring(0, 60) : nombre);
        nuevo.put("logo", logo);
        for (Object a : Json.arr(nuevo.get("thumbnailSettings"))) {
            Map<String, Object> ajustes = Json.obj(a);
            Map<String, Object> fg = ajustes.get("foreground") instanceof Map ? Json.obj(ajustes.get("foreground")) : new LinkedHashMap<>();
            ajustes.put("foreground", fg);
            fg.put("customForeground", Boolean.FALSE);
            fg.put("foregroundImage", "");
            Map<String, Object> l = new LinkedHashMap<>();
            l.put("image", logo);
            l.put("scale", escala);
            l.put("verticalOffset", 0L);
            l.put("aboveForeground", Boolean.TRUE);
            fg.put("logo", l);
        }
        List<Object> salida = new ArrayList<>();
        for (Object t : torneos) if (!ID_ESTILO.equals(Json.str(Json.obj(t).get("id")))) salida.add(t);
        salida.add(nuevo);
        Files.write(json, Json.escribir(salida).getBytes(StandardCharsets.UTF_8));
        return ID_ESTILO;
    }

    /** Copia los ajustes de texto del estilo base con id "startgg" (sin ellos la app falla con "null"). */
    public static void crearTexto(Path json, String baseId) throws IOException {
        List<Object> textos = Files.exists(json)
                ? Json.arr(Json.parse(new String(Files.readAllBytes(json), StandardCharsets.UTF_8)))
                : new ArrayList<>();
        Map<String, Object> base = null;
        for (Object t : textos) if (baseId.equals(Json.str(Json.obj(t).get("id")))) base = Json.obj(t);
        if (base == null) {
            for (Object t : textos) if (!ID_ESTILO.equals(Json.str(Json.obj(t).get("id")))) { base = Json.obj(t); break; }
        }
        Map<String, Object> nuevo;
        if (base != null) {
            nuevo = Json.obj(copiaProfunda(base));
        } else {
            nuevo = new LinkedHashMap<>();
            nuevo.put("font", "BebasNeue-Regular");
            nuevo.put("bold", Boolean.TRUE);
            nuevo.put("italic", Boolean.TRUE);
            nuevo.put("shadow", Boolean.TRUE);
            nuevo.put("contour", 0.0);
            nuevo.put("sizeTop", 90L);
            nuevo.put("sizeBottom", 75L);
            nuevo.put("angleTop", -2.0);
            nuevo.put("angleBottom", -2.0);
            nuevo.put("downOffsetTop", new ArrayList<>(Arrays.asList(10L, 5L)));
            nuevo.put("downOffsetBottom", new ArrayList<>(Arrays.asList(0L, -5L)));
        }
        nuevo.put("id", ID_ESTILO);
        Map<String, Object> ordenado = new LinkedHashMap<>();
        ordenado.put("id", ID_ESTILO);
        for (Map.Entry<String, Object> e : nuevo.entrySet()) ordenado.put(e.getKey(), e.getValue());
        if (Files.exists(json)) {
            Path respaldo = json.resolveSibling(json.getFileName() + ".antes-exportador");
            if (!Files.exists(respaldo)) Files.copy(json, respaldo);
        } else {
            Files.createDirectories(json.getParent());
        }
        List<Object> salida = new ArrayList<>();
        for (Object t : textos) if (!ID_ESTILO.equals(Json.str(Json.obj(t).get("id")))) salida.add(t);
        salida.add(ordenado);
        Files.write(json, Json.escribir(salida).getBytes(StandardCharsets.UTF_8));
    }

    /** Descarga el logo y crea el estilo. Devuelve el diminutivo para el lote. */
    public static String preparar(Path base, String baseId, List<Map<String, Object>> imagenes, String slug, String torneo)
            throws IOException {
        Map<String, Object> img = elegir(imagenes);
        if (img == null) throw new IOException("El torneo no tiene logo en start.gg.");
        String url = Json.str(img.get("url"));
        String rel = rutaRelativa(slug, url);
        descargar(url, base.resolve(rel));
        String id = crearEstilo(base.resolve("settings").resolve("tournaments").resolve("tournaments.json"), baseId, rel, escala(img), torneo);
        crearTexto(base.resolve("settings").resolve("thumbnails").resolve("text").resolve("text.json"), baseId);
        return id;
    }
}
