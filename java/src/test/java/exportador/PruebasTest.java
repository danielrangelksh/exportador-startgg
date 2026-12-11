package exportador;

import exportador.Api.Cliente;
import exportador.Api.ErrorApi;
import exportador.Api.ErrorAutenticacion;
import exportador.Api.ErrorEntrada;
import exportador.Api.Referencia;
import exportador.Api.Respuesta;
import exportador.Modelo.Cabecera;
import exportador.Modelo.Enfrentamiento;
import exportador.Modelo.Informe;
import exportador.Modelo.ResultadoSets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static exportador.Datos.*;
import static org.junit.jupiter.api.Assertions.*;

class PruebasTest {
    static final Cabecera CAB = new Cabecera("invicta", "SSBU", "20/02/20XX", "render");

    static Enfrentamiento e(String n1, String n2, List<String> p1, List<String> p2, String ronda) {
        Enfrentamiento e = new Enfrentamiento();
        e.setId = "1"; e.nombre1 = n1; e.nombre2 = n2; e.personajes1 = p1; e.personajes2 = p2; e.ronda = ronda;
        return e;
    }

    // --- lote ---------------------------------------------------------------------
    @Test void formatoDeLote() {
        String txt = Serializador.serializar(CAB, Arrays.asList(
            e("UrQte", "Arjay", Arrays.asList("robin", "sephiroth"), Arrays.asList("byleth"), "Losers"),
            e("Peña;Lo", "José\r\nX", new ArrayList<>(), Arrays.asList("rob"), null)));
        assertEquals("invicta;SSBU;20/02/20XX;render\n"
            + "UrQte;Arjay;robin,sephiroth;byleth;1;1;Losers\n"
            + "Peña Lo;José X;random;rob;1;1;\n", txt);
    }

    @Test void guardarUtf8SinBom(@TempDir Path tmp) throws Exception {
        Path p = tmp.resolve("a.txt");
        Serializador.guardar(p, "Teikō\n");
        byte[] b = Files.readAllBytes(p);
        assertNotEquals((byte) 0xEF, b[0]);
        assertEquals("Teikō\n", new String(b, StandardCharsets.UTF_8));
    }

    // --- personajes ---------------------------------------------------------------
    @Test void nombresDeUrl() {
        String[][] casos = {{"Pokémon Trainer", "pokemon_trainer"}, {"Mr. Game & Watch", "mr_game_and_watch"},
            {"R.O.B.", "rob"}, {"King K. Rool", "king_k_rool"}, {"Bowser Jr.", "bowser_jr"}, {"Pac-Man", "pac_man"},
            {"Banjo & Kazooie", "banjo_and_kazooie"}, {"Rosalina", "rosalina_and_luma"}, {"Hero", "dq_hero"},
            {"Min Min", "minmin"}, {"Pyra & Mythra", "pyra"}, {"Simon Belmont", "simon"}, {"Sheik / Zelda", "sheik"}};
        for (String[] c : casos) assertEquals(c[1], Personajes.aNombreUrl(c[0]), c[0]);
        List<String> avisos = new ArrayList<>();
        assertEquals("random", Personajes.convertir("Inventado", "ssbu", avisos));
        assertEquals(1, avisos.size());
        assertEquals("chun_li", Personajes.convertir("Chun-Li", "sf6", avisos));
    }

    // --- reglas -------------------------------------------------------------------
    @Test void personajesPorIdNoPorOrden() {
        Map<String, Object> s = set(1, l(slot(10, "Ana", 3.0), slot(20, "Beto", 1.0)),
            l(juego(20L, "Marth", 10L, "Fox"), juego(20L, "Sheik", 10L, "Fox")), "R1");
        Enfrentamiento e = Normalizador.procesar(Arrays.asList(s), "ssbu", false).exportados.get(0);
        assertEquals(Arrays.asList("fox"), e.personajes1);
        assertEquals(Arrays.asList("marth", "sheik"), e.personajes2);
        assertEquals("Ana", e.nombre1); // sin sponsor
        assertEquals(Integer.valueOf(3), e.marcador1);
        assertEquals(Integer.valueOf(1), e.ganador);
    }

    @Test void soloPrincipal() {
        Map<String, Object> s = set(1, l(slot(10, "Ana", 2.0), slot(20, "Beto", 1.0)),
            l(juego(10L, "Fox", 20L, "Marth"), juego(10L, "Falco", 20L, "Sheik"), juego(10L, "Falco", 20L, "Marth")), "R1");
        Enfrentamiento e = Normalizador.procesar(Arrays.asList(s), "ssbu", true).exportados.get(0);
        assertEquals(Arrays.asList("falco"), e.personajes1);
        assertEquals(Arrays.asList("marth"), e.personajes2);
    }

    @Test void exclusionesYDuplicados() {
        Map<String, Object> noJugado = setSimple(2); noJugado.put("state", 1L);
        Map<String, Object> bye = set(3, l(slot(10, "Ana", null), m("entrant", null)), l(), "R1");
        Map<String, Object> dq = set(4, l(slot(10, "Ana", -1.0), slot(20, "Beto", 0.0)), l(), "R1");
        Map<String, Object> equipos = setSimple(5);
        Json.obj(Json.obj(Json.arr(equipos.get("slots")).get(0)).get("entrant")).put("participants", l(m(), m()));
        Informe inf = Normalizador.procesar(Arrays.asList(setSimple(1), noJugado, bye, dq, equipos, setSimple(1)), "ssbu", false);
        assertEquals(1, inf.exportados.size());
        assertEquals(1, inf.duplicados);
        assertEquals(6, inf.recuperados);
        List<String> motivos = new ArrayList<>();
        inf.excluidos.forEach(x -> motivos.add(x.motivo));
        assertEquals(Arrays.asList("no completado", "bye o sin dos participantes", "descalificación",
            "modalidad por equipos fuera de alcance"), motivos);
        assertEquals(2, inf.todos.size()); // jugado + DQ
    }

    // --- resultados -----------------------------------------------------------------
    @Test void csv() {
        Map<String, Object> s = set(1, l(slot(10, "Peña", 3.0), slot(20, "Beto", 1.0)),
            l(juego(10L, "Pokémon Trainer", 20L, "Fox")), "Winners Final");
        Map<String, Object> dq = set(2, l(slot(10, "Peña", -1.0), slot(20, "Beto", 0.0)), l(), "Losers Final");
        dq.put("winnerId", 20L);
        Informe inf = Normalizador.procesar(Arrays.asList(s, dq), "ssbu", false);
        String[] lineas = Resultados.aCsv(inf.todos).split("\r\n");
        assertTrue(lineas[0].startsWith("Fase;Ronda;Jugador 1"));
        assertEquals("Bracket;Winners Final;Peña;Beto;3;1;Peña;Pokémon Trainer;Fox;1;Jugado", lineas[1]);
        assertEquals("Bracket;Losers Final;Peña;Beto;DQ;;Beto;;;;Descalificación", lineas[2]);
    }

    // --- entrada y API ----------------------------------------------------------------
    @Test void interpretarUrl() throws Exception {
        Referencia r = Api.interpretar("https://www.start.gg/tournament/gamer-guild-torneo-ssbu-1/event/singles-ssbu/brackets/1/2");
        assertEquals("gamer-guild-torneo-ssbu-1", r.torneo);
        assertEquals("singles-ssbu", r.evento);
        assertNull(Api.interpretar("tournament/copa-1/details").evento);
        for (String malo : new String[]{"", "https://example.com/tournament/x", "x/foo/bar", "Copa!!"}) {
            assertThrows(ErrorEntrada.class, () -> Api.interpretar(malo), malo);
        }
    }

    /** Transporte simulado: 3 páginas de 2 sets; la 2 repite un set de la 1. */
    static final class Falso implements Api.Transporte {
        int llamadas, fallarEn = -1, estadoAuth = 0;
        public Respuesta enviar(Map<String, Object> cuerpo) {
            llamadas++;
            if (estadoAuth != 0) return new Respuesta(estadoAuth, m("message", "Invalid authentication token"));
            Map<String, Object> v = Json.obj(cuerpo.get("variables"));
            int p = ((Number) v.get("page")).intValue();
            if (p == fallarEn) return new Respuesta(503, m());
            List<Object> nodos = l(setSimple(p * 10L), setSimple(p * 10L + 1));
            if (p == 2) nodos.set(0, setSimple(10L));
            return new Respuesta(200, m("data", m("event", m("name", "Singles", "tournament",
                m("name", "Copa", "slug", "tournament/copa", "images", l(m("type", "profile", "url", "https://x/logo.png", "width", 100.0, "height", 100.0))),
                "sets", m("pageInfo", m("total", 6L, "totalPages", 3L), "nodes", nodos)))));
        }
    }

    @Test void paginacionCompleta() throws Exception {
        Falso f = new Falso();
        ResultadoSets r = new Cliente(f, 3, ms -> { }).setsEvento("tournament/copa/event/singles");
        assertEquals(3, f.llamadas);
        assertEquals(6, r.sets.size());
        assertTrue(r.completo);
        assertEquals("copa", r.slugTorneo);
        assertEquals(1, Normalizador.procesar(r.sets, "ssbu", false).duplicados);
    }

    @Test void falloIntermedioMarcaIncompleto() throws Exception {
        Falso f = new Falso(); f.fallarEn = 2;
        ResultadoSets r = new Cliente(f, 2, ms -> { }).setsEvento("e");
        assertFalse(r.completo);
        assertTrue(r.error.contains("página 2"));
    }

    @Test void reintentosLimitados() {
        Falso f = new Falso(); f.fallarEn = 1;
        assertThrows(ErrorApi.class, () -> new Cliente(f, 2, ms -> { }).setsEvento("e"));
        assertEquals(3, f.llamadas);
    }

    @Test void tokenInvalidoNoReintenta() {
        Falso f = new Falso(); f.estadoAuth = 401;
        ErrorAutenticacion ex = assertThrows(ErrorAutenticacion.class, () -> new Cliente(f, 3, ms -> { }).setsEvento("e"));
        assertEquals(1, f.llamadas);
        assertFalse(ex.getMessage().contains("secreto"));
    }

    // --- logo y estilo ----------------------------------------------------------------
    @Test void logoYEstilo(@TempDir Path tmp) throws Exception {
        assertEquals(0.5, Logo.escala(m("width", 500.0, "height", 1000.0)));
        assertEquals(1.0, Logo.escala(m("width", 824.0, "height", 824.0)));
        assertEquals("assets/tournaments/logos/startgg_copa.jpg", Logo.rutaRelativa("copa", "https://images.start.gg/a/b.jpg?x=1"));
        Path json = tmp.resolve("tournaments.json");
        String original = "[{\"id\": \"GG\", \"name\": \"Gamer Guild\", \"thumbnailSettings\": [{\"game\": \"SSBU\", "
            + "\"background\": \"fondo.png\", \"foreground\": {\"foregroundImage\": \"fg.png\", \"customForeground\": true, "
            + "\"colors\": {\"primary\": \"#333333FF\"}, \"versus\": {\"scale\": 1.0, \"verticalOffset\": 0}}}]}]";
        Files.write(json, original.getBytes(StandardCharsets.UTF_8));
        assertEquals("startgg", Logo.crearEstilo(json, "GG", "assets/l.png", 0.5, "Copa"));
        assertEquals("startgg", Logo.crearEstilo(json, "GG", "assets/l2.png", 1.0, "Copa 2"));
        List<Object> datos = Json.arr(Json.parse(new String(Files.readAllBytes(json), StandardCharsets.UTF_8)));
        assertEquals(2, datos.size());
        assertEquals(Json.parse(original), l(datos.get(0)));
        Map<String, Object> fg = Json.obj(Json.ruta(Json.arr(Json.obj(datos.get(1)).get("thumbnailSettings")).get(0), "foreground"));
        assertEquals(Boolean.FALSE, fg.get("customForeground"));
        assertEquals("assets/l2.png", Json.ruta(fg, "logo.image"));
        assertEquals("#333333FF", Json.ruta(fg, "colors.primary"));
        assertTrue(Files.exists(tmp.resolve("tournaments.json.antes-exportador")));
    }

    // --- JSON -----------------------------------------------------------------------
    @Test void textoDelEstilo(@TempDir Path tmp) throws Exception {
        Path json = tmp.resolve("text.json");
        Files.write(json, "[{\"id\":\"weeklyl\",\"sizeTop\":90},{\"id\":\"GG\",\"sizeTop\":70,\"downOffsetTop\":[1,2]}]".getBytes(StandardCharsets.UTF_8));
        Logo.crearTexto(json, "GG");
        Logo.crearTexto(json, "GG");
        List<Object> l = Json.arr(Json.parse(new String(Files.readAllBytes(json), StandardCharsets.UTF_8)));
        assertEquals(3, l.size());
        Map<String, Object> n = Json.obj(l.get(2));
        assertEquals("startgg", n.get("id"));
        assertEquals(70L, ((Number) n.get("sizeTop")).longValue());
        assertEquals("GG", Json.str(Json.obj(l.get(1)).get("id")));
        assertTrue(Files.exists(tmp.resolve("text.json.antes-exportador")));
        Path vacio = tmp.resolve("otro").resolve("text.json");
        Logo.crearTexto(vacio, "GG");
        assertEquals(2, ((List<?>) Json.obj(Json.arr(Json.parse(new String(Files.readAllBytes(vacio), StandardCharsets.UTF_8))).get(0)).get("downOffsetTop")).size());
    }

    @Test void jsonIdaYVuelta() {
        String t = "{\"a\": [1, 2.5, true, null, \"x\\\"y\\u00f1\"], \"b\": {\"c\": 1.0}}";
        Object o = Json.parse(t);
        assertEquals(o, Json.parse(Json.escribir(o)));
        assertEquals("xy".length() + 2, Json.str(Json.arr(Json.obj(o).get("a")).get(4)).length());
        assertEquals("123", Json.id(123.0));
    }

    @Test void estiloSugerido() {
        List<String[]> t = Arrays.asList(new String[]{"weeklyl", "Weekly L"}, new String[]{"GG", "Gamer Guild"});
        assertEquals("GG", Ventana.sugerido("Gamer Guild: Torneo SSBU #1", t));
        assertNull(Ventana.sugerido("MIMBABIG Express Nocturno", t));
    }
}
