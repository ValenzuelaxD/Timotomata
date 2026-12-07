package timotomata.semantic;

import java.util.*;

import timotomata.lexer.Token;
import timotomata.parser.ast.*;
import timotomata.simbolos.Simbolo;
import timotomata.simbolos.TablaSimbolos;

import timotomata.semantic.Intervalos.Intervalo;

/**
 * Valida las reglas semánticas de Timotomata sobre el AST {@link Programa} construido por el {@code Parser}.
 * Completa tipos inferidos en {@link TablaSimbolos} y utiliza {@link TipoSensor} e {@link Intervalos} para
 * verificar declaraciones, compatibilidad de magnitudes, física de sensores, flujo de datos y bloques.
 */
public class AnalizadorSemantico {

    /** Margen mínimo exigido entre el máximo y el mínimo de un sensor. */
    public static final double MARGEN_SEGURIDAD = 10.0;

    /** Ejecuta todas las validaciones semánticas sobre el programa y devuelve los errores ordenados por línea. */
    public List<String> analizar(Programa programa, List<Token> tokens) {
        List<String> errores = new ArrayList<>();
        if (programa == null) return errores;
        if (esProgramaVacio(programa)) return errores;

        // Resuelve tipos inferidos y valida el periodo de muestreo
        TablaSimbolos simbolos = programa.simbolos;
        resolverTiposDeSenales(programa);

        if (programa.muestreo != null && programa.muestreo <= 0.0) {
            err(errores, programa.lineaMuestreo, "el periodo de muestreo (" + programa.muestreo
                + " s) debe ser estrictamente mayor que 0.");
        }

        // Ejecuta todas las reglas semánticas y ordena los errores por línea
        regla1Colision(simbolos, errores);
        regla2Duplicadas(simbolos, errores);
        regla3SensorComoUmbral(programa, errores);
        regla4UmbralComoSensor(programa, errores);
        reglas5y6Rango(programa, errores);
        regla7EstadoIncompatible(programa, errores);
        regla8ReglasContradictorias(programa, errores);
        regla10ParametrosInvalidos(programa, errores);
        regla11Magnitudes(programa, errores);
        regla9MezclaEnExpresion(programa, errores);
        regla13NoDeclarados(programa, errores);
        regla14TiposIncompatibles(programa, errores);
        regla15LlamadasIncorrectas(programa, errores);
        regla16DivisionPorCero(programa, errores);
        reglas17a19Fisica(programa, errores);
        regla20TiposAusentes(programa, errores);
        regla21OrdenDefinicion(programa, errores);
        regla22Autodependencia(programa, errores);
        regla23UmbralDeOtraMagnitud(programa, errores);
        regla24BloquesYActuadores(programa, errores);
        regla25UsoInvalidoDeEstado(programa, errores);

        ordenarPorLinea(errores);
        return errores;
    }

    /** Agrega un error semántico formateado con su número de línea a la lista de errores. */
    private void err(List<String> errores, int linea, String mensaje) {
        errores.add("Error semantico en linea " + linea + ": " + mensaje);
    }

    /** Ordena la lista de errores semánticos de forma ascendente por número de línea. */
    private void ordenarPorLinea(List<String> errores) {
        errores.sort(Comparator.comparingInt(this::lineaDe));
    }

