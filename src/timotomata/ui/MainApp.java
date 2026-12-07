package timotomata.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
import java.io.File;

/**
 * Punto de entrada JavaFX del compilador Timotomata.
 * Monta la escena con {@link AppController}, aplica {@code estilos.css} y los
 * iconos de {@link Iconos}, y ejecuta el análisis inicial.
 */
public class MainApp extends Application {

    /** Construye la ventana principal con {@link AppController}, carga estilos e {@link Iconos} y lanza el análisis inicial. */
    @Override
    public void start(Stage primaryStage) {
        AppController controller = new AppController();
        Scene scene = new Scene(controller.getRoot(), 1200, 750);

        // Carga la hoja de estilos desde recursos o desde disco como respaldo.
        try {
            var cssUrl = getClass().getResource("estilos.css");
            if (cssUrl != null) {
                scene.getStylesheets().add(cssUrl.toExternalForm());
            } else {
                File cssFile = new File("src/timotomata/ui/estilos.css");
                if (cssFile.exists()) {
                    scene.getStylesheets().add(cssFile.toURI().toURL().toExternalForm());
                } else {
                    System.err.println("Advertencia: No se encontro estilos.css");
                }
            }
        } catch (Exception e) {
            System.err.println("Advertencia: No se pudo cargar estilos.css");
        }

        // Configura la ventana principal, confirmación de cierre y análisis inicial.
        primaryStage.setTitle("Compilador Timotomata");
        primaryStage.setMinWidth(1024);
        primaryStage.setMinHeight(680);
        Iconos.aplicar(primaryStage);
        primaryStage.setScene(scene);

        controller.setStage(primaryStage);
        primaryStage.setOnCloseRequest(event -> {
            if (!controller.confirmarSalida()) event.consume();
        });

        primaryStage.setMaximized(true);
        primaryStage.show();

        controller.analizarCodigo();
    }

    /** Punto de entrada que inicia el ciclo de vida de la aplicación JavaFX. */
    public static void main(String[] args) {
        launch(args);
    }
}
