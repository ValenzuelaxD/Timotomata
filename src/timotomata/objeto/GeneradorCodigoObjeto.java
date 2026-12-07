package timotomata.objeto;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import timotomata.intermedio.Cuadruplo;
import timotomata.intermedio.TablaCuadruplos;
import timotomata.parser.ast.Calculo;
import timotomata.parser.ast.Parametro;
import timotomata.parser.ast.Programa;
import timotomata.parser.ast.Sensor;
import timotomata.simbolos.Simbolo;

/**
 * Generador de código objeto en ensamblador x86 de 32 bits compatible con
 * <b>SASM (NASM)</b> a partir de la tabla de cuádruplos optimizada.
 *
 * <p>El archivo {@code .asm} generado es completamente autocontenido y opera
 * íntegramente en una <b>consola interactiva dedicada de Windows</b> (estilo
 * emu8086, mediante {@code AllocConsole} + {@code CONIN$/CONOUT$} y colores
 * Win32 con {@code SetConsoleTextAttribute}), sin depender de las cajas
 * Input/Output de SASM ni generar archivos externos:
 * <ul>
 *   <li>Si el programa declara sensores, solicita sus valores en vivo uno por uno.</li>
 *   <li>Ejecuta todos los cuádruplos optimizados en registros x86 de 32 bits.</li>
 *   <li>Imprime una tabla alineada y coloreada con el {@code Estado final},
 *       actuadores y señales.</li>
 *   <li>Dibuja gráficas ASCII en la misma consola:
 *       <ul>
 *         <li>Si hay ondas ({@code SENO}, {@code COSENO}, {@code CUADRADA}),
 *             grafica cada onda en una cuadrícula cartesiana 2D de 9x64 con
 *             ejes {@code +A / 0 / -A} usando {@code [tabla_seno + ESI*4]}.</li>
 *         <li>Si no hay ondas, dibuja un gráfico de barras horizontales con
 *             los valores de sensores, señales y actuadores.</li>
 *       </ul>
 *   </li>
 *   <li>Espera a que el usuario presione {@code ENTER} antes de cerrar.</li>
 * </ul>
 */
public final class GeneradorCodigoObjeto {

    private static final Set<String> ESTADOS_LITERAL = Set.of(
        "NORMAL", "PICO", "CAIDA", "INESTABLE"
    );

    private static final Set<String> RESERVADAS_NASM = Set.of(
        "eax", "ebx", "ecx", "edx", "esi", "edi", "esp", "ebp",
        "ax", "bx", "cx", "dx", "si", "di", "sp", "bp",
        "al", "ah", "bl", "bh", "cl", "ch", "dl", "dh",
        "cs", "ds", "es", "fs", "gs", "ss",
        "st0", "st1", "st2", "st3", "st4", "st5", "st6", "st7",
        "mm0", "mm1", "mm2", "mm3", "mm4", "mm5", "mm6", "mm7",
        "xmm0", "xmm1", "xmm2", "xmm3", "xmm4", "xmm5", "xmm6", "xmm7",
        "db", "dw", "dd", "dq", "dt", "equ", "resb", "resw", "resd", "resq", "rest",
        "times", "section", "segment", "global", "extern", "byte", "word", "dword", "qword",
        "ptr", "short", "near", "far", "rel", "abs", "wrt", "seg", "strict",
        "struc", "endstruc", "macro", "endmacro", "org", "bits", "use16", "use32", "default",
        "mov", "movzx", "movsx", "lea", "xchg", "add", "sub", "mul", "imul", "div", "idiv",
        "inc", "dec", "neg", "and", "or", "xor", "not", "shl", "shr", "sal", "sar", "cmp", "test",
        "jmp", "je", "jne", "jg", "jge", "jl", "jle", "setg", "setl", "setge", "setle", "sete", "setne",
        "call", "ret", "push", "pop", "nop", "in", "out", "int", "hlt", "loop", "cdq",
        "cmain", "fin", "tabla_seno"
    );

    // Colores Win32 para cada onda: Cyan, Verde, Rojo claro, Magenta, Amarillo
    private static final int[] COLORES_ONDA = { 0x0B, 0x0A, 0x0C, 0x0D, 0x0E };

    private int contadorAbs = 0;
    private int contadorDiv = 0;
    private int contadorFlush = 0;
    private final Map<String, String> mapaSimbolos = new HashMap<>();
    private final Set<String> simbolosAsmUsados = new LinkedHashSet<>();

    private record OndaInfo(String destino, String tipoOp, int tipoId,
                            int amplitud, String freqTexto, int ciclos) {}

