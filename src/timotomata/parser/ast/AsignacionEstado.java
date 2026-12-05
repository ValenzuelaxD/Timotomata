package timotomata.parser.ast;

/** Asignación {@code estado = ESTADO_SISTEMA;} dentro de un bloque. */
public class AsignacionEstado implements Sentencia {
    public final String estado;
    public final int linea;

    public AsignacionEstado(String estado, int linea) {
        this.estado = estado;
        this.linea = linea;
    }

    @Override
    public int linea() {
        return linea;
    }

    @Override
    public String toString() {
        return "estado = " + estado;
    }
}
