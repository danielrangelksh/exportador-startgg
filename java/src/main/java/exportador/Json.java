package exportador;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JSON mínimo (lectura y escritura) para no depender de librerías externas. */
public final class Json {
    private static final char BS = (char) 92; // barra inversa
    private final String s;
    private int i;

    private Json(String s) { this.s = s; }

    public static Object parse(String texto) {
        Json p = new Json(texto);
        p.espacios();
        Object v = p.valor();
        p.espacios();
        if (p.i != p.s.length()) throw new IllegalArgumentException("JSON con texto sobrante");
        return v;
    }

    private void espacios() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private Object valor() {
        if (i >= s.length()) throw new IllegalArgumentException("JSON incompleto");
        char c = s.charAt(i);
        if (c == '{') return objeto();
        if (c == '[') return arreglo();
        if (c == '"') return cadena();
        if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i)) { i += 4; return null; }
        return numero();
    }

    private Map<String, Object> objeto() {
        Map<String, Object> m = new LinkedHashMap<>();
        i++;
        espacios();
        if (s.charAt(i) == '}') { i++; return m; }
        while (true) {
            espacios();
            String k = cadena();
            espacios();
            if (s.charAt(i++) != ':') throw new IllegalArgumentException("Se esperaba ':'");
            espacios();
            m.put(k, valor());
            espacios();
            char c = s.charAt(i++);
            if (c == '}') return m;
            if (c != ',') throw new IllegalArgumentException("Se esperaba ',' o '}'");
        }
    }

    private List<Object> arreglo() {
        List<Object> l = new ArrayList<>();
        i++;
        espacios();
        if (s.charAt(i) == ']') { i++; return l; }
        while (true) {
            espacios();
            l.add(valor());
            espacios();
            char c = s.charAt(i++);
            if (c == ']') return l;
            if (c != ',') throw new IllegalArgumentException("Se esperaba ',' o ']'");
        }
    }

    private String cadena() {
        if (s.charAt(i) != '"') throw new IllegalArgumentException("Se esperaba texto");
        i++;
        StringBuilder b = new StringBuilder();
        while (true) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c == BS) {
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                    default: b.append(e);
                }
            } else {
                b.append(c);
            }
        }
    }

    private Object numero() {
        int ini = i;
        while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        String t = s.substring(ini, i);
        if (t.isEmpty()) throw new IllegalArgumentException("Valor JSON no válido");
        if (t.contains(".") || t.contains("e") || t.contains("E")) return Double.parseDouble(t);
        long l = Long.parseLong(t);
        return l;
    }

    // --- escritura -----------------------------------------------------------

    public static String escribir(Object v) {
        StringBuilder b = new StringBuilder();
        escribir(b, v, 0, true);
        return b.toString();
    }

    public static String compacto(Object v) {
        StringBuilder b = new StringBuilder();
        escribir(b, v, 0, false);
        return b.toString();
    }

    private static void sangria(StringBuilder b, int n) {
        b.append('\n');
        for (int k = 0; k < n; k++) b.append("    ");
    }

    @SuppressWarnings("unchecked")
    private static void escribir(StringBuilder b, Object v, int nivel, boolean bonito) {
        if (v == null) b.append("null");
        else if (v instanceof String) texto(b, (String) v);
        else if (v instanceof Boolean || v instanceof Long || v instanceof Integer) b.append(v);
        else if (v instanceof Double) {
            double d = (Double) v;
            if (d == Math.rint(d) && Math.abs(d) < 1e15) b.append((long) d).append(".0");
            else b.append(d);
        } else if (v instanceof Map) {
            Map<String, Object> m = (Map<String, Object>) v;
            b.append('{');
            int k = 0;
            for (Map.Entry<String, Object> e : m.entrySet()) {
                if (k++ > 0) b.append(',');
                if (bonito) sangria(b, nivel + 1);
                texto(b, e.getKey());
                b.append(bonito ? ": " : ":");
                escribir(b, e.getValue(), nivel + 1, bonito);
            }
            if (bonito && !m.isEmpty()) sangria(b, nivel);
            b.append('}');
        } else if (v instanceof List) {
            List<Object> l = (List<Object>) v;
            b.append('[');
            for (int k = 0; k < l.size(); k++) {
                if (k > 0) b.append(',');
                if (bonito) sangria(b, nivel + 1);
                escribir(b, l.get(k), nivel + 1, bonito);
            }
            if (bonito && !l.isEmpty()) sangria(b, nivel);
            b.append(']');
        } else {
            texto(b, String.valueOf(v));
        }
    }

    private static void texto(StringBuilder b, String t) {
        b.append('"');
        for (int k = 0; k < t.length(); k++) {
            char c = t.charAt(k);
            if (c == '"' || c == BS) b.append(BS).append(c);
            else if (c == '\n') b.append(BS).append('n');
            else if (c == '\r') b.append(BS).append('r');
            else if (c == '\t') b.append(BS).append('t');
            else if (c < 0x20) b.append(String.format("%cu%04x", BS, (int) c));
            else b.append(c);
        }
        b.append('"');
    }

    // --- acceso cómodo ---------------------------------------------------------

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> arr(Object o) {
        return o instanceof List ? (List<Object>) o : new ArrayList<>();
    }

    public static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    /** Ruta tipo "a.b.c" sobre mapas anidados; null si falta algo. */
    public static Object ruta(Object o, String ruta) {
        Object actual = o;
        for (String parte : ruta.split("[.]")) {
            if (!(actual instanceof Map)) return null;
            actual = ((Map<?, ?>) actual).get(parte);
        }
        return actual;
    }

    /** IDs de start.gg llegan como número o texto: se normalizan a texto sin ".0". */
    public static String id(Object o) {
        if (o == null) return null;
        if (o instanceof Double && (Double) o == Math.rint((Double) o)) return String.valueOf(((Double) o).longValue());
        return String.valueOf(o);
    }
}