    /**
     * Genera el código objeto x86 32-bit listo para SASM (NASM).
     */
    public String generar(Programa programa, TablaCuadruplos optimizada, String nombreArchivo) {
        contadorAbs = 0;
        contadorDiv = 0;
        contadorFlush = 0;
        mapaSimbolos.clear();
        simbolosAsmUsados.clear();
        simbolosAsmUsados.add("estado");
        simbolosAsmUsados.add("muestreo");
        StringBuilder sb = new StringBuilder();

        Set<String> rutinasUsadas = new LinkedHashSet<>();
        for (Cuadruplo q : optimizada.cuadruplos()) {
            if (esRutinaSenal(q.op)) {
                rutinasUsadas.add(q.op);
            }
        }

        List<OndaInfo> ondas = recolectarOndas(programa, optimizada);
        boolean tieneSensores = programa != null && !programa.sensoresDeclarados.isEmpty();

        // Encabezado
        sb.append("; ============================================================================\n");
        sb.append(";  CODIGO OBJETO (NASM x86 32-bit para SASM) - Compilador Timotomata\n");
        if (nombreArchivo != null && !nombreArchivo.isBlank()) {
            sb.append(";  Fuente     : ").append(nombreArchivo).append("\n");
        }
        sb.append(";  Cuadruplos : ").append(optimizada.size()).append(" (optimizados)\n");
        sb.append(";  Ejecucion  : Abrir en SASM (Modo x86, NASM) -> Build & Run\n");
        sb.append(";  Interfaz   : Consola interactiva dedicada con tablas y graficas ASCII\n");
        sb.append("; ============================================================================\n\n");
        sb.append("%include \"io.inc\"\n\n");
        sb.append("extern FreeConsole@0\n");
        sb.append("extern AllocConsole@0\n");
        sb.append("extern SetConsoleTitleA@4\n");
        sb.append("extern GetStdHandle@4\n");
        sb.append("extern SetConsoleTextAttribute@8\n");
        sb.append("extern fopen\n");
        sb.append("extern fprintf\n");
        if (tieneSensores) {
            sb.append("extern fscanf\n");
        }
        sb.append("extern fflush\n");
        sb.append("extern fgetc\n");
        sb.append("extern fputc\n");
        sb.append("extern fclose\n\n");

        // ─── Segmento de datos (.data) ───
        sb.append("section .data\n");
        sb.append("    ; Constantes de estado del sistema\n");
        sb.append("    NORMAL    equ 0\n");
        sb.append("    PICO      equ 1\n");
        sb.append("    CAIDA     equ 2\n");
        sb.append("    INESTABLE equ 3\n\n");

        sb.append("    ; Colores de consola Win32\n");
        sb.append("    COL_DEF   equ 7     ; Gris claro\n");
        sb.append("    COL_GRIS  equ 8     ; Gris oscuro (bordes/ejes)\n");
        sb.append("    COL_AZUL  equ 9     ; Azul brillante (sensores)\n");
        sb.append("    COL_VERDE equ 10    ; Verde brillante (NORMAL/actuadores)\n");
        sb.append("    COL_CYAN  equ 11    ; Cyan brillante (titulos/CAIDA)\n");
        sb.append("    COL_ROJO  equ 12    ; Rojo brillante (PICO)\n");
        sb.append("    COL_MAG   equ 13    ; Magenta brillante (senales)\n");
        sb.append("    COL_AMAR  equ 14    ; Amarillo brillante (INESTABLE)\n");
        sb.append("    COL_BLAN  equ 15    ; Blanco brillante (valores)\n\n");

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

        if (tieneSensores) {
            sb.append("\n    ; Sensores (canales de entrada)\n");
            for (Sensor s : programa.sensoresDeclarados) {
                if (declaradosEnData.add(s.nombre())) {
                    sb.append(String.format("    %-20s dd 0    ; SENSOR %s\n",
                        asmSym(s.nombre()),
                        s.tipo() != null ? s.tipo().etiqueta() : "?"));
                }
            }
        }

        if (programa != null && !programa.actuadores.isEmpty()) {
            sb.append("\n    ; Actuadores (salidas del controlador)\n");
            for (String act : programa.actuadores) {
                if (declaradosEnData.add(act)) {
                    sb.append(String.format("    %-20s dd 0    ; ACTUADOR\n", asmSym(act)));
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
                        sb.append(String.format("    %-20s dd 0    ; SENAL %s\n",
                            asmSym(sym.nombre()), sym.nombreTipo()));
                    }
                }
            }
        }

        // Temporales y cualquier símbolo referenciado en la tabla optimizada aún no declarado
        Set<String> temporales = new LinkedHashSet<>();
        for (Cuadruplo q : optimizada.cuadruplos()) {
            if (q.resultado != null && !esControl(q.op) && !declaradosEnData.contains(q.resultado)) {
                temporales.add(q.resultado);
            }
            if (esIdentificadorVariable(q.arg1) && !declaradosEnData.contains(q.arg1)) {
                temporales.add(q.arg1);
            }
            if (esIdentificadorVariable(q.arg2) && !declaradosEnData.contains(q.arg2)) {
                temporales.add(q.arg2);
            }
        }
        if (!temporales.isEmpty()) {
            sb.append("\n    ; Temporales de trabajo\n");
            for (String t : temporales) {
                declaradosEnData.add(t);
                sb.append(String.format("    %-20s dd 0\n", asmSym(t)));
            }
        }

        // Datos de consola, tablas y gráficas ASCII
        emitirDatosConsolaYGraficas(sb, programa, ondas, senalesActivas, nombreArchivo, tieneSensores);

        // ─── Segmento de código (.text) ───
        sb.append("\nsection .text\n");
        sb.append("    global CMAIN\n\n");
        sb.append("CMAIN:\n");
        sb.append("    PUSH EBX\n\n");

        // 1. Abrir consola dedicada interactiva
        sb.append("    ; 1. Abrir consola interactiva dedicada\n");
        sb.append("    CALL rt_con_abrir\n");
        sb.append("    CMP dword [con_out_fp], 0\n");
        sb.append("    JE _CMAIN_ERR_CON\n");
        sb.append("    CMP dword [con_in_fp], 0\n");
        sb.append("    JE _CMAIN_ERR_CON\n\n");

        // 2. Lectura interactiva de sensores (solo si existen)
        if (tieneSensores) {
            sb.append("    ; 2. Lectura interactiva de sensores\n");
            sb.append("    CALL rt_leer_sensores\n\n");
        }

        // 3. Cuerpo compilado (traducción de cuádruplos optimizados)
        sb.append("    ; 3. Ejecucion de calculos y reglas\n");
        for (Cuadruplo q : optimizada.cuadruplos()) {
            emitirInstruccion(sb, q);
        }

        // 4. Tabla de resultados y gráficas ASCII en consola
        sb.append("\n    ; 4. Tabla de resultados y graficas ASCII en consola\n");
        sb.append("    CALL rt_mostrar_resultados\n");
        sb.append("    CALL rt_mostrar_graficas\n");

        // 5. Pausa antes de cerrar consola
        sb.append("\n    ; 5. Esperar ENTER y cerrar consola\n");
        sb.append("    CALL rt_con_cerrar\n");
        sb.append("    JMP _CMAIN_FIN\n\n");

