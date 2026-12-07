package timotomata.ui;

import javafx.scene.control.Dialog;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Carga en caché los iconos PNG de la aplicación y los asigna a ventanas y
 * diálogos JavaFX. Usada por {@link MainApp}, {@link AppController} y
 * {@link PanelDerivacion}.
 */
final class Iconos {

    // Nombres de los archivos de icono en distintas resoluciones.
    private static final String[] NOMBRES = {
        "logo-512.png", "logo-128.png", "logo-48.png", "logo-32.png"
    };

    // Caché compartida de imágenes de icono ya cargadas.
    private static List<Image> cache;

    /** Evita instanciar esta clase utilitaria. */
    private Iconos() {
    }

    /** Asigna los iconos en caché a la ventana {@link Stage} indicada. */
    static void aplicar(Stage stage) {
        if (stage == null) return;
        List<Image> iconos = imagenes();
        if (!iconos.isEmpty()) {
            stage.getIcons().setAll(iconos);
        }
    }

    /** Asigna los iconos al {@link Stage} del diálogo (invocar desde {@code onShown}). */
    static void aplicar(Dialog<?> dialogo) {
        if (dialogo == null || dialogo.getDialogPane().getScene() == null) return;
        if (dialogo.getDialogPane().getScene().getWindow() instanceof Stage stage) {
            aplicar(stage);
        }
    }

    /** Devuelve los iconos PNG cargados, inicializando la caché una sola vez. */
    private static List<Image> imagenes() {
        if (cache != null) return cache;
        List<Image> lista = new ArrayList<>();
        for (String nombre : NOMBRES) {
            Image icono = cargar(nombre);
            if (icono != null && !icono.isError()) {
                lista.add(icono);
            }
        }
        cache = lista;
        return lista;
    }

    /** Carga una imagen de icono desde el classpath o desde disco como respaldo. */
    private static Image cargar(String nombre) {
        var url = Iconos.class.getResource(nombre);
        if (url != null) {
            return new Image(url.toExternalForm());
        }
        File archivo = new File("src/timotomata/ui/" + nombre);
        return archivo.exists() ? new Image(archivo.toURI().toString()) : null;
    }
}
