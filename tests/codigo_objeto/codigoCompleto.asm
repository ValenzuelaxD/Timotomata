; ============================================================================
;  CODIGO OBJETO (NASM x86 32-bit para SASM) - Compilador Timotomata
;  Fuente     : codigoCompleto.txt
;  Cuadruplos : 191 (optimizados)
;  Ejecucion  : Abrir en SASM (Modo x86, NASM) -> Build & Run
;  Interfaz   : Consola interactiva dedicada con tablas y graficas ASCII
; ============================================================================

%include "io.inc"

extern FreeConsole@0
extern AllocConsole@0
extern SetConsoleTitleA@4
extern GetStdHandle@4
extern SetConsoleTextAttribute@8
extern fopen
extern fprintf
extern fscanf
extern fflush
extern fgetc
extern fputc
extern fclose

section .data
    ; Constantes de estado del sistema
    NORMAL    equ 0
    PICO      equ 1
    CAIDA     equ 2
    INESTABLE equ 3

    ; Colores de consola Win32
    COL_DEF   equ 7     ; Gris claro
    COL_GRIS  equ 8     ; Gris oscuro (bordes/ejes)
    COL_AZUL  equ 9     ; Azul brillante (sensores)
    COL_VERDE equ 10    ; Verde brillante (NORMAL/actuadores)
    COL_CYAN  equ 11    ; Cyan brillante (titulos/CAIDA)
    COL_ROJO  equ 12    ; Rojo brillante (PICO)
    COL_MAG   equ 13    ; Magenta brillante (senales)
    COL_AMAR  equ 14    ; Amarillo brillante (INESTABLE)
    COL_BLAN  equ 15    ; Blanco brillante (valores)

    ; Registro de estado y reloj de muestreo
    estado    dd NORMAL
    muestreo  dd 1    ; 0.001 s (en ms)

    ; Sensores (canales de entrada)
    voltaje              dd 0    ; SENSOR ELECTRICO
    corriente            dd 0    ; SENSOR ELECTRICO
    temperatura          dd 0    ; SENSOR TERMICO
    temperatura_ambiente dd 0    ; SENSOR TERMICO

    ; Actuadores (salidas del controlador)
    ventilador_principal dd 0    ; ACTUADOR
    alarma_general       dd 0    ; ACTUADOR

    ; Senales derivadas
    carga_total          dd 0    ; SENAL ELECTRICO
    desvio_voltaje       dd 0    ; SENAL ELECTRICO
    voltaje_doble        dd 0    ; SENAL ELECTRICO
    voltaje_relativo     dd 0    ; SENAL ELECTRICO
    media_carga          dd 0    ; SENAL ELECTRICO
    corriente_minima_abs dd 0    ; SENAL ELECTRICO
    desvio_absoluto      dd 0    ; SENAL ELECTRICO
    desvio_termico       dd 0    ; SENAL TERMICO
    corriente_relativa   dd 0    ; SENAL ELECTRICO
    voltaje_prom         dd 0    ; SENAL ELECTRICO
    corriente_maximo     dd 0    ; SENAL ELECTRICO
    temp_prom            dd 0    ; SENAL TERMICO
    ambiente_maximo      dd 0    ; SENAL TERMICO
    suma_electricos      dd 0    ; SENAL ELECTRICO
    suma_termicos        dd 0    ; SENAL TERMICO
    onda_seno            dd 0    ; SENAL ELECTRICO
    onda_coseno          dd 0    ; SENAL ELECTRICO
    onda_cuadrada        dd 0    ; SENAL ELECTRICO
    deriva_termica       dd 0    ; SENAL TERMICO
    exceso_bloque        dd 0    ; SENAL ELECTRICO

    ; Buffers circulares y fases de operaciones de senal
    voltaje_prom_buf     times 10 dd 0    ; buffer de voltaje_prom
    corriente_maximo_buf times 20 dd 0    ; buffer de corriente_maximo
    temp_prom_buf        times 40 dd 0    ; buffer de temp_prom
    ambiente_maximo_buf  times 60 dd 0    ; buffer de ambiente_maximo
    onda_seno_fase       dd 0             ; acumulador de fase de onda_seno
    onda_coseno_fase     dd 0             ; acumulador de fase de onda_coseno
    onda_cuadrada_fase   dd 0             ; acumulador de fase de onda_cuadrada
    deriva_termica_fase  dd 0             ; acumulador de fase de deriva_termica

    ; Temporales de trabajo
    t0                   dd 0
    t1                   dd 0
    t2                   dd 0
    t3                   dd 0
    t4                   dd 0
    t5                   dd 0
    t6                   dd 0
    t7                   dd 0
    t8                   dd 0
    t9                   dd 0
    t10                  dd 0
    t11                  dd 0
    t12                  dd 0
    t13                  dd 0
    t14                  dd 0
    t15                  dd 0
    t16                  dd 0
    t17                  dd 0
    t18                  dd 0
    t19                  dd 0
    t20                  dd 0
    t21                  dd 0
    t22                  dd 0
    t23                  dd 0
    t24                  dd 0
    t25                  dd 0
    t26                  dd 0
    t27                  dd 0
    t28                  dd 0
    t29                  dd 0
    t30                  dd 0
    t31                  dd 0
    t32                  dd 0
    t33                  dd 0
    t34                  dd 0
    t35                  dd 0
    t36                  dd 0
    t37                  dd 0
    t38                  dd 0
    t39                  dd 0
    t40                  dd 0

    ; Manejadores y cadenas de consola interactiva
    con_in_fp      dd 0
    con_out_fp     dd 0
    con_hout       dd 0
    con_col_act    dd -1
    con_titulo     db "Timotomata - codigoCompleto.txt", 0
    con_in_dev     db "CONIN$", 0
    con_out_dev    db "CONOUT$", 0
    con_modo_r     db "r", 0
    con_modo_w     db "w", 0
    con_fmt_d      db "%d", 0
    con_banner     db "========================================================================", 10
                   db "  TIMOTOMATA  |  codigoCompleto.txt", 10
                   db "========================================================================", 10, 0
    con_sec_in     db 10, "[ ENTRADA DE SENSORES ]", 10, 0
    con_sec_res    db 10, "[ RESULTADO DEL SISTEMA ]", 10, 0
    con_lbl_est    db "  Estado final : ", 0
    con_est_norm   db "NORMAL", 10, 0
    con_est_pico   db "PICO", 10, 0
    con_est_caida  db "CAIDA", 10, 0
    con_est_ines   db "INESTABLE", 10, 0
    con_tbl_sep    db "+--------------------------+-------------+--------------+ ", 10, 0
    con_tbl_hdr    db "| Variable                 | Tipo        |        Valor |", 10, 0
    con_tbl_row    db "| %-24s | %-11s | %12d |", 10, 0
    con_tipo_act   db "ACTUADOR", 0
    con_tipo_sen   db "SENAL", 0
    con_pausa      db 10, "Presione ENTER para salir...", 0
    con_p_voltaje db "  voltaje              [ELECTRICO] : ", 0
    con_p_corriente db "  corriente            [ELECTRICO] : ", 0
    con_p_temperatura db "  temperatura          [TERMICO] : ", 0
    con_p_temperatura_ambiente db "  temperatura_ambiente [TERMICO] : ", 0
    con_n_act_ventilador_principal db "ventilador_principal", 0
    con_n_act_alarma_general db "alarma_general", 0
    con_n_sen_carga_total db "carga_total", 0
    con_n_sen_desvio_voltaje db "desvio_voltaje", 0
    con_n_sen_voltaje_doble db "voltaje_doble", 0
    con_n_sen_voltaje_relativo db "voltaje_relativo", 0
    con_n_sen_media_carga db "media_carga", 0
    con_n_sen_corriente_minima_abs db "corriente_minima_abs", 0
    con_n_sen_desvio_absoluto db "desvio_absoluto", 0
    con_n_sen_desvio_termico db "desvio_termico", 0
    con_n_sen_corriente_relativa db "corriente_relativa", 0
    con_n_sen_voltaje_prom db "voltaje_prom", 0
    con_n_sen_corriente_maximo db "corriente_maximo", 0
    con_n_sen_temp_prom db "temp_prom", 0
    con_n_sen_ambiente_maximo db "ambiente_maximo", 0
    con_n_sen_suma_electricos db "suma_electricos", 0
    con_n_sen_suma_termicos db "suma_termicos", 0
    con_n_sen_onda_seno db "onda_seno", 0
    con_n_sen_onda_coseno db "onda_coseno", 0
    con_n_sen_onda_cuadrada db "onda_cuadrada", 0
    con_n_sen_deriva_termica db "deriva_termica", 0
    con_n_sen_exceso_bloque db "exceso_bloque", 0

    ; Datos para graficas 2D de ondas en consola (9 filas x 64 columnas)
    con_sec_grf    db 10, "[ GRAFICAS DE ONDAS ]", 10, 0
    tabla_seno     dd 0, 20, 38, 56, 71, 83, 92, 98, 100, 98, 92, 83, 71, 56, 38, 20
                   dd 0, -20, -38, -56, -71, -83, -92, -98, -100, -98, -92, -83, -71, -56, -38, -20
    grf_titulo_fmt db 10, "  %s", 10, 0
    grf_y_pos      db "  +%3d |", 0
    grf_y_cero     db "    0  |", 0
    grf_y_neg      db "  -%3d |", 0
    grf_y_vacio    db "       |", 0
    grf_eje_x      db "       +----------------------------------------------------------------", 10, 0
    grf_lbl_0      db "onda_seno (SENO, A=10, f=50 Hz)", 0
    grf_lbl_1      db "onda_coseno (COSENO, A=5, f=40 Hz)", 0
    grf_lbl_2      db "onda_cuadrada (CUADRADA, A=8, f=25 Hz)", 0
    grf_lbl_3      db "deriva_termica (SENO, A=5, f=0.05 Hz)", 0

