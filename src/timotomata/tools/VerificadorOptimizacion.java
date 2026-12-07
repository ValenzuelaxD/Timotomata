package timotomata.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import timotomata.intermedio.Cuadruplo;
import timotomata.intermedio.GeneradorCuadruplos;
import timotomata.intermedio.TablaCuadruplos;
import timotomata.lexer.Lexer;
import timotomata.lexer.Token;
import timotomata.optimizacion.OptimizadorCuadruplos;
import timotomata.optimizacion.ResultadoOptimizacion;
import timotomata.parser.Parser;
import timotomata.parser.ast.Programa;
import timotomata.parser.ast.Sensor;
import timotomata.semantic.AnalizadorSemantico;

/**
 * Herramienta de verificación que compara la {@link TablaCuadruplos} original de
 * {@link GeneradorCuadruplos} contra la versión optimizada por {@link OptimizadorCuadruplos}.
 * Valida invariantes estructurales y comprueba equivalencia semántica ejecutando ambas
 * tablas en un intérprete determinista sobre vectores de sensores y estados iniciales.
 */
public final class VerificadorOptimizacion {

    // Estados posibles de prueba, cantidad de vectores y límite de pasos del intérprete
    private static final String[] ESTADOS = { "NORMAL", "PICO", "CAIDA", "INESTABLE" };
    private static final int VECTORES_POR_PROGRAMA = 200;
    private static final int MAX_PASOS = 10_000;

