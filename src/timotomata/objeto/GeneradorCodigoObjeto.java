package timotomata.objeto;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import timotomata.intermedio.Cuadruplo;
import timotomata.intermedio.TablaCuadruplos;
import timotomata.parser.ast.Calculo;
import timotomata.parser.ast.Programa;
import timotomata.parser.ast.Sensor;
import timotomata.simbolos.Simbolo;

/**
 * Generador de código objeto en ensamblador x86 de 32 bits compatible con
 * <b>SASM (NASM)</b> a partir de la tabla de cuádruplos optimizada.
 *
 * <p>El archivo {@code .asm} generado es completamente autocontenido para
 * ejecutarse directamente en SASM (x86 32-bit, ensamblador NASM):
 * <ul>
 *   <li>Incluye {@code %include "io.inc"} y punto de entrada {@code CMAIN}.</li>
 *   <li>Lee los valores iniciales de cada {@code sensor} desde la entrada de
 *       SASM ({@code GET_DEC}).</li>
 *   <li>Traduce todos los cuádruplos optimizados usando registros
 *       {@code EAX, EBX, ECX, EDX, ESP, EBP}, banderas ({@code CMP}/{@code SET*}
 *       y saltos condicionales) y pila ({@code PUSH}/{@code POP}).</li>
 *   <li>Incluye en el mismo archivo las subrutinas {@code rt_*} utilizadas
 *       (con marco de pila {@code EBP} y direccionamiento base+desplazamiento
 *       {@code [EBP+8]}).</li>
 *   <li>Imprime al final el {@code estado} resultante y el valor de cada
 *       {@code actuador} y señal derivada.</li>
 * </ul>
 */
public final class GeneradorCodigoObjeto {

    private static final Set<String> ESTADOS_LITERAL = Set.of(
        "NORMAL", "PICO", "CAIDA", "INESTABLE"
    );

    private int contadorAbs = 0;

