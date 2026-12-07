package timotomata.parser.ast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import timotomata.semantic.TipoSensor;
import timotomata.simbolos.TablaSimbolos;

/**
 * Nodo raíz del AST que agrupa declaraciones, sentencias ejecutables y la {@link TablaSimbolos} del programa.
 * Construido por {@link timotomata.parser.Parser} y consumido por {@code AnalizadorSemantico},
 * {@code GeneradorCuadruplos} y {@code AppController}.
 */
public class Programa {

    // Colecciones principales de sensores, umbrales, reglas y cálculos del programa.
    public List<String> sensores = new ArrayList<>();
    public Map<String, Double> umbrales = new LinkedHashMap<>();
    public List<Regla> reglas = new ArrayList<>();
    public List<Calculo> calculos = new ArrayList<>();

    // Lista de actuadores declarados y sentencias ejecutables en orden de aparición.
    public List<String> actuadores = new ArrayList<>();
    public List<Sentencia> sentencias = new ArrayList<>();

    // Declaraciones detalladas de sensores y configuración de estados inicial/defecto.
    public List<Sensor> sensoresDeclarados = new ArrayList<>();
    public String estadoInicial;
    public int lineaEstadoInicial;
    public String estadoPorDefecto;
    public int lineaEstadoPorDefecto;

    // Periodo de muestreo en segundos (reloj del programa).
    public Double muestreo;
    public int lineaMuestreo;

    // Tabla de símbolos construida durante el análisis sintáctico y semántico.
    public TablaSimbolos simbolos = new TablaSimbolos();

    /** Busca un {@link Sensor} declarado por nombre o devuelve {@code null} si no existe. */
    public Sensor sensor(String nombre) {
        for (Sensor s : sensoresDeclarados) {
            if (s.nombre().equals(nombre)) return s;
        }
        return null;
    }

    /** Resuelve el tipo físico desde {@link #simbolos} (incluye señales derivadas) con respaldo en {@link #sensoresDeclarados}. */
    public TipoSensor tipoDe(String nombre) {
        TipoSensor t = simbolos.tipoDe(nombre);
        if (t != null) return t;
        Sensor s = sensor(nombre);
        return s == null ? null : s.tipo();
    }

    /**
     * Todos los cálculos del programa, incluidos los anidados dentro de bloques
     * {@code si ... { ... }}, en orden de aparición y sin duplicados.
     */
    public List<Calculo> todosLosCalculos() {
        List<Calculo> acc = new ArrayList<>();
        java.util.Set<Calculo> vistos = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Calculo c : calculos) {
            if (c != null && vistos.add(c)) acc.add(c);
        }
        for (Sentencia s : sentencias) {
            recolectarCalculos(s, acc, vistos);
        }
        return acc;
    }

    /** Recorre recursivamente sentencias y bloques agregando nodos {@link Calculo} sin duplicados. */
    private static void recolectarCalculos(Sentencia s, List<Calculo> acc, java.util.Set<Calculo> vistos) {
        if (s == null) return;
        if (s instanceof Calculo c) {
            if (vistos.add(c)) acc.add(c);
        } else if (s instanceof Bloque b) {
            for (Sentencia hija : b.sentencias) recolectarCalculos(hija, acc, vistos);
        } else if (s instanceof SiBloque sb) {
            recolectarCalculos(sb.entonces, acc, vistos);
            recolectarCalculos(sb.sino, acc, vistos);
        }
    }

    /** Imprime en salida estándar un resumen de sensores, umbrales, reglas y cálculos del programa. */
    public void imprimir() {
        System.out.println("Programa");
        System.out.println("  Sensores: " + sensores);
        System.out.println("  Umbrales: " + umbrales);
        if (estadoInicial != null) System.out.println("  Estado inicial: " + estadoInicial);
        if (estadoPorDefecto != null) System.out.println("  Estado por defecto: " + estadoPorDefecto);
        System.out.println("  Reglas:");
        for (Regla r : reglas) {
            System.out.println("    si " + r.condicion + " entonces estado = " + r.estado);
        }
        System.out.println("  Calculos:");
        for (Calculo c : calculos) {
            System.out.println("    " + c);
        }
    }
}