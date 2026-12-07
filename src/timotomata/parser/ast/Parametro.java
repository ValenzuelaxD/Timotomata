package timotomata.parser.ast;

/**
 * Par clave-valor de un parámetro de operación dentro de {@link Calculo} ({@code amplitud}, {@code frecuencia}, {@code ventana}, {@code con}).
 * Producido por {@link timotomata.parser.Parser} y validado por {@code AnalizadorSemantico}.
 */
public class Parametro {
    // Nombre clave del parámetro y su valor léxico.
    public String nombre;
    public String valor;

    /** Crea un parámetro de operación con su nombre y valor léxico. */
    public Parametro(String nombre, String valor) {
        this.nombre = nombre;
        this.valor = valor;
    }

    /** Devuelve la representación textual {@code nombre valor} del parámetro. */
    public String toString() {
        return nombre + " " + valor;
    }
}
