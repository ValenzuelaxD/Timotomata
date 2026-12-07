package timotomata.ui;

import javafx.application.Platform;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;

/**
 * Columna de números de línea de solo lectura sincronizada con un {@link TextArea}.
 * Replica fuente, relleno, scroll vertical y línea activa como componente auxiliar
 * del paquete UI.
 */
public class LineNumberColumn extends TextArea {

    // Referencias al editor, paneles de scroll y bandera de sincronización.
    private final TextArea editor;
    private ScrollPane editorScroll;
    private ScrollPane miScroll;
    private boolean sincronizandoScroll = false;

    /** Inicializa la columna de números de línea sincronizada con el {@link TextArea} dado. */
    public LineNumberColumn(TextArea editor) {
        this.editor = editor;

        // Configura la apariencia de solo lectura replicando el estilo del editor.
        setEditable(false);
        setFocusTraversable(false);

        setStyle(editor.getStyle());
        setPadding(editor.getPadding());
        setStyle(getStyle()
            + " -fx-text-fill: #585b70;"
            + " -fx-highlight-fill: transparent;"
            + " -fx-highlight-text-fill: #585b70;");

        setPrefWidth(48);
        setMaxWidth(48);

        // Enlaza texto, cursor, fuente y scroll con el editor.
        editor.textProperty().addListener((obs, old, neu) ->
            Platform.runLater(this::actualizarNumeros));

        editor.caretPositionProperty().addListener((obs, old, neu) ->
            actualizarLineaActiva());

        editor.fontProperty().addListener((obs, old, neu) -> {
            setFont(neu);
            Platform.runLater(this::actualizarNumeros);
        });

        Platform.runLater(() -> {
            conectarScroll();
            ocultarScrollBars();
            actualizarNumeros();
        });
    }

    /** Recalcula los números de línea y ajusta el ancho de la columna según el contenido del editor. */
    private void actualizarNumeros() {
        // Genera la numeración de líneas según el contenido actual.
        String texto = editor.getText();
        int numLineas = texto.isEmpty() ? 1 : texto.split("\n", -1).length;

        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= numLineas; i++) {
            sb.append(i).append("\n");
        }
        setText(sb.toString());

        // Ajusta el ancho de la columna según la cantidad de dígitos.
        int digitos = String.valueOf(numLineas).length();
        double ancho = Math.max(40, digitos * 10 + 18);
        setPrefWidth(ancho);
        setMaxWidth(ancho);
    }

    /** Mueve el cursor de la columna a la línea donde se encuentra el caret del editor. */
    private void actualizarLineaActiva() {
        // Determina la línea actual del cursor en el editor.
        String texto = editor.getText();
        int pos = editor.getCaretPosition();
        if (texto.isEmpty() || pos > texto.length()) {
            positionCaret(0);
            return;
        }
        int linea = 0;
        for (int i = 0; i < pos && i < texto.length(); i++) {
            if (texto.charAt(i) == '\n') linea++;
        }

        // Ubica el cursor de la columna al inicio de esa misma línea.
        String miTexto = getText();
        int miPos = 0;
        int count = 0;
        for (int i = 0; i < miTexto.length() && count < linea; i++) {
            if (miTexto.charAt(i) == '\n') {
                count++;
                miPos = i + 1;
            }
        }
        positionCaret(miPos);
    }

    /** Enlaza bidireccionalmente el desplazamiento vertical entre el editor y esta columna. */
    private void conectarScroll() {
        try {
            editorScroll = (ScrollPane) editor.lookup(".scroll-pane");
            miScroll = (ScrollPane) this.lookup(".scroll-pane");

            // Propaga el scroll vertical en ambos sentidos evitando recursión.
            if (editorScroll != null && miScroll != null) {
                editorScroll.vvalueProperty().addListener((obs, old, val) -> {
                    if (!sincronizandoScroll) {
                        sincronizandoScroll = true;
                        miScroll.setVvalue(val.doubleValue());
                        sincronizandoScroll = false;
                    }
                });

                miScroll.vvalueProperty().addListener((obs, old, val) -> {
                    if (!sincronizandoScroll) {
                        sincronizandoScroll = true;
                        editorScroll.setVvalue(val.doubleValue());
                        sincronizandoScroll = false;
                    }
                });
            }
        } catch (Exception e) {
            // Reintenta hasta que la skin monte el ScrollPane interno.
            Platform.runLater(this::conectarScroll);
        }
    }

    // Contador de reintentos para ocultar las barras de scroll.
    private int reintentosOcultarScroll = 0;

    /** Oculta las barras de desplazamiento internas del {@link ScrollPane} de la columna. */
    private void ocultarScrollBars() {
        if (reintentosOcultarScroll > 5) return;
        reintentosOcultarScroll++;
        // Busca el ScrollPane interno y oculta sus barras, reintentando hasta 5 veces.
        try {
            ScrollPane sp = (ScrollPane) lookup(".scroll-pane");
            if (sp != null) {
                sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            }
            else if (reintentosOcultarScroll <= 5) {
                Platform.runLater(this::ocultarScrollBars);
            }
        } catch (Exception e) {
            if (reintentosOcultarScroll <= 5) {
                Platform.runLater(this::ocultarScrollBars);
            }
        }
    }
}
