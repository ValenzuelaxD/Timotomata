package timotomata.parser;

import java.util.*;
import timotomata.lexer.TipoToken;

/**
 * Gramática formal LL(1) del lenguaje Timotomata: no terminales, producciones,
 * conjuntos FIRST/FOLLOW y tabla de parsing predictivo.
 * Usada por {@link Parser} para guiar el análisis sintáctico y por {@link DumpTablas} para documentación.
 */
public class Gramatica {

    // Identificadores numéricos de los no terminales de la gramática.
    public static final int
        PROGRAMA      = 0,
        SENTENCIA     = 1,
        VALOR_UMBRAL  = 2,
        CONDICION     = 3,
        EXPRESION     = 4,
        EXPRESION_SIG = 5,
        TERMINO       = 6,
        TERMINO_SIG   = 7,
        FACTOR        = 8,
        OP_REL        = 9,
        TIPO_OP       = 10,
        LISTA_PARAMS  = 11,
        PARAM         = 12,
        LISTA_PARAMS_SIG = 13,
        TIPO_MAGNITUD = 14,
        CALCULAR_CUERPO = 15,
        NEGACION      = 16,
        COMPARACION   = 17,
        CONDICION_SIG = 18,
        CONECTOR      = 19,
        RAMA_SI_SINO  = 20,
        BLOQUE        = 21,
        LISTA_BLOQUE  = 22,
        SENT_BLOQUE   = 23,
        CUERPO_SI     = 24,
        RAMA_SINO_BLOQUE = 25,
        CONTINUA_SINO = 26;

    public static final int NUM_NT = 27;

    // Nombres legibles de los no terminales indexados por su identificador.
    public static final String[] NOMBRES_NT = {
        "PROGRAMA", "SENTENCIA", "VALOR_UMBRAL",
        "CONDICION", "EXPRESION", "EXPRESION_SIG",
        "TERMINO", "TERMINO_SIG", "FACTOR", "OP_REL",
        "TIPO_OP", "LISTA_PARAMS", "PARAM", "LISTA_PARAMS_SIG",
        "TIPO_MAGNITUD", "CALCULAR_CUERPO",
        "NEGACION", "COMPARACION", "CONDICION_SIG", "CONECTOR", "RAMA_SI_SINO",
        "BLOQUE", "LISTA_BLOQUE", "SENT_BLOQUE", "CUERPO_SI",
        "RAMA_SINO_BLOQUE", "CONTINUA_SINO"
    };

    // Identificadores numéricos de las producciones de la gramática.
    public static final int
        P_PROGRAMA_REC    = 0,
        P_PROGRAMA_EPS    = 1,
        P_SENT_SENSOR     = 2,
        P_SENT_UMBRAL     = 3,
        P_SENT_SI         = 4,
        P_SENT_CALCULAR   = 5,
        P_VALOR_NEG       = 6,
        P_VALOR_POS       = 7,
        P_COMP             = 8,
        P_EXPR            = 9,
        P_EXPR_SIG_MAS    = 10,
        P_EXPR_SIG_MENOS  = 11,
        P_EXPR_SIG_EPS    = 12,
        P_TERM            = 13,
        P_TERM_SIG_POR    = 14,
        P_TERM_SIG_DIV    = 15,
        P_TERM_SIG_EPS    = 16,
        P_FACT_NUM        = 17,
        P_FACT_ID         = 18,
        P_FACT_ABS        = 19,
        P_FACT_MENOS      = 20,
        P_OP_MAYOR        = 21,
        P_OP_MENOR        = 22,
        P_OP_IGUAL        = 23,
        P_OP_MAYIG        = 24,
        P_OP_MENIG        = 25,
        P_OP_DIF          = 26,
        P_TIPO_SENO       = 27,
        P_TIPO_COSENO     = 28,
        P_TIPO_CUADRADA   = 29,
        P_TIPO_PROMEDIO   = 30,
        P_TIPO_MAXIMO     = 31,
        P_TIPO_SUMA       = 32,
        P_PARAMS_PARAM    = 33,
        P_PARAMS_EPS      = 34,
        P_PARAMS_SIG_COMA = 35,
        P_PARAMS_SIG_EPS  = 36,
        P_PARAM_AMPL      = 37,
        P_PARAM_FREC      = 38,
        P_PARAM_VENT      = 39,
        P_PARAM_CON       = 40,
        P_TIPO_ELECTRICO  = 41,
        P_TIPO_TERMICO    = 42,
        P_TIPO_LUMINICO   = 43,
        P_TIPO_MECANICO   = 44,
        P_TIPO_QUIMICO    = 45,
        P_TIPO_HIDRAULICO = 46,
        P_SENT_ESTADO     = 47,
        P_SENT_MUESTREO   = 48,
        P_SENT_DEFECTO    = 49,
        P_FACT_PAREN      = 50,
        P_NEG_NO          = 51,
        P_NEG_EPS         = 52,
        P_COND_SIG_CON    = 53,
        P_COND_SIG_EPS    = 54,
        P_CON_Y           = 55,
        P_CON_O           = 56,
        P_RAMA_SINO       = 57,
        P_RAMA_EPS        = 58,
        P_FACT_ESTADO     = 59,
        P_FACT_LITERAL    = 60,
        P_COND            = 61,
        P_CALC_OP_EXPR    = 62,
        P_CALC_EXPR_EXPR  = 63,
        P_SENT_ACTUADOR   = 64,
        P_SENT_ASIG_ACT   = 65,
        P_BLOQUE          = 66,
        P_LISTA_BLQ_REC   = 67,
        P_LISTA_BLQ_EPS   = 68,
        P_SB_CALCULAR     = 69,
        P_SB_ESTADO       = 70,
        P_SB_ASIG_ACT     = 71,
        P_SB_SI           = 72,
        P_CUERPO_SI_BLQ   = 73,
        P_CUERPO_SI_CORTO = 74,
        P_RAMA_SINO_BLQ   = 75,
        P_RAMA_SINO_EPS   = 76,
        P_CONT_SINO_SI    = 77,
        P_CONT_SINO_BLQ   = 78;

    public static final int NUM_PROD = 79;

    // Codificación de símbolos: terminal >= 0 (ordinal de TipoToken); no terminal < 0 (-(id + 1)).
    /** Codifica un {@link TipoToken} terminal como entero no negativo. */
    static int T(TipoToken t) { return t.ordinal(); }
    /** Codifica un identificador de no terminal como entero negativo. */
    static int NT(int nt)     { return -(nt + 1); }
    /** Indica si un símbolo codificado corresponde a un terminal. */
    static boolean esTerminal(int sym)   { return sym >= 0; }
    /** Decodifica el índice de un no terminal a partir de su representación negativa. */
    static int idNoTerminal(int sym)     { return -sym - 1; }

    // Cada fila es { cabeza_nt, sym1, sym2, ... }; longitud 1 representa ε.
    public static final int[][] PRODUCCIONES = {
        /*  0 */ { NT(PROGRAMA),     NT(SENTENCIA), NT(PROGRAMA) },
        /*  1 */ { NT(PROGRAMA) },                                    // ε

        /*  2 */ { NT(SENTENCIA),    T(TipoToken.SENSOR),       T(TipoToken.ID),
                                       T(TipoToken.DOS_PUNTOS), NT(TIPO_MAGNITUD),
                                       T(TipoToken.PUNTO_COMA) },
        /*  3 */ { NT(SENTENCIA),    T(TipoToken.UMBRAL),       T(TipoToken.ID),
                                       T(TipoToken.DOS_PUNTOS), NT(TIPO_MAGNITUD),
                                       T(TipoToken.ASIGNACION),  NT(VALOR_UMBRAL),
                                       T(TipoToken.PUNTO_COMA) },
        /*  4 */ { NT(SENTENCIA),    T(TipoToken.SI),           NT(CONDICION),
                                       T(TipoToken.ENTONCES),    NT(CUERPO_SI) },
        /*  5 */ { NT(SENTENCIA),    T(TipoToken.CALCULAR),     T(TipoToken.PAREN_IZQ),
                                       NT(CALCULAR_CUERPO),
                                       T(TipoToken.PAREN_DER),   T(TipoToken.PUNTO_COMA) },

        /*  6 */ { NT(VALOR_UMBRAL), T(TipoToken.MENOS),       T(TipoToken.NUMERO) },
        /*  7 */ { NT(VALOR_UMBRAL), T(TipoToken.NUMERO) },

        /*  8 */ { NT(COMPARACION),  NT(EXPRESION), NT(OP_REL), NT(EXPRESION) },

        /*  9 */ { NT(EXPRESION),    NT(TERMINO), NT(EXPRESION_SIG) },
        /* 10 */ { NT(EXPRESION_SIG), T(TipoToken.MAS),         NT(TERMINO),
                                       NT(EXPRESION_SIG) },
        /* 11 */ { NT(EXPRESION_SIG), T(TipoToken.MENOS),       NT(TERMINO),
                                       NT(EXPRESION_SIG) },
        /* 12 */ { NT(EXPRESION_SIG) },                              // ε

        /* 13 */ { NT(TERMINO),      NT(FACTOR), NT(TERMINO_SIG) },
        /* 14 */ { NT(TERMINO_SIG),  T(TipoToken.POR),          NT(FACTOR),
                                       NT(TERMINO_SIG) },
        /* 15 */ { NT(TERMINO_SIG),  T(TipoToken.DIV),          NT(FACTOR),
                                       NT(TERMINO_SIG) },
        /* 16 */ { NT(TERMINO_SIG) },                               // ε

        /* 17 */ { NT(FACTOR),       T(TipoToken.NUMERO) },
        /* 18 */ { NT(FACTOR),       T(TipoToken.ID) },
        /* 19 */ { NT(FACTOR),       T(TipoToken.ABS),          T(TipoToken.PAREN_IZQ),
                                       NT(EXPRESION),            T(TipoToken.PAREN_DER) },
        /* 20 */ { NT(FACTOR),       T(TipoToken.MENOS),        NT(FACTOR) },

        /* 21 */ { NT(OP_REL),       T(TipoToken.MAYOR) },
        /* 22 */ { NT(OP_REL),       T(TipoToken.MENOR) },
        /* 23 */ { NT(OP_REL),       T(TipoToken.IGUAL_IGUAL) },
        /* 24 */ { NT(OP_REL),       T(TipoToken.MAYOR_IGUAL) },
        /* 25 */ { NT(OP_REL),       T(TipoToken.MENOR_IGUAL) },
        /* 26 */ { NT(OP_REL),       T(TipoToken.DIFERENTE) },

        /* 27 */ { NT(TIPO_OP),      T(TipoToken.SENO),        T(TipoToken.PAREN_IZQ),
                                       NT(LISTA_PARAMS),         T(TipoToken.PAREN_DER) },
        /* 28 */ { NT(TIPO_OP),      T(TipoToken.COSENO),      T(TipoToken.PAREN_IZQ),
                                       NT(LISTA_PARAMS),         T(TipoToken.PAREN_DER) },
        /* 29 */ { NT(TIPO_OP),      T(TipoToken.CUADRADA),    T(TipoToken.PAREN_IZQ),
                                       NT(LISTA_PARAMS),         T(TipoToken.PAREN_DER) },
        /* 30 */ { NT(TIPO_OP),      T(TipoToken.PROMEDIO),    T(TipoToken.PAREN_IZQ),
                                       NT(LISTA_PARAMS),         T(TipoToken.PAREN_DER) },
        /* 31 */ { NT(TIPO_OP),      T(TipoToken.MAXIMO),      T(TipoToken.PAREN_IZQ),
                                       NT(LISTA_PARAMS),         T(TipoToken.PAREN_DER) },
        /* 32 */ { NT(TIPO_OP),      T(TipoToken.SUMA),        T(TipoToken.PAREN_IZQ),
                                       NT(LISTA_PARAMS),         T(TipoToken.PAREN_DER) },

        /* 33 */ { NT(LISTA_PARAMS), NT(PARAM),                NT(LISTA_PARAMS_SIG) },
        /* 34 */ { NT(LISTA_PARAMS) },                               // ε

        /* 35 */ { NT(LISTA_PARAMS_SIG), T(TipoToken.COMA),    NT(PARAM),
                                       NT(LISTA_PARAMS_SIG) },
        /* 36 */ { NT(LISTA_PARAMS_SIG) },                          // ε

        /* 37 */ { NT(PARAM),        T(TipoToken.AMPLITUD),    T(TipoToken.ASIGNACION),
                                       T(TipoToken.NUMERO) },
        /* 38 */ { NT(PARAM),        T(TipoToken.FRECUENCIA),  T(TipoToken.ASIGNACION),
                                       T(TipoToken.NUMERO) },
        /* 39 */ { NT(PARAM),        T(TipoToken.VENTANA),     T(TipoToken.ASIGNACION),
                                       T(TipoToken.NUMERO) },
        /* 40 */ { NT(PARAM),        T(TipoToken.CON),         T(TipoToken.ASIGNACION),
                                       T(TipoToken.ID) },

        /* 41 */ { NT(TIPO_MAGNITUD), T(TipoToken.ELECTRICO) },
        /* 42 */ { NT(TIPO_MAGNITUD), T(TipoToken.TERMICO) },
        /* 43 */ { NT(TIPO_MAGNITUD), T(TipoToken.LUMINICO) },
        /* 44 */ { NT(TIPO_MAGNITUD), T(TipoToken.MECANICO) },
        /* 45 */ { NT(TIPO_MAGNITUD), T(TipoToken.QUIMICO) },
        /* 46 */ { NT(TIPO_MAGNITUD), T(TipoToken.HIDRAULICO) },
        /* 47 */ { NT(SENTENCIA),    T(TipoToken.ESTADO),      T(TipoToken.ASIGNACION),
                                       T(TipoToken.ESTADO_SISTEMA), T(TipoToken.PUNTO_COMA) },
        /* 48 */ { NT(SENTENCIA),    T(TipoToken.MUESTREO),    T(TipoToken.ASIGNACION),
                                       T(TipoToken.NUMERO),        T(TipoToken.PUNTO_COMA) },
        /* 49 */ { NT(SENTENCIA),    T(TipoToken.DEFECTO),     T(TipoToken.ASIGNACION),
                                       T(TipoToken.ESTADO_SISTEMA), T(TipoToken.PUNTO_COMA) },

        /* 50 */ { NT(FACTOR),       T(TipoToken.PAREN_IZQ),  NT(EXPRESION),
                                       T(TipoToken.PAREN_DER) },

        // Capa booleana: NO aplica solo a la comparación inmediata.
        /* 51 */ { NT(NEGACION),      T(TipoToken.NO), NT(NEGACION) },
        /* 52 */ { NT(NEGACION) },                                  // ε

        /* 53 */ { NT(CONDICION_SIG), NT(CONECTOR),    NT(NEGACION),
                                       NT(COMPARACION), NT(CONDICION_SIG) },
        /* 54 */ { NT(CONDICION_SIG) },                              // ε

        /* 55 */ { NT(CONECTOR),      T(TipoToken.Y) },
        /* 56 */ { NT(CONECTOR),      T(TipoToken.O) },

        /* 57 */ { NT(RAMA_SI_SINO),  T(TipoToken.SINO),        T(TipoToken.ESTADO),
                                       T(TipoToken.ASIGNACION), T(TipoToken.ESTADO_SISTEMA) },
        /* 58 */ { NT(RAMA_SI_SINO) },                              // ε

        /* 59 */ { NT(FACTOR),       T(TipoToken.ESTADO) },
        /* 60 */ { NT(FACTOR),       T(TipoToken.ESTADO_SISTEMA) },

        /* 61 */ { NT(CONDICION),    NT(NEGACION), NT(COMPARACION),
                                       NT(CONDICION_SIG) },

        // El canal de entrada va como parámetro CON= dentro de TIPO_OP para mantener LL(1).
        /* 62 */ { NT(CALCULAR_CUERPO), NT(TIPO_OP),   T(TipoToken.COMA),
                                       T(TipoToken.ID) },
        /* 63 */ { NT(CALCULAR_CUERPO), NT(EXPRESION), T(TipoToken.COMA),
                                       T(TipoToken.ID) },

        /* 64 */ { NT(SENTENCIA),      T(TipoToken.ACTUADOR),   T(TipoToken.ID),
                                       T(TipoToken.PUNTO_COMA) },
        /* 65 */ { NT(SENTENCIA),      T(TipoToken.ID),         T(TipoToken.ASIGNACION),
                                       NT(EXPRESION),           T(TipoToken.PUNTO_COMA) },

        /* 66 */ { NT(BLOQUE),         T(TipoToken.LLAVE_IZQ),  NT(LISTA_BLOQUE),
                                       T(TipoToken.LLAVE_DER) },
        /* 67 */ { NT(LISTA_BLOQUE),   NT(SENT_BLOQUE),         NT(LISTA_BLOQUE) },
        /* 68 */ { NT(LISTA_BLOQUE) },                               // ε

        /* 69 */ { NT(SENT_BLOQUE),    T(TipoToken.CALCULAR),   T(TipoToken.PAREN_IZQ),
                                       NT(CALCULAR_CUERPO),     T(TipoToken.PAREN_DER),
                                       T(TipoToken.PUNTO_COMA) },
        /* 70 */ { NT(SENT_BLOQUE),    T(TipoToken.ESTADO),     T(TipoToken.ASIGNACION),
                                       T(TipoToken.ESTADO_SISTEMA), T(TipoToken.PUNTO_COMA) },
        /* 71 */ { NT(SENT_BLOQUE),    T(TipoToken.ID),         T(TipoToken.ASIGNACION),
                                       NT(EXPRESION),           T(TipoToken.PUNTO_COMA) },
        /* 72 */ { NT(SENT_BLOQUE),    T(TipoToken.SI),         NT(CONDICION),
                                       T(TipoToken.ENTONCES),   NT(CUERPO_SI) },

        /* 73 */ { NT(CUERPO_SI),      NT(BLOQUE),              NT(RAMA_SINO_BLOQUE) },
        /* 74 */ { NT(CUERPO_SI),      T(TipoToken.ESTADO),     T(TipoToken.ASIGNACION),
                                       T(TipoToken.ESTADO_SISTEMA), NT(RAMA_SI_SINO),
                                       T(TipoToken.PUNTO_COMA) },

        /* 75 */ { NT(RAMA_SINO_BLOQUE), T(TipoToken.SINO),     NT(CONTINUA_SINO) },
        /* 76 */ { NT(RAMA_SINO_BLOQUE) },                           // ε

        /* 77 */ { NT(CONTINUA_SINO),  T(TipoToken.SI),         NT(CONDICION),
                                       T(TipoToken.ENTONCES),   NT(CUERPO_SI) },
        /* 78 */ { NT(CONTINUA_SINO),  NT(BLOQUE) },
    };

    // Conjuntos FIRST, anulabilidad, FOLLOW, tabla predictiva LL(1) y conflictos.
    public static final BitSet[] FIRST = new BitSet[NUM_NT];
    public static final boolean[] FIRST_EPS = new boolean[NUM_NT];
    public static final BitSet[] FOLLOW = new BitSet[NUM_NT];
    public static final int[][] TABLA = new int[NUM_NT][TipoToken.values().length];
    private static final List<String> CONFLICTOS = new ArrayList<>();

    static {
        for (int i = 0; i < NUM_NT; i++) {
            FIRST[i] = new BitSet();
            FOLLOW[i] = new BitSet();
            Arrays.fill(TABLA[i], -1);
        }
        calcularFIRST();
        calcularFOLLOW();
        construirTabla();
    }

    /** Calcula por punto fijo los conjuntos FIRST y la anulabilidad ({@link #FIRST_EPS}) de cada no terminal. */
    static void calcularFIRST() {
        boolean cambios;
        do {
            cambios = false;
            // Evalúa cada producción propagando terminales y FIRST de no terminales anulables
            for (int[] prod : PRODUCCIONES) {
                int cabeza = idNoTerminal(prod[0]);
                boolean todoEpsilon = true;

                for (int i = 1; i < prod.length; i++) {
                    int sym = prod[i];
                    if (esTerminal(sym)) {
                        if (!FIRST[cabeza].get(sym)) {
                            FIRST[cabeza].set(sym);
                            cambios = true;
                        }
                        todoEpsilon = false;
                        break;
                    } else {
                        int nt = idNoTerminal(sym);
                        for (int t = FIRST[nt].nextSetBit(0); t >= 0;
                                t = FIRST[nt].nextSetBit(t + 1)) {
                            if (!FIRST[cabeza].get(t)) {
                                FIRST[cabeza].set(t);
                                cambios = true;
                            }
                        }
                        if (!FIRST_EPS[nt]) {
                            todoEpsilon = false;
                            break;
                        }
                    }
                }

                // Marca la cabeza como anulable si todo el cuerpo deriva en ε
                if (todoEpsilon && !FIRST_EPS[cabeza]) {
                    FIRST_EPS[cabeza] = true;
                    cambios = true;
                }
            }
        } while (cambios);
    }

    /** Calcula por punto fijo los conjuntos FOLLOW propagando FIRST(beta) y FOLLOW de la cabeza. */
    static void calcularFOLLOW() {
        FOLLOW[PROGRAMA].set(TipoToken.EOF.ordinal());

        boolean cambios;
        do {
            cambios = false;
            for (int[] prod : PRODUCCIONES) {
                int cabeza = idNoTerminal(prod[0]);

                for (int i = 1; i < prod.length; i++) {
                    int sym = prod[i];
                    if (esNoTerminal(sym)) {
                        int nt = idNoTerminal(sym);

                        // Calcula FIRST del sufijo beta posterior al no terminal
                        BitSet firstBeta = new BitSet();
                        boolean betaEpsilon = true;
                        for (int j = i + 1; j < prod.length; j++) {
                            int s = prod[j];
                            if (esTerminal(s)) {
                                firstBeta.set(s);
                                betaEpsilon = false;
                                break;
                            } else {
                                int snt = idNoTerminal(s);
                                for (int t = FIRST[snt].nextSetBit(0); t >= 0;
                                        t = FIRST[snt].nextSetBit(t + 1)) {
                                    firstBeta.set(t);
                                }
                                if (!FIRST_EPS[snt]) {
                                    betaEpsilon = false;
                                    break;
                                }
                            }
                        }

                        // Propaga FIRST(beta) y, si beta es anulable, FOLLOW(cabeza) hacia FOLLOW(nt)
                        for (int t = firstBeta.nextSetBit(0); t >= 0;
                                t = firstBeta.nextSetBit(t + 1)) {
                            if (!FOLLOW[nt].get(t)) {
                                FOLLOW[nt].set(t);
                                cambios = true;
                            }
                        }

                        if (betaEpsilon) {
                            for (int t = FOLLOW[cabeza].nextSetBit(0); t >= 0;
                                    t = FOLLOW[cabeza].nextSetBit(t + 1)) {
                                if (!FOLLOW[nt].get(t)) {
                                    FOLLOW[nt].set(t);
                                    cambios = true;
                                }
                            }
                        }
                    }
                }
            }
        } while (cambios);
    }

    /** Rellena la tabla predictiva LL(1) ({@link #TABLA}) usando FIRST y FOLLOW para {@link Parser}. */
    static void construirTabla() {
        for (int p = 0; p < PRODUCCIONES.length; p++) {
            int[] prod = PRODUCCIONES[p];
            int cabeza = idNoTerminal(prod[0]);

            // Calcula FIRST del cuerpo de la producción y si es anulable
            BitSet firstCuerpo = new BitSet();
            boolean cuerpoEpsilon = true;
            for (int i = 1; i < prod.length; i++) {
                int sym = prod[i];
                if (esTerminal(sym)) {
                    firstCuerpo.set(sym);
                    cuerpoEpsilon = false;
                    break;
                } else {
                    int nt = idNoTerminal(sym);
                    for (int t = FIRST[nt].nextSetBit(0); t >= 0;
                            t = FIRST[nt].nextSetBit(t + 1)) {
                        firstCuerpo.set(t);
                    }
                    if (!FIRST_EPS[nt]) {
                        cuerpoEpsilon = false;
                        break;
                    }
                }
            }

            // Anota la producción en FIRST(cuerpo) y, si deriva en ε, en FOLLOW(cabeza)
            for (int t = firstCuerpo.nextSetBit(0); t >= 0;
                    t = firstCuerpo.nextSetBit(t + 1)) {
                anotar(cabeza, t, p);
            }

            if (cuerpoEpsilon) {
                for (int t = FOLLOW[cabeza].nextSetBit(0); t >= 0;
                        t = FOLLOW[cabeza].nextSetBit(t + 1)) {
                    anotar(cabeza, t, p);
                }
            }
        }
    }

    /** Reserva una celda de la tabla y registra el conflicto si ya estaba tomada. */
    private static void anotar(int noTerminal, int token, int prod) {
        int previa = TABLA[noTerminal][token];
        if (previa != -1 && previa != prod) {
            CONFLICTOS.add(NOMBRES_NT[noTerminal] + " con "
                + TipoToken.values()[token] + ": las producciones "
                + (previa + 1) + " y " + (prod + 1)
                + " empiezan con el mismo token; no alcanza un simbolo de anticipo"
                + " para decidir entre las dos.");
        }
        TABLA[noTerminal][token] = prod;
    }

    /** Conflictos LL(1) detectados al construir la tabla (debe estar vacío). */
    public static List<String> conflictos() {
        return Collections.unmodifiableList(CONFLICTOS);
    }

    /** Consulta en {@link #TABLA} la producción LL(1) para un no terminal y token de anticipo. */
    public static int obtenerProduccion(int noTerminal, TipoToken lookahead) {
        return TABLA[noTerminal][lookahead.ordinal()];
    }

    /** Formatea una producción como cadena legible ({@code CABEZA → cuerpo}). */
    public static String nombreProduccion(int prodId) {
        if (prodId < 0 || prodId >= PRODUCCIONES.length) return "???";
        int[] prod = PRODUCCIONES[prodId];
        StringBuilder sb = new StringBuilder(NOMBRES_NT[idNoTerminal(prod[0])] + " →");
        if (prod.length == 1) {
            sb.append(" ε");
        } else {
            for (int i = 1; i < prod.length; i++) {
                int sym = prod[i];
                if (esTerminal(sym)) {
                    sb.append(" ").append(TipoToken.values()[sym]);
                } else {
                    sb.append(" ").append(NOMBRES_NT[idNoTerminal(sym)]);
                }
            }
        }
        return sb.toString();
    }

    /** Indica si un símbolo codificado corresponde a un no terminal. */
    static boolean esNoTerminal(int sym) { return sym < 0; }
}
