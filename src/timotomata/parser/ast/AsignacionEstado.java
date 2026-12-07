package timotomata.parser.ast;

/**
 * Sentencia AST {@code estado = ESTADO_SISTEMA;} dentro de un bloque.
 * Producida por {@link timotomata.parser.Parser} y consumida por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class AsignacionEstado implements Sentencia {
    // Estado destino a asignar y línea fuente de la sentencia.
    public final String estado;
    public final int linea;

    /** Crea una asignación de estado con el estado destino y su línea fuente. */
    public AsignacionEstado(String estado, int linea) {
        this.estado = estado;
        this.linea = linea;
    }

    /** Devuelve la línea fuente donde aparece la sentencia. */
    @Override
    public int linea() {
        return linea;
    }

    /** Devuelve la representación textual {@code estado = <estado>}. */
    @Override
    public String toString() {
        return "estado = " + estado;
    }
}
