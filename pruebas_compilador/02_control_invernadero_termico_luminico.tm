// ============================================================================
// 02 - Control de invernadero termico y luminico (FUNCIONAL)
// Prueba sensores TERMICO y LUMINICO, umbrales negativos, conectores y/o/no.
// ============================================================================

sensor temp_interna : TERMICO;
sensor temp_exterior : TERMICO;
sensor luz_solar : LUMINICO;

actuador extractor;
actuador calefactor;
actuador lampara_uv;

umbral temp_helada : TERMICO = -5;
umbral temp_baja : TERMICO = 12;
umbral temp_alta : TERMICO = 36;
umbral luz_min : LUMINICO = 1500;
umbral luz_max : LUMINICO = 8500;

muestreo = 0.1;
estado = NORMAL;

calcular(PROMEDIO(CON=temp_interna, VENTANA=25), temp_media);
calcular(MAXIMO(CON=luz_solar, VENTANA=10), luz_pico);
calcular(abs(temp_interna - temp_exterior), diferencia_termica);

si temp_media >= temp_alta y luz_pico >= luz_max entonces {
    estado = PICO;
    extractor = 1;
    calefactor = 0;
    lampara_uv = 0;
} sino si temp_interna <= temp_helada o temp_media < temp_baja entonces {
    estado = CAIDA;
    extractor = 0;
    calefactor = 1;
    lampara_uv = 1;
} sino si diferencia_termica > 18 y no luz_solar < luz_min entonces {
    estado = INESTABLE;
    extractor = 1;
    calefactor = 0;
    lampara_uv = 0;
} sino {
    estado = NORMAL;
    extractor = 0;
    calefactor = 0;
    lampara_uv = 0;
}
