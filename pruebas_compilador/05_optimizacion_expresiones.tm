// ============================================================================
// 05 - Optimizacion de expresiones y codigo intermedio (FUNCIONAL)
// Incluye expresiones con plegado de constantes, identidades algebraicas
// y calculos redundantes para observar las reducciones del optimizador.
// ============================================================================

sensor voltaje : ELECTRICO;
sensor corriente : ELECTRICO;

actuador regulador;
actuador indicador;

umbral v_alto : ELECTRICO = 230;
umbral v_bajo : ELECTRICO = 190;

muestreo = 0.01;
estado = NORMAL;

// Identidades algebraicas y plegado de constantes
calcular(voltaje * 1 + 0, voltaje_identidad);
calcular(voltaje + (10 + 20) * 2, voltaje_desplazado);
calcular(voltaje + corriente, suma_uno);
calcular(voltaje + corriente, suma_dos);
calcular(corriente * 2, calculo_no_usado);

si voltaje_identidad >= v_alto y suma_uno > 200 entonces {
    estado = PICO;
    regulador = 1;
    indicador = 1;
} sino si voltaje_identidad <= v_bajo entonces {
    estado = CAIDA;
    regulador = 0;
    indicador = 1;
} sino si suma_dos > voltaje_desplazado entonces {
    estado = NORMAL;
    regulador = 0;
    indicador = 0;
} sino {
    estado = INESTABLE;
    regulador = 1;
    indicador = 0;
}