package timotomata.parser.ast;

/**
 * Base abstracta del AST para condiciones booleanas de reglas y bloques {@code si}.
 * Producida por {@link timotomata.parser.Parser} y consumida por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public abstract class Condicion {

    // Línea fuente donde inicia la condición booleana.
    public int linea;

    /** Nombres de variables leídos por la condición, en orden de aparición y sin repetir. */
    public abstract java.util.List<String> variables();

    /** Devuelve la representación textual de la condición booleana. */
    @Override
    public abstract String toString();
}