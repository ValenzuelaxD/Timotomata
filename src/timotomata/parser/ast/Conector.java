package timotomata.parser.ast;

import java.util.ArrayList;
import java.util.List;

/**
 * Nodo AST para la conjunción ({@code y}) o disyunción ({@code o}) de dos {@link Condicion}.
 * Producido por {@link timotomata.parser.Parser} (asociativo a la izquierda) y consumido por {@code AnalizadorSemantico} y {@code GeneradorCuadruplos}.
 */
public class Conector extends Condicion {

    /** Operador lógico del {@link Conector} ({@code y} / {@code o}). */
    public enum Tipo {
        // Constantes de conjunción lógica (Y) y disyunción lógica (O).
        Y("y"),
        O("o");

        // Palabra clave fuente asociada al conector lógico.
        private final String texto;

        /** Asocia el operador lógico con su texto fuente. */
        Tipo(String texto) {
            this.texto = texto;
        }

        /** Devuelve la palabra clave del operador ({@code y} u {@code o}). */
        @Override
        public String toString() {
            return texto;
        }
    }

    // Tipo de operador lógico y subcondiciones izquierda y derecha.
    public Tipo tipo;
    public Condicion izquierda;
    public Condicion derecha;

    /** Crea un nodo conector lógico que combina dos {@link Condicion}. */
    public Conector(Tipo tipo, Condicion izquierda, Condicion derecha) {
        this.tipo = tipo;
        this.izquierda = izquierda;
        this.derecha = derecha;
    }

    /** Une sin duplicados las variables leídas por ambas subcondiciones. */
    @Override
    public List<String> variables() {
        List<String> r = new ArrayList<>(izquierda.variables());
        for (String v : derecha.variables()) {
            if (!r.contains(v)) r.add(v);
        }
        return r;
    }

    /** Devuelve la representación parentizada de la condición compuesta. */
    @Override
    public String toString() {
        return "(" + izquierda + " " + tipo + " " + derecha + ")";
    }
}