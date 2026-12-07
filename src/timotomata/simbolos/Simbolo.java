package timotomata.simbolos;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import timotomata.semantic.TipoSensor;

/**
 * Entrada de {@link TablaSimbolos} que describe un identificador declarado (sensor, umbral, señal derivada o actuador).
 * Se construye durante el parseo y es completada con {@link TipoSensor} inferido por {@link timotomata.semantic.AnalizadorSemantico}.
 */
public class Simbolo {

    /** Categoría de un símbolo en el lenguaje. */
    public enum Clase {
        SENSOR,
        UMBRAL,
        SENAL,
        ACTUADOR
    }

    // Atributos del símbolo: identidad, tipo físico, valor, trazabilidad y dependencias.
    private final String nombre;
    private final Clase clase;
    private TipoSensor tipo;
    private final Double valor;
    private final int linea;
    private int primerUso = 0;
    private final Set<String> origenes = new LinkedHashSet<>();

    /** Crea una entrada de símbolo con su nombre, clase, tipo físico, valor opcional y línea. */
    public Simbolo(String nombre, Clase clase, TipoSensor tipo, Double valor, int linea) {
        this.nombre = nombre;
        this.clase = clase;
        this.tipo = tipo;
        this.valor = valor;
        this.linea = linea;
    }

    /** Devuelve el identificador del símbolo. */
    public String nombre() {
        return nombre;
    }

    /** Devuelve la categoría {@link Clase} del símbolo. */
    public Clase clase() {
        return clase;
    }

    /** Devuelve el {@link TipoSensor} asociado al símbolo, o {@code null} si aún no tiene. */
    public TipoSensor tipo() {
        return tipo;
    }

    /** Asigna el tipo inferido a una señal derivada durante el análisis semántico. */
    public void asignarTipo(TipoSensor tipo) {
        this.tipo = tipo;
    }

    /** Devuelve el valor numérico del símbolo si es un umbral, o {@code null}. */
    public Double valor() {
        return valor;
    }

    /** Devuelve el número de línea donde se declaró el símbolo. */
    public int linea() {
        return linea;
    }

    /** Nombres de los símbolos de entrada usados para calcular esta señal derivada. */
    public Set<String> origenes() {
        return Collections.unmodifiableSet(origenes);
    }

    /** Agrega un símbolo de entrada del que depende esta señal derivada. */
    public void agregarOrigen(String nombre) {
        if (nombre != null) origenes.add(nombre);
    }

    /** Devuelve la primera línea en la que se usa el símbolo, o {@code 0} si no se usa. */
    public int primerUso() {
        return primerUso;
    }

    /** Indica si el símbolo ha sido referenciado al menos una vez. */
    public boolean usado() {
        return primerUso > 0;
    }

    /** Registra la primera línea de uso del símbolo desde {@link TablaSimbolos}. */
    void registrarUso(int linea) {
        if (this.primerUso == 0) this.primerUso = linea;
    }

    /** Devuelve la etiqueta del {@link TipoSensor} o un guion si no tiene tipo. */
    public String nombreTipo() {
        return tipo == null ? "—" : tipo.etiqueta();
    }

    /** Devuelve la unidad física del {@link TipoSensor} o un guion si no aplica. */
    public String unidad() {
        return tipo == null ? "—" : tipo.unidad();
    }

    /** Formatea el valor del umbral como texto o devuelve un guion si no es umbral. */
    public String valorTexto() {
        if (clase != Clase.UMBRAL || valor == null) return "—";
        double v = valor;
        return (v == Math.floor(v) && !Double.isInfinite(v))
            ? String.valueOf((long) v)
            : String.valueOf(v);
    }

    /** Devuelve una representación textual resumida del símbolo con su clase y tipo. */
    @Override
    public String toString() {
        return nombre + " (" + clase + (tipo == null ? "" : "/" + tipo) + ")";
    }
}