package exportador;

import exportador.Modelo.ResultadoSets;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cliente de la API GraphQL de start.gg: paginación completa, reintentos
 * limitados, máximo 80 solicitudes por minuto y 15 sets por página para no
 * superar 1000 objetos por consulta.
 */
public final class Api {
    public static final String URL_API = "https://api.start.gg/gql/alpha";
    public static final long INTERVALO_MS = 750; // 60 s / 80
    public static final int SETS_POR_PAGINA = 15;

    public static class ErrorExportador extends Exception {
        public ErrorExportador(String m) { super(m); }
    }
    public static final class ErrorEntrada extends ErrorExportador { public ErrorEntrada(String m) { super(m); } }
    public static final class ErrorAutenticacion extends ErrorExportador { public ErrorAutenticacion(String m) { super(m); } }
    public static final class ErrorNoEncontrado extends ErrorExportador { public ErrorNoEncontrado(String m) { super(m); } }
    public static final class ErrorApi extends ErrorExportador { public ErrorApi(String m) { super(m); } }

    /** Respuesta HTTP mínima. */
    public static final class Respuesta {
        public final int estado; public final Map<String, Object> datos;
        public Respuesta(int estado, Map<String, Object> datos) { this.estado = estado; this.datos = datos; }
    }

    /** Envía una consulta; devuelve null si hubo un fallo de red. */
    public interface Transporte {
        Respuesta enviar(Map<String, Object> cuerpo);
    }

    // --- entrada -----------------------------------------------------------------

    public static final class Referencia {
        public final String torneo, evento;
        public Referencia(String torneo, String evento) { this.torneo = torneo; this.evento = evento; }
        public String slugTorneo() { return "tournament/" + torneo; }
        public String slugEvento() { return evento == null ? null : "tournament/" + torneo + "/event/" + evento; }
    }

    private static final String SLUG = "[a-z0-9][a-z0-9-]*";

