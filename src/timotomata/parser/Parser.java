package timotomata.parser;

import java.util.*;
import timotomata.lexer.Token;
import timotomata.lexer.TipoToken;
import timotomata.parser.ast.*;
import timotomata.semantic.TipoSensor;


/**
 * Analizador sintáctico predictivo LL(1) con recuperación de errores en modo pánico.
 * Consume los {@link Token} producidos por {@link timotomata.lexer.Lexer} usando
 * {@link Gramatica} para construir el AST ({@link Programa}) y el árbol de derivación ({@link NodoDerivacion}).
 */
public class Parser {
    // Flujo de tokens de entrada y posición actual del cursor.
    private List<Token> tokens;
    private int actual = 0;

    // Estado interno del análisis: último token, programa AST y valor semántico.
    private Token ultimoConsumido = null;
    private Programa programa;
    private Object ultimoValorSemantico;

    // Salidas públicas del análisis: árbol de derivación y lista de errores.
    public NodoDerivacion arbolDerivacion;
    public List<String> erroresSintacticos = new ArrayList<>();

    /** Devuelve la lista de errores sintácticos registrados durante el análisis. */
    public List<String> getErroresSintacticos() { return erroresSintacticos; }

    /** Inicializa el parser con la lista de {@link Token} producida por {@link timotomata.lexer.Lexer}. */
    public Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    /** Ejecuta el análisis sintáctico LL(1), construye {@link #arbolDerivacion} y devuelve el {@link Programa}. */
    public Programa parsear() {
        programa = new Programa();
        erroresSintacticos.clear();
        NodoDerivacion raiz = new NodoDerivacion("PROGRAMA");
        try {
            programa(raiz);
        } catch (RuntimeException e) {
            erroresSintacticos.add(e.getMessage());
        }
        arbolDerivacion = raiz;
        return programa;
    }

    /** Crea un nodo hoja de {@link NodoDerivacion} a partir de un {@link Token} consumido. */
    private NodoDerivacion t(Token token) {
        return new NodoDerivacion(token.tipo.name() + "(" + token.lexema + ")");
    }

    /** Parsea el no terminal {@code PROGRAMA} de {@link Gramatica} con recuperación en modo pánico. */
    private void programa(NodoDerivacion nodo) {
        while (actual < tokens.size()) {
            int prod = Gramatica.obtenerProduccion(Gramatica.PROGRAMA, ver().tipo);
            if (prod == Gramatica.P_PROGRAMA_EPS) {
                return;
            }
            if (prod == -1) {
                erroresSintacticos.add("Error sintactico en linea " + ver().linea
                    + ": Token inesperado" + contexto());
                avanzar();
                sincronizar();
                continue;
            }

            // Parsea la siguiente sentencia y recupera en modo pánico si falla
            NodoDerivacion nSent = new NodoDerivacion("SENTENCIA");
            try {
                sentencia(nSent);
                nodo.agregarHijo(nSent);
            } catch (RuntimeException e) {
                erroresSintacticos.add(e.getMessage());
                sincronizar();
            }
        }
    }

    /** Recupera de un error en modo pánico avanzando hasta {@code ;} o el inicio de otra sentencia. */
    private void sincronizar() {
        while (actual < tokens.size()) {
            TipoToken t = tokens.get(actual).tipo;
            if (t == TipoToken.PUNTO_COMA) {
                avanzar();
                return;
            }
            if (t == TipoToken.SENSOR || t == TipoToken.UMBRAL
                || t == TipoToken.SI || t == TipoToken.CALCULAR
                || t == TipoToken.ESTADO || t == TipoToken.MUESTREO
                || t == TipoToken.DEFECTO || t == TipoToken.ACTUADOR
                || t == TipoToken.LLAVE_DER || t == TipoToken.EOF) {
                return;
            }
            avanzar();
        }
    }