section .text
    global CMAIN

CMAIN:
    ; 1. Abrir consola interactiva dedicada
    CALL rt_con_abrir

    ; 2. Lectura interactiva de sensores
    CALL rt_leer_sensores

    ; 3. Ejecucion de calculos y reglas
    ;   0: (=, 0.001, -, muestreo)
    MOV EAX, 1    ; 0.001 s
    MOV [muestreo], EAX
    ;   1: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
    ;   2: (+, voltaje, corriente, carga_total)
    MOV EAX, [voltaje]
    MOV EBX, [corriente]
    ADD EAX, EBX
    MOV [carga_total], EAX
    ;   3: (-, voltaje, 230, desvio_voltaje)
    MOV EAX, [voltaje]
    MOV EBX, 230
    SUB EAX, EBX
    MOV [desvio_voltaje], EAX
    ;   4: (+, voltaje, voltaje, voltaje_doble)
    MOV EAX, [voltaje]
    MOV EBX, [voltaje]
    ADD EAX, EBX
    MOV [voltaje_doble], EAX
    ;   5: (/, voltaje, 190, voltaje_relativo)
    MOV EAX, [voltaje]
    CDQ
    MOV EBX, 190
    IDIV EBX
    MOV [voltaje_relativo], EAX
    ;   6: (+, corriente, 190, t0)
    MOV EAX, [corriente]
    MOV EBX, 190
    ADD EAX, EBX
    MOV [t0], EAX
    ;   7: (*, t0, 0.5, media_carga)
    MOV EAX, [t0]
    CDQ
    MOV EBX, 2
    IDIV EBX
    MOV [media_carga], EAX
    ;   8: (-, corriente, 3, t1)
    MOV EAX, [corriente]
    MOV EBX, 3
    SUB EAX, EBX
    MOV [t1], EAX
    ;   9: (ABS, t1, -, corriente_minima_abs)
    MOV EAX, [t1]
    CMP EAX, 0
    JGE _ABS_OK_1
    NEG EAX
