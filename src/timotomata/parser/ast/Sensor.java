package timotomata.parser.ast;

import timotomata.semantic.TipoSensor;

/**
 * Declaración AST de un sensor físico ({@code sensor nombre : TIPO_MAGNITUD;}).
 * Producida por {@link timotomata.parser.Parser} y consumida por {@code AnalizadorSemantico} y {@code AppController}.
 */
public class Sensor {

    // Nombre, magnitud física y línea de declaración del sensor.
    private final String nombre;
    private final TipoSensor tipo;
    private final int linea;

    /** Crea la declaración de un sensor con nombre, magnitud física ({@link TipoSensor}) y línea fuente. */
    public Sensor(String nombre, TipoSensor tipo, int linea) {
        this.nombre = nombre;
        this.tipo = tipo;
        this.linea = linea;
    }

    /** Devuelve el identificador del sensor. */
    public String nombre() {
        return nombre;
    }

    /** Devuelve la magnitud física ({@link TipoSensor}) del sensor. */
    public TipoSensor tipo() {
        return tipo;
    }

    /** Devuelve la línea fuente donde se declaró el sensor. */
    public int linea() {
        return linea;
    }

    /** Devuelve la unidad física asociada al {@link TipoSensor} o {@code "—"} si es nulo. */
    public String unidad() {
        return tipo == null ? "—" : tipo.unidad();
    }

    /** Devuelve la representación textual de la declaración del sensor. */
    @Override
    public String toString() {
        return "sensor " + nombre + " : " + (tipo == null ? "?" : tipo.etiqueta()) + ";";
    }
}