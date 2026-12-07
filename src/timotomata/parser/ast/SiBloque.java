package timotomata.parser.ast;

/**
 * Condicional estructurado del AST ({@code si CONDICION entonces { ... } [sino ...]}).
 * Producido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 * {@link #sino} es {@code null}, un {@link Bloque}, o un {@link SiBloque}/{@link Regla} para {@code sino si}.
 */
public class SiBloque implements Sentencia {
    // Condición, bloque entonces, rama sino opcional y línea fuente.
    public final Condicion condicion;
    public final Bloque entonces;
    public Sentencia sino;
    public final int linea;

    /** Crea un condicional estructurado con su {@link Condicion}, {@link Bloque} verdadero, rama {@code sino} y línea. */
    public SiBloque(Condicion condicion, Bloque entonces, Sentencia sino, int linea) {
        this.condicion = condicion;
        this.entonces = entonces;
        this.sino = sino;
        this.linea = linea;
    }

    /** Devuelve la línea fuente donde inicia el condicional {@code si}. */
    @Override
    public int linea() {
        return linea;
    }
}
