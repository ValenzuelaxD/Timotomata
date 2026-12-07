package timotomata.parser.ast;

/**
 * Nodo AST para la negación aritmética unaria ({@code -expresion}).
 * Producido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Negacion implements Expresion {
    // Subexpresión negada y línea fuente del operador unario '-'.
    public Expresion expresion;
    public int linea;

    /** Crea una negación aritmética unaria sobre la {@link Expresion} dada. */
    public Negacion(Expresion expresion) {
        this.expresion = expresion;
    }

    /** Devuelve la representación textual {@code (-expresion)}. */
    public String toString() {
        return "(-" + expresion + ")";
    }
}