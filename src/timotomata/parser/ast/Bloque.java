package timotomata.parser.ast;

import java.util.ArrayList;
import java.util.List;

/** Bloque de sentencias delimitado por llaves {@code { ... }}. */
public class Bloque implements Sentencia {
    public final List<Sentencia> sentencias = new ArrayList<>();
    public final int linea;

    public Bloque(int linea) {
        this.linea = linea;
    }

    @Override
    public int linea() {
        return linea;
    }
}