    /**
     * Genera el código objeto x86 32-bit listo para SASM (NASM).
     */
    public String generar(Programa programa, TablaCuadruplos optimizada, String nombreArchivo) {
        contadorAbs = 0;
        StringBuilder sb = new StringBuilder();

        Set<String> rutinasUsadas = new LinkedHashSet<>();
        for (Cuadruplo q : optimizada.cuadruplos()) {
            if (esRutinaSenal(q.op)) {
                rutinasUsadas.add(q.op);
            }
        }

        // Encabezado
        sb.append("; ============================================================================\n");
        sb.append(";  CODIGO OBJETO (NASM x86 32-bit para SASM) - Compilador Timotomata\n");
        if (nombreArchivo != null && !nombreArchivo.isBlank()) {
            sb.append(";  Fuente     : ").append(nombreArchivo).append("\n");
        }
        sb.append(";  Cuadruplos : ").append(optimizada.size()).append(" (optimizados)\n");
        sb.append(";  Ejecucion  : Abrir en SASM (Modo x86, NASM) -> Build & Run\n");
        sb.append("; ============================================================================\n\n");
        sb.append("%include \"io.inc\"\n\n");

        // ─── Segmento de datos (.data) ───
        sb.append("section .data\n");
        sb.append("    ; Constantes de estado del sistema\n");
        sb.append("    NORMAL    equ 0\n");
        sb.append("    PICO      equ 1\n");
        sb.append("    CAIDA     equ 2\n");
        sb.append("    INESTABLE equ 3\n\n");

        sb.append("    ; Registro de estado y reloj de muestreo\n");
        String estIni = (programa != null && programa.estadoInicial != null)
            ? programa.estadoInicial.toUpperCase(Locale.ROOT) : "NORMAL";
        sb.append("    estado    dd ").append(estIni).append("\n");
        if (programa != null && programa.muestreo != null) {
            long ms = Math.max(1L, Math.round(programa.muestreo * 1000.0));
            sb.append("    muestreo  dd ").append(ms)
              .append("    ; ").append(programa.muestreo).append(" s (en ms)\n");
        } else {
            sb.append("    muestreo  dd 10      ; 0.01 s por defecto\n");
        }

        Set<String> declaradosEnData = new LinkedHashSet<>();
        declaradosEnData.add("estado");
        declaradosEnData.add("muestreo");

        if (programa != null && !programa.sensoresDeclarados.isEmpty()) {
            sb.append("\n    ; Sensores (canales de entrada)\n");
            for (Sensor s : programa.sensoresDeclarados) {
                if (declaradosEnData.add(s.nombre())) {
                    sb.append(String.format("    %-20s dd 0    ; SENSOR %s%n",
                        s.nombre(),
                        s.tipo() != null ? s.tipo().etiqueta() : "?"));
                }
            }
        }

        if (programa != null && !programa.actuadores.isEmpty()) {
            sb.append("\n    ; Actuadores (salidas del controlador)\n");
            for (String act : programa.actuadores) {
                if (declaradosEnData.add(act)) {
                    sb.append(String.format("    %-20s dd 0    ; ACTUADOR%n", act));
                }
            }
        }

        Set<String> senalesActivas = new LinkedHashSet<>();
        if (programa != null) {
            boolean headerSenales = false;
            for (Simbolo sym : programa.simbolos.todos()) {
                if (sym.clase() == Simbolo.Clase.SENAL && seUsaEnTabla(sym.nombre(), optimizada)) {
                    if (!headerSenales) {
                        sb.append("\n    ; Senales derivadas\n");
                        headerSenales = true;
                    }
                    if (declaradosEnData.add(sym.nombre())) {
                        senalesActivas.add(sym.nombre());
                        sb.append(String.format("    %-20s dd 0    ; SENAL %s%n",
                            sym.nombre(), sym.nombreTipo()));
                    }
                }
            }

            boolean headerMem = false;
            for (Calculo c : programa.calculos) {
                if (!seUsaEnTabla(c.destino, optimizada)) continue;
                Calculo.Memoria mem = c.memoria();
                if (mem != null && mem.historico()) {
                    if (!headerMem) {
                        sb.append("\n    ; Buffers circulares y fases de operaciones de senal\n");
                        headerMem = true;
                    }
                    sb.append(String.format("    %-20s times %d dd 0    ; buffer de %s%n",
                        c.destino + "_buf", mem.muestras, c.destino));
                } else if (mem != null && mem.fase) {
                    if (!headerMem) {
                        sb.append("\n    ; Buffers circulares y fases de operaciones de senal\n");
                        headerMem = true;
                    }
                    sb.append(String.format("    %-20s dd 0             ; acumulador de fase de %s%n",
                        c.destino + "_fase", c.destino));
                }
            }
        }

        // Temporales activos en la tabla optimizada
        Set<String> temporales = new LinkedHashSet<>();
        for (Cuadruplo q : optimizada.cuadruplos()) {
            if (q.resultado != null && !esControl(q.op) && !declaradosEnData.contains(q.resultado)) {
                temporales.add(q.resultado);
            }
        }
        if (!temporales.isEmpty()) {
            sb.append("\n    ; Temporales de trabajo\n");
            for (String t : temporales) {
                sb.append(String.format("    %-20s dd 0%n", t));
            }
        }

        // Mensajes de entrada y salida para SASM
        sb.append("\n    ; Mensajes de consola (SASM io.inc)\n");
        sb.append("    msg_sep        db \"----------------------------------------\", 0\n");
        sb.append("    msg_estado     db \"Estado final : \", 0\n");
        sb.append("    msg_normal     db \"NORMAL\", 0\n");
        sb.append("    msg_pico       db \"PICO\", 0\n");
        sb.append("    msg_caida      db \"CAIDA\", 0\n");
        sb.append("    msg_inestable  db \"INESTABLE\", 0\n");
        if (programa != null) {
            for (Sensor s : programa.sensoresDeclarados) {
                sb.append("    msg_in_").append(s.nombre())
                  .append(" db \"Sensor ").append(s.nombre()).append(" = \", 0\n");
            }
            for (String act : programa.actuadores) {
                sb.append("    msg_out_").append(act)
                  .append(" db \"Actuador ").append(act).append(" = \", 0\n");
            }
            for (String sen : senalesActivas) {
                sb.append("    msg_sen_").append(sen)
                  .append(" db \"Senal ").append(sen).append(" = \", 0\n");
            }
        }

        // ─── Segmento de código (.text) ───
        sb.append("\nsection .text\n");
        sb.append("    global CMAIN\n\n");
        sb.append("CMAIN:\n");

        // 1. Lectura de sensores desde Input de SASM
        if (programa != null && !programa.sensoresDeclarados.isEmpty()) {
            sb.append("    ; Lectura de sensores (escribe un entero por linea en Input de SASM)\n");
            for (Sensor s : programa.sensoresDeclarados) {
                sb.append("    PRINT_STRING msg_in_").append(s.nombre()).append("\n");
                sb.append("    GET_DEC 4, [").append(s.nombre()).append("]\n");
                sb.append("    PRINT_DEC 4, [").append(s.nombre()).append("]\n");
                sb.append("    NEWLINE\n");
            }
            sb.append("    PRINT_STRING msg_sep\n");
            sb.append("    NEWLINE\n\n");
        }

        // 2. Cuerpo compilado (traducción de cuádruplos optimizados)
        sb.append("    ; Ejecucion de calculos y reglas\n");
        for (Cuadruplo q : optimizada.cuadruplos()) {
            emitirInstruccion(sb, q);
        }

        // 3. Salida de resultados en consola de SASM
        sb.append("\n    ; Salida de resultados\n");
        sb.append("    PRINT_STRING msg_estado\n");
        sb.append("    MOV EAX, [estado]\n");
        sb.append("    CMP EAX, PICO\n");
        sb.append("    JE _PRINT_PICO\n");
        sb.append("    CMP EAX, CAIDA\n");
        sb.append("    JE _PRINT_CAIDA\n");
        sb.append("    CMP EAX, INESTABLE\n");
        sb.append("    JE _PRINT_INESTABLE\n");
        sb.append("    PRINT_STRING msg_normal\n");
        sb.append("    JMP _PRINT_EST_FIN\n");
        sb.append("_PRINT_PICO:\n");
        sb.append("    PRINT_STRING msg_pico\n");
        sb.append("    JMP _PRINT_EST_FIN\n");
        sb.append("_PRINT_CAIDA:\n");
        sb.append("    PRINT_STRING msg_caida\n");
        sb.append("    JMP _PRINT_EST_FIN\n");
        sb.append("_PRINT_INESTABLE:\n");
        sb.append("    PRINT_STRING msg_inestable\n");
        sb.append("_PRINT_EST_FIN:\n");
        sb.append("    NEWLINE\n");

        if (programa != null && !programa.actuadores.isEmpty()) {
            for (String act : programa.actuadores) {
                sb.append("    PRINT_STRING msg_out_").append(act).append("\n");
                sb.append("    PRINT_DEC 4, [").append(act).append("]\n");
                sb.append("    NEWLINE\n");
            }
        }
        for (String sen : senalesActivas) {
            sb.append("    PRINT_STRING msg_sen_").append(sen).append("\n");
            sb.append("    PRINT_DEC 4, [").append(sen).append("]\n");
            sb.append("    NEWLINE\n");
        }

        sb.append("\n    XOR EAX, EAX\n");
        sb.append("    RET\n");

        // 4. Subrutinas de operaciones de señal usadas por el programa
        emitirRutinasSenal(sb, rutinasUsadas);

        return sb.toString();
    }

