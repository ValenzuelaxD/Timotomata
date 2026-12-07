package timotomata.semantic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Representa uniones disjuntas de intervalos reales en forma canónica (ordenados y sin solapamientos).
 * Utilizada por {@link AnalizadorSemantico} para detectar solapamientos y contradicciones entre reglas.
 */
public final class Intervalos {

    /** Constructor privado para evitar la instanciación de esta clase utilitaria. */
    private Intervalos() { }

    // Constantes que representan el conjunto universo y el conjunto vacío.
    public static final List<Intervalo> UNIVERSO = List.of(
        new Intervalo(Double.NEGATIVE_INFINITY, true, Double.POSITIVE_INFINITY, true));

    public static final List<Intervalo> VACIO = List.of();

    /** Intervalo real inmutable con extremos opcionalmente inclusivos. */
    public record Intervalo(double lo, boolean loInc, double hi, boolean hiInc) {

        /** Indica si el valor real {@code v} pertenece a este intervalo. */
        public boolean contiene(double v) {
            if (v < lo) return false;
            if (v > hi) return false;
            if (v == lo && !loInc) return false;
            if (v == hi && !hiInc) return false;
            return true;
        }

        /** Indica si el intervalo no contiene ningún valor real válido. */
        public boolean esVacio() {
            return lo > hi || (lo == hi && !(loInc && hiInc));
        }

        /** Representa el intervalo en notación matemática estándar con corchetes o paréntesis. */
        @Override
        public String toString() {
            String inf = lo == Double.NEGATIVE_INFINITY ? "-inf" : formato(lo);
            String sup = hi == Double.POSITIVE_INFINITY ? "+inf" : formato(hi);
            return (loInc ? "[" : "(") + inf + ", " + sup + (hiInc ? "]" : ")");
        }

        /** Formatea un extremo numérico sin decimales cuando es entero exacto. */
        private static String formato(double v) {
            if (v == Math.floor(v) && !Double.isInfinite(v)) {
                return String.valueOf((long) v);
            }
            return String.valueOf(v);
        }
    }

    /** Construye el conjunto definido por un operador relacional contra una constante. */
    public static List<Intervalo> deOperador(String op, double c) {
        List<Intervalo> r = new ArrayList<>();
        switch (op) {
            case ">"  -> r.add(new Intervalo(c, false, Double.POSITIVE_INFINITY, true));
            case ">=" -> r.add(new Intervalo(c, true,  Double.POSITIVE_INFINITY, true));
            case "<"  -> r.add(new Intervalo(Double.NEGATIVE_INFINITY, true, c, false));
            case "<=" -> r.add(new Intervalo(Double.NEGATIVE_INFINITY, true, c, true));
            case "==" -> r.add(new Intervalo(c, true, c, true));
            case "!=" -> {
                r.add(new Intervalo(Double.NEGATIVE_INFINITY, true, c, false));
                r.add(new Intervalo(c, false, Double.POSITIVE_INFINITY, true));
            }
            default -> { }
        }
        return canonica(r);
    }

    /** Invierte un operador relacional: {@code a > b} es {@code b < a}. */
    public static String invertirOperador(String op) {
        return switch (op) {
            case ">"  -> "<";
            case ">=" -> "<=";
            case "<"  -> ">";
            case "<=" -> ">=";
            default   -> op;
        };
    }

    /** Indica si el conjunto de intervalos está vacío. */
    public static boolean esVacio(List<Intervalo> a) {
        return a.isEmpty();
    }

    /** Devuelve la unión canónica de dos conjuntos de intervalos. */
    public static List<Intervalo> unir(List<Intervalo> a, List<Intervalo> b) {
        List<Intervalo> r = new ArrayList<>(a);
        r.addAll(b);
        return canonica(r);
    }

    /** Devuelve la intersección canónica de dos conjuntos de intervalos. */
    public static List<Intervalo> interseccion(List<Intervalo> a, List<Intervalo> b) {
        List<Intervalo> r = new ArrayList<>();
        for (Intervalo x : a) {
            for (Intervalo y : b) {
                Intervalo i = cruzar(x, y);
                if (i != null && !i.esVacio()) r.add(i);
            }
        }
        return canonica(r);
    }

