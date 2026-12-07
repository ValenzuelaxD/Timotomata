package timotomata.ui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.*;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.*;
import javafx.collections.*;
import javafx.css.PseudoClass;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.function.IntFunction;

import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import org.fxmisc.richtext.model.StyleSpansBuilder;

import timotomata.intermedio.Cuadruplo;
import timotomata.intermedio.GeneradorCuadruplos;
import timotomata.intermedio.TablaCuadruplos;
import timotomata.lexer.*;
import timotomata.objeto.GeneradorCodigoObjeto;
import timotomata.optimizacion.OptimizadorCuadruplos;
import timotomata.optimizacion.ResultadoOptimizacion;
import timotomata.parser.*;
import timotomata.parser.ast.*;
import timotomata.semantic.AnalizadorSemantico;
import timotomata.simbolos.Simbolo;

/**
 * Controlador principal de la interfaz JavaFX montada por {@link MainApp}.
 * Conecta el editor de código con el pipeline de compilación ({@link Lexer},
 * {@link Parser}, {@link AnalizadorSemantico}, {@link GeneradorCuadruplos},
 * {@link OptimizadorCuadruplos} y {@link GeneradorCodigoObjeto}), además de
 * {@link PanelDerivacion} e {@link Iconos}.
 */
public class AppController {

    // ─── Modelos de tabla y errores ───
    /** Modelo observable de una fila de la tabla de tokens generados por {@link Lexer}. */
    public static class TokenInfo {
        // Propiedades observables para enlazar las columnas de la tabla de tokens
        private final StringProperty tipo = new SimpleStringProperty();
        private final StringProperty lexema = new SimpleStringProperty();
        private final IntegerProperty linea = new SimpleIntegerProperty();

        /** Crea una fila de token con su tipo, lexema y número de línea. */
        public TokenInfo(String tipo, String lexema, int linea) {
            this.tipo.set(tipo);
            this.lexema.set(lexema);
            this.linea.set(linea);
        }
        /** Devuelve la propiedad observable del tipo de token. */
        public StringProperty tipoProperty() { return tipo; }
        /** Devuelve la propiedad observable del lexema del token. */
        public StringProperty lexemaProperty() { return lexema; }
        /** Devuelve la propiedad observable del número de línea del token. */
        public IntegerProperty lineaProperty() { return linea; }
    }

    /** Modelo observable de una fila de la tabla de símbolos basada en {@link Simbolo}. */
    public static class InfoSimbolo {
        // Propiedades observables que representan los atributos de cada símbolo
        private final StringProperty nombre = new SimpleStringProperty();
        private final StringProperty clase = new SimpleStringProperty();
        private final StringProperty tipo = new SimpleStringProperty();
        private final StringProperty unidad = new SimpleStringProperty();
        private final StringProperty valor = new SimpleStringProperty();
        private final IntegerProperty linea = new SimpleIntegerProperty();

        /** Crea una fila de símbolo con sus atributos para la tabla de la UI. */
        public InfoSimbolo(String nombre, String clase, String tipo,
                           String unidad, String valor, int linea) {
            this.nombre.set(nombre);
            this.clase.set(clase);
            this.tipo.set(tipo);
            this.unidad.set(unidad);
            this.valor.set(valor);
            this.linea.set(linea);
        }
        /** Devuelve la propiedad observable del nombre del símbolo. */
        public StringProperty nombreProperty() { return nombre; }
        /** Devuelve la propiedad observable de la clase del símbolo. */
        public StringProperty claseProperty() { return clase; }
        /** Devuelve la propiedad observable del tipo físico del símbolo. */
        public StringProperty tipoProperty() { return tipo; }
        /** Devuelve la propiedad observable de la unidad del símbolo. */
        public StringProperty unidadProperty() { return unidad; }
        /** Devuelve la propiedad observable del valor textual del símbolo. */
        public StringProperty valorProperty() { return valor; }
        /** Devuelve la propiedad observable de la línea de declaración del símbolo. */
        public IntegerProperty lineaProperty() { return linea; }
    }

    /** Elemento inmutable que representa un problema detectado en alguna fase de compilación. */
    public static class ErrorItem {
        // Campos inmutables con la fase, línea y descripción del problema
        public final String fase;
        public final int linea;
        public final String mensaje;

        /** Crea un elemento de error con su fase, número de línea y descripción. */
        public ErrorItem(String fase, int linea, String mensaje) {
            this.fase = fase;
            this.linea = linea;
            this.mensaje = mensaje;
        }
    }

    // ─── Componentes de la UI ───
    private BorderPane root;
    private Stage stage;
    private CodeArea editor;
    private Label lblArchivo;
    private Label lblPosicion;
    private Label lblTokens;
    private Label lblErrores;
    private Label lblEstado;
    private SplitPane splitVertical;
    private ListView<ErrorItem> errorList;
    private VBox problemasPanel;
    private Label problemasTitulo;
    private Label problemasCount;
    private final ObservableList<ErrorItem> erroresData = FXCollections.observableArrayList();
    private final List<ErrorItem> erroresTodos = new ArrayList<>();
    private ToggleButton filtroLex;
    private ToggleButton filtroSint;
    private ToggleButton filtroSem;
    private Boolean ultimoHayProblemas = null;
    private Label errorEmpty;
    private MenuItem itemArbol;
    private Button botonArbol;
    private TableView<TokenInfo> tokenTable;
    private ObservableList<TokenInfo> tokenData = FXCollections.observableArrayList();
    private TreeView<String> astTree;
    private StackPane astContenedor;
    private Label astEmpty;
    private VBox derivacionPanel;
    private PauseTransition debounce;
    private PauseTransition avisoAnalizado;
    private boolean ultimoConErrores = false;

    // Controles de la barra de búsqueda incremental en el editor
    private HBox barraBusqueda;
    private TextField campoBusqueda;
    private Label lblBusqueda;

    // Tabla y lista observable para los símbolos declarados
    private TableView<InfoSimbolo> tablaSimbolos;
    private ObservableList<InfoSimbolo> simbolosData = FXCollections.observableArrayList();

    // Tabla y lista observable para los cuádruplos intermedios
    private TableView<Cuadruplo> tablaCuadruplos;
    private ObservableList<Cuadruplo> cuadruplosData = FXCollections.observableArrayList();

    // Controles, métricas y estado del panel de optimización de cuádruplos
    private TableView<Cuadruplo> tablaOptimizados;
    private ObservableList<Cuadruplo> optimizadosData = FXCollections.observableArrayList();
    private VBox panelResumenOpt;
    private Label lblOptCuadruplos;
    private Label lblOptReduccion;
    private Label lblOptTemporales;
    private Label lblOptSaltos;
    private FlowPane chipsTecnicasOpt;
    private ResultadoOptimizacion ultimaOptimizacion;
    private boolean ultimoCodigoValido = false;

    // Controles de la pestaña y botón de generación de código objeto
    private Button botonGenerarObjeto;
    private TabPane panelPestanas;
    private Tab tabCodigoObjeto;
    private TextArea areaCodigoObjeto;
    private Label lblRutaObjeto;

    // Banderas de cambios sin guardar y carga programática del editor
    private boolean dirty = false;
    private boolean cargandoDocumento = false;

    // Catálogo de palabras reservadas del lenguaje para sugerencias y detección de typos
    private static final String[] PALABRAS_RESERVADAS = {
        "sensor", "umbral", "actuador", "si", "entonces", "estado", "sino",
        "defecto", "muestreo",
        "abs", "calcular", "normal", "pico", "caida", "inestable",
        "seno", "coseno", "cuadrada", "promedio", "maximo", "suma",
        "amplitud", "frecuencia", "ventana", "con",
        "electrico", "termico", "luminico", "mecanico", "quimico", "hidraulico"
    };

    // ─── Configuración del gutter y estado interno ───
    // Medidas, colores y relleno visual de líneas vacías del gutter (ANCHO_GUTTER coincide con estilos.css)
    private static final double ANCHO_PUNTO = 9;
    private static final double ANCHO_GUTTER = 51;
    private static final String COLOR_GUTTER = "#181825";
    private static final String COLOR_CODIGO = "#1e1e2e";
    private static final int MIN_LINEAS_GUTTER = 100;
    private int lineasReales = 1;

    // Referencias del último análisis, archivo activo y mapeo de líneas del AST
    private Programa ultimoPrograma;
    private Parser ultimoParser;
    private String archivoActual = null;
    private File ultimoDirectorio = new File("tests").isDirectory()
        ? new File("tests") : new File(".");
    private final Map<TreeItem<String>, Integer> lineaPorItemAST = new IdentityHashMap<>();

    // Registro de líneas con error y su texto de tooltip en el gutter
    private final Set<Integer> lineasConError = new HashSet<>();
    private final Map<Integer, String> mensajeErrorPorLinea = new HashMap<>();

    // ─── Constructor ───
    /** Inicializa la interfaz, el debounce de análisis y el editor vacío. */
    public AppController() {
        crearUI();
        configurarDebounce();
        setTextoConRelleno("");
    }

    /** Devuelve el contenedor raíz {@link BorderPane} para montarlo en {@link MainApp}. */
    public BorderPane getRoot() { return root; }

    // ─── Construcción de la interfaz ───
    /** Ensambla la estructura principal de menús, editor, pestañas, problemas y barra de estado. */
    private void crearUI() {
        root = new BorderPane();
        root.getStyleClass().add("root");

        // El editor debe crearse antes que el menú Editar (enlaces de undo/selección).
        VBox panelEditor = crearPanelEditor();

        VBox cabecera = new VBox(0, crearMenuBar(), crearToolBar());
        root.setTop(cabecera);

        // Divisor horizontal entre el editor y las pestañas de información
        SplitPane splitPrincipal = new SplitPane();
        splitPrincipal.getItems().addAll(panelEditor, crearPanelInfo());
        splitPrincipal.setDividerPositions(0.64);
        SplitPane.setResizableWithParent(splitPrincipal.getItems().get(0), true);
        SplitPane.setResizableWithParent(splitPrincipal.getItems().get(1), false);

        splitVertical = new SplitPane();
        splitVertical.setOrientation(Orientation.VERTICAL);
        splitVertical.getItems().addAll(splitPrincipal, crearPanelErrores());
        splitVertical.setDividerPositions(0.80);
        SplitPane.setResizableWithParent(splitPrincipal, true);
        SplitPane.setResizableWithParent(problemasPanel, false);

        root.setCenter(splitVertical);
        root.setBottom(crearStatusBar());
    }

    /** Construye la barra de menús con acciones de archivo, edición, vista y ayuda. */
    private MenuBar crearMenuBar() {
        MenuBar bar = new MenuBar();

        // Menú Archivo y sus acciones de persistencia y generación
        Menu archivo = new Menu("Archivo");
        MenuItem nuevo = itemMenu("Nuevo", "Shortcut+N", this::nuevoArchivo);
        MenuItem abrir = itemMenu("Abrir…", "Shortcut+O", this::abrirArchivo);
        MenuItem guardar = itemMenu("Guardar", "Shortcut+S", this::guardarArchivo);
        MenuItem guardarComo = itemMenu("Guardar como…", "Shortcut+Shift+S", this::guardarArchivoComo);
        MenuItem genObjeto = itemMenu("Generar código objeto…", "F7", this::generarCodigoObjeto);
        MenuItem salir = itemMenu("Salir", null, this::salir);
        archivo.getItems().addAll(nuevo, abrir, guardar, guardarComo,
            new SeparatorMenuItem(), genObjeto,
            new SeparatorMenuItem(), salir);

        // Menú Editar con operaciones de portapapeles, historial y búsqueda
        Menu editar = new Menu("Editar");
        MenuItem deshacer = itemMenu("Deshacer", "Shortcut+Z", () -> editor.undo());
        deshacer.disableProperty().bind(Bindings.createBooleanBinding(
            () -> !editor.isUndoAvailable(), editor.getUndoManager().undoAvailableProperty()));
        MenuItem rehacer = itemMenu("Rehacer", "Shortcut+Y", () -> editor.redo());
        rehacer.disableProperty().bind(Bindings.createBooleanBinding(
            () -> !editor.isRedoAvailable(), editor.getUndoManager().redoAvailableProperty()));
        MenuItem cortar = itemMenu("Cortar", "Shortcut+X", () -> editor.cut());
        cortar.disableProperty().bind(Bindings.createBooleanBinding(
            () -> editor.getSelectedText().isEmpty(), editor.selectedTextProperty()));
        MenuItem copiar = itemMenu("Copiar", "Shortcut+C", () -> editor.copy());
        copiar.disableProperty().bind(Bindings.createBooleanBinding(
            () -> editor.getSelectedText().isEmpty(), editor.selectedTextProperty()));
        MenuItem pegar = itemMenu("Pegar", "Shortcut+V", () -> editor.paste());
        MenuItem seleccionarTodo = itemMenu("Seleccionar todo", "Shortcut+A", () -> editor.selectAll());
        MenuItem buscar = itemMenu("Buscar…", "Shortcut+F", this::mostrarBusqueda);
        editar.getItems().addAll(deshacer, rehacer,
            new SeparatorMenuItem(), cortar, copiar, pegar,
            new SeparatorMenuItem(), seleccionarTodo,
            new SeparatorMenuItem(), buscar);

        // Menú Ver para navegar entre paneles y abrir el árbol de derivación
        Menu ver = new Menu("Ver");
        MenuItem enfocarEditor = itemMenu("Enfocar editor", "Shortcut+1", () -> editor.requestFocus());
        MenuItem problemas = itemMenu("Panel de problemas", "Shortcut+E", this::enfocarProblemas);
        itemArbol = itemMenu("Ver árbol de derivación", "F6", this::abrirArbolDerivacion);
        ver.getItems().addAll(enfocarEditor, problemas,
            new SeparatorMenuItem(), itemArbol);

        // Menú Ayuda con atajos e información de la aplicación
        Menu ayuda = new Menu("Ayuda");
        MenuItem atajos = itemMenu("Atajos de teclado", "F1", this::mostrarAtajos);
        MenuItem acerca = itemMenu("Acerca de Timotomata", null, this::mostrarAcercaDe);
        ayuda.getItems().addAll(atajos, acerca);

        bar.getMenus().addAll(archivo, editar, ver, ayuda);
        return bar;
    }

    /** Crea un {@link MenuItem} con atajo de teclado opcional y acción asociada. */
    private MenuItem itemMenu(String texto, String atajo, Runnable accion) {
        MenuItem item = new MenuItem(texto);
        if (atajo != null) {
            item.setAccelerator(KeyCombination.keyCombination(atajo));
        }
        item.setOnAction(e -> accion.run());
        return item;
    }

    /** Construye la barra de herramientas superior con accesos rápidos principales. */
    private ToolBar crearToolBar() {
        ToolBar bar = new ToolBar();
        bar.getStyleClass().add("tm-toolbar");

        Button nuevo = botonBarra("Nuevo", "Ctrl+N", this::nuevoArchivo);
        Button abrir = botonBarra("Abrir", "Ctrl+O", this::abrirArchivo);
        Button guardar = botonBarra("Guardar", "Ctrl+S", this::guardarArchivo);
        botonArbol = botonBarra("Árbol", "F6", this::abrirArbolDerivacion);
        botonGenerarObjeto = botonBarra("Generar Objeto", "F7", this::generarCodigoObjeto);
        botonGenerarObjeto.getStyleClass().add("tm-btn-objeto");

        bar.getItems().addAll(nuevo, abrir, guardar,
            new Separator(Orientation.VERTICAL), botonArbol, botonGenerarObjeto);
        return bar;
    }

    /** Crea un botón de barra de herramientas con tooltip del atajo y acción asociada. */
    private Button botonBarra(String texto, String atajo, Runnable accion) {
        Button boton = new Button(texto);
        boton.getStyleClass().add("tool-button");
        boton.setTooltip(new Tooltip(texto + "  ·  " + atajo));
        boton.setOnAction(e -> accion.run());
        boton.setFocusTraversable(false);
        return boton;
    }

