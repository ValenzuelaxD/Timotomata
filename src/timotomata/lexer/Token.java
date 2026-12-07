package timotomata.lexer;

/**
 * Unidad léxica con tipo, lexema y posición (línea y columna).
 * Producida por {@link Lexer} y consumida por {@link timotomata.parser.Parser}.
 */
public class Token {
    // Campos que almacenan la categoría, lexema y ubicación del token.
    public TipoToken tipo;
    public String lexema;
    public int linea;
    public int columna;

    /** Crea un token en la línea indicada con columna por defecto 1. */
    public Token(TipoToken tipo, String lexema, int linea) {
        this(tipo, lexema, linea, 1);
    }

    /** Crea un token con su {@link TipoToken}, lexema, línea y columna. */
    public Token(TipoToken tipo, String lexema, int linea, int columna) {
        this.tipo = tipo;
        this.lexema = lexema;
        this.linea = linea;
        this.columna = columna;
    }

    /** Devuelve la representación legible del token con tipo, lexema y posición. */
    public String toString() {
        return tipo + " -> '" + lexema + "' [L:" + linea + ", C:" + columna + "]";
    }
}