_ABS_OK_1:
    MOV [corriente_minima_abs], EAX
    ;  10: (ABS, desvio_voltaje, -, desvio_absoluto)
    MOV EAX, [desvio_voltaje]
    CMP EAX, 0
    JGE _ABS_OK_2
    NEG EAX
_ABS_OK_2:
    MOV [desvio_absoluto], EAX
    ;  11: (-, temperatura, -15, t2)
    MOV EAX, [temperatura]
    MOV EBX, -15
    SUB EAX, EBX
    MOV [t2], EAX
    ;  12: (ABS, t2, -, desvio_termico)
    MOV EAX, [t2]
    CMP EAX, 0
    JGE _ABS_OK_3
    NEG EAX
_ABS_OK_3:
    MOV [desvio_termico], EAX
    ;  13: (/, corriente, 230, corriente_relativa)
    MOV EAX, [corriente]
    CDQ
    MOV EBX, 230
    IDIV EBX
    MOV [corriente_relativa], EAX
    ;  14: (PROMEDIO, voltaje, 10, voltaje_prom)
    PUSH 10
    PUSH dword [voltaje]
    CALL rt_promedio
    ADD ESP, 8
    MOV [voltaje_prom], EAX
    ;  15: (MAXIMO, corriente, 20, corriente_maximo)
    PUSH 20
    PUSH dword [corriente]
    CALL rt_maximo
    ADD ESP, 8
    MOV [corriente_maximo], EAX
    ;  16: (PROMEDIO, temperatura, 40, temp_prom)
    PUSH 40
    PUSH dword [temperatura]
    CALL rt_promedio
    ADD ESP, 8
    MOV [temp_prom], EAX
    ;  17: (MAXIMO, temperatura_ambiente, 60, ambiente_maximo)
    PUSH 60
    PUSH dword [temperatura_ambiente]
    CALL rt_maximo
    ADD ESP, 8
    MOV [ambiente_maximo], EAX
    ;  18: (SUMA, voltaje, corriente, suma_electricos)
    MOV EAX, [voltaje]
    MOV EBX, [corriente]
    ADD EAX, EBX
    MOV [suma_electricos], EAX
    ;  19: (SUMA, temperatura, temperatura_ambiente, suma_termicos)
    MOV EAX, [temperatura]
    MOV EBX, [temperatura_ambiente]
    ADD EAX, EBX
    MOV [suma_termicos], EAX
    ;  20: (SENO, 10, 50, onda_seno)
    PUSH 50
    PUSH 10
    CALL rt_seno
    ADD ESP, 8
    MOV [onda_seno], EAX
    ;  21: (COSENO, 5, 40, onda_coseno)
    PUSH 40
    PUSH 5
    CALL rt_coseno
    ADD ESP, 8
    MOV [onda_coseno], EAX
    ;  22: (CUADRADA, 8, 25, onda_cuadrada)
    PUSH 25
    PUSH 8
    CALL rt_cuadrada
    ADD ESP, 8
    MOV [onda_cuadrada], EAX
    ;  23: (SENO, 5, 0.05, deriva_termica)
    PUSH 0
    PUSH 5
    CALL rt_seno
    ADD ESP, 8
    MOV [deriva_termica], EAX
    ;  24: (>, voltaje, 230, t3)
    MOV EAX, [voltaje]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t3], EAX
    ;  25: (JF, t3, -, L1)
    MOV EAX, [t3]
    CMP EAX, 0
    JE L1
    ;  26: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  27: (GOTO, -, -, FIN)
    JMP FIN
L1:
    ;  29: (<, voltaje, 190, t4)
    MOV EAX, [voltaje]
    MOV EBX, 190
    CMP EAX, EBX
    SETL AL
    MOVZX EAX, AL
    MOV [t4], EAX
    ;  30: (JF, t4, -, L2)
    MOV EAX, [t4]
    CMP EAX, 0
    JE L2
    ;  31: (=, CAIDA, -, estado)
    MOV EAX, CAIDA
    MOV [estado], EAX
    ;  32: (GOTO, -, -, FIN)
    JMP FIN