    /** Calcula el complemento en los reales de un conjunto de intervalos. */
    public static List<Intervalo> complemento(List<Intervalo> a) {
        List<Intervalo> r = new ArrayList<>();
        double lo = Double.NEGATIVE_INFINITY;
        boolean loInc = true;

        // Extrae los huecos entre intervalos canónicos y el tramo final hasta +infinito
        for (Intervalo x : canonica(a)) {
            Intervalo hueco = new Intervalo(lo, loInc, x.lo(), !x.loInc());
            if (!hueco.esVacio()) r.add(hueco);
            lo = x.hi();
            loInc = !x.hiInc();
        }
        Intervalo cola = new Intervalo(lo, loInc, Double.POSITIVE_INFINITY, true);
        if (!cola.esVacio()) r.add(cola);
        return r;
    }

    /** Devuelve {@code true} si {@code a} contiene completamente a {@code b}. */
    public static boolean cubre(List<Intervalo> a, List<Intervalo> b) {
        if (b.isEmpty()) return true;
        if (a.isEmpty()) return false;
        List<Intervalo> falta = interseccion(b, complemento(a));
        return falta.isEmpty();
    }

    /** Devuelve {@code true} si ambos conjuntos comparten al menos un valor. */
    public static boolean solapan(List<Intervalo> a, List<Intervalo> b) {
        return !interseccion(a, b).isEmpty();
    }

    /** Formatea el conjunto como unión legible de intervalos separados por {@code U}. */
    public static String texto(List<Intervalo> a) {
        if (a.isEmpty()) return "(vacio)";
        StringBuilder sb = new StringBuilder();
        for (Intervalo i : a) {
            if (sb.length() > 0) sb.append(" U ");
            sb.append(i);
        }
        return sb.toString();
    }

    /** Calcula la intersección directa entre dos {@link Intervalo} individuales. */
    private static Intervalo cruzar(Intervalo a, Intervalo b) {
        double lo = Math.max(a.lo(), b.lo());
        boolean loInc;
        if (a.lo() == b.lo()) loInc = a.loInc() && b.loInc();
        else loInc = (a.lo() > b.lo()) ? a.loInc() : b.loInc();

        double hi = Math.min(a.hi(), b.hi());
        boolean hiInc;
        if (a.hi() == b.hi()) hiInc = a.hiInc() && b.hiInc();
        else hiInc = (a.hi() < b.hi()) ? a.hiInc() : b.hiInc();

        return new Intervalo(lo, loInc, hi, hiInc);
    }

    /** Normaliza la lista eliminando vacíos, ordenando y fusionando intervalos adyacentes o solapados. */
    private static List<Intervalo> canonica(List<Intervalo> entrada) {
        // Filtra intervalos vacíos y ordena por extremo inferior
        List<Intervalo> r = new ArrayList<>();
        for (Intervalo i : entrada) {
            if (!i.esVacio()) r.add(i);
        }
        r.sort(Comparator.comparingDouble(Intervalo::lo)
                          .thenComparing((a, b) -> Boolean.compare(b.loInc(), a.loInc()))
                          .thenComparingDouble(Intervalo::hi));

        // Fusiona intervalos solapados o adyacentes en la lista final
        List<Intervalo> out = new ArrayList<>();
        for (Intervalo i : r) {
            if (out.isEmpty()) {
                out.add(i);
                continue;
            }
            Intervalo ult = out.get(out.size() - 1);
            if (i.lo() < ult.hi() || (i.lo() == ult.hi() && (ult.hiInc() || i.loInc()))) {
                boolean nuevoHiInc;
                if (ult.hi() > i.hi()) nuevoHiInc = ult.hiInc();
                else if (i.hi() > ult.hi()) nuevoHiInc = i.hiInc();
                else nuevoHiInc = ult.hiInc() || i.hiInc();
                out.set(out.size() - 1, new Intervalo(
                    ult.lo(), ult.loInc(),
                    Math.max(ult.hi(), i.hi()),
                    nuevoHiInc));
            } else {
                out.add(i);
            }
        }
        return out;
    }
}