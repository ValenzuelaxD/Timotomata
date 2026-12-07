; ============================================================================
;  CODIGO OBJETO (NASM x86 32-bit para SASM) - Compilador Timotomata
;  Fuente     : 01_monitor_electrico_basico.tm
;  Cuadruplos : 30 (optimizados)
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

    ; Actuadores (salidas del controlador)
    rele_corte           dd 0    ; ACTUADOR
    alarma               dd 0    ; ACTUADOR

    ; Senales derivadas
    voltaje_prom         dd 0    ; SENAL ELECTRICO
    variacion            dd 0    ; SENAL ELECTRICO

    ; Temporales de trabajo
    t0                   dd 0
    t1                   dd 0
    t2                   dd 0
    t3                   dd 0

    ; Manejadores y cadenas de consola interactiva
    con_in_fp      dd 0
    con_out_fp     dd 0
    con_hout       dd 0
    con_col_act    dd -1
    con_titulo     db "Timotomata - 01_monitor_electrico_basico.tm", 0
    con_in_dev     db "CONIN$", 0
    con_out_dev    db "CONOUT$", 0
    con_modo_r     db "r", 0
    con_modo_w     db "w", 0
    con_fmt_d      db "%d", 0
    con_banner     db "========================================================================", 10
                   db "  TIMOTOMATA  |  01_monitor_electrico_basico.tm", 10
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
    con_p_voltaje db "  voltaje [ELECTRICO] : ", 0
    con_n_act_rele_corte db "rele_corte", 0
    con_n_act_alarma db "alarma", 0
    con_n_sen_voltaje_prom db "voltaje_prom", 0
    con_n_sen_variacion db "variacion", 0

    ; Datos para grafica de barras ASCII en consola
    con_sec_grf    db 10, "[ GRAFICA DE TELEMETRIA ]", 10, 0
    bar_lbl_fmt    db "  %-18s [", 0
    bar_val_fmt    db "] %6d", 10, 0
    bar_b_0        db "voltaje", 0
    bar_b_1        db "voltaje_prom", 0
    bar_b_2        db "variacion", 0
    bar_b_3        db "rele_corte", 0
    bar_b_4        db "alarma", 0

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
    ;   2: (PROMEDIO, voltaje, 10, voltaje_prom)
    PUSH 10
    PUSH dword [voltaje]
    CALL rt_promedio
    ADD ESP, 8
    MOV [voltaje_prom], EAX
    ;   3: (-, voltaje, voltaje_prom, t0)
    MOV EAX, [voltaje]
    MOV EBX, [voltaje_prom]
    SUB EAX, EBX
    MOV [t0], EAX
    ;   4: (ABS, t0, -, variacion)
    MOV EAX, [t0]
    CMP EAX, 0
    JGE _ABS_OK_1
    NEG EAX
_ABS_OK_1:
    MOV [variacion], EAX
    ;   5: (>=, voltaje, 240, t1)
    MOV EAX, [voltaje]
    MOV EBX, 240
    CMP EAX, EBX
    SETGE AL
    MOVZX EAX, AL
    MOV [t1], EAX
    ;   6: (JF, t1, -, L1)
    MOV EAX, [t1]
    CMP EAX, 0
    JE L1
    ;   7: (=, PICO, -, estado)
    MOV EAX, PICO
    MOV [estado], EAX
    ;   8: (=, 1, -, rele_corte)
    MOV EAX, 1
    MOV [rele_corte], EAX
    ;   9: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  10: (GOTO, -, -, L4)
    JMP L4
L1:
    ;  12: (<=, voltaje, 180, t2)
    MOV EAX, [voltaje]
    MOV EBX, 180
    CMP EAX, EBX
    SETLE AL
    MOVZX EAX, AL
    MOV [t2], EAX
    ;  13: (JF, t2, -, L2)
    MOV EAX, [t2]
    CMP EAX, 0
    JE L2
    ;  14: (=, CAIDA, -, estado)
    MOV EAX, CAIDA
    MOV [estado], EAX
    ;  15: (=, 1, -, rele_corte)
    MOV EAX, 1
    MOV [rele_corte], EAX
    ;  16: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  17: (GOTO, -, -, L4)
    JMP L4
L2:
    ;  19: (>, variacion, 25, t3)
    MOV EAX, [variacion]
    MOV EBX, 25
    CMP EAX, EBX
    SETG AL
    MOVZX EAX, AL
    MOV [t3], EAX
    ;  20: (JF, t3, -, L3)
    MOV EAX, [t3]
    CMP EAX, 0
    JE L3
    ;  21: (=, INESTABLE, -, estado)
    MOV EAX, INESTABLE
    MOV [estado], EAX
    ;  22: (=, 0, -, rele_corte)
    MOV EAX, 0
    MOV [rele_corte], EAX
    ;  23: (=, 1, -, alarma)
    MOV EAX, 1
    MOV [alarma], EAX
    ;  24: (GOTO, -, -, L4)
    JMP L4
L3:
    ;  26: (=, NORMAL, -, estado)
    MOV EAX, NORMAL
    MOV [estado], EAX
    ;  27: (=, 0, -, rele_corte)
    MOV EAX, 0
    MOV [rele_corte], EAX
    ;  28: (=, 0, -, alarma)
    MOV EAX, 0
    MOV [alarma], EAX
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
    PUSH dword [rele_corte]
    PUSH con_tipo_act
    PUSH con_n_act_rele_corte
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
    PUSH dword [variacion]
    PUSH con_tipo_sen
    PUSH con_n_sen_variacion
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
    PUSH COL_MAG
    PUSH bar_b_1
    PUSH dword [voltaje_prom]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 250
    PUSH COL_MAG
    PUSH bar_b_2
    PUSH dword [variacion]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 100
    PUSH COL_VERDE
    PUSH bar_b_3
    PUSH dword [rele_corte]
    CALL rt_dibujar_barra_ascii
    ADD ESP, 16
    PUSH 100
    PUSH COL_VERDE
    PUSH bar_b_4
    PUSH dword [alarma]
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

    MOV EBX, [EBP+20]
    CMP EBX, 0
    JG _BA_ESC_OK
    MOV EBX, 100
_BA_ESC_OK:
    MOV EAX, [EBP+8]
    CMP EAX, 0
    JGE _BA_POS
    NEG EAX
    JNO _BA_POS
    MOV EAX, 40          ; INT_MIN -> barra llena
    JMP _BA_OK
_BA_POS:
    CMP EAX, EBX
    JL _BA_CALC
    MOV EAX, 40          ; |valor| >= escalaMax -> evita overflow en IMUL
    JMP _BA_OK
_BA_CALC:
    IMUL EAX, 40
    CDQ
    IDIV EBX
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
