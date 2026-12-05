package timotomata.parser.ast;

/**
 * Condicional estructurado con bloques:
 * <pre>
 *   si CONDICION entonces { ... }
 *   [sino si CONDICION2 entonces { ... }]
 *   [sino { ... }]
 * </pre>
 *
 * <p>{@link #sino} es {@code null} si no hay rama alternativa, un {@link Bloque}
 * si es {@code sino { ... }}, o un {@link SiBloque}/{@link Regla} si es
 * {@code sino si ...}.
 */
public class SiBloque implements Sentencia {
    public final Condicion condicion;
    public final Bloque entonces;
    public Sentencia sino;
    public final int linea;

    public SiBloque(Condicion condicion, Bloque entonces, Sentencia sino, int linea) {
        this.condicion = condicion;
        this.entonces = entonces;
        this.sino = sino;
        this.linea = linea;
    }

    @Override
    public int linea() {
        return linea;
    }
}
