package timotomata.lexer;

import java.util.*;



/**
 * Analizador léxico basado en un AFD dirigido por tabla ({@link #TABLA_TRANS}).
 * Convierte el código fuente en una lista de {@link Token} para {@link timotomata.parser.Parser}
 * y registra errores léxicos y sus rangos para la interfaz ({@code AppController}).
 */
public class Lexer {

    // Clases de caracteres que indexan las columnas de la tabla de transiciones.
    public static final int
        LETRA = 0,  DIGITO = 1,  PUNTO = 2,
        ESP = 3,    NL = 4,
        MAS = 5,    MENOS = 6,   POR = 7,      DIV = 8,
        IGUAL = 9,  MAYOR_ = 10, MENOR_ = 11,   EXCL = 12,
        PUNTOCOMA = 13, PIZQ = 14, PDER = 15, COMA_ = 16, OTRO = 17,
        DOSPUNTOS = 18, LIZQ = 19, LDER = 20;
    public static final int NUM_CLASES = 21;

    // Estados del AFD y valor centinela para transiciones inexistentes.
    public static final int
        Q0 = 0,
        Q_ID = 1,
        Q_NUM = 2,
        Q_NUM_PUNTO = 3,
        Q_NUM_DEC = 4,
        Q_EQ = 5,
        Q_GT = 6,
        Q_LT = 7,
        Q_NOT = 8,
        Q_DIV = 9,
        Q_COM_LINEA = 10,
        Q_COM_BLOQ = 11,
        Q_COM_BLOQ_FIN = 12;
    public static final int NUM_ESTADOS = 13;
    public static final int SIN_TRANS = -1;

    // TABLA_TRANS[estado][clase] = siguiente estado (SIN_TRANS = estado muerto).
    public static final int[][] TABLA_TRANS = new int[NUM_ESTADOS][NUM_CLASES];

    // Estados que producen un token al no poder avanzar (maximal munch).
    public static final boolean[] ES_ACEPTACION = new boolean[NUM_ESTADOS];

