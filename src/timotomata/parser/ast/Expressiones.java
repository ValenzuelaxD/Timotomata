package timotomata.parser.ast;

import java.util.List;

/**
 * Utilidad para recolectar los identificadores referenciados en un árbol de {@link Expresion}.
 * Usada por los nodos {@link Condicion} y por {@code AnalizadorSemantico}.
 */
public final class Expressiones {

    /** Constructor privado para evitar instanciación de esta clase utilitaria. */
    private Expressiones() { }

    /** Agrega a {@code acc} las variables de {@code e} sin repetir (ignora {@code null}). */
    public static void recoger(Expresion e, List<String> acc) {
        if (e == null) return;
        if (e instanceof Variable v) {
            if (!acc.contains(v.nombre)) acc.add(v.nombre);
        } else if (e instanceof Binaria b) {
            recoger(b.izquierda, acc);
            recoger(b.derecha, acc);
        } else if (e instanceof Negacion n) {
            recoger(n.expresion, acc);
        } else if (e instanceof Abs a) {
            recoger(a.expresion, acc);
        }
    }

    /** Variables de la expresión, en orden de aparición y sin repetir. */
    public static List<String> variables(Expresion e) {
        List<String> r = new java.util.ArrayList<>();
        recoger(e, r);
        return r;
    }
}