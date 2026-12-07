; ============================================================================
;  CODIGO OBJETO (NASM x86 32-bit para SASM) - Compilador Timotomata
;  Fuente     : programa.tm
;  Cuadruplos : 44 (optimizados)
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
    muestreo  dd 10    ; 0.01 s (en ms)

    ; Sensores (canales de entrada)
    voltaje              dd 0    ; SENSOR ELECTRICO
    temperatura          dd 0    ; SENSOR TERMICO

    ; Actuadores (salidas del controlador)
    ventilador           dd 0    ; ACTUADOR
    alarma               dd 0    ; ACTUADOR
    nivel_pwm            dd 0    ; ACTUADOR

    ; Senales derivadas
    ref_senoidal         dd 0    ; SENAL ELECTRICO
    ref_cuadratura       dd 0    ; SENAL ELECTRICO
    pulso_pwm            dd 0    ; SENAL ELECTRICO
    voltaje_prom         dd 0    ; SENAL ELECTRICO
    temp_pico            dd 0    ; SENAL TERMICO
    desvio_red           dd 0    ; SENAL ELECTRICO
    desvio_fase          dd 0    ; SENAL ELECTRICO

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

    ; Manejadores y cadenas de consola interactiva
    con_in_fp      dd 0
    con_out_fp     dd 0
    con_hout       dd 0
    con_col_act    dd -1
    con_titulo     db "Timotomata - programa.tm", 0
    con_in_dev     db "CONIN$", 0
    con_out_dev    db "CONOUT$", 0
    con_modo_r     db "r", 0
    con_modo_w     db "w", 0
    con_fmt_d      db "%d", 0
    con_banner     db "========================================================================", 10
                   db "  TIMOTOMATA  |  programa.tm", 10
                   db "========================================================================", 10, 0
    con_sec_in     db 10, "[ ENTRADA DE SENSORES ]", 10, 0
    con_sec_res    db 10, "[ RESULTADO DEL SISTEMA ]", 10, 0
    con_lbl_est    db "  Estado final : ", 0
    con_est_norm   db "NORMAL", 10, 0
    con_est_pico   db "PICO", 10, 0
    con_est_caida  db "CAIDA", 10, 0
    con_est_ines   db "INESTABLE", 10, 0
    con_tbl_sep    db "+--------------------------+-------------+--------------+", 10, 0
    con_tbl_hdr    db "| Variable                 | Tipo        |        Valor |", 10, 0
    con_tbl_row    db "| %-24s | %-11s | %12d |", 10, 0
    con_tipo_act   db "ACTUADOR", 0
    con_tipo_sen   db "SENAL", 0
    con_pausa      db 10, "Presione ENTER para salir...", 0
    con_p_voltaje db "  voltaje     [ELECTRICO] : ", 0
    con_p_temperatura db "  temperatura [TERMICO] : ", 0
    con_n_act_ventilador db "ventilador", 0
    con_n_act_alarma db "alarma", 0
    con_n_act_nivel_pwm db "nivel_pwm", 0
    con_n_sen_ref_senoidal db "ref_senoidal", 0
    con_n_sen_ref_cuadratura db "ref_cuadratura", 0
    con_n_sen_pulso_pwm db "pulso_pwm", 0
    con_n_sen_voltaje_prom db "voltaje_prom", 0
    con_n_sen_temp_pico db "temp_pico", 0
    con_n_sen_desvio_red db "desvio_red", 0
    con_n_sen_desvio_fase db "desvio_fase", 0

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
    grf_lbl_0      db "ref_senoidal (SENO, A=60, f=50 Hz)", 0
    grf_lbl_1      db "ref_cuadratura (COSENO, A=40, f=25 Hz)", 0
    grf_lbl_2      db "pulso_pwm (CUADRADA, A=20, f=10 Hz)", 0

section .text
    global CMAIN

CMAIN:
    PUSH EBX

    ; 1. Abrir consola interactiva dedicada
    CALL rt_con_abrir
    CMP dword [con_out_fp], 0
    JE _CMAIN_ERR_CON
    CMP dword [con_in_fp], 0
    JE _CMAIN_ERR_CON

    ; 2. Lectura interactiva de sensores
    CALL rt_leer_sensores

    ; 3. Ejecucion de calculos y reglas
    ;   0: (=, 0.01, -, muestreo)
    MOV EAX, 10    ; 0.01 s (en ms)
    MOV [muestreo], EAX
    ;   1: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
    ;   2: (SENO, 60, 50, ref_senoidal)
    PUSH 50
    PUSH 60
    CALL rt_seno
    ADD ESP, 8
    MOV [ref_senoidal], EAX
    ;   3: (COSENO, 40, 25, ref_cuadratura)
    PUSH 25
    PUSH 40
    CALL rt_coseno
    ADD ESP, 8
    MOV [ref_cuadratura], EAX
    ;   4: (CUADRADA, 20, 10, pulso_pwm)
    PUSH 10
    PUSH 20
    CALL rt_cuadrada
    ADD ESP, 8
    MOV [pulso_pwm], EAX
    ;   5: (PROMEDIO, voltaje, 10, voltaje_prom)
    PUSH 10
    PUSH dword [voltaje]
    CALL rt_promedio
    ADD ESP, 8
    MOV [voltaje_prom], EAX
    ;   6: (MAXIMO, temperatura, 20, temp_pico)
    PUSH 20
    PUSH dword [temperatura]
    CALL rt_maximo
    ADD ESP, 8
    MOV [temp_pico], EAX
    ;   7: (-, voltaje, ref_senoidal, t0)
    MOV EAX, [voltaje]
    MOV EBX, [ref_senoidal]
    SUB EAX, EBX
    MOV [t0], EAX
    ;   8: (ABS, t0, -, desvio_red)
    MOV EAX, [t0]
    CMP EAX, 0
    JGE _ABS_OK_1
    NEG EAX
_ABS_OK_1:
    MOV [desvio_red], EAX
    ;   9: (-, voltaje_prom, ref_cuadratura, t1)
    MOV EAX, [voltaje_prom]
    MOV EBX, [ref_cuadratura]
    SUB EAX, EBX
    MOV [t1], EAX
    ;  10: (ABS, t1, -, desvio_fase)
    MOV EAX, [t1]
    CMP EAX, 0
    JGE _ABS_OK_2
    NEG EAX
_ABS_OK_2:
    MOV [desvio_fase], EAX
    ;  11: (>=, voltaje, 240, t2)
    MOV EAX, [voltaje]
    MOV EBX, 240
    CMP EAX, EBX
    SETGE AL
    MOVZX EAX, AL
    MOV [t2], EAX
    ;  12: (>, desvio_red, 150, t3)
    MOV EAX, [desvio_red]
    MOV EBX, 150
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t3], EAX
    ;  13: (AND, t2, t3, t4)
    MOV EAX, [t2]
    AND EAX, [t3]
    MOV [t4], EAX
    ;  14: (JF, t4, -, L1)
    MOV EAX, [t4]
    CMP EAX, 0
    JE L1
    ;  15: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  16: (=, 1, -, ventilador)
    MOV EAX, 1
    MOV [ventilador], EAX
    ;  17: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  18: (+, pulso_pwm, 60, nivel_pwm)
    MOV EAX, [pulso_pwm]
    MOV EBX, 60
    ADD EAX, EBX
    MOV [nivel_pwm], EAX
    ;  19: (GOTO, -, -, L4)
    JMP L4
L1:
    ;  21: (>, temp_pico, 80, t5)
    MOV EAX, [temp_pico]
    MOV EBX, 80
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t5], EAX
    ;  22: (>, desvio_fase, 200, t6)
    MOV EAX, [desvio_fase]
    MOV EBX, 200
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t6], EAX
    ;  23: (OR, t5, t6, t7)
    MOV EAX, [t5]
    OR EAX, [t6]
    MOV [t7], EAX
    ;  24: (JF, t7, -, L2)
    MOV EAX, [t7]
    CMP EAX, 0
    JE L2
    ;  25: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  26: (=, 1, -, ventilador)
    MOV EAX, 1
    MOV [ventilador], EAX
    ;  27: (=, 0, -, alarma)
    MOV EAX, 0
    MOV [alarma], EAX
    ;  28: (+, pulso_pwm, 30, nivel_pwm)
    MOV EAX, [pulso_pwm]
    MOV EBX, 30
    ADD EAX, EBX
    MOV [nivel_pwm], EAX
    ;  29: (GOTO, -, -, L4)
    JMP L4
L2:
    ;  31: (<=, voltaje, 100, t8)
    MOV EAX, [voltaje]
    MOV EBX, 100
    CMP EAX, EBX
    SETLE AL
    MOVZX EAX, AL
    MOV [t8], EAX
    ;  32: (JF, t8, -, L3)
    MOV EAX, [t8]
    CMP EAX, 0
    JE L3
    ;  33: (=, CAIDA, -, estado)
    MOV EAX, CAIDA
    MOV [estado], EAX
    ;  34: (=, 0, -, ventilador)
    MOV EAX, 0
    MOV [ventilador], EAX
    ;  35: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  36: (=, 0, -, nivel_pwm)
    MOV EAX, 0
    MOV [nivel_pwm], EAX
    ;  37: (GOTO, -, -, L4)
    JMP L4
L3:
    ;  39: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
    ;  40: (=, 0, -, ventilador)
    MOV EAX, 0
    MOV [ventilador], EAX
    ;  41: (=, 0, -, alarma)
    MOV EAX, 0
    MOV [alarma], EAX
    ;  42: (=, pulso_pwm, -, nivel_pwm)
    MOV EAX, [pulso_pwm]
    MOV [nivel_pwm], EAX
L4:

    ; 4. Tabla de resultados y graficas ASCII en consola
    CALL rt_mostrar_resultados
    CALL rt_mostrar_graficas

    ; 5. Esperar ENTER y cerrar consola
    CALL rt_con_cerrar
    JMP _CMAIN_FIN

_CMAIN_ERR_CON:
    CMP dword [con_out_fp], 0
    JE _CMAIN_ERR_IN
    PUSH dword [con_out_fp]
    CALL fclose
    ADD ESP, 4
_CMAIN_ERR_IN:
    CMP dword [con_in_fp], 0
    JE _CMAIN_ERR_FREE
    PUSH dword [con_in_fp]
    CALL fclose
    ADD ESP, 4
_CMAIN_ERR_FREE:
    CALL FreeConsole@0
_CMAIN_FIN:
    POP EBX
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
    CMP dword [con_out_fp], 0
    JE _CON_ABRIR_FIN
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
_CON_ABRIR_FIN:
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
_FLUSH_LN_1:
    PUSH dword [con_in_fp]
    CALL fgetc
    ADD ESP, 4
    CMP EAX, 10
    JE _FLUSH_OK_1
    CMP EAX, -1
    JNE _FLUSH_LN_1
_FLUSH_OK_1:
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
_FLUSH_LN_2:
    PUSH dword [con_in_fp]
    CALL fgetc
    ADD ESP, 4
    CMP EAX, 10
    JE _FLUSH_OK_2
    CMP EAX, -1
    JNE _FLUSH_LN_2
_FLUSH_OK_2:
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
    PUSH dword [ventilador]
    PUSH con_tipo_act
    PUSH con_n_act_ventilador
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [alarma]
    PUSH con_tipo_act
    PUSH con_n_act_alarma
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [nivel_pwm]
    PUSH con_tipo_act
    PUSH con_n_act_nivel_pwm
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH COL_MAG
    CALL rt_color
    ADD ESP, 4
    PUSH dword [ref_senoidal]
    PUSH con_tipo_sen
    PUSH con_n_sen_ref_senoidal
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [ref_cuadratura]
    PUSH con_tipo_sen
    PUSH con_n_sen_ref_cuadratura
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [pulso_pwm]
    PUSH con_tipo_sen
    PUSH con_n_sen_pulso_pwm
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
    PUSH dword [temp_pico]
    PUSH con_tipo_sen
    PUSH con_n_sen_temp_pico
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [desvio_red]
    PUSH con_tipo_sen
    PUSH con_n_sen_desvio_red
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [desvio_fase]
    PUSH con_tipo_sen
    PUSH con_n_sen_desvio_fase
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

    ; Grafica 1: ref_senoidal
    PUSH 11
    PUSH grf_lbl_0
    PUSH 2
    PUSH 60
    PUSH 0
    CALL rt_dibujar_onda_ascii
    ADD ESP, 20

    ; Grafica 2: ref_cuadratura
    PUSH 10
    PUSH grf_lbl_1
    PUSH 2
    PUSH 40
    PUSH 1
    CALL rt_dibujar_onda_ascii
    ADD ESP, 20

    ; Grafica 3: pulso_pwm
    PUSH 12
    PUSH grf_lbl_2
    PUSH 2
    PUSH 20
    PUSH 2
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

rt_seno:
    PUSH EBP
    MOV EBP, ESP
    PUSH EBX
    MOV EAX, [EBP+8]     ; amplitud
    IMUL EAX, 7          ; aprox entera de sin(45 deg) ~ 0.7
    CDQ
    MOV EBX, 10
    IDIV EBX
    POP EBX
    POP EBP
    RET

rt_coseno:
    PUSH EBP
    MOV EBP, ESP
    PUSH EBX
    MOV EAX, [EBP+8]     ; amplitud
    IMUL EAX, 7          ; aprox entera de cos(45 deg) ~ 0.7
    CDQ
    MOV EBX, 10
    IDIV EBX
    POP EBX
    POP EBP
    RET

rt_cuadrada:
    PUSH EBP
    MOV EBP, ESP
    MOV EAX, [EBP+8]     ; amplitud (+A en semiciclo positivo)
    POP EBP
    RET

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