    static {
        // Inicializa todas las celdas de la tabla como estado muerto.
        for (int[] fila : TABLA_TRANS) Arrays.fill(fila, SIN_TRANS);

        // Transiciones desde Q0 (estado inicial)
        TABLA_TRANS[Q0][LETRA]    = Q_ID;
        TABLA_TRANS[Q0][DIGITO]   = Q_NUM;
        TABLA_TRANS[Q0][ESP]      = Q0;
        TABLA_TRANS[Q0][NL]       = Q0;
        TABLA_TRANS[Q0][MAS]      = Q0;
        TABLA_TRANS[Q0][MENOS]    = Q0;
        TABLA_TRANS[Q0][POR]      = Q0;
        TABLA_TRANS[Q0][DIV]      = Q_DIV;
        TABLA_TRANS[Q0][IGUAL]    = Q_EQ;
        TABLA_TRANS[Q0][MAYOR_]   = Q_GT;
        TABLA_TRANS[Q0][MENOR_]   = Q_LT;
        TABLA_TRANS[Q0][EXCL]     = Q_NOT;
        TABLA_TRANS[Q0][PUNTOCOMA]= Q0;
        TABLA_TRANS[Q0][PIZQ]     = Q0;
        TABLA_TRANS[Q0][PDER]     = Q0;
        TABLA_TRANS[Q0][COMA_]    = Q0;
        TABLA_TRANS[Q0][DOSPUNTOS]= Q0;
        TABLA_TRANS[Q0][LIZQ]     = Q0;
        TABLA_TRANS[Q0][LDER]     = Q0;

        TABLA_TRANS[Q_ID][LETRA]  = Q_ID;
        TABLA_TRANS[Q_ID][DIGITO] = Q_ID;
        ES_ACEPTACION[Q_ID] = true;

        TABLA_TRANS[Q_NUM][DIGITO] = Q_NUM;
        TABLA_TRANS[Q_NUM][PUNTO]  = Q_NUM_PUNTO;
        ES_ACEPTACION[Q_NUM] = true;

        // Un segundo '.' cae en SIN_TRANS (error léxico).
        TABLA_TRANS[Q_NUM_PUNTO][DIGITO] = Q_NUM_DEC;

        TABLA_TRANS[Q_NUM_DEC][DIGITO] = Q_NUM_DEC;
        ES_ACEPTACION[Q_NUM_DEC] = true;

        // Operadores compuestos (==, >=, <=, <>, !=); si no coinciden, retroceden al unario.
        TABLA_TRANS[Q_EQ][IGUAL]  = Q0;
        TABLA_TRANS[Q_GT][IGUAL]  = Q0;
        TABLA_TRANS[Q_LT][IGUAL]  = Q0;
        TABLA_TRANS[Q_LT][MAYOR_] = Q0;
        TABLA_TRANS[Q_NOT][IGUAL] = Q0;

        TABLA_TRANS[Q_DIV][DIV] = Q_COM_LINEA;
        TABLA_TRANS[Q_DIV][POR] = Q_COM_BLOQ;

        // Transiciones para comentarios de línea (//) y de bloque (/* ... */)
        for (int c = 0; c < NUM_CLASES; c++) {
            if (c != NL) TABLA_TRANS[Q_COM_LINEA][c] = Q_COM_LINEA;
        }
        TABLA_TRANS[Q_COM_LINEA][NL] = Q0;

        for (int c = 0; c < NUM_CLASES; c++) {
            if (c != POR) TABLA_TRANS[Q_COM_BLOQ][c] = Q_COM_BLOQ;
        }
        TABLA_TRANS[Q_COM_BLOQ][POR] = Q_COM_BLOQ_FIN;

        TABLA_TRANS[Q_COM_BLOQ_FIN][DIV] = Q0;
        TABLA_TRANS[Q_COM_BLOQ_FIN][POR] = Q_COM_BLOQ_FIN;
        for (int c = 0; c < NUM_CLASES; c++) {
            if (c != DIV && c != POR)
                TABLA_TRANS[Q_COM_BLOQ_FIN][c] = Q_COM_BLOQ;
        }
    }

    // Estado interno del lexer: código fuente, tokens, errores, rangos y cursor.
    String fuente;
    List<Token> tokens = new ArrayList<>();
    List<String> erroresLexicos = new ArrayList<>();
    List<int[]> rangosErrorLexico = new ArrayList<>();
    int actual = 0;
    int linea = 1;
    int columna = 1;

    /** Inicializa el analizador léxico con el código fuente a escanear. */
    public Lexer(String fuente) {
        this.fuente = fuente;
    }

    /** Devuelve los mensajes de error léxico detectados durante el escaneo. */
    public List<String> getErroresLexicos() {
        return erroresLexicos;
    }

    /** Devuelve los rangos {@code [inicio, fin)} de errores léxicos para subrayado en la interfaz. */
    public List<int[]> getRangosErrorLexico() {
        return rangosErrorLexico;
    }

    /** Asigna a un carácter su clase de columna para consultar {@link #TABLA_TRANS}. */
    int clasificar(char c) {
        if (Character.isLetter(c) || c == '_') return LETRA;
        if (Character.isDigit(c)) return DIGITO;
        return switch (c) {
            case '.' -> PUNTO;
            case ' ', '\t', '\r' -> ESP;
            case '\n' -> NL;
            case '+' -> MAS;
            case '-' -> MENOS;
            case '*' -> POR;
            case '/' -> DIV;
            case '=' -> IGUAL;
            case '>' -> MAYOR_;
            case '<' -> MENOR_;
            case '!' -> EXCL;
            case ';' -> PUNTOCOMA;
            case '(' -> PIZQ;
            case ')' -> PDER;
            case '{' -> LIZQ;
            case '}' -> LDER;
            case ',' -> COMA_;
            case ':' -> DOSPUNTOS;
            default -> OTRO;
        };
    }