    /** Acepta la URL de un torneo, evento o bracket, "tournament/x[/event/y]" o el slug. */
    public static Referencia interpretar(String texto) throws ErrorEntrada {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty()) throw new ErrorEntrada("Indica la URL del torneo.");
        if (t.contains("://")) {
            URI u;
            try { u = new URI(t); } catch (Exception e) { throw new ErrorEntrada("La URL no es válida."); }
            String h = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
            if (!Arrays.asList("start.gg", "www.start.gg", "smash.gg", "www.smash.gg").contains(h)) {
                throw new ErrorEntrada("La URL no es de start.gg.");
            }
            t = u.getPath() == null ? "" : u.getPath();
        }
        List<String> partes = new ArrayList<>();
        for (String p : t.toLowerCase(Locale.ROOT).split("/")) if (!p.isEmpty()) partes.add(p);
        if (!partes.isEmpty() && partes.get(0).equals("tournament")) partes.remove(0);
        if (partes.isEmpty() || !partes.get(0).matches(SLUG)) throw new ErrorEntrada("Formato de torneo no válido.");
        String evento = null;
        if (partes.size() >= 3 && partes.get(1).equals("event")) {
            if (!partes.get(2).matches(SLUG)) throw new ErrorEntrada("Formato de evento no válido.");
            evento = partes.get(2);
        } else if (partes.size() > 1 && !Arrays.asList("details", "events", "overview").contains(partes.get(1))) {
            throw new ErrorEntrada("Formato de URL no reconocido.");
        }
        return new Referencia(partes.get(0), evento);
    }

    // --- transporte HTTP -----------------------------------------------------------

    public static Transporte http(String token) {
        return cuerpo -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(URL_API).openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(20000);
                c.setReadTimeout(30000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("Authorization", "Bearer " + token);
                try (OutputStream o = c.getOutputStream()) {
                    o.write(Json.compacto(cuerpo).getBytes(StandardCharsets.UTF_8));
                }
                int estado = c.getResponseCode();
                InputStream in = estado >= 400 ? c.getErrorStream() : c.getInputStream();
                String texto = in == null ? "" : leer(in);
                Map<String, Object> datos;
                try { datos = Json.obj(Json.parse(texto)); } catch (RuntimeException e) { datos = new LinkedHashMap<>(); }
                return new Respuesta(estado, datos);
            } catch (IOException e) {
                return null;
            }
        };
    }

    static String leer(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = i.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }

    // --- cliente -----------------------------------------------------------------

    static final String CONSULTA_TORNEO =
        "query Torneo($slug: String!) { tournament(slug: $slug) { id name slug events { id name slug } } }";

    static final String CONSULTA_SETS = "query Sets($slug: String!, $page: Int!, $perPage: Int!) { event(slug: $slug) {"
        + " id name slug tournament { name slug images { type width height url(width: 200) } }"
        + " sets(page: $page, perPage: $perPage) { pageInfo { total totalPages } nodes {"
        + " id state fullRoundText winnerId phaseGroup { phase { name } }"
        + " slots { entrant { id name participants { id gamerTag } } standing { stats { score { value } } } }"
        + " games { selections { entrant { id } character { name } } } } } } }";

    public interface Espera { void dormir(long ms) throws InterruptedException; }

    public static final class Cliente {
        private final Transporte transporte;
        private final int reintentos;
        private final Espera espera;
        private long ultima = -1;

        public Cliente(Transporte t) { this(t, 3, Thread::sleep); }
        public Cliente(Transporte t, int reintentos, Espera espera) {
            this.transporte = t; this.reintentos = reintentos; this.espera = espera;
        }

        private void pausa(long ms) throws ErrorApi {
            try { espera.dormir(ms); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ErrorApi("Consulta interrumpida.");
            }
        }

        Map<String, Object> consultar(String consulta, Map<String, Object> variables) throws ErrorExportador {
            int intento = 0;
            while (true) {
                long ahora = System.currentTimeMillis();
                if (ultima >= 0 && ahora - ultima < INTERVALO_MS) pausa(INTERVALO_MS - (ahora - ultima));
                ultima = System.currentTimeMillis();
                Map<String, Object> cuerpo = new LinkedHashMap<>();
                cuerpo.put("query", consulta);
                cuerpo.put("variables", variables);
                Respuesta r = transporte.enviar(cuerpo);
                int estado = r == null ? -1 : r.estado;
                Map<String, Object> datos = r == null ? new LinkedHashMap<>() : r.datos;
                String msg = Json.str(datos.get("message"));
                String m = msg == null ? "" : msg.toLowerCase(Locale.ROOT);
                if (estado == 401 || estado == 403 || m.contains("authentication")) {
                    throw new ErrorAutenticacion("start.gg no aceptó el token. Revisa que esté bien copiado o crea uno nuevo (botón \"¿Cómo lo consigo?\").");
                }
                if (estado == -1 || estado == 429 || estado >= 500 || m.contains("rate limit")) {
                    intento++;
                    if (intento > reintentos) throw new ErrorApi("start.gg no respondió tras varios intentos.");
                    pausa(1000L << intento);
                    continue;
                }
                if (estado != 200 || !Json.arr(datos.get("errors")).isEmpty() || !(datos.get("data") instanceof Map)) {
                    String detalle = msg;
                    if (detalle == null) {
                        StringBuilder b = new StringBuilder();
                        for (Object e : Json.arr(datos.get("errors"))) b.append(Json.str(Json.obj(e).get("message"))).append("; ");
                        detalle = b.length() > 0 ? b.toString() : String.valueOf(estado);
                    }
                    throw new ErrorApi("Consulta rechazada por start.gg: " + detalle);
                }
                return Json.obj(datos.get("data"));
            }
        }

        /** Nombre del torneo y sus eventos (cada uno con id, name y slug). */
        public List<Map<String, Object>> eventos(Referencia ref) throws ErrorExportador {
            Map<String, Object> vars = new LinkedHashMap<>();
            vars.put("slug", ref.slugTorneo());
            Object t = consultar(CONSULTA_TORNEO, vars).get("tournament");
            if (!(t instanceof Map)) throw new ErrorNoEncontrado("El torneo no existe o no es accesible.");
            List<Map<String, Object>> evs = new ArrayList<>();
            for (Object e : Json.arr(Json.obj(t).get("events"))) evs.add(Json.obj(e));
            return evs;
        }

        /** Todos los sets del evento; si falla una página intermedia, el resultado queda incompleto. */
        public ResultadoSets setsEvento(String slugEvento) throws ErrorExportador {
            ResultadoSets res = null;
            int pagina = 1, totalPaginas = 1;
            while (pagina <= totalPaginas) {
                Map<String, Object> vars = new LinkedHashMap<>();
                vars.put("slug", slugEvento);
                vars.put("page", pagina);
                vars.put("perPage", SETS_POR_PAGINA);
                Map<String, Object> datos;
                try {
                    datos = consultar(CONSULTA_SETS, vars);
                } catch (ErrorApi e) {
                    if (res == null) throw e;
                    res.completo = false;
                    res.error = "Falló la página " + pagina + " de " + totalPaginas + ": " + e.getMessage();
                    return res;
                }
                Object ev = datos.get("event");
                if (!(ev instanceof Map)) throw new ErrorNoEncontrado("El evento no existe o no es accesible.");
                Map<String, Object> evento = Json.obj(ev);
                Map<String, Object> conexion = Json.obj(evento.get("sets"));
                Map<String, Object> info = Json.obj(conexion.get("pageInfo"));
                if (res == null) {
                    res = new ResultadoSets();
                    Map<String, Object> t = Json.obj(evento.get("tournament"));
                    res.torneo = t.get("name") == null ? "" : Json.str(t.get("name"));
                    res.evento = evento.get("name") == null ? "" : Json.str(evento.get("name"));
                    String slug = t.get("slug") == null ? "" : Json.str(t.get("slug"));
                    res.slugTorneo = slug.substring(slug.lastIndexOf('/') + 1);
                    for (Object img : Json.arr(t.get("images"))) res.imagenes.add(Json.obj(img));
                    Object total = info.get("total");
                    res.totalDeclarado = total instanceof Number ? ((Number) total).intValue() : null;
                }
                Object tp = info.get("totalPages");
                totalPaginas = tp instanceof Number ? ((Number) tp).intValue() : 0;
                for (Object n : Json.arr(conexion.get("nodes"))) res.sets.add(Json.obj(n));
                pagina++;
            }
            return res;
        }
    }
}
