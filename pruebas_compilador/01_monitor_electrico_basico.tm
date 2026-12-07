// ============================================================================
// 01 - Monitor electrico basico (FUNCIONAL)
// Prueba basica: 1 sensor ELECTRICO, actuadores, PROMEDIO y si/sino si/sino.
// ============================================================================

sensor voltaje : ELECTRICO;

actuador rele_corte;
actuador alarma;

umbral v_min : ELECTRICO = 180;
umbral v_max : ELECTRICO = 240;

muestreo = 0.01;
estado = NORMAL;

calcular(PROMEDIO(CON=voltaje, VENTANA=10), voltaje_prom);
calcular(abs(voltaje - voltaje_prom), variacion);

si voltaje >= v_max entonces {
    estado = PICO;
    rele_corte = 1;
    alarma = 1;
} sino si voltaje <= v_min entonces {
    estado = CAIDA;
    rele_corte = 1;
    alarma = 1;
} sino si variacion > 25 entonces {
    estado = INESTABLE;
    rele_corte = 0;
    alarma = 1;
} sino {
    estado = NORMAL;
    rele_corte = 0;
    alarma = 0;
}