    /** Ejecuta el AFD sobre el código fuente y devuelve la lista de {@link Token} terminada en {@code EOF}. */
    public List<Token> escanear() {
        // Ignora BOM UTF-8 inicial si existe y recorre la entrada con maximal munch
        if (actual == 0 && !fin() && ver() == '\uFEFF') {
            avanzar();
        }
        while (!fin()) {
            int inicio = actual;
            int inicioLinea = linea;
            int inicioColumna = columna;
            int estado = Q0;
            int ultimoAcept = -1;
            int posUltimaAcept = -1;

            // Avanza el AFD mientras existan transiciones válidas actualizando posición
            while (!fin()) {
                char c = ver();
                int clase = clasificar(c);
                int sigEstado = TABLA_TRANS[estado][clase];

                if (sigEstado == SIN_TRANS) break;

                avanzar();
                if (clase == NL) {
                    if (estado != Q_COM_LINEA) {
                        linea++;
                    }
                    columna = 1;
                } else {
                    columna++;
                }

                // Cierre de comentario o emisión de operador compuesto al volver a Q0
                if (sigEstado == Q0 && estado != Q0) {
                    if (estado == Q_COM_BLOQ_FIN && clase == DIV) {
                        inicio = actual;
                        break;
                    }
                    if (estado == Q_COM_LINEA && clase == NL) {
                        linea++;
                        columna = 1;
                        inicio = actual;
                        break;
                    }
                    String lexema = fuente.substring(inicio, actual);
                    emitirTokenCompuesto(estado, clase, lexema, inicioLinea, inicioColumna);
                    inicio = actual;
                    inicioColumna = columna;
                    ultimoAcept = -1;
                    posUltimaAcept = -1;
                    break;
                }

                estado = sigEstado;

                // Registra último estado de aceptación y emite tokens directos de 1 carácter
                if (ES_ACEPTACION[estado]) {
                    ultimoAcept = estado;
                    posUltimaAcept = actual;
                }

                if (estado == Q0 && actual - inicio == 1) {
                    String lexema = fuente.substring(inicio, actual);
                    int claseInicial = clasificar(lexema.charAt(0));
                    emitirTokenDirecto(claseInicial, lexema, inicioLinea, inicioColumna);
                    inicio = actual;
                    inicioColumna = columna;
                    ultimoAcept = -1;
                    posUltimaAcept = -1;
                    break;
                }
            }

            // Resuelve el lexema acumulado, retrocede a operador unario o reporta error léxico
            if (inicio == actual && !fin()) {
                char cActual = fuente.charAt(actual);
                int claseActual = clasificar(cActual);
                if (TABLA_TRANS[Q0][claseActual] == SIN_TRANS) {
                    erroresLexicos.add("Error lexico en linea " + inicioLinea
                        + ": Caracter '" + cActual + "' no pertenece al alfabeto del lenguaje");
                    rangosErrorLexico.add(new int[]{actual, actual + 1});
                    columna = inicioColumna + 1;
                    actual++;
                }
            } else if (ultimoAcept != -1) {
                String lexema = fuente.substring(inicio, posUltimaAcept);
                emitirToken(ultimoAcept, lexema, inicioLinea, inicioColumna);
                columna = inicioColumna + (posUltimaAcept - inicio);
                actual = posUltimaAcept;
            } else if (estado == Q_EQ || estado == Q_GT || estado == Q_LT
                    || estado == Q_NOT || estado == Q_DIV) {
                String lexema = fuente.substring(inicio, inicio + 1);
                emitirTokenUnario(estado, lexema, inicioLinea, inicioColumna);
                if (estado == Q_NOT) {
                    rangosErrorLexico.add(new int[]{inicio, inicio + 1});
                }
                columna = inicioColumna + 1;
                actual = inicio + 1;
            } else if (estado == Q_COM_LINEA) {
                // Comentario de línea cerrado por EOF
            } else if (estado == Q_COM_BLOQ || estado == Q_COM_BLOQ_FIN) {
                erroresLexicos.add("Error lexico en linea " + inicioLinea
                    + ": Comentario de bloque iniciado en linea " + inicioLinea + " no fue cerrado, se esperaba '*/'");
                rangosErrorLexico.add(new int[]{inicio, fuente.length()});
                actual = fuente.length();
            } else if (actual > inicio) {
                erroresLexicos.add("Error lexico en linea " + inicioLinea
                    + ": Secuencia no reconocida en el lenguaje: \"" + fuente.substring(inicio, actual) + "\"");
                if (inicio + 1 <= fuente.length()) {
                    rangosErrorLexico.add(new int[]{inicio, inicio + 1});
                }
                columna = inicioColumna + 1;
                actual = inicio + 1;
            }
        }

        tokens.add(new Token(TipoToken.EOF, "", linea));
        return tokens;
    }

