package timotomata.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import timotomata.intermedio.Cuadruplo;
import timotomata.intermedio.GeneradorCuadruplos;
import timotomata.intermedio.TablaCuadruplos;
import timotomata.objeto.GeneradorCodigoObjeto;
import timotomata.optimizacion.OptimizadorCuadruplos;
import timotomata.optimizacion.ResultadoOptimizacion;
import timotomata.lexer.Lexer;
import timotomata.lexer.TipoToken;
import timotomata.lexer.Token;
import timotomata.parser.Gramatica;
import timotomata.parser.Parser;
import timotomata.parser.ast.Calculo;
import timotomata.parser.ast.Programa;
import timotomata.parser.ast.Regla;
import timotomata.semantic.AnalizadorSemantico;
import timotomata.simbolos.Simbolo;

/**
 * Punto de entrada por línea de comandos que orquesta el pipeline completo del compilador:
 * {@link Lexer}, {@link Parser}, {@link AnalizadorSemantico}, {@link GeneradorCuadruplos},
 * {@link OptimizadorCuadruplos} y, con {@code --objeto}, {@link GeneradorCodigoObjeto}.
 * Sale con código 0 si todos los archivos compilan sin errores y 1 en caso contrario.
 */
public final class CompiladorCLI {

    // Banderas globales de ejecución configuradas desde la línea de comandos
    private static boolean verbose = false;
    private static boolean generarObjeto = false;

