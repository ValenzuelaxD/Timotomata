; ============================================================================
;  CODIGO OBJETO (NASM x86 32-bit para SASM) - Compilador Timotomata
;  Fuente     : test_bloques_actuadores.txt
;  Cuadruplos : 50 (optimizados)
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
    corte_energia        dd 0    ; ACTUADOR
    alarma               dd 0    ; ACTUADOR
    nivel_pwm            dd 0    ; ACTUADOR

    ; Senales derivadas
    voltaje_prom         dd 0    ; SENAL ELECTRICO
    exceso               dd 0    ; SENAL ELECTRICO

    ; Buffers circulares y fases de operaciones de senal
    voltaje_prom_buf     times 10 dd 0    ; buffer de voltaje_prom

    ; Temporales de trabajo
    t0                   dd 0
    t1                   dd 0
    t2                   dd 0
    t3                   dd 0
    t4                   dd 0
    t5                   dd 0
    t6                   dd 0
    t7                   dd 0

    ; Manejadores y cadenas de consola interactiva
    con_in_fp      dd 0
    con_out_fp     dd 0
    con_hout       dd 0
    con_col_act    dd -1
    con_titulo     db "Timotomata - test_bloques_actuadores.txt", 0
    con_in_dev     db "CONIN$", 0
    con_out_dev    db "CONOUT$", 0
    con_modo_r     db "r", 0
    con_modo_w     db "w", 0
    con_fmt_d      db "%d", 0
    con_banner     db "========================================================================", 10
                   db "  TIMOTOMATA  |  test_bloques_actuadores.txt", 10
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
    con_p_voltaje db "  voltaje     [ELECTRICO] : ", 0
    con_p_temperatura db "  temperatura [TERMICO] : ", 0
    con_n_act_ventilador db "ventilador", 0
    con_n_act_corte_energia db "corte_energia", 0
    con_n_act_alarma db "alarma", 0
    con_n_act_nivel_pwm db "nivel_pwm", 0
    con_n_sen_voltaje_prom db "voltaje_prom", 0
    con_n_sen_exceso db "exceso", 0

    ; Datos para grafica de barras ASCII en consola
    con_sec_grf    db 10, "[ GRAFICA DE TELEMETRIA ]", 10, 0
    bar_lbl_fmt    db "  %-18s [", 0
    bar_val_fmt    db "] %6d", 10, 0
    bar_b_0        db "voltaje", 0
    bar_b_1        db "temperatura", 0
    bar_b_2        db "voltaje_prom", 0
    bar_b_3        db "exceso", 0
    bar_b_4        db "ventilador", 0
    bar_b_5        db "corte_energia", 0
    bar_b_6        db "alarma", 0
    bar_b_7        db "nivel_pwm", 0

section .text
    global CMAIN

CMAIN:
    ; 1. Abrir consola interactiva dedicada
    CALL rt_con_abrir

    ; 2. Lectura interactiva de sensores
    CALL rt_leer_sensores

    ; 3. Ejecucion de calculos y reglas
    ;   0: (=, 0.01, -, muestreo)
    MOV EAX, 10    ; 0.01 s
    MOV [muestreo], EAX
    ;   1: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
    ;   2: (PROMEDIO, voltaje, 10, voltaje_prom)
    PUSH 10
    PUSH dword [voltaje]
    CALL rt_promedio
    ADD ESP, 8
    MOV [voltaje_prom], EAX
    ;   3: (>, voltaje, 240, t0)
    MOV EAX, [voltaje]
    MOV EBX, 240
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t0], EAX
    ;   4: (JF, t0, -, L2)
    MOV EAX, [t0]
    CMP EAX, 0
    JE L2
    ;   5: (-, voltaje, 240, exceso)
    MOV EAX, [voltaje]
    MOV EBX, 240
    SUB EAX, EBX
    MOV [exceso], EAX
    ;   6: (>, temperatura, 80, t1)
    MOV EAX, [temperatura]
    MOV EBX, 80
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t1], EAX
    ;   7: (>, exceso, 15, t2)
    MOV EAX, [exceso]
    MOV EBX, 15
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t2], EAX
    ;   8: (AND, t1, t2, t3)
    MOV EAX, [t1]
    AND EAX, [t2]
    MOV [t3], EAX
    ;   9: (JF, t3, -, L1)
    MOV EAX, [t3]
    CMP EAX, 0
    JE L1
    ;  10: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  11: (=, 1, -, ventilador)
    MOV EAX, 1
    MOV [ventilador], EAX
    ;  12: (=, 1, -, corte_energia)
    MOV EAX, 1
    MOV [corte_energia], EAX
    ;  13: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  14: (+, exceso, exceso, nivel_pwm)
    MOV EAX, [exceso]
    MOV EBX, [exceso]
    ADD EAX, EBX
    MOV [nivel_pwm], EAX
    ;  15: (GOTO, -, -, L5)
    JMP L5
L1:
    ;  17: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;  18: (=, 1, -, ventilador)
    MOV EAX, 1
    MOV [ventilador], EAX
    ;  19: (=, 0, -, corte_energia)
    MOV EAX, 0
    MOV [corte_energia], EAX
    ;  20: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  21: (=, exceso, -, nivel_pwm)
    MOV EAX, [exceso]
    MOV [nivel_pwm], EAX
    ;  22: (GOTO, -, -, L5)
    JMP L5
L2:
    ;  24: (<, voltaje, 180, t4)
    MOV EAX, [voltaje]
    MOV EBX, 180
    CMP EAX, EBX
    SETL AL
    MOVZX EAX, AL
    MOV [t4], EAX
    ;  25: (JF, t4, -, L3)
    MOV EAX, [t4]
    CMP EAX, 0
    JE L3
    ;  26: (=, CAIDA, -, estado)
    MOV EAX, CAIDA
    MOV [estado], EAX
    ;  27: (=, 0, -, ventilador)
    MOV EAX, 0
    MOV [ventilador], EAX
    ;  28: (=, 0, -, corte_energia)
    MOV EAX, 0
    MOV [corte_energia], EAX
    ;  29: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  30: (=, 0, -, nivel_pwm)
    MOV EAX, 0
    MOV [nivel_pwm], EAX
    ;  31: (GOTO, -, -, L5)
    JMP L5
L3:
    ;  33: (>, temperatura, 110, t5)
    MOV EAX, [temperatura]
    MOV EBX, 110
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t5], EAX
    ;  34: (>, voltaje_prom, 240, t6)
    MOV EAX, [voltaje_prom]
    MOV EBX, 240
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t6], EAX
    ;  35: (OR, t5, t6, t7)
    MOV EAX, [t5]
    OR EAX, [t6]
    MOV [t7], EAX
    ;  36: (JF, t7, -, L4)
    MOV EAX, [t7]
    CMP EAX, 0
    JE L4
    ;  37: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  38: (=, 1, -, ventilador)
    MOV EAX, 1
    MOV [ventilador], EAX
    ;  39: (=, 1, -, corte_energia)
    MOV EAX, 1
    MOV [corte_energia], EAX
    ;  40: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  41: (=, 100, -, nivel_pwm)
    MOV EAX, 100
    MOV [nivel_pwm], EAX
    ;  42: (GOTO, -, -, L5)
    JMP L5
L4:
    ;  44: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
    ;  45: (=, 0, -, ventilador)
    MOV EAX, 0
    MOV [ventilador], EAX
    ;  46: (=, 0, -, corte_energia)
    MOV EAX, 0
    MOV [corte_energia], EAX
    ;  47: (=, 0, -, alarma)
    MOV EAX, 0
    MOV [alarma], EAX
    ;  48: (=, 0, -, nivel_pwm)
    MOV EAX, 0
    MOV [nivel_pwm], EAX
L5:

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
    PUSH dword [ventilador]
    PUSH con_tipo_act
    PUSH con_n_act_ventilador
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [corte_energia]
    PUSH con_tipo_act
    PUSH con_n_act_corte_energia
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
    PUSH dword [voltaje_prom]
    PUSH con_tipo_sen
    PUSH con_n_sen_voltaje_prom
    PUSH con_tbl_row
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 20
    PUSH dword [exceso]
    PUSH con_tipo_sen
    PUSH con_n_sen_exceso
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

    PUSH 250
    PUSH COL_AZUL
    PUSH bar_b_0
    PUSH dword [voltaje]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 250
    PUSH COL_AZUL
    PUSH bar_b_1
    PUSH dword [temperatura]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 250
    PUSH COL_MAG
    PUSH bar_b_2
    PUSH dword [voltaje_prom]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 250
    PUSH COL_MAG
    PUSH bar_b_3
    PUSH dword [exceso]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 100
    PUSH COL_VERDE
    PUSH bar_b_4
    PUSH dword [ventilador]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 100
    PUSH COL_VERDE
    PUSH bar_b_5
    PUSH dword [corte_energia]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 100
    PUSH COL_VERDE
    PUSH bar_b_6
    PUSH dword [alarma]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 100
    PUSH COL_VERDE
    PUSH bar_b_7
    PUSH dword [nivel_pwm]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    POP EBP
    RET

rt_dibujar_barra_ascii:
    PUSH EBP
    MOV EBP, ESP
    PUSH EBX
    PUSH EDI

    MOV EAX, [EBP+8]
    CMP EAX, 0
    JGE _BA_POS
    NEG EAX
_BA_POS:
    IMUL EAX, 40
    CDQ
    MOV EBX, [EBP+20]
    CMP EBX, 0
    JG _BA_DIV
    MOV EBX, 100
_BA_DIV:
    IDIV EBX
    CMP EAX, 40
    JLE _BA_MIN
    MOV EAX, 40
_BA_MIN:
    CMP EAX, 0
    JNE _BA_OK
    CMP dword [EBP+8], 0
    JE _BA_OK
    MOV EAX, 1           ; minimo 1 bloque visible si valor != 0
_BA_OK:
    MOV EBX, EAX         ; EBX = bloques llenos (0..40)

    PUSH COL_DEF
    CALL rt_color
    ADD ESP, 4
    PUSH dword [EBP+12]
    PUSH bar_lbl_fmt
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 12

    XOR EDI, EDI
_BA_LOOP:
    CMP EDI, 40
    JGE _BA_END
    CMP EDI, EBX
    JGE _BA_EMPTY
    PUSH dword [EBP+16]
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    PUSH 35              ; '#'
    CALL fputc
    ADD ESP, 8
    JMP _BA_NEXT
_BA_EMPTY:
    PUSH COL_GRIS
    CALL rt_color
    ADD ESP, 4
    PUSH dword [con_out_fp]
    PUSH 46              ; '.'
    CALL fputc
    ADD ESP, 8
_BA_NEXT:
    INC EDI
    JMP _BA_LOOP

_BA_END:
    PUSH COL_BLAN
    CALL rt_color
    ADD ESP, 4
    PUSH dword [EBP+8]
    PUSH bar_val_fmt
    PUSH dword [con_out_fp]
    CALL fprintf
    ADD ESP, 12

    POP EDI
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
