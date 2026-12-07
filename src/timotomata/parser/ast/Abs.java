package timotomata.parser.ast;

/**
 * Nodo AST para la llamada {@code abs(expresion)}.
 * Producido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Abs implements Expresion {
    // Expresión interna y línea fuente del nodo abs.
    public Expresion expresion;
    public int linea;

    /** Crea un nodo {@code abs} que envuelve la {@link Expresion} indicada. */
    public Abs(Expresion expresion) {
        this.expresion = expresion;
    }

    /** Devuelve la representación textual {@code abs(expresion)}. */
    public String toString() {
        return "abs(" + expresion + ")";
    }
}