L2:
    ;  34: (>, voltaje, 190, t5)
    MOV EAX, [voltaje]
    MOV EBX, 190
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t5], EAX
    ;  35: (>, corriente, 15, t6)
    MOV EAX, [corriente]
    MOV EBX, 15
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t6], EAX
    ;  36: (AND, t5, t6, t7)
    MOV EAX, [t5]
    AND EAX, [t6]
    MOV [t7], EAX
    ;  37: (JF, t7, -, L3)
    MOV EAX, [t7]
    CMP EAX, 0
    JE L3
    ;  38: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  39: (GOTO, -, -, FIN)
    JMP FIN
L3:
    ;  41: (<, voltaje, 190, t8)
    MOV EAX, [voltaje]
    MOV EBX, 190
    CMP EAX, EBX
    SETL AL
    MOVZX EAX, AL
    MOV [t8], EAX
    ;  42: (>, voltaje, 230, t9)
    MOV EAX, [voltaje]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t9], EAX
    ;  43: (OR, t8, t9, t10)
    MOV EAX, [t8]
    OR EAX, [t9]
    MOV [t10], EAX
    ;  44: (JF, t10, -, L4)
    MOV EAX, [t10]
    CMP EAX, 0
    JE L4
    ;  45: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  46: (GOTO, -, -, FIN)
    JMP FIN
L4:
    ;  48: (>, temperatura, 80, t11)
    MOV EAX, [temperatura]
    MOV EBX, 80
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t11], EAX
    ;  49: (JF, t11, -, L5)
    MOV EAX, [t11]
    CMP EAX, 0
    JE L5
    ;  50: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  51: (GOTO, -, -, FIN)
    JMP FIN
L5:
    ;  53: (<, temperatura, 10, t12)
    MOV EAX, [temperatura]
    MOV EBX, 10
    CMP EAX, EBX
    SETL AL
    MOVZX EAX, AL
    MOV [t12], EAX
    ;  54: (JF, t12, -, L6)
    MOV EAX, [t12]
    CMP EAX, 0
    JE L6
    ;  55: (=, CAIDA, -, estado)
    MOV EAX, CAIDA
    MOV [estado], EAX
    ;  56: (GOTO, -, -, FIN)
    JMP FIN
L6:
    ;  58: (==, desvio_voltaje, desvio_absoluto, t13)
    MOV EAX, [desvio_voltaje]
    MOV EBX, [desvio_absoluto]
    CMP EAX, EBX
    SETE AL
    MOVZX EAX, AL
    MOV [t13], EAX
    ;  59: (JF, t13, -, L7)
    MOV EAX, [t13]
    CMP EAX, 0
    JE L7
    ;  60: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  61: (GOTO, -, -, FIN)
    JMP FIN
L7:
    ;  63: (!=, temp_prom, ambiente_maximo, t14)
    MOV EAX, [temp_prom]
    MOV EBX, [ambiente_maximo]
    CMP EAX, EBX
    SETNE AL
    MOVZX EAX, AL
    MOV [t14], EAX
    ;  64: (JF, t14, -, L8)
    MOV EAX, [t14]
    CMP EAX, 0
    JE L8
    ;  65: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  66: (GOTO, -, -, FIN)
    JMP FIN
L8:
    ;  68: (<=, temp_prom, 35, t15)
    MOV EAX, [temp_prom]
    MOV EBX, 35
    CMP EAX, EBX
    SETLE AL
    MOVZX EAX, AL
    MOV [t15], EAX
    ;  69: (JF, t15, -, L9)
    MOV EAX, [t15]
    CMP EAX, 0
    JE L9
    ;  70: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  71: (GOTO, -, -, FIN)
    JMP FIN
L9:
    ;  73: (>, corriente, 15, t16)
    MOV EAX, [corriente]
    MOV EBX, 15
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t16], EAX
    ;  74: (JF, t16, -, L10)
    MOV EAX, [t16]
    CMP EAX, 0
    JE L10
    ;  75: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  76: (GOTO, -, -, FIN)
    JMP FIN
L10:
    ;  78: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
    ;  79: (==, estado, CAIDA, t17)
    MOV EAX, [estado]
    MOV EBX, CAIDA
    CMP EAX, EBX
    SETE AL
    MOVZX EAX, AL
    MOV [t17], EAX
    ;  80: (>, voltaje, 230, t18)
    MOV EAX, [voltaje]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t18], EAX
    ;  81: (AND, t17, t18, t19)
    MOV EAX, [t17]
    AND EAX, [t18]
    MOV [t19], EAX
    ;  82: (JF, t19, -, L11)
    MOV EAX, [t19]
    CMP EAX, 0
    JE L11
    ;  83: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  84: (GOTO, -, -, FIN)
    JMP FIN
L11:
    ;  86: (>, voltaje_prom, 230, t20)
    MOV EAX, [voltaje_prom]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t20], EAX
    ;  87: (JF, t20, -, L12)
    MOV EAX, [t20]
    CMP EAX, 0
    JE L12
    ;  88: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  89: (GOTO, -, -, FIN)
    JMP FIN
L12:
    ;  91: (>, corriente_maximo, 15, t21)
    MOV EAX, [corriente_maximo]
    MOV EBX, 15
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t21], EAX
    ;  92: (JF, t21, -, L13)
    MOV EAX, [t21]
    CMP EAX, 0
    JE L13
    ;  93: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  94: (GOTO, -, -, FIN)
    JMP FIN
L13:
    ;  96: (>, ambiente_maximo, 35, t22)
    MOV EAX, [ambiente_maximo]
    MOV EBX, 35
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t22], EAX
    ;  97: (JF, t22, -, L14)
    MOV EAX, [t22]
    CMP EAX, 0
    JE L14
    ;  98: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  99: (GOTO, -, -, FIN)
    JMP FIN
