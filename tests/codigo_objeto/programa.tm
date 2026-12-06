// Monitor de inversor electrico con senales de referencia (SENO, COSENO, CUADRADA)

    sensor voltaje     : ELECTRICO;
    sensor temperatura : TERMICO;

    actuador ventilador;
    actuador alarma;
    actuador nivel_pwm;

    umbral voltaje_min : ELECTRICO = 100;
    umbral voltaje_max : ELECTRICO = 240;
    umbral temp_min    : TERMICO   = 0;
    umbral temp_max    : TERMICO   = 80;

    muestreo = 0.01;
    estado = NORMAL;

    // 1. Senales de referencia del inversor
    calcular(SENO(CON=voltaje, AMPLITUD=60, FRECUENCIA=50), ref_senoidal);
    calcular(COSENO(CON=voltaje, AMPLITUD=40, FRECUENCIA=25), ref_cuadratura);
    calcular(CUADRADA(CON=voltaje, AMPLITUD=20, FRECUENCIA=10), pulso_pwm);

    // 2. Filtros y comparacion real contra las ondas de referencia
    calcular(PROMEDIO(CON=voltaje, VENTANA=10), voltaje_prom);
    calcular(MAXIMO(CON=temperatura, VENTANA=20), temp_pico);
    calcular(abs(voltaje - ref_senoidal), desvio_red);
    calcular(abs(voltaje_prom - ref_cuadratura), desvio_fase);

    // 3. Reglas de control con sentido fisico
    si voltaje >= voltaje_max y desvio_red > 150 entonces {
        estado = PICO;
        ventilador = 1;
        alarma = 1;
        nivel_pwm = pulso_pwm + 60;
    } sino si temp_pico > temp_max o desvio_fase > 200 entonces {
        estado = INESTABLE;
        ventilador = 1;
        alarma = 0;
        nivel_pwm = pulso_pwm + 30;
    } sino si voltaje <= voltaje_min entonces {
        estado = CAIDA;
        ventilador = 0;
        alarma = 1;
        nivel_pwm = 0;
    } sino {
        estado = NORMAL;
        ventilador = 0;
        alarma = 0;
        nivel_pwm = pulso_pwm;
    }




















