    /** Clasifica un identificador, palabra reservada o número aceptado y agrega el {@link Token}. */
    void emitirToken(int estado, String lexema, int linea, int columna) {
        if (estado == Q_ID) {

            String lexemaLower = lexema.toLowerCase();
            switch (lexemaLower) {
                case "sensor"     -> agregar(TipoToken.SENSOR, lexema, linea, columna);
                case "umbral"     -> agregar(TipoToken.UMBRAL, lexema, linea, columna);
                case "si"         -> agregar(TipoToken.SI, lexema, linea, columna);
                case "entonces"   -> agregar(TipoToken.ENTONCES, lexema, linea, columna);
                case "sino"       -> agregar(TipoToken.SINO, lexema, linea, columna);
                case "defecto"    -> agregar(TipoToken.DEFECTO, lexema, linea, columna);
                case "actuador"   -> agregar(TipoToken.ACTUADOR, lexema, linea, columna);
                case "y"          -> agregar(TipoToken.Y, lexema, linea, columna);
                case "o"          -> agregar(TipoToken.O, lexema, linea, columna);
                case "no"         -> agregar(TipoToken.NO, lexema, linea, columna);
                case "muestreo"   -> agregar(TipoToken.MUESTREO, lexema, linea, columna);
                case "estado"     -> agregar(TipoToken.ESTADO, lexema, linea, columna);
                case "abs"        -> agregar(TipoToken.ABS, lexema, linea, columna);
                case "calcular"   -> agregar(TipoToken.CALCULAR, lexema, linea, columna);
                case "normal", "pico", "caida", "inestable" ->
                    agregar(TipoToken.ESTADO_SISTEMA, lexema, linea, columna);
                case "seno"       -> agregar(TipoToken.SENO, lexema, linea, columna);
                case "coseno"     -> agregar(TipoToken.COSENO, lexema, linea, columna);
                case "cuadrada"   -> agregar(TipoToken.CUADRADA, lexema, linea, columna);
                case "promedio"   -> agregar(TipoToken.PROMEDIO, lexema, linea, columna);
                case "maximo"     -> agregar(TipoToken.MAXIMO, lexema, linea, columna);
                case "suma"       -> agregar(TipoToken.SUMA, lexema, linea, columna);
                case "amplitud"   -> agregar(TipoToken.AMPLITUD, lexema, linea, columna);
                case "frecuencia" -> agregar(TipoToken.FRECUENCIA, lexema, linea, columna);
                case "ventana"    -> agregar(TipoToken.VENTANA, lexema, linea, columna);
                case "con"        -> agregar(TipoToken.CON, lexema, linea, columna);
                case "electrico"  -> agregar(TipoToken.ELECTRICO, lexema, linea, columna);
                case "termico"    -> agregar(TipoToken.TERMICO, lexema, linea, columna);
                case "luminico"   -> agregar(TipoToken.LUMINICO, lexema, linea, columna);
                case "mecanico"   -> agregar(TipoToken.MECANICO, lexema, linea, columna);
                case "quimico"    -> agregar(TipoToken.QUIMICO, lexema, linea, columna);
                case "hidraulico" -> agregar(TipoToken.HIDRAULICO, lexema, linea, columna);
                default -> agregar(TipoToken.ID, lexema, linea, columna);
            }
        } else if (estado == Q_NUM || estado == Q_NUM_DEC) {
            agregar(TipoToken.NUMERO, lexema, linea, columna);
        }
    }