L14:
    ; 101: (>, onda_seno, 230, t23)
    MOV EAX, [onda_seno]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t23], EAX
    ; 102: (JF, t23, -, L15)
    MOV EAX, [t23]
    CMP EAX, 0
    JE L15
    ; 103: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 104: (GOTO, -, -, FIN)
    JMP FIN
L15:
    ; 106: (>, onda_coseno, 15, t24)
    MOV EAX, [onda_coseno]
    MOV EBX, 15
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t24], EAX
    ; 107: (JF, t24, -, L16)
    MOV EAX, [t24]
    CMP EAX, 0
    JE L16
    ; 108: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 109: (GOTO, -, -, FIN)
    JMP FIN
L16:
    ; 111: (>, onda_cuadrada, 230, t25)
    MOV EAX, [onda_cuadrada]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t25], EAX
    ; 112: (JF, t25, -, L17)
    MOV EAX, [t25]
    CMP EAX, 0
    JE L17
    ; 113: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 114: (GOTO, -, -, FIN)
    JMP FIN
L17:
    ; 116: (>, deriva_termica, 80, t26)
    MOV EAX, [deriva_termica]
    MOV EBX, 80
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t26], EAX
    ; 117: (JF, t26, -, L18)
    MOV EAX, [t26]
    CMP EAX, 0
    JE L18
    ; 118: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 119: (GOTO, -, -, FIN)
    JMP FIN
L18:
    ; 121: (>, carga_total, 230, t27)
    MOV EAX, [carga_total]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t27], EAX
    ; 122: (JF, t27, -, L19)
    MOV EAX, [t27]
    CMP EAX, 0
    JE L19
    ; 123: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 124: (GOTO, -, -, FIN)
    JMP FIN
L19:
    ; 126: (>, suma_electricos, 230, t28)
    MOV EAX, [suma_electricos]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t28], EAX
    ; 127: (JF, t28, -, L20)
    MOV EAX, [t28]
    CMP EAX, 0
    JE L20
    ; 128: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 129: (GOTO, -, -, FIN)
    JMP FIN
L20:
    ; 131: (>, suma_termicos, 80, t29)
    MOV EAX, [suma_termicos]
    MOV EBX, 80
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t29], EAX
    ; 132: (JF, t29, -, L21)
    MOV EAX, [t29]
    CMP EAX, 0
    JE L21
    ; 133: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 134: (GOTO, -, -, FIN)
    JMP FIN
L21:
    ; 136: (>, voltaje_doble, 230, t30)
    MOV EAX, [voltaje_doble]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t30], EAX
    ; 137: (JF, t30, -, L22)
    MOV EAX, [t30]
    CMP EAX, 0
    JE L22
    ; 138: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ; 139: (GOTO, -, -, FIN)
    JMP FIN
L22:
    ; 141: (>, voltaje_relativo, 2, t31)
    MOV EAX, [voltaje_relativo]
    MOV EBX, 2
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t31], EAX
    ; 142: (JF, t31, -, L23)
    MOV EAX, [t31]
    CMP EAX, 0
    JE L23
    ; 143: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 144: (GOTO, -, -, FIN)
    JMP FIN
L23:
    ; 146: (>, media_carga, 230, t32)
    MOV EAX, [media_carga]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t32], EAX
    ; 147: (JF, t32, -, L24)
    MOV EAX, [t32]
    CMP EAX, 0
    JE L24
    ; 148: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 149: (GOTO, -, -, FIN)
    JMP FIN
L24:
    ; 151: (>, desvio_termico, 80, t33)
    MOV EAX, [desvio_termico]
    MOV EBX, 80
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t33], EAX
    ; 152: (JF, t33, -, L25)
    MOV EAX, [t33]
    CMP EAX, 0
    JE L25
    ; 153: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 154: (GOTO, -, -, FIN)
    JMP FIN
L25:
    ; 156: (<, desvio_termico, 0, t34)
    MOV EAX, [desvio_termico]
    MOV EBX, 0
    CMP EAX, EBX
    SETL AL
    MOVZX EAX, AL
    MOV [t34], EAX
    ; 157: (JF, t34, -, L26)
    MOV EAX, [t34]
    CMP EAX, 0
    JE L26
    ; 158: (=, CAIDA, -, estado)
    MOV EAX, CAIDA
    MOV [estado], EAX
    ; 159: (GOTO, -, -, FIN)
    JMP FIN
L26:
    ; 161: (>, corriente_relativa, 1, t35)
    MOV EAX, [corriente_relativa]
    MOV EBX, 1
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t35], EAX
    ; 162: (JF, t35, -, L27)
    MOV EAX, [t35]
    CMP EAX, 0
    JE L27
    ; 163: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ; 164: (GOTO, -, -, FIN)
    JMP FIN
L27:
    ; 166: (!=, corriente_minima_abs, 0, t36)
    MOV EAX, [corriente_minima_abs]
    MOV EBX, 0
    CMP EAX, EBX
    SETNE AL
    MOVZX EAX, AL
    MOV [t36], EAX
    ; 167: (JF, t36, -, L28)
    MOV EAX, [t36]
    CMP EAX, 0
    JE L28
    ; 168: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ; 169: (GOTO, -, -, FIN)
    JMP FIN