    /** Procesa las banderas de línea de comandos y compila cada archivo fuente indicado. */
    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("uso: CompiladorCLI [-v] [--objeto] <archivo.txt> [mas archivos...]");
            System.exit(2);
        }

        // Separa banderas de opción y rutas de archivos fuente
        List<Path> archivos = new ArrayList<>();
        for (String a : args) {
            if (a.equals("-v") || a.equals("--verbose")) verbose = true;
            else if (a.equals("--objeto")) generarObjeto = true;
            else archivos.add(Path.of(a));
        }

        // Compila cada archivo fuente indicado y acumula los resultados
        int fallos = 0;
        int rutasInexistentes = 0;
        for (Path p : archivos) {
            if (!Files.isReadable(p)) {
                System.err.println("no se puede leer: " + p);
                rutasInexistentes++;
                continue;
            }
            try {
                if (!compilar(p)) fallos++;
            } catch (IOException e) {
                System.err.println("error de lectura en " + p + ": " + e.getMessage());
                rutasInexistentes++;
            }
        }
        System.out.println();
        System.out.println(fallos + rutasInexistentes == 0
            ? archivos.size() + " archivo(s): todos compilan."
            : (fallos > 0 ? fallos + " de " + archivos.size() + " archivo(s) con errores." : "")
              + (rutasInexistentes > 0 ? rutasInexistentes + " archivo(s) ilegibles." : ""));
        System.exit(fallos + rutasInexistentes == 0 ? 0 : 1);
    }

    /** Corre las fases sobre un archivo. Devuelve {@code true} si no hubo errores. */
    private static boolean compilar(Path ruta) throws IOException {
        System.out.println("=== " + ruta.getFileName() + " ===");

        // Ejecuta las fases léxica, sintáctica y semántica
        String fuente = Files.readString(ruta, StandardCharsets.UTF_8);

        Lexer lexer = new Lexer(fuente);
        List<Token> tokens = lexer.escanear();
        List<String> erroresLexicos = lexer.getErroresLexicos();

        Parser parser = new Parser(tokens);
        Programa programa = parser.parsear();
        List<String> erroresSintacticos = parser.getErroresSintacticos();

        List<String> erroresSemanticos = new ArrayList<>();
        if (erroresSintacticos.isEmpty()) {
            erroresSemanticos = new AnalizadorSemantico().analizar(programa, tokens);
        }

        // Imprime resumen de conteos, errores y volcado verboso si aplica
        System.out.printf("  %d tokens - lexico %d - sintactico %d - semantico %d%n",
            tokens.size(), erroresLexicos.size(), erroresSintacticos.size(),
            erroresSemanticos.size());

        for (String e : erroresLexicos) System.out.println("  [LEX] " + e);
        for (String e : erroresSintacticos) System.out.println("  [SIN] " + e);
        for (String e : erroresSemanticos) System.out.println("  [SEM] " + e);

        if (verbose && erroresSintacticos.isEmpty()) {
            volcar(programa, erroresLexicos.isEmpty() && erroresSemanticos.isEmpty());
        }

        boolean limpio = erroresLexicos.isEmpty() && erroresSintacticos.isEmpty()
            && erroresSemanticos.isEmpty();

        // Genera y guarda el archivo .asm si se solicitó --objeto y no hubo errores
        if (generarObjeto && limpio) {
            TablaCuadruplos cuadruplos = new GeneradorCuadruplos().generar(programa);
            List<String> nombresUsuario = programa.simbolos.todos().stream()
                .map(Simbolo::nombre).toList();
            ResultadoOptimizacion opt = new OptimizadorCuadruplos()
                .optimizar(cuadruplos, programa.actuadores, nombresUsuario);
            String nombre = ruta.getFileName().toString();
            int punto = nombre.lastIndexOf('.');
            String base = punto > 0 ? nombre.substring(0, punto) : nombre;
            Path dir = ruta.getParent() != null
                ? ruta.getParent().resolve("codigo_objeto") : Path.of("codigo_objeto");
            Files.createDirectories(dir);
            Path salida = dir.resolve(base + ".asm");
            String asm = new GeneradorCodigoObjeto().generar(programa, opt.optimizada, nombre);
            Files.writeString(salida, asm, StandardCharsets.UTF_8);
            System.out.println("  [OBJ] Generado: " + salida.toAbsolutePath());
        }

        return limpio;
    }

    /** Imprime en modo verboso gramática, símbolos, reglas, cuádruplos y resultado de {@link OptimizadorCuadruplos}. */
    private static void volcar(Programa programa, boolean sinErrores) {
        // Muestra el estado de la gramática LL(1)
        List<String> conflictos = Gramatica.conflictos();
        System.out.println("  -- gramatica --");

        if (conflictos.isEmpty()) {
            System.out.printf("     LL(1) sin conflictos: %d no terminales, "
                + "%d producciones, %d tokens%n",
                Gramatica.NUM_NT, Gramatica.NUM_PROD, TipoToken.values().length);
        } else {
            System.out.println("     LL(1) CON " + conflictos.size() + " CONFLICTO(S):");
            for (String c : conflictos) System.out.println("       " + c);
        }

        // Imprime tabla de símbolos, flujo de datos y memoria por cálculo
        System.out.println("  -- tabla de simbolos --");
        for (Simbolo s : programa.simbolos.todos()) {
            System.out.printf("     %-22s %-7s %-11s %-4s linea %d%n",
                s.nombre(), s.clase(), s.nombreTipo(), s.unidad(), s.linea());
        }

        Map<String, Set<String>> grafo = programa.simbolos.grafoDependencias();
        if (!grafo.isEmpty()) {
            System.out.println("  -- flujo de datos --");
            for (Map.Entry<String, Set<String>> e : grafo.entrySet()) {
                System.out.printf("     %-22s <- %s%n", e.getKey(), e.getValue());
            }
        }

        if (!programa.calculos.isEmpty()) {
            System.out.println("  -- memoria por calculo --");
            for (Calculo c : programa.calculos) {
                System.out.printf("     %-22s %-14s %s%n",
                    c.resultado(),
                    c.esExpresion() ? "(expresion)" : c.operacion.toUpperCase(),
                    c.memoria());
            }
        }

        // Muestra configuración general y reglas de transición
        System.out.printf("  -- %d regla(s), muestreo = %s, estado inicial = %s, por defecto = %s%n",
            programa.reglas.size(),
            programa.muestreo == null ? "sin declarar" : programa.muestreo + " s",
            programa.estadoInicial,
            programa.estadoPorDefecto);

        System.out.println("  -- reglas en orden de evaluacion --");
        for (Regla r : programa.reglas) {
            System.out.printf("     linea %-4d %s  ->  %s%n", r.linea, r.condicion, r.estado);
        }

        // Emite código intermedio y optimizado únicamente cuando no hubo errores
        if (sinErrores) {
            TablaCuadruplos cuadruplos = new GeneradorCuadruplos().generar(programa);
            System.out.printf("  -- codigo intermedio (%d cuadruplos) --%n",
                cuadruplos.size());
            for (Cuadruplo q : cuadruplos.cuadruplos()) {
                System.out.println("     " + q);
            }

            List<String> nombresUsuario = programa.simbolos.todos().stream()
                .map(Simbolo::nombre).toList();
            ResultadoOptimizacion opt = new OptimizadorCuadruplos()
                .optimizar(cuadruplos, programa.actuadores, nombresUsuario);
            System.out.printf(
                "  -- codigo optimizado (%d -> %d cuadruplos, -%.1f%% | temporales %d -> %d | saltos %d -> %d) --%n",
                opt.cuadruplosAntes, opt.cuadruplosDespues,
                opt.porcentajeReduccionCuadruplos(),
                opt.temporalesAntes, opt.temporalesDespues,
                opt.saltosAntes, opt.saltosDespues);
            if (!opt.desgloseTecnicas().isEmpty()) {
                System.out.println("     tecnicas: " + opt.desgloseTecnicas());
            }
            for (Cuadruplo q : opt.optimizada.cuadruplos()) {
                System.out.println("     " + q);
            }
        }
    }
}