package timotomata.parser.ast;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Sentencia AST {@code calcular(OPERACION | EXPRESION, destino);} que declara y calcula una señal derivada.
 * Producida por {@link timotomata.parser.Parser} y consumida por {@code AnalizadorSemantico},
 * {@code GeneradorCuadruplos} y {@code AppController}.
 */
public class Calculo implements Sentencia {

    // Señal destino, operación o expresión, parámetros y línea de origen.
    public String destino;
    public String operacion;
    public Expresion expresion;
    public List<Parametro> parametros = new ArrayList<>();
    public int linea = 0;

    /** Devuelve la línea fuente donde inicia la sentencia {@code calcular}. */
    @Override
    public int linea() {
        return linea;
    }

    /** Crea un nodo {@link Calculo} vacío para ser poblado por {@link timotomata.parser.Parser}. */
    public Calculo() { }

    /** Crea un nodo {@link Calculo} con la operación indicada. */
    public Calculo(String operacion) {
        this.operacion = operacion;
    }

    /** Devuelve el nombre de la señal de destino producida por este cálculo. */
    public String resultado() {
        return destino;
    }

    /** Indica si este cálculo invoca una operación predefinida (seno, promedio, etc.). */
    public boolean esOperacion() {
        return operacion != null;
    }

    /** Indica si este cálculo evalúa una {@link Expresion} aritmética libre. */
    public boolean esExpresion() {
        return expresion != null;
    }

    /** Canales nombrados con {@code CON=}, en orden de aparición. */
    public List<String> canales() {
        List<String> r = new ArrayList<>();
        for (Parametro p : parametros) {
            if (esCon(p)) r.add(p.valor);
        }
        return r;
    }

    /** Primer canal de entrada ({@code CON=}), o {@code null} si no aplica. */
    public String canal() {
        List<String> c = canales();
        return c.isEmpty() ? null : c.get(0);
    }

    /** Comprueba si un {@link Parametro} corresponde al canal de entrada {@code con}. */
    private static boolean esCon(Parametro p) {
        return p.nombre != null && p.nombre.equalsIgnoreCase("con") && p.valor != null;
    }

    /** Símbolos de los que depende este cálculo (variables de expresión o canales {@code CON=}; vacío para generadores). */
    public Set<String> origenes() {
        Set<String> r = new LinkedHashSet<>();
        if (esExpresion()) {
            recorrerVariables(expresion, r);
            return r;
        }
        String op = operacion == null ? "" : operacion.toLowerCase();
        if (op.equals("seno") || op.equals("coseno") || op.equals("cuadrada")) {
            return r;
        }
        r.addAll(canales());
        return r;
    }

    /** Recolecta recursivamente los nombres de {@link Variable} usados en una {@link Expresion}. */
    private static void recorrerVariables(Expresion e, Set<String> acc) {
        if (e instanceof Variable v) {
            acc.add(v.nombre);
        } else if (e instanceof Binaria b) {
            recorrerVariables(b.izquierda, acc);
            recorrerVariables(b.derecha, acc);
        } else if (e instanceof Negacion n) {
            recorrerVariables(n.expresion, acc);
        } else if (e instanceof Abs a) {
            recorrerVariables(a.expresion, acc);
        }
    }

    /**
     * Requerimientos de memoria en tiempo de ejecución de un {@link Calculo}
     * (buffer circular de muestras o acumulador de fase), usados en generación de código y validación semántica.
     */
    public static class Memoria {
        // Tamaño del buffer circular en muestras e indicador de acumulador de fase.
        public final int muestras;
        public final boolean fase;

        /** Crea la descripción de memoria con tamaño de buffer de muestras e indicador de fase. */
        Memoria(int muestras, boolean fase) {
            this.muestras = muestras;
            this.fase = fase;
        }

        /** Indica si la operación requiere un buffer circular de muestras previas. */
        public boolean historico() {
            return muestras > 0;
        }

        /** Describe en texto el tipo de memoria requerida por el cálculo. */
        @Override
        public String toString() {
            if (historico()) return "buffer circular de " + muestras + " muestras";
            if (fase) return "acumulador de fase";
            return "ninguna";
        }
    }

    /** Memoria que requiere este cálculo: buffer circular ({@code VENTANA}) o fase acumulada. */
    public Memoria memoria() {
        if (esExpresion()) return new Memoria(0, false);
        if (operacion == null) return new Memoria(0, false);
        // Calcula el tamaño del buffer de ventana o activa el acumulador de fase según la operación
        switch (operacion.toLowerCase()) {
            case "promedio":
            case "maximo": {
                int v = 0;
                for (Parametro p : parametros) {
                    if (p.nombre != null && p.nombre.equalsIgnoreCase("ventana")) {
                        try {
                            v = (int) Math.floor(Double.parseDouble(p.valor));
                        } catch (NumberFormatException e) {
                            v = 0;
                        }
                    }
                }
                return new Memoria(Math.max(v, 0), false);
            }
            case "seno":
            case "coseno":
            case "cuadrada":
                return new Memoria(0, true);
            default:
                return new Memoria(0, false);
        }
    }

    /** Devuelve la representación textual de la sentencia {@code calcular(...)}. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("calcular(");
        if (esExpresion()) {
            sb.append(expresion);
        } else {
            sb.append(operacion).append('(');
            for (int i = 0; i < parametros.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(parametros.get(i));
            }
            sb.append(')');
        }
        sb.append(", ").append(destino).append(')');
        return sb.toString();
    }
}