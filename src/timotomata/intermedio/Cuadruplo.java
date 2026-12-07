package timotomata.intermedio;

/**
 * Instrucción de código intermedio con formato {@code (op, arg1, arg2, resultado)} y línea de origen.
 * Almacenada en {@link TablaCuadruplos}, producida por {@link GeneradorCuadruplos} y consumida por el optimizador.
 */
public final class Cuadruplo {

    // Campos inmutables del cuádruplo y su línea de origen.
    public final int indice;
    public final String op;
    public final String arg1;
    public final String arg2;
    public final String resultado;
    public final int linea;

    /** Crea un cuádruplo con su índice secuencial, operador, operandos, resultado y línea. */
    public Cuadruplo(int indice, String op, String arg1, String arg2,
                     String resultado, int linea) {
        this.indice = indice;
        this.op = op;
        this.arg1 = arg1;
        this.arg2 = arg2;
        this.resultado = resultado;
        this.linea = linea;
    }

    /** Normaliza un campo nulo o vacío devolviendo {@code "-"} para su visualización. */
    private static String campo(String valor) {
        return valor == null || valor.isEmpty() ? "-" : valor;
    }

    /** Devuelve el índice secuencial del cuádruplo dentro de {@link TablaCuadruplos}. */
    public int getIndice() { return indice; }
    /** Devuelve el operador del cuádruplo o {@code "-"} si está vacío. */
    public String getOp() { return campo(op); }
    /** Devuelve el primer operando o {@code "-"} si está vacío. */
    public String getArg1() { return campo(arg1); }
    /** Devuelve el segundo operando o {@code "-"} si está vacío. */
    public String getArg2() { return campo(arg2); }
    /** Devuelve el destino o resultado del cuádruplo, o {@code "-"} si está vacío. */
    public String getResultado() { return campo(resultado); }
    /** Devuelve el número de línea fuente asociada al cuádruplo. */
    public int getLinea() { return linea; }

    /** Formatea el cuádruplo como {@code indice: (op, arg1, arg2, resultado)}. */
    @Override
    public String toString() {
        return String.format("%3d: (%s, %s, %s, %s)",
            indice, getOp(), getArg1(), getArg2(), getResultado());
    }
}