    private void emitirInstruccion(StringBuilder sb, Cuadruplo q) {
        String op = q.op;
        if ("LABEL".equals(op)) {
            sb.append(q.resultado).append(":\n");
            return;
        }

        sb.append("    ; ").append(q).append("\n");

        switch (op) {
            case "=" -> {
                if ("muestreo".equals(q.resultado) && esDecimal(q.arg1)) {
                    long ms = Math.max(1L, Math.round(Double.parseDouble(q.arg1) * 1000.0));
                    sb.append("    MOV EAX, ").append(ms).append("    ; ").append(q.arg1).append(" s\n");
                } else {
                    sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                }
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "+", "SUMA" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
                sb.append("    ADD EAX, EBX\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "-" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
                sb.append("    SUB EAX, EBX\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "*" -> emitirMultiplicacion(sb, q);
            case "/" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    CDQ\n");
                sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
                sb.append("    IDIV EBX\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "NEG" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    NEG EAX\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "ABS" -> {
                String lbl = "_ABS_OK_" + (++contadorAbs);
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    CMP EAX, 0\n");
                sb.append("    JGE ").append(lbl).append("\n");
                sb.append("    NEG EAX\n");
                sb.append(lbl).append(":\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case ">", "<", ">=", "<=", "==", "!=" -> {
                String setOp = switch (op) {
                    case ">" -> "SETG";
                    case "<" -> "SETL";
                    case ">=" -> "SETGE";
                    case "<=" -> "SETLE";
                    case "==" -> "SETE";
                    default -> "SETNE";
                };
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
                sb.append("    CMP EAX, EBX\n");
                sb.append("    ").append(setOp).append(" AL\n");
                sb.append("    MOVZX EAX, AL\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "AND" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    AND EAX, ").append(operando(q.arg2)).append("\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "OR" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    OR EAX, ").append(operando(q.arg2)).append("\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "NOT" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    XOR EAX, 1\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            case "GOTO" -> sb.append("    JMP ").append(q.resultado).append("\n");
            case "JT" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    CMP EAX, 0\n");
                sb.append("    JNE ").append(q.resultado).append("\n");
            }
            case "JF" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    CMP EAX, 0\n");
                sb.append("    JE ").append(q.resultado).append("\n");
            }
            case "PROMEDIO", "MAXIMO", "SENO", "COSENO", "CUADRADA" -> {
                sb.append("    PUSH ").append(operandoPila(q.arg2)).append("\n");
                sb.append("    PUSH ").append(operandoPila(q.arg1)).append("\n");
                sb.append("    CALL rt_").append(op.toLowerCase(Locale.ROOT)).append("\n");
                sb.append("    ADD ESP, 8\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            }
            default -> sb.append("    NOP ; operacion no mapeada: ").append(op).append("\n");
        }
    }

    /**
     * Emite multiplicación entera x86, traduciendo factores decimales (como
     * {@code 0.5}, {@code 0.25}, {@code 1.1}) a aritmética entera escalada
     * válida en NASM.
     */
    private void emitirMultiplicacion(StringBuilder sb, Cuadruplo q) {
        if (esDecimal(q.arg2)) {
            double f = Double.parseDouble(q.arg2);
            if (f == 0.5 || f == 0.25 || f == 0.125) {
                long div = Math.round(1.0 / f);
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    CDQ\n");
                sb.append("    MOV EBX, ").append(div).append("\n");
                sb.append("    IDIV EBX\n");
                sb.append("    MOV [").append(q.resultado).append("], EAX\n");
                return;
            }
            long num = Math.round(f * 100.0);
            sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
            sb.append("    IMUL EAX, ").append(num).append("    ; * ").append(q.arg2).append(" (escala x100)\n");
            sb.append("    CDQ\n");
            sb.append("    MOV EBX, 100\n");
            sb.append("    IDIV EBX\n");
            sb.append("    MOV [").append(q.resultado).append("], EAX\n");
            return;
        }
        sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
        sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
        sb.append("    IMUL EAX, EBX\n");
        sb.append("    MOV [").append(q.resultado).append("], EAX\n");
    }

    private void emitirRutinasSenal(StringBuilder sb, Set<String> rutinas) {
        if (rutinas.isEmpty()) return;
        sb.append("\n; ============================================================================\n");
        sb.append(";  SUBRUTINAS DE OPERACIONES DE SENAL (convencion cdecl, marco EBP)\n");
        sb.append("; ============================================================================\n");

        for (String op : rutinas) {
            switch (op) {
                case "PROMEDIO" -> {
                    sb.append("\nrt_promedio:\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    MOV EAX, [EBP+8]     ; valor actual del canal\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
                case "MAXIMO" -> {
                    sb.append("\nrt_maximo:\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    MOV EAX, [EBP+8]     ; maximo actual en la ventana\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
                case "SENO" -> {
                    sb.append("\nrt_seno:\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    MOV EAX, [EBP+8]     ; amplitud\n");
                    sb.append("    IMUL EAX, 7          ; aprox entera de sin(45 deg) ~ 0.7\n");
                    sb.append("    CDQ\n");
                    sb.append("    MOV EBX, 10\n");
                    sb.append("    IDIV EBX\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
                case "COSENO" -> {
                    sb.append("\nrt_coseno:\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    MOV EAX, [EBP+8]     ; amplitud\n");
                    sb.append("    IMUL EAX, 7          ; aprox entera de cos(45 deg) ~ 0.7\n");
                    sb.append("    CDQ\n");
                    sb.append("    MOV EBX, 10\n");
                    sb.append("    IDIV EBX\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
                case "CUADRADA" -> {
                    sb.append("\nrt_cuadrada:\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    MOV EAX, [EBP+8]     ; amplitud (+A en semiciclo positivo)\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
            }
        }
    }

    private static String operando(String arg) {
        if (arg == null) return "0";
        if (ESTADOS_LITERAL.contains(arg)) return arg;
        if (esNumero(arg)) return formatoEntero(arg);
        return "[" + arg + "]";
    }

    private static String operandoPila(String arg) {
        if (arg == null) return "0";
        if (esNumero(arg)) return formatoEntero(arg);
        return "dword [" + arg + "]";
    }

    private static String formatoEntero(String num) {
        try {
            double v = Double.parseDouble(num);
            return String.valueOf(Math.round(v));
        } catch (NumberFormatException e) {
            return "0";
        }
    }

    private static boolean esNumero(String s) {
        if (s == null || s.isEmpty()) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean esDecimal(String s) {
        if (!esNumero(s)) return false;
        double v = Double.parseDouble(s);
        return v != Math.rint(v);
    }

    private static boolean esControl(String op) {
        return "LABEL".equals(op) || "GOTO".equals(op) || "JT".equals(op) || "JF".equals(op);
    }

    private static boolean esRutinaSenal(String op) {
        return "PROMEDIO".equals(op) || "MAXIMO".equals(op)
            || "SENO".equals(op) || "COSENO".equals(op) || "CUADRADA".equals(op);
    }

    private static boolean seUsaEnTabla(String nombre, TablaCuadruplos tabla) {
        for (Cuadruplo q : tabla.cuadruplos()) {
            if (nombre.equals(q.resultado) || nombre.equals(q.arg1) || nombre.equals(q.arg2)) {
                return true;
            }
        }
        return false;
    }
}
