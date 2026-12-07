package timotomata.parser.ast;

/**
 * Sentencia AST de asignación a un actuador ({@code actuador = expresion;}).
 * Producida por {@link timotomata.parser.Parser} y consumida por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class AsignacionActuador implements Sentencia {
    // Nombre del actuador destino, expresión asignada y línea fuente.
    public final String actuador;
    public final Expresion expresion;
    public final int linea;

    /** Crea una asignación al actuador con su {@link Expresion} y línea de origen. */
    public AsignacionActuador(String actuador, Expresion expresion, int linea) {
        this.actuador = actuador;
        this.expresion = expresion;
        this.linea = linea;
    }

    /** Devuelve la línea fuente donde aparece la asignación. */
    @Override
    public int linea() {
        return linea;
    }

    /** Devuelve la representación textual {@code actuador = expresion}. */
    @Override
    public String toString() {
        return actuador + " = " + expresion;
    }
}
