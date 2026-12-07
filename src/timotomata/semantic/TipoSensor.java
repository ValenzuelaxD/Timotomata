package timotomata.semantic;

import java.util.Locale;

/**
 * Ficha técnica de los tipos físicos de sensor declarables en Timotomata (unidad, rango, muestreo, banda y ventana mínima).
 * Asociado a cada {@link timotomata.simbolos.Simbolo} durante el parseo y consultado por {@link AnalizadorSemantico} y el generador de código.
 */
public enum TipoSensor {

    // Constantes de tipos físicos de sensor con su ficha técnica.
    ELECTRICO("V", 0.0, 250.0, 100.0, 50.0, 5),
    TERMICO("°C", -40.0, 125.0, 0.1, 0.05, 20),
    LUMINICO("lux", 0.0, 10000.0, 10.0, 5.0, 3),
    MECANICO("mm/s", 0.0, 50.0, 2000.0, 1000.0, 3),
    QUIMICO("pH", 0.0, 14.0, 0.01, 0.005, 50),
    HIDRAULICO("bar", 0.0, 400.0, 1.0, 0.5, 10);

    // Propiedades físicas y de muestreo del sensor.
    private final String unidad;
    private final double rangoMin;
    private final double rangoMax;
    private final double frecuenciaMuestreo;
    private final double bandaMaxima;
    private final int ventanaMinima;

    /** Inicializa la ficha técnica de un tipo físico de sensor. */
    TipoSensor(String unidad, double rangoMin, double rangoMax,
               double frecuenciaMuestreo, double bandaMaxima, int ventanaMinima) {
        this.unidad = unidad;
        this.rangoMin = rangoMin;
        this.rangoMax = rangoMax;
        this.frecuenciaMuestreo = frecuenciaMuestreo;
        this.bandaMaxima = bandaMaxima;
        this.ventanaMinima = ventanaMinima;
    }

    /** Devuelve la unidad física de medición del sensor. */
    public String unidad() {
        return unidad;
    }

    /** Devuelve el límite inferior del rango representable del sensor. */
    public double rangoMin() {
        return rangoMin;
    }

    /** Devuelve el límite superior del rango representable del sensor. */
    public double rangoMax() {
        return rangoMax;
    }

    /** Devuelve la frecuencia nominal de muestreo del transductor en Hz. */
    public double frecuenciaMuestreo() {
        return frecuenciaMuestreo;
    }

    /** Devuelve la frecuencia máxima observable por el transductor en Hz. */
    public double bandaMaxima() {
        return bandaMaxima;
    }

    /** Devuelve el tamaño mínimo de ventana en muestras requerido por el sensor. */
    public int ventanaMinima() {
        return ventanaMinima;
    }

    /** Calcula el periodo nominal de muestreo en segundos. */
    public double periodoMuestreo() {
        return 1.0 / frecuenciaMuestreo;
    }

    /** Devuelve el nombre del tipo de sensor en mayúsculas. */
    public String etiqueta() {
        return name().toUpperCase(Locale.ROOT);
    }

    /** Devuelve {@code true} si la frecuencia (Hz) es positiva y está dentro de la banda del sensor. */
    public boolean frecuenciaObservable(double frecuenciaHz) {
        return frecuenciaHz > 0 && frecuenciaHz <= bandaMaxima;
    }

    /** Indica si el valor dado está dentro del rango físico {@code [rangoMin, rangoMax]}. */
    public boolean enRango(double valor) {
        return valor >= rangoMin && valor <= rangoMax;
    }

    /** Resuelve un lexema de tipo de sensor a su constante, o {@code null} si no es válido. */
    public static TipoSensor deLexema(String lexema) {
        if (lexema == null) return null;
        try {
            return valueOf(lexema.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Devuelve todos los nombres de tipos de sensor separados por comas. */
    public static String listaNombres() {
        StringBuilder sb = new StringBuilder();
        for (TipoSensor t : values()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(t.etiqueta());
        }
        return sb.toString();
    }
}