package timotomata.parser.ast;

/**
 * Interfaz común para sentencias ejecutables del AST (a nivel raíz o dentro de {@link Bloque}).
 * Producidas por {@link timotomata.parser.Parser} y recorridas por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public interface Sentencia {
    /** Devuelve la línea fuente donde inicia esta sentencia. */
    int linea();
}
