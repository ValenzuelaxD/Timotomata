package timotomata.parser.ast;

import java.util.ArrayList;
import java.util.List;

/**
 * Hoja booleana del AST que compara dos {@link Expresion} mediante un operador relacional.
 * Producida por {@link timotomata.parser.Parser} y evaluada por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Comparacion extends Condicion {

    // Operandos izquierdo y derecho y operador relacional de la comparación.
    public Expresion izquierda;
    public String operador;
    public Expresion derecha;

    /** Crea una comparación relacional entre dos nodos {@link Expresion}. */
    public Comparacion(Expresion izquierda, String operador, Expresion derecha) {
        this.izquierda = izquierda;
        this.operador = operador;
        this.derecha = derecha;
    }

    /** Recolecta las variables leídas en ambos lados mediante {@link Expressiones}. */
    @Override
    public List<String> variables() {
        List<String> r = new ArrayList<>();
        Expressiones.recoger(izquierda, r);
        Expressiones.recoger(this.derecha, r);
        return r;
    }

    /** Devuelve la representación textual de la comparación relacional. */
    @Override
    public String toString() {
        return izquierda + " " + operador + " " + derecha;
    }
}