    /** Emite el {@link Token} correspondiente a un símbolo simple de un carácter. */
    void emitirTokenDirecto(int clase, String lexema, int linea, int columna) {
        switch (clase) {
            case MAS  -> agregar(TipoToken.MAS, lexema, linea, columna);
            case MENOS-> agregar(TipoToken.MENOS, lexema, linea, columna);
            case POR  -> agregar(TipoToken.POR, lexema, linea, columna);
            case PUNTOCOMA -> agregar(TipoToken.PUNTO_COMA, lexema, linea, columna);
            case PIZQ -> agregar(TipoToken.PAREN_IZQ, lexema, linea, columna);
            case PDER -> agregar(TipoToken.PAREN_DER, lexema, linea, columna);
            case LIZQ -> agregar(TipoToken.LLAVE_IZQ, lexema, linea, columna);
            case LDER -> agregar(TipoToken.LLAVE_DER, lexema, linea, columna);
            case COMA_ -> agregar(TipoToken.COMA, lexema, linea, columna);
            case DOSPUNTOS -> agregar(TipoToken.DOS_PUNTOS, lexema, linea, columna);
            case ESP, NL -> {}
            default -> {}
        }
    }

    /** Emite el {@link Token} de un operador relacional de dos caracteres ({@code ==}, {@code >=}, {@code <=}, {@code <>}, {@code !=}). */
    void emitirTokenCompuesto(int estadoOrigen, int clase, String lexema, int linea, int columna) {
        if (estadoOrigen == Q_EQ && clase == IGUAL) {
            agregar(TipoToken.IGUAL_IGUAL, lexema, linea, columna);
        } else if (estadoOrigen == Q_GT && clase == IGUAL) {
            agregar(TipoToken.MAYOR_IGUAL, lexema, linea, columna);
        } else if (estadoOrigen == Q_LT) {
            if (clase == IGUAL) {
                agregar(TipoToken.MENOR_IGUAL, lexema, linea, columna);
            } else if (clase == MAYOR_) {
                agregar(TipoToken.DIFERENTE, lexema, linea, columna);
            }
        } else if (estadoOrigen == Q_NOT && clase == IGUAL) {
            agregar(TipoToken.DIFERENTE, lexema, linea, columna);
        }
    }

    /** Emite el {@link Token} de un operador de un carácter al retroceder o registra error por {@code !} aislado. */
    void emitirTokenUnario(int estado, String lexema, int linea, int columna) {
        switch (estado) {
            case Q_EQ  -> agregar(TipoToken.ASIGNACION, lexema, linea, columna);
            case Q_GT  -> agregar(TipoToken.MAYOR, lexema, linea, columna);
            case Q_LT  -> agregar(TipoToken.MENOR, lexema, linea, columna);
            case Q_DIV -> agregar(TipoToken.DIV, lexema, linea, columna);
            case Q_NOT -> erroresLexicos.add("Error lexico en linea " + linea
                + ": Se esperaba '=' despues de '!' para formar el operador '!='");
        }
    }

    /** Devuelve el carácter actual del código fuente sin avanzar el cursor. */
    char ver() {
        return fuente.charAt(actual);
    }

    /** Devuelve el carácter actual y avanza el cursor una posición. */
    char avanzar() {
        return fuente.charAt(actual++);
    }

    /** Indica si el cursor alcanzó el final del código fuente. */
    boolean fin() {
        return actual >= fuente.length();
    }

    /** Crea un {@link Token} y lo añade a la lista de salida. */
    void agregar(TipoToken tipo, String lexema, int linea, int columna) {
        tokens.add(new Token(tipo, lexema, linea, columna));
    }
}