L28:
    ; 171: (>, voltaje, 230, t37)
    MOV EAX, [voltaje]
    MOV EBX, 230
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t37], EAX
    ; 172: (JF, t37, -, L30)
    MOV EAX, [t37]
    CMP EAX, 0
    JE L30
    ; 173: (-, voltaje, 230, exceso_bloque)
    MOV EAX, [voltaje]
    MOV EBX, 230
    SUB EAX, EBX
    MOV [exceso_bloque], EAX
    ; 174: (>, temperatura, 80, t38)
    MOV EAX, [temperatura]
    MOV EBX, 80
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t38], EAX
    ; 175: (>, exceso_bloque, 5, t39)
    MOV EAX, [exceso_bloque]
    MOV EBX, 5
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t39], EAX
    ; 176: (AND, t38, t39, t40)
    MOV EAX, [t38]
    AND EAX, [t39]
    MOV [t40], EAX
    ; 177: (JF, t40, -, L29)
    MOV EAX, [t40]
    CMP EAX, 0
    JE L29
    ; 178: (=, 1, -, ventilador_principal)
    MOV EAX, 1
    MOV [ventilador_principal], EAX
    ; 179: (=, 1, -, alarma_general)
    MOV EAX, 1
    MOV [alarma_general], EAX
    ; 180: (GOTO, -, -, L31)
    JMP L31
L29:
    ; 182: (=, 1, -, ventilador_principal)
    MOV EAX, 1
    MOV [ventilador_principal], EAX
    ; 183: (=, 0, -, alarma_general)
    MOV EAX, 0
    MOV [alarma_general], EAX
    ; 184: (GOTO, -, -, L31)
    JMP L31
L30:
    ; 186: (=, 0, -, ventilador_principal)
    MOV EAX, 0
    MOV [ventilador_principal], EAX
    ; 187: (=, 0, -, alarma_general)
    MOV EAX, 0
    MOV [alarma_general], EAX
L31:
    ; 189: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
FIN:

    ; 4. Tabla de resultados y graficas ASCII en consola
    CALL rt_mostrar_resultados
    CALL rt_mostrar_graficas

    ; 5. Esperar ENTER y cerrar consola
    CALL rt_con_cerrar

    XOR EAX, EAX
    RET

; ============================================================================
;  SUBRUTINAS DE CONSOLA INTERACTIVA (Win32 AllocConsole + Colores)
; ============================================================================

rt_color:
    PUSH EBP
    MOV EBP, ESP
    MOV EAX, [EBP+8]
    CMP EAX, [con_col_act]
    JE _COL_FIN
    MOV [con_col_act], EAX
    PUSH dword [con_out_fp]
    CALL fflush
    ADD ESP, 4
    PUSH dword [EBP+8]
    PUSH dword [con_hout]
    CALL SetConsoleTextAttribute@8
_COL_FIN:
    POP EBP
    RET

rt_con_abrir:
    PUSH EBP
    MOV EBP, ESP
    CALL FreeConsole@0
    CALL AllocConsole@0
    PUSH con_titulo
    CALL SetConsoleTitleA@4
    PUSH -11
    CALL GetStdHandle@4
    MOV [con_hout], EAX
    PUSH con_modo_w
    PUSH con_out_dev
    CALL fopen
    ADD ESP, 8
    MOV [con_out_fp], EAX
    PUSH con_modo_r
    PUSH con_in_dev
    CALL fopen
    ADD ESP, 8
    MOV [con_in_fp], EAX
    PUSH COL_CYAN
    CALL rt_color
    ADD ESP, 4
    PUSH con_banner
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    POP EBP
    RET

rt_leer_sensores:
    PUSH EBP
    MOV EBP, ESP
    PUSH COL_AZUL
    CALL rt_color
    ADD ESP, 4
    PUSH con_sec_in
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    PUSH con_p_voltaje
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_BLAN
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    CALL fflush
    ADD ESP, 4
    PUSH voltaje
    PUSH con_fmt_d
    PUSH dword [con_in_fp]
    CALL fscanf
    ADD ESP, 12
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    PUSH con_p_corriente
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_BLAN
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    CALL fflush
    ADD ESP, 4
    PUSH corriente
    PUSH con_fmt_d
    PUSH dword [con_in_fp]
    CALL fscanf
    ADD ESP, 12
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    PUSH con_p_temperatura
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_BLAN
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    CALL fflush
    ADD ESP, 4
    PUSH temperatura
    PUSH con_fmt_d
    PUSH dword [con_in_fp]
    CALL fscanf
    ADD ESP, 12
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    PUSH con_p_temperatura_ambiente
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_BLAN
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    CALL fflush
    ADD ESP, 4
    PUSH temperatura_ambiente
    PUSH con_fmt_d
    PUSH dword [con_in_fp]
    CALL fscanf
    ADD ESP, 12
_FLUSH_LN:
    PUSH dword [con_in_fp]
    CALL fgetc
    ADD ESP, 4
    CMP EAX, 10
    JE _FLUSH_OK
    CMP EAX, -1
    JNE _FLUSH_LN
_FLUSH_OK:
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    POP EBP
    RET

rt_mostrar_resultados:
    PUSH EBP
    MOV EBP, ESP
    PUSH COL_CYAN
    CALL rt_color
    ADD ESP, 4
    PUSH con_sec_res
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    PUSH con_lbl_est
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    MOV EAX, [estado]
    CMP EAX, PICO
    JE _EST_PICO
    CMP EAX, CAIDA
    JE _EST_CAIDA
    CMP EAX, INESTABLE
    JE _EST_INES
    PUSH COL_VERDE
    CALL rt_color
    ADD ESP, 4
    PUSH con_est_norm
    JMP _EST_PRN
_EST_PICO:
    PUSH COL_ROJO
    CALL rt_color
    ADD ESP, 4
    PUSH con_est_pico
    JMP _EST_PRN
_EST_CAIDA:
    PUSH COL_CYAN
    CALL rt_color
    ADD ESP, 4
    PUSH con_est_caida
    JMP _EST_PRN
_EST_INES:
    PUSH COL_AMAR
    CALL rt_color
    ADD ESP, 4
    PUSH con_est_ines
_EST_PRN:
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_GRIS
    CALL rt_color
    ADD ESP, 4
    PUSH con_tbl_sep
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_BLAN
    CALL rt_color
    ADD ESP, 4
    PUSH con_tbl_hdr
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_GRIS
    CALL rt_color
    ADD ESP, 4
    PUSH con_tbl_sep
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_VERDE
    CALL rt_color
    ADD ESP, 4
    PUSH dword [ventilador_principal]
    PUSH con_tipo_act
    PUSH con_n_act_ventilador_principal
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [alarma_general]
    PUSH con_tipo_act
    PUSH con_n_act_alarma_general
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH COL_MAG
    CALL rt_color
    ADD ESP, 4
    PUSH dword [carga_total]
    PUSH con_tipo_sen
    PUSH con_n_sen_carga_total
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [desvio_voltaje]
    PUSH con_tipo_sen
    PUSH con_n_sen_desvio_voltaje
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [voltaje_doble]
    PUSH con_tipo_sen
    PUSH con_n_sen_voltaje_doble
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [voltaje_relativo]
    PUSH con_tipo_sen
    PUSH con_n_sen_voltaje_relativo
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [media_carga]
    PUSH con_tipo_sen
    PUSH con_n_sen_media_carga
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [corriente_minima_abs]
    PUSH con_tipo_sen
    PUSH con_n_sen_corriente_minima_abs
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [desvio_absoluto]
    PUSH con_tipo_sen
    PUSH con_n_sen_desvio_absoluto
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [desvio_termico]
    PUSH con_tipo_sen
    PUSH con_n_sen_desvio_termico
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [corriente_relativa]
    PUSH con_tipo_sen
    PUSH con_n_sen_corriente_relativa
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [voltaje_prom]
    PUSH con_tipo_sen
    PUSH con_n_sen_voltaje_prom
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [corriente_maximo]
    PUSH con_tipo_sen
    PUSH con_n_sen_corriente_maximo
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [temp_prom]
    PUSH con_tipo_sen
    PUSH con_n_sen_temp_prom
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [ambiente_maximo]
    PUSH con_tipo_sen
    PUSH con_n_sen_ambiente_maximo
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [suma_electricos]
    PUSH con_tipo_sen
    PUSH con_n_sen_suma_electricos
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [suma_termicos]
    PUSH con_tipo_sen
    PUSH con_n_sen_suma_termicos
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [onda_seno]
    PUSH con_tipo_sen
    PUSH con_n_sen_onda_seno
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [onda_coseno]
    PUSH con_tipo_sen
    PUSH con_n_sen_onda_coseno
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [onda_cuadrada]
    PUSH con_tipo_sen
    PUSH con_n_sen_onda_cuadrada
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [deriva_termica]
    PUSH con_tipo_sen
    PUSH con_n_sen_deriva_termica
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [exceso_bloque]
    PUSH con_tipo_sen
    PUSH con_n_sen_exceso_bloque
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH COL_GRIS
    CALL rt_color
    ADD ESP, 4
    PUSH con_tbl_sep
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    POP EBP
    RET

rt_con_cerrar:
    PUSH EBP
    MOV EBP, ESP
    PUSH COL_AMAR
    CALL rt_color
    ADD ESP, 4
    PUSH con_pausa
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    PUSH dword [con_out_fp]
    CALL fflush
    ADD ESP, 4
    PUSH dword [con_in_fp]
    CALL fgetc
    ADD ESP, 4
    PUSH dword [con_in_fp]
    CALL fclose
    ADD ESP, 4
    PUSH dword [con_out_fp]
    CALL fclose
    ADD ESP, 4
    CALL FreeConsole@0
    POP EBP
    RET

; ============================================================================
;  GRAFICAS ASCII EN CONSOLA (x86 32-BIT)
; ============================================================================

rt_mostrar_graficas:
    PUSH EBP
    MOV EBP, ESP
    PUSH COL_CYAN
    CALL rt_color
    ADD ESP, 4
    PUSH con_sec_grf
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8

    ; Grafica 1: onda_seno
    PUSH 11
    PUSH grf_lbl_0
    PUSH 2
    PUSH 10
    PUSH 0
    CALL rt_dibujar_onda_ascii
    ADD ESP, 20

    ; Grafica 2: onda_coseno
    PUSH 10
    PUSH grf_lbl_1
    PUSH 2
    PUSH 5
    PUSH 1
    CALL rt_dibujar_onda_ascii
    ADD ESP, 20

    ; Grafica 3: onda_cuadrada
    PUSH 12
    PUSH grf_lbl_2
    PUSH 2
    PUSH 8
    PUSH 2
    CALL rt_dibujar_onda_ascii
    ADD ESP, 20

    ; Grafica 4: deriva_termica
    PUSH 13
    PUSH grf_lbl_3
    PUSH 2
    PUSH 5
    PUSH 0
    CALL rt_dibujar_onda_ascii
    ADD ESP, 20

    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    POP EBP
    RET

