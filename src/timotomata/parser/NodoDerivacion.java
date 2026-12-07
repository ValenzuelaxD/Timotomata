package timotomata.parser;

import java.util.*;

/**
 * Nodo del árbol de derivación sintáctico (distinto del AST).
 * Producido por {@link Parser} durante el análisis LL(1) y mostrado en la interfaz ({@code AppController}).
 */
public class NodoDerivacion {
    // Etiqueta, hijos y marca de nodo sintético del árbol de derivación.
    public String valor;
    public List<NodoDerivacion> hijos = new ArrayList<>();
    public boolean sintetico = false;

    /** Crea un nodo del árbol de derivación con la etiqueta indicada. */
    public NodoDerivacion(String valor) {
        this.valor = valor;
    }

    /** Añade un nodo hijo no nulo a este nodo de derivación. */
    public void agregarHijo(NodoDerivacion hijo) {
        if (hijo != null) {
            hijos.add(hijo);
        }
    }

    /** Devuelve la etiqueta textual del nodo. */
    public String getValor() { return valor; }
    /** Devuelve la lista de nodos hijos en orden de derivación. */
    public List<NodoDerivacion> getHijos() { return hijos; }
}
