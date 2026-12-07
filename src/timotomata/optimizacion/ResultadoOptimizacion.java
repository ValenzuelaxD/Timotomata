package timotomata.optimizacion;

import java.util.LinkedHashMap;
import java.util.Map;

import timotomata.intermedio.Cuadruplo;
import timotomata.intermedio.TablaCuadruplos;

/**
 * Resultado inmutable producido por {@link OptimizadorCuadruplos} al optimizar
 * una {@link TablaCuadruplos}. Conserva la tabla original, la optimizada, las
 * métricas comparativas (antes vs. después) y el conteo por técnica aplicada.
 */
public final class ResultadoOptimizacion {

    // Tablas y métricas comparativas antes vs. después de optimizar
    public final TablaCuadruplos original;
    public final TablaCuadruplos optimizada;

    public final int cuadruplosAntes;
    public final int cuadruplosDespues;
    public final int temporalesAntes;
    public final int temporalesDespues;
    public final int saltosAntes;
    public final int saltosDespues;
    public final int etiquetasAntes;
    public final int etiquetasDespues;
    public final int pasadas;

    // Contadores de transformaciones aplicadas por técnica
    public final int propagacionConstantes;
    public final int plegadoConstantes;
    public final int simplificacionAlgebraica;
    public final int reduccionFuerza;
    public final int subexpresionesComunes;
    public final int propagacionCopias;
    public final int mirillaSaltos;
    public final int mirillaFusiones;
    public final int codigoMuerto;

    /** Construye el resumen inmutable calculando métricas sobre las {@link TablaCuadruplos} antes y después. */
    public ResultadoOptimizacion(
            TablaCuadruplos original,
            TablaCuadruplos optimizada,
            int pasadas,
            int propagacionConstantes,
            int plegadoConstantes,
            int simplificacionAlgebraica,
            int reduccionFuerza,
            int subexpresionesComunes,
            int propagacionCopias,
            int mirillaSaltos,
            int mirillaFusiones,
            int codigoMuerto) {
        // Guarda tablas y calcula conteos comparativos de cuádruplos, temporales, saltos y etiquetas
        this.original = original;
        this.optimizada = optimizada;
        this.pasadas = pasadas;

        this.cuadruplosAntes = original.size();
        this.cuadruplosDespues = optimizada.size();
        this.temporalesAntes = contarTemporales(original);
        this.temporalesDespues = contarTemporales(optimizada);
        this.saltosAntes = contarSaltos(original);
        this.saltosDespues = contarSaltos(optimizada);
        this.etiquetasAntes = contarEtiquetas(original);
        this.etiquetasDespues = contarEtiquetas(optimizada);

        // Registra el desglose de transformaciones aplicadas por técnica
        this.propagacionConstantes = propagacionConstantes;
        this.plegadoConstantes = plegadoConstantes;
        this.simplificacionAlgebraica = simplificacionAlgebraica;
        this.reduccionFuerza = reduccionFuerza;
        this.subexpresionesComunes = subexpresionesComunes;
        this.propagacionCopias = propagacionCopias;
        this.mirillaSaltos = mirillaSaltos;
        this.mirillaFusiones = mirillaFusiones;
        this.codigoMuerto = codigoMuerto;
    }

    /** Porcentaje de reducción de cuádruplos (0.0 a 100.0). */
    public double porcentajeReduccionCuadruplos() {
        if (cuadruplosAntes == 0) return 0.0;
        return ((cuadruplosAntes - cuadruplosDespues) * 100.0) / cuadruplosAntes;
    }

    /** Porcentaje de reducción de temporales (0.0 a 100.0). */
    public double porcentajeReduccionTemporales() {
        if (temporalesAntes == 0) return 0.0;
        return ((temporalesAntes - temporalesDespues) * 100.0) / temporalesAntes;
    }

    /** Total de transformaciones individuales aplicadas. */
    public int totalTransformaciones() {
        return propagacionConstantes + plegadoConstantes + simplificacionAlgebraica
            + reduccionFuerza + subexpresionesComunes + propagacionCopias
            + mirillaSaltos + mirillaFusiones + codigoMuerto;
    }

    /** Desglose ordenado de las técnicas que aplicaron al menos una vez. */
    public Map<String, Integer> desgloseTecnicas() {
        Map<String, Integer> mapa = new LinkedHashMap<>();
        agregarSiPositivo(mapa, "Mirilla (saltos)", mirillaSaltos);
        agregarSiPositivo(mapa, "Mirilla (fusión temp.)", mirillaFusiones);
        agregarSiPositivo(mapa, "Propagación cte.", propagacionConstantes);
        agregarSiPositivo(mapa, "Plegado cte.", plegadoConstantes);
        agregarSiPositivo(mapa, "Subexpr. comunes", subexpresionesComunes);
        agregarSiPositivo(mapa, "Reducción fuerza", reduccionFuerza);
        agregarSiPositivo(mapa, "Simplif. algebraica", simplificacionAlgebraica);
        agregarSiPositivo(mapa, "Propagación copias", propagacionCopias);
        agregarSiPositivo(mapa, "Código muerto", codigoMuerto);
        return mapa;
    }

    /** Registra la técnica en el mapa de desglose solo si aplicó al menos una vez. */
    private static void agregarSiPositivo(Map<String, Integer> mapa, String nombre, int n) {
        if (n > 0) mapa.put(nombre, n);
    }

    /** Cuenta los temporales distintos referenciados en una {@link TablaCuadruplos}. */
    private static int contarTemporales(TablaCuadruplos tabla) {
        java.util.Set<String> temps = new java.util.HashSet<>();
        for (Cuadruplo c : tabla.cuadruplos()) {
            if (esTemporal(c.resultado)) temps.add(c.resultado);
            if (esTemporal(c.arg1)) temps.add(c.arg1);
            if (esTemporal(c.arg2)) temps.add(c.arg2);
        }
        return temps.size();
    }

    /** Cuenta las instrucciones de salto ({@code GOTO}, {@code JT}, {@code JF}) en la tabla. */
    private static int contarSaltos(TablaCuadruplos tabla) {
        int n = 0;
        for (Cuadruplo c : tabla.cuadruplos()) {
            if ("GOTO".equals(c.op) || "JT".equals(c.op) || "JF".equals(c.op)) n++;
        }
        return n;
    }

    /** Cuenta las declaraciones de etiqueta ({@code LABEL}) en la tabla. */
    private static int contarEtiquetas(TablaCuadruplos tabla) {
        int n = 0;
        for (Cuadruplo c : tabla.cuadruplos()) {
            if ("LABEL".equals(c.op)) n++;
        }
        return n;
    }

    /** Indica si el símbolo sigue el formato de temporal generado ({@code t<n>}). */
    static boolean esTemporal(String s) {
        if (s == null || s.length() < 2 || s.charAt(0) != 't') return false;
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }
}
