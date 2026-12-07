package timotomata.parser.ast;

/**
 * Nodo AST para una operación aritmética binaria ({@code +}, {@code -}, {@code *}, {@code /}).
 * Producido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Binaria implements Expresion {
    // Operandos, operador aritmético y línea fuente de la operación binaria.
    public Expresion izquierda;
    public String operador;
    public Expresion derecha;
    public int linea;

    /** Crea una expresión binaria con operandos izquierdo, derecho y operador aritmético. */
    public Binaria(Expresion izquierda, String operador, Expresion derecha) {
        this.izquierda = izquierda;
        this.operador = operador;
        this.derecha = derecha;
    }

    /** Devuelve la representación textual de la operación binaria. */
    public String toString() {
        return izquierda + " " + operador + " " + derecha;
    }
}