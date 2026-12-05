package timotomata.parser.ast;

/** Asignación a un actuador/salida: {@code ventilador = 1;} o {@code pwm = exceso * 2;}. */
public class AsignacionActuador implements Sentencia {
    public final String actuador;
    public final Expresion expresion;
    public final int linea;

    public AsignacionActuador(String actuador, Expresion expresion, int linea) {
        this.actuador = actuador;
        this.expresion = expresion;
        this.linea = linea;
    }

    @Override
    public int linea() {
        return linea;
    }

    @Override
    public String toString() {
        return actuador + " = " + expresion;
    }
}