        sb.append("_CMAIN_ERR_CON:\n");
        sb.append("    CMP dword [con_out_fp], 0\n");
        sb.append("    JE _CMAIN_ERR_IN\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fclose\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("_CMAIN_ERR_IN:\n");
        sb.append("    CMP dword [con_in_fp], 0\n");
        sb.append("    JE _CMAIN_ERR_FREE\n");
        sb.append("    PUSH dword [con_in_fp]\n");
        sb.append("    CALL fclose\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("_CMAIN_ERR_FREE:\n");
        sb.append("    CALL FreeConsole@0\n");
        sb.append("_CMAIN_FIN:\n");
        sb.append("    POP EBX\n");
        sb.append("    XOR EAX, EAX\n");
        sb.append("    RET\n");

        // Subrutinas auxiliares
        emitirRutinasConsola(sb, programa, senalesActivas, tieneSensores);
        emitirRutinasGraficas(sb, programa, ondas, senalesActivas);
        emitirRutinasSenal(sb, rutinasUsadas);

        return sb.toString();
    }

    // =============================================================
    //  DATOS DE CONSOLA, TABLAS Y GRÁFICAS ASCII
    // =============================================================

    private void emitirDatosConsolaYGraficas(
            StringBuilder sb, Programa programa, List<OndaInfo> ondas,
            Set<String> senalesActivas, String nombreArchivo, boolean tieneSensores) {
        String tituloDoc = (nombreArchivo == null || nombreArchivo.isBlank())
            ? "Timotomata" : nombreArchivo;
        String tituloLimpio = escaparComillas(tituloDoc).replace("%", "");

        sb.append("\n    ; Manejadores y cadenas de consola interactiva\n");
        sb.append("    con_in_fp      dd 0\n");
        sb.append("    con_out_fp     dd 0\n");
        sb.append("    con_hout       dd 0\n");
        sb.append("    con_col_act    dd -1\n");
        sb.append("    con_titulo     db \"Timotomata - ").append(tituloLimpio).append("\", 0\n");
        sb.append("    con_in_dev     db \"CONIN$\", 0\n");
        sb.append("    con_out_dev    db \"CONOUT$\", 0\n");
        sb.append("    con_modo_r     db \"r\", 0\n");
        sb.append("    con_modo_w     db \"w\", 0\n");
        if (tieneSensores) {
            sb.append("    con_fmt_d      db \"%d\", 0\n");
        }
        sb.append("    con_banner     db \"========================================================================\", 10\n");
        sb.append("                   db \"  TIMOTOMATA  |  ").append(tituloLimpio).append("\", 10\n");
        sb.append("                   db \"========================================================================\", 10, 0\n");
        sb.append("    con_sec_in     db 10, \"[ ENTRADA DE SENSORES ]\", 10, 0\n");
        sb.append("    con_sec_res    db 10, \"[ RESULTADO DEL SISTEMA ]\", 10, 0\n");
        sb.append("    con_lbl_est    db \"  Estado final : \", 0\n");
        sb.append("    con_est_norm   db \"NORMAL\", 10, 0\n");
        sb.append("    con_est_pico   db \"PICO\", 10, 0\n");
        sb.append("    con_est_caida  db \"CAIDA\", 10, 0\n");
        sb.append("    con_est_ines   db \"INESTABLE\", 10, 0\n");
        sb.append("    con_tbl_sep    db \"+--------------------------+-------------+--------------+\", 10, 0\n");
        sb.append("    con_tbl_hdr    db \"| Variable                 | Tipo        |        Valor |\", 10, 0\n");
        sb.append("    con_tbl_row    db \"| %-24s | %-11s | %12d |\", 10, 0\n");
        sb.append("    con_tipo_act   db \"ACTUADOR\", 0\n");
        sb.append("    con_tipo_sen   db \"SENAL\", 0\n");
        sb.append("    con_pausa      db 10, \"Presione ENTER para salir...\", 0\n");

        if (tieneSensores) {
            int maxLen = 0;
            for (Sensor s : programa.sensoresDeclarados) {
                if (s.nombre().length() > maxLen) maxLen = s.nombre().length();
            }
            for (Sensor s : programa.sensoresDeclarados) {
                String pad = " ".repeat(Math.max(0, maxLen - s.nombre().length()));
                String tipo = s.tipo() != null ? s.tipo().etiqueta() : "";
                sb.append("    con_p_").append(asmSym(s.nombre()))
                  .append(" db \"  ").append(escaparComillas(s.nombre())).append(pad)
                  .append(" [").append(tipo).append("] : \", 0\n");
            }
        }

        if (programa != null) {
            for (String act : programa.actuadores) {
                sb.append("    con_n_act_").append(asmSym(act)).append(" db \"").append(escaparComillas(act)).append("\", 0\n");
            }
            for (String sen : senalesActivas) {
                sb.append("    con_n_sen_").append(asmSym(sen)).append(" db \"").append(escaparComillas(sen)).append("\", 0\n");
            }
        }

        // Datos de gráficas ASCII
        if (!ondas.isEmpty()) {
            sb.append("\n    ; Datos para graficas 2D de ondas en consola (9 filas x 64 columnas)\n");
            sb.append("    con_sec_grf    db 10, \"[ GRAFICAS DE ONDAS ]\", 10, 0\n");
            sb.append("    tabla_seno     dd 0, 20, 38, 56, 71, 83, 92, 98, 100, 98, 92, 83, 71, 56, 38, 20\n");
            sb.append("                   dd 0, -20, -38, -56, -71, -83, -92, -98, -100, -98, -92, -83, -71, -56, -38, -20\n");
            sb.append("    grf_titulo_fmt db 10, \"  %s\", 10, 0\n");
            sb.append("    grf_y_pos      db \"  +%3d |\", 0\n");
            sb.append("    grf_y_cero     db \"    0  |\", 0\n");
            sb.append("    grf_y_neg      db \"  -%3d |\", 0\n");
            sb.append("    grf_y_vacio    db \"       |\", 0\n");
            sb.append("    grf_eje_x      db \"       +----------------------------------------------------------------\", 10, 0\n");
            for (int i = 0; i < ondas.size(); i++) {
                OndaInfo o = ondas.get(i);
                sb.append("    grf_lbl_").append(i)
                  .append("      db \"").append(o.destino).append(" (").append(o.tipoOp)
                  .append(", A=").append(o.amplitud).append(", f=").append(o.freqTexto).append(" Hz)\", 0\n");
            }
        } else {
            sb.append("\n    ; Datos para grafica de barras ASCII en consola\n");
            sb.append("    con_sec_grf    db 10, \"[ GRAFICA DE TELEMETRIA ]\", 10, 0\n");
            sb.append("    bar_lbl_fmt    db \"  %-18s [\", 0\n");
            sb.append("    bar_val_fmt    db \"] %6d\", 10, 0\n");
            int idx = 0;
            if (programa != null) {
                for (Sensor s : programa.sensoresDeclarados) {
                    sb.append("    bar_b_").append(idx++).append("        db \"").append(s.nombre()).append("\", 0\n");
                }
                for (String sen : senalesActivas) {
                    sb.append("    bar_b_").append(idx++).append("        db \"").append(sen).append("\", 0\n");
                }
                for (String act : programa.actuadores) {
                    sb.append("    bar_b_").append(idx++).append("        db \"").append(act).append("\", 0\n");
                }
            }
        }
    }

    // =============================================================
    //  SUBRUTINAS DE CONSOLA INTERACTIVA Y TABLA DE RESULTADOS
    // =============================================================

    private void emitirRutinasConsola(
            StringBuilder sb, Programa programa, Set<String> senalesActivas, boolean tieneSensores) {
        sb.append("\n; ============================================================================\n");
        sb.append(";  SUBRUTINAS DE CONSOLA INTERACTIVA (Win32 AllocConsole + Colores)\n");
        sb.append("; ============================================================================\n\n");

        // rt_color(attr): cambia el color de consola haciendo flush previo
        sb.append("rt_color:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    MOV EAX, [EBP+8]\n");
        sb.append("    CMP EAX, [con_col_act]\n");
        sb.append("    JE _COL_FIN\n");
        sb.append("    MOV [con_col_act], EAX\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fflush\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [EBP+8]\n");
        sb.append("    PUSH dword [con_hout]\n");
        sb.append("    CALL SetConsoleTextAttribute@8\n");
        sb.append("_COL_FIN:\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n\n");

        // rt_con_abrir: abre consola dedicada visible, configura título y banner
        sb.append("rt_con_abrir:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    CALL FreeConsole@0\n");
        sb.append("    CALL AllocConsole@0\n");
        sb.append("    PUSH con_titulo\n");
        sb.append("    CALL SetConsoleTitleA@4\n");
        sb.append("    PUSH -11\n");
        sb.append("    CALL GetStdHandle@4\n");
        sb.append("    MOV [con_hout], EAX\n");
        sb.append("    PUSH con_modo_w\n");
        sb.append("    PUSH con_out_dev\n");
        sb.append("    CALL fopen\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    MOV [con_out_fp], EAX\n");
        sb.append("    PUSH con_modo_r\n");
        sb.append("    PUSH con_in_dev\n");
        sb.append("    CALL fopen\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    MOV [con_in_fp], EAX\n");
        sb.append("    CMP dword [con_out_fp], 0\n");
        sb.append("    JE _CON_ABRIR_FIN\n");
        sb.append("    PUSH COL_CYAN\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_banner\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    PUSH COL_DEF\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("_CON_ABRIR_FIN:\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n\n");

        // rt_leer_sensores (solo si el programa declara sensores)
        if (tieneSensores) {
            sb.append("rt_leer_sensores:\n");
            sb.append("    PUSH EBP\n");
            sb.append("    MOV EBP, ESP\n");
            sb.append("    PUSH COL_AZUL\n");
            sb.append("    CALL rt_color\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    PUSH con_sec_in\n");
            sb.append("    PUSH dword [con_out_fp]\n");
            sb.append("    CALL fprintf\n");
            sb.append("    ADD ESP, 8\n");
            for (Sensor s : programa.sensoresDeclarados) {
                String sym = asmSym(s.nombre());
                String lblLoop = "_FLUSH_LN_" + (++contadorFlush);
                String lblOk = "_FLUSH_OK_" + contadorFlush;
                sb.append("    PUSH COL_DEF\n");
                sb.append("    CALL rt_color\n");
                sb.append("    ADD ESP, 4\n");
                sb.append("    PUSH con_p_").append(sym).append("\n");
                sb.append("    PUSH dword [con_out_fp]\n");
                sb.append("    CALL fprintf\n");
                sb.append("    ADD ESP, 8\n");
                sb.append("    PUSH COL_BLAN\n");
                sb.append("    CALL rt_color\n");
                sb.append("    ADD ESP, 4\n");
                sb.append("    PUSH dword [con_out_fp]\n");
                sb.append("    CALL fflush\n");
                sb.append("    ADD ESP, 4\n");
                sb.append("    PUSH ").append(sym).append("\n");
                sb.append("    PUSH con_fmt_d\n");
                sb.append("    PUSH dword [con_in_fp]\n");
                sb.append("    CALL fscanf\n");
                sb.append("    ADD ESP, 12\n");
                // Limpiar el resto de la línea después de cada lectura para evitar desincronizar sensores
                sb.append(lblLoop).append(":\n");
                sb.append("    PUSH dword [con_in_fp]\n");
                sb.append("    CALL fgetc\n");
                sb.append("    ADD ESP, 4\n");
                sb.append("    CMP EAX, 10\n");
                sb.append("    JE ").append(lblOk).append("\n");
                sb.append("    CMP EAX, -1\n");
                sb.append("    JNE ").append(lblLoop).append("\n");
                sb.append(lblOk).append(":\n");
            }
            sb.append("    PUSH COL_DEF\n");
            sb.append("    CALL rt_color\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    POP EBP\n");
            sb.append("    RET\n\n");
        }

        // rt_mostrar_resultados: estado final coloreado + tabla alineada
        sb.append("rt_mostrar_resultados:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    PUSH COL_CYAN\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_sec_res\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    PUSH COL_DEF\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_lbl_est\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");

        sb.append("    MOV EAX, [estado]\n");
        sb.append("    CMP EAX, PICO\n");
        sb.append("    JE _EST_PICO\n");
        sb.append("    CMP EAX, CAIDA\n");
        sb.append("    JE _EST_CAIDA\n");
        sb.append("    CMP EAX, INESTABLE\n");
        sb.append("    JE _EST_INES\n");
        sb.append("    PUSH COL_VERDE\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_est_norm\n");
        sb.append("    JMP _EST_PRN\n");
        sb.append("_EST_PICO:\n");
        sb.append("    PUSH COL_ROJO\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_est_pico\n");
        sb.append("    JMP _EST_PRN\n");
        sb.append("_EST_CAIDA:\n");
        sb.append("    PUSH COL_CYAN\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_est_caida\n");
        sb.append("    JMP _EST_PRN\n");
        sb.append("_EST_INES:\n");
        sb.append("    PUSH COL_AMAR\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_est_ines\n");
        sb.append("_EST_PRN:\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");

        boolean hayFilas = (programa != null && !programa.actuadores.isEmpty()) || !senalesActivas.isEmpty();
        if (hayFilas) {
            sb.append("    PUSH COL_GRIS\n");
            sb.append("    CALL rt_color\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    PUSH con_tbl_sep\n");
            sb.append("    PUSH dword [con_out_fp]\n");
            sb.append("    CALL fprintf\n");
            sb.append("    ADD ESP, 8\n");
            sb.append("    PUSH COL_BLAN\n");
            sb.append("    CALL rt_color\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    PUSH con_tbl_hdr\n");
            sb.append("    PUSH dword [con_out_fp]\n");
            sb.append("    CALL fprintf\n");
            sb.append("    ADD ESP, 8\n");
            sb.append("    PUSH COL_GRIS\n");
            sb.append("    CALL rt_color\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    PUSH con_tbl_sep\n");
            sb.append("    PUSH dword [con_out_fp]\n");
            sb.append("    CALL fprintf\n");
            sb.append("    ADD ESP, 8\n");

            if (programa != null && !programa.actuadores.isEmpty()) {
                sb.append("    PUSH COL_VERDE\n");
                sb.append("    CALL rt_color\n");
                sb.append("    ADD ESP, 4\n");
                for (String act : programa.actuadores) {
                    String sym = asmSym(act);
                    sb.append("    PUSH dword [").append(sym).append("]\n");
                    sb.append("    PUSH con_tipo_act\n");
                    sb.append("    PUSH con_n_act_").append(sym).append("\n");
                    sb.append("    PUSH con_tbl_row\n");
                    sb.append("    PUSH dword [con_out_fp]\n");
                    sb.append("    CALL fprintf\n");
                    sb.append("    ADD ESP, 20\n");
                }
            }
            if (!senalesActivas.isEmpty()) {
                sb.append("    PUSH COL_MAG\n");
                sb.append("    CALL rt_color\n");
                sb.append("    ADD ESP, 4\n");
                for (String sen : senalesActivas) {
                    String sym = asmSym(sen);
                    sb.append("    PUSH dword [").append(sym).append("]\n");
                    sb.append("    PUSH con_tipo_sen\n");
                    sb.append("    PUSH con_n_sen_").append(sym).append("\n");
                    sb.append("    PUSH con_tbl_row\n");
                    sb.append("    PUSH dword [con_out_fp]\n");
                    sb.append("    CALL fprintf\n");
                    sb.append("    ADD ESP, 20\n");
                }
            }
            sb.append("    PUSH COL_GRIS\n");
            sb.append("    CALL rt_color\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    PUSH con_tbl_sep\n");
            sb.append("    PUSH dword [con_out_fp]\n");
            sb.append("    CALL fprintf\n");
            sb.append("    ADD ESP, 8\n");
        }

        sb.append("    PUSH COL_DEF\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n\n");

        // rt_con_cerrar: pausa con ENTER y libera la consola
        sb.append("rt_con_cerrar:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    PUSH COL_AMAR\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_pausa\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fflush\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_in_fp]\n");
        sb.append("    CALL fgetc\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_in_fp]\n");
        sb.append("    CALL fclose\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fclose\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    CALL FreeConsole@0\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n");
    }

    // =============================================================
    //  GRÁFICAS ASCII EN CONSOLA (ONDAS 2D O BARRAS)
    // =============================================================

    private List<OndaInfo> recolectarOndas(Programa programa, TablaCuadruplos optimizada) {
        List<OndaInfo> ondas = new ArrayList<>();
        if (programa == null) return ondas;
        for (Calculo c : programa.todosLosCalculos()) {
            if (!c.esOperacion() || c.operacion == null) continue;
            String op = c.operacion.toUpperCase(Locale.ROOT);
            int tipoId = switch (op) {
                case "SENO" -> 0;
                case "COSENO" -> 1;
                case "CUADRADA" -> 2;
                default -> -1;
            };
            if (tipoId < 0) continue;
            if (!seUsaEnTabla(c.destino, optimizada)) continue;

            double ampD = parseParamDouble(c, "amplitud", 10.0);
            double freqD = parseParamDouble(c, "frecuencia", 1.0);
            int amp = Math.max(1, (int) Math.round(ampD));
            String freqTxt = (freqD == Math.rint(freqD))
                ? String.valueOf((long) freqD) : String.valueOf(freqD);
            // 2 ciclos visibles en 64 columnas (32 cols/ciclo) para máxima nitidez
            int ciclos = 2;
            ondas.add(new OndaInfo(c.destino, op, tipoId, amp, freqTxt, ciclos));
        }
        return ondas;
    }

    private static double parseParamDouble(Calculo c, String nombre, double def) {
        for (Parametro p : c.parametros) {
            if (p.nombre != null && p.nombre.equalsIgnoreCase(nombre) && p.valor != null) {
                try {
                    return Double.parseDouble(p.valor);
                } catch (NumberFormatException ignored) { }
            }
        }
        return def;
    }

    private void emitirRutinasGraficas(
            StringBuilder sb, Programa programa, List<OndaInfo> ondas, Set<String> senalesActivas) {
        sb.append("\n; ============================================================================\n");
        sb.append(";  GRAFICAS ASCII EN CONSOLA (x86 32-BIT)\n");
        sb.append("; ============================================================================\n\n");

        sb.append("rt_mostrar_graficas:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    PUSH COL_CYAN\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH con_sec_grf\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n\n");

        if (!ondas.isEmpty()) {
            for (int i = 0; i < ondas.size(); i++) {
                OndaInfo o = ondas.get(i);
                int col = COLORES_ONDA[i % COLORES_ONDA.length];
                sb.append("    ; Grafica ").append(i + 1).append(": ").append(o.destino).append("\n");
                sb.append("    PUSH ").append(col).append("\n");
                sb.append("    PUSH grf_lbl_").append(i).append("\n");
                sb.append("    PUSH ").append(o.ciclos).append("\n");
                sb.append("    PUSH ").append(o.amplitud).append("\n");
                sb.append("    PUSH ").append(o.tipoId).append("\n");
                sb.append("    CALL rt_dibujar_onda_ascii\n");
                sb.append("    ADD ESP, 20\n\n");
            }
        } else {
            int idx = 0;
            if (programa != null) {
                for (Sensor s : programa.sensoresDeclarados) {
                    emitirLlamadaBarraAscii(sb, asmSym(s.nombre()), idx++, "COL_AZUL", 250);
                }
                for (String sen : senalesActivas) {
                    emitirLlamadaBarraAscii(sb, asmSym(sen), idx++, "COL_MAG", 250);
                }
                for (String act : programa.actuadores) {
                    emitirLlamadaBarraAscii(sb, asmSym(act), idx++, "COL_VERDE", 100);
                }
            }
        }

        sb.append("    PUSH COL_DEF\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n");

        if (!ondas.isEmpty()) {
            emitirSubrutinaOndaAscii(sb);
        } else {
            emitirSubrutinaBarraAscii(sb);
        }
    }

    private static void emitirLlamadaBarraAscii(
            StringBuilder sb, String varNombre, int lblIdx, String colorConst, int escalaMax) {
        sb.append("    PUSH ").append(escalaMax).append("\n");
        sb.append("    PUSH ").append(colorConst).append("\n");
        sb.append("    PUSH bar_b_").append(lblIdx).append("\n");
        sb.append("    PUSH dword [").append(varNombre).append("]\n");
        sb.append("    CALL rt_dibujar_barra_ascii\n");
        sb.append("    ADD ESP, 16\n");
    }

    /**
     * Subrutina x86 que dibuja una onda 2D en consola (9 filas x 64 columnas).
     * Parámetros: {@code [EBP+8]=tipoId}, {@code [EBP+12]=amplitud},
     * {@code [EBP+16]=ciclos}, {@code [EBP+20]=ptrTitulo}, {@code [EBP+24]=color}.
     */
    private static void emitirSubrutinaOndaAscii(StringBuilder sb) {
        sb.append("\nrt_dibujar_onda_ascii:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    PUSH EBX\n");
        sb.append("    PUSH ESI\n");
        sb.append("    PUSH EDI\n\n");

        // Imprimir título de la onda en su color
        sb.append("    PUSH dword [EBP+24]\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [EBP+20]\n");
        sb.append("    PUSH grf_titulo_fmt\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n\n");

        // Bucle externo: EBX = fila (0..8)
        sb.append("    XOR EBX, EBX\n");
        sb.append("_OA_FILA:\n");
        sb.append("    CMP EBX, 9\n");
        sb.append("    JGE _OA_FIN\n\n");

        // Etiqueta del eje Y en gris
        sb.append("    PUSH COL_GRIS\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    CMP EBX, 0\n");
        sb.append("    JE _OA_Y_POS\n");
        sb.append("    CMP EBX, 4\n");
        sb.append("    JE _OA_Y_CERO\n");
        sb.append("    CMP EBX, 8\n");
        sb.append("    JE _OA_Y_NEG\n");
        sb.append("    PUSH grf_y_vacio\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    JMP _OA_COLS\n");
        sb.append("_OA_Y_POS:\n");
        sb.append("    PUSH dword [EBP+12]\n");
        sb.append("    PUSH grf_y_pos\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n");
        sb.append("    JMP _OA_COLS\n");
        sb.append("_OA_Y_CERO:\n");
        sb.append("    PUSH grf_y_cero\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    JMP _OA_COLS\n");
        sb.append("_OA_Y_NEG:\n");
        sb.append("    PUSH dword [EBP+12]\n");
        sb.append("    PUSH grf_y_neg\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n\n");

        // Bucle interno: EDI = columna (0..63)
        sb.append("_OA_COLS:\n");
        sb.append("    XOR EDI, EDI\n");
        sb.append("_OA_COL:\n");
        sb.append("    CMP EDI, 64\n");
        sb.append("    JGE _OA_NL\n\n");

        // fase = ((EDI * ciclos * 32) / 64) & 31 = ((EDI * ciclos) >> 1) & 31
        sb.append("    MOV EAX, EDI\n");
        sb.append("    IMUL EAX, [EBP+16]\n");
        sb.append("    SHR EAX, 1\n");
        sb.append("    MOV ECX, [EBP+8]     ; 0=SENO, 1=COSENO, 2=CUADRADA\n");
        sb.append("    CMP ECX, 1\n");
        sb.append("    JNE _OA_NO_COS\n");
        sb.append("    ADD EAX, 8\n");
        sb.append("_OA_NO_COS:\n");
        sb.append("    AND EAX, 31\n");
        sb.append("    MOV ESI, EAX         ; ESI = fase 0..31\n\n");

        // Si es CUADRADA: fila 0 en 0..15, fila 8 en 16..31, borde '|' en 15 y 31
        sb.append("    CMP ECX, 2\n");
        sb.append("    JE _OA_CUAD\n");

        // SENO / COSENO: rowTarget = 4 - round(tabla_seno[ESI] * 4 / 100)
        sb.append("    MOV EAX, [tabla_seno + ESI*4]\n");
        sb.append("    IMUL EAX, 4\n");
        sb.append("    CMP EAX, 0\n");
        sb.append("    JL _OA_NEG_R\n");
        sb.append("    ADD EAX, 50\n");
        sb.append("    JMP _OA_DIV_R\n");
        sb.append("_OA_NEG_R:\n");
        sb.append("    SUB EAX, 50\n");
        sb.append("_OA_DIV_R:\n");
        sb.append("    CDQ\n");
        sb.append("    MOV ECX, 100\n");
        sb.append("    IDIV ECX\n");
        sb.append("    MOV EDX, 4\n");
        sb.append("    SUB EDX, EAX         ; EDX = fila objetivo (0..8)\n");
        sb.append("    CMP EBX, EDX\n");
        sb.append("    JE _OA_PUT_STAR\n");
        sb.append("    JMP _OA_PUT_BG\n\n");

        sb.append("_OA_CUAD:\n");
        sb.append("    CMP ESI, 16\n");
        sb.append("    JL _OA_CUAD_HI\n");
        sb.append("    CMP EBX, 8\n");
        sb.append("    JE _OA_PUT_STAR\n");
        sb.append("    CMP ESI, 31\n");
        sb.append("    JE _OA_PUT_BAR\n");
        sb.append("    JMP _OA_PUT_BG\n");
        sb.append("_OA_CUAD_HI:\n");
        sb.append("    CMP EBX, 0\n");
        sb.append("    JE _OA_PUT_STAR\n");
        sb.append("    CMP ESI, 15\n");
        sb.append("    JE _OA_PUT_BAR\n");
        sb.append("    JMP _OA_PUT_BG\n\n");

        sb.append("_OA_PUT_STAR:\n");
        sb.append("    PUSH dword [EBP+24]\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH 42              ; '*'\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    JMP _OA_NEXT_C\n\n");

        sb.append("_OA_PUT_BAR:\n");
        sb.append("    PUSH dword [EBP+24]\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH 124             ; '|'\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    JMP _OA_NEXT_C\n\n");

        sb.append("_OA_PUT_BG:\n");
        sb.append("    CMP EBX, 4\n");
        sb.append("    JE _OA_PUT_DASH\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH 32              ; ' '\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    JMP _OA_NEXT_C\n");
        sb.append("_OA_PUT_DASH:\n");
        sb.append("    PUSH COL_GRIS\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH 45              ; '-'\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n\n");

        sb.append("_OA_NEXT_C:\n");
        sb.append("    INC EDI\n");
        sb.append("    JMP _OA_COL\n\n");

        sb.append("_OA_NL:\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH 10\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    INC EBX\n");
        sb.append("    JMP _OA_FILA\n\n");

        sb.append("_OA_FIN:\n");
        sb.append("    PUSH COL_GRIS\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH grf_eje_x\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    POP EDI\n");
        sb.append("    POP ESI\n");
        sb.append("    POP EBX\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n");
    }

    /**
     * Subrutina x86 para dibujar una barra horizontal ASCII de 40 columnas.
     * Parámetros: {@code [EBP+8]=valor}, {@code [EBP+12]=ptrEtiqueta},
     * {@code [EBP+16]=color}, {@code [EBP+20]=escalaMax}.
     */
    private static void emitirSubrutinaBarraAscii(StringBuilder sb) {
        sb.append("\nrt_dibujar_barra_ascii:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    PUSH EBX\n");
        sb.append("    PUSH EDI\n\n");

        // llenos = clamp(|valor| * 40 / escalaMax, 0, 40) sin overflow en IMUL
        sb.append("    MOV EBX, [EBP+20]\n");
        sb.append("    CMP EBX, 0\n");
        sb.append("    JG _BA_ESC_OK\n");
        sb.append("    MOV EBX, 100\n");
        sb.append("_BA_ESC_OK:\n");
        sb.append("    MOV EAX, [EBP+8]\n");
        sb.append("    CMP EAX, 0\n");
        sb.append("    JGE _BA_POS\n");
        sb.append("    NEG EAX\n");
        sb.append("    JNO _BA_POS\n");
        sb.append("    MOV EAX, 40          ; INT_MIN -> barra llena\n");
        sb.append("    JMP _BA_OK\n");
        sb.append("_BA_POS:\n");
        sb.append("    CMP EAX, EBX\n");
        sb.append("    JL _BA_CALC\n");
        sb.append("    MOV EAX, 40          ; |valor| >= escalaMax -> evita overflow en IMUL\n");
        sb.append("    JMP _BA_OK\n");
        sb.append("_BA_CALC:\n");
        sb.append("    IMUL EAX, 40\n");
        sb.append("    CDQ\n");
        sb.append("    IDIV EBX\n");
        sb.append("    CMP EAX, 0\n");
        sb.append("    JNE _BA_OK\n");
        sb.append("    CMP dword [EBP+8], 0\n");
        sb.append("    JE _BA_OK\n");
        sb.append("    MOV EAX, 1           ; minimo 1 bloque visible si valor != 0\n");
        sb.append("_BA_OK:\n");
        sb.append("    MOV EBX, EAX         ; EBX = bloques llenos (0..40)\n\n");

        sb.append("    PUSH COL_DEF\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [EBP+12]\n");
        sb.append("    PUSH bar_lbl_fmt\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n\n");

        sb.append("    XOR EDI, EDI\n");
        sb.append("_BA_LOOP:\n");
        sb.append("    CMP EDI, 40\n");
        sb.append("    JGE _BA_END\n");
        sb.append("    CMP EDI, EBX\n");
        sb.append("    JGE _BA_EMPTY\n");
        sb.append("    PUSH dword [EBP+16]\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH 35              ; '#'\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("    JMP _BA_NEXT\n");
        sb.append("_BA_EMPTY:\n");
        sb.append("    PUSH COL_GRIS\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH 46              ; '.'\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n");
        sb.append("_BA_NEXT:\n");
        sb.append("    INC EDI\n");
        sb.append("    JMP _BA_LOOP\n\n");

        sb.append("_BA_END:\n");
        sb.append("    PUSH COL_BLAN\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
        sb.append("    PUSH dword [EBP+8]\n");
        sb.append("    PUSH bar_val_fmt\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n\n");

        sb.append("    POP EDI\n");
        sb.append("    POP EBX\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n");
    }

    // =============================================================
    //  TRADUCCIÓN DE CUÁDRUPLOS A x86 32-BIT
    // =============================================================

    private void emitirInstruccion(StringBuilder sb, Cuadruplo q) {
        String op = q.op;
        if ("LABEL".equals(op)) {
            sb.append(q.resultado).append(":\n");
            return;
        }
        sb.append("    ; ").append(q).append("\n");

        switch (op) {
            case "=" -> {
                if ("muestreo".equals(q.resultado) && esNumero(q.arg1)) {
                    long ms = Math.max(1L, Math.round(Double.parseDouble(q.arg1) * 1000.0));
                    sb.append("    MOV EAX, ").append(ms)
                      .append("    ; ").append(q.arg1).append(" s (en ms)\n");
                } else {
                    sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                }
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "+", "SUMA" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
                sb.append("    ADD EAX, EBX\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "-" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
                sb.append("    SUB EAX, EBX\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "*" -> emitirMultiplicacion(sb, q);
            case "/" -> emitirDivision(sb, q);
            case "NEG" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    NEG EAX\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "ABS" -> {
                String lbl = "_ABS_OK_" + (++contadorAbs);
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    CMP EAX, 0\n");
                sb.append("    JGE ").append(lbl).append("\n");
                sb.append("    NEG EAX\n");
                sb.append(lbl).append(":\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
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
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "AND" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    AND EAX, ").append(operando(q.arg2)).append("\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "OR" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    OR EAX, ").append(operando(q.arg2)).append("\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "NOT" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    XOR EAX, 1\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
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
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            default -> sb.append("    NOP ; operacion no mapeada: ").append(op).append("\n");
        }
    }

    private void emitirMultiplicacion(StringBuilder sb, Cuadruplo q) {
        String dst = asmSym(q.resultado);
        // Soportar factor decimal tanto en arg2 como en arg1 (la multiplicación es conmutativa)
        String factorDecimal = null;
        String otroOperando = null;
        if (esDecimal(q.arg2)) {
            factorDecimal = q.arg2;
            otroOperando = q.arg1;
        } else if (esDecimal(q.arg1)) {
            factorDecimal = q.arg1;
            otroOperando = q.arg2;
        }

        if (factorDecimal != null) {
            double f = Double.parseDouble(factorDecimal);
            if (f == 0.5 || f == 0.25 || f == 0.125) {
                long div = Math.round(1.0 / f);
                sb.append("    MOV EAX, ").append(operando(otroOperando)).append("\n");
                sb.append("    CDQ\n");
                sb.append("    MOV EBX, ").append(div).append("\n");
                sb.append("    IDIV EBX\n");
                sb.append("    MOV [").append(dst).append("], EAX\n");
                return;
            }
            long escala = escalaDecimal(f);
            long num = Math.round(f * escala);
            sb.append("    MOV EAX, ").append(operando(otroOperando)).append("\n");
            sb.append("    IMUL EAX, ").append(num).append("    ; * ").append(factorDecimal)
              .append(" (escala x").append(escala).append(")\n");
            sb.append("    CDQ\n");
            sb.append("    MOV EBX, ").append(escala).append("\n");
            sb.append("    IDIV EBX\n");
            sb.append("    MOV [").append(dst).append("], EAX\n");
            return;
        }
        sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
        sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
        sb.append("    IMUL EAX, EBX\n");
        sb.append("    MOV [").append(dst).append("], EAX\n");
    }

    private void emitirDivision(StringBuilder sb, Cuadruplo q) {
        String dst = asmSym(q.resultado);
        String lblOk = "_DIV_OK_" + (++contadorDiv);
        String lblFin = "_DIV_FIN_" + contadorDiv;

        if (esDecimal(q.arg2)) {
            double d = Double.parseDouble(q.arg2);
            long escala = escalaDecimal(d);
            long denomEsc = Math.round(d * escala);
            sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
            sb.append("    IMUL EAX, ").append(escala).append("    ; / ").append(q.arg2)
              .append(" (escala x").append(escala).append(")\n");
            sb.append("    MOV EBX, ").append(denomEsc).append("\n");
        } else {
            sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
            sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
        }
        // Protección en tiempo de ejecución contra división entre cero
        sb.append("    CMP EBX, 0\n");
        sb.append("    JNE ").append(lblOk).append("\n");
        sb.append("    XOR EAX, EAX\n");
        sb.append("    JMP ").append(lblFin).append("\n");
        sb.append(lblOk).append(":\n");
        sb.append("    CDQ\n");
        sb.append("    IDIV EBX\n");
        sb.append(lblFin).append(":\n");
        sb.append("    MOV [").append(dst).append("], EAX\n");
    }

    /** Escala potencia de 10 (100..100000) para representar decimales pequeños sin colapsarlos a 0. */
    private static long escalaDecimal(double valor) {
        double abs = Math.abs(valor);
        if (abs == 0.0) return 100L;
        long escala = 100L;
        while (escala < 100_000L && Math.round(abs * escala) == 0L) {
            escala *= 10L;
        }
        return escala;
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
                    sb.append("    PUSH EBX\n");
                    sb.append("    MOV EAX, [EBP+8]     ; amplitud\n");
                    sb.append("    IMUL EAX, 7          ; aprox entera de sin(45 deg) ~ 0.7\n");
                    sb.append("    CDQ\n");
                    sb.append("    MOV EBX, 10\n");
                    sb.append("    IDIV EBX\n");
                    sb.append("    POP EBX\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
                case "COSENO" -> {
                    sb.append("\nrt_coseno:\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    PUSH EBX\n");
                    sb.append("    MOV EAX, [EBP+8]     ; amplitud\n");
                    sb.append("    IMUL EAX, 7          ; aprox entera de cos(45 deg) ~ 0.7\n");
                    sb.append("    CDQ\n");
                    sb.append("    MOV EBX, 10\n");
                    sb.append("    IDIV EBX\n");
                    sb.append("    POP EBX\n");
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

    private String operando(String arg) {
        if (arg == null) return "0";
        if (ESTADOS_LITERAL.contains(arg)) return arg;
        if (esNumero(arg)) return formatoEntero(arg);
        return "[" + asmSym(arg) + "]";
    }

    private String operandoPila(String arg) {
        if (arg == null) return "0";
        if (esNumero(arg)) return formatoEntero(arg);
        return "dword [" + asmSym(arg) + "]";
    }

    /**
     * Devuelve un nombre de símbolo seguro para NASM: conserva intactos los
     * identificadores ASCII válidos que no chocan con palabras reservadas ni
     * prefijos internos, y prefija/sanitiza solo cuando hay riesgo de colisión.
     */
    private String asmSym(String nombre) {
        if (nombre == null || nombre.isEmpty()) return "v_anon";
        if ("estado".equals(nombre) || "muestreo".equals(nombre)) return nombre;
        String existente = mapaSimbolos.get(nombre);
        if (existente != null) return existente;

        StringBuilder limpio = new StringBuilder();
        boolean requirioSanitizar = false;
        for (int i = 0; i < nombre.length(); i++) {
            char c = nombre.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_') {
                limpio.append(c);
            } else {
                limpio.append("_u").append(Integer.toHexString(c));
                requirioSanitizar = true;
            }
        }
        String base = limpio.toString();
        String lower = base.toLowerCase(Locale.ROOT);
        boolean colisiona = requirioSanitizar
            || RESERVADAS_NASM.contains(lower)
            || ESTADOS_LITERAL.contains(base.toUpperCase(Locale.ROOT))
            || lower.startsWith("rt_") || lower.startsWith("con_")
            || lower.startsWith("grf_") || lower.startsWith("bar_")
            || lower.startsWith("col_") || base.startsWith("_")
            || (base.length() >= 2 && (base.charAt(0) == 'L' || base.charAt(0) == 'l')
                && base.substring(1).chars().allMatch(Character::isDigit));

        String candidato = colisiona ? "v_" + base : base;
        String unico = candidato;
        int sufijo = 1;
        while (simbolosAsmUsados.contains(unico)) {
            unico = candidato + "_" + (sufijo++);
        }
        simbolosAsmUsados.add(unico);
        mapaSimbolos.put(nombre, unico);
        return unico;
    }

    private static boolean esIdentificadorVariable(String s) {
        return s != null && !s.isEmpty() && !esNumero(s) && !ESTADOS_LITERAL.contains(s);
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
        return esNumero(s) && s.contains(".");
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

    private static String escaparComillas(String s) {
        return s.replace("\"", "").replace("'", "");
    }
}
