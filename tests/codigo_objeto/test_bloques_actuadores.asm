; ============================================================================
;  CODIGO OBJETO (NASM x86 32-bit para SASM) - Compilador Timotomata
;  Fuente     : test_bloques_actuadores.txt
;  Cuadruplos : 50 (optimizados)
;  Ejecucion  : Abrir en SASM (Modo x86, NASM) -> Build & Run
; ============================================================================

%include "io.inc"

section .data
    ; Constantes de estado del sistema
    NORMAL    equ 0
    PICO      equ 1
    CAIDA     equ 2
    INESTABLE equ 3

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

    ; Mensajes de consola (SASM io.inc)
    msg_sep        db "----------------------------------------", 0
    msg_estado     db "Estado final : ", 0
    msg_normal     db "NORMAL", 0
    msg_pico       db "PICO", 0
    msg_caida      db "CAIDA", 0
    msg_inestable  db "INESTABLE", 0
    msg_in_voltaje db "Sensor voltaje = ", 0
    msg_in_temperatura db "Sensor temperatura = ", 0
    msg_out_ventilador db "Actuador ventilador = ", 0
    msg_out_corte_energia db "Actuador corte_energia = ", 0
    msg_out_alarma db "Actuador alarma = ", 0
    msg_out_nivel_pwm db "Actuador nivel_pwm = ", 0
    msg_sen_voltaje_prom db "Senal voltaje_prom = ", 0
    msg_sen_exceso db "Senal exceso = ", 0

section .text
    global CMAIN

CMAIN:
    ; Lectura de sensores (escribe un entero por linea en Input de SASM)
    PRINT_STRING msg_in_voltaje
    GET_DEC 4, [voltaje]
    PRINT_DEC 4, [voltaje]
    NEWLINE
    PRINT_STRING msg_in_temperatura
    GET_DEC 4, [temperatura]
    PRINT_DEC 4, [temperatura]
    NEWLINE
    PRINT_STRING msg_sep
    NEWLINE

    ; Ejecucion de calculos y reglas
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

    ; Salida de resultados
    PRINT_STRING msg_estado
    MOV EAX, [estado]
    CMP EAX, PICO
    JE _PRINT_PICO
    CMP EAX, CAIDA
    JE _PRINT_CAIDA
    CMP EAX, INESTABLE
    JE _PRINT_INESTABLE
    PRINT_STRING msg_normal
    JMP _PRINT_EST_FIN
_PRINT_PICO:
    PRINT_STRING msg_pico
    JMP _PRINT_EST_FIN
_PRINT_CAIDA:
    PRINT_STRING msg_caida
    JMP _PRINT_EST_FIN
_PRINT_INESTABLE:
    PRINT_STRING msg_inestable
_PRINT_EST_FIN:
    NEWLINE
    PRINT_STRING msg_out_ventilador
    PRINT_DEC 4, [ventilador]
    NEWLINE
    PRINT_STRING msg_out_corte_energia
    PRINT_DEC 4, [corte_energia]
    NEWLINE
    PRINT_STRING msg_out_alarma
    PRINT_DEC 4, [alarma]
    NEWLINE
    PRINT_STRING msg_out_nivel_pwm
    PRINT_DEC 4, [nivel_pwm]
    NEWLINE
    PRINT_STRING msg_sen_voltaje_prom
    PRINT_DEC 4, [voltaje_prom]
    NEWLINE
    PRINT_STRING msg_sen_exceso
    PRINT_DEC 4, [exceso]
    NEWLINE

    XOR EAX, EAX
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
