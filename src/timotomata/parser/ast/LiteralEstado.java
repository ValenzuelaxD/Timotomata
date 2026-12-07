package timotomata.parser.ast;

/**
 * Nodo AST para un literal de estado del sistema ({@code normal}, {@code pico}, {@code caida} o {@code inestable}).
 * Producido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class LiteralEstado implements Expresion {

    // Nombre normalizado del estado del sistema y línea fuente.
    public final String nombre;

    public int linea;

    /** Crea un literal de estado del sistema con su nombre normalizado. */
    public LiteralEstado(String nombre) {
        this.nombre = nombre;
    }

    /** Devuelve el nombre del estado del sistema. */
    @Override
    public String toString() {
        return nombre;
    }
}