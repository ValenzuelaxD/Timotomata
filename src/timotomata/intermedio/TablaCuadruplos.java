package timotomata.intermedio;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Secuencia ordenada de {@link Cuadruplo} de un programa con generadores globales de temporales y etiquetas.
 * Construida por {@link GeneradorCuadruplos} y consumida por {@code OptimizadorCuadruplos} y la generación de código.
 */
public final class TablaCuadruplos {

    // Almacenamiento de cuádruplos, nombres reservados y contadores de generación
    private final List<Cuadruplo> lista = new ArrayList<>();
    private final Set<String> nombresReservados = new HashSet<>();
    private int contadorTemporales;
    private int contadorEtiquetas;

    /** Crea una tabla de cuádruplos vacía sin nombres reservados. */
    public TablaCuadruplos() { }

    /** Crea una tabla reservando los nombres de usuario para evitar colisiones con temporales. */
    public TablaCuadruplos(Collection<String> nombresUsuario) {
        if (nombresUsuario != null) {
            this.nombresReservados.addAll(nombresUsuario);
        }
    }

    /** Agrega una instrucción asignándole el siguiente índice secuencial. */
    public Cuadruplo emitir(String op, String arg1, String arg2,
                            String resultado, int linea) {
        Cuadruplo c = new Cuadruplo(lista.size(), op, arg1, arg2, resultado, linea);
        lista.add(c);
        return c;
    }

    /** Devuelve el siguiente temporal libre ({@code t0, t1, ...}) sin colisionar con identificadores del programa. */
    public String nuevoTemporal() {
        String nombre;
        do {
            nombre = "t" + contadorTemporales++;
        } while (nombresReservados.contains(nombre));
        return nombre;
    }

    /** Devuelve la siguiente etiqueta libre ({@code L1, L2, ...}). */
    public String nuevaEtiqueta() {
        return "L" + (++contadorEtiquetas);
    }

    /** Devuelve una copia inmutable de la lista de {@link Cuadruplo} emitidos. */
    public List<Cuadruplo> cuadruplos() {
        return List.copyOf(lista);
    }

    /** Devuelve el número total de cuádruplos almacenados en la tabla. */
    public int size() {
        return lista.size();
    }

    /** Concatena la representación textual de todos los cuádruplos línea por línea. */
    public String texto() {
        StringBuilder sb = new StringBuilder();
        for (Cuadruplo c : lista) {
            sb.append(c).append(System.lineSeparator());
        }
        return sb.toString();
    }

    /** Devuelve el listado completo de cuádruplos en formato de texto. */
    @Override
    public String toString() {
        return texto();
    }
}