    /** Crea el panel del editor {@link CodeArea} con estilos, gutter, listeners e indentación. */
    private VBox crearPanelEditor() {
        VBox panel = new VBox(0);
        panel.setStyle("-fx-background-color: " + COLOR_CODIGO + ";");

        editor = new CodeArea();
        editor.getStyleClass().add("syntax-editor");
        // Degradado con corte duro en ANCHO_GUTTER para extender la franja hasta abajo.
        editor.setStyle("-fx-background-color: linear-gradient(to right,"
            + " " + COLOR_GUTTER + " 0px,"
            + " " + COLOR_GUTTER + " " + ANCHO_GUTTER + "px,"
            + " " + COLOR_CODIGO + " " + ANCHO_GUTTER + "px,"
            + " " + COLOR_CODIGO + " 100%);"
            + " -fx-highlight-fill: rgba(137, 180, 250, 0.22);"
            + " -fx-highlight-text-fill: #cdd6f4;"
            + " -fx-font-family: 'Consolas', 'Courier New', monospace;"
            + " -fx-font-size: 14px;"
            + " -fx-line-spacing: 2px;"
            + " -fx-border-color: transparent;"
            + " -fx-padding: 4px 8px 4px 0;"
            + " -fx-background-insets: 0;"
            + " -fx-background-radius: 0;");
        editor.setWrapText(false);
        editor.useInitialStyleForInsertionProperty().set(false);
        editor.setTextInsertionStyle(Collections.singleton("tm-plain"));
        configurarNumerosDeLinea();

        // Listeners de búsqueda incremental, debounce de análisis y cursor
        editor.textProperty().addListener((obs, oldText, newText) -> {
            if (barraBusqueda != null && barraBusqueda.isVisible()) {
                actualizarContadorBusqueda();
            }
            if (cargandoDocumento) return;
            if (debounce != null) {
                marcarAnalizando();
                debounce.playFromStart();
            }
        });
        editor.caretPositionProperty().addListener((obs, oldPos, newPos) ->
            actualizarStatusCursor());

        // Dirty derivado del UndoManager: deshacer hasta el guardado limpia el estado.
        editor.getUndoManager().atMarkedPositionProperty().addListener((obs, antes, ahora) -> {
            if (cargandoDocumento) return;
            boolean nuevoDirty = !ahora;
            if (nuevoDirty != dirty) {
                dirty = nuevoDirty;
                actualizarEtiquetaArchivo();
            }
        });

        // Ctrl+Shift+Z rehace en RichTextFX; Enter/Tab/Shift+Tab gestionan sangría.
        editor.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.isShortcutDown() && e.isShiftDown() && e.getCode() == KeyCode.Z) {
                editor.redo();
                e.consume();
                return;
            }
            if (e.getCode() == KeyCode.ENTER
                    && !e.isShortcutDown() && !e.isAltDown() && !e.isShiftDown()) {
                manejarEnterIndentado();
                e.consume();
                return;
            }
            if (e.getCode() == KeyCode.TAB && !e.isShortcutDown() && !e.isAltDown()) {
                if (e.isShiftDown()) {
                    desindentarLineaActual();
                } else {
                    editor.replaceSelection("    ");
                }
                e.consume();
            }
        });

        // Al escribir '}' en una línea con solo sangría, reduce un nivel automáticamente.
        editor.addEventFilter(KeyEvent.KEY_TYPED, e -> {
            if ("}".equals(e.getCharacter()) && editor.getSelection().getLength() == 0) {
                int par = editor.getCurrentParagraph();
                int col = editor.getCaretColumn();
                String linea = editor.getParagraph(par).getText();
                String antes = linea.substring(0, Math.min(col, linea.length()));
                if (!antes.isEmpty() && antes.isBlank()) {
                    int quitar = antes.endsWith("\t") ? 1 : Math.min(4, antes.length());
                    int caret = editor.getCaretPosition();
                    editor.replaceText(caret - quitar, caret, "}");
                    e.consume();
                }
            }
        });

        panel.getChildren().addAll(crearBarraBusqueda(), editor);
        VBox.setVgrow(editor, Priority.ALWAYS);
        return panel;
    }

    // ─── Búsqueda en el editor ───
    /** Construye la barra desplegable de búsqueda incremental sobre el editor. */
    private HBox crearBarraBusqueda() {
        barraBusqueda = new HBox(8);
        barraBusqueda.getStyleClass().add("tm-find-bar");
        barraBusqueda.setAlignment(Pos.CENTER_LEFT);
        barraBusqueda.setVisible(false);
        barraBusqueda.setManaged(false);

        // Campo de búsqueda con atajos Esc y Enter
        Label etiqueta = new Label("BUSCAR");
        etiqueta.getStyleClass().add("tm-find-label");

        campoBusqueda = new TextField();
        campoBusqueda.getStyleClass().add("tm-find-field");
        campoBusqueda.setPromptText("Texto en el código");
        campoBusqueda.setPrefWidth(320);
        campoBusqueda.setMaxWidth(320);
        campoBusqueda.textProperty().addListener((obs, antes, ahora) ->
            actualizarContadorBusqueda());
        campoBusqueda.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                ocultarBusqueda();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                buscarSiguiente(!e.isShiftDown());
                e.consume();
            }
        });

        // Contador y botones de navegación
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        lblBusqueda = new Label();
        lblBusqueda.getStyleClass().add("tm-find-count");

        Button anterior = botonBarra("Anterior", "Shift+Enter", () -> buscarSiguiente(false));
        Button siguiente = botonBarra("Siguiente", "Enter", () -> buscarSiguiente(true));
        Button cerrar = botonBarra("Cerrar", "Esc", this::ocultarBusqueda);

        barraBusqueda.getChildren().addAll(etiqueta, campoBusqueda, spacer,
            lblBusqueda, anterior, siguiente, cerrar);
        return barraBusqueda;
    }

    /** Muestra la barra de búsqueda precargando la selección actual si es de una sola línea. */
    private void mostrarBusqueda() {
        if (barraBusqueda == null) return;
        String seleccion = editor.getSelectedText();
        if (seleccion != null && !seleccion.isEmpty() && !seleccion.contains("\n")) {
            campoBusqueda.setText(seleccion);
        }
        barraBusqueda.setVisible(true);
        barraBusqueda.setManaged(true);
        campoBusqueda.requestFocus();
        campoBusqueda.selectAll();
        if (campoBusqueda.getText().isEmpty()) {
            lblBusqueda.setText("");
        } else {
            actualizarContadorBusqueda();
        }
    }

    /** Oculta la barra de búsqueda y devuelve el foco al editor. */
    private void ocultarBusqueda() {
        if (barraBusqueda == null) return;
        barraBusqueda.setVisible(false);
        barraBusqueda.setManaged(false);
        editor.requestFocus();
    }

    /** Actualiza el conteo de coincidencias y selecciona el primer resultado desde el cursor. */
    private void actualizarContadorBusqueda() {
        if (editor == null || campoBusqueda == null || lblBusqueda == null) return;
        String consulta = campoBusqueda.getText();
        if (consulta == null || consulta.isEmpty()) {
            lblBusqueda.setText("");
            return;
        }
        String texto = editor.getText();
        int total = contarCoincidencias(texto, consulta);
        if (total == 0) {
            lblBusqueda.setText("Sin coincidencias");
            return;
        }
        // Busca la primera coincidencia desde el cursor (con vuelta al inicio)
        int desde = Math.max(0, editor.getSelection().getStart());
        int pos = indiceDe(texto, consulta, desde, true);
        if (pos < 0) pos = indiceDe(texto, consulta, 0, true);
        editor.selectRange(pos, pos + consulta.length());
        editor.requestFollowCaret();
        lblBusqueda.setText((indiceCoincidencia(texto, consulta, pos) + 1)
            + " de " + total);
    }

    /** Navega a la coincidencia siguiente o anterior del texto buscado de forma circular. */
    private void buscarSiguiente(boolean adelante) {
        if (editor == null || campoBusqueda == null) return;
        String consulta = campoBusqueda.getText();
        if (consulta == null || consulta.isEmpty()) return;

        String texto = editor.getText();
        int total = contarCoincidencias(texto, consulta);
        if (total == 0) {
            lblBusqueda.setText("Sin coincidencias");
            return;
        }

        // Calcula la siguiente o anterior coincidencia de forma circular
        int pos;
        if (adelante) {
            int desde = editor.getSelection().getEnd();
            pos = indiceDe(texto, consulta, desde, true);
            if (pos < 0) pos = indiceDe(texto, consulta, 0, true);
        } else {
            int hasta = editor.getSelection().getStart();
            pos = indiceDe(texto, consulta, hasta, false);
            if (pos < 0) pos = indiceDe(texto, consulta, texto.length(), false);
        }
        editor.selectRange(pos, pos + consulta.length());
        editor.requestFollowCaret();
        lblBusqueda.setText((indiceCoincidencia(texto, consulta, pos) + 1)
            + " de " + total);
    }

    /** Busca la posición de una consulta sin distinguir mayúsculas hacia adelante o atrás. */
    private static int indiceDe(String texto, String consulta, int desde, boolean adelante) {
        String t = texto.toLowerCase();
        String q = consulta.toLowerCase();
        if (adelante) return t.indexOf(q, Math.max(0, desde));
        return t.lastIndexOf(q, Math.max(0, desde - 1));
    }

    /** Cuenta el total de apariciones no solapadas de una consulta en el texto. */
    private static int contarCoincidencias(String texto, String consulta) {
        if (texto == null || consulta == null || consulta.isEmpty()) return 0;
        String t = texto.toLowerCase();
        String q = consulta.toLowerCase();
        int total = 0;
        int i = t.indexOf(q);
        while (i >= 0) {
            total++;
            i = t.indexOf(q, i + q.length());
        }
        return total;
    }

    /** Calcula el índice base cero de la coincidencia ubicada en la posición dada. */
    private static int indiceCoincidencia(String texto, String consulta, int posicion) {
        String t = texto.toLowerCase();
        String q = consulta.toLowerCase();
        int indice = 0;
        int i = t.indexOf(q);
        while (i >= 0 && i < posicion) {
            indice++;
            i = t.indexOf(q, i + q.length());
        }
        return indice;
    }

    /** Configura el gutter de números de línea con resaltado de línea activa e indicadores de error. */
    private void configurarNumerosDeLinea() {
        IntFunction<Node> numerosBase = LineNumberFactory.get(editor);
        PseudoClass lineaActual = PseudoClass.getPseudoClass("current-line");
        var parrafoActual = editor.getCaretSelectionBind().paragraphIndexProperty();

        editor.setParagraphGraphicFactory(indice -> {
            Node nodo = numerosBase.apply(indice);
            if (nodo instanceof Label numero) {
                numero.getStyleClass().add("tm-line-number");
                Circle circulo = new Circle(3.0, Color.web("#f38ba8"));
                StackPane punto = new StackPane(circulo);
                // El punto conserva su ancho fijo y alterna opacidad para no desplazar el código.
                punto.setPadding(Insets.EMPTY);
                punto.setMinWidth(ANCHO_PUNTO);
                punto.setPrefWidth(ANCHO_PUNTO);
                punto.setMaxWidth(ANCHO_PUNTO);
                punto.setAlignment(Pos.CENTER);
                numero.setGraphic(punto);

                // Sincroniza estilos, color de error y tooltip de cada línea
                Runnable actualizar = () -> {
                    boolean activo = parrafoActual.getValue() == indice;
                    int linea = indice + 1;
                    boolean conError = lineasConError.contains(linea);
                    numero.pseudoClassStateChanged(lineaActual, activo);
                    if (conError && !activo) {
                        numero.setBackground(new Background(new BackgroundFill(
                            Color.web("rgba(243, 139, 168, 0.16)"),
                            CornerRadii.EMPTY, Insets.EMPTY)));
                    } else {
                        numero.setBackground(new Background(new BackgroundFill(
                            Color.web(activo ? "rgba(137, 180, 250, 0.22)"
                                : COLOR_GUTTER),
                            CornerRadii.EMPTY, Insets.EMPTY)));
                    }
                    numero.setTextFill(Color.web(conError ? "#f38ba8"
                        : (activo ? "#cdd6f4" : "#6c7086")));
                    numero.setStyle(conError ? "-fx-font-weight: bold;" : "");
                    punto.setOpacity(conError ? 1.0 : 0.0);
                    String detalle = mensajeErrorPorLinea.get(linea);
                    numero.setTooltip(conError && detalle != null
                        ? new Tooltip(detalle) : null);
                };
                parrafoActual.addListener((obs, anterior, nuevo) -> actualizar.run());
                actualizar.run();
            }
            return nodo;
        });
    }

    /** Actualiza los indicadores y tooltips de error en el gutter solo si hubo cambios. */
    private void actualizarIconosLinea(List<String> erroresLex, List<String> erroresSint,
                                       List<String> erroresSemanticos) {
        // Agrupa los mensajes de error por número de línea
        Set<Integer> nuevas = new HashSet<>();
        Map<Integer, String> mensajes = new HashMap<>();
        List<String> todos = new ArrayList<>();
        if (erroresLex != null) todos.addAll(erroresLex);
        if (erroresSint != null) todos.addAll(erroresSint);
        if (erroresSemanticos != null) todos.addAll(erroresSemanticos);
        for (String err : todos) {
            int linea = lineaDe(err);
            if (linea <= 0) continue;
            nuevas.add(linea);
            String limpio = limpiarMensaje(err);
            mensajes.merge(linea, limpio, (a, b) -> a.contains(b) ? a : a + "\n• " + b);
        }

        // Redibuja el gutter solo si cambiaron las líneas o tooltips
        if (nuevas.equals(lineasConError) && mensajes.equals(mensajeErrorPorLinea)) {
            return;
        }
        lineasConError.clear();
        lineasConError.addAll(nuevas);
        mensajeErrorPorLinea.clear();
        mensajeErrorPorLinea.putAll(mensajes);
        var fabrica = editor.getParagraphGraphicFactory();
        editor.setParagraphGraphicFactory(null);
        editor.setParagraphGraphicFactory(fabrica);
    }

    /** Construye el {@link TabPane} derecho con tokens, símbolos, AST, derivación, cuádruplos y objeto. */
    private TabPane crearPanelInfo() {
        // Pestaña de tokens
        tokenTable = new TableView<>(tokenData);
        tokenTable.setPlaceholder(placeholder("Sin tokens"));
        tokenTable.setStyle("-fx-control-inner-background: #1e1e2e;"
            + " -fx-table-cell-border-color: #313244;"
            + " -fx-text-fill: #cdd6f4;"
            + " -fx-font-family: 'Consolas', monospace;"
            + " -fx-font-size: 11px;");

        TableColumn<TokenInfo, String> colTipo = new TableColumn<>("Tipo");
        colTipo.setCellValueFactory(new PropertyValueFactory<>("tipo"));
        colTipo.setPrefWidth(130);
        colTipo.setCellFactory(col -> new TableCell<TokenInfo, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setTextFill(empty ? Color.TRANSPARENT : Color.web(colorParaToken(item)));
            }
        });

        TableColumn<TokenInfo, String> colLexema = new TableColumn<>("Lexema");
        colLexema.setCellValueFactory(new PropertyValueFactory<>("lexema"));
        colLexema.setPrefWidth(130);
        colLexema.setCellFactory(col -> new TableCell<TokenInfo, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setTextFill(Color.TRANSPARENT);
                } else {
                    String tipo = getTableView().getItems().get(getIndex()).tipoProperty().get();
                    setTextFill(Color.web(colorParaToken(tipo)));
                }
            }
        });

        TableColumn<TokenInfo, Number> colLinea = new TableColumn<>("Línea");
        colLinea.setCellValueFactory(new PropertyValueFactory<>("linea"));
        colLinea.setPrefWidth(55);
        colLinea.setStyle("-fx-alignment: CENTER-RIGHT;");

        tokenTable.getColumns().setAll(List.of(colTipo, colLexema, colLinea));
        tokenTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tokenTable.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                TokenInfo sel = tokenTable.getSelectionModel().getSelectedItem();
                if (sel != null) irALinea(sel.lineaProperty().get());
            }
        });
        tokenTable.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                TokenInfo sel = tokenTable.getSelectionModel().getSelectedItem();
                if (sel != null) irALinea(sel.lineaProperty().get());
            }
        });

        // Pestaña de tabla de símbolos
        tablaSimbolos = new TableView<>(simbolosData);
        tablaSimbolos.setPlaceholder(placeholder("Sin símbolos"));
        tablaSimbolos.setStyle("-fx-control-inner-background: #1e1e2e;"
            + " -fx-table-cell-border-color: #313244;"
            + " -fx-text-fill: #cdd6f4;"
            + " -fx-font-family: 'Consolas', monospace;"
            + " -fx-font-size: 11px;");

        TableColumn<InfoSimbolo, String> colSimbNombre = new TableColumn<>("Nombre");
        colSimbNombre.setCellValueFactory(new PropertyValueFactory<>("nombre"));
        colSimbNombre.setPrefWidth(96);

        TableColumn<InfoSimbolo, String> colSimbClase = new TableColumn<>("Clase");
        colSimbClase.setCellValueFactory(new PropertyValueFactory<>("clase"));
        colSimbClase.setPrefWidth(60);

        TableColumn<InfoSimbolo, String> colSimbTipo = new TableColumn<>("Tipo");
        colSimbTipo.setCellValueFactory(new PropertyValueFactory<>("tipo"));
        colSimbTipo.setPrefWidth(80);
        colSimbTipo.setCellFactory(col -> celdaTextoOpcional());

        TableColumn<InfoSimbolo, String> colSimbUnidad = new TableColumn<>("Unidad");
        colSimbUnidad.setCellValueFactory(new PropertyValueFactory<>("unidad"));
        colSimbUnidad.setPrefWidth(54);
        colSimbUnidad.setCellFactory(col -> celdaTextoOpcional());

        TableColumn<InfoSimbolo, Number> colSimbLinea = new TableColumn<>("Línea");
        colSimbLinea.setCellValueFactory(new PropertyValueFactory<>("linea"));
        colSimbLinea.setPrefWidth(48);
        colSimbLinea.setMinWidth(48);
        colSimbLinea.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<InfoSimbolo, String> colSimbValor = new TableColumn<>("Valor");
        colSimbValor.setCellValueFactory(new PropertyValueFactory<>("valor"));
        colSimbValor.setPrefWidth(52);
        colSimbValor.setCellFactory(col -> celdaTextoOpcional());

        tablaSimbolos.getColumns().setAll(List.of(colSimbNombre, colSimbClase,
            colSimbTipo, colSimbUnidad, colSimbValor, colSimbLinea));
        tablaSimbolos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaSimbolos.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                InfoSimbolo sel = tablaSimbolos.getSelectionModel().getSelectedItem();
                if (sel != null) irALinea(sel.lineaProperty().get());
            }
        });
        tablaSimbolos.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                InfoSimbolo sel = tablaSimbolos.getSelectionModel().getSelectedItem();
                if (sel != null) irALinea(sel.lineaProperty().get());
            }
        });

        // Pestaña del AST
        astTree = new TreeView<>();
        astTree.setStyle("-fx-control-inner-background: #1e1e2e;"
            + " -fx-text-fill: #cdd6f4;"
            + " -fx-font-family: 'Consolas', monospace;"
            + " -fx-font-size: 11px;"
            + " -fx-accent: #45475a;");
        astTree.setShowRoot(false);
        astTree.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                TreeItem<String> sel = astTree.getSelectionModel().getSelectedItem();
                Integer ln = sel == null ? null : lineaPorItemAST.get(sel);
                if (ln != null && ln > 0) irALinea(ln);
            }
        });
        astTree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                TreeItem<String> sel = astTree.getSelectionModel().getSelectedItem();
                Integer ln = sel == null ? null : lineaPorItemAST.get(sel);
                if (ln != null && ln > 0) irALinea(ln);
            }
        });

        astEmpty = new Label("El AST aparece cuando el código compila");
        astEmpty.getStyleClass().add("tm-empty");
        astEmpty.setMouseTransparent(true);
        astContenedor = new StackPane(astTree, astEmpty);
        StackPane.setAlignment(astEmpty, Pos.CENTER);

        // Pestañas de derivación, cuádruplos y optimización
        crearPanelDerivacion();

        tablaCuadruplos = crearTablaCuadruplos(
            cuadruplosData, "Los cuádruplos se generan cuando el código compila");

        tablaOptimizados = crearTablaCuadruplos(
            optimizadosData, "El código optimizado se genera cuando el código compila");

        lblOptCuadruplos = new Label();
        lblOptCuadruplos.getStyleClass().add("tm-opt-metrica-principal");
        lblOptReduccion = new Label();
        lblOptReduccion.getStyleClass().add("tm-opt-badge-ok");
        lblOptTemporales = new Label();
        lblOptTemporales.getStyleClass().add("tm-opt-metrica");
        lblOptSaltos = new Label();
        lblOptSaltos.getStyleClass().add("tm-opt-metrica");

        Label sep1 = new Label("·");
        sep1.getStyleClass().add("tm-opt-sep");
        Label sep2 = new Label("·");
        sep2.getStyleClass().add("tm-opt-sep");

        FlowPane filaMetricas = new FlowPane(8, 4,
            lblOptCuadruplos, lblOptReduccion, sep1, lblOptTemporales, sep2, lblOptSaltos);
        filaMetricas.setAlignment(Pos.CENTER_LEFT);

        chipsTecnicasOpt = new FlowPane(6, 4);
        chipsTecnicasOpt.setAlignment(Pos.CENTER_LEFT);

        panelResumenOpt = new VBox(6, filaMetricas, chipsTecnicasOpt);
        panelResumenOpt.getStyleClass().add("tm-opt-resumen");
        panelResumenOpt.setVisible(false);
        panelResumenOpt.setManaged(false);

        VBox contenedorOptimizado = new VBox(panelResumenOpt, tablaOptimizados);
        VBox.setVgrow(tablaOptimizados, Priority.ALWAYS);

        // Pestaña de código objeto y ensamblado del TabPane
        lblRutaObjeto = new Label("Guarda el archivo y pulsa «Generar Objeto» (F7) para crear el .asm de código objeto.");
        lblRutaObjeto.getStyleClass().add("tm-opt-metrica");
        lblRutaObjeto.setWrapText(true);
        HBox barraObjeto = new HBox(lblRutaObjeto);
        barraObjeto.getStyleClass().add("tm-opt-resumen");

        areaCodigoObjeto = new TextArea();
        areaCodigoObjeto.setEditable(false);
        areaCodigoObjeto.getStyleClass().add("tm-objeto-area");
        VBox contenedorObjeto = new VBox(barraObjeto, areaCodigoObjeto);
        VBox.setVgrow(areaCodigoObjeto, Priority.ALWAYS);
        tabCodigoObjeto = new Tab("OBJETO", envolver(contenedorObjeto));

        panelPestanas = new TabPane(
            new Tab("TOKENS", envolver(tokenTable)),
            new Tab("SÍMBOLOS", envolver(tablaSimbolos)),
            new Tab("AST", envolver(astContenedor)),
            new Tab("DERIVACIÓN", envolver(derivacionPanel)),
            new Tab("CUÁDRUPLOS", envolver(tablaCuadruplos)),
            new Tab("OPTIMIZADO", envolver(contenedorOptimizado)),
            tabCodigoObjeto
        );
        panelPestanas.getStyleClass().add("tm-tab-pane");
        panelPestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        return panelPestanas;
    }

    /** Crea una tabla configurada para mostrar instrucciones de {@link Cuadruplo} con estilos por columna. */
    private TableView<Cuadruplo> crearTablaCuadruplos(
            ObservableList<Cuadruplo> datos, String textoVacio) {
        TableView<Cuadruplo> tabla = new TableView<>(datos);
        tabla.setPlaceholder(placeholder(textoVacio));
        tabla.setStyle("-fx-control-inner-background: #1e1e2e;"
            + " -fx-table-cell-border-color: #313244;"
            + " -fx-text-fill: #cdd6f4;"
            + " -fx-font-family: 'Consolas', monospace;"
            + " -fx-font-size: 11px;");

        // Columnas de índice y operador con estilo por categoría
        TableColumn<Cuadruplo, Number> colCuadIndice = new TableColumn<>("#");
        colCuadIndice.setCellValueFactory(
            cd -> new ReadOnlyIntegerWrapper(cd.getValue().indice));
        colCuadIndice.setPrefWidth(38);
        colCuadIndice.setMinWidth(34);
        colCuadIndice.setStyle("-fx-alignment: CENTER-RIGHT; -fx-padding: 0 8 0 4;");
        colCuadIndice.setCellFactory(col -> new TableCell<Cuadruplo, Number>() {
            { getStyleClass().add("tm-cuad-idx"); }
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : String.valueOf(item.intValue()));
            }
        });

        TableColumn<Cuadruplo, String> colCuadOp = new TableColumn<>("Op");
        colCuadOp.setCellValueFactory(
            cd -> new ReadOnlyStringWrapper(cd.getValue().getOp()));
        colCuadOp.setPrefWidth(76);
        colCuadOp.setMinWidth(68);
        colCuadOp.setStyle("-fx-padding: 0 4 0 6;");
        colCuadOp.setCellFactory(col -> new TableCell<Cuadruplo, String>() {
            private String claseActual = null;
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                String nuevaClase = null;
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item);
                    nuevaClase = switch (item) {
                        case "JF", "JT", "GOTO" -> "tm-cuad-op-ctrl";
                        case "LABEL" -> "tm-cuad-op-lbl";
                        case "=" -> "tm-cuad-op-asig";
                        case "+", "-", "*", "/", ">", "<", ">=", "<=", "==", "!=",
                             "AND", "OR", "NOT", "NEG" -> "tm-cuad-op-arit";
                        default -> "tm-cuad-op-fn";
                    };
                }
                if (!Objects.equals(claseActual, nuevaClase)) {
                    if (claseActual != null) getStyleClass().remove(claseActual);
                    if (nuevaClase != null) getStyleClass().add(nuevaClase);
                    claseActual = nuevaClase;
                }
            }
        });

        // Columnas de operandos y resultado con resaltado semántico
        TableColumn<Cuadruplo, String> colCuadArg1 = new TableColumn<>("Arg1");
        colCuadArg1.setCellValueFactory(
            cd -> new ReadOnlyStringWrapper(cd.getValue().getArg1()));
        colCuadArg1.setPrefWidth(82);
        colCuadArg1.setCellFactory(col -> celdaTextoOpcional());

        TableColumn<Cuadruplo, String> colCuadArg2 = new TableColumn<>("Arg2");
        colCuadArg2.setCellValueFactory(
            cd -> new ReadOnlyStringWrapper(cd.getValue().getArg2()));
        colCuadArg2.setPrefWidth(78);
        colCuadArg2.setCellFactory(col -> celdaTextoOpcional());

        TableColumn<Cuadruplo, String> colCuadResultado = new TableColumn<>("Resultado");
        colCuadResultado.setCellValueFactory(
            cd -> new ReadOnlyStringWrapper(cd.getValue().getResultado()));
        colCuadResultado.setPrefWidth(92);
        colCuadResultado.setCellFactory(col -> new TableCell<Cuadruplo, String>() {
            private String claseActual = null;
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                String nuevaClase = null;
                if (empty || item == null) {
                    setText(null);
                } else {
                    boolean vacio = "—".equals(item) || "-".equals(item);
                    setText(vacio ? "—" : item);
                    if (vacio) {
                        nuevaClase = "tm-cuad-muted";
                    } else if ("FIN".equals(item) || item.matches("L\\d+")) {
                        nuevaClase = "tm-cuad-res-lbl";
                    } else if (item.matches("t\\d+")) {
                        nuevaClase = "tm-cuad-res-tmp";
                    } else if ("estado".equals(item)) {
                        nuevaClase = "tm-cuad-res-est";
                    }
                }
                if (!Objects.equals(claseActual, nuevaClase)) {
                    if (claseActual != null) getStyleClass().remove(claseActual);
                    if (nuevaClase != null) getStyleClass().add(nuevaClase);
                    claseActual = nuevaClase;
                }
            }
        });

        // Columna de línea fuente y navegación al editor
        TableColumn<Cuadruplo, Number> colCuadLinea = new TableColumn<>("Ln");
        colCuadLinea.setCellValueFactory(
            cd -> new ReadOnlyIntegerWrapper(cd.getValue().linea));
        colCuadLinea.setPrefWidth(42);
        colCuadLinea.setMinWidth(38);
        colCuadLinea.setStyle("-fx-alignment: CENTER-RIGHT;");
        colCuadLinea.setCellFactory(col -> new TableCell<Cuadruplo, Number>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                int linea = item.intValue();
                setText(linea > 0 ? String.valueOf(linea) : "—");
                setTextFill(Color.web(linea > 0 ? "#cdd6f4" : "#6c7086"));
            }
        });

        tabla.getColumns().setAll(List.of(colCuadIndice, colCuadOp, colCuadArg1,
            colCuadArg2, colCuadResultado, colCuadLinea));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tabla.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                Cuadruplo sel = tabla.getSelectionModel().getSelectedItem();
                if (sel != null && sel.linea > 0) irALinea(sel.linea);
            }
        });
        tabla.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                Cuadruplo sel = tabla.getSelectionModel().getSelectedItem();
                if (sel != null && sel.linea > 0) irALinea(sel.linea);
            }
        });
        return tabla;
    }

    /** Devuelve una celda de tabla que atenúa valores vacíos o guiones opcionales. */
    private static <T> TableCell<T, String> celdaTextoOpcional() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                boolean vacio = "—".equals(item) || "-".equals(item);
                setText(vacio ? "—" : item);
                setTextFill(Color.web(vacio ? "#6c7086" : "#cdd6f4"));
            }
        };
    }

    /** Envuelve un panel en un {@link VBox} estilizado que crece para llenar su pestaña. */
    private VBox envolver(Region contenido) {
        VBox caja = new VBox(contenido);
        caja.getStyleClass().add("tm-panel-tab");
        VBox.setVgrow(contenido, Priority.ALWAYS);
        return caja;
    }

    /** Construye el panel inferior de problemas con filtros por fase y lista de {@link ErrorItem}. */
    private VBox crearPanelErrores() {
        problemasPanel = new VBox(0);
        problemasPanel.getStyleClass().add("tm-problems");
        problemasPanel.setMinHeight(34);

        // Cabecera con contador y filtros por fase
        problemasTitulo = new Label("PROBLEMAS");
        problemasTitulo.getStyleClass().add("tm-problems-title");

        problemasCount = new Label("0");
        problemasCount.getStyleClass().add("tm-problems-count");

        filtroLex = chip("LÉXICO");
        filtroSint = chip("SINTÁCTICO");
        filtroSem = chip("SEMÁNTICO");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label ayuda = new Label("Doble clic en un problema para ir a la línea");
        ayuda.getStyleClass().add("tm-problems-hint");

        HBox cabecera = new HBox(8, problemasTitulo, problemasCount,
            filtroLex, filtroSint, filtroSem, spacer, ayuda);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        cabecera.getStyleClass().add("tm-problems-header");

        // Lista de problemas con navegación al editor
        errorList = new ListView<>(erroresData);
        errorList.getStyleClass().add("tm-error-list");
        errorEmpty = placeholder("Sin problemas");
        errorList.setPlaceholder(errorEmpty);
        errorList.setCellFactory(lv -> celdaError());
        errorList.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) irAlSeleccionado();
        });
        errorList.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) irAlSeleccionado();
        });
        VBox.setVgrow(errorList, Priority.ALWAYS);

        problemasPanel.getChildren().addAll(cabecera, errorList);
        return problemasPanel;
    }

    /** Crea un botón chip de filtro que reaplica el filtrado de errores al cambiar de estado. */
    private ToggleButton chip(String texto) {
        ToggleButton chip = new ToggleButton(texto);
        chip.getStyleClass().add("tm-chip");
        chip.setSelected(true);
        chip.setFocusTraversable(false);
        chip.selectedProperty().addListener((obs, antes, ahora) -> aplicarFiltroErrores());
        return chip;
    }

    /** Crea una celda personalizada de {@link ListView} para renderizar cada {@link ErrorItem}. */
    private ListCell<ErrorItem> celdaError() {
        return new ListCell<>() {
            private final Label insignia = new Label();
            private final Label linea = new Label();
            private final Label mensaje = new Label();
            private final HBox caja = new HBox(10, insignia, linea, mensaje);

            {
                insignia.getStyleClass().add("tm-error-badge");
                insignia.setMinWidth(Region.USE_PREF_SIZE);
                insignia.setMaxWidth(Region.USE_PREF_SIZE);
                linea.getStyleClass().add("tm-error-line");
                linea.setMinWidth(Region.USE_PREF_SIZE);
                mensaje.getStyleClass().add("tm-error-message");
                mensaje.setWrapText(true);
                mensaje.setMinWidth(0);
                mensaje.setMaxWidth(Double.MAX_VALUE);
                caja.setAlignment(Pos.CENTER_LEFT);
                HBox.setHgrow(mensaje, Priority.ALWAYS);
                // Ancho 0: envuelve texto al ancho del ListView sin scroll horizontal.
                setPrefWidth(0);
                getStyleClass().add("tm-error-cell");
            }

            @Override
            protected void updateItem(ErrorItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                insignia.setText(item.fase);
                insignia.getStyleClass().removeAll("fase-lexico", "fase-sintactico",
                    "fase-semantico", "fase-sugerencia");
                insignia.getStyleClass().add(claseFase(item.fase));
                linea.setText(item.linea > 0 ? "L" + item.linea : "");
                mensaje.setText(item.mensaje);
                setGraphic(caja);
            }
        };
    }

    /** Mapea el nombre de una fase de compilación a su clase CSS de insignia. */
    private static String claseFase(String fase) {
        return switch (fase) {
            case "LÉXICO" -> "fase-lexico";
            case "SINTÁCTICO" -> "fase-sintactico";
            case "SEMÁNTICO" -> "fase-semantico";
            default -> "fase-sugerencia";
        };
    }

    /** Inicializa el contenedor vertical de la pestaña de derivación sintáctica. */
    private VBox crearPanelDerivacion() {
        derivacionPanel = new VBox(10);
        derivacionPanel.getStyleClass().add("tm-derivacion");
        derivacionPanel.setPadding(new Insets(12));
        return derivacionPanel;
    }

    /** Construye la barra de estado inferior con archivo, posición, tokens, errores y estado. */
    private HBox crearStatusBar() {
        HBox statusBar = new HBox(10);
        statusBar.getStyleClass().add("tm-status-bar");
        statusBar.setAlignment(Pos.CENTER_LEFT);

        lblArchivo = new Label("Sin archivo");
        lblArchivo.getStyleClass().addAll("tm-status-item", "tm-status-file");

        lblPosicion = new Label("Ln 1, Col 1");
        lblPosicion.getStyleClass().addAll("tm-status-item", "tm-status-mono");

        lblTokens = new Label("0 tokens");
        lblTokens.getStyleClass().addAll("tm-status-item", "tm-status-mono");

        lblErrores = new Label("Sin analizar");
        lblErrores.getStyleClass().addAll("tm-status-item", "tm-status-mono");

        lblEstado = new Label("LISTO");
        lblEstado.getStyleClass().addAll("tm-status-item", "tm-status-state");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        statusBar.getChildren().addAll(lblArchivo, divisorStatus(), spacer,
            lblPosicion, divisorStatus(), lblTokens, divisorStatus(),
            lblErrores, divisorStatus(), lblEstado);
        return statusBar;
    }

    /** Crea un separador visual vertical para la barra de estado. */
    private Region divisorStatus() {
        Region divisor = new Region();
        divisor.getStyleClass().add("tm-status-divider");
        return divisor;
    }

    // ─── Debounce y análisis en tiempo real ───
    /** Configura el temporizador debounce de 300 ms para disparar {@link #analizarCodigo()}. */
    private void configurarDebounce() {
        debounce = new PauseTransition(Duration.millis(300));
        debounce.setOnFinished(e -> analizarCodigo());
    }

    /** Muestra el indicador de análisis en curso en la barra de estado. */
    private void marcarAnalizando() {
        if (lblEstado == null) return;
        lblEstado.setText("ANALIZANDO…");
        marcarEstado(lblEstado, false);
        if (avisoAnalizado != null) avisoAnalizado.stop();
    }

    /** Programa la transición del indicador de estado de «ANALIZADO» a «OK» o «CON ERRORES». */
    private void programarFinAvisoAnalisis() {
        if (avisoAnalizado == null) {
            avisoAnalizado = new PauseTransition(Duration.seconds(1.6));
            avisoAnalizado.setOnFinished(e -> {
                if (lblEstado == null) return;
                lblEstado.setText(ultimoConErrores ? "CON ERRORES" : "OK");
                marcarEstado(lblEstado, ultimoConErrores);
            });
        }
        avisoAnalizado.playFromStart();
    }

    /** Ejecuta {@link Lexer}, {@link Parser}, {@link AnalizadorSemantico} y actualiza todas las vistas. */
    public void analizarCodigo() {
        marcarAnalizando();
        String codigo = editor.getText();

        // Análisis léxico y detección de palabras reservadas mal escritas
        Lexer lexer = new Lexer(codigo);
        List<Token> tokens;
        try {
            tokens = lexer.escanear();
        } catch (Exception e) {
            mostrarError("Error en análisis léxico: " + e.getMessage());
            return;
        }

        List<String> erroresLex = new ArrayList<>(lexer.getErroresLexicos());
        Map<String, String> erroresReservadas = detectarReservadasMalEscritas(tokens);
        erroresLex.addAll(erroresReservadas.values());

        // Análisis sintáctico y reclasificación de typos desde el contexto del parser
        Parser parser = new Parser(tokens);
        Programa programa = parser.parsear();
        List<String> erroresSint = parser.getErroresSintacticos();

        Map<String, String> erroresReservadasPost =
            detectarReservadasDesdeErrores(tokens, erroresSint);
        for (Map.Entry<String, String> entry : erroresReservadasPost.entrySet()) {
            if (!erroresReservadas.containsKey(entry.getKey())) {
                erroresReservadas.put(entry.getKey(), entry.getValue());
                erroresLex.add(entry.getValue());
            }
        }

        Map<String, List<String>> erroresIncluidos =
            detectarReservadaIncluida(tokens, erroresReservadas.keySet(),
                                      nombresDeclarados(programa));
        for (List<String> lista : erroresIncluidos.values()) {
            erroresLex.addAll(lista);
        }

        Set<String> lexemasLexicos = new HashSet<>(erroresReservadas.keySet());
        lexemasLexicos.addAll(erroresIncluidos.keySet());
        List<String> erroresSintParaUI = filtrarSintacticosDuplicados(erroresSint, lexemasLexicos, tokens);

        ultimoPrograma = programa;
        ultimoParser = parser;

        // Análisis semántico y tabla de símbolos (tras resolver tipos/unidades en calcular)
        List<String> erroresSemanticos;
        try {
            erroresSemanticos = new AnalizadorSemantico()
                .analizar(programa, tokens);
        } catch (Exception e) {
            erroresSemanticos = new ArrayList<>();
            mostrarError("Error en análisis semántico: " + e.getMessage());
        }
        construirTablaSimbolos(programa, tokens);

        // Actualización de estilos del editor, paneles de salida y barra de estado
        List<String> sugerenciasReservadas = Collections.emptyList();

        Set<String> lexemasConErrorLex = new HashSet<>(erroresReservadas.keySet());
        lexemasConErrorLex.addAll(erroresIncluidos.keySet());
        Set<String> clavesConError = extraerClavesSintacticas(erroresSint);
        clavesConError.addAll(extraerClavesSemanticas(erroresSemanticos));
        boolean[] charsConErrorLex = marcarCharsErrorLexico(codigo, lexer.getRangosErrorLexico());
        actualizarEstilosEditor(codigo, tokens, lexemasConErrorLex, clavesConError, charsConErrorLex);
        actualizarIconosLinea(erroresLex, erroresSintParaUI, erroresSemanticos);
        actualizarErrores(erroresLex, erroresSintParaUI, erroresSemanticos, sugerenciasReservadas);
        actualizarTokens(tokens);
        boolean codigoValido = erroresLex.isEmpty()
            && erroresSintParaUI.isEmpty()
            && erroresSemanticos.isEmpty();
        actualizarAST(codigoValido ? programa : null);
        actualizarCuadruplos(codigoValido ? programa : null);
        actualizarDerivacion(codigoValido ? programa : null,
            codigoValido ? parser : null);
        int tokensReales = 0;
        for (Token t : tokens) {
            if (t.tipo != TipoToken.EOF) tokensReales++;
        }
        actualizarStatus(tokensReales, erroresLex.size(), erroresSintParaUI.size(),
            erroresSemanticos.size() + sugerenciasReservadas.size());
    }

    // ─── Actualización de la UI ───

    /** Reconstruye la lista de {@link ErrorItem} y habilita o deshabilita los chips de filtro por fase. */
    private void actualizarErrores(List<String> erroresLex, List<String> erroresSint,
                                    List<String> erroresSemanticos, List<String> sugerencias) {
        erroresTodos.clear();
        agregarErrores(erroresLex, "LÉXICO");
        agregarErrores(sugerencias, "SUGERENCIA");
        agregarErrores(erroresSint, "SINTÁCTICO");
        agregarErrores(erroresSemanticos, "SEMÁNTICO");

        // Habilita los chips de filtro según las fases con errores
        int nLex = 0, nSint = 0, nSem = 0;
        for (ErrorItem item : erroresTodos) {
            switch (item.fase) {
                case "LÉXICO", "SUGERENCIA" -> nLex++;
                case "SINTÁCTICO" -> nSint++;
                case "SEMÁNTICO" -> nSem++;
                default -> { }
            }
        }
        filtroLex.setDisable(nLex == 0);
        filtroSint.setDisable(nSint == 0);
        filtroSem.setDisable(nSem == 0);

        aplicarFiltroErrores();
    }

    /** Convierte mensajes de error crudos en instancias de {@link ErrorItem} para la fase dada. */
    private void agregarErrores(List<String> mensajes, String fase) {
        if (mensajes == null) return;
        for (String mensaje : mensajes) {
            erroresTodos.add(new ErrorItem(fase, lineaDe(mensaje), limpiarMensaje(mensaje)));
        }
    }

    /** Extrae el número de línea reportado tras «en linea» en un mensaje de error. */
    private static int lineaDe(String mensaje) {
        if (mensaje == null) return 0;
        String lower = mensaje.toLowerCase();
        int idx = lower.indexOf("en linea ");
        if (idx < 0) return 0;
        int ini = idx + "en linea ".length();
        int fin = ini;
        while (fin < mensaje.length() && Character.isDigit(mensaje.charAt(fin))) fin++;
        if (fin == ini) return 0;
        try {
            return Integer.parseInt(mensaje.substring(ini, fin));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    /** Elimina el prefijo redundante de fase («Error ...:») de un mensaje de diagnóstico. */
    private static String limpiarMensaje(String mensaje) {
        if (mensaje == null) return "";
        int idx = mensaje.indexOf(": ");
        if (idx > 0 && idx < 80) {
            String prefijo = mensaje.substring(0, idx).toLowerCase();
            if (prefijo.contains("error") || prefijo.contains("sugerencia")) {
                return mensaje.substring(idx + 2).trim();
            }
        }
        return mensaje;
    }

    /** Indica si un {@link ErrorItem} debe mostrarse según los chips de filtro activos. */
    private boolean pasaFiltro(ErrorItem item) {
        return switch (item.fase) {
            case "LÉXICO", "SUGERENCIA" -> filtroLex.isSelected();
            case "SINTÁCTICO" -> filtroSint.isSelected();
            case "SEMÁNTICO" -> filtroSem.isSelected();
            default -> true;
        };
    }

    /** Aplica los filtros activos sobre la lista de errores y actualiza el contador del panel. */
    private void aplicarFiltroErrores() {
        if (errorList == null || filtroLex == null) return;

        List<ErrorItem> visibles = new ArrayList<>();
        for (ErrorItem item : erroresTodos) {
            if (pasaFiltro(item)) visibles.add(item);
        }
        erroresData.setAll(visibles);

        // Actualiza contadores, placeholder y visibilidad del panel
        int total = erroresTodos.size();
        int mostrados = visibles.size();
        problemasCount.setText(mostrados == total
            ? String.valueOf(total) : mostrados + " de " + total);
        if (errorEmpty != null) {
            errorEmpty.setText(total == 0
                ? "Sin problemas"
                : "Ningún problema coincide con los filtros");
        }

        problemasPanel.pseudoClassStateChanged(PseudoClass.getPseudoClass("ok"), total == 0);
        ajustarPanelProblemas(total > 0);
    }

    /** Expande o colapsa el panel de problemas al cambiar entre estado vacío y con errores. */
    private void ajustarPanelProblemas(boolean hay) {
        if (splitVertical == null || errorList == null) return;
        if (ultimoHayProblemas != null && ultimoHayProblemas == hay) return;
        ultimoHayProblemas = hay;

        errorList.setVisible(hay);
        errorList.setManaged(hay);
        problemasPanel.setMaxHeight(hay ? Double.MAX_VALUE : 34);

        // Recoloca el divisor tras el layout para expandir o colapsar el panel
        Platform.runLater(() -> {
            if (hay) {
                splitVertical.setDividerPositions(0.74);
                return;
            }
            double alto = splitVertical.getHeight();
            double franja = 34.0;
            splitVertical.setDividerPositions(alto > 0
                ? Math.max(0.5, 1 - franja / alto) : 0.96);
        });
    }

    /** Navega en el editor a la línea del {@link ErrorItem} seleccionado en la lista. */
    private void irAlSeleccionado() {
        ErrorItem item = errorList.getSelectionModel().getSelectedItem();
        if (item != null) irALinea(item.linea);
    }

    /** Posiciona el cursor en la línea indicada, la selecciona y devuelve el foco al editor. */
    private void irALinea(int linea) {
        if (linea <= 0) return;
        int indice = Math.max(0, Math.min(linea - 1, editor.getParagraphs().size() - 1));
        editor.moveTo(indice, 0);
        editor.selectParagraph();
        editor.requestFollowCaret();
        editor.requestFocus();
    }

    /** Da el foco a la lista de problemas seleccionando el primer elemento si está visible. */
    private void enfocarProblemas() {
        if (errorList == null || !errorList.isVisible()) return;
        if (errorList.getSelectionModel().isEmpty() && !erroresData.isEmpty()) {
            errorList.getSelectionModel().selectFirst();
        }
        errorList.requestFocus();
    }

    /** Llena la tabla observable de tokens con los {@link Token} escaneados excluyendo {@code EOF}. */
    private void actualizarTokens(List<Token> tokens) {
        tokenData.clear();
        for (Token t : tokens) {
            if (t.tipo == TipoToken.EOF) continue;
            tokenData.add(new TokenInfo(
                t.tipo.name(),
                t.lexema,
                t.linea
            ));
        }
    }

    // ─── Resaltado de sintaxis y marcas de error ───
    /** Aplica el resaltado sintáctico y marcas de error sobre el {@link CodeArea} usando {@link Token}. */
    private void actualizarEstilosEditor(String codigo, List<Token> tokens,
                                         Set<String> lexemasConErrorLex,
                                         Set<String> clavesSintacticas,
                                         boolean[] charsConErrorLex) {
        StyleSpansBuilder<Collection<String>> estilos = new StyleSpansBuilder<>();
        int cursor = 0;

        // Recorre tokens coloreando huecos, sintaxis y subrayados de error
        for (Token token : tokens) {
            if (token.tipo == TipoToken.EOF || token.lexema.isEmpty()) continue;

            int inicio = buscarInicioToken(codigo, token, cursor);
            if (inicio < cursor) inicio = codigo.indexOf(token.lexema, cursor);
            if (inicio < 0) continue;

            agregarEstilosDeTexto(codigo.substring(cursor, inicio), estilos,
                cursor, charsConErrorLex);
            String base = claseParaToken(token.tipo.name());
            boolean conError = (token.tipo == TipoToken.ID
                    && lexemasConErrorLex.contains(token.lexema.toLowerCase()))
                || clavesSintacticas.contains(token.linea + "\0" + token.lexema);
            if (conError) {
                estilos.add(new HashSet<>(Arrays.asList(base, "tm-error")), token.lexema.length());
            } else {
                estilos.add(Collections.singleton(base), token.lexema.length());
            }
            cursor = inicio + token.lexema.length();
        }
        agregarEstilosDeTexto(codigo.substring(Math.min(cursor, codigo.length())), estilos,
            Math.min(cursor, codigo.length()), charsConErrorLex);
        editor.setStyleSpans(0, estilos.create());
    }

    /** Marca en un arreglo booleano los índices de carácter cubiertos por errores léxicos. */
    private boolean[] marcarCharsErrorLexico(String codigo, List<int[]> rangos) {
        boolean[] marcado = new boolean[codigo.length()];
        if (rangos == null) return marcado;
        for (int[] r : rangos) {
            if (r == null || r.length < 2) continue;
            int desde = Math.max(0, r[0]);
            int hasta = Math.min(codigo.length(), r[1]);
            for (int i = desde; i < hasta; i++) marcado[i] = true;
        }
        return marcado;
    }

    /** Extrae claves {@code linea\0lexema} de errores sintácticos usando el token tras «pero se encontró». */
    private Set<String> extraerClavesSintacticas(List<String> erroresSint) {
        Set<String> claves = new HashSet<>();
        if (erroresSint == null) return claves;

        // Extrae número de línea y lexema entre comillas de cada mensaje sintáctico
        for (String err : erroresSint) {
            String lower = err.toLowerCase();
            if (!lower.contains("pero se encontr")) continue;
            int iniLinea = lower.indexOf("en linea ");
            if (iniLinea < 0) continue;
            int iniNum = iniLinea + "en linea ".length();
            int finNum = iniNum;
            while (finNum < err.length() && Character.isDigit(err.charAt(finNum))) finNum++;
            if (finNum == iniNum) continue;
            int linea;
            try {
                linea = Integer.parseInt(err.substring(iniNum, finNum));
            } catch (NumberFormatException ex) {
                continue;
            }
            int ultComilla = err.lastIndexOf('\'');
            int penComilla = ultComilla > 0 ? err.lastIndexOf('\'', ultComilla - 1) : -1;
            if (penComilla < 0 || ultComilla <= penComilla) continue;
            String lexema = err.substring(penComilla + 1, ultComilla);
            if (!lexema.isEmpty()) claves.add(linea + "\0" + lexema);
        }
        return claves;
    }

    /** Extrae claves {@code linea\0lexema} de los tokens citados en errores semánticos. */
    private Set<String> extraerClavesSemanticas(List<String> erroresSemanticos) {
        Set<String> claves = new HashSet<>();
        if (erroresSemanticos == null) return claves;

        // Extrae tokens citados entre comillas y marca '/' y '0' en división entre cero
        for (String err : erroresSemanticos) {
            int linea = lineaDe(err);
            if (linea <= 0) continue;
            int idx = 0;
            while (idx < err.length()) {
                int ini = err.indexOf('\'', idx);
                if (ini < 0) break;
                int fin = err.indexOf('\'', ini + 1);
                if (fin < 0) break;
                String citado = err.substring(ini + 1, fin);
                if (!citado.isEmpty() && !citado.contains(" ")) {
                    claves.add(linea + "\0" + citado);
                }
                idx = fin + 1;
            }
            if (err.toLowerCase().contains("division entre cero")) {
                claves.add(linea + "\0" + "/");
                claves.add(linea + "\0" + "0");
            }
        }
        return claves;
    }

    /** Agrega estilos de texto no tokenizado (espacios y comentarios) al {@link StyleSpansBuilder}. */
    private void agregarEstilosDeTexto(String texto,
                                       StyleSpansBuilder<Collection<String>> estilos,
                                       int offsetBase, boolean[] charsConErrorLex) {
        if (texto.isEmpty()) {
            estilos.add(Collections.emptyList(), 0);
            return;
        }
        agregarRegionConErrores(texto, 0, texto.length(), Collections.emptyList(),
            estilos, offsetBase, charsConErrorLex);
    }

    /** Divide una región de texto entre comentarios y espacios respetando marcas de error léxico. */
    private void agregarRegionConErrores(String texto, int desde, int hasta,
                                         Collection<String> base,
                                         StyleSpansBuilder<Collection<String>> estilos,
                                         int offsetBase, boolean[] charsConErrorLex) {
        int cursor = desde;
        while (cursor < hasta) {
            // Localiza el siguiente comentario de línea o bloque dentro del rango
            int linea = texto.indexOf("//", cursor);
            int bloque = texto.indexOf("/*", cursor);
            if ((linea < 0 || linea >= hasta) && (bloque < 0 || bloque >= hasta)) {
                emitirTramo(texto, cursor, hasta, base, estilos, offsetBase, charsConErrorLex);
                return;
            }
            int inicioComentario;
            boolean esLinea;
            if (linea < 0 || linea >= hasta) {
                inicioComentario = bloque;
                esLinea = false;
            } else if (bloque < 0 || bloque >= hasta || linea < bloque) {
                inicioComentario = linea;
                esLinea = true;
            } else {
                inicioComentario = bloque;
                esLinea = false;
            }
            if (inicioComentario > cursor) {
                emitirTramo(texto, cursor, inicioComentario, base, estilos, offsetBase, charsConErrorLex);
            }

            // Determina el cierre del comentario y lo emite con estilo tm-comment
            int fin;
            if (esLinea) {
                fin = texto.indexOf('\n', inicioComentario);
                if (fin < 0 || fin > hasta) fin = hasta;
            } else {
                fin = texto.indexOf("*/", inicioComentario + 2);
                fin = (fin < 0 || fin + 2 > hasta) ? hasta : fin + 2;
            }
            emitirTramo(texto, inicioComentario, fin, Collections.singleton("tm-comment"),
                estilos, offsetBase, charsConErrorLex);
            cursor = fin;
        }
    }

    /** Emite tramos contiguos al {@link StyleSpansBuilder} combinando estilo base y {@code tm-error}. */
    private void emitirTramo(String texto, int desde, int hasta, Collection<String> base,
                             StyleSpansBuilder<Collection<String>> estilos,
                             int offsetBase, boolean[] charsConErrorLex) {
        // Agrupa caracteres consecutivos con el mismo estado de error léxico
        int i = desde;
        while (i < hasta) {
            boolean conError = tieneErrorLex(offsetBase + i, charsConErrorLex);
            int j = i + 1;
            while (j < hasta && tieneErrorLex(offsetBase + j, charsConErrorLex) == conError) j++;
            if (conError) {
                HashSet<String> clases = new HashSet<>(base);
                clases.add("tm-error");
                estilos.add(clases, j - i);
            } else if (base.isEmpty()) {
                estilos.add(Collections.emptyList(), j - i);
            } else {
                estilos.add(base, j - i);
            }
            i = j;
        }
    }

    /** Verifica si el carácter en el desplazamiento dado pertenece a un rango de error léxico. */
    private boolean tieneErrorLex(int offset, boolean[] charsConErrorLex) {
        return charsConErrorLex != null && offset >= 0
            && offset < charsConErrorLex.length && charsConErrorLex[offset];
    }

    /** Localiza el índice inicial de un {@link Token} en el código fuente a partir de línea y columna. */
    private int buscarInicioToken(String codigo, Token token, int desde) {
        int linea = 1;
        int inicioLinea = 0;
        for (int i = 0; i < codigo.length() && linea < token.linea; i++) {
            if (codigo.charAt(i) == '\n') {
                linea++;
                inicioLinea = i + 1;
            }
        }

        int candidato = inicioLinea + Math.max(0, token.columna - 1);
        if (candidato >= desde
                && candidato + token.lexema.length() <= codigo.length()
                && codigo.startsWith(token.lexema, candidato)) {
            return candidato;
        }
        return codigo.indexOf(token.lexema, desde);
    }

    /** Devuelve el color hexadecimal usado en la tabla de tokens para un tipo dado. */
    private String colorParaToken(String tipo) {
        if (tipo == null) return "#cdd6f4";
        if (tipo.equals("ID")) return "#89dceb";
        if (tipo.equals("NUMERO")) return "#fab387";
        if (tipo.equals("ESTADO_SISTEMA")) return "#f38ba8";
        if (tipo.equals("SI") || tipo.equals("ENTONCES")
                || tipo.equals("SINO") || tipo.equals("ESTADO")) {
            return "#f38ba8";
        }
        if (tipo.equals("MAYOR") || tipo.equals("MENOR")
                || tipo.equals("IGUAL_IGUAL") || tipo.equals("MAYOR_IGUAL")
                || tipo.equals("MENOR_IGUAL") || tipo.equals("DIFERENTE")
                || tipo.equals("MAS") || tipo.equals("MENOS")
                || tipo.equals("POR") || tipo.equals("DIV")
                || tipo.equals("ASIGNACION")) {
            return "#f9e2af";
        }
        if (tipo.equals("PUNTO_COMA") || tipo.equals("DOS_PUNTOS")
                || tipo.equals("COMA") || tipo.equals("PAREN_IZQ")
                || tipo.equals("PAREN_DER")) {
            return "#a6e3a1";
        }
        return "#cba6f7";
    }

    /** Devuelve la clase CSS de resaltado del editor correspondiente a un tipo de token. */
    private String claseParaToken(String tipo) {
        if ("ID".equals(tipo)) return "tm-identifier";
        if ("NUMERO".equals(tipo)) return "tm-number";
        if ("ESTADO_SISTEMA".equals(tipo)) return "tm-state";
        if (tipo.equals("SI") || tipo.equals("ENTONCES")
                || tipo.equals("SINO") || tipo.equals("DEFECTO")
                || tipo.equals("ESTADO")) {
            return "tm-control";
        }
        if (tipo.equals("MAYOR") || tipo.equals("MENOR")
                || tipo.equals("IGUAL_IGUAL") || tipo.equals("MAYOR_IGUAL")
                || tipo.equals("MENOR_IGUAL") || tipo.equals("DIFERENTE")
                || tipo.equals("MAS") || tipo.equals("MENOS")
                || tipo.equals("POR") || tipo.equals("DIV")
                || tipo.equals("ASIGNACION")) {
            return "tm-operator";
        }
        if (tipo.equals("PUNTO_COMA") || tipo.equals("DOS_PUNTOS")
                || tipo.equals("COMA") || tipo.equals("PAREN_IZQ")
                || tipo.equals("PAREN_DER") || tipo.equals("LLAVE_IZQ")
                || tipo.equals("LLAVE_DER")) {
            return "tm-delimiter";
        }
        return "tm-keyword";
    }

    // ─── Cuádruplos, optimización y código objeto ───
    /** Invoca {@link GeneradorCuadruplos} y {@link OptimizadorCuadruplos} para poblar sus tablas. */
    private void actualizarCuadruplos(Programa programa) {
        if (programa == null) {
            ultimoCodigoValido = false;
            ultimaOptimizacion = null;
            cuadruplosData.clear();
            tablaCuadruplos.setPlaceholder(placeholder("Los cuádruplos se generan cuando el código compila"));
            limpiarOptimizacion("El código optimizado se genera cuando el código compila");
            return;
        }
        try {
            // Genera cuádruplos intermedios y ejecuta el optimizador
            TablaCuadruplos tabla = new GeneradorCuadruplos().generar(programa);
            cuadruplosData.setAll(tabla.cuadruplos());
            tablaCuadruplos.setPlaceholder(placeholder("Sin cuádruplos"));

            List<String> nombresUsuario = programa.simbolos.todos().stream()
                .map(Simbolo::nombre).toList();
            ResultadoOptimizacion opt = new OptimizadorCuadruplos()
                .optimizar(tabla, programa.actuadores, nombresUsuario);
            ultimaOptimizacion = opt;
            ultimoCodigoValido = true;
            optimizadosData.setAll(opt.optimizada.cuadruplos());
            tablaOptimizados.setPlaceholder(placeholder("Sin cuádruplos"));
            mostrarResumenOptimizacion(opt);
        } catch (RuntimeException e) {
            // En debounce no se abren diálogos modales; el fallo se muestra en el placeholder.
            ultimoCodigoValido = false;
            ultimaOptimizacion = null;
            cuadruplosData.clear();
            tablaCuadruplos.setPlaceholder(placeholder("No se pudieron generar los cuádruplos"));
            limpiarOptimizacion("No se pudo optimizar el código intermedio");
        }
    }

    /** Genera el archivo {@code .asm} con {@link GeneradorCodigoObjeto} en {@code codigo_objeto/} y lo muestra. */
    private void generarCodigoObjeto() {
        // Verifica precondiciones: archivo guardado, sin cambios y sin errores
        if (archivoActual == null || archivoActual.isBlank()) {
            mostrarAvisoObjeto("Archivo sin guardar",
                "Solo se puede generar código objeto de un archivo guardado.\n"
                + "Guarda primero el archivo con Ctrl+S.");
            return;
        }
        if (dirty) {
            mostrarAvisoObjeto("Cambios sin guardar",
                "El archivo tiene cambios pendientes.\n"
                + "Guárdalo primero con Ctrl+S antes de generar el código objeto.");
            return;
        }
        if (!ultimoCodigoValido || ultimoPrograma == null || ultimaOptimizacion == null) {
            mostrarAvisoObjeto("El código contiene errores",
                "Corrige los errores léxicos, sintácticos o semánticos antes de generar el código objeto.");
            return;
        }

        try {
            // Escribe el archivo .asm en codigo_objeto/ y actualiza la pestaña
            Path origen = Path.of(archivoActual);
            String nombreOriginal = origen.getFileName().toString();
            int punto = nombreOriginal.lastIndexOf('.');
            String base = punto > 0 ? nombreOriginal.substring(0, punto) : nombreOriginal;
            Path carpetaSalida = origen.getParent() != null
                ? origen.getParent().resolve("codigo_objeto")
                : Path.of("codigo_objeto");
            Files.createDirectories(carpetaSalida);
            Path archivoSalida = carpetaSalida.resolve(base + ".asm");

            String asm = new GeneradorCodigoObjeto().generar(
                ultimoPrograma, ultimaOptimizacion.optimizada, nombreOriginal);
            Files.writeString(archivoSalida, asm, StandardCharsets.UTF_8);

            areaCodigoObjeto.setText(asm);
            lblRutaObjeto.setText("Guardado en: " + archivoSalida.toAbsolutePath());
            if (panelPestanas != null && tabCodigoObjeto != null) {
                panelPestanas.getSelectionModel().select(tabCodigoObjeto);
            }

            // Muestra diálogo de confirmación con opción de abrir la carpeta
            Alert ok = new Alert(Alert.AlertType.INFORMATION);
            ok.setTitle("Código objeto generado");
            ok.setHeaderText("Archivo .asm generado correctamente (listo para SASM)");

            Label lblInfo = new Label("Ruta del archivo:");
            lblInfo.setStyle("-fx-text-fill: #a6adc8; -fx-font-size: 12px;");
            TextField campoRuta = new TextField(archivoSalida.toAbsolutePath().toString());
            campoRuta.setEditable(false);
            campoRuta.setPrefWidth(480);
            campoRuta.setStyle("-fx-background-color: #181825; -fx-text-fill: #cdd6f4;"
                + " -fx-font-family: 'Consolas', monospace; -fx-font-size: 12px;"
                + " -fx-border-color: #313244; -fx-border-radius: 4; -fx-background-radius: 4;");
            VBox contenido = new VBox(6, lblInfo, campoRuta);
            contenido.setPadding(new Insets(4, 0, 0, 0));
            ok.getDialogPane().setContent(contenido);
            ok.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);

            ButtonType btnAbrirCarpeta = new ButtonType("Abrir carpeta");
            ok.getButtonTypes().setAll(btnAbrirCarpeta, ButtonType.OK);
            estilizarDialogo(ok);
            Optional<ButtonType> resp = ok.showAndWait();
            if (resp.isPresent() && resp.get() == btnAbrirCarpeta) {
                try {
                    new ProcessBuilder("explorer.exe", "/select,",
                        archivoSalida.toAbsolutePath().toString()).start();
                } catch (IOException ignored) { }
            }
        } catch (IOException ex) {
            mostrarError("No se pudo escribir el archivo de código objeto:\n" + ex.getMessage());
        }
    }

    /** Muestra un diálogo de advertencia relacionado con la generación de código objeto. */
    private void mostrarAvisoObjeto(String titulo, String mensaje) {
        Alert aviso = new Alert(Alert.AlertType.WARNING);
        aviso.setTitle(titulo);
        aviso.setHeaderText(null);
        aviso.setContentText(mensaje);
        estilizarDialogo(aviso);
        aviso.showAndWait();
    }

    /** Limpia el visor de código objeto y restablece el mensaje guía de su cabecera. */
    private void limpiarCodigoObjeto() {
        if (areaCodigoObjeto != null) {
            areaCodigoObjeto.clear();
        }
        if (lblRutaObjeto != null) {
            lblRutaObjeto.setText("Guarda el archivo y pulsa «Generar Objeto» (F7) para crear el .asm de código objeto.");
        }
    }

    /** Limpia la tabla de cuádruplos optimizados y oculta el panel de resumen de métricas. */
    private void limpiarOptimizacion(String mensaje) {
        optimizadosData.clear();
        tablaOptimizados.setPlaceholder(placeholder(mensaje));
        panelResumenOpt.setVisible(false);
        panelResumenOpt.setManaged(false);
        chipsTecnicasOpt.getChildren().clear();
    }

    /** Actualiza métricas y chips de técnicas a partir de un {@link ResultadoOptimizacion}. */
    private void mostrarResumenOptimizacion(ResultadoOptimizacion opt) {
        if (opt.cuadruplosAntes == 0) {
            panelResumenOpt.setVisible(false);
            panelResumenOpt.setManaged(false);
            return;
        }
        lblOptCuadruplos.setText(String.format(
            "Cuádruplos: %d → %d", opt.cuadruplosAntes, opt.cuadruplosDespues));
        double pct = opt.porcentajeReduccionCuadruplos();
        lblOptReduccion.setText(pct > 0.0
            ? String.format("-%.1f%%", pct)
            : "0%");
        lblOptTemporales.setText(String.format(
            "Temporales: %d → %d", opt.temporalesAntes, opt.temporalesDespues));
        lblOptSaltos.setText(String.format(
            "Saltos: %d → %d  ·  Etiquetas: %d → %d",
            opt.saltosAntes, opt.saltosDespues, opt.etiquetasAntes, opt.etiquetasDespues));

        // Renderiza los chips con el desglose de técnicas aplicadas
        chipsTecnicasOpt.getChildren().clear();
        Map<String, Integer> desglose = opt.desgloseTecnicas();
        if (desglose.isEmpty()) {
            Label sinCambios = new Label("Sin optimizaciones aplicables");
            sinCambios.getStyleClass().add("tm-opt-chip-muted");
            chipsTecnicasOpt.getChildren().add(sinCambios);
        } else {
            for (Map.Entry<String, Integer> e : desglose.entrySet()) {
                Label chip = new Label(e.getKey() + ": " + e.getValue());
                chip.getStyleClass().add("tm-opt-chip");
                chipsTecnicasOpt.getChildren().add(chip);
            }
        }
        panelResumenOpt.setVisible(true);
        panelResumenOpt.setManaged(true);
    }

    /** Crea una etiqueta de estado vacío reutilizable para tablas y listas. */
    private static Label placeholder(String texto) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add("tm-empty");
        return etiqueta;
    }

    // ─── AST y árbol de derivación ───
    /** Reconstruye el {@link TreeView} del AST a partir del {@link Programa} compilado. */
    private void actualizarAST(Programa programa) {
        lineaPorItemAST.clear();
        if (programa == null) {
            astTree.setRoot(null);
            astEmpty.setText("El AST se bloquea mientras haya errores");
            astEmpty.setVisible(true);
            return;
        }

        astEmpty.setVisible(false);

        TreeItem<String> raiz = new TreeItem<>("Programa");
        raiz.setExpanded(true);

        // Ramas de declaraciones: sensores, actuadores, muestreo, umbrales y estado inicial
        if (programa.sensoresDeclarados.isEmpty()) {
            raiz.getChildren().add(new TreeItem<>("Sensores: (ninguno)"));
        } else {
            TreeItem<String> sensores = new TreeItem<>(
                "Sensores (" + programa.sensoresDeclarados.size() + ")");
            sensores.setExpanded(true);
            for (Sensor s : programa.sensoresDeclarados) {
                String detalle = s.tipo() == null
                    ? s.nombre()
                    : s.nombre() + " : " + s.tipo().etiqueta()
                        + " (" + s.tipo().unidad() + ")";
                sensores.getChildren().add(nodoAST(detalle, s.linea()));
            }
            raiz.getChildren().add(sensores);
        }

        if (!programa.actuadores.isEmpty()) {
            TreeItem<String> acts = new TreeItem<>(
                "Actuadores (" + programa.actuadores.size() + ")");
            acts.setExpanded(true);
            for (String a : programa.actuadores) {
                Simbolo s = programa.simbolos.buscar(a);
                acts.getChildren().add(nodoAST(a, s != null ? s.linea() : 0));
            }
            raiz.getChildren().add(acts);
        }

        if (programa.muestreo != null) {
            raiz.getChildren().add(nodoAST(
                "Muestreo: " + programa.muestreo + " s", programa.lineaMuestreo));
        }

        if (programa.umbrales.isEmpty()) {
            raiz.getChildren().add(new TreeItem<>("Umbrales: (ninguno)"));
        } else {
            TreeItem<String> umbrales = new TreeItem<>(
                "Umbrales (" + programa.umbrales.size() + ")");
            umbrales.setExpanded(true);
            for (Map.Entry<String, Double> e : programa.umbrales.entrySet()) {
                Simbolo s = programa.simbolos.buscar(e.getKey());
                int ln = s != null ? s.linea() : 0;
                String tipoStr = (s != null && s.tipo() != null)
                    ? " : " + s.tipo().etiqueta() : "";
                String valStr = s != null ? s.valorTexto() : String.valueOf(e.getValue());
                String uniStr = (s != null && s.tipo() != null)
                    ? " " + s.tipo().unidad() : "";
                umbrales.getChildren().add(nodoAST(
                    e.getKey() + tipoStr + " = " + valStr + uniStr, ln));
            }
            raiz.getChildren().add(umbrales);
        }

        if (programa.estadoInicial != null) {
            raiz.getChildren().add(nodoAST(
                "Estado inicial: " + programa.estadoInicial.toUpperCase(),
                programa.lineaEstadoInicial));
        }

        // Rama de cálculos
        if (programa.calculos.isEmpty()) {
            raiz.getChildren().add(new TreeItem<>("Cálculos: (ninguno)"));
        } else {
            TreeItem<String> calculos = new TreeItem<>(
                "Cálculos (" + programa.calculos.size() + ")");
            calculos.setExpanded(true);
            for (Calculo c : programa.calculos) {
                Simbolo s = programa.simbolos.buscar(c.destino);
                String tipoDest = (s != null && s.tipo() != null)
                    ? " [" + s.tipo().etiqueta() + "]" : "";
                TreeItem<String> calcItem = nodoAST(
                    (c.esExpresion()
                        ? "CALCULAR (" + c.expresion + ") \u2192 " + c.destino
                        : "CALCULAR " + c.operacion.toUpperCase() + " \u2192 " + c.destino)
                        + tipoDest,
                    c.linea);
                for (Parametro p : c.parametros) {
                    calcItem.getChildren().add(nodoAST(
                        "  " + p.nombre.toUpperCase() + " = " + p.valor, c.linea));
                }
                String mem = c.memoria() == null ? null : c.memoria().toString();
                if (mem != null && !mem.equals("ninguna")) {
                    calcItem.getChildren().add(nodoAST("  memoria: " + mem, c.linea));
                }
                calculos.getChildren().add(calcItem);
            }
            raiz.getChildren().add(calculos);
        }

        // Ramas de reglas simples, flujo estructurado y estado por defecto
        if (programa.reglas.isEmpty()) {
            raiz.getChildren().add(new TreeItem<>("Reglas: (ninguna)"));
        } else {
            TreeItem<String> reglas = new TreeItem<>(
                "Reglas (" + programa.reglas.size() + ")");
            reglas.setExpanded(true);
            for (int i = 0; i < programa.reglas.size(); i++) {
                Regla r = programa.reglas.get(i);
                String condStr = condicionToString(r.condicion);
                TreeItem<String> regla = nodoAST(
                    "Regla " + (i + 1) + ": si " + condStr, r.linea);
                regla.setExpanded(true);
                regla.getChildren().add(nodoAST("\u2192 estado = " + r.estado, r.linea));
                if (r.tieneRamaSino()) {
                    regla.getChildren().add(nodoAST("\u2192 sino = " + r.estadoSino, r.linea));
                }
                reglas.getChildren().add(regla);
            }
            raiz.getChildren().add(reglas);
        }

        List<Sentencia> estructuradas = new ArrayList<>();
        for (Sentencia s : programa.sentencias) {
            if (s instanceof SiBloque || s instanceof AsignacionActuador) {
                estructuradas.add(s);
            }
        }
        if (!estructuradas.isEmpty()) {
            TreeItem<String> flujo = new TreeItem<>(
                "Flujo estructurado (" + estructuradas.size() + ")");
            flujo.setExpanded(true);
            for (Sentencia s : estructuradas) {
                flujo.getChildren().add(nodoSentenciaAST(s));
            }
            raiz.getChildren().add(flujo);
        }

        if (programa.estadoPorDefecto != null) {
            raiz.getChildren().add(nodoAST(
                "Por defecto: " + programa.estadoPorDefecto.toUpperCase(),
                programa.lineaEstadoPorDefecto));
        }

        astTree.setRoot(raiz);
    }

    /** Convierte recursivamente una {@link Sentencia} del AST en un nodo {@link TreeItem}. */
    private TreeItem<String> nodoSentenciaAST(Sentencia s) {
        // Bloque condicional con ramas entonces y sino
        if (s instanceof SiBloque sb) {
            TreeItem<String> item = nodoAST(
                "si " + condicionToString(sb.condicion), sb.linea);
            item.setExpanded(true);
            TreeItem<String> ent = nodoAST("entonces { ... }", sb.entonces.linea);
            ent.setExpanded(true);
            for (Sentencia hija : sb.entonces.sentencias) {
                ent.getChildren().add(nodoSentenciaAST(hija));
            }
            item.getChildren().add(ent);
            if (sb.sino != null) {
                if (sb.sino instanceof Bloque b) {
                    TreeItem<String> sn = nodoAST("sino { ... }", b.linea);
                    sn.setExpanded(true);
                    for (Sentencia hija : b.sentencias) {
                        sn.getChildren().add(nodoSentenciaAST(hija));
                    }
                    item.getChildren().add(sn);
                } else {
                    TreeItem<String> sn = nodoAST("sino ...", sb.sino.linea());
                    sn.setExpanded(true);
                    sn.getChildren().add(nodoSentenciaAST(sb.sino));
                    item.getChildren().add(sn);
                }
            }
            return item;
        }

        // Sentencias simples: estado, actuador, cálculo y regla
        if (s instanceof AsignacionEstado ae) {
            return nodoAST("estado = " + ae.estado.toUpperCase(), ae.linea);
        }
        if (s instanceof AsignacionActuador aa) {
            return nodoAST(aa.actuador + " = " + aa.expresion, aa.linea);
        }
        if (s instanceof Calculo c) {
            return nodoAST(
                (c.esExpresion()
                    ? "calcular(" + c.expresion + ") \u2192 " + c.destino
                    : "calcular " + c.operacion.toUpperCase() + " \u2192 " + c.destino),
                c.linea);
        }
        if (s instanceof Regla r) {
            return nodoAST("si " + condicionToString(r.condicion) + " \u2192 " + r.estado, r.linea);
        }
        return nodoAST(String.valueOf(s), s.linea());
    }

    /** Crea un nodo {@link TreeItem} del AST y registra su número de línea para navegación. */
    private TreeItem<String> nodoAST(String texto, int linea) {
        TreeItem<String> item = new TreeItem<>(texto);
        if (linea > 0) lineaPorItemAST.put(item, linea);
        return item;
    }

    /** Actualiza la vista previa textual del árbol de derivación usando {@link PanelDerivacion}. */
    private void actualizarDerivacion(Programa programa, Parser parser) {
        if (derivacionPanel == null) return;
        derivacionPanel.getChildren().clear();

        // Encabezado del panel y estado de disponibilidad del árbol
        boolean disponible = programa != null && parser != null
            && parser.arbolDerivacion != null;
        if (itemArbol != null) itemArbol.setDisable(!disponible);
        if (botonArbol != null) botonArbol.setDisable(!disponible);

        Label titulo = new Label("Árbol de derivación");
        titulo.getStyleClass().add("tm-panel-heading");

        Button abrir = new Button("Abrir vista completa");
        abrir.getStyleClass().addAll("tool-button", "tool-primary");
        abrir.setFocusTraversable(false);
        abrir.setOnAction(e -> abrirArbolDerivacion());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox header = new HBox(10, titulo, spacer, abrir);
        header.setAlignment(Pos.CENTER_LEFT);
        derivacionPanel.getChildren().add(header);

        if (!disponible) {
            abrir.setDisable(true);
            Label info = new Label("Corrige los errores del código para generar el árbol.");
            info.getStyleClass().add("tm-empty");
            info.setWrapText(true);
            derivacionPanel.getChildren().add(info);
            return;
        }

        // Genera la vista previa textual sin nodos sintéticos
        abrir.setDisable(false);
        NodoDerivacion limpio = PanelDerivacion.copiarSinSinteticos(parser.arbolDerivacion);
        TextArea arbolPreviewArea = new TextArea(arbolPreviewCompleto(limpio));
        arbolPreviewArea.setEditable(false);
        arbolPreviewArea.setWrapText(false);
        arbolPreviewArea.getStyleClass().add("tm-derivacion-preview");
        VBox.setVgrow(arbolPreviewArea, Priority.ALWAYS);
        derivacionPanel.getChildren().add(arbolPreviewArea);
    }

    /** Genera la representación textual completa de un árbol {@link NodoDerivacion}. */
    private String arbolPreviewCompleto(NodoDerivacion nodo) {
        if (nodo == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(nodo.valor).append("\n");
        for (int i = 0; i < nodo.hijos.size(); i++) {
            sb.append(arbolPreviewCompleto(nodo.hijos.get(i), "",
                i == nodo.hijos.size() - 1));
        }
        return sb.toString();
    }

    /** Formatea recursivamente una rama de {@link NodoDerivacion} con conectores Unicode. */
    private String arbolPreviewCompleto(NodoDerivacion nodo, String prefijo, boolean esUltimo) {
        StringBuilder sb = new StringBuilder();
        sb.append(prefijo);
        sb.append(esUltimo ? "\u2514\u2500\u2500 " : "\u251C\u2500\u2500 ");
        sb.append(nodo.valor).append("\n");

        String nuevoPrefijo = prefijo + (esUltimo ? "    " : "\u2502   ");

        for (int i = 0; i < nodo.hijos.size(); i++) {
            sb.append(arbolPreviewCompleto(nodo.hijos.get(i), nuevoPrefijo,
                i == nodo.hijos.size() - 1));
        }

        return sb.toString();
    }

    /** Abre la ventana gráfica de {@link PanelDerivacion} con el último árbol generado. */
    private void abrirArbolDerivacion() {
        if (ultimoParser == null || ultimoParser.arbolDerivacion == null) {
            mostrarError("No hay árbol de derivación disponible. Corrige los errores del código para generarlo.");
            return;
        }
        PanelDerivacion panel = new PanelDerivacion(ultimoParser.arbolDerivacion);
        panel.mostrarEnVentana(ventana());
    }

    /** Formatea una {@link Expresion} del AST como texto legible para la vista de árbol. */
    private String expresionToString(Expresion e) {
        if (e instanceof Numero n) return String.valueOf(n.valor);
        if (e instanceof Variable v) return v.nombre;
        if (e instanceof EstadoActual) return "estado";
        if (e instanceof LiteralEstado l) return l.nombre;
        if (e instanceof Binaria b) {
            return expresionToString(b.izquierda) + " "
                + b.operador + " " + expresionToString(b.derecha);
        }
        if (e instanceof Negacion n) return "-(" + expresionToString(n.expresion) + ")";
        if (e instanceof Abs a) return "abs(" + expresionToString(a.expresion) + ")";
        return "?";
    }

    /** Formatea una {@link Condicion} del AST como texto legible para la vista de árbol. */
    private String condicionToString(Condicion c) {
        if (c instanceof Comparacion comp) {
            return expresionToString(comp.izquierda) + " "
                + comp.operador + " " + expresionToString(comp.derecha);
        }
        return c == null ? "?" : c.toString();
    }

    /** Actualiza los contadores de tokens y errores en la barra de estado tras analizar. */
    private void actualizarStatus(int numTokens, int numErroresLex, int numErroresSint, int numErroresNoDecl) {
        int totalErrores = numErroresLex + numErroresSint + numErroresNoDecl;
        ultimoConErrores = totalErrores > 0;

        lblTokens.setText(numTokens + (numTokens == 1 ? " token" : " tokens"));
        lblErrores.setText(totalErrores == 0
            ? "Sin errores"
            : totalErrores + (totalErrores == 1 ? " error" : " errores"));
        lblEstado.setText("ANALIZADO");

        marcarEstado(lblErrores, totalErrores > 0);
        marcarEstado(lblEstado, totalErrores > 0);
        programarFinAvisoAnalisis();
    }

    /** Aplica o quita la clase CSS de error sobre una etiqueta de la barra de estado. */
    private static void marcarEstado(Label etiqueta, boolean conError) {
        etiqueta.getStyleClass().remove("tm-status-error");
        if (conError) etiqueta.getStyleClass().add("tm-status-error");
    }

    /** Calcula y muestra la línea y columna actuales del cursor en la barra de estado. */
    private void actualizarStatusCursor() {
        if (lblPosicion == null || editor == null) return;
        String texto = editor.getText();
        int pos = Math.min(Math.max(editor.getCaretPosition(), 0), texto.length());

        int linea = 1, columna = 1;
        for (int i = 0; i < pos; i++) {
            if (texto.charAt(i) == '\n') {
                linea++;
                columna = 1;
            } else {
                columna++;
            }
        }
        lblPosicion.setText("Ln " + linea + ", Col " + columna);
    }

    // ─── Tabla de símbolos y detección de reservadas mal escritas ───

    /** Llena la tabla observable de símbolos a partir de los {@link Simbolo} del {@link Programa}. */
    private void construirTablaSimbolos(Programa programa, List<Token> tokens) {
        simbolosData.clear();
        if (programa == null) return;

        for (Simbolo s : programa.simbolos.todos()) {
            simbolosData.add(new InfoSimbolo(
                s.nombre(),
                s.clase().name(),
                s.nombreTipo(),
                s.unidad(),
                s.valorTexto(),
                s.linea()));
        }
    }

    /** Recolecta todos los identificadores declarados en el {@link Programa}. */
    private static Set<String> nombresDeclarados(Programa programa) {
        Set<String> nombres = new HashSet<>();
        if (programa == null) return nombres;
        nombres.addAll(programa.sensores);
        nombres.addAll(programa.actuadores);
        nombres.addAll(programa.umbrales.keySet());
        for (Simbolo s : programa.simbolos.todos()) nombres.add(s.nombre());
        for (Calculo c : programa.calculos) {
            if (c.destino != null) nombres.add(c.destino);
        }
        return nombres;
    }

    /** Detecta identificadores no declarados que contienen o invierten una palabra reservada. */
    private Map<String, List<String>> detectarReservadaIncluida(
            List<Token> tokens, Set<String> lexemasYaReportados,
            Set<String> declarados) {
        Map<String, List<String>> errores = new LinkedHashMap<>();
        for (Token token : tokens) {
            if (token.tipo != TipoToken.ID) continue;
            String lower = token.lexema.toLowerCase();
            if (lexemasYaReportados != null && lexemasYaReportados.contains(lower)) continue;
            if (declarados != null && declarados.contains(lower)) continue;

            // Solo se evalúa el segmento antes de '_' para permitir sufijos como voltaje_prom.
            int corte = lower.indexOf('_');
            String base = corte >= 0 ? lower.substring(0, corte) : lower;

            String mejorReservada = null;
            String fragmentoHallado = null;
            boolean esReves = false;
            boolean conRelleno = false;
            boolean esIncompleta = false;

            String soloLetras = base.replaceAll("[^a-z]", "");

            // Busca reservadas completas (directas, invertidas o con relleno) y prefijos parciales
            for (String reservada : PALABRAS_RESERVADAS) {
                String r = reservada.toLowerCase();
                if (r.length() < 4) continue;
                if (base.contains(r)) {
                    if (mejorReservada == null || r.length() > mejorReservada.length()) {
                        mejorReservada = reservada;
                        fragmentoHallado = r;
                        esReves = false;
                        conRelleno = false;
                        esIncompleta = false;
                    }
                }
                String rev = new StringBuilder(r).reverse().toString();
                if (base.contains(rev)) {
                    if (mejorReservada == null || r.length() > mejorReservada.length()) {
                        mejorReservada = reservada;
                        fragmentoHallado = rev;
                        esReves = true;
                        conRelleno = false;
                        esIncompleta = false;
                    }
                }
                if (!soloLetras.equals(base)) {
                    if (soloLetras.contains(r)) {
                        if (mejorReservada == null || r.length() > mejorReservada.length()) {
                            mejorReservada = reservada;
                            fragmentoHallado = r;
                            esReves = false;
                            conRelleno = true;
                        }
                    }
                    if (soloLetras.contains(rev)) {
                        if (mejorReservada == null || r.length() > mejorReservada.length()) {
                            mejorReservada = reservada;
                            fragmentoHallado = rev;
                            esReves = true;
                            conRelleno = true;
                        }
                    }
                }

                if (mejorReservada == null || r.length() >= mejorReservada.length()) {
                    String prefijo = mayorPrefijoReservadaContenido(soloLetras, r);
                    String prefijoReves = mayorPrefijoReservadaContenido(soloLetras, rev);
                    if (prefijo != null && prefijo.length() < r.length()
                            && (fragmentoHallado == null || prefijo.length() > fragmentoHallado.length())) {
                        mejorReservada = reservada;
                        fragmentoHallado = prefijo;
                        esReves = false;
                        conRelleno = true;
                        esIncompleta = true;
                    }
                    if (prefijoReves != null && prefijoReves.length() < r.length()
                            && (fragmentoHallado == null || prefijoReves.length() > fragmentoHallado.length())) {
                        mejorReservada = reservada;
                        fragmentoHallado = prefijoReves;
                        esReves = true;
                        conRelleno = true;
                        esIncompleta = true;
                    }
                }
            }

            // Construye el mensaje diagnóstico según el tipo de coincidencia hallada
            if (mejorReservada != null) {
                String mensaje;
                if (esIncompleta && esReves) {
                    mensaje = "Error lexico en linea " + token.linea + ": La palabra '"
                        + token.lexema + "' contiene el fragmento '" + fragmentoHallado
                        + "' de la palabra reservada '" + mejorReservada + "' al revés."
                        + " \u00BFQuisiste decir '" + mejorReservada + "'?";
                } else if (esIncompleta) {
                    mensaje = "Error lexico en linea " + token.linea + ": La palabra '"
                        + token.lexema + "' contiene el fragmento '" + fragmentoHallado
                        + "' de la palabra reservada '" + mejorReservada + "'."
                        + " \u00BFQuisiste decir '" + mejorReservada + "'?";
                } else if (conRelleno && esReves) {
                    mensaje = "Error lexico en linea " + token.linea + ": La palabra '"
                        + token.lexema + "' contiene '" + fragmentoHallado
                        + "' (la palabra '" + mejorReservada + "' al rev\u00E9s)"
                        + " con caracteres en medio."
                        + " \u00BFQuisiste decir '" + mejorReservada + "'?";
                } else if (conRelleno) {
                    mensaje = "Error lexico en linea " + token.linea + ": La palabra '"
                        + token.lexema + "' contiene la palabra reservada '"
                        + fragmentoHallado + "' con caracteres en medio."
                        + " \u00BFQuisiste decir '" + mejorReservada + "'?";
                } else if (esReves) {
                    mensaje = "Error lexico en linea " + token.linea + ": La palabra '"
                        + token.lexema + "' contiene '" + fragmentoHallado
                        + "' (la palabra '" + mejorReservada + "' al rev\u00E9s)."
                        + " \u00BFQuisiste decir '" + mejorReservada + "'?";
                } else {
                    mensaje = "Error lexico en linea " + token.linea + ": La palabra '"
                        + token.lexema + "' contiene la palabra reservada '"
                        + fragmentoHallado + "'."
                        + " \u00BFQuisiste decir '" + mejorReservada + "'?";
                }
                errores.computeIfAbsent(lower, k -> new ArrayList<>()).add(mensaje);
            }
        }
        return errores;
    }

    /** Busca el prefijo más largo (mínimo 4 letras) de una palabra reservada contenido en el texto. */
    private String mayorPrefijoReservadaContenido(String texto, String reservada) {
        if (texto == null || reservada == null) return null;
        String lowerTexto = texto.toLowerCase();
        String lowerReservada = reservada.toLowerCase();
        int maximo = lowerReservada.length() - 1;
        for (int longitud = maximo; longitud >= 4; longitud--) {
            String prefijo = lowerReservada.substring(0, longitud);
            if (lowerTexto.contains(prefijo)) return prefijo;
        }
        return null;
    }

    /** Detecta identificadores que parecen palabras reservadas mal escritas según su contexto léxico. */
    private Map<String, String> detectarReservadasMalEscritas(List<Token> tokens) {
        Map<String, String> errores = new LinkedHashMap<>();

        // Evalúa cada identificador contra las reservadas válidas en su contexto
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.tipo != TipoToken.ID) continue;

            String[] candidatos = candidatosReservadosEnContexto(tokens, i);
            if (candidatos == null || candidatos.length == 0) continue;

            String sugerencia = buscarSugerenciaReservada(token.lexema.toLowerCase(), candidatos);
            if (sugerencia == null) {
                sugerencia = buscarReservadaIncompleta(token.lexema, candidatos);
            }
            if (sugerencia == null) {
                sugerencia = buscarReservadaEnCombinacion(token.lexema, candidatos);
            }
            if (sugerencia != null && !sugerencia.equalsIgnoreCase(token.lexema)) {
                errores.putIfAbsent(token.lexema.toLowerCase(),
                    "Error lexico en linea " + token.linea + ": La palabra '"
                    + token.lexema + "' parece una palabra reservada mal escrita."
                    + " \u00BFQuisiste decir '" + sugerencia + "'?");
            }
        }
        return errores;
    }

    /** Busca la palabra reservada candidata más cercana que comienza con el lexema incompleto. */
    private String buscarReservadaIncompleta(String lexema, String[] candidatos) {
        if (lexema == null || lexema.length() < 3) return null;
        String lower = lexema.toLowerCase();
        String mejor = null;
        int menosFaltantes = Integer.MAX_VALUE;
        for (String c : candidatos) {
            if (c.toLowerCase().startsWith(lower)) {
                int faltantes = c.length() - lexema.length();
                if (faltantes > 0 && faltantes < menosFaltantes) {
                    menosFaltantes = faltantes;
                    mejor = c;
                }
            }
        }
        return mejor;
    }

    /** Reclasifica como errores léxicos los typos confirmados por los errores del {@link Parser}. */
    private Map<String, String> detectarReservadasDesdeErrores(List<Token> tokens,
                                                               List<String> erroresSintacticos) {
        Map<String, String> errores = new LinkedHashMap<>();

        // Revisa errores sintácticos que citen el lexema y sugiere reservadas esperadas
        for (Token token : tokens) {
            if (token.tipo != TipoToken.ID) continue;

            for (String error : erroresSintacticos) {
                if (!error.contains("'" + token.lexema + "'")) continue;
                Set<String> candidatos = candidatosEsperados(error);
                String sugerencia = buscarSugerenciaReservada(token.lexema.toLowerCase(),
                    candidatos.toArray(new String[0]));
                if (sugerencia == null) {
                    sugerencia = buscarReservadaIncompleta(token.lexema,
                        candidatos.toArray(new String[0]));
                }
                if (sugerencia != null && !sugerencia.equalsIgnoreCase(token.lexema)) {
                    errores.putIfAbsent(token.lexema.toLowerCase(),
                        "Error lexico en linea " + token.linea + ": La palabra '"
                        + token.lexema + "' parece una palabra reservada mal escrita."
                        + " \u00BFQuisiste decir '" + sugerencia + "'?");
                }
            }
        }
        return errores;
    }

    /** Oculta errores sintácticos causados únicamente por un typo léxico ya reportado. */
    private List<String> filtrarSintacticosDuplicados(List<String> erroresSint,
                                                      Set<String> lexemasLexicos,
                                                      List<Token> tokens) {
        if (erroresSint.isEmpty() || lexemasLexicos.isEmpty()) {
            return new ArrayList<>(erroresSint);
        }
        List<String> filtrados = new ArrayList<>();
        for (String error : erroresSint) {
            if (!esSintacticoRedundante(error, lexemasLexicos, tokens)) {
                filtrados.add(error);
            }
        }
        return filtrados;
    }

    /** Determina si un error sintáctico es redundante respecto a un lexema ya marcado como error léxico. */
    private boolean esSintacticoRedundante(String error, Set<String> lexemasLexicos,
                                           List<Token> tokens) {
        // Extrae el lexema citado y verifica si ya fue marcado como error léxico
        String lower = error.toLowerCase();
        if (!lower.contains("pero se encontr")) return false;
        int ultComilla = error.lastIndexOf('\'');
        int penComilla = ultComilla > 0 ? error.lastIndexOf('\'', ultComilla - 1) : -1;
        if (penComilla < 0 || ultComilla <= penComilla) return false;
        String lexema = error.substring(penComilla + 1, ultComilla);
        if (lexema.isEmpty() || !lexemasLexicos.contains(lexema.toLowerCase())) return false;
        int lineaError = extraerLinea(error);

        // Compara contra las palabras reservadas esperadas por el parser
        Set<String> esperados = candidatosEsperados(error);
        if (esperados.size() == 1) {
            String esperado = esperados.iterator().next();
            if (lexema.equalsIgnoreCase(esperado)) return false;
        String l = lexema.toLowerCase();
        String s = esperado.toLowerCase();
        if (levenshtein(l, s) <= 2) return true;
        if (tienenLasMismasLetras(l, s)) return true;
        String revS = new StringBuilder(s).reverse().toString();
        String soloLetras = l.replaceAll("[^a-z]", "");
        return l.contains(s) || soloLetras.contains(s) || s.contains(l)
            || l.contains(revS) || soloLetras.contains(revS);
        }
        if (!esperados.isEmpty()) {
            return esEstructuraCompletaConTypo(lexema, lineaError, tokens, esperados);
        }

        // Sin esperados explícitos, evalúa el contexto del token en el flujo escaneado
        int linea = extraerLinea(error);
        int indice = -1;
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.lexema.equals(lexema) && t.linea == linea) { indice = i; break; }
        }
        if (indice < 0) {
            for (int i = 0; i < tokens.size(); i++) {
                if (tokens.get(i).lexema.equals(lexema)) { indice = i; break; }
            }
        }
        if (indice < 0) return false;
        String[] candidatos = candidatosReservadosEnContexto(tokens, indice);
        if (candidatos.length == 0) return false;
        String sugerencia = buscarSugerenciaReservada(lexema.toLowerCase(), candidatos);
        if (sugerencia == null) {
            sugerencia = buscarReservadaEnCombinacion(lexema, candidatos);
        }
        return sugerencia != null && !sugerencia.equalsIgnoreCase(lexema);
    }

    /** Verifica si un token con typo corresponde a un parámetro completo seguido de asignación y valor. */
    private boolean esParametroCompletoConTypo(String lexema, int linea,
                                               List<Token> tokens,
                                               Set<String> esperados) {
        int indice = -1;
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.linea == linea && token.lexema.equals(lexema)) {
                indice = i;
                break;
            }
        }
        if (indice < 0 || indice + 2 >= tokens.size()) return false;

        // Verifica patrón <parametro> = <valor> y el tipo esperado del valor
        Token asignacion = tokens.get(indice + 1);
        Token valor = tokens.get(indice + 2);
        if (asignacion.tipo != TipoToken.ASIGNACION) return false;

        String sugerencia = buscarSugerenciaReservada(lexema.toLowerCase(),
            esperados.toArray(new String[0]));
        if (sugerencia == null) {
            sugerencia = buscarReservadaIncompleta(lexema,
                esperados.toArray(new String[0]));
        }
        if (sugerencia == null) {
            sugerencia = buscarReservadaEnCombinacion(lexema,
                esperados.toArray(new String[0]));
        }
        if (sugerencia == null) return false;

        if (sugerencia.equalsIgnoreCase("con")) {
            return valor.tipo == TipoToken.ID;
        }
        return valor.tipo == TipoToken.NUMERO;
    }

    /** Verifica si un token con typo forma una estructura válida de parámetro, estado u operación. */
    private boolean esEstructuraCompletaConTypo(String lexema, int linea,
                                                List<Token> tokens,
                                                Set<String> esperados) {
        if (esParametroCompletoConTypo(lexema, linea, tokens, esperados)) {
            return true;
        }

        int indice = -1;
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.linea == linea && token.lexema.equals(lexema)) {
                indice = i;
                break;
            }
        }
        if (indice < 0) return false;

        // Busca sugerencia contra los candidatos esperados por el parser
        String[] candidatos = esperados.toArray(new String[0]);
        String sugerencia = buscarSugerenciaReservada(lexema.toLowerCase(), candidatos);
        if (sugerencia == null) {
            sugerencia = buscarReservadaIncompleta(lexema, candidatos);
        }
        if (sugerencia == null) {
            sugerencia = buscarReservadaEnCombinacion(lexema, candidatos);
        }
        if (sugerencia == null) return false;

        // Confirma estructura válida de asignación de estado u operación de señal
        Token anterior = indice > 0 ? tokens.get(indice - 1) : null;
        Token siguiente = indice + 1 < tokens.size() ? tokens.get(indice + 1) : null;

        boolean esValorEstado = esperados.contains("normal")
            || esperados.contains("pico")
            || esperados.contains("caida")
            || esperados.contains("inestable");
        if (esValorEstado && anterior != null
                && anterior.tipo == TipoToken.ASIGNACION
                && siguiente != null && siguiente.tipo == TipoToken.PUNTO_COMA) {
            return true;
        }

        boolean esOperacion = esperados.contains("seno")
            || esperados.contains("coseno")
            || esperados.contains("cuadrada")
            || esperados.contains("promedio")
            || esperados.contains("maximo")
            || esperados.contains("suma");
        return esOperacion && siguiente != null
            && siguiente.tipo == TipoToken.PAREN_IZQ;
    }

    /** Busca una palabra reservada candidata contenida, invertida o parcialmente incluida en un lexema. */
    private String buscarReservadaEnCombinacion(String lexema, String[] candidatos) {
        String lower = lexema.toLowerCase();
        String soloLetras = lower.replaceAll("[^a-z]", "");
        String mejor = null;
        int mejorLongitud = 0;
        for (String candidato : candidatos) {
            String r = candidato.toLowerCase();
            String rev = new StringBuilder(r).reverse().toString();
            String fragmento = r.length() >= 4
                ? mayorPrefijoReservadaContenido(soloLetras, r) : null;
            String fragmentoReves = r.length() >= 4
                ? mayorPrefijoReservadaContenido(soloLetras, rev) : null;
            boolean coincide = lower.contains(r) || lower.contains(rev)
                || soloLetras.contains(r) || soloLetras.contains(rev)
                || fragmento != null || fragmentoReves != null;
            if (coincide && r.length() > mejorLongitud) {
                mejor = candidato;
                mejorLongitud = r.length();
            }
        }
        return mejor;
    }

    /** Extrae el número de línea de un mensaje de error sintáctico o devuelve {@code -1}. */
    private int extraerLinea(String error) {
        String lower = error.toLowerCase();
        int idx = lower.indexOf("en linea ");
        if (idx < 0) return -1;
        int ini = idx + "en linea ".length();
        int fin = ini;
        while (fin < error.length() && Character.isDigit(error.charAt(fin))) fin++;
        if (fin == ini) return -1;
        try {
            return Integer.parseInt(error.substring(ini, fin));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /** Determina qué palabras reservadas son válidas en la posición del token según sus vecinos. */
    private String[] candidatosReservadosEnContexto(List<Token> tokens, int indice) {
        Token anterior = indice > 0 ? tokens.get(indice - 1) : null;
        Token siguiente = indice + 1 < tokens.size() ? tokens.get(indice + 1) : null;

        // Inicio de sentencia y declaraciones de tipo físico tras ':' o '='
        if (anterior == null || anterior.tipo == TipoToken.PUNTO_COMA
                || anterior.tipo == TipoToken.LLAVE_IZQ || anterior.tipo == TipoToken.LLAVE_DER) {
            if (siguiente != null && siguiente.tipo == TipoToken.ASIGNACION) {
                Token despuesAsig = indice + 2 < tokens.size() ? tokens.get(indice + 2) : null;
                if (despuesAsig != null && despuesAsig.tipo == TipoToken.ESTADO_SISTEMA) {
                    return new String[] { "estado", "defecto" };
                }
                // `ID = EXPRESION;` es asignación a actuador; no sugerir reservadas aquí.
                return new String[0];
            }
            return new String[] { "sensor", "umbral", "actuador", "si", "calcular",
                                 "estado", "defecto", "muestreo" };
        }
        if ((anterior.tipo == TipoToken.DOS_PUNTOS || anterior.tipo == TipoToken.ASIGNACION)
                && indice > 1) {
            TipoToken previo = tokens.get(indice - 2).tipo;
            if (previo == TipoToken.ID) {
                boolean trasNombre = (indice > 2
                        && (tokens.get(indice - 3).tipo == TipoToken.SENSOR
                            || tokens.get(indice - 3).tipo == TipoToken.UMBRAL));
                if (trasNombre) return tiposReservados();
            }
        }

        // Reglas condicionales y asignaciones de estado/defecto
        if (anterior.tipo == TipoToken.ENTONCES) {
            return new String[] { "estado" };
        }
        if (anterior.tipo == TipoToken.ASIGNACION
                && indice > 1
                && (tokens.get(indice - 2).tipo == TipoToken.ESTADO
                    || tokens.get(indice - 2).tipo == TipoToken.DEFECTO)) {
            return new String[] { "normal", "pico", "caida", "inestable" };
        }
        if (siguiente != null && siguiente.tipo == TipoToken.ESTADO
                && (anterior.tipo == TipoToken.ID || anterior.tipo == TipoToken.NUMERO
                    || anterior.tipo == TipoToken.PAREN_DER)) {
            return new String[] { "entonces" };
        }

        // Operaciones y parámetros dentro de sentencias calcular(...)
        if (anterior != null && anterior.tipo == TipoToken.COMA) {
            int antesDeComa = indice - 2;
            if (antesDeComa >= 1
                    && tokens.get(antesDeComa).tipo == TipoToken.ID
                    && tokens.get(antesDeComa - 1).tipo == TipoToken.PAREN_IZQ) {
                return new String[] { "seno", "coseno", "cuadrada", "promedio", "maximo", "suma" };
            }
            if (estaEnParametros(tokens, indice)) return parametrosReservados();
        }

        if (anterior != null && anterior.tipo == TipoToken.PAREN_IZQ
                && indice > 1 && tokens.get(indice - 2).tipo == TipoToken.CALCULAR
                && siguiente != null && siguiente.tipo == TipoToken.PAREN_IZQ) {
            return new String[] { "seno", "coseno", "cuadrada", "promedio", "maximo", "suma" };
        }

        if (anterior != null && anterior.tipo == TipoToken.PAREN_IZQ
                && indice > 1 && esOperacion(tokens.get(indice - 2).tipo)) {
            return parametrosReservados();
        }

        if (siguiente != null && siguiente.tipo == TipoToken.ASIGNACION
                && estaEnParametros(tokens, indice)) {
            return parametrosReservados();
        }
        return new String[0];
    }

    /** Indica si el token en la posición dada se encuentra dentro de los parámetros de una operación. */
    private boolean estaEnParametros(List<Token> tokens, int indice) {
        for (int i = indice - 1; i >= 0; i--) {
            TipoToken tipo = tokens.get(i).tipo;
            if (tipo == TipoToken.PUNTO_COMA) return false;
            if (tipo == TipoToken.PAREN_IZQ) {
                return i > 0 && esOperacion(tokens.get(i - 1).tipo);
            }
        }
        return false;
    }

    /** Indica si un {@link TipoToken} corresponde a una operación de señal en {@code calcular}. */
    private boolean esOperacion(TipoToken tipo) {
        return tipo == TipoToken.SENO || tipo == TipoToken.COSENO
            || tipo == TipoToken.CUADRADA || tipo == TipoToken.PROMEDIO
            || tipo == TipoToken.MAXIMO || tipo == TipoToken.SUMA;
    }

    /** Devuelve los nombres de parámetros reservados válidos dentro de operaciones de {@code calcular}. */
    private String[] parametrosReservados() {
        return new String[] { "amplitud", "frecuencia", "ventana", "con" };
    }

    /** Devuelve los nombres de tipos físicos reservados válidos para sensores y umbrales. */
    private String[] tiposReservados() {
        return new String[] { "electrico", "termico", "luminico",
                             "mecanico", "quimico", "hidraulico" };
    }

    /** Extrae el conjunto de palabras reservadas mencionadas tras «se esperaba» en un error sintáctico. */
    private Set<String> candidatosEsperados(String error) {
        String esperado = error.toLowerCase();
        int inicio = esperado.indexOf("se esperaba");
        if (inicio < 0) return Collections.emptySet();

        esperado = esperado.substring(inicio + "se esperaba".length());
        int fin = esperado.indexOf(" despues");
        if (fin < 0) fin = esperado.indexOf(" pero se");
        if (fin >= 0) esperado = esperado.substring(0, fin);
        esperado = " " + esperado.replaceAll("[^a-z0-9áéíóúñ]+", " ") + " ";

        Set<String> candidatos = new LinkedHashSet<>();
        for (String reservada : PALABRAS_RESERVADAS) {
            if (esperado.contains(" " + reservada + " ")) {
                candidatos.add(reservada);
            }
        }
        return candidatos;
    }

    /** Calcula la distancia de edición de Levenshtein entre dos cadenas. */
    private int levenshtein(String a, String b) {
        int m = a.length(), n = b.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 0; i <= m; i++) dp[i][0] = i;
        for (int j = 0; j <= n; j++) dp[0][j] = j;
        for (int i = 1; i <= m; i++) {
            for (int j = 1; j <= n; j++) {
                int cost = (a.charAt(i - 1) == b.charAt(j - 1)) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost);
            }
        }
        return dp[m][n];
    }

    /** Devuelve el candidato con menor distancia de Levenshtein (máximo 2) al texto dado. */
    private String buscarSugerencia(String texto, String[] candidatos) {
        String mejor = null;
        int menorDist = Integer.MAX_VALUE;
        String tLower = texto.toLowerCase();
        for (String c : candidatos) {
            int dist = levenshtein(tLower, c.toLowerCase());
            if (dist < menorDist && dist <= 2) {
                menorDist = dist;
                mejor = c;
            }
        }
        return mejor;
    }

    /** Busca una sugerencia reservada por distancia de Levenshtein o por anagrama exacto. */
    private String buscarSugerenciaReservada(String texto, String[] candidatos) {
        String sugerencia = buscarSugerencia(texto, candidatos);
        if (sugerencia != null) return sugerencia;

        for (String candidato : candidatos) {
            if (tienenLasMismasLetras(texto, candidato)) return candidato;
        }
        return null;
    }

    /** Comprueba si dos cadenas contienen exactamente las mismas letras sin importar el orden. */
    private boolean tienenLasMismasLetras(String primera, String segunda) {
        String a = primera.toLowerCase();
        String b = segunda.toLowerCase();
        if (a.length() != b.length()) return false;

        Map<Character, Integer> frecuencias = new HashMap<>();
        for (int i = 0; i < a.length(); i++) {
            char caracter = a.charAt(i);
            frecuencias.put(caracter, frecuencias.getOrDefault(caracter, 0) + 1);
        }
        for (int i = 0; i < b.length(); i++) {
            char caracter = b.charAt(i);
            Integer cantidad = frecuencias.get(caracter);
            if (cantidad == null || cantidad == 0) return false;
            if (cantidad == 1) frecuencias.remove(caracter);
            else frecuencias.put(caracter, cantidad - 1);
        }
        return frecuencias.isEmpty();
    }

    // ─── Relleno visual del gutter ───

    /** Carga texto en el editor con relleno visual del gutter, reinicia undo y dispara el análisis. */
    private void setTextoConRelleno(String texto) {
        String limpio = texto == null ? "" : texto;
        lineasReales = contarLineas(limpio);
        cargandoDocumento = true;
        try {
            editor.replaceText(0, editor.getLength(),
                completarConRelleno(limpio, MIN_LINEAS_GUTTER));
        } finally {
            cargandoDocumento = false;
        }
        // Cargar un archivo reinicia el historial para no deshacer al documento anterior.
        editor.getUndoManager().forgetHistory();
        editor.getUndoManager().mark();
        dirty = false;
        actualizarEtiquetaArchivo();
        // Devuelve el cursor al final del contenido real (replaceText lo deja tras el relleno).
        editor.getCaretSelectionBind().moveTo(finDelContenido(limpio));
        if (debounce != null) debounce.stop();
        analizarCodigo();
        // Diferido al siguiente pulso para que la skin del CodeArea ya esté montada.
        Platform.runLater(editor::requestFollowCaret);
    }

    /** Calcula el índice final del contenido real omitiendo espacios y saltos de línea finales. */
    private static int finDelContenido(String texto) {
        int fin = texto.length();
        while (fin > 0 && Character.isWhitespace(texto.charAt(fin - 1))) fin--;
        return fin;
    }

    /** Obtiene el texto del editor recortando las líneas vacías de relleno del gutter. */
    private String textoAGuardar() {
        return quitarRelleno(editor.getText(), lineasReales);
    }

    /** Agrega saltos de línea al final del texto hasta alcanzar el mínimo visual de líneas. */
    static String completarConRelleno(String texto, int minimo) {
        int faltan = minimo - contarLineas(texto);
        return faltan > 0 ? texto + "\n".repeat(faltan) : texto;
    }

    /** Recorta solo las líneas de relleno que sigan en blanco debajo de {@code lineasReales}. */
    static String quitarRelleno(String texto, int lineasReales) {
        int sobra = contarLineas(texto) - lineasReales;
        if (sobra <= 0) return texto;

        int fin = texto.length();
        for (int i = 0; i < sobra; i++) {
            int salto = texto.lastIndexOf('\n', fin - 1);
            if (salto < 0) break;
            if (!texto.substring(salto + 1, fin).isBlank()) return texto;
            fin = salto;
        }
        return texto.substring(0, fin);
    }

    /** Cuenta el número total de líneas de un texto basado en saltos {@code \n}. */
    static int contarLineas(String texto) {
        int lineas = 1;
        for (int i = 0; i < texto.length(); i++) {
            if (texto.charAt(i) == '\n') lineas++;
        }
        return lineas;
    }

    // ─── Acciones de archivo y diálogos ───

    /** Crea un documento en blanco tras confirmar si se descartan cambios pendientes. */
    private void nuevoArchivo() {
        if (!confirmarDescartar()) return;
        limpiarCodigoObjeto();
        setTextoConRelleno("");
        archivoActual = null;
        actualizarEtiquetaArchivo();
        editor.requestFocus();
    }

    /** Abre un archivo {@code .tm} o {@code .txt} mediante {@link FileChooser} y lo carga en el editor. */
    private void abrirArchivo() {
        if (!confirmarDescartar()) return;

        FileChooser fc = new FileChooser();
        fc.setTitle("Abrir archivo Timotomata");
        fc.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("Archivos Timotomata", "*.tm", "*.txt"));
        if (ultimoDirectorio != null && ultimoDirectorio.isDirectory()) {
            fc.setInitialDirectory(ultimoDirectorio);
        }
        File file = fc.showOpenDialog(ventana());
        if (file == null) return;

        // Lee el archivo en UTF-8, retira BOM si existe y carga el editor
        try {
            if (file.getParentFile() != null) {
                ultimoDirectorio = file.getParentFile();
            }
            String contenido = String.join("\n",
                Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
            if (contenido.startsWith("\uFEFF")) {
                contenido = contenido.substring(1);
            }
            archivoActual = file.getAbsolutePath();
            limpiarCodigoObjeto();
            setTextoConRelleno(contenido);
        } catch (IOException ex) {
            mostrarError("No se pudo abrir el archivo: " + ex.getMessage());
        }
    }

    /** Guarda el archivo actual o delega en {@link #guardarArchivoComo()} si aún no tiene ruta. */
    private void guardarArchivo() {
        if (archivoActual != null) {
            guardarA(new File(archivoActual));
        } else {
            guardarArchivoComo();
        }
    }

    /** Solicita una ruta destino con {@link FileChooser} y guarda el contenido del editor. */
    private void guardarArchivoComo() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Guardar archivo Timotomata");
        fc.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("Archivos Timotomata", "*.tm", "*.txt"));
        if (ultimoDirectorio != null && ultimoDirectorio.isDirectory()) {
            fc.setInitialDirectory(ultimoDirectorio);
        }
        fc.setInitialFileName("programa.tm");
        File file = fc.showSaveDialog(ventana());
        if (file != null) {
            if (file.getParentFile() != null) {
                ultimoDirectorio = file.getParentFile();
            }
            guardarA(file);
            archivoActual = file.getAbsolutePath();
            actualizarEtiquetaArchivo();
        }
    }

    /** Escribe el contenido limpio en disco, marca el estado guardado y actualiza el título. */
    private void guardarA(File file) {
        try {
            Files.writeString(file.toPath(), textoAGuardar(), StandardCharsets.UTF_8);
            editor.getUndoManager().mark();
            dirty = false;
            actualizarEtiquetaArchivo();
        } catch (IOException ex) {
            mostrarError("No se pudo guardar: " + ex.getMessage());
        }
    }

    /** Cierra la aplicación JavaFX tras confirmar si hay cambios sin guardar. */
    private void salir() {
        if (confirmarDescartar()) Platform.exit();
    }

    /** Pregunta al usuario si desea guardar o descartar cambios cuando el documento está modificado. */
    private boolean confirmarDescartar() {
        if (!dirty) return true;

        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION);
        alerta.setTitle("Cambios sin guardar");
        alerta.setHeaderText("Hay cambios sin guardar.");
        alerta.setContentText("¿Quieres guardarlos antes de continuar?");

        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.YES);
        ButtonType descartar = new ButtonType("Descartar", ButtonBar.ButtonData.NO);
        ButtonType cancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        alerta.getButtonTypes().setAll(guardar, descartar, cancelar);

        estilizarDialogo(alerta);
        Optional<ButtonType> eleccion = alerta.showAndWait();
        if (eleccion.isEmpty() || eleccion.get() == cancelar) return false;
        if (eleccion.get() == descartar) return true;

        guardarArchivo();
        return !dirty;
    }

    /** Devuelve true si la ventana puede cerrarse. */
    public boolean confirmarSalida() {
        return confirmarDescartar();
    }

    /** Devuelve la {@link Window} propietaria actual para anclar diálogos y selectores. */
    private Window ventana() {
        return stage != null ? stage : root.getScene().getWindow();
    }

    /** Asocia el {@link Stage} principal creado en {@link MainApp} y actualiza el título. */
    public void setStage(Stage stage) {
        this.stage = stage;
        actualizarEtiquetaArchivo();
    }

    /** Sincroniza el nombre de archivo y el indicador de modificado en la barra de estado y título. */
    private void actualizarEtiquetaArchivo() {
        String nombre = archivoActual == null
            ? "Sin archivo" : new File(archivoActual).getName();

        if (lblArchivo != null) {
            lblArchivo.setText(dirty ? nombre + " •" : nombre);
        }
        if (stage != null) {
            String base = "Compilador Timotomata";
            stage.setTitle((dirty ? "• " : "")
                + (archivoActual == null ? base
                    : nombre + " — " + base));
        }
    }

    /** Aplica {@code estilos.css}, propietario e {@link Iconos} a un diálogo JavaFX. */
    private void estilizarDialogo(Dialog<?> dialogo) {
        DialogPane pane = dialogo.getDialogPane();
        var css = getClass().getResource("estilos.css");
        if (css != null) pane.getStylesheets().add(css.toExternalForm());
        pane.getStyleClass().add("tm-dialog");

        if (stage != null) {
            dialogo.initOwner(stage);
        }
        dialogo.setOnShown(e -> Iconos.aplicar(dialogo));
    }

    /** Muestra el diálogo informativo con el resumen de atajos de teclado del editor. */
    private void mostrarAtajos() {
        Alert alerta = new Alert(Alert.AlertType.INFORMATION);
        alerta.setTitle("Atajos de teclado");
        alerta.setHeaderText("Atajos de Timotomata");
        alerta.setContentText("""
            Ctrl+N   Nuevo archivo
            Ctrl+O   Abrir archivo
            Ctrl+S   Guardar
            Ctrl+Shift+S   Guardar como
            Ctrl+Z   Deshacer
            Ctrl+Y   Rehacer
            Ctrl+F   Buscar en el código
            F6       Árbol de derivación
            Ctrl+E   Ir al panel de problemas
            Ctrl+1   Volver al editor
            F1       Esta ayuda""");
        estilizarDialogo(alerta);
        alerta.showAndWait();
    }

    /** Muestra el diálogo informativo «Acerca de Timotomata». */
    private void mostrarAcercaDe() {
        Alert alerta = new Alert(Alert.AlertType.INFORMATION);
        alerta.setTitle("Acerca de Timotomata");
        alerta.setHeaderText("Compilador Timotomata");
        alerta.setContentText("Editor y analizador para el lenguaje Timotomata.\n"
            + "Análisis léxico, sintáctico, semántico, AST y cuádruplos en tiempo real.");
        estilizarDialogo(alerta);
        alerta.showAndWait();
    }

    // ─── Indentación inteligente ───

    /** Inserta un salto de línea conservando la sangría actual y abriendo bloque entre llaves. */
    private void manejarEnterIndentado() {
        int par = editor.getCurrentParagraph();
        int col = editor.getCaretColumn();
        String linea = editor.getParagraph(par).getText();
        int limite = Math.min(col, linea.length());
        String sangria = sangriaInicial(linea);
        String antesTrim = linea.substring(0, limite).trim();
        String despuesTrim = linea.substring(limite).trim();

        // Abre bloque indentado si la línea termina en '{' (y expande si sigue '}')
        if (antesTrim.endsWith("{")) {
            if (despuesTrim.startsWith("}")) {
                int inicio = editor.getSelection().getStart();
                String bloque = "\n" + sangria + "    \n" + sangria;
                editor.replaceSelection(bloque);
                editor.moveTo(inicio + 1 + sangria.length() + 4);
            } else {
                editor.replaceSelection("\n" + sangria + "    ");
            }
        } else {
            editor.replaceSelection("\n" + sangria);
        }
    }

    /** Elimina un nivel de sangría (tabulador o hasta 4 espacios) al inicio de la línea actual. */
    private void desindentarLineaActual() {
        int par = editor.getCurrentParagraph();
        String linea = editor.getParagraph(par).getText();
        int quitar = 0;
        if (linea.startsWith("\t")) {
            quitar = 1;
        } else {
            while (quitar < 4 && quitar < linea.length() && linea.charAt(quitar) == ' ') {
                quitar++;
            }
        }
        if (quitar > 0) {
            int inicioPar = editor.position(par, 0).toOffset();
            editor.deleteText(inicioPar, inicioPar + quitar);
        }
    }

    /** Extrae los espacios y tabuladores iniciales de una línea de código. */
    private static String sangriaInicial(String linea) {
        int i = 0;
        while (i < linea.length() && (linea.charAt(i) == ' ' || linea.charAt(i) == '\t')) {
            i++;
        }
        return linea.substring(0, i);
    }

    /** Muestra un diálogo modal de error con el mensaje proporcionado. */
    private void mostrarError(String msg) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText(null);
        alert.setContentText(msg);
        estilizarDialogo(alert);
        alert.showAndWait();
    }
}
