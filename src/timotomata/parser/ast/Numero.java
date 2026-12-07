package timotomata.parser.ast;

/**
 * Nodo AST para un literal numérico de punto flotante.
 * Producido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Numero implements Expresion {
    // Valor numérico de punto flotante y línea fuente del literal.
    public double valor;
    public int linea;

    /** Crea un literal numérico con el valor de punto flotante indicado. */
    public Numero(double valor) {
        this.valor = valor;
    }

    /** Devuelve la representación textual del valor numérico. */
    public String toString() {
        return String.valueOf(valor);
    }
}