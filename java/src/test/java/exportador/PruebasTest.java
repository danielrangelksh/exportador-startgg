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

    // --- títulos de YouTube ---------------------------------------------------------
    @Test void tituloConTodosLosPersonajes() {
        Map<String, Object> s = set(5, l(slot(10, "Braixen", 3.0), slot(20, "El Donche", 1.0)),
            l(juego(10L, "Steve", 20L, "Pyra & Mythra"), juego(10L, "Pokémon Trainer", 20L, "Mr. Game & Watch"),
              juego(10L, "Pokémon Trainer", 20L, "Pyra & Mythra")), "Losers Final");
        Enfrentamiento e = Normalizador.procesar(Arrays.asList(s), "ssbu", false).exportados.get(0);
        assertEquals("Gamer Guild #2: Braixen (Steve / Pokémon Trainer) Vs El Donche (Aegis / Game & Watch) | Losers Final",
            Titulos.titulo("Gamer Guild #2", e));
    }

    @Test void tituloSinPersonajesNiRonda() {
        Enfrentamiento e = e("Ana", "Beto", new ArrayList<>(), new ArrayList<>(), null);
        assertEquals("GG: Ana Vs Beto", Titulos.titulo("GG", e));
    }

    @Test void personajesAbreviados() {
        Enfrentamiento e = e("A", "B", new ArrayList<>(), new ArrayList<>(), "Grand Final");
        e.nombresPersonajes1 = Arrays.asList("Donkey Kong", "Zero Suit Samus");
        e.nombresPersonajes2 = Arrays.asList("Captain Falcon", "Pyra & Mythra", "Steve");
        assertEquals("T: A (DK / ZSS) Vs B (C.Falcon / Aegis / Steve) | Grand Final", Titulos.titulo("T", e));
    }

    @Test void rondaConNombreCompleto() {
        assertEquals("Losers Final", Titulos.rondaCompleta("LF"));
        assertEquals("Grand Final Reset", Titulos.rondaCompleta("GFR"));
        assertEquals("Winners Round 2", Titulos.rondaCompleta("WR2"));
        assertEquals("Winners Semi-Final", Titulos.rondaCompleta("Winners Semi-Final"));
    }

    @Test void archivoDeTitulosJuntoAlLote(@TempDir Path tmp) {
        assertEquals(tmp.resolve("titulos YouTube GG.txt"), Titulos.rutaJunto(tmp.resolve("lote GG.txt")));
        assertEquals(tmp.resolve("titulos YouTube final.txt"), Titulos.rutaJunto(tmp.resolve("final.txt")));
        Enfrentamiento a = e("Ana", "Beto", new ArrayList<>(), new ArrayList<>(), "Grand Final");
        a.nombresPersonajes1 = Arrays.asList("Fox", "Falco");
        assertEquals("T: Ana (Fox / Falco) Vs Beto | Grand Final\r\nT: Ana (Fox / Falco) Vs Beto | Grand Final\r\n",
            Titulos.generar("T", Arrays.asList(a, a)));
    }

    @Test void nombreQueUsaThumbnailGenerator() {
        assertEquals("UrQte-robin1--Ar|jay-byleth1--Losers-20_02_20XX.png".replace("|", "_"),
            Renombrar.nombreDeLaApp("UrQte;Ar|jay;robin,sephiroth;byleth;1;1;Losers", "20/02/20XX"));
    }

    @Test void tituloComoNombreDeArchivo() {
        assertEquals("Gamer Guild #2 - Braixen (Steve, Pikachu) Vs Ansy (Steve) - Grand Final.png",
            Renombrar.nombreArchivo("Gamer Guild #2: Braixen (Steve / Pikachu) Vs Ansy (Steve) | Grand Final"));
        assertEquals("A - B Vs C.png", Renombrar.nombreArchivo("A: B Vs C?*."));
    }

    @Test void renombrarImagenes(@TempDir Path tmp) throws Exception {
        Path lote = tmp.resolve("lote X.txt"), carpeta = Files.createDirectory(tmp.resolve("generated_thumbnails"));
        Files.write(lote, "GG;ssbu;1V1 Online;render\nAna;Beto;fox,falco;marth;1;1;Grand Final\nCe;Di;random;rob;1;1;Losers Final\n"
            .getBytes(StandardCharsets.UTF_8));
        Files.write(Titulos.rutaJunto(lote), "T: Ana (Fox / Falco) Vs Beto (Marth) | Grand Final\r\nT: Ce Vs Di (R.O.B.) | Losers Final\r\n"
            .getBytes(StandardCharsets.UTF_8));
        Files.write(carpeta.resolve("Ana-fox1--Beto-marth1--Grand Final-1V1 Online.png"), new byte[]{1});
        Renombrar.Resultado r = Renombrar.renombrar(lote, Titulos.rutaJunto(lote), carpeta);
        assertEquals(Arrays.asList("T - Ana (Fox, Falco) Vs Beto (Marth) - Grand Final.png"), r.renombrados);
        assertEquals(1, r.noEncontrados.size());
        assertTrue(Files.exists(carpeta.resolve("T - Ana (Fox, Falco) Vs Beto (Marth) - Grand Final.png")));
        // segunda pasada: no las vuelve a contar como faltantes
        Renombrar.Resultado r2 = Renombrar.renombrar(lote, Titulos.rutaJunto(lote), carpeta);
        assertEquals(1, r2.yaRenombradas);
    }

    @Test void renderAlternativoEnElNombre(@TempDir Path tmp) throws Exception {
        Path lote = tmp.resolve("lote Y.txt"), carpeta = Files.createDirectories(tmp.resolve("generated_thumbnails/GG"));
        Files.write(lote, "GG;ssbu;1V1 Online;render\nSnoobie-doo;Frutita;cloud;bowser_jr;1;1;Winners Round 1\n".getBytes(StandardCharsets.UTF_8));
        Files.write(Titulos.rutaJunto(lote), "T: Snoobie-doo (Cloud) Vs Frutita (Bowser Jr.) | Winners Round 1\n".getBytes(StandardCharsets.UTF_8));
        Files.write(carpeta.resolve("Snoobie-doo-cloud11--Frutita-bowser_jr11--Winners Round 1-1V1 Online.png"), new byte[]{1});
        Renombrar.Resultado r = Renombrar.renombrar(lote, Titulos.rutaJunto(lote), tmp.resolve("generated_thumbnails"));
        assertEquals(1, r.renombrados.size());
        assertTrue(Files.exists(carpeta.resolve("T - Snoobie-doo (Cloud) Vs Frutita (Bowser Jr.) - Winners Round 1.png")));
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