rt_dibujar_onda_ascii:
    PUSH EBP
    MOV EBP, ESP
    PUSH EBX
    PUSH ESI
    PUSH EDI

    PUSH dword [EBP+24]
    CALL rt_color
    ADD ESP, 4
    PUSH dword [EBP+20]
    PUSH grf_titulo_fmt
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 12

    XOR EBX, EBX
_OA_FILA:
    CMP EBX, 9
    JGE _OA_FIN

    PUSH COL_GRIS
    CALL rt_color
    ADD ESP, 4
    CMP EBX, 0
    JE _OA_Y_POS
    CMP EBX, 4
    JE _OA_Y_CERO
    CMP EBX, 8
    JE _OA_Y_NEG
    PUSH grf_y_vacio
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    JMP _OA_COLS
_OA_Y_POS:
    PUSH dword [EBP+12]
    PUSH grf_y_pos
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 12
    JMP _OA_COLS
_OA_Y_CERO:
    PUSH grf_y_cero
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    JMP _OA_COLS
_OA_Y_NEG:
    PUSH dword [EBP+12]
    PUSH grf_y_neg
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 12

_OA_COLS:
    XOR EDI, EDI
_OA_COL:
    CMP EDI, 64
    JGE _OA_NL

    MOV EAX, EDI
    IMUL EAX, [EBP+16]
    SHR EAX, 1
    MOV ECX, [EBP+8]     ; 0=SENO, 1=COSENO, 2=CUADRADA
    CMP ECX, 1
    JNE _OA_NO_COS
    ADD EAX, 8
_OA_NO_COS:
    AND EAX, 31
    MOV ESI, EAX         ; ESI = fase 0..31

    CMP ECX, 2
    JE _OA_CUAD
    MOV EAX, [tabla_seno + ESI*4]
    IMUL EAX, 4
    CMP EAX, 0
    JL _OA_NEG_R
    ADD EAX, 50
    JMP _OA_DIV_R
_OA_NEG_R:
    SUB EAX, 50
_OA_DIV_R:
    CDQ
    MOV ECX, 100
    IDIV ECX
    MOV EDX, 4
    SUB EDX, EAX         ; EDX = fila objetivo (0..8)
    CMP EBX, EDX
    JE _OA_PUT_STAR
    JMP _OA_PUT_BG

_OA_CUAD:
    CMP ESI, 16
    JL _OA_CUAD_HI
    CMP EBX, 8
    JE _OA_PUT_STAR
    CMP ESI, 31
    JE _OA_PUT_BAR
    JMP _OA_PUT_BG
_OA_CUAD_HI:
    CMP EBX, 0
    JE _OA_PUT_STAR
    CMP ESI, 15
    JE _OA_PUT_BAR
    JMP _OA_PUT_BG

_OA_PUT_STAR:
    PUSH dword [EBP+24]
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    PUSH 42              ; '*'
    CALL fputc
    ADD ESP, 8
    JMP _OA_NEXT_C

_OA_PUT_BAR:
    PUSH dword [EBP+24]
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    PUSH 124             ; '|'
    CALL fputc
    ADD ESP, 8
    JMP _OA_NEXT_C

_OA_PUT_BG:
    CMP EBX, 4
    JE _OA_PUT_DASH
    PUSH dword [con_out_fp]
    PUSH 32              ; ' '
    CALL fputc
    ADD ESP, 8
    JMP _OA_NEXT_C
_OA_PUT_DASH:
    PUSH COL_GRIS
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    PUSH 45              ; '-'
    CALL fputc
    ADD ESP, 8

_OA_NEXT_C:
    INC EDI
    JMP _OA_COL

_OA_NL:
    PUSH dword [con_out_fp]
    PUSH 10
    CALL fputc
    ADD ESP, 8
    INC EBX
    JMP _OA_FILA

_OA_FIN:
    PUSH COL_GRIS
    CALL rt_color
    ADD ESP, 4
    PUSH grf_eje_x
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 8
    POP EDI
    POP ESI
    POP EBX
    POP EBP
    RET

; ============================================================================
;  SUBRUTINAS DE OPERACIONES DE SENAL (convencion cdecl, marco EBP)
; ============================================================================

rt_promedio:
    PUSH EBP
    MOV EBP, ESP
    MOV EAX, [EBP+8]     ; valor actual del canal
    POP EBP
    RET

rt_maximo:
    PUSH EBP
    MOV EBP, ESP
    MOV EAX, [EBP+8]     ; maximo actual en la ventana
    POP EBP
    RET

rt_seno:
    PUSH EBP
    MOV EBP, ESP
    MOV EAX, [EBP+8]     ; amplitud
    IMUL EAX, 7          ; aprox entera de sin(45 deg) ~ 0.7
    CDQ
    MOV EBX, 10
    IDIV EBX
    POP EBP
    RET

rt_coseno:
    PUSH EBP
    MOV EBP, ESP
    MOV EAX, [EBP+8]     ; amplitud
    IMUL EAX, 7          ; aprox entera de cos(45 deg) ~ 0.7
    CDQ
    MOV EBX, 10
    IDIV EBX
    POP EBP
    RET

rt_cuadrada:
    PUSH EBP
    MOV EBP, ESP
    MOV EAX, [EBP+8]     ; amplitud (+A en semiciclo positivo)
    POP EBP
    RET
