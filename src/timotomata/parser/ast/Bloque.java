package timotomata.parser.ast;

import java.util.ArrayList;
import java.util.List;

/**
 * Bloque AST de sentencias delimitado por llaves ({@code { ... }}).
 * Producido por {@link timotomata.parser.Parser} y recorrido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Bloque implements Sentencia {
    // Lista de sentencias contenidas y línea de apertura del bloque.
    public final List<Sentencia> sentencias = new ArrayList<>();
    public final int linea;

    /** Crea un bloque de sentencias iniciado en la línea indicada. */
    public Bloque(int linea) {
        this.linea = linea;
    }

    /** Devuelve la línea fuente de apertura del bloque. */
    @Override
    public int linea() {
        return linea;
    }
}
