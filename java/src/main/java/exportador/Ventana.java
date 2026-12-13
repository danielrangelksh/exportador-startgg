package exportador;

import exportador.Api.Cliente;
import exportador.Api.ErrorExportador;
import exportador.Api.Referencia;
import exportador.Modelo.Cabecera;
import exportador.Modelo.Enfrentamiento;
import exportador.Modelo.Exclusion;
import exportador.Modelo.Informe;
import exportador.Modelo.ResultadoSets;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Ventana principal del exportador (Swing, incluido en Java). */
public final class Ventana extends JFrame {
    static final String[] JUEGOS = {"ssbu", "ssbm", "ssb64r", "roa2", "sf6", "tekken8", "ggst", "ffcotw", "gbfvr", "2xko", "unist2"};
    static final String TODAS = "(todas)";

    private final Path base;
    private final Map<String, Object> prefs;
    private final List<String[]> torneosApp; // {id, nombre}

    private final JPasswordField token = new JPasswordField();
    private final JTextField url = new JTextField();
    private final JButton bBuscar = new JButton("Buscar eventos");
    private final JComboBox<String> evento = new JComboBox<>();
    private final JComboBox<String> estilo = new JComboBox<>();
    private final JComboBox<String> juego = new JComboBox<>(JUEGOS);
    private final JComboBox<String> arte = new JComboBox<>(new String[]{"render", "mural"});
    private final JTextField fecha = new JTextField(16);
    private final JComboBox<String> fase = new JComboBox<>(new String[]{TODAS});
    private final JComboBox<String> ronda = new JComboBox<>(new String[]{TODAS});
    private final JTextField jugador = new JTextField(10);
    private final JCheckBox principal = new JCheckBox("Un personaje por jugador");
    private final JButton bObtener = new JButton("Obtener sets");
    private final JButton bLote = new JButton("Guardar lote para thumbnails (.txt)");
    private final JButton bResultados = new JButton("Guardar resultados (Excel)");
    private final JButton bRenombrar = new JButton("Renombrar imágenes con títulos");
    private File ultimoLote;
    private final JLabel estado = new JLabel("Pega la URL del torneo y pulsa Buscar eventos.");
    private final JTextArea vista = new JTextArea();
    private final JTextArea informeTxt = new JTextArea();
    private final JTextArea titulosTxt = new JTextArea();

    private List<Map<String, Object>> eventos = new ArrayList<>();
    private ResultadoSets resultado;
    private Informe informe;
    private boolean cargando;