    /** Parsea una {@code SENTENCIA} de nivel raíz según {@link Gramatica} y actualiza {@link Programa}. */
    private void sentencia(NodoDerivacion nodo) {
        int prod = Gramatica.obtenerProduccion(Gramatica.SENTENCIA, ver().tipo);
        if (prod == -1) {
            throw error("Se esperaba SENSOR, UMBRAL, ACTUADOR, SI, CALCULAR, ESTADO, DEFECTO, MUESTREO o asignacion" + contexto());
        }

        switch (prod) {
            // Declaraciones de sensor y umbral con tipo físico
            case Gramatica.P_SENT_SENSOR: {
                Token t1 = consumir(TipoToken.SENSOR, "Se esperaba SENSOR");
                Token t2 = consumir(TipoToken.ID, "Se esperaba el nombre del sensor");
                Token t3 = consumir(TipoToken.DOS_PUNTOS, "Se esperaba : y el tipo del sensor");
                Token t4 = consumirTipoMagnitud("Se esperaba un tipo de sensor valido");
                Token t5 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");

                TipoSensor tipo = TipoSensor.deLexema(t4.lexema);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                nodo.agregarHijo(t(t4));
                nodo.agregarHijo(t(t5));

                programa.sensores.add(t2.lexema);
                programa.sensoresDeclarados.add(new Sensor(t2.lexema, tipo, t1.linea));
                programa.simbolos.declararSensor(t2.lexema, tipo, t1.linea);
                break;
            }
            case Gramatica.P_SENT_UMBRAL: {
                Token t1 = consumir(TipoToken.UMBRAL, "Se esperaba UMBRAL");
                Token t2 = consumir(TipoToken.ID, "Se esperaba el nombre del umbral");
                Token t6 = consumir(TipoToken.DOS_PUNTOS, "Se esperaba : y el tipo del umbral");
                Token t7 = consumirTipoMagnitud("Se esperaba un tipo de sensor valido");
                Token t3 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                NodoDerivacion nVal = valorUmbral();
                Token t5 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
                TipoSensor tipoU = TipoSensor.deLexema(t7.lexema);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t6));
                nodo.agregarHijo(t(t7));
                nodo.agregarHijo(t(t3));
                nodo.agregarHijo(nVal);
                nodo.agregarHijo(t(t5));
                programa.umbrales.put(t2.lexema, (double) ultimoValorSemantico);
                programa.simbolos.declararUmbral(t2.lexema, tipoU,
                    (double) ultimoValorSemantico, t1.linea);
                break;
            }
            // Sentencias ejecutables de control y cálculo
            case Gramatica.P_SENT_SI: {
                Token t1 = consumir(TipoToken.SI, "Se esperaba SI");
                nodo.agregarHijo(t(t1));
                NodoDerivacion nCond = condicion();
                nodo.agregarHijo(nCond);
                Condicion cond = (Condicion) ultimoValorSemantico;
                Token t3 = consumir(TipoToken.ENTONCES, "Se esperaba ENTONCES");
                nodo.agregarHijo(t(t3));

                Sentencia s = cuerpoSi(nodo, cond, t1.linea);
                if (s instanceof Regla r) {
                    programa.reglas.add(r);
                }
                programa.sentencias.add(s);
                break;
            }
            case Gramatica.P_SENT_CALCULAR: {
                Calculo calculo = parsearCalculo(nodo);
                programa.calculos.add(calculo);
                programa.sentencias.add(calculo);
                break;
            }
            // Configuración global de estado inicial, por defecto y muestreo
            case Gramatica.P_SENT_ESTADO: {
                Token t1 = consumir(TipoToken.ESTADO, "Se esperaba ESTADO");
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.ESTADO_SISTEMA,
                    "Se esperaba NORMAL, PICO, CAIDA o INESTABLE");
                Token t4 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                nodo.agregarHijo(t(t4));
                programa.estadoInicial = t3.lexema.toLowerCase();
                programa.lineaEstadoInicial = t1.linea;
                break;
            }
            case Gramatica.P_SENT_DEFECTO: {
                Token t1 = consumir(TipoToken.DEFECTO, "Se esperaba DEFECTO");
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.ESTADO_SISTEMA,
                    "Se esperaba NORMAL, PICO, CAIDA o INESTABLE");
                Token t4 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                nodo.agregarHijo(t(t4));
                programa.estadoPorDefecto = t3.lexema.toLowerCase();
                programa.lineaEstadoPorDefecto = t1.linea;
                break;
            }
            case Gramatica.P_SENT_MUESTREO: {
                Token t1 = consumir(TipoToken.MUESTREO, "Se esperaba MUESTREO");
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.NUMERO,
                    "Se esperaba un numero de segundos por muestreo");
                Token t4 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                nodo.agregarHijo(t(t4));
                programa.muestreo = Double.parseDouble(t3.lexema);
                programa.lineaMuestreo = t1.linea;
                break;
            }
            // Declaración y asignación de actuadores
            case Gramatica.P_SENT_ACTUADOR: {
                Token t1 = consumir(TipoToken.ACTUADOR, "Se esperaba ACTUADOR");
                Token t2 = consumir(TipoToken.ID, "Se esperaba el nombre del actuador");
                Token t3 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                programa.actuadores.add(t2.lexema);
                programa.simbolos.declararActuador(t2.lexema, t1.linea);
                break;
            }
            case Gramatica.P_SENT_ASIG_ACT: {
                AsignacionActuador asig = parsearAsignacionActuador(nodo);
                programa.sentencias.add(asig);
                break;
            }
        }
    }

    /** Parsea una sentencia {@code calcular(...)} y registra usos y orígenes en {@link Programa#simbolos}. */
    private Calculo parsearCalculo(NodoDerivacion nodo) {
        Token t1 = consumir(TipoToken.CALCULAR, "Se esperaba CALCULAR");
        Token t2 = consumir(TipoToken.PAREN_IZQ, "Se esperaba (");
        nodo.agregarHijo(t(t1));
        nodo.agregarHijo(t(t2));

        Calculo calculo = new Calculo();
        calculo.linea = t1.linea;

        NodoDerivacion nCuerpo = new NodoDerivacion("CALCULAR_CUERPO");
        calcularCuerpo(nCuerpo, calculo);
        nodo.agregarHijo(nCuerpo);

        Token t6 = consumir(TipoToken.PAREN_DER, "Se esperaba )");
        Token t7 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
        nodo.agregarHijo(t(t6));
        nodo.agregarHijo(t(t7));

        // Registra canales leídos y relación de cálculo en la tabla de símbolos
        for (String canal : calculo.canales()) {
            programa.simbolos.registrarUso(canal, t1.linea);
        }
        programa.simbolos.registrarCalculo(
            calculo.resultado(), calculo.origenes());
        return calculo;
    }

    /** Parsea una asignación a actuador ({@code id = expr;}) y construye {@link AsignacionActuador}. */
    private AsignacionActuador parsearAsignacionActuador(NodoDerivacion nodo) {
        Token t1 = consumir(TipoToken.ID, "Se esperaba el nombre del actuador");
        Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
        nodo.agregarHijo(t(t1));
        nodo.agregarHijo(t(t2));
        NodoDerivacion nExpr = expresion();
        Expresion expr = (Expresion) ultimoValorSemantico;
        marcarUso(expr);
        programa.simbolos.registrarUso(t1.lexema, t1.linea);
        nodo.agregarHijo(nExpr);
        Token t3 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
        nodo.agregarHijo(t(t3));
        return new AsignacionActuador(t1.lexema, expr, t1.linea);
    }

    /** Parsea {@code CUERPO_SI} devolviendo un {@link SiBloque} o una {@link Regla} corta. */
    private Sentencia cuerpoSi(NodoDerivacion padre, Condicion cond, int linea) {
        NodoDerivacion nodo = new NodoDerivacion("CUERPO_SI");
        padre.agregarHijo(nodo);

        int prod = Gramatica.obtenerProduccion(Gramatica.CUERPO_SI, ver().tipo);
        if (prod == Gramatica.P_CUERPO_SI_BLQ) {
            Bloque entonces = bloque(nodo);
            Sentencia sino = ramaSinoBloque(nodo);
            return new SiBloque(cond, entonces, sino, linea);
        }
        // Forma corta de regla de asignación de estado con rama sino opcional
        if (prod == Gramatica.P_CUERPO_SI_CORTO) {
            Token t4 = consumir(TipoToken.ESTADO, "Se esperaba ESTADO");
            Token t5 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
            Token t6 = consumir(TipoToken.ESTADO_SISTEMA,
                "Se esperaba NORMAL, PICO, CAIDA o INESTABLE");
            nodo.agregarHijo(t(t4));
            nodo.agregarHijo(t(t5));
            nodo.agregarHijo(t(t6));

            Regla regla = new Regla(cond, t6.lexema, linea);
            if (ver().tipo == TipoToken.SINO) {
                Token t8 = consumir(TipoToken.SINO, "Se esperaba SINO");
                Token t9 = consumir(TipoToken.ESTADO, "Se esperaba ESTADO");
                Token t10 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t11 = consumir(TipoToken.ESTADO_SISTEMA,
                    "Se esperaba NORMAL, PICO, CAIDA o INESTABLE");
                nodo.agregarHijo(t(t8));
                nodo.agregarHijo(t(t9));
                nodo.agregarHijo(t(t10));
                nodo.agregarHijo(t(t11));
                regla.ramaSino = cond;
                regla.estadoSino = t11.lexema;
            }
            Token t7 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
            nodo.agregarHijo(t(t7));
            return regla;
        }
        throw error("Se esperaba '{' o 'estado' despues de ENTONCES" + contexto());
    }

    /** Parsea un {@link Bloque} delimitado por llaves ({@code { ... }}). */
    private Bloque bloque(NodoDerivacion padre) {
        NodoDerivacion nodo = new NodoDerivacion("BLOQUE");
        padre.agregarHijo(nodo);
        Token tIzq = consumir(TipoToken.LLAVE_IZQ, "Se esperaba '{'");
        nodo.agregarHijo(t(tIzq));
        Bloque blq = new Bloque(tIzq.linea);
        listaBloque(nodo, blq);
        Token tDer = consumir(TipoToken.LLAVE_DER, "Se esperaba '}'");
        nodo.agregarHijo(t(tDer));
        return blq;
    }

    /** Parsea {@code LISTA_BLOQUE} agregando sentencias al {@link Bloque} con recuperación de errores. */
    private void listaBloque(NodoDerivacion padre, Bloque blq) {
        NodoDerivacion nodo = new NodoDerivacion("LISTA_BLOQUE");
        nodo.sintetico = true;
        padre.agregarHijo(nodo);

        // Consume sentencias del bloque hasta '}' o EOF con recuperación en modo pánico
        while (actual < tokens.size() && ver().tipo != TipoToken.EOF) {
            int prod = Gramatica.obtenerProduccion(Gramatica.LISTA_BLOQUE, ver().tipo);
            if (prod == Gramatica.P_LISTA_BLQ_EPS) {
                return;
            }
            if (prod != Gramatica.P_LISTA_BLQ_REC) {
                erroresSintacticos.add("Error sintactico en linea " + ver().linea
                    + ": Se esperaba una sentencia dentro del bloque o '}'" + contexto());
                avanzar();
                sincronizar();
                continue;
            }
            NodoDerivacion nSent = new NodoDerivacion("SENT_BLOQUE");
            try {
                blq.sentencias.add(sentBloque(nSent));
                nodo.agregarHijo(nSent);
            } catch (RuntimeException e) {
                erroresSintacticos.add(e.getMessage());
                sincronizar();
            }
        }
    }

    /** Parsea una {@code SENT_BLOQUE} válida dentro de un {@link Bloque}. */
    private Sentencia sentBloque(NodoDerivacion nodo) {
        int prod = Gramatica.obtenerProduccion(Gramatica.SENT_BLOQUE, ver().tipo);
        return switch (prod) {
            case Gramatica.P_SB_CALCULAR -> parsearCalculo(nodo);
            case Gramatica.P_SB_ESTADO -> {
                Token t1 = consumir(TipoToken.ESTADO, "Se esperaba ESTADO");
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.ESTADO_SISTEMA,
                    "Se esperaba NORMAL, PICO, CAIDA o INESTABLE");
                Token t4 = consumir(TipoToken.PUNTO_COMA, "Se esperaba ;");
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                nodo.agregarHijo(t(t4));
                yield new AsignacionEstado(t3.lexema, t1.linea);
            }
            case Gramatica.P_SB_ASIG_ACT -> parsearAsignacionActuador(nodo);
            case Gramatica.P_SB_SI -> {
                Token t1 = consumir(TipoToken.SI, "Se esperaba SI");
                nodo.agregarHijo(t(t1));
                NodoDerivacion nCond = condicion();
                nodo.agregarHijo(nCond);
                Condicion cond = (Condicion) ultimoValorSemantico;
                Token t3 = consumir(TipoToken.ENTONCES, "Se esperaba ENTONCES");
                nodo.agregarHijo(t(t3));
                yield cuerpoSi(nodo, cond, t1.linea);
            }
            default -> throw error("Se esperaba CALCULAR, ESTADO, SI o asignacion a actuador" + contexto());
        };
    }

    /** Parsea una rama opcional {@code sino} tras un bloque {@code si}. */
    private Sentencia ramaSinoBloque(NodoDerivacion padre) {
        NodoDerivacion nodo = new NodoDerivacion("RAMA_SINO_BLOQUE");
        nodo.sintetico = true;
        padre.agregarHijo(nodo);

        int prod = Gramatica.obtenerProduccion(Gramatica.RAMA_SINO_BLOQUE, ver().tipo);
        if (prod != Gramatica.P_RAMA_SINO_BLQ) {
            return null;
        }
        Token tSino = consumir(TipoToken.SINO, "Se esperaba SINO");
        nodo.agregarHijo(t(tSino));
        return continuaSino(nodo);
    }

    /** Parsea la continuación tras {@code sino}: un {@code si} encadenado o un {@link Bloque}. */
    private Sentencia continuaSino(NodoDerivacion padre) {
        NodoDerivacion nodo = new NodoDerivacion("CONTINUA_SINO");
        padre.agregarHijo(nodo);

        int prod = Gramatica.obtenerProduccion(Gramatica.CONTINUA_SINO, ver().tipo);
        if (prod == Gramatica.P_CONT_SINO_SI) {
            Token tSi = consumir(TipoToken.SI, "Se esperaba SI");
            nodo.agregarHijo(t(tSi));
            NodoDerivacion nCond = condicion();
            nodo.agregarHijo(nCond);
            Condicion cond = (Condicion) ultimoValorSemantico;
            Token tEnt = consumir(TipoToken.ENTONCES, "Se esperaba ENTONCES");
            nodo.agregarHijo(t(tEnt));
            return cuerpoSi(nodo, cond, tSi.linea);
        }
        if (prod == Gramatica.P_CONT_SINO_BLQ) {
            return bloque(nodo);
        }
        throw error("Se esperaba 'si' o '{' despues de SINO" + contexto());
    }

    /** Parsea {@code VALOR_UMBRAL} (número positivo o negativo) y guarda su valor en {@link #ultimoValorSemantico}. */
    private NodoDerivacion valorUmbral() {
        NodoDerivacion nodo = new NodoDerivacion("VALOR_UMBRAL");
        int prod = Gramatica.obtenerProduccion(Gramatica.VALOR_UMBRAL, ver().tipo);
        if (prod == -1) {
            throw error("Se esperaba NUMERO o MENOS" + contexto());
        }

        switch (prod) {
            case Gramatica.P_VALOR_NEG: {
                Token t1 = consumir(TipoToken.MENOS, null);
                Token t2 = consumir(TipoToken.NUMERO, null);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                ultimoValorSemantico = -Double.parseDouble(t2.lexema);
                break;
            }
            case Gramatica.P_VALOR_POS: {
                Token t = consumir(TipoToken.NUMERO, null);
                nodo.agregarHijo(t(t));
                ultimoValorSemantico = Double.parseDouble(t.lexema);
                break;
            }
        }
        return nodo;
    }

    /** Parsea {@code CONDICION} con {@code Y}/{@code O} asociativos a la izquierda y {@code NO} local. */
    private NodoDerivacion condicion() {
        NodoDerivacion nodo = new NodoDerivacion("CONDICION");
        if (Gramatica.obtenerProduccion(Gramatica.CONDICION, ver().tipo) == -1) {
            throw error("Se esperaba una comparacion en la condicion"
                + " (expresion operador-relacional expresion)" + contexto());
        }

        Condicion c = negacion(nodo);
        condicionSig(nodo, c);
        return nodo;
    }

    /** Parsea prefijos {@code no} recursivos construyendo {@link Negado} o delegando a {@link #comparacion}. */
    private Condicion negacion(NodoDerivacion padre) {
        if (ver().tipo != TipoToken.NO) return comparacion(padre);

        Token t = consumir(TipoToken.NO, null);
        padre.agregarHijo(t(t));

        NodoDerivacion nNo = new NodoDerivacion("NEGACION");
        padre.agregarHijo(nNo);

        Condicion interna = negacion(nNo);
        Negado n = new Negado(interna);
        n.linea = t.linea;
        return n;
    }

    /** Parsea una {@link Comparacion} relacional entre dos expresiones y registra usos de variables. */
    private Condicion comparacion(NodoDerivacion padre) {
        NodoDerivacion nodo = new NodoDerivacion("COMPARACION");
        if (Gramatica.obtenerProduccion(Gramatica.COMPARACION, ver().tipo) == -1) {
            throw error("Se esperaba expresion en la condicion" + contexto());
        }

        int linea = ver().linea;

        // Parsea operando izquierdo, operador relacional y operando derecho
        NodoDerivacion nExprIzq = expresion();
        Expresion izq = (Expresion) ultimoValorSemantico;
        nodo.agregarHijo(nExprIzq);
        marcarUso(izq);

        NodoDerivacion nOpRel = operadorRelacional();
        String op = (String) ultimoValorSemantico;
        nodo.agregarHijo(nOpRel);

        NodoDerivacion nExprDer = expresion();
        Expresion der = (Expresion) ultimoValorSemantico;
        nodo.agregarHijo(nExprDer);
        marcarUso(der);

        Comparacion c = new Comparacion(izq, op, der);
        c.linea = linea;
        padre.agregarHijo(nodo);
        return c;
    }

    /** Parsea {@code CONDICION_SIG} encadenando condiciones mediante {@link Conector}. */
    private NodoDerivacion condicionSig(NodoDerivacion padre, Condicion acumulado) {
        NodoDerivacion nodo = new NodoDerivacion("CONDICION_SIG");
        nodo.sintetico = true;
        padre.agregarHijo(nodo);

        // Compara contra P_COND_SIG_CON porque la rama ε ocupa FOLLOW(CONDICION_SIG)
        int prod = Gramatica.obtenerProduccion(Gramatica.CONDICION_SIG, ver().tipo);
        if (prod != Gramatica.P_COND_SIG_CON) {
            ultimoValorSemantico = acumulado;
            return nodo;
        }

        Conector.Tipo tipo = conector(nodo);
        Condicion der = negacion(nodo);

        Condicion completo = new Conector(tipo, acumulado, der);
        completo.linea = acumulado.linea;

        condicionSig(nodo, completo);
        return nodo;
    }

    /** Parsea el operador lógico {@code y} u {@code o} devolviendo {@link Conector.Tipo}. */
    private Conector.Tipo conector(NodoDerivacion padre) {
        NodoDerivacion nodo = new NodoDerivacion("CONECTOR");
        int prod = Gramatica.obtenerProduccion(Gramatica.CONECTOR, ver().tipo);

        Token t;
        Conector.Tipo tipo;
        switch (prod) {
            case Gramatica.P_CON_Y -> {
                t = consumir(TipoToken.Y, null);
                tipo = Conector.Tipo.Y;
            }
            case Gramatica.P_CON_O -> {
                t = consumir(TipoToken.O, null);
                tipo = Conector.Tipo.O;
            }
            default -> throw error("Error interno en CONECTOR");
        }
        nodo.agregarHijo(t(t));
        padre.agregarHijo(nodo);
        ultimoValorSemantico = tipo;
        return tipo;
    }

    /** Anota en la tabla de símbolos los identificadores leídos en una expresión con su línea real. */
    private void marcarUso(Expresion e) {
        if (e == null) return;
        if (e instanceof Variable v) {
            programa.simbolos.registrarUso(v.nombre, v.linea > 0 ? v.linea : ver().linea);
        } else if (e instanceof Binaria b) {
            marcarUso(b.izquierda);
            marcarUso(b.derecha);
        } else if (e instanceof Negacion n) {
            marcarUso(n.expresion);
        } else if (e instanceof Abs a) {
            marcarUso(a.expresion);
        }
    }

    /** Parsea {@code OP_REL} según {@link Gramatica} y guarda el operador en {@link #ultimoValorSemantico}. */
    private NodoDerivacion operadorRelacional() {
        NodoDerivacion nodo = new NodoDerivacion("OP_REL");
        int prod = Gramatica.obtenerProduccion(Gramatica.OP_REL, ver().tipo);
        if (prod == -1) {
            throw error("Se esperaba operador relacional" + contexto());
        }

        Token op;
        String opStr;
        switch (prod) {
            case Gramatica.P_OP_MAYOR:
                op = consumir(TipoToken.MAYOR, null);
                opStr = ">";
                break;
            case Gramatica.P_OP_MENOR:
                op = consumir(TipoToken.MENOR, null);
                opStr = "<";
                break;
            case Gramatica.P_OP_IGUAL:
                op = consumir(TipoToken.IGUAL_IGUAL, null);
                opStr = "==";
                break;
            case Gramatica.P_OP_MAYIG:
                op = consumir(TipoToken.MAYOR_IGUAL, null);
                opStr = ">=";
                break;
            case Gramatica.P_OP_MENIG:
                op = consumir(TipoToken.MENOR_IGUAL, null);
                opStr = "<=";
                break;
            case Gramatica.P_OP_DIF:
                op = consumir(TipoToken.DIFERENTE, null);
                opStr = "!=";
                break;
            default:
                throw error("Error interno en OP_REL");
        }
        nodo.agregarHijo(t(op));
        ultimoValorSemantico = opStr;
        return nodo;
    }

    /** Parsea {@code EXPRESION} delegando en {@link #termino} y {@link #expresionSig}. */
    private NodoDerivacion expresion() {
        NodoDerivacion nodo = new NodoDerivacion("EXPRESION");
        NodoDerivacion nTerm = termino();
        Expresion izq = (Expresion) ultimoValorSemantico;
        nodo.agregarHijo(nTerm);
        NodoDerivacion nExprSig = expresionSig(izq);
        nExprSig.sintetico = true;
        nodo.agregarHijo(nExprSig);
        return nodo;
    }

    /** Parsea {@code EXPRESION_SIG} acumulando sumas y restas en nodos {@link Binaria}. */
    private NodoDerivacion expresionSig(Expresion izquierda) {
        NodoDerivacion nodo = new NodoDerivacion("EXPRESION_SIG");
        nodo.sintetico = true;
        int prod = Gramatica.obtenerProduccion(Gramatica.EXPRESION_SIG, ver().tipo);

        switch (prod) {
            case Gramatica.P_EXPR_SIG_MAS: {
                Token t = consumir(TipoToken.MAS, null);
                nodo.agregarHijo(t(t));
                NodoDerivacion nTerm = termino();
                Expresion der = (Expresion) ultimoValorSemantico;
                nodo.agregarHijo(nTerm);
                Binaria nuevaIzq = new Binaria(izquierda, "+", der);
                nuevaIzq.linea = t.linea;
                NodoDerivacion nRec = expresionSig(nuevaIzq);
                nodo.agregarHijo(nRec);
                break;
            }
            case Gramatica.P_EXPR_SIG_MENOS: {
                Token t = consumir(TipoToken.MENOS, null);
                nodo.agregarHijo(t(t));
                NodoDerivacion nTerm = termino();
                Expresion der = (Expresion) ultimoValorSemantico;
                nodo.agregarHijo(nTerm);
                Binaria nuevaIzq = new Binaria(izquierda, "-", der);
                nuevaIzq.linea = t.linea;
                NodoDerivacion nRec = expresionSig(nuevaIzq);
                nodo.agregarHijo(nRec);
                break;
            }
            default:
                ultimoValorSemantico = izquierda;
                break;
        }
        return nodo;
    }

    /** Parsea {@code TERMINO} delegando en {@link #factor} y {@link #terminoSig}. */
    private NodoDerivacion termino() {
        NodoDerivacion nodo = new NodoDerivacion("TERMINO");
        NodoDerivacion nFact = factor();
        Expresion izq = (Expresion) ultimoValorSemantico;
        nodo.agregarHijo(nFact);
        NodoDerivacion nTermSig = terminoSig(izq);
        nTermSig.sintetico = true;
        nodo.agregarHijo(nTermSig);
        return nodo;
    }

    /** Parsea {@code TERMINO_SIG} acumulando multiplicaciones y divisiones en nodos {@link Binaria}. */
    private NodoDerivacion terminoSig(Expresion izquierda) {
        NodoDerivacion nodo = new NodoDerivacion("TERMINO_SIG");
        nodo.sintetico = true;
        int prod = Gramatica.obtenerProduccion(Gramatica.TERMINO_SIG, ver().tipo);

        switch (prod) {
            case Gramatica.P_TERM_SIG_POR: {
                Token t = consumir(TipoToken.POR, null);
                nodo.agregarHijo(t(t));
                NodoDerivacion nFact = factor();
                Expresion der = (Expresion) ultimoValorSemantico;
                nodo.agregarHijo(nFact);
                Binaria nuevaIzq = new Binaria(izquierda, "*", der);
                nuevaIzq.linea = t.linea;
                NodoDerivacion nRec = terminoSig(nuevaIzq);
                nodo.agregarHijo(nRec);
                break;
            }
            case Gramatica.P_TERM_SIG_DIV: {
                Token t = consumir(TipoToken.DIV, null);
                nodo.agregarHijo(t(t));
                NodoDerivacion nFact = factor();
                Expresion der = (Expresion) ultimoValorSemantico;
                nodo.agregarHijo(nFact);
                Binaria nuevaIzq = new Binaria(izquierda, "/", der);
                nuevaIzq.linea = t.linea;
                NodoDerivacion nRec = terminoSig(nuevaIzq);
                nodo.agregarHijo(nRec);
                break;
            }
            default:
                ultimoValorSemantico = izquierda;
                break;
        }
        return nodo;
    }

    /** Parsea {@code FACTOR} construyendo el nodo {@link Expresion} correspondiente en {@link #ultimoValorSemantico}. */
    private NodoDerivacion factor() {
        NodoDerivacion nodo = new NodoDerivacion("FACTOR");
        int prod = Gramatica.obtenerProduccion(Gramatica.FACTOR, ver().tipo);
        if (prod == -1) {
            throw error("Se esperaba numero, identificador, abs(), parentesis, -"
                + " o estado" + contexto());
        }

        switch (prod) {
            // Literales numéricos e identificadores
            case Gramatica.P_FACT_NUM: {
                Token t = consumir(TipoToken.NUMERO, null);
                nodo.agregarHijo(t(t));
                ultimoValorSemantico = new Numero(Double.parseDouble(t.lexema));
                ((Numero) ultimoValorSemantico).linea = t.linea;
                break;
            }
            case Gramatica.P_FACT_ID: {
                Token t = consumir(TipoToken.ID, null);
                nodo.agregarHijo(t(t));
                ultimoValorSemantico = new Variable(t.lexema);
                ((Variable) ultimoValorSemantico).linea = t.linea;
                break;
            }
            // Expresiones compuestas: abs(), negación unaria y paréntesis
            case Gramatica.P_FACT_ABS: {
                Token t1 = consumir(TipoToken.ABS, null);
                Token t2 = consumir(TipoToken.PAREN_IZQ, null);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                NodoDerivacion nExpr = expresion();
                Expresion expr = (Expresion) ultimoValorSemantico;
                nodo.agregarHijo(nExpr);
                Token t3 = consumir(TipoToken.PAREN_DER, null);
                nodo.agregarHijo(t(t3));
                ultimoValorSemantico = new Abs(expr);
                ((Abs) ultimoValorSemantico).linea = t1.linea;
                break;
            }
            case Gramatica.P_FACT_MENOS: {
                Token t = consumir(TipoToken.MENOS, null);
                nodo.agregarHijo(t(t));
                NodoDerivacion nFact = factor();
                Expresion expr = (Expresion) ultimoValorSemantico;
                nodo.agregarHijo(nFact);
                ultimoValorSemantico = new Negacion(expr);
                ((Negacion) ultimoValorSemantico).linea = t.linea;
                break;
            }
            case Gramatica.P_FACT_PAREN: {
                Token tIzq = consumir(TipoToken.PAREN_IZQ, "Se esperaba (");
                nodo.agregarHijo(t(tIzq));
                NodoDerivacion nExpr = expresion();
                Expresion expr = (Expresion) ultimoValorSemantico;
                nodo.agregarHijo(nExpr);
                Token tDer = consumir(TipoToken.PAREN_DER, "Se esperaba )");
                nodo.agregarHijo(t(tDer));
                ultimoValorSemantico = expr;
                break;
            }
            // Estado actual y literales de estado del sistema
            case Gramatica.P_FACT_ESTADO: {
                Token t = consumir(TipoToken.ESTADO, null);
                nodo.agregarHijo(t(t));
                EstadoActual e = new EstadoActual();
                e.linea = t.linea;
                ultimoValorSemantico = e;
                break;
            }
            case Gramatica.P_FACT_LITERAL: {
                Token t = consumir(TipoToken.ESTADO_SISTEMA, null);
                nodo.agregarHijo(t(t));
                LiteralEstado e = new LiteralEstado(t.lexema.toLowerCase());
                e.linea = t.linea;
                ultimoValorSemantico = e;
                break;
            }
            default:
                throw error("Error interno en FACTOR");
        }
        return nodo;
    }

    /** Parsea {@code CALCULAR_CUERPO} (operación o expresión y señal destino) y declara la señal en {@link Programa#simbolos}. */
    private void calcularCuerpo(NodoDerivacion nodo, Calculo calculo) {
        int prod = Gramatica.obtenerProduccion(Gramatica.CALCULAR_CUERPO, ver().tipo);

        switch (prod) {
            case Gramatica.P_CALC_OP_EXPR: {
                NodoDerivacion nOp = new NodoDerivacion("TIPO_OP");
                tipoOp(nOp, calculo);
                nodo.agregarHijo(nOp);
                break;
            }
            case Gramatica.P_CALC_EXPR_EXPR: {
                NodoDerivacion nExpr = expresion();
                calculo.expresion = (Expresion) ultimoValorSemantico;
                marcarUso(calculo.expresion);
                nodo.agregarHijo(nExpr);
                break;
            }
            default:
                throw error("Se esperaba una operacion (SENO, COSENO, CUADRADA,"
                    + " PROMEDIO, MAXIMO, SUMA) o una expresion" + contexto());
        }

        // Consume el destino y declara la señal derivada (tipo físico resuelto en semántica)
        Token coma = consumir(TipoToken.COMA, "Se esperaba , antes del destino");
        Token destino = consumir(TipoToken.ID,
            "Se esperaba el nombre de la señal de destino");
        nodo.agregarHijo(t(coma));
        nodo.agregarHijo(t(destino));
        calculo.destino = destino.lexema;

        programa.simbolos.declararSenal(destino.lexema, null, calculo.linea);
    }

    /** Parsea {@code TIPO_OP} y su lista de parámetros llenando el {@link Calculo}. */
    private void tipoOp(NodoDerivacion nodo, Calculo calculo) {
        int prod = Gramatica.obtenerProduccion(Gramatica.TIPO_OP, ver().tipo);

        if (prod == -1) {
            throw error("Se esperaba SENO, COSENO, CUADRADA, PROMEDIO,"
                + " MAXIMO o SUMA" + contexto());
        }

        // Consume la palabra reservada de la operación de señal
        Token t;
        String opStr;
        switch (prod) {
            case Gramatica.P_TIPO_SENO:
                t = consumir(TipoToken.SENO, null); opStr = "seno"; break;
            case Gramatica.P_TIPO_COSENO:
                t = consumir(TipoToken.COSENO, null); opStr = "coseno"; break;
            case Gramatica.P_TIPO_CUADRADA:
                t = consumir(TipoToken.CUADRADA, null); opStr = "cuadrada"; break;
            case Gramatica.P_TIPO_PROMEDIO:
                t = consumir(TipoToken.PROMEDIO, null); opStr = "promedio"; break;
            case Gramatica.P_TIPO_MAXIMO:
                t = consumir(TipoToken.MAXIMO, null); opStr = "maximo"; break;
            case Gramatica.P_TIPO_SUMA:
                t = consumir(TipoToken.SUMA, null); opStr = "suma"; break;
            default:
                throw error("Error interno en TIPO_OP");
        }
        nodo.agregarHijo(t(t));
        calculo.operacion = opStr;

        // Parsea los parámetros entre paréntesis (aridad y tipos se validan en semántica)
        Token pIzq = consumir(TipoToken.PAREN_IZQ, "Se esperaba (");
        nodo.agregarHijo(t(pIzq));

        NodoDerivacion nParams = new NodoDerivacion("LISTA_PARAMS");
        nParams.sintetico = true;
        listaParams(nParams, calculo);
        nodo.agregarHijo(nParams);

        Token pDer = consumir(TipoToken.PAREN_DER, "Se esperaba )");
        nodo.agregarHijo(t(pDer));

        ultimoValorSemantico = opStr;
    }

    /** Consume un token válido de {@code TIPO_MAGNITUD} según {@link Gramatica} o lanza error sintáctico. */
    private Token consumirTipoMagnitud(String mensaje) {
        int prod = Gramatica.obtenerProduccion(Gramatica.TIPO_MAGNITUD, ver().tipo);
        if (prod == -1) throw error(mensaje + contexto());
        return avanzar();
    }

    /** Parsea {@code LISTA_PARAMS} agregando parámetros al {@link Calculo}. */
    private void listaParams(NodoDerivacion nodo, Calculo calculo) {
        int prod = Gramatica.obtenerProduccion(Gramatica.LISTA_PARAMS, ver().tipo);
        if (prod == -1) {
            throw error("Se esperaba AMPLITUD, FRECUENCIA, VENTANA o CON" + contexto());
        }

        switch (prod) {
            case Gramatica.P_PARAMS_PARAM: {
                NodoDerivacion nParam = new NodoDerivacion("PARAM");
                nParam.sintetico = true;
                param(nParam, calculo);
                nodo.agregarHijo(nParam);
                NodoDerivacion nSig = new NodoDerivacion("LISTA_PARAMS_SIG");
                nSig.sintetico = true;
                listaParamsSig(nSig, calculo);
                nodo.agregarHijo(nSig);
                break;
            }
            case Gramatica.P_PARAMS_EPS:
                break;
        }
    }

    /** Parsea {@code LISTA_PARAMS_SIG} para parámetros adicionales separados por coma. */
    private void listaParamsSig(NodoDerivacion nodo, Calculo calculo) {
        int prod = Gramatica.obtenerProduccion(Gramatica.LISTA_PARAMS_SIG, ver().tipo);
        if (prod == -1) {
            throw error("Se esperaba ',' o ')' en lista de parametros" + contexto());
        }

        switch (prod) {
            case Gramatica.P_PARAMS_SIG_COMA: {
                Token t = consumir(TipoToken.COMA, "Se esperaba ,");
                nodo.agregarHijo(t(t));
                NodoDerivacion nParam = new NodoDerivacion("PARAM");
                nParam.sintetico = true;
                param(nParam, calculo);
                nodo.agregarHijo(nParam);
                NodoDerivacion nRec = new NodoDerivacion("LISTA_PARAMS_SIG");
                nRec.sintetico = true;
                listaParamsSig(nRec, calculo);
                nodo.agregarHijo(nRec);
                break;
            }
            case Gramatica.P_PARAMS_SIG_EPS:
                break;
        }
    }

    /** Parsea un {@link Parametro} ({@code amplitud}, {@code frecuencia}, {@code ventana} o {@code con}) del {@link Calculo}. */
    private void param(NodoDerivacion nodo, Calculo calculo) {
        int prod = Gramatica.obtenerProduccion(Gramatica.PARAM, ver().tipo);
        if (prod == -1) {
            throw error("Se esperaba AMPLITUD, FRECUENCIA, VENTANA o CON" + contexto());
        }

        switch (prod) {
            case Gramatica.P_PARAM_AMPL: {
                Token t1 = consumir(TipoToken.AMPLITUD, null);
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.NUMERO, null);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                calculo.parametros.add(new Parametro("amplitud", t3.lexema));
                break;
            }
            case Gramatica.P_PARAM_FREC: {
                Token t1 = consumir(TipoToken.FRECUENCIA, null);
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.NUMERO, null);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                calculo.parametros.add(new Parametro("frecuencia", t3.lexema));
                break;
            }
            case Gramatica.P_PARAM_VENT: {
                Token t1 = consumir(TipoToken.VENTANA, null);
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.NUMERO, null);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                calculo.parametros.add(new Parametro("ventana", t3.lexema));
                break;
            }
            case Gramatica.P_PARAM_CON: {
                Token t1 = consumir(TipoToken.CON, null);
                Token t2 = consumir(TipoToken.ASIGNACION, "Se esperaba =");
                Token t3 = consumir(TipoToken.ID, null);
                nodo.agregarHijo(t(t1));
                nodo.agregarHijo(t(t2));
                nodo.agregarHijo(t(t3));
                calculo.parametros.add(new Parametro("con", t3.lexema));
                break;
            }
        }
    }

    /** Verifica y consume un token del {@link TipoToken} esperado o lanza error sintáctico. */
    private Token consumir(TipoToken tipo, String mensaje) {
        if (verificar(tipo)) return avanzar();
        if (mensaje != null) throw error(mensaje + contexto());
        throw error("Se esperaba " + tipo + contexto());
    }

    /** Comprueba si el token de anticipo coincide con el {@link TipoToken} dado. */
    private boolean verificar(TipoToken tipo) {
        return actual < tokens.size() && tokens.get(actual).tipo == tipo;
    }

    /** Consume el token actual, lo guarda en {@link #ultimoConsumido} y avanza el cursor. */
    private Token avanzar() {
        ultimoConsumido = tokens.get(actual);
        return tokens.get(actual++);
    }

    /** Devuelve el {@link Token} actual de anticipo sin consumirlo. */
    private Token ver() {
        return tokens.get(actual);
    }

    /** Retorna contexto: " despues de 'X' pero se encontró 'Y'" */
    private String contexto() {
        StringBuilder sb = new StringBuilder();
        if (ultimoConsumido != null) {
            sb.append(" despues de '").append(ultimoConsumido.lexema).append("'");
        }
        if (actual < tokens.size() && tokens.get(actual).tipo != TipoToken.EOF) {
            sb.append(" pero se encontró '").append(ver().lexema).append("'");
        }
        return sb.toString();
    }

    /** Construye una {@link RuntimeException} de error sintáctico con la línea actual. */
    private RuntimeException error(String mensaje) {
        return new RuntimeException("Error sintactico en linea " + ver().linea + ": " + mensaje);
    }
}
