package timotomata.objeto;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
 * Generador de código objeto en ensamblador x86 de 32 bits para SASM (NASM).
 * Consume el AST {@link Programa} y la {@link TablaCuadruplos} optimizada por
 * {@code OptimizadorCuadruplos} para emitir un archivo {@code .asm} autocontenido
 * con consola interactiva Win32, lectura de sensores, tabla de resultados y gráficas ASCII.
 */
public final class GeneradorCodigoObjeto {

    // Constantes de estados, palabras reservadas NASM y paleta de colores Win32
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
        "cmain", "tabla_seno"
    );

    private static final int[] COLORES_ONDA = { 0x0B, 0x0A, 0x0C, 0x0D, 0x0E };

    // Estado interno de etiquetas únicas y sanitización de símbolos NASM
    private int contadorAbs = 0;
    private int contadorDiv = 0;
    private final Map<String, String> mapaSimbolos = new HashMap<>();
    private final Set<String> simbolosAsmUsados = new LinkedHashSet<>();

    /** Metadatos de una onda (SENO, COSENO o CUADRADA) a graficar en consola. */
    private record OndaInfo(String destino, String tipoOp, int tipoId,
                            int amplitud, String freqTexto) {}

    /** Genera el código ensamblador x86 de 32 bits listo para SASM (NASM). */
    public String generar(Programa programa, TablaCuadruplos optimizada, String nombreArchivo) {
        // Reinicia estado interno y analiza qué rutinas y símbolos siguen activos
        contadorAbs = 0;
        contadorDiv = 0;
        mapaSimbolos.clear();
        simbolosAsmUsados.clear();
        simbolosAsmUsados.add("estado");
        simbolosAsmUsados.add("muestreo");
        StringBuilder sb = new StringBuilder();

        Set<String> rutinasUsadas = new LinkedHashSet<>();
        Set<String> usadosEnTabla = new HashSet<>();
        for (Cuadruplo q : optimizada.cuadruplos()) {
            if (esRutinaSenal(q.op)) rutinasUsadas.add(q.op);
            if (q.resultado != null) usadosEnTabla.add(q.resultado);
            if (q.arg1 != null) usadosEnTabla.add(q.arg1);
            if (q.arg2 != null) usadosEnTabla.add(q.arg2);
        }

        // Determina ondas, sensores, actuadores y señales activas para condicionar secciones
        List<OndaInfo> ondas = recolectarOndas(programa, usadosEnTabla);
        boolean tieneSensores = programa != null && !programa.sensoresDeclarados.isEmpty();
        boolean tieneActuadores = programa != null && !programa.actuadores.isEmpty();

        Set<String> declaradosEnData = new LinkedHashSet<>();
        declaradosEnData.add("estado");
        declaradosEnData.add("muestreo");

        Set<String> senalesActivas = new LinkedHashSet<>();
        if (programa != null) {
            for (Simbolo sym : programa.simbolos.todos()) {
                if (sym.clase() == Simbolo.Clase.SENAL && usadosEnTabla.contains(sym.nombre())) {
                    senalesActivas.add(sym.nombre());
                }
            }
        }
        boolean hayGraficas = !ondas.isEmpty() || tieneSensores || tieneActuadores || !senalesActivas.isEmpty();

        // Emite encabezado NASM, inclusión de io.inc y símbolos externos Win32/CRT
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
        if (hayGraficas) {
            sb.append("extern fputc\n");
        }
        sb.append("extern fclose\n\n");

        // Emite constantes de estado, colores Win32 y registros globales en .data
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

        // Declara variables en .data para sensores, actuadores y señales derivadas activas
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

        if (tieneActuadores) {
            sb.append("\n    ; Actuadores (salidas del controlador)\n");
            for (String act : programa.actuadores) {
                if (declaradosEnData.add(act)) {
                    sb.append(String.format("    %-20s dd 0    ; ACTUADOR\n", asmSym(act)));
                }
            }
        }

        if (!senalesActivas.isEmpty()) {
            sb.append("\n    ; Senales derivadas\n");
            for (Simbolo sym : programa.simbolos.todos()) {
                if (senalesActivas.contains(sym.nombre()) && declaradosEnData.add(sym.nombre())) {
                    sb.append(String.format("    %-20s dd 0    ; SENAL %s\n",
                        asmSym(sym.nombre()), sym.nombreTipo()));
                }
            }
        }

        // Declara temporales de trabajo y símbolos referenciados aún no emitidos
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

        emitirDatosConsolaYGraficas(sb, programa, ondas, senalesActivas, nombreArchivo,
            tieneSensores, tieneActuadores, hayGraficas);

        // Emite punto de entrada CMAIN: apertura de consola, lectura, cuerpo y cierre
        sb.append("\nsection .text\n");
        sb.append("    global CMAIN\n\n");
        sb.append("CMAIN:\n");
        sb.append("    PUSH EBX\n\n");

        sb.append("    ; 1. Abrir consola interactiva dedicada\n");
        sb.append("    CALL rt_con_abrir\n");
        sb.append("    CMP dword [con_out_fp], 0\n");
        sb.append("    JE _CMAIN_ERR_CON\n");
        sb.append("    CMP dword [con_in_fp], 0\n");
        sb.append("    JE _CMAIN_ERR_CON\n\n");

        if (tieneSensores) {
            sb.append("    ; 2. Lectura interactiva de sensores\n");
            sb.append("    CALL rt_leer_sensores\n\n");
        }

        sb.append("    ; 3. Ejecucion de calculos y reglas\n");
        for (Cuadruplo q : optimizada.cuadruplos()) {
            emitirInstruccion(sb, q);
        }

        sb.append("\n    ; 4. Tabla de resultados y graficas ASCII en consola\n");
        sb.append("    CALL rt_mostrar_resultados\n");
        if (hayGraficas) {
            sb.append("    CALL rt_mostrar_graficas\n");
        }

        // Rutina de cierre seguro y liberación en caso de error al abrir consola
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

        // Emite subrutinas auxiliares de consola, gráficas y señales
        emitirRutinasConsola(sb, programa, senalesActivas, tieneSensores, tieneActuadores);
        if (hayGraficas) {
            emitirRutinasGraficas(sb, programa, ondas, senalesActivas);
        }
        emitirRutinasSenal(sb, rutinasUsadas);

        return sb.toString();
    }

    /** Emite en {@code .data} las cadenas, tablas y recursos usados por la consola y las gráficas ASCII. */
    private void emitirDatosConsolaYGraficas(
            StringBuilder sb, Programa programa, List<OndaInfo> ondas,
            Set<String> senalesActivas, String nombreArchivo,
            boolean tieneSensores, boolean tieneActuadores, boolean hayGraficas) {
        // Emite manejadores Win32, títulos, encabezados y etiquetas de estados
        String tituloDoc = (nombreArchivo == null || nombreArchivo.isBlank())
            ? "Timotomata" : nombreArchivo;
        String tituloLimpio = escaparComillas(tituloDoc).replace("%", "");
        boolean hayFilas = tieneActuadores || !senalesActivas.isEmpty();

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
            sb.append("    con_sec_in     db 10, \"[ ENTRADA DE SENSORES ]\", 10, 0\n");
        }
        sb.append("    con_banner     db \"========================================================================\", 10\n");
        sb.append("                   db \"  TIMOTOMATA  |  ").append(tituloLimpio).append("\", 10\n");
        sb.append("                   db \"========================================================================\", 10, 0\n");
        sb.append("    con_sec_res    db 10, \"[ RESULTADO DEL SISTEMA ]\", 10, 0\n");
        sb.append("    con_lbl_est    db \"  Estado final : \", 0\n");
        sb.append("    con_est_norm   db \"NORMAL\", 10, 0\n");
        sb.append("    con_est_pico   db \"PICO\", 10, 0\n");
        sb.append("    con_est_caida  db \"CAIDA\", 10, 0\n");
        sb.append("    con_est_ines   db \"INESTABLE\", 10, 0\n");

        // Emite formatos de tabla y prompts alineados para sensores, actuadores y señales
        if (hayFilas) {
            sb.append("    con_tbl_sep    db \"+--------------------------+-------------+--------------+\", 10, 0\n");
            sb.append("    con_tbl_hdr    db \"| Variable                 | Tipo        |        Valor |\", 10, 0\n");
            sb.append("    con_tbl_row    db \"| %-24s | %-11s | %12d |\", 10, 0\n");
        }
        if (tieneActuadores) {
            sb.append("    con_tipo_act   db \"ACTUADOR\", 0\n");
        }
        if (!senalesActivas.isEmpty()) {
            sb.append("    con_tipo_sen   db \"SENAL\", 0\n");
        }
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

        if (tieneActuadores) {
            for (String act : programa.actuadores) {
                sb.append("    con_n_act_").append(asmSym(act)).append(" db \"").append(escaparComillas(act)).append("\", 0\n");
            }
        }
        for (String sen : senalesActivas) {
            sb.append("    con_n_sen_").append(asmSym(sen)).append(" db \"").append(escaparComillas(sen)).append("\", 0\n");
        }

        if (!hayGraficas) return;

        // Emite tablas y etiquetas para gráficas 2D de ondas o barras ASCII de telemetría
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

    /** Emite las subrutinas NASM de consola Win32: colores, apertura, lectura de sensores, resultados y cierre. */
    private void emitirRutinasConsola(
            StringBuilder sb, Programa programa, Set<String> senalesActivas,
            boolean tieneSensores, boolean tieneActuadores) {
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
        emitirColor(sb, "COL_CYAN");
        emitirPrint(sb, "con_banner");
        emitirColor(sb, "COL_DEF");
        sb.append("_CON_ABRIR_FIN:\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n\n");

        // rt_leer_sensor y rt_leer_sensores (solo si el programa declara sensores)
        if (tieneSensores) {
            sb.append("rt_leer_sensor:\n");
            sb.append("    PUSH EBP\n");
            sb.append("    MOV EBP, ESP\n");
            emitirColor(sb, "COL_DEF");
            emitirPrint(sb, "dword [EBP+8]");
            emitirColor(sb, "COL_BLAN");
            sb.append("    PUSH dword [con_out_fp]\n");
            sb.append("    CALL fflush\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    PUSH dword [EBP+12]\n");
            sb.append("    PUSH con_fmt_d\n");
            sb.append("    PUSH dword [con_in_fp]\n");
            sb.append("    CALL fscanf\n");
            sb.append("    ADD ESP, 12\n");
            sb.append("_FLUSH_LN:\n");
            sb.append("    PUSH dword [con_in_fp]\n");
            sb.append("    CALL fgetc\n");
            sb.append("    ADD ESP, 4\n");
            sb.append("    CMP EAX, 10\n");
            sb.append("    JE _FLUSH_OK\n");
            sb.append("    CMP EAX, -1\n");
            sb.append("    JNE _FLUSH_LN\n");
            sb.append("_FLUSH_OK:\n");
            sb.append("    POP EBP\n");
            sb.append("    RET\n\n");

            sb.append("rt_leer_sensores:\n");
            sb.append("    PUSH EBP\n");
            sb.append("    MOV EBP, ESP\n");
            emitirColor(sb, "COL_AZUL");
            emitirPrint(sb, "con_sec_in");
            for (Sensor s : programa.sensoresDeclarados) {
                String sym = asmSym(s.nombre());
                sb.append("    PUSH ").append(sym).append("\n");
                sb.append("    PUSH con_p_").append(sym).append("\n");
                sb.append("    CALL rt_leer_sensor\n");
                sb.append("    ADD ESP, 8\n");
            }
            emitirColor(sb, "COL_DEF");
            sb.append("    POP EBP\n");
            sb.append("    RET\n\n");
        }

        // rt_mostrar_resultados: estado final coloreado y tabla de actuadores/señales
        sb.append("rt_mostrar_resultados:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        emitirColor(sb, "COL_CYAN");
        emitirPrint(sb, "con_sec_res");
        emitirColor(sb, "COL_DEF");
        emitirPrint(sb, "con_lbl_est");

        sb.append("    MOV EAX, [estado]\n");
        sb.append("    CMP EAX, PICO\n");
        sb.append("    JE _EST_PICO\n");
        sb.append("    CMP EAX, CAIDA\n");
        sb.append("    JE _EST_CAIDA\n");
        sb.append("    CMP EAX, INESTABLE\n");
        sb.append("    JE _EST_INES\n");
        emitirColor(sb, "COL_VERDE");
        sb.append("    PUSH con_est_norm\n");
        sb.append("    JMP _EST_PRN\n");
        sb.append("_EST_PICO:\n");
        emitirColor(sb, "COL_ROJO");
        sb.append("    PUSH con_est_pico\n");
        sb.append("    JMP _EST_PRN\n");
        sb.append("_EST_CAIDA:\n");
        emitirColor(sb, "COL_CYAN");
        sb.append("    PUSH con_est_caida\n");
        sb.append("    JMP _EST_PRN\n");
        sb.append("_EST_INES:\n");
        emitirColor(sb, "COL_AMAR");
        sb.append("    PUSH con_est_ines\n");
        sb.append("_EST_PRN:\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");

        if (tieneActuadores || !senalesActivas.isEmpty()) {
            emitirColor(sb, "COL_GRIS");
            emitirPrint(sb, "con_tbl_sep");
            emitirColor(sb, "COL_BLAN");
            emitirPrint(sb, "con_tbl_hdr");
            emitirColor(sb, "COL_GRIS");
            emitirPrint(sb, "con_tbl_sep");

            if (tieneActuadores) {
                emitirFilasTabla(sb, programa.actuadores, "COL_VERDE", "con_tipo_act", "con_n_act_");
            }
            if (!senalesActivas.isEmpty()) {
                emitirFilasTabla(sb, senalesActivas, "COL_MAG", "con_tipo_sen", "con_n_sen_");
            }
            emitirColor(sb, "COL_GRIS");
            emitirPrint(sb, "con_tbl_sep");
        }

        emitirColor(sb, "COL_DEF");
        sb.append("    POP EBP\n");
        sb.append("    RET\n\n");

        // rt_con_cerrar: pausa con ENTER y libera la consola
        sb.append("rt_con_cerrar:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        emitirColor(sb, "COL_AMAR");
        emitirPrint(sb, "con_pausa");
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

    /** Emite las llamadas a {@code fprintf} para imprimir las filas de variables en la tabla de resultados. */
    private void emitirFilasTabla(
            StringBuilder sb, Iterable<String> vars,
            String color, String tipoSym, String prefijoNombre) {
        emitirColor(sb, color);
        for (String nombre : vars) {
            String sym = asmSym(nombre);
            sb.append("    PUSH dword [").append(sym).append("]\n");
            sb.append("    PUSH ").append(tipoSym).append("\n");
            sb.append("    PUSH ").append(prefijoNombre).append(sym).append("\n");
            sb.append("    PUSH con_tbl_row\n");
            sb.append("    PUSH dword [con_out_fp]\n");
            sb.append("    CALL fprintf\n");
            sb.append("    ADD ESP, 20\n");
        }
    }

    /** Extrae de los {@link Calculo} del {@link Programa} los metadatos {@link OndaInfo} de ondas activas. */
    private List<OndaInfo> recolectarOndas(Programa programa, Set<String> usadosEnTabla) {
        List<OndaInfo> ondas = new ArrayList<>();
        if (programa == null) return ondas;

        // Filtra operaciones periódicas activas y extrae amplitud y frecuencia
        for (Calculo c : programa.todosLosCalculos()) {
            if (!c.esOperacion() || c.operacion == null) continue;
            String op = c.operacion.toUpperCase(Locale.ROOT);
            int tipoId = switch (op) {
                case "SENO" -> 0;
                case "COSENO" -> 1;
                case "CUADRADA" -> 2;
                default -> -1;
            };
            if (tipoId < 0 || !usadosEnTabla.contains(c.destino)) continue;

            double ampD = parseParamDouble(c, "amplitud", 10.0);
            double freqD = parseParamDouble(c, "frecuencia", 1.0);
            int amp = Math.max(1, (int) Math.round(ampD));
            String freqTxt = (freqD == Math.rint(freqD))
                ? String.valueOf((long) freqD) : String.valueOf(freqD);
            ondas.add(new OndaInfo(c.destino, op, tipoId, amp, freqTxt));
        }
        return ondas;
    }

    /** Obtiene un parámetro numérico del {@link Calculo} o devuelve el valor por defecto. */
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

    /** Emite el despachador {@code rt_mostrar_graficas} y la subrutina de ondas o barras correspondiente. */
    private void emitirRutinasGraficas(
            StringBuilder sb, Programa programa, List<OndaInfo> ondas, Set<String> senalesActivas) {
        sb.append("\n; ============================================================================\n");
        sb.append(";  GRAFICAS ASCII EN CONSOLA (x86 32-BIT)\n");
        sb.append("; ============================================================================\n\n");

        sb.append("rt_mostrar_graficas:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        emitirColor(sb, "COL_CYAN");
        emitirPrint(sb, "con_sec_grf");
        sb.append("\n");

        // Invoca la gráfica 2D por cada onda o las barras de telemetría por variable
        if (!ondas.isEmpty()) {
            for (int i = 0; i < ondas.size(); i++) {
                OndaInfo o = ondas.get(i);
                int col = COLORES_ONDA[i % COLORES_ONDA.length];
                sb.append("    ; Grafica ").append(i + 1).append(": ").append(o.destino).append("\n");
                sb.append("    PUSH ").append(col).append("\n");
                sb.append("    PUSH grf_lbl_").append(i).append("\n");
                sb.append("    PUSH ").append(o.amplitud).append("\n");
                sb.append("    PUSH ").append(o.tipoId).append("\n");
                sb.append("    CALL rt_dibujar_onda_ascii\n");
                sb.append("    ADD ESP, 16\n\n");
            }
        } else if (programa != null) {
            int idx = 0;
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

        emitirColor(sb, "COL_DEF");
        sb.append("    POP EBP\n");
        sb.append("    RET\n");

        // Emite únicamente la subrutina de dibujo que se invocó
        if (!ondas.isEmpty()) {
            emitirSubrutinaOndaAscii(sb);
        } else {
            emitirSubrutinaBarraAscii(sb);
        }
    }

    /** Emite una invocación cdecl a {@code rt_dibujar_barra_ascii} para una variable de telemetría. */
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
     * Subrutina x86 que dibuja una onda 2D en consola (9 filas x 64 columnas, 2 ciclos).
     * Parámetros: {@code [EBP+8]=tipoId}, {@code [EBP+12]=amplitud},
     * {@code [EBP+16]=ptrTitulo}, {@code [EBP+20]=color}.
     */
    private static void emitirSubrutinaOndaAscii(StringBuilder sb) {
        sb.append("\nrt_dibujar_onda_ascii:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    PUSH EBX\n");
        sb.append("    PUSH ESI\n");
        sb.append("    PUSH EDI\n\n");

        // Imprimir título de la onda en su color
        emitirColor(sb, "dword [EBP+20]");
        sb.append("    PUSH dword [EBP+16]\n");
        sb.append("    PUSH grf_titulo_fmt\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n\n");

        // Bucle externo: EBX = fila (0..8) y etiqueta del eje Y
        sb.append("    XOR EBX, EBX\n");
        sb.append("_OA_FILA:\n");
        sb.append("    CMP EBX, 9\n");
        sb.append("    JGE _OA_FIN\n\n");

        emitirColor(sb, "COL_GRIS");
        sb.append("    CMP EBX, 0\n");
        sb.append("    JE _OA_Y_POS\n");
        sb.append("    CMP EBX, 4\n");
        sb.append("    JE _OA_Y_CERO\n");
        sb.append("    CMP EBX, 8\n");
        sb.append("    JE _OA_Y_NEG\n");
        emitirPrint(sb, "grf_y_vacio");
        sb.append("    JMP _OA_COLS\n");
        sb.append("_OA_Y_POS:\n");
        sb.append("    PUSH dword [EBP+12]\n");
        sb.append("    PUSH grf_y_pos\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n");
        sb.append("    JMP _OA_COLS\n");
        sb.append("_OA_Y_CERO:\n");
        emitirPrint(sb, "grf_y_cero");
        sb.append("    JMP _OA_COLS\n");
        sb.append("_OA_Y_NEG:\n");
        sb.append("    PUSH dword [EBP+12]\n");
        sb.append("    PUSH grf_y_neg\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 12\n\n");

        // Bucle interno: EDI = columna (0..63), 2 ciclos -> fase = EDI & 31
        sb.append("_OA_COLS:\n");
        sb.append("    XOR EDI, EDI\n");
        sb.append("_OA_COL:\n");
        sb.append("    CMP EDI, 64\n");
        sb.append("    JGE _OA_NL\n\n");

        sb.append("    MOV EAX, EDI\n");
        sb.append("    MOV ECX, [EBP+8]     ; 0=SENO, 1=COSENO, 2=CUADRADA\n");
        sb.append("    CMP ECX, 1\n");
        sb.append("    JNE _OA_NO_COS\n");
        sb.append("    ADD EAX, 8\n");
        sb.append("_OA_NO_COS:\n");
        sb.append("    AND EAX, 31\n");
        sb.append("    MOV ESI, EAX         ; ESI = fase 0..31\n\n");

        // Despacha onda cuadrada o calcula fila objetivo para SENO/COSENO
        sb.append("    CMP ECX, 2\n");
        sb.append("    JE _OA_CUAD\n");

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

        // Lógica de onda cuadrada y emisión de caracteres ('*', '|', '-', ' ')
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
        emitirColor(sb, "dword [EBP+20]");
        emitirPutc(sb, 42, "'*'");
        sb.append("    JMP _OA_NEXT_C\n\n");

        sb.append("_OA_PUT_BAR:\n");
        emitirColor(sb, "dword [EBP+20]");
        emitirPutc(sb, 124, "'|'");
        sb.append("    JMP _OA_NEXT_C\n\n");

        sb.append("_OA_PUT_BG:\n");
        sb.append("    CMP EBX, 4\n");
        sb.append("    JE _OA_PUT_DASH\n");
        emitirPutc(sb, 32, "' '");
        sb.append("    JMP _OA_NEXT_C\n");
        sb.append("_OA_PUT_DASH:\n");
        emitirColor(sb, "COL_GRIS");
        emitirPutc(sb, 45, "'-'");
        sb.append("\n");

        // Avance de columna/fila, eje X inferior y retorno
        sb.append("_OA_NEXT_C:\n");
        sb.append("    INC EDI\n");
        sb.append("    JMP _OA_COL\n\n");

        sb.append("_OA_NL:\n");
        emitirPutc(sb, 10, null);
        sb.append("    INC EBX\n");
        sb.append("    JMP _OA_FILA\n\n");

        sb.append("_OA_FIN:\n");
        emitirColor(sb, "COL_GRIS");
        emitirPrint(sb, "grf_eje_x");
        sb.append("    POP EDI\n");
        sb.append("    POP ESI\n");
        sb.append("    POP EBX\n");
        sb.append("    POP EBP\n");
        sb.append("    RET\n");
    }

    /**
     * Subrutina x86 para dibujar una barra horizontal ASCII de 40 columnas.
     * Parámetros: {@code [EBP+8]=valor}, {@code [EBP+12]=ptrEtiqueta},
     * {@code [EBP+16]=color}, {@code [EBP+20]=escalaMax (>0)}.
     */
    private static void emitirSubrutinaBarraAscii(StringBuilder sb) {
        sb.append("\nrt_dibujar_barra_ascii:\n");
        sb.append("    PUSH EBP\n");
        sb.append("    MOV EBP, ESP\n");
        sb.append("    PUSH EBX\n");
        sb.append("    PUSH EDI\n\n");

        // Calcula bloques llenos = clamp(|valor| * 40 / escalaMax, 0, 40)
        sb.append("    MOV EBX, [EBP+20]\n");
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

        // Imprime etiqueta, 40 caracteres ('#' / '.') y valor numérico final
        emitirColor(sb, "COL_DEF");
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
        emitirColor(sb, "dword [EBP+16]");
        emitirPutc(sb, 35, "'#'");
        sb.append("    JMP _BA_NEXT\n");
        sb.append("_BA_EMPTY:\n");
        emitirColor(sb, "COL_GRIS");
        emitirPutc(sb, 46, "'.'");
        sb.append("_BA_NEXT:\n");
        sb.append("    INC EDI\n");
        sb.append("    JMP _BA_LOOP\n\n");

        sb.append("_BA_END:\n");
        emitirColor(sb, "COL_BLAN");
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

    /** Traduce un {@link Cuadruplo} individual a instrucciones ensamblador x86 de 32 bits. */
    private void emitirInstruccion(StringBuilder sb, Cuadruplo q) {
        String op = q.op;
        if ("LABEL".equals(op)) {
            sb.append(q.resultado).append(":\n");
            return;
        }
        sb.append("    ; ").append(q).append("\n");

        // Traduce asignaciones y operadores aritméticos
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
            case "+", "SUMA", "-" -> {
                String instr = "-".equals(op) ? "SUB" : "ADD";
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
                sb.append("    ").append(instr).append(" EAX, EBX\n");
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
            // Traduce comparaciones relacionales y operadores lógicos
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
            case "AND", "OR" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    ").append(op).append(" EAX, ").append(operando(q.arg2)).append("\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            case "NOT" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    XOR EAX, 1\n");
                sb.append("    MOV [").append(asmSym(q.resultado)).append("], EAX\n");
            }
            // Traduce saltos de control y llamadas a rutinas de señal
            case "GOTO" -> sb.append("    JMP ").append(q.resultado).append("\n");
            case "JT", "JF" -> {
                sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
                sb.append("    CMP EAX, 0\n");
                sb.append("    ").append("JT".equals(op) ? "JNE " : "JE ").append(q.resultado).append("\n");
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

    /** Emite la multiplicación entera o escalada de un {@link Cuadruplo} {@code *}. */
    private void emitirMultiplicacion(StringBuilder sb, Cuadruplo q) {
        String dst = asmSym(q.resultado);
        String factorDecimal = null;
        String otroOperando = null;
        if (esDecimal(q.arg2)) {
            factorDecimal = q.arg2;
            otroOperando = q.arg1;
        } else if (esDecimal(q.arg1)) {
            factorDecimal = q.arg1;
            otroOperando = q.arg2;
        }

        // Emite multiplicación escalada en enteros si algún operando es decimal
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

        // Multiplicación entera directa
        sb.append("    MOV EAX, ").append(operando(q.arg1)).append("\n");
        sb.append("    MOV EBX, ").append(operando(q.arg2)).append("\n");
        sb.append("    IMUL EAX, EBX\n");
        sb.append("    MOV [").append(dst).append("], EAX\n");
    }

    /** Emite la división entera o escalada de un {@link Cuadruplo} {@code /} protegida contra divisor cero. */
    private void emitirDivision(StringBuilder sb, Cuadruplo q) {
        String dst = asmSym(q.resultado);
        String lblOk = "_DIV_OK_" + (++contadorDiv);
        String lblFin = "_DIV_FIN_" + contadorDiv;

        // Prepara dividendo y divisor (escalando si el divisor es decimal)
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

        // Ejecuta IDIV protegiendo en tiempo de ejecución contra divisor cero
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

    /** Emite las subrutinas de soporte en ensamblador para las operaciones de señal utilizadas. */
    private void emitirRutinasSenal(StringBuilder sb, Set<String> rutinas) {
        if (rutinas.isEmpty()) return;
        sb.append("\n; ============================================================================\n");
        sb.append(";  SUBRUTINAS DE OPERACIONES DE SENAL (convencion cdecl, marco EBP)\n");
        sb.append("; ============================================================================\n");

        // Genera la implementación cdecl para cada operación de señal activa
        for (String op : rutinas) {
            String nombreRt = "rt_" + op.toLowerCase(Locale.ROOT);
            switch (op) {
                case "PROMEDIO", "MAXIMO", "CUADRADA" -> {
                    sb.append("\n").append(nombreRt).append(":\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    MOV EAX, [EBP+8]\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
                case "SENO", "COSENO" -> {
                    sb.append("\n").append(nombreRt).append(":\n");
                    sb.append("    PUSH EBP\n");
                    sb.append("    MOV EBP, ESP\n");
                    sb.append("    PUSH EBX\n");
                    sb.append("    MOV EAX, [EBP+8]     ; amplitud\n");
                    sb.append("    IMUL EAX, 7          ; aprox entera ~ 0.7\n");
                    sb.append("    CDQ\n");
                    sb.append("    MOV EBX, 10\n");
                    sb.append("    IDIV EBX\n");
                    sb.append("    POP EBX\n");
                    sb.append("    POP EBP\n");
                    sb.append("    RET\n");
                }
            }
        }
    }

    /** Emite una llamada a {@code rt_color} para cambiar el color activo de la consola. */
    private static void emitirColor(StringBuilder sb, String colorArg) {
        sb.append("    PUSH ").append(colorArg).append("\n");
        sb.append("    CALL rt_color\n");
        sb.append("    ADD ESP, 4\n");
    }

    /** Emite una llamada a {@code fprintf} para imprimir una cadena en la consola dedicada. */
    private static void emitirPrint(StringBuilder sb, String strArg) {
        sb.append("    PUSH ").append(strArg).append("\n");
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    CALL fprintf\n");
        sb.append("    ADD ESP, 8\n");
    }

    /** Emite una llamada a {@code fputc} para escribir un carácter ASCII en la consola. */
    private static void emitirPutc(StringBuilder sb, int ascii, String comentario) {
        sb.append("    PUSH dword [con_out_fp]\n");
        sb.append("    PUSH ").append(ascii);
        if (comentario != null) sb.append("              ; ").append(comentario);
        sb.append("\n");
        sb.append("    CALL fputc\n");
        sb.append("    ADD ESP, 8\n");
    }

    /** Convierte un operando de cuádruplo en literal entero, constante de estado o referencia de memoria NASM. */
    private String operando(String arg) {
        if (arg == null) return "0";
        if (ESTADOS_LITERAL.contains(arg)) return arg;
        if (esNumero(arg)) return formatoEntero(arg);
        return "[" + asmSym(arg) + "]";
    }

    /** Convierte un operando de cuádruplo al formato adecuado para apilar con {@code PUSH}. */
    private String operandoPila(String arg) {
        if (arg == null) return "0";
        if (esNumero(arg)) return formatoEntero(arg);
        return "dword [" + asmSym(arg) + "]";
    }

    /** Devuelve un identificador seguro para NASM, sanitizando y evitando colisiones con reservadas o prefijos internos. */
    private String asmSym(String nombre) {
        if (nombre == null || nombre.isEmpty()) return "v_anon";
        if ("estado".equals(nombre) || "muestreo".equals(nombre)) return nombre;
        String existente = mapaSimbolos.get(nombre);
        if (existente != null) return existente;

        // Sanitiza caracteres no ASCII/alfanuméricos del identificador original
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

        // Verifica colisiones con reservadas/prefijos internos y asigna un nombre único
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

    /** Indica si la cadena corresponde a un identificador de variable y no a un literal ni estado. */
    private static boolean esIdentificadorVariable(String s) {
        return s != null && !s.isEmpty() && !esNumero(s) && !ESTADOS_LITERAL.contains(s);
    }

    /** Redondea una cadena numérica a su representación entera para inmediatos x86. */
    private static String formatoEntero(String num) {
        try {
            return String.valueOf(Math.round(Double.parseDouble(num)));
        } catch (NumberFormatException e) {
            return "0";
        }
    }

    /** Comprueba si una cadena puede interpretarse como número {@code double}. */
    private static boolean esNumero(String s) {
        if (s == null || s.isEmpty()) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Indica si una cadena numérica contiene punto decimal. */
    private static boolean esDecimal(String s) {
        return esNumero(s) && s.contains(".");
    }

    /** Indica si el operador corresponde a control de flujo ({@code LABEL}, {@code GOTO}, {@code JT}, {@code JF}). */
    private static boolean esControl(String op) {
        return "LABEL".equals(op) || "GOTO".equals(op) || "JT".equals(op) || "JF".equals(op);
    }

    /** Indica si el operador requiere una subrutina de procesamiento o generación de señal. */
    private static boolean esRutinaSenal(String op) {
        return "PROMEDIO".equals(op) || "MAXIMO".equals(op)
            || "SENO".equals(op) || "COSENO".equals(op) || "CUADRADA".equals(op);
    }

    /** Elimina comillas simples y dobles para insertar texto seguro en directivas {@code db} de NASM. */
    private static String escaparComillas(String s) {
        return s.replace("\"", "").replace("'", "");
    }
}