    /** Extrae el número de línea contenido en un mensaje de error semántico. */
    private int lineaDe(String error) {
        int i = error.toLowerCase().indexOf("en linea ");
        if (i < 0) return 0;
        int ini = i + "en linea ".length();
        int fin = ini;
        while (fin < error.length() && Character.isDigit(error.charAt(fin))) fin++;
        try {
            return fin > ini ? Integer.parseInt(error.substring(ini, fin)) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Infiere el tipo físico de las señales derivadas a partir de su canal o expresión de entrada. */
    private void resolverTiposDeSenales(Programa programa) {
        List<Calculo> todos = todosLosCalculos(programa);
        boolean cambio;
        // Itera hasta punto fijo propagando tipos desde entradas hacia señales destino
        do {
            cambio = false;
            for (Calculo c : todos) {
                Simbolo destino = programa.simbolos.buscar(c.destino);
                if (destino == null || destino.tipo() != null) continue;

                TipoSensor t = tipoDeLectura(c, programa);
                if (t != null) {
                    destino.asignarTipo(t);
                    cambio = true;
                }
            }
        } while (cambio);
    }

    /** Devuelve todos los nodos {@link Calculo} del {@link Programa}, incluidos los de bloques. */
    private List<Calculo> todosLosCalculos(Programa programa) {
        return programa.todosLosCalculos();
    }

    /** Obtiene el {@link TipoSensor} de entrada de un {@link Calculo} consultando {@link TablaSimbolos}. */
    private TipoSensor tipoDeLectura(Calculo c, Programa programa) {
        if (c.esExpresion()) {
            for (String v : Expressiones.variables(c.expresion)) {
                Simbolo s = programa.simbolos.buscar(v);
                if (esMedible(s) && s.tipo() != null) return s.tipo();
            }
            return null;
        }
        String canal = c.canal();
        if (canal == null) return null;
        Simbolo s = programa.simbolos.buscar(canal);
        return esMedible(s) ? s.tipo() : null;
    }

    /** Indica si la señal proviene de un generador de onda (SENO, COSENO o CUADRADA). */
    private boolean esSintetica(Programa programa, String nombre) {
        for (Calculo c : todosLosCalculos(programa)) {
            if (!nombre.equals(c.destino)) continue;
            String op = c.operacion == null ? "" : c.operacion.toLowerCase();
            return op.equals("seno") || op.equals("coseno") || op.equals("cuadrada");
        }
        return false;
    }

    /** Indica si un {@link Simbolo} corresponde a un sensor físico o a una señal derivada. */
    private boolean esMedible(Simbolo s) {
        return s != null
            && (s.clase() == Simbolo.Clase.SENSOR || s.clase() == Simbolo.Clase.SENAL);
    }

    /** Recolecta los nombres de todos los sensores y señales medibles de {@link TablaSimbolos}. */
    private Set<String> medibles(Programa programa) {
        Set<String> r = new LinkedHashSet<>();
        for (Simbolo s : programa.simbolos.todos()) {
            if (esMedible(s)) r.add(s.nombre());
        }
        return r;
    }

    /** Comprueba si el {@link Programa} no contiene declaraciones, sentencias ni configuraciones. */
    private static boolean esProgramaVacio(Programa programa) {
        return programa.sensoresDeclarados.isEmpty()
            && programa.umbrales.isEmpty()
            && programa.actuadores.isEmpty()
            && programa.reglas.isEmpty()
            && programa.calculos.isEmpty()
            && programa.sentencias.isEmpty()
            && programa.muestreo == null
            && programa.estadoInicial == null
            && programa.estadoPorDefecto == null;
    }

    /** Regla 25: prohíbe operar aritméticamente o comparar numéricamente con 'estado' y literales de estado. */
    private void regla25UsoInvalidoDeEstado(Programa programa, List<String> errores) {
        // Revisa expresiones de calcular(), condiciones de reglas y sentencias estructuradas
        for (Calculo c : todosLosCalculos(programa)) {
            if (c.esExpresion() && contieneEstado(c.expresion)) {
                err(errores, c.linea, "no se pueden usar 'estado' ni literales de estado"
                    + " (NORMAL, PICO, CAIDA, INESTABLE) en expresiones aritmeticas de calcular().");
            }
        }
        for (Regla r : programa.reglas) {
            validarEstadoEnCondicion(r.condicion, r.linea, errores);
        }
        for (Sentencia s : programa.sentencias) {
            if (s instanceof SiBloque || s instanceof AsignacionActuador) {
                validarEstadoEnSentencia(s, errores);
            }
        }
    }

    /** Valida recursivamente que una {@link Sentencia} no opere indebidamente con {@code estado}. */
    private void validarEstadoEnSentencia(Sentencia s, List<String> errores) {
        if (s == null) return;
        if (s instanceof AsignacionActuador a) {
            if (contieneEstado(a.expresion)) {
                err(errores, a.linea, "no se pueden asignar 'estado' ni literales de estado"
                    + " en expresiones aritmeticas hacia el actuador '" + a.actuador + "'.");
            }
        } else if (s instanceof SiBloque sb) {
            validarEstadoEnCondicion(sb.condicion, sb.linea, errores);
            validarEstadoEnSentencia(sb.entonces, errores);
            validarEstadoEnSentencia(sb.sino, errores);
        } else if (s instanceof Bloque b) {
            for (Sentencia hija : b.sentencias) validarEstadoEnSentencia(hija, errores);
        } else if (s instanceof Regla r) {
            validarEstadoEnCondicion(r.condicion, r.linea, errores);
        }
    }

    /** Verifica que {@code estado} y sus literales solo se comparen con {@code ==} o {@code !=} en {@link Condicion}. */
    private void validarEstadoEnCondicion(Condicion cond, int linea, List<String> errores) {
        if (cond == null) return;
        if (cond instanceof Comparacion comp) {
            boolean izqEsEstadoPuro = comp.izquierda instanceof EstadoActual
                || comp.izquierda instanceof LiteralEstado;
            boolean derEsEstadoPuro = comp.derecha instanceof EstadoActual
                || comp.derecha instanceof LiteralEstado;
            boolean izqTieneEstado = contieneEstado(comp.izquierda);
            boolean derTieneEstado = contieneEstado(comp.derecha);

            if ((izqTieneEstado && !izqEsEstadoPuro) || (derTieneEstado && !derEsEstadoPuro)) {
                err(errores, linea, "no se puede operar aritmeticamente con 'estado' o literales de estado.");
                return;
            }
            // Si algún lado es estado puro, exige == o != contra otro estado
            if (izqEsEstadoPuro || derEsEstadoPuro) {
                if (!("==".equals(comp.operador) || "!=".equals(comp.operador))) {
                    err(errores, linea, "operador '" + comp.operador + "' invalido para comparar estados:"
                        + " solo se permiten '==' y '!='.");
                }
                if (izqEsEstadoPuro != derEsEstadoPuro) {
                    err(errores, linea, "no se puede comparar 'estado' con una expresion numerica:"
                        + " compare contra NORMAL, PICO, CAIDA o INESTABLE.");
                }
            }
        } else if (cond instanceof Conector con) {
            validarEstadoEnCondicion(con.izquierda, linea, errores);
            validarEstadoEnCondicion(con.derecha, linea, errores);
        } else if (cond instanceof Negado neg) {
            validarEstadoEnCondicion(neg.condicion, linea, errores);
        }
    }

    /** Indica si una {@link Expresion} contiene referencias a {@link EstadoActual} o {@link LiteralEstado}. */
    private static boolean contieneEstado(Expresion e) {
        if (e == null) return false;
        if (e instanceof EstadoActual || e instanceof LiteralEstado) return true;
        if (e instanceof Binaria b) return contieneEstado(b.izquierda) || contieneEstado(b.derecha);
        if (e instanceof Negacion n) return contieneEstado(n.expresion);
        if (e instanceof Abs a) return contieneEstado(a.expresion);
        return false;
    }

    /** Regla 24: valida declaración de actuadores, tipos y división entre cero en bloques estructurados. */
    private void regla24BloquesYActuadores(Programa programa, List<String> errores) {
        for (Sentencia s : programa.sentencias) {
            if (s instanceof SiBloque || s instanceof AsignacionActuador) {
                validarSentenciaEstructurada(s, programa, errores);
            }
        }
    }

    /** Valida actuadores, condiciones y expresiones dentro de sentencias estructuradas del AST. */
    private void validarSentenciaEstructurada(
            Sentencia s, Programa programa, List<String> errores) {
        if (s == null) return;
        if (s instanceof AsignacionActuador a) {
            // Verifica que el destino exista y sea ACTUADOR antes de validar la expresión
            Simbolo dst = programa.simbolos.buscar(a.actuador);
            if (dst == null) {
                err(errores, a.linea, "actuador '" + a.actuador
                    + "' no declarado: debe declararse con 'actuador " + a.actuador + ";'.");
            } else if (dst.clase() != Simbolo.Clase.ACTUADOR) {
                err(errores, a.linea, "'" + a.actuador + "' es un "
                    + dst.clase().name().toLowerCase()
                    + ", no un actuador: solo se puede asignar a salidas declaradas con 'actuador'.");
            }
            validarExpresionEnBloque(a.expresion, a.linea, programa, errores);
        } else if (s instanceof SiBloque sb) {
            validarCondicionEnBloque(sb.condicion, sb.linea, programa, errores);
            validarSentenciaEstructurada(sb.entonces, programa, errores);
            validarSentenciaEstructurada(sb.sino, programa, errores);
        } else if (s instanceof Bloque b) {
            for (Sentencia hija : b.sentencias) {
                validarSentenciaEstructurada(hija, programa, errores);
            }
        } else if (s instanceof Regla r) {
            validarCondicionEnBloque(r.condicion, r.linea, programa, errores);
        }
    }

    /** Verifica identificadores y compatibilidad de {@link TipoSensor} en una {@link Condicion} de bloque. */
    private void validarCondicionEnBloque(
            Condicion cond, int linea, Programa programa, List<String> errores) {
        if (cond == null) return;
        if (cond instanceof Comparacion comp) {
            validarExpresionEnBloque(comp.izquierda, linea, programa, errores);
            validarExpresionEnBloque(comp.derecha, linea, programa, errores);
            TipoSensor tIzq = primerTipoDeExpresion(comp.izquierda, programa);
            TipoSensor tDer = primerTipoDeExpresion(comp.derecha, programa);
            if (tIzq != null && tDer != null && tIzq != tDer) {
                err(errores, linea, "incompatibilidad de tipos en condicion: "
                    + tIzq.etiqueta() + " frente a " + tDer.etiqueta() + ".");
            }
        } else if (cond instanceof Conector con) {
            validarCondicionEnBloque(con.izquierda, linea, programa, errores);
            validarCondicionEnBloque(con.derecha, linea, programa, errores);
        } else if (cond instanceof Negado neg) {
            validarCondicionEnBloque(neg.condicion, linea, programa, errores);
        }
    }

    /** Valida declaraciones, magnitudes compatibles y división entre cero en una {@link Expresion} de bloque. */
    private void validarExpresionEnBloque(
            Expresion e, int linea, Programa programa, List<String> errores) {
        if (e == null) return;

        // Verifica declaraciones y recolecta magnitudes físicas presentes
        Map<TipoSensor, String> tiposEnExpr = new LinkedHashMap<>();
        for (String v : Expressiones.variables(e)) {
            Simbolo s = programa.simbolos.buscar(v);
            if (s == null) {
                err(errores, linea, "identificador '" + v
                    + "' no declarado: debe definirse con 'sensor', 'umbral', 'calcular' o 'actuador'.");
            } else if (esMedible(s) && s.tipo() != null) {
                tiposEnExpr.putIfAbsent(s.tipo(), v);
            }
        }

        // Reporta mezcla de magnitudes incompatibles y divisiones entre cero
        if (tiposEnExpr.size() > 1) {
            Iterator<Map.Entry<TipoSensor, String>> it = tiposEnExpr.entrySet().iterator();
            Map.Entry<TipoSensor, String> a = it.next();
            Map.Entry<TipoSensor, String> b = it.next();
            err(errores, linea, "la expresion combina senales de magnitudes incompatibles: '"
                + a.getValue() + "' (" + a.getKey().etiqueta() + ") y '"
                + b.getValue() + "' (" + b.getKey().etiqueta() + ").");
        }
        verificarDivCeroEnBloque(e, linea, errores);
    }

    /** Detecta divisiones entre cero constantes dentro de una {@link Expresion} de bloque. */
    private void verificarDivCeroEnBloque(Expresion e, int linea, List<String> errores) {
        if (e instanceof Binaria b) {
            if ("/".equals(b.operador)) {
                Double den = evaluarConstanteSimple(b.derecha);
                if (den != null && den == 0.0) {
                    err(errores, linea, "division entre cero constante: el denominador (" + den + ") vale 0.");
                }
            }
            verificarDivCeroEnBloque(b.izquierda, linea, errores);
            verificarDivCeroEnBloque(b.derecha, linea, errores);
        } else if (e instanceof Negacion n) {
            verificarDivCeroEnBloque(n.expresion, linea, errores);
        } else if (e instanceof Abs a) {
            verificarDivCeroEnBloque(a.expresion, linea, errores);
        }
    }

    /** Evalúa expresiones aritméticas puramente numéricas sin variables y devuelve su valor o {@code null}. */
    private static Double evaluarConstanteSimple(Expresion e) {
        if (e instanceof Numero n) return n.valor;
        if (e instanceof Negacion n) {
            Double v = evaluarConstanteSimple(n.expresion);
            return v == null ? null : -v;
        }
        if (e instanceof Abs a) {
            Double v = evaluarConstanteSimple(a.expresion);
            return v == null ? null : Math.abs(v);
        }
        if (e instanceof Binaria b) {
            Double l = evaluarConstanteSimple(b.izquierda);
            Double r = evaluarConstanteSimple(b.derecha);
            if (l == null || r == null) return null;
            return switch (b.operador) {
                case "+" -> l + r;
                case "-" -> l - r;
                case "*" -> l * r;
                case "/" -> r == 0.0 ? null : l / r;
                default -> null;
            };
        }
        return null;
    }

    /** Devuelve el primer {@link TipoSensor} encontrado entre las variables de una {@link Expresion}. */
    private TipoSensor primerTipoDeExpresion(Expresion e, Programa programa) {
        for (String v : Expressiones.variables(e)) {
            Simbolo s = programa.simbolos.buscar(v);
            if (s != null && s.tipo() != null) return s.tipo();
        }
        return null;
    }

    /** Calcula la frecuencia de muestreo en Hz a partir del periodo declarado en {@link Programa}. */
    private double frecuenciaMuestreo(Programa programa) {
        return programa.muestreo == null || programa.muestreo <= 0
            ? 0.0 : 1.0 / programa.muestreo;
    }

    /** Regla 1: reporta colisión de clases cuando un mismo nombre se declara con dos categorías distintas. */
    private void regla1Colision(TablaSimbolos simbolos, List<String> errores) {
        for (TablaSimbolos.Duplicado d : simbolos.duplicados()) {
            Simbolo guardado = simbolos.buscar(d.nombre());
            if (guardado == null || guardado.clase() == d.clase()) continue;
            err(errores, d.lineaRepetida(), "'" + d.nombre() + "' esta declarado como "
                + guardado.clase().name().toLowerCase() + " (linea " + d.lineaOriginal()
                + ") y como " + d.clase().name().toLowerCase()
                + " (linea " + d.lineaRepetida() + "): colision de tipos.");
        }
    }

    /** Regla 2: reporta redeclaración de un identificador con la misma clase. */
    private void regla2Duplicadas(TablaSimbolos simbolos, List<String> errores) {
        for (TablaSimbolos.Duplicado d : simbolos.duplicados()) {
            Simbolo guardado = simbolos.buscar(d.nombre());
            if (guardado == null || guardado.clase() != d.clase()) continue;
            err(errores, d.lineaRepetida(), "declaracion duplicada: el "
                + d.clase().name().toLowerCase() + " '" + d.nombre()
                + "' ya fue declarado en la linea " + d.lineaOriginal() + ".");
        }
    }

    /** Regla 3: impide usar un sensor físico en el lado derecho de una comparación como umbral fijo. */
    private void regla3SensorComoUmbral(Programa programa, List<String> errores) {
        for (Regla r : programa.reglas) {
            for (Comparacion cond : comparaciones(r.condicion)) {
                for (String var : Expressiones.variables(cond.derecha)) {
                    Simbolo s = programa.simbolos.buscar(var);
                    if (s == null || s.clase() != Simbolo.Clase.SENSOR) continue;
                    err(errores, r.linea, "el sensor '" + var
                        + "' no puede usarse como umbral: la expresion derecha de la"
                        + " condicion es un limite fijo y un sensor se lee, no fija"
                        + " limites.");
                }
            }
        }
    }

    /** Regla 4: impide usar un umbral como canal de entrada en {@code CON=...} de {@code calcular()}. */
    private void regla4UmbralComoSensor(Programa programa, List<String> errores) {
        TablaSimbolos simbolos = programa.simbolos;
        Set<String> medibles = medibles(programa);
        for (Calculo c : todosLosCalculos(programa)) {
            for (Parametro p : c.parametros) {
                if (!"con".equalsIgnoreCase(p.nombre)) continue;
                if (!medibles.contains(p.valor)) {
                    Simbolo s = simbolos.buscar(p.valor);
                    if (s != null && s.clase() == Simbolo.Clase.UMBRAL) {
                        err(errores, c.linea, "el umbral '" + p.valor
                            + "' no puede usarse como sensor en CON=...: es un"
                            + " limite fijo y no hay transductor detras.");
                    }
                }
            }
        }
    }

    /** Busca los umbrales mínimo y máximo asociados a un sensor según la convención de nombres. */
    private double[] buscarRango(String sensor, Programa programa) {
        String min = buscarUmbral(sensor, "min", programa);
        String max = buscarUmbral(sensor, "max", programa);
        if (min == null || max == null) return null;
        Double vMin = programa.umbrales.get(min);
        Double vMax = programa.umbrales.get(max);
        if (vMin == null || vMax == null) return null;
        return new double[]{vMin, vMax};
    }

    /** Busca en {@link Programa} el nombre del umbral asociado a un sensor según el prefijo dado. */
    private String buscarUmbral(String sensor, String prefijo, Programa programa) {
        String[] variantes = {
            sensor + "_" + prefijo,
            prefijo + "_" + sensor,
            prefijo + sensor
        };
        for (String nombre : programa.umbrales.keySet()) {
            for (String v : variantes) {
                if (nombre.equalsIgnoreCase(v)) return nombre;
            }
        }
        return null;
    }

    /** Reglas 5 y 6: verifica que min < max y que la diferencia cumpla {@link #MARGEN_SEGURIDAD}. */
    private void reglas5y6Rango(Programa programa, List<String> errores) {
        for (Sensor s : programa.sensoresDeclarados) {
            double[] rango = buscarRango(s.nombre(), programa);
            if (rango == null) continue;
            double min = rango[0], max = rango[1];

            if (min >= max) {
                err(errores, s.linea(), "rango invalido del sensor '" + s.nombre()
                    + "': el minimo (" + min + ") es mayor o igual que el maximo ("
                    + max + ").");
                continue;
            }
            if (max - min < MARGEN_SEGURIDAD) {
                err(errores, s.linea(), "la diferencia entre el maximo (" + max
                    + ") y el minimo (" + min + ") del sensor '" + s.nombre()
                    + "' es " + (max - min) + ", inferior al margen de seguridad ("
                    + MARGEN_SEGURIDAD + ").");
            }
        }
    }

    /** Regla 7: detecta asignación de PICO en condición de caída ({@code <, <=}) o CAIDA en pico ({@code >, >=}). */
    private void regla7EstadoIncompatible(Programa programa, List<String> errores) {
        for (Regla r : programa.reglas) {
            Comparacion cond = condicionRelacional(r);
            if (cond == null || r.estado == null) continue;
            String estado = r.estado.toLowerCase();
            String op = cond.operador;

            if (estado.equals("pico") && (op.equals("<") || op.equals("<="))) {
                err(errores, r.linea, "estado PICO asignado a una condicion de"
                    + " caida ('" + op + "'): PICO corresponde a valores por encima"
                    + " del maximo ('>' o '>=').");
            } else if (estado.equals("caida") && (op.equals(">") || op.equals(">="))) {
                err(errores, r.linea, "estado CAIDA asignado a una condicion por"
                    + " encima del maximo ('" + op + "'): CAIDA corresponde a"
                    + " valores por debajo del minimo ('<' o '<=').");
            }
        }
    }

    /** Devuelve la {@link Comparacion} relacional simple de una {@link Regla}, o {@code null} si es compuesta. */
    private Comparacion condicionRelacional(Regla r) {
        return r.condicion instanceof Comparacion c && esRelacional(c.operador)
            ? c : null;
    }

    /** Extrae todas las hojas {@link Comparacion} presentes dentro de una {@link Condicion}. */
    private List<Comparacion> comparaciones(Condicion c) {
        List<Comparacion> r = new ArrayList<>();
        recogerComparaciones(c, r);
        return r;
    }

    /** Recorre recursivamente una {@link Condicion} acumulando sus nodos {@link Comparacion}. */
    private void recogerComparaciones(Condicion c, List<Comparacion> acc) {
        if (c instanceof Comparacion comp) {
            acc.add(comp);
        } else if (c instanceof Conector con) {
            recogerComparaciones(con.izquierda, acc);
            recogerComparaciones(con.derecha, acc);
        } else if (c instanceof Negado neg) {
            recogerComparaciones(neg.condicion, acc);
        }
    }

    /** Indica si el operador corresponde a una comparación relacional estándar. */
    private static boolean esRelacional(String op) {
        return ">".equals(op) || "<".equals(op) || "==".equals(op)
            || ">=".equals(op) || "<=".equals(op) || "!=".equals(op);
    }

    /** Regla simple proyectada a su variable y conjunto de intervalos que la satisfacen. */
    private static class CondicionReducida {
        // Datos de la regla proyectada: nodo origen, variable e intervalos.
        final Regla regla;
        final String variable;
        final List<Intervalo> intervalos;
        /** Crea una condición reducida asociando una {@link Regla} con su variable y lista de {@link Intervalo}. */
        CondicionReducida(Regla regla, String variable, List<Intervalo> intervalos) {
            this.regla = regla;
            this.variable = variable;
            this.intervalos = intervalos;
        }
    }

    /** Regla 8: detecta reglas sobre la misma variable cuyos intervalos se solapan y asignan estados distintos. */
    private void regla8ReglasContradictorias(Programa programa,
                                             List<String> errores) {
        // Proyecta cada regla simple sobre una variable y constante a sus intervalos
        List<CondicionReducida> condiciones = new ArrayList<>();
        for (Regla r : programa.reglas) {
            Comparacion cond = condicionRelacional(r);
            if (cond == null || r.estado == null) continue;
            if (!(cond.izquierda instanceof Variable var)) continue;
            Double cte = evaluar(cond.derecha, programa.umbrales);
            if (cte == null) continue;

            List<Intervalo> ivs = intervalo(cond.operador, cte);
            if (ivs.isEmpty()) continue;
            condiciones.add(new CondicionReducida(r, var.nombre, ivs));
        }

        // Compara pares de reglas sobre la misma variable para detectar solapamientos contradictorios
        for (int i = 0; i < condiciones.size(); i++) {
            for (int j = i + 1; j < condiciones.size(); j++) {
                CondicionReducida a = condiciones.get(i);
                CondicionReducida b = condiciones.get(j);
                if (!a.variable.equals(b.variable)) continue;
                if (a.regla.estado.equalsIgnoreCase(b.regla.estado)) continue;
                if (!solapan(a.intervalos, b.intervalos)) continue;

                err(errores, b.regla.linea, "regla contradictoria sobre '"
                    + a.variable + "': se solapa con la regla de la linea "
                    + a.regla.linea + " (ambas se cumplen para el mismo valor)"
                    + " pero asignan estados distintos ('" + a.regla.estado
                    + "' y '" + b.regla.estado + "').");
            }
        }
    }

    /** Regla 10: valida positividad de frecuencia y ventana, y que la amplitud no exceda el rango del sensor. */
    private void regla10ParametrosInvalidos(Programa programa,
                                            List<String> errores) {
        for (Calculo c : todosLosCalculos(programa)) {
            for (Parametro p : c.parametros) {
                String nombre = p.nombre == null ? "" : p.nombre.toLowerCase();
                Double valor = numero(p.valor);
                if (valor == null) continue;

                // Valida positividad de frecuencia/ventana y límite de amplitud contra el sensor
                switch (nombre) {
                    case "frecuencia" -> {
                        if (valor <= 0) {
                            err(errores, c.linea, "frecuencia invalida (" + valor
                                + "): debe ser positiva y no cero.");
                        }
                    }
                    case "ventana" -> {
                        if (valor <= 0) {
                            err(errores, c.linea, "ventana de promedio invalida ("
                                + valor + "): debe ser positiva.");
                        }
                    }
                    case "amplitud" -> {
                        String canal = c.canal();
                        double[] rango = canal == null
                            ? null : buscarRango(canal, programa);
                        if (rango != null && valor > (rango[1] - rango[0])) {
                            err(errores, c.linea, "la amplitud (" + valor
                                + ") excede el rango del sensor '" + canal
                                + "' [" + rango[0] + ", " + rango[1] + "] (rango = "
                                + (rango[1] - rango[0]) + ").");
                        }
                    }
                    default -> { }
                }
            }
        }
    }

    /** Regla 11: impide combinar canales de distinta magnitud física en {@code SUMA(CON=...)}. */
    private void regla11Magnitudes(Programa programa, List<String> errores) {
        Set<String> medibles = medibles(programa);
        for (Calculo c : todosLosCalculos(programa)) {
            if (!"suma".equalsIgnoreCase(c.operacion)) continue;
            Map<TipoSensor, String> vistas = new LinkedHashMap<>();
            for (Parametro p : c.parametros) {
                if (p.nombre == null || !p.nombre.equalsIgnoreCase("con")) continue;
                if (!medibles.contains(p.valor)) continue;
                TipoSensor m = programa.tipoDe(p.valor);
                if (m == null) continue;
                vistas.putIfAbsent(m, p.valor);
            }
            reportarMagnitudes(errores, c.linea, "SUMA", vistas);
        }
    }

    /** Regla 9: impide mezclar señales de distinta magnitud dentro de una expresión de {@code calcular()}. */
    private void regla9MezclaEnExpresion(Programa programa, List<String> errores) {
        Set<String> medibles = medibles(programa);
        for (Calculo c : todosLosCalculos(programa)) {
            if (!c.esExpresion()) continue;
            Map<TipoSensor, String> vistas = magnitudesDe(c.expresion, medibles, programa);
            reportarMagnitudes(errores, c.linea, "la expresion", vistas);
        }
    }

    /** Regla 13: reporta identificadores usados en reglas o {@code calcular()} que no fueron declarados. */
    private void regla13NoDeclarados(Programa programa, List<String> errores) {
        TablaSimbolos simbolos = programa.simbolos;

        // Verifica variables usadas en condiciones de reglas
        for (Regla r : programa.reglas) {
            Set<String> yaVistos = new LinkedHashSet<>();
            for (String var : r.condicion.variables()) {
                if (simbolos.declarado(var) || !yaVistos.add(var)) continue;
                err(errores, r.linea, "identificador '" + var
                    + "' no declarado: se usa en la condicion sin haber sido"
                    + " definido con 'sensor', 'umbral' o 'calcular'.");
            }
        }

        // Verifica destinos, variables de expresión y canales CON= en cálculos
        for (Calculo c : todosLosCalculos(programa)) {
            if (!simbolos.declarado(c.destino)) {
                err(errores, c.linea, "identificador '" + c.destino
                    + "' no declarado: es la señal de destino de calcular().");
            }
            if (c.esExpresion()) {
                Set<String> yaVistos = new LinkedHashSet<>();
                for (String var : Expressiones.variables(c.expresion)) {
                    if (simbolos.declarado(var) || !yaVistos.add(var)) continue;
                    err(errores, c.linea, "identificador '" + var
                        + "' no declarado: se usa en la expresion de calcular() sin"
                        + " haber sido definido con 'sensor', 'umbral' o 'calcular'.");
                }
            }
            for (Parametro p : c.parametros) {
                if (p.nombre == null || !p.nombre.equalsIgnoreCase("con")) continue;
                if (simbolos.declarado(p.valor)) continue;
                err(errores, c.linea, "identificador '" + p.valor
                    + "' no declarado: se usa en CON= sin haber sido definido"
                    + " con 'sensor'.");
            }
        }
    }

    /** Regla 14: impide mezclar señales de distinta magnitud dentro de cada lado de una comparación. */
    private void regla14TiposIncompatibles(Programa programa,
                                           List<String> errores) {
        Set<String> medibles = medibles(programa);

        for (Regla r : programa.reglas) {
            for (Comparacion c : comparaciones(r.condicion)) {
                Map<TipoSensor, String> izquierda = magnitudesDe(c.izquierda, medibles, programa);
                Map<TipoSensor, String> derecha = magnitudesDe(c.derecha, medibles, programa);

                if (!reportarMagnitudes(errores, r.linea,
                        "incompatibilidad de tipos: la operacion", izquierda)) {
                    reportarMagnitudes(errores, r.linea,
                        "incompatibilidad de tipos: la operacion", derecha);
                }
            }
        }
    }

    /** Mapea cada {@link TipoSensor} distinto presente en una {@link Expresion} al primer identificador visto. */
    private Map<TipoSensor, String> magnitudesDe(Expresion e, Set<String> medibles,
                                                 Programa programa) {
        Map<TipoSensor, String> vistas = new LinkedHashMap<>();
        for (String var : Expressiones.variables(e)) {
            if (!medibles.contains(var)) continue;
            TipoSensor m = programa.tipoDe(var);
            if (m == null) continue;
            vistas.putIfAbsent(m, var);
        }
        return vistas;
    }

    /** Regla 15: verifica la firma de parámetros requeridos por cada operación de {@code calcular()}. */
    private void regla15LlamadasIncorrectas(Programa programa,
                                            List<String> errores) {
        for (Calculo c : todosLosCalculos(programa)) {
            // Cuenta la frecuencia de cada parámetro declarado en la llamada
            String op = c.operacion == null ? "" : c.operacion.toLowerCase();
            Map<String, Integer> conteo = new LinkedHashMap<>();
            for (Parametro p : c.parametros) {
                String n = p.nombre == null ? "" : p.nombre.toLowerCase();
                conteo.merge(n, 1, Integer::sum);
            }
            int nAmpl = conteo.getOrDefault("amplitud", 0);
            int nFrec = conteo.getOrDefault("frecuencia", 0);
            int nVent = conteo.getOrDefault("ventana", 0);
            int nCon  = conteo.getOrDefault("con", 0);
            boolean soloCon = conteo.keySet().stream().allMatch(k -> k.equals("con"));
            String nombre = op.toUpperCase();

            // Verifica la firma exigida para generadores de onda, promedios, máximos y sumas
            if (op.equals("seno") || op.equals("coseno") || op.equals("cuadrada")) {
                if (nAmpl != 1 || nFrec != 1 || nCon > 1
                    || c.parametros.size() != 2 + nCon
                    || (!soloCon && c.parametros.size() != 3)) {
                    err(errores, c.linea, "llamada con argumentos incorrectos: "
                        + nombre + " exige CON, AMPLITUD y FRECUENCIA. El CON= no se"
                        + " lee —un generador produce su valor a partir del reloj—"
                        + " pero declara que magnitud representa la onda, y sin el no"
                        + " hay unidad contra la que verificar la frecuencia.");
                }
            } else if (op.equals("promedio")) {
                if (c.parametros.size() != 2 || nCon != 1 || nVent != 1) {
                    err(errores, c.linea, "llamada con argumentos incorrectos: "
                        + "PROMEDIO exige CON y VENTANA (2 parametros), como en "
                        + "PROMEDIO(CON=voltaje, VENTANA=20).");
                }
            } else if (op.equals("maximo")) {
                if (c.parametros.size() != 2 || nCon != 1 || nVent != 1) {
                    err(errores, c.linea, "llamada con argumentos incorrectos: "
                        + "MAXIMO exige CON y VENTANA (2 parametros). El maximo va "
                        + "sobre una ventana de muestras, como PROMEDIO: sin "
                        + "ventana no se sabria sobre que intervalo se toma.");
                }
            } else if (op.equals("suma")) {
                if (!soloCon || nCon < 2) {
                    err(errores, c.linea, "llamada con argumentos incorrectos: "
                        + "SUMA exige 2 o mas CON (ej. SUMA(CON=a, CON=b)).");
                }
            }
        }
    }

    /** Regla 16: detecta división entre cero constante en expresiones de cálculos y reglas. */
    private void regla16DivisionPorCero(Programa programa, List<String> errores) {
        for (Calculo c : todosLosCalculos(programa)) {
            if (c.esExpresion()) {
                buscarDivisionPorCero(c.expresion, c.linea, programa.umbrales, errores);
            }
        }
        for (Regla r : programa.reglas) {
            for (Comparacion c : comparaciones(r.condicion)) {
                buscarDivisionPorCero(c.izquierda, r.linea, programa.umbrales, errores);
                buscarDivisionPorCero(c.derecha, r.linea, programa.umbrales, errores);
            }
        }
    }

    /** Recorre una {@link Expresion} reportando divisiones cuyo denominador constante evalúa a cero. */
    private void buscarDivisionPorCero(Expresion e, int linea,
                                       Map<String, Double> umbrales,
                                       List<String> errores) {
        if (e instanceof Binaria b) {
            if ("/".equals(b.operador)) {
                Double den = evaluar(b.derecha, umbrales);
                if (den != null && den == 0.0) {
                    err(errores, linea, "division entre cero constante: el"
                        + " denominador (" + b.derecha + ") vale 0.");
                }
            }
            buscarDivisionPorCero(b.izquierda, linea, umbrales, errores);
            buscarDivisionPorCero(b.derecha, linea, umbrales, errores);
        } else if (e instanceof Negacion n) {
            buscarDivisionPorCero(n.expresion, linea, umbrales, errores);
        } else if (e instanceof Abs a) {
            buscarDivisionPorCero(a.expresion, linea, umbrales, errores);
        }
    }

    /** Reglas 17-19: valida rango de umbrales, frecuencia observable (banda/Nyquist) y ventana mínima contra {@link TipoSensor}. */
    private void reglas17a19Fisica(Programa programa, List<String> errores) {
        Set<String> medibles = medibles(programa);
        double hzPrograma = frecuenciaMuestreo(programa);

        // Regla 17: umbral dentro del rango físico de su tipo
        for (Simbolo s : programa.simbolos.todos()) {
            if (s.clase() != Simbolo.Clase.UMBRAL) continue;
            TipoSensor t = s.tipo();
            if (t == null || s.valor() == null) continue;
            if (t.enRango(s.valor())) continue;
            err(errores, s.linea(), "el umbral '" + s.nombre() + "' (" + s.valor()
                + ") esta fuera del rango representable por un sensor "
                + t.etiqueta() + " [" + t.rangoMin() + ", " + t.rangoMax()
                + " " + t.unidad() + "].");
        }

        for (Calculo c : todosLosCalculos(programa)) {
            TipoSensor t = tipoDeLectura(c, programa);
            if (t == null) continue;

            for (Parametro p : c.parametros) {
                String nombre = p.nombre == null ? "" : p.nombre.toLowerCase();
                Double valor = numero(p.valor);
                if (valor == null || valor <= 0) continue;

                // Regla 18: frecuencia observable por el transductor y por Nyquist
                if (nombre.equals("frecuencia")) {
                    double limiteTransductor = t.bandaMaxima();
                    double limiteNyquist = hzPrograma / 2.0;
                    double limite = Math.min(limiteTransductor, limiteNyquist);
                    if (valor <= limite) continue;
                    String causa = limiteNyquist < limiteTransductor
                        ? "el programa muestrea cada " + programa.muestreo
                            + " s (" + formatoHz(hzPrograma) + " Hz), asi que por"
                            + " Nyquist no puede observar mas de "
                            + formatoHz(limiteNyquist) + " Hz"
                        : "el transductor solo sigue hasta "
                            + formatoHz(limiteTransductor) + " Hz";
                    err(errores, c.linea, "frecuencia (" + formatoHz(valor)
                        + " Hz) no observable en un sensor " + t.etiqueta() + ": "
                        + causa + ".");
                }

                // Regla 19: ventana igual o superior al mínimo físico del tipo
                if (nombre.equals("ventana") && valor < t.ventanaMinima()) {
                    double segundos = valor * t.periodoMuestreo();
                    err(errores, c.linea, "ventana (" + entero(valor)
                        + ") inferior al minimo fisico para " + t.etiqueta() + " ("
                        + t.ventanaMinima() + " muestras): con un transductor de "
                        + formatoHz(t.frecuenciaMuestreo()) + " Hz, " + entero(valor)
                        + " muestras cubren " + formatoSegundos(segundos)
                        + " y el sensor no puede responder tan rapido.");
                }
            }
        }
    }

    /** Formatea una frecuencia en Hz eliminando ceros decimales innecesarios. */
    private static String formatoHz(double hz) {
        if (hz == Math.floor(hz) && !Double.isInfinite(hz)) return String.valueOf((long) hz);
        return String.format("%.3f", hz).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** Formatea una duración en segundos o minutos para mensajes de diagnóstico. */
    private static String formatoSegundos(double s) {
        if (s < 1.0) return String.format("%.2f s", s);
        if (s < 60.0) return String.format("%.1f s", s);
        return String.format("%.1f min", s / 60.0);
    }

    /** Formatea un valor numérico sin decimales si es entero exacto. */
    private static String entero(double v) {
        return (v == Math.floor(v) && !Double.isInfinite(v))
            ? String.valueOf((long) v) : String.valueOf(v);
    }

    /** Regla 20: reporta sensores o señales derivadas no sintéticas sin tipo físico asignado. */
    private void regla20TiposAusentes(Programa programa, List<String> errores) {
        Set<String> sinTipo = new LinkedHashSet<>();
        for (Simbolo s : programa.simbolos.todos()) {
            if (esMedible(s) && s.tipo() == null && !esSintetica(programa, s.nombre())) {
                sinTipo.add(s.nombre());
            }
        }
        if (sinTipo.isEmpty()) return;

        for (String nombre : sinTipo) {
            Simbolo s = programa.simbolos.buscar(nombre);
            err(errores, s.linea(), "el sensor '" + nombre + "' no tiene tipo"
                + " declarado: no se pueden verificar unidades, rango ni"
                + " frecuencia sin el.");
        }
    }

    /** Regla 21: impide usar una señal derivada antes de la línea donde se calcula. */
    private void regla21OrdenDefinicion(Programa programa, List<String> errores) {
        for (Map.Entry<String, Integer> uso : usosDeSenales(programa).entrySet()) {
            Simbolo s = programa.simbolos.buscar(uso.getKey());
            if (s == null || s.clase() != Simbolo.Clase.SENAL) continue;
            if (uso.getValue() < s.linea()) {
                err(errores, uso.getValue(), "se usa '" + uso.getKey()
                    + "' antes de calcularlo: la senal se define en la linea "
                    + s.linea() + ", y hasta entonces no tiene valor. Los calculos"
                    + " se ejecutan en el orden en que estan escritos.");
            }
        }
    }

    /** Regla 22: prohíbe que una señal derivada dependa de sí misma en {@code calcular()}. */
    private void regla22Autodependencia(Programa programa, List<String> errores) {
        for (Calculo c : todosLosCalculos(programa)) {
            if (c.origenes().contains(c.destino)) {
                err(errores, c.linea, "autodependencia: '" + c.destino
                    + "' se calcula a partir de si mismo. El resultado se leeria"
                    + " de donde todavia no se ha escrito.");
            }
        }
    }

    /** Regla 23: impide comparar un canal contra un umbral declarado de otra magnitud física. */
    private void regla23UmbralDeOtraMagnitud(Programa programa,
                                             List<String> errores) {
        for (Regla r : programa.reglas) {
            for (Comparacion c : comparaciones(r.condicion)) {
                // Clasifica variables de ambos lados en umbrales y canales por magnitud
                Map<TipoSensor, String> umbrales = new LinkedHashMap<>();
                Map<TipoSensor, String> canales = new LinkedHashMap<>();

                for (String var : Expressiones.variables(c.izquierda)) {
                    agregarPorClase(programa, var, umbrales, canales);
                }
                for (String var : Expressiones.variables(c.derecha)) {
                    agregarPorClase(programa, var, umbrales, canales);
                }

                // Contrasta cada canal contra los umbrales buscando magnitudes incompatibles
                boolean reportado = false;
                for (Map.Entry<TipoSensor, String> ca : canales.entrySet()) {
                    for (Map.Entry<TipoSensor, String> u : umbrales.entrySet()) {
                        if (ca.getKey().equals(u.getKey())) continue;
                        err(errores, r.linea, "incompatibilidad de tipos: se compara '"
                            + ca.getValue() + "' (" + ca.getKey().etiqueta() + ") contra el"
                            + " umbral '" + u.getValue() + "' (" + u.getKey().etiqueta()
                            + "), que es de otra magnitud. El umbral nunca se cruza con"
                            + " este sensor, asi que la condicion nunca se cumple.");
                        reportado = true;
                    }
                }
                if (reportado) break;
            }
        }
    }

    /** Clasifica un identificador de {@link TablaSimbolos} en el mapa de umbrales o de canales por {@link TipoSensor}. */
    private void agregarPorClase(Programa programa, String var,
                                  Map<TipoSensor, String> umbrales,
                                  Map<TipoSensor, String> canales) {
        Simbolo s = programa.simbolos.buscar(var);
        TipoSensor m = programa.tipoDe(var);
        if (s == null || m == null) return;
        if (s.clase() == Simbolo.Clase.UMBRAL) umbrales.putIfAbsent(m, var);
        else canales.putIfAbsent(m, var);
    }

    /** Calcula la primera línea de uso de cada identificador en reglas, cálculos y bloques. */
    private Map<String, Integer> usosDeSenales(Programa programa) {
        Map<String, Integer> usos = new LinkedHashMap<>();

        // Registra usos en condiciones de reglas
        for (Regla r : programa.reglas) {
            for (String v : r.condicion.variables()) {
                usos.merge(v, r.linea, Math::min);
            }
        }

        // Registra usos de canales y variables en cálculos
        for (Calculo c : todosLosCalculos(programa)) {
            for (String canal : c.canales()) {
                usos.merge(canal, c.linea, Math::min);
            }
            if (c.esExpresion()) {
                for (String v : Expressiones.variables(c.expresion)) {
                    usos.merge(v, c.linea, Math::min);
                }
            }
            for (Parametro p : c.parametros) {
                if (p.nombre != null && p.nombre.equalsIgnoreCase("con")) {
                    usos.merge(p.valor, c.linea, Math::min);
                }
            }
        }

        // Registra usos en bloques condicionales y asignaciones a actuadores
        for (Sentencia s : programa.sentencias) {
            if (s instanceof SiBloque || s instanceof AsignacionActuador) {
                recolectarUsosSentencia(s, usos);
            }
        }
        return usos;
    }

    /** Registra recursivamente la primera línea de uso de cada variable en una {@link Sentencia}. */
    private void recolectarUsosSentencia(Sentencia s, Map<String, Integer> usos) {
        if (s == null) return;
        if (s instanceof AsignacionActuador a) {
            for (String v : Expressiones.variables(a.expresion)) {
                usos.merge(v, a.linea, Math::min);
            }
        } else if (s instanceof SiBloque sb) {
            if (sb.condicion != null) {
                for (String v : sb.condicion.variables()) {
                    usos.merge(v, sb.linea, Math::min);
                }
            }
            recolectarUsosSentencia(sb.entonces, usos);
            recolectarUsosSentencia(sb.sino, usos);
        } else if (s instanceof Bloque b) {
            for (Sentencia hija : b.sentencias) recolectarUsosSentencia(hija, usos);
        } else if (s instanceof Regla r) {
            if (r.condicion != null) {
                for (String v : r.condicion.variables()) {
                    usos.merge(v, r.linea, Math::min);
                }
            }
        }
    }

    /** Reporta un error si el mapa contiene más de un {@link TipoSensor} incompatible en el mismo contexto. */
    private boolean reportarMagnitudes(List<String> errores, int linea,
                                       String contexto,
                                       Map<TipoSensor, String> vistas) {
        if (vistas.size() < 2) return false;
        Iterator<Map.Entry<TipoSensor, String>> it = vistas.entrySet().iterator();
        Map.Entry<TipoSensor, String> a = it.next();
        Map.Entry<TipoSensor, String> b = it.next();
        err(errores, linea, contexto + " combina senales de magnitudes"
            + " incompatibles: '" + a.getValue() + "' (" + a.getKey().etiqueta()
            + ") y '" + b.getValue() + "' (" + b.getKey().etiqueta() + ").");
        return true;
    }

    /** Evalúa una {@link Expresion} constante sustituyendo umbrales conocidos, o devuelve {@code null}. */
    private Double evaluar(Expresion e, Map<String, Double> umbrales) {
        if (e == null) return null;
        if (e instanceof Numero n) return n.valor;
        if (e instanceof Variable v) return umbrales.get(v.nombre);
        if (e instanceof Negacion n) {
            Double x = evaluar(n.expresion, umbrales);
            return x == null ? null : -x;
        }
        if (e instanceof Abs a) {
            Double x = evaluar(a.expresion, umbrales);
            return x == null ? null : Math.abs(x);
        }
        if (e instanceof Binaria b) {
            if (esRelacional(b.operador)) return null;
            Double izq = evaluar(b.izquierda, umbrales);
            Double der = evaluar(b.derecha, umbrales);
            if (izq == null || der == null) return null;
            return switch (b.operador) {
                case "+" -> izq + der;
                case "-" -> izq - der;
                case "*" -> izq * der;
                case "/" -> der == 0 ? null : izq / der;
                default -> null;
            };
        }
        return null;
    }

    /** Delega en {@link Intervalos#deOperador} para construir los intervalos de una comparación. */
    private List<Intervalo> intervalo(String op, double c) {
        return Intervalos.deOperador(op, c);
    }

    /** Delega en {@link Intervalos#solapan} para comprobar si dos listas de intervalos se intersecan. */
    private boolean solapan(List<Intervalo> a, List<Intervalo> b) {
        return Intervalos.solapan(a, b);
    }

    /** Convierte un lexema numérico a {@code Double}, o devuelve {@code null} si no es válido. */
    private static Double numero(String lexema) {
        if (lexema == null) return null;
        try {
            return Double.parseDouble(lexema);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}