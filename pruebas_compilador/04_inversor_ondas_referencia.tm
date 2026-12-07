// ============================================================================
// 04 - Inversor con ondas de referencia y vibracion mecanica (FUNCIONAL)
// Prueba SENO, COSENO, CUADRADA, ELECTRICO y MECANICO con control PWM.
// ============================================================================

sensor voltaje_red : ELECTRICO;
sensor vibracion_motor : MECANICO;

actuador ventilador;
actuador freno_emergencia;
actuador salida_pwm;

umbral v_min : ELECTRICO = 110;
umbral v_max : ELECTRICO = 235;
umbral vib_max : MECANICO = 35;

muestreo = 0.001;
estado = NORMAL;

calcular(SENO(CON=voltaje_red, AMPLITUD=50, FRECUENCIA=40), ref_seno);
calcular(COSENO(CON=voltaje_red, AMPLITUD=30, FRECUENCIA=20), ref_coseno);
calcular(CUADRADA(CON=voltaje_red, AMPLITUD=20, FRECUENCIA=10), pulso_pwm);
calcular(PROMEDIO(CON=voltaje_red, VENTANA=8), voltaje_suave);
calcular(MAXIMO(CON=vibracion_motor, VENTANA=5), vib_pico);
calcular(abs(voltaje_red - ref_seno), error_onda);

si voltaje_red >= v_max o vib_pico >= vib_max entonces {
    estado = PICO;
    ventilador = 1;
    freno_emergencia = 1;
    salida_pwm = 0;
} sino si voltaje_suave <= v_min entonces {
    estado = CAIDA;
    ventilador = 0;
    freno_emergencia = 0;
    salida_pwm = pulso_pwm + 15;
} sino si error_onda > 140 entonces {
    estado = INESTABLE;
    ventilador = 1;
    freno_emergencia = 0;
    salida_pwm = pulso_pwm + 40;
} sino {
    estado = NORMAL;
    ventilador = 0;
    freno_emergencia = 0;
    salida_pwm = pulso_pwm;
}