package timotomata.parser.ast;

import java.util.List;

/**
 * Nodo AST para la negación lógica ({@code no condicion}) con alcance sobre la comparación inmediata.
 * Producido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Negado extends Condicion {

    // Condición booleana interna afectada por el operador NO.
    public Condicion condicion;

    /** Crea una negación lógica que envuelve la {@link Condicion} interna. */
    public Negado(Condicion condicion) {
        this.condicion = condicion;
    }

    /** Devuelve las variables referenciadas por la {@link Condicion} negada. */
    @Override
    public List<String> variables() {
        return condicion.variables();
    }

    /** Devuelve la representación textual {@code no <condicion>}. */
    @Override
    public String toString() {
        return "no " + condicion;
    }
}