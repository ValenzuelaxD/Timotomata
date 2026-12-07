package timotomata.parser.ast;

/**
 * Sentencia AST para una regla corta {@code si CONDICION entonces estado = X [sino estado = Y];}.
 * Producida por {@link timotomata.parser.Parser} y consumida por {@code AnalizadorSemantico}, {@code GeneradorCuadruplos} y {@code AppController}.
 */
public class Regla implements Sentencia {

    // Condición principal, estado destino y línea fuente de la regla.
    public Condicion condicion;
    public String estado;
    public int linea;

    // Condición y estado destino de la rama alternativa opcional sino.
    public Condicion ramaSino;
    public String estadoSino;

    /** Crea una regla corta con su {@link Condicion} y estado destino. */
    public Regla(Condicion condicion, String estado) {
        this.condicion = condicion;
        this.estado = estado;
    }

    /** Crea una regla corta con su {@link Condicion}, estado destino y línea fuente. */
    public Regla(Condicion condicion, String estado, int linea) {
        this.condicion = condicion;
        this.estado = estado;
        this.linea = linea;
    }

    /** Indica si la regla define una rama alternativa {@code sino}. */
    public boolean tieneRamaSino() {
        return ramaSino != null;
    }

    /** Devuelve la línea fuente donde inicia la regla. */
    @Override
    public int linea() {
        return linea;
    }
}