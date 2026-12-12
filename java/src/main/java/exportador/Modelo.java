package exportador;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Datos normalizados, independientes de la API. */
public final class Modelo {
    private Modelo() { }

    /** Un set entre dos participantes. */
    public static final class Enfrentamiento {
        public String setId, nombre1, nombre2, ronda, fase;
        public List<String> personajes1 = new ArrayList<>(), personajes2 = new ArrayList<>();
        public List<String> nombresPersonajes1 = new ArrayList<>(), nombresPersonajes2 = new ArrayList<>();
        /** Personaje más usado en el set, con su nombre de start.gg (null si no hay datos). */
        public String principal1, principal2;
        public Integer marcador1, marcador2, ganador, juegos;
        public boolean dq;
    }

    public static final class Exclusion {
        public final String setId, motivo;
        public Exclusion(String setId, String motivo) { this.setId = setId; this.motivo = motivo; }
    }

    public static final class Informe {
        public int recuperados, duplicados;
        public final List<Enfrentamiento> exportados = new ArrayList<>();
        public final List<Enfrentamiento> todos = new ArrayList<>();
        public final List<Exclusion> excluidos = new ArrayList<>();
        public final List<String> advertencias = new ArrayList<>();
    }

    public static final class Cabecera {
        public final String diminutivo, juego, fechaEvento, arte;
        public Cabecera(String diminutivo, String juego, String fechaEvento, String arte) {
            this.diminutivo = diminutivo; this.juego = juego; this.fechaEvento = fechaEvento; this.arte = arte;
        }
    }

    public static final class ResultadoSets {
        public String torneo = "", evento = "", slugTorneo = "", error;
        public Integer totalDeclarado;
        public boolean completo = true;
        public final List<Map<String, Object>> sets = new ArrayList<>();
        public final List<Map<String, Object>> imagenes = new ArrayList<>();
    }
}
