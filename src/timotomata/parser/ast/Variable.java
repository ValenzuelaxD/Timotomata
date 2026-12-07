package timotomata.parser.ast;

/**
 * Nodo AST que referencia un identificador (sensor, umbral o señal derivada) en una expresión.
 * Producido por {@link timotomata.parser.Parser} y validado por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Variable implements Expresion {
    // Identificador referenciado y línea fuente de aparición.
    public String nombre;
    public int linea;

    /** Crea una referencia de variable con el identificador indicado. */
    public Variable(String nombre) {
        this.nombre = nombre;
    }

    /** Devuelve el nombre del identificador referenciado. */
    public String toString() {
        return nombre;
    }
}