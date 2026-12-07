package timotomata.lexer;

/**
 * Categorías de tokens del lenguaje Timotomata.
 * Emitidos por {@link Lexer} y usados por {@link timotomata.parser.Gramatica} y {@link timotomata.parser.Parser}.
 */
public enum TipoToken {
    // Constantes que identifican cada categoría léxica del lenguaje.
    SENSOR, UMBRAL, SI, ENTONCES, ESTADO, ABS,
    ID, NUMERO, ESTADO_SISTEMA,
    MAYOR, MENOR, IGUAL_IGUAL, MAYOR_IGUAL, MENOR_IGUAL, DIFERENTE,
    MAS, MENOS, POR, DIV,
    ASIGNACION, PUNTO_COMA, PAREN_IZQ, PAREN_DER, LLAVE_IZQ, LLAVE_DER, DOS_PUNTOS,
    CALCULAR, COMA,
    SINO, DEFECTO, ACTUADOR, MUESTREO,
    Y, O, NO,
    SENO, COSENO, CUADRADA, PROMEDIO, MAXIMO, SUMA,
    AMPLITUD, FRECUENCIA, VENTANA, CON,
    ELECTRICO, TERMICO, LUMINICO, MECANICO, QUIMICO, HIDRAULICO,
    EOF
}