    /** Compila, optimiza y verifica estructura y equivalencia semántica sobre cada archivo recibido. */
    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("uso: VerificadorOptimizacion <archivo1.txt> [mas archivos...]");
            System.exit(2);
        }

        int probados = 0;
        int fallos = 0;
        int omitidos = 0;

        for (String arg : args) {
            // Lee y compila el archivo, omitiendo los que tienen errores esperados
            Path p = Path.of(arg);
            if (!Files.isReadable(p)) {
                System.err.println("[ERROR] No se puede leer: " + p);
                fallos++;
                continue;
            }
            String fuente = Files.readString(p, StandardCharsets.UTF_8);

            Lexer lexer = new Lexer(fuente);
            List<Token> tokens = lexer.escanear();
            Parser parser = new Parser(tokens);
            Programa prog = parser.parsear();
            List<String> sem = parser.getErroresSintacticos().isEmpty()
                ? new AnalizadorSemantico().analizar(prog, tokens)
                : List.of("error sintactico");

            if (!lexer.getErroresLexicos().isEmpty()
                    || !parser.getErroresSintacticos().isEmpty()
                    || !sem.isEmpty()) {
                omitidos++;
                System.out.printf("[OMITIDO] %-30s (tiene errores de compilacion esperados)%n",
                    p.getFileName());
                continue;
            }

            // Genera cuádruplos, optimiza y valida estructura y equivalencia
            probados++;
            TablaCuadruplos orig = new GeneradorCuadruplos().generar(prog);
            List<String> nombresUsuario = prog.simbolos.todos().stream()
                .map(timotomata.simbolos.Simbolo::nombre).toList();
            ResultadoOptimizacion res = new OptimizadorCuadruplos()
                .optimizar(orig, prog.actuadores, nombresUsuario);

            List<String> problemas = new ArrayList<>();
            verificarEstructura(res, problemas);
            verificarEquivalencia(prog, orig, res.optimizada, problemas);

            // Reporta el resultado de verificación del archivo
            if (problemas.isEmpty()) {
                System.out.printf(
                    "[OK]      %-30s %3d -> %3d (-%4.1f%%) | temp %2d -> %2d | saltos %2d -> %2d | %d ejecuciones identicas%n",
                    p.getFileName(),
                    res.cuadruplosAntes, res.cuadruplosDespues,
                    res.porcentajeReduccionCuadruplos(),
                    res.temporalesAntes, res.temporalesDespues,
                    res.saltosAntes, res.saltosDespues,
                    VECTORES_POR_PROGRAMA * ESTADOS.length);
            } else {
                fallos++;
                System.out.printf("[FALLO]   %-30s (%d problema(s))%n",
                    p.getFileName(), problemas.size());
                for (String err : problemas) {
                    System.out.println("          -> " + err);
                }
            }
        }

        System.out.println();
        System.out.printf("Resumen: %d verificado(s), %d fallo(s), %d omitido(s) con errores.%n",
            probados, fallos, omitidos);
        System.exit(fallos == 0 ? 0 : 1);
    }

    /** Comprueba invariantes estructurales de la tabla optimizada en {@link ResultadoOptimizacion}. */
    private static void verificarEstructura(ResultadoOptimizacion res, List<String> errores) {
        List<Cuadruplo> lista = res.optimizada.cuadruplos();
        if (res.cuadruplosDespues > res.cuadruplosAntes) {
            errores.add("El codigo optimizado crecio: "
                + res.cuadruplosAntes + " -> " + res.cuadruplosDespues);
        }

        // Valida índices consecutivos y recolecta etiquetas y destinos de salto
        Set<String> etiquetas = new HashSet<>();
        Set<String> destinos = new HashSet<>();
        for (int i = 0; i < lista.size(); i++) {
            Cuadruplo c = lista.get(i);
            if (c.indice != i) {
                errores.add("Indice no consecutivo en posicion " + i + ": " + c.indice);
            }
            if ("LABEL".equals(c.op)) {
                if (!etiquetas.add(c.resultado)) {
                    errores.add("Etiqueta duplicada: " + c.resultado);
                }
            } else if ("GOTO".equals(c.op) || "JT".equals(c.op) || "JF".equals(c.op)) {
                destinos.add(c.resultado);
            }
        }

        // Verifica que todo destino exista y que no queden etiquetas huérfanas
        for (String d : destinos) {
            if (!etiquetas.contains(d)) {
                errores.add("Salto hacia etiqueta inexistente: " + d);
            }
        }
        for (String l : etiquetas) {
            if (!destinos.contains(l)) {
                errores.add("Etiqueta huerfana sin saltos: " + l);
            }
        }
    }

    /** Ejecuta la tabla original y la optimizada sobre vectores de sensores para validar salidas idénticas. */
    private static void verificarEquivalencia(
            Programa prog, TablaCuadruplos orig, TablaCuadruplos opt, List<String> errores) {
        Random rnd = new Random(42L + prog.sensores.size() * 31L);
        List<Double> valoresUmbral = new ArrayList<>(prog.umbrales.values());

        for (int v = 0; v < VECTORES_POR_PROGRAMA; v++) {
            // Genera lecturas frontera alrededor de umbrales (primeros 20) o pseudoaleatorias
            Map<String, Double> sensores = new HashMap<>();
            for (Sensor s : prog.sensoresDeclarados) {
                double val;
                if (v < 20 && !valoresUmbral.isEmpty()) {
                    double base = valoresUmbral.get((v + s.nombre().hashCode() & 0x7fffffff) % valoresUmbral.size());
                    double delta = switch (v % 5) {
                        case 0 -> 0.0;
                        case 1 -> 0.001;
                        case 2 -> -0.001;
                        case 3 -> 10.0;
                        default -> -10.0;
                    };
                    val = base + delta;
                } else {
                    val = -50.0 + rnd.nextDouble() * 350.0;
                }
                sensores.put(s.nombre(), val);
            }

            // Ejecuta ambas tablas por cada estado inicial y compara salidas observables
            for (String estadoPrevio : ESTADOS) {
                EstadoMaquina rOrig = ejecutar(orig, sensores, estadoPrevio, v + 1);
                EstadoMaquina rOpt = ejecutar(opt, sensores, estadoPrevio, v + 1);

                if (rOrig.error != null || rOpt.error != null) {
                    errores.add("Error de ejecucion en vector " + v + " (" + estadoPrevio + "): "
                        + "orig=" + rOrig.error + ", opt=" + rOpt.error);
                    return;
                }
                if (!String.valueOf(rOrig.estado).equals(String.valueOf(rOpt.estado))) {
                    errores.add("Divergencia de estado en vector " + v + " (previo=" + estadoPrevio
                        + "): orig=" + rOrig.estado + " vs opt=" + rOpt.estado
                        + " | sensores=" + sensores);
                    return;
                }
                if (Math.abs(rOrig.muestreo - rOpt.muestreo) > 1e-9) {
                    errores.add("Divergencia de muestreo: orig=" + rOrig.muestreo + " vs opt=" + rOpt.muestreo);
                    return;
                }
                for (String act : prog.actuadores) {
                    Object vo = rOrig.actuadores.get(act);
                    Object vp = rOpt.actuadores.get(act);
                    if (!String.valueOf(vo).equals(String.valueOf(vp))) {
                        errores.add("Divergencia de actuador '" + act + "' en vector " + v
                            + " (previo=" + estadoPrevio + "): orig=" + vo + " vs opt=" + vp);
                        return;
                    }
                }
            }
        }
    }

    /** Snapshot del estado observable tras ejecutar una tabla de cuádruplos. */
    private static final class EstadoMaquina {
        // Campos observables de salida y posible error de ejecución
        String estado;
        double muestreo;
        Map<String, Object> actuadores = new HashMap<>();
        String error;
    }

    /** Intérprete determinista de una tabla de cuádruplos Timotomata. */
    private static EstadoMaquina ejecutar(
            TablaCuadruplos tabla, Map<String, Double> sensores, String estadoInicial, int tick) {
        EstadoMaquina out = new EstadoMaquina();
        List<Cuadruplo> insts = tabla.cuadruplos();

        // Indexa etiquetas y carga sensores y estado inicial en memoria
        Map<String, Integer> etiquetas = new HashMap<>();
        for (int i = 0; i < insts.size(); i++) {
            if ("LABEL".equals(insts.get(i).op)) {
                etiquetas.put(insts.get(i).resultado, i);
            }
        }

        Map<String, Object> mem = new HashMap<>();
        for (Map.Entry<String, Double> e : sensores.entrySet()) {
            mem.put(e.getKey(), e.getValue());
        }
        mem.put("estado", estadoInicial);

        // Ejecuta instrucciones secuencialmente con protección contra ciclos infinitos
        int pc = 0;
        int pasos = 0;
        while (pc < insts.size()) {
            if (++pasos > MAX_PASOS) {
                out.error = "Limite de pasos excedido (posible ciclo infinito)";
                return out;
            }
            Cuadruplo c = insts.get(pc);
            switch (c.op) {
                case "LABEL" -> pc++;
                case "GOTO" -> {
                    Integer dst = etiquetas.get(c.resultado);
                    if (dst == null) { out.error = "GOTO a etiqueta inexistente: " + c.resultado; return out; }
                    pc = dst;
                }
                case "JT" -> {
                    boolean cond = aDouble(c.arg1, mem) != 0.0;
                    if (cond) {
                        Integer dst = etiquetas.get(c.resultado);
                        if (dst == null) { out.error = "JT a etiqueta inexistente: " + c.resultado; return out; }
                        pc = dst;
                    } else {
                        pc++;
                    }
                }
                case "JF" -> {
                    boolean cond = aDouble(c.arg1, mem) != 0.0;
                    if (!cond) {
                        Integer dst = etiquetas.get(c.resultado);
                        if (dst == null) { out.error = "JF a etiqueta inexistente: " + c.resultado; return out; }
                        pc = dst;
                    } else {
                        pc++;
                    }
                }
                case "=" -> {
                    mem.put(c.resultado, resolver(c.arg1, mem));
                    pc++;
                }
                case "+", "SUMA" -> {
                    mem.put(c.resultado, aDouble(c.arg1, mem) + aDouble(c.arg2, mem));
                    pc++;
                }
                case "-" -> {
                    mem.put(c.resultado, aDouble(c.arg1, mem) - aDouble(c.arg2, mem));
                    pc++;
                }
                case "*" -> {
                    mem.put(c.resultado, aDouble(c.arg1, mem) * aDouble(c.arg2, mem));
                    pc++;
                }
                case "/" -> {
                    double b = aDouble(c.arg2, mem);
                    mem.put(c.resultado, b == 0.0 ? Double.NaN : aDouble(c.arg1, mem) / b);
                    pc++;
                }
                case "NEG" -> {
                    mem.put(c.resultado, -aDouble(c.arg1, mem));
                    pc++;
                }
                case "ABS" -> {
                    mem.put(c.resultado, Math.abs(aDouble(c.arg1, mem)));
                    pc++;
                }
                case ">" -> {
                    mem.put(c.resultado, aDouble(c.arg1, mem) > aDouble(c.arg2, mem) ? 1.0 : 0.0);
                    pc++;
                }
                case "<" -> {
                    mem.put(c.resultado, aDouble(c.arg1, mem) < aDouble(c.arg2, mem) ? 1.0 : 0.0);
                    pc++;
                }
                case ">=" -> {
                    mem.put(c.resultado, aDouble(c.arg1, mem) >= aDouble(c.arg2, mem) ? 1.0 : 0.0);
                    pc++;
                }
                case "<=" -> {
                    mem.put(c.resultado, aDouble(c.arg1, mem) <= aDouble(c.arg2, mem) ? 1.0 : 0.0);
                    pc++;
                }
                case "==" -> {
                    Object a = resolver(c.arg1, mem);
                    Object b = resolver(c.arg2, mem);
                    boolean eq = (a instanceof Double da && b instanceof Double db)
                        ? Double.compare(da, db) == 0
                        : String.valueOf(a).equals(String.valueOf(b));
                    mem.put(c.resultado, eq ? 1.0 : 0.0);
                    pc++;
                }
                case "!=" -> {
                    Object a = resolver(c.arg1, mem);
                    Object b = resolver(c.arg2, mem);
                    boolean eq = (a instanceof Double da && b instanceof Double db)
                        ? Double.compare(da, db) == 0
                        : String.valueOf(a).equals(String.valueOf(b));
                    mem.put(c.resultado, eq ? 0.0 : 1.0);
                    pc++;
                }
                case "AND" -> {
                    boolean r = aDouble(c.arg1, mem) != 0.0 && aDouble(c.arg2, mem) != 0.0;
                    mem.put(c.resultado, r ? 1.0 : 0.0);
                    pc++;
                }
                case "OR" -> {
                    boolean r = aDouble(c.arg1, mem) != 0.0 || aDouble(c.arg2, mem) != 0.0;
                    mem.put(c.resultado, r ? 1.0 : 0.0);
                    pc++;
                }
                case "NOT" -> {
                    boolean r = aDouble(c.arg1, mem) == 0.0;
                    mem.put(c.resultado, r ? 1.0 : 0.0);
                    pc++;
                }
                case "PROMEDIO" -> {
                    double x = aDouble(c.arg1, mem);
                    double w = aDouble(c.arg2, mem);
                    mem.put(c.resultado, x * 0.95 + w * 0.001);
                    pc++;
                }
                case "MAXIMO" -> {
                    double x = aDouble(c.arg1, mem);
                    double w = aDouble(c.arg2, mem);
                    mem.put(c.resultado, x * 1.05 + w * 0.001);
                    pc++;
                }
                case "SENO" -> {
                    double amp = aDouble(c.arg1, mem);
                    double freq = aDouble(c.arg2, mem);
                    mem.put(c.resultado, amp * Math.sin(freq * tick));
                    pc++;
                }
                case "COSENO" -> {
                    double amp = aDouble(c.arg1, mem);
                    double freq = aDouble(c.arg2, mem);
                    mem.put(c.resultado, amp * Math.cos(freq * tick));
                    pc++;
                }
                case "CUADRADA" -> {
                    double amp = aDouble(c.arg1, mem);
                    double freq = aDouble(c.arg2, mem);
                    mem.put(c.resultado, Math.sin(freq * tick) >= 0 ? amp : -amp);
                    pc++;
                }
                default -> {
                    out.error = "Operador desconocido en interprete: " + c.op;
                    return out;
                }
            }
        }

        // Extrae el estado observable final desde la memoria
        out.estado = String.valueOf(mem.get("estado"));
        Object m = mem.get("muestreo");
        out.muestreo = m instanceof Double d ? d : 0.0;
        out.actuadores.putAll(mem);
        return out;
    }

    /** Resuelve un operando consultando la memoria del intérprete o parseándolo como literal. */
    private static Object resolver(String token, Map<String, Object> mem) {
        if (token == null) return 0.0;
        if (mem.containsKey(token)) return mem.get(token);
        try {
            return Double.parseDouble(token);
        } catch (NumberFormatException e) {
            return token;
        }
    }

    /** Convierte un operando resuelto a {@code double} devolviendo {@code 0.0} si no es numérico. */
    private static double aDouble(String token, Map<String, Object> mem) {
        Object v = resolver(token, mem);
        if (v instanceof Double d) return d;
        return 0.0;
    }
}
