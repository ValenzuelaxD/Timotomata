package timotomata.simbolos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import timotomata.semantic.TipoSensor;

/**
 * Tabla única de símbolos del programa en orden de declaración, junto con el registro de redeclaraciones.
 * Poblada por el {@code Parser} y consultada por {@link timotomata.semantic.AnalizadorSemantico},
 * {@link timotomata.intermedio.GeneradorCuadruplos} y la interfaz.
 */
public class TablaSimbolos {

    // Mapa de símbolos declarados y registro de redeclaraciones.
    private final Map<String, Simbolo> simbolos = new LinkedHashMap<>();
    private final List<Duplicado> duplicados = new ArrayList<>();

    /** Registro de una redeclaración de nombre para su reporte en la fase semántica. */
    public record Duplicado(String nombre, Simbolo.Clase clase,
                            int lineaOriginal, int lineaRepetida) { }

    /** Devuelve la lista inmutable de redeclaraciones {@link Duplicado} detectadas. */
    public List<Duplicado> duplicados() {
        return Collections.unmodifiableList(duplicados);
    }

    /** Inserta un nuevo {@link Simbolo} o registra un {@link Duplicado} si el nombre ya existe. */
    private Simbolo registrar(String nombre, Simbolo.Clase clase,
                              TipoSensor tipo, Double valor, int linea) {
        Simbolo previo = simbolos.get(nombre);
        if (previo != null) {
            duplicados.add(new Duplicado(nombre, clase, previo.linea(), linea));
            return previo;
        }
        Simbolo s = new Simbolo(nombre, clase, tipo, valor, linea);
        simbolos.put(nombre, s);
        return s;
    }

    /** Registra un símbolo de clase {@link Simbolo.Clase#SENSOR} con su {@link TipoSensor}. */
    public Simbolo declararSensor(String nombre, TipoSensor tipo, int linea) {
        return registrar(nombre, Simbolo.Clase.SENSOR, tipo, null, linea);
    }

    /** Registra un símbolo de clase {@link Simbolo.Clase#UMBRAL} con su valor numérico. */
    public Simbolo declararUmbral(String nombre, TipoSensor tipo, double valor, int linea) {
        return registrar(nombre, Simbolo.Clase.UMBRAL, tipo, valor, linea);
    }

    /** Registra un símbolo de clase {@link Simbolo.Clase#SENAL} derivada. */
    public Simbolo declararSenal(String nombre, TipoSensor tipo, int linea) {
        return registrar(nombre, Simbolo.Clase.SENAL, tipo, null, linea);
    }

    /** Registra un símbolo de clase {@link Simbolo.Clase#ACTUADOR}. */
    public Simbolo declararActuador(String nombre, int linea) {
        return registrar(nombre, Simbolo.Clase.ACTUADOR, null, null, linea);
    }

    /** Registra las dependencias de entrada ({@code origenes}) de una señal derivada. */
    public void registrarCalculo(String destino, Collection<String> origenes) {
        Simbolo s = simbolos.get(destino);
        if (s == null) return;
        for (String o : origenes) {
            s.agregarOrigen(o);
        }
    }

    /** Devuelve el grafo de dependencias de señales derivadas hacia sus orígenes. */
    public Map<String, Set<String>> grafoDependencias() {
        Map<String, Set<String>> g = new LinkedHashMap<>();
        for (Simbolo s : simbolos.values()) {
            if (s.clase() == Simbolo.Clase.SENAL && !s.origenes().isEmpty()) {
                g.put(s.nombre(), s.origenes());
            }
        }
        return Collections.unmodifiableMap(g);
    }

    /** Busca un {@link Simbolo} por nombre o devuelve {@code null} si no existe. */
    public Simbolo buscar(String nombre) {
        return simbolos.get(nombre);
    }

    /** Indica si el identificador ya fue declarado en la tabla. */
    public boolean declarado(String nombre) {
        return simbolos.containsKey(nombre);
    }

    /** Registra la primera línea de uso de un {@link Simbolo} existente. */
    public void registrarUso(String nombre, int linea) {
        Simbolo s = simbolos.get(nombre);
        if (s != null) s.registrarUso(linea);
    }

    /** Devuelve todos los {@link Simbolo} declarados en orden de inserción. */
    public Collection<Simbolo> todos() {
        return Collections.unmodifiableCollection(simbolos.values());
    }

    /** Devuelve el {@link TipoSensor} de un símbolo declarado, o {@code null}. */
    public TipoSensor tipoDe(String nombre) {
        Simbolo s = simbolos.get(nombre);
        return s == null ? null : s.tipo();
    }

    /** Devuelve el valor numérico de un umbral declarado, o {@code null} si no es umbral. */
    public Double valorDe(String nombre) {
        Simbolo s = simbolos.get(nombre);
        return s == null || s.clase() != Simbolo.Clase.UMBRAL ? null : s.valor();
    }

    /** Devuelve la cantidad total de símbolos declarados en la tabla. */
    public int tamano() {
        return simbolos.size();
    }

    /** Indica si la tabla no contiene símbolos declarados. */
    public boolean vacia() {
        return simbolos.isEmpty();
    }

    /** Elimina todos los símbolos y duplicados almacenados en la tabla. */
    public void limpiar() {
        simbolos.clear();
        duplicados.clear();
    }

    /** Imprime la tabla de símbolos formateada en la salida estándar. */
    public void imprimir() {
        System.out.println("Tabla de simbolos (" + simbolos.size() + ")");
        for (Simbolo s : simbolos.values()) {
            System.out.printf("  %-14s %-7s %-10s %-8s linea %d%n",
                s.nombre(), s.clase(), s.nombreTipo(), s.valorTexto(), s.linea());
        }
    }
}