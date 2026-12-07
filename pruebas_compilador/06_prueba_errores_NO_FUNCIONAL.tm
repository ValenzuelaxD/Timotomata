// ============================================================================
// 06 - Prueba con errores semanticos (NO FUNCIONAL - INTENCIONAL)
// Este archivo esta disenado para FALLAR al compilar y comprobar la deteccion
// de errores semanticos del compilador Timotomata:
//   1. Umbral fuera de rango fisico para ELECTRICO (maximo permitido: 250 V).
//   2. Mezcla de tipos incompatibles en calcular(): ELECTRICO + TERMICO.
//   3. VENTANA menor al minimo fisico para TERMICO (minimo permitido: 20).
//   4. Uso de una variable no declarada en la condicion.
// ============================================================================

sensor voltaje : ELECTRICO;
sensor temperatura : TERMICO;

actuador alarma;

umbral voltaje_imposible : ELECTRICO = 500;

muestreo = 0.01;
estado = NORMAL;

calcular(voltaje + temperatura, mezcla_invalida);
calcular(PROMEDIO(CON=temperatura, VENTANA=3), promedio_invalido);

si sensor_inexistente > voltaje_imposible entonces {
    estado = PICO;
    alarma = 1;
} sino {
    estado = NORMAL;
    alarma = 0;
}