    public Ventana(Path base) {
        super("Exportador start.gg → Thumbnail Generator");
        this.base = base;
        this.prefs = Preferencias.leer(base);
        this.torneosApp = Preferencias.torneosApp(base);
        token.setText(Preferencias.leerToken(base));

        JPanel f = new JPanel(new GridBagLayout());
        f.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        int fila = 0;
        JPanel caja = new JPanel(new BorderLayout(6, 0));
        caja.add(url, BorderLayout.CENTER);
        caja.add(bBuscar, BorderLayout.EAST);
        JPanel cajaToken = new JPanel(new BorderLayout(6, 0));
        cajaToken.add(token, BorderLayout.CENTER);
        JButton ayudaToken = new JButton("¿Cómo lo consigo?");
        ayudaToken.addActionListener(e -> ayudaToken());
        cajaToken.add(ayudaToken, BorderLayout.EAST);
        fila(f, fila++, "Token de start.gg", cajaToken);
        fila(f, fila++, "URL del torneo", caja);
        fila(f, fila++, "Evento", evento);

        DefaultComboBoxModel<String> modelo = new DefaultComboBoxModel<>();
        for (String[] t : torneosApp) modelo.addElement(etiqueta(t));
        estilo.setModel(modelo);
        estilo.setSelectedIndex(-1);
        Object ultimo = prefs.get("diminutivo");
        if (ultimo != null) elegirEstilo(String.valueOf(ultimo));
        JPanel cfg = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        cfg.add(estilo);
        cfg.add(new JLabel("  Juego"));
        cfg.add(juego);
        cfg.add(new JLabel("  Arte"));
        cfg.add(arte);
        cfg.add(new JLabel("  Texto fecha/evento"));
        cfg.add(fecha);
        fila(f, fila++, "Estilo (torneo de la app)", cfg);


        JPanel filt = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        filt.add(new JLabel("Fase"));
        filt.add(fase);
        filt.add(new JLabel("  Ronda"));
        filt.add(ronda);
        filt.add(new JLabel("  Jugador"));
        filt.add(jugador);
        filt.add(principal);
        fila(f, fila++, "Filtros", filt);

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        botones.add(bObtener);
        botones.add(bLote);
        botones.add(bResultados);
        botones.add(bRenombrar);
        botones.add(estado);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridy = fila++; c.gridwidth = 2; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(8, 0, 4, 0);
        f.add(botones, c);

        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 13);
        vista.setFont(mono);
        vista.setEditable(false);
        informeTxt.setEditable(false);
        informeTxt.setLineWrap(true);
        informeTxt.setWrapStyleWord(true);
        titulosTxt.setFont(mono);
        titulosTxt.setEditable(false);
        JTabbedPane pest = new JTabbedPane();
        pest.addTab("Vista previa del archivo", new JScrollPane(vista));
        pest.addTab("Títulos de YouTube", new JScrollPane(titulosTxt));
        pest.addTab("Informe y avisos", new JScrollPane(informeTxt));
        c = new GridBagConstraints();
        c.gridx = 0; c.gridy = fila; c.gridwidth = 2; c.weightx = 1; c.weighty = 1; c.fill = GridBagConstraints.BOTH;
        f.add(pest, c);

        setContentPane(f);
        bLote.setEnabled(false);
        bResultados.setEnabled(false);

        bBuscar.addActionListener(e -> buscarEventos());
        url.addActionListener(e -> buscarEventos());
        bObtener.addActionListener(e -> obtenerSets());
        bLote.addActionListener(e -> guardarLote());
        bResultados.addActionListener(e -> guardarResultados());
        bRenombrar.addActionListener(e -> renombrarImagenes());
        estilo.addActionListener(e -> estiloCambiado());
        juego.addActionListener(e -> recalcular());
        principal.addActionListener(e -> recalcular());
        arte.addActionListener(e -> actualizarVista());
        fase.addActionListener(e -> actualizarVista());
        ronda.addActionListener(e -> actualizarVista());
        DocumentListener alCambiar = new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { actualizarVista(); }
            public void removeUpdate(DocumentEvent e) { actualizarVista(); }
            public void changedUpdate(DocumentEvent e) { actualizarVista(); }
        };
        fecha.getDocument().addDocumentListener(alCambiar);
        jugador.getDocument().addDocumentListener(alCambiar);

        if (torneosApp.isEmpty()) {
            estado.setText("No encuentro los estilos de Thumbnail Generator.");
            SwingUtilities.invokeLater(() -> error("Falta Thumbnail Generator",
                    "Este programa tiene que estar dentro de la carpeta de Thumbnail Generator\n"
                    + "(la que tiene \"Thumbnail Generator.exe\" y la carpeta \"settings\").\n\n"
                    + "Copia \"Exportador startgg.jar\" y \"Abrir Exportador.bat\" a esa carpeta y ábrelo desde ahí."));
        } else if (new String(token.getPassword()).trim().isEmpty()) {
            estado.setText("Primero pega tu token de start.gg (botón \"¿Cómo lo consigo?\").");
        }

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1040, 700);
        setMinimumSize(new Dimension(860, 560));
        setLocationRelativeTo(null);
    }

    private static void fila(JPanel p, int fila, String texto, java.awt.Component w) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridy = fila; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(3, 0, 3, 8);
        p.add(new JLabel(texto), c);
        c = new GridBagConstraints();
        c.gridx = 1; c.gridy = fila; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.insets = new Insets(3, 0, 3, 0);
        p.add(w, c);
    }

    // --- estilo -------------------------------------------------------------------

    static String etiqueta(String[] t) {
        return t[1].equals(t[0]) ? t[0] : t[1] + " (" + t[0] + ")";
    }

    private void elegirEstilo(String id) {
        for (int k = 0; k < torneosApp.size(); k++) {
            if (torneosApp.get(k)[0].equals(id)) { estilo.setSelectedIndex(k); return; }
        }
    }

    String diminutivo() {
        int k = estilo.getSelectedIndex();
        return k >= 0 && k < torneosApp.size() ? torneosApp.get(k)[0] : "";
    }

    private void estiloCambiado() {
        String d = diminutivo();
        if (!d.isEmpty()) {
            prefs.put("diminutivo", d);
            Preferencias.guardar(base, prefs);
        }
        actualizarVista();
    }

    /** Estilo cuyo nombre (o diminutivo) aparece en el nombre del torneo de start.gg. */
    static String sugerido(String torneo, List<String[]> torneos) {
        String s = simple(torneo);
        for (String[] t : torneos) {
            String n = simple(t[1]), d = simple(t[0]);
            if ((!n.isEmpty() && s.contains(n)) || (d.length() > 2 && s.contains(d))) return t[0];
        }
        return null;
    }

    private static String simple(String t) {
        return t == null ? "" : t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    // --- tareas en segundo plano --------------------------------------------------------

    private <T> void enSegundoPlano(Callable<T> trabajo, Consumer<T> alTerminar) {
        bBuscar.setEnabled(false);
        bObtener.setEnabled(false);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return trabajo.call(); }
            @Override protected void done() {
                bBuscar.setEnabled(true);
                bObtener.setEnabled(true);
                try {
                    alTerminar.accept(get());
                } catch (Exception e) {
                    Throwable causa = e.getCause() != null ? e.getCause() : e;
                    estado.setText("Estado: fallido.");
                    String msg = causa instanceof ErrorExportador ? causa.getMessage() : "Error inesperado: " + causa;
                    JOptionPane.showMessageDialog(Ventana.this, msg, "No se pudo completar", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    static final String URL_TOKEN = "https://start.gg/admin/profile/developer";

    void ayudaToken() {
        String pasos = "El token es una clave gratuita que da start.gg para leer los torneos.\n"
                + "Se crea una sola vez y dura un año.\n\n"
                + "1. Pulsa \"Abrir start.gg\" e inicia sesión con tu cuenta.\n"
                + "2. Pulsa \"Create new token\".\n"
                + "3. Escribe una descripción, por ejemplo \"Thumbnails\", y pulsa \"Save\".\n"
                + "4. Copia el token (solo se muestra una vez) y pégalo en el campo \"Token de start.gg\".\n\n"
                + "El programa lo recuerda para la próxima vez. No lo compartas con nadie.";
        Object[] opciones = {"Abrir start.gg", "Cerrar"};
        int r = JOptionPane.showOptionDialog(this, pasos, "Cómo conseguir el token", JOptionPane.DEFAULT_OPTION,
                JOptionPane.INFORMATION_MESSAGE, null, opciones, opciones[0]);
        if (r == 0) {
            try {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(URL_TOKEN));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Abre esta dirección en tu navegador:\n" + URL_TOKEN);
            }
        }
    }

    private Cliente cliente() throws ErrorExportador {
        String t = new String(token.getPassword()).trim();
        if (t.isEmpty()) throw new ErrorExportador("Falta el token de start.gg. Pulsa \"¿Cómo lo consigo?\" junto al campo del token.");
        return new Cliente(Api.http(t));
    }

    private void error(String titulo, String msg) {
        JOptionPane.showMessageDialog(this, msg, titulo, JOptionPane.ERROR_MESSAGE);
    }

    // --- acciones -------------------------------------------------------------------

    void buscarEventos() {
        final Referencia ref;
        final Cliente cli;
        try {
            ref = Api.interpretar(url.getText());
            cli = cliente();
        } catch (ErrorExportador e) {
            error("Revisa los datos", e.getMessage());
            return;
        }
        estado.setText("Consultando eventos…");
        enSegundoPlano(() -> cli.eventos(ref), evs -> {
            Preferencias.guardarToken(base, new String(token.getPassword()));
            eventos = evs;
            DefaultComboBoxModel<String> m = new DefaultComboBoxModel<>();
            int elegido = 0;
            for (int k = 0; k < evs.size(); k++) {
                m.addElement(Json.str(evs.get(k).get("name")));
                String slug = Json.str(evs.get(k).get("slug"));
                if (ref.evento != null && slug != null && slug.endsWith("/" + ref.evento)) elegido = k;
            }
            evento.setModel(m);
            if (evs.isEmpty()) { estado.setText("El torneo no tiene eventos."); return; }
            evento.setSelectedIndex(elegido);
            estado.setText(evs.size() + " evento(s). Elige uno y pulsa Obtener sets.");
            if (ref.evento != null || evs.size() == 1) obtenerSets();
        });
    }

    void obtenerSets() {
        int k = evento.getSelectedIndex();
        if (k < 0 || k >= eventos.size()) {
            JOptionPane.showMessageDialog(this, "Primero busca los eventos y elige uno.");
            return;
        }
        final String slug = Json.str(eventos.get(k).get("slug"));
        final Cliente cli;
        try { cli = cliente(); } catch (ErrorExportador e) { error("Revisa los datos", e.getMessage()); return; }
        estado.setText("Estado: consultando sets…");
        enSegundoPlano(() -> cli.setsEvento(slug), res -> {
            if (!res.completo) {
                int r = JOptionPane.showConfirmDialog(this, res.error + "\n\n¿Quieres continuar con lo recuperado? "
                    + "El archivo quedará INCOMPLETO.", "Exportación incompleta", JOptionPane.YES_NO_OPTION);
                if (r != JOptionPane.YES_OPTION) { estado.setText("Estado: incompleto. No se exporta."); return; }
            }
            resultado = res;
            String sug = sugerido(res.torneo, torneosApp);
            if (sug != null) elegirEstilo(sug);
            fecha.setText(res.evento);
            recalcular();
            if (diminutivo().isEmpty()) {
                JOptionPane.showMessageDialog(this, "Elige en «Estilo» el torneo de Thumbnail Generator que quieres usar "
                    + "(fondo, colores y logo de la app).", "Elige el estilo", JOptionPane.INFORMATION_MESSAGE);
            }
        });
    }

    void recalcular() {
        if (resultado == null) return;
        cargando = true;
        informe = Normalizador.procesar(resultado.sets, String.valueOf(juego.getSelectedItem()), principal.isSelected());
        TreeMap<String, Boolean> fases = new TreeMap<>();
        List<String> rondas = new ArrayList<>();
        for (Enfrentamiento e : informe.todos) {
            if (e.fase != null) fases.put(e.fase, true);
            if (e.ronda != null && !rondas.contains(e.ronda)) rondas.add(e.ronda);
        }
        DefaultComboBoxModel<String> mf = new DefaultComboBoxModel<>(), mr = new DefaultComboBoxModel<>();
        mf.addElement(TODAS);
        for (String s : fases.keySet()) mf.addElement(s);
        mr.addElement(TODAS);
        for (String s : rondas) mr.addElement(s);
        fase.setModel(mf);
        ronda.setModel(mr);
        cargando = false;
        actualizarVista();
    }

    private String filtroCombo(JComboBox<String> c) {
        Object v = c.getSelectedItem();
        return v == null || TODAS.equals(v) ? null : String.valueOf(v);
    }

    List<Enfrentamiento> filtrar(List<Enfrentamiento> l) {
        return Filtros.filtrar(l, filtroCombo(fase), filtroCombo(ronda), jugador.getText());
    }

    String contenido() {
        String dim = diminutivo();
        Cabecera cab = new Cabecera(dim, String.valueOf(juego.getSelectedItem()), fecha.getText(), String.valueOf(arte.getSelectedItem()));
        return Serializador.serializar(cab, filtrar(informe.exportados));
    }

    void actualizarVista() {
        if (informe == null || cargando) return;
        SwingUtilities.invokeLater(() -> {
            int n = filtrar(informe.exportados).size();
            vista.setText(contenido());
            vista.setCaretPosition(0);
            List<Enfrentamiento> enLote = filtrar(informe.exportados);
            titulosTxt.setText(Titulos.generar(resultado.torneo, enLote).replace("\r\n", "\n"));
            titulosTxt.setCaretPosition(0);
            int largos = Titulos.largos(resultado.torneo, enLote);
            Map<String, Integer> motivos = new TreeMap<>();
            for (Exclusion x : informe.excluidos) motivos.merge(x.motivo, 1, Integer::sum);
            StringBuilder b = new StringBuilder();
            if (!resultado.completo) b.append("ATENCIÓN: exportación PARCIAL. ").append(resultado.error).append('\n');
            b.append("Sets recuperados: ").append(informe.recuperados).append(" (start.gg declara ")
                .append(resultado.totalDeclarado).append(")\n");
            b.append("Duplicados eliminados: ").append(informe.duplicados).append('\n');
            b.append("Exportables: ").append(informe.exportados.size()).append("; con los filtros: ").append(n).append('\n');
            for (Map.Entry<String, Integer> m : motivos.entrySet()) {
                b.append("Omitidos (").append(m.getKey()).append("): ").append(m.getValue()).append('\n');
            }
            if (largos > 0) {
                b.append("Títulos de YouTube con más de ").append(Titulos.LIMITE_YOUTUBE)
                    .append(" caracteres (YouTube los rechaza, acórtalos a mano): ").append(largos).append('\n');
            }
            if (!informe.advertencias.isEmpty()) {
                b.append("\nAvisos:\n");
                for (String a : informe.advertencias) b.append("• ").append(a).append('\n');
            }
            informeTxt.setText(b.toString());
            informeTxt.setCaretPosition(0);
            estado.setText("Estado: " + (resultado.completo ? "listo" : "listo (PARCIAL)") + ". " + n + " set(s) en el archivo.");
            bLote.setEnabled(n > 0 && !diminutivo().isEmpty());
            bResultados.setEnabled(!informe.todos.isEmpty());
        });
    }

    private File elegirArchivo(String titulo, String nombre, String ext, String desc) {
        JFileChooser fc = new JFileChooser(base.toFile());
        fc.setDialogTitle(titulo);
        fc.setFileFilter(new FileNameExtensionFilter(desc, ext));
        fc.setSelectedFile(new File(base.toFile(), nombre + "." + ext));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return null;
        File f = fc.getSelectedFile();
        if (!f.getName().toLowerCase(Locale.ROOT).endsWith("." + ext)) f = new File(f.getPath() + "." + ext);
        if (f.exists() && JOptionPane.showConfirmDialog(this, f.getName() + " ya existe. ¿Reemplazarlo?",
                titulo, JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return null;
        return f;
    }

    private String nombreArchivo(String prefijo) {
        return (prefijo + " " + resultado.torneo + " " + resultado.evento).replaceAll("[^\\p{L}\\p{N} _-]+", "").trim();
    }

    void guardarLote() {
        File f = elegirArchivo("Guardar lote", nombreArchivo("lote"), "txt", "Texto");
        if (f == null) return;
        Path rutaTitulos = Titulos.rutaJunto(f.toPath());
        try {
            Serializador.guardar(f.toPath(), contenido());
            Titulos.guardar(rutaTitulos, Titulos.generar(resultado.torneo, filtrar(informe.exportados)));
        } catch (Exception e) {
            error("No se pudo guardar", "¿Está abierto en otro programa?\n" + e.getMessage());
            return;
        }
        ultimoLote = f;
        estado.setText("Guardado: " + f.getName());
        JOptionPane.showMessageDialog(this, "Archivo guardado.\n\nEn Thumbnail Generator usa File → Generate thumbnails "
            + "from file y elige este archivo:\n" + f.getName()
            + "\n\nLos títulos para YouTube (uno por set, en el mismo orden) quedaron en:\n"
            + rutaTitulos.getFileName() + "\n(ese es solo para copiar a YouTube, no lo cargues en Thumbnail Generator)", "Listo", JOptionPane.INFORMATION_MESSAGE);
    }

    /** Cambia el nombre de las imágenes que generó Thumbnail Generator por su título de YouTube. */
    void renombrarImagenes() {
        Path carpeta = base.resolve("generated_thumbnails");
        JFileChooser fc = new JFileChooser(base.toFile());
        fc.setDialogTitle("Elige el lote que usaste en Thumbnail Generator");
        fc.setFileFilter(new FileNameExtensionFilter("Lote (.txt)", "txt"));
        if (ultimoLote != null) fc.setSelectedFile(ultimoLote);
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path lote = fc.getSelectedFile().toPath();
        if (lote.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("titulos youtube")) {
            error("Ese es el archivo de títulos", "Elige el lote (el que empieza con \"lote\"), no el de títulos.");
            return;
        }
        Path titulos = Titulos.rutaJunto(lote);
        if (!Files.isRegularFile(titulos)) {
            error("Faltan los títulos", "No encuentro " + titulos.getFileName() + " junto al lote.\n"
                + "Vuelve a guardar el lote desde este programa.");
            return;
        }
        if (!Files.isDirectory(carpeta)) {
            error("No hay imágenes", "No encuentro la carpeta generated_thumbnails de Thumbnail Generator.\n"
                + "Primero genera las imágenes con este lote.");
            return;
        }
        Renombrar.Resultado r;
        try {
            r = Renombrar.renombrar(lote, titulos, carpeta);
        } catch (Exception e) {
            error("No se pudo renombrar", e.getMessage());
            return;
        }
        StringBuilder b = new StringBuilder("Imágenes renombradas: " + r.renombrados.size() + "\n(en la carpeta generated_thumbnails)");
        if (r.yaRenombradas > 0) b.append("\nYa tenían su título: ").append(r.yaRenombradas);
        if (!r.noEncontrados.isEmpty()) {
            b.append("\n\nNo encontré la imagen de ").append(r.noEncontrados.size())
                .append(" set(s). ¿Ya las generaste con este lote?");
            int k = 0;
            for (String t : r.noEncontrados) {
                if (k++ == 5) { b.append("\n…"); break; }
                b.append("\n• ").append(t);
            }
        }
        estado.setText("Imágenes renombradas: " + r.renombrados.size());
        JOptionPane.showMessageDialog(this, b.toString(), "Listo", JOptionPane.INFORMATION_MESSAGE);
    }

    void guardarResultados() {
        File f = elegirArchivo("Guardar resultados", nombreArchivo("resultados"), "csv", "Excel (CSV)");
        if (f == null) return;
        List<Enfrentamiento> todos = filtrar(informe.todos);
        try {
            Resultados.guardar(f.toPath(), todos);
        } catch (Exception e) {
            error("No se pudo guardar", "El archivo está abierto en otro programa (¿Excel?). Ciérralo e inténtalo de nuevo.");
            return;
        }
        estado.setText("Guardado: " + f.getName() + " (" + todos.size() + " peleas)");
        JOptionPane.showMessageDialog(this, "Resultados guardados: " + todos.size() + " peleas.", "Listo",
            JOptionPane.INFORMATION_MESSAGE);
    }

    // accesos para pruebas
    JTextField campoUrl() { return url; }
    JPasswordField campoToken() { return token; }
    JTextArea vistaPrevia() { return vista; }
    JTextArea informe() { return informeTxt; }
    JTextArea titulos() { return titulosTxt; }
    JLabel estado() { return estado; }
    JComboBox<String> comboEstilo() { return estilo; }
    JTextField campoJugador() { return jugador; }

    // --- inicio -------------------------------------------------------------------

    /** Carpeta de Thumbnail Generator: la del .jar o, si no tiene "settings", la superior. */
    static Path carpetaBase() {
        Path p;
        try {
            p = Paths.get(Ventana.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toAbsolutePath();
            if (Files.isRegularFile(p)) p = p.getParent();
        } catch (Exception e) {
            p = Paths.get("").toAbsolutePath();
        }
        if (!Files.isDirectory(p.resolve("settings")) && p.getParent() != null && Files.isDirectory(p.getParent().resolve("settings"))) {
            return p.getParent();
        }
        return p;
    }

    /**
     * Uso sin ventana: --exportar URL ESTILO SALIDA.txt [--resultados R.csv]
     * (también guarda "titulos YouTube SALIDA.txt")
     * (lee el token de settings/startgg/auth-token.txt).
     */
    static int exportar(String[] args) throws Exception {
        Path base = carpetaBase();
        String url = args[1], estiloId = args[2], salida = args[3], resultadosCsv = null;
        for (int k = 4; k < args.length; k++) {
            if (args[k].equals("--resultados") && k + 1 < args.length) resultadosCsv = args[++k];
        }
        String tok = Preferencias.leerToken(base);
        if (tok.isEmpty()) { System.err.println("Falta el token en settings/startgg/auth-token.txt"); return 2; }
        Cliente cli = new Cliente(Api.http(tok));
        Referencia ref = Api.interpretar(url);
        String slug = ref.slugEvento();
        if (slug == null) {
            List<Map<String, Object>> evs = cli.eventos(ref);
            if (evs.size() != 1) {
                System.err.println("El torneo tiene " + evs.size() + " eventos; usa la URL del evento.");
                return 2;
            }
            slug = Json.str(evs.get(0).get("slug"));
        }
        ResultadoSets res = cli.setsEvento(slug);
        if (!res.completo) { System.err.println("Incompleto: " + res.error); return 1; }
        Informe inf = Normalizador.procesar(res.sets, "ssbu", false);
        String dim = estiloId;
        Serializador.guardar(Paths.get(salida), Serializador.serializar(new Cabecera(dim, "ssbu", res.evento, "render"), inf.exportados));
        Titulos.guardar(Titulos.rutaJunto(Paths.get(salida)), Titulos.generar(res.torneo, inf.exportados));
        if (resultadosCsv != null) Resultados.guardar(Paths.get(resultadosCsv), inf.todos);
        Map<String, Integer> motivos = new TreeMap<>();
        for (Exclusion x : inf.excluidos) motivos.merge(x.motivo, 1, Integer::sum);
        System.out.println("Torneo: " + res.torneo + " | Evento: " + res.evento);
        System.out.println("Sets recuperados: " + inf.recuperados + " (start.gg declara " + res.totalDeclarado + ")");
        System.out.println("Exportados: " + inf.exportados.size() + " | Omitidos: " + motivos + " | Avisos: " + inf.advertencias);
        System.out.println("Estilo usado: " + dim);
        return 0;
    }

    public static void main(String[] args) throws Exception {
        if (args.length >= 4 && args[0].equals("--exportar")) {
            System.exit(exportar(args));
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
            new Ventana(carpetaBase()).setVisible(true);
        });
    }
}
