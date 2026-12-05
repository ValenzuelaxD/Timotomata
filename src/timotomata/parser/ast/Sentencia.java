package timotomata.parser.ast;

/**
 * Interfaz común para sentencias ejecutables del AST (tanto a nivel raíz como
 * dentro de bloques {@code { ... }}).
 */
public interface Sentencia {
    int linea();
}
