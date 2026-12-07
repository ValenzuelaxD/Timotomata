package timotomata.parser.ast;

/**
 * Nodo AST que representa la lectura del registro {@code estado} en una comparación.
 * Producido por {@link timotomata.parser.Parser} y validado por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class EstadoActual implements Expresion {

    // Línea fuente donde se lee el estado actual del sistema.
    public int linea;

    /** Devuelve el literal textual {@code "estado"}. */
    @Override
    public String toString() {
        return "estado";
    }
}