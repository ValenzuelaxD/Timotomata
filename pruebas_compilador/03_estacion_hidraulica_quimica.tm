// ============================================================================
// 03 - Estacion hidraulica y quimica (FUNCIONAL)
// Prueba sensores HIDRAULICO y QUIMICO, SUMA, PROMEDIO, MAXIMO y expresiones.
// ============================================================================

sensor presion_entrada : HIDRAULICO;
sensor presion_salida : HIDRAULICO;
sensor nivel_ph : QUIMICO;

actuador bomba_principal;
actuador valvula_alivio;
actuador dosificador_ph;

umbral presion_min : HIDRAULICO = 40;
umbral presion_max : HIDRAULICO = 320;
umbral ph_acido : QUIMICO = 5;
umbral ph_alcalino : QUIMICO = 9;

muestreo = 1;
estado = NORMAL;

calcular(PROMEDIO(CON=presion_entrada, VENTANA=12), presion_prom);
calcular(MAXIMO(CON=presion_salida, VENTANA=15), presion_pico);
calcular(SUMA(CON=presion_entrada, CON=presion_salida), presion_total);
calcular(PROMEDIO(CON=nivel_ph, VENTANA=60), ph_estable);
calcular(abs(presion_entrada - presion_salida), caida_presion);

si presion_pico >= presion_max entonces {
    estado = PICO;
    bomba_principal = 0;
    valvula_alivio = 1;
    dosificador_ph = 0;
} sino si presion_prom <= presion_min entonces {
    estado = CAIDA;
    bomba_principal = 1;
    valvula_alivio = 0;
    dosificador_ph = 0;
} sino si ph_estable < ph_acido o ph_estable > ph_alcalino o caida_presion > 80 entonces {
    estado = INESTABLE;
    bomba_principal = 1;
    valvula_alivio = 0;
    dosificador_ph = 1;
} sino {
    estado = NORMAL;
    bomba_principal = 1;
    valvula_alivio = 0;
    dosificador_ph = 0;
}
