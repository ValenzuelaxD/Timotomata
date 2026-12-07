package timotomata.intermedio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import timotomata.parser.ast.Abs;
import timotomata.parser.ast.AsignacionActuador;
import timotomata.parser.ast.AsignacionEstado;
import timotomata.parser.ast.Binaria;
import timotomata.parser.ast.Bloque;
import timotomata.parser.ast.Calculo;
import timotomata.parser.ast.Comparacion;
import timotomata.parser.ast.Condicion;
import timotomata.parser.ast.Conector;
import timotomata.parser.ast.EstadoActual;
import timotomata.parser.ast.Expresion;
import timotomata.parser.ast.LiteralEstado;
import timotomata.parser.ast.Negacion;
import timotomata.parser.ast.Negado;
import timotomata.parser.ast.Numero;
import timotomata.parser.ast.Parametro;
import timotomata.parser.ast.Programa;
import timotomata.parser.ast.Regla;
import timotomata.parser.ast.Sentencia;
import timotomata.parser.ast.SiBloque;
import timotomata.parser.ast.Variable;
import timotomata.simbolos.Simbolo;

/**
 * Traduce un AST {@link Programa} validado a una {@link TablaCuadruplos} de instrucciones {@link Cuadruplo}.
 * Recibe el programa del {@code Parser}/{@code AnalizadorSemantico} y produce el código intermedio para {@code OptimizadorCuadruplos}.
 */
public final class GeneradorCuadruplos {

    // Constantes de nombres internos y estado de construcción de la tabla
    private static final String ESTADO = "estado";
    private static final String ETIQUETA_FIN = "FIN";

    private TablaCuadruplos tabla;
    private boolean emitioGotoFin;

    /** Traduce el programa completo a cuádruplos; devuelve tabla vacía si es {@code null}. */
    public TablaCuadruplos generar(Programa programa) {
        emitioGotoFin = false;
        if (programa == null) {
            tabla = new TablaCuadruplos();
            return tabla;
        }

        // Inicializa la tabla reservando los nombres declarados por el usuario
        List<String> nombresUsuario = new ArrayList<>();
        for (Simbolo s : programa.simbolos.todos()) {
            nombresUsuario.add(s.nombre());
        }
        tabla = new TablaCuadruplos(nombresUsuario);

        // Recolecta y ordena por línea las inicializaciones de muestreo, umbrales y estado
        /** Registro local para ordenar inicializaciones de muestreo, umbrales y estado por línea. */
        record Inicializacion(String valor, String destino, int linea) {}
        List<Inicializacion> inits = new ArrayList<>();

        if (programa.muestreo != null) {
            inits.add(new Inicializacion(
                literal(programa.muestreo), "muestreo", programa.lineaMuestreo));
        }

        for (Map.Entry<String, Double> e : programa.umbrales.entrySet()) {
            Simbolo s = programa.simbolos.buscar(e.getKey());
            int ln = s != null ? s.linea() : 0;
            inits.add(new Inicializacion(literal(e.getValue()), e.getKey(), ln));
        }

        if (programa.estadoInicial != null) {
            inits.add(new Inicializacion(
                estado(programa.estadoInicial), ESTADO, programa.lineaEstadoInicial));
        }

        inits.sort(Comparator.comparingInt(Inicializacion::linea));
        for (Inicializacion init : inits) {
            tabla.emitir("=", init.valor(), null, init.destino(), init.linea());
        }

        // Detecta si el programa usa bloques estructurados/actuadores para elegir el modo de emisión
        boolean usaEstructurado = false;
        for (Sentencia s : programa.sentencias) {
            if (s instanceof SiBloque || s instanceof AsignacionActuador) {
                usaEstructurado = true;
                break;
            }
        }

        // Emite el cuerpo en modo estructurado o clásico (cálculos + reglas + defecto)
        if (usaEstructurado) {
            if (programa.estadoPorDefecto != null && programa.estadoInicial == null) {
                tabla.emitir("=", estado(programa.estadoPorDefecto), null, ESTADO,
                    programa.lineaEstadoPorDefecto);
            }
            for (Sentencia s : programa.sentencias) {
                generarSentencia(s, true);
            }
        } else {
            for (Calculo calculo : programa.calculos) {
                generarCalculo(calculo);
            }
            for (Regla regla : programa.reglas) {
                generarRegla(regla);
            }

            if (programa.estadoPorDefecto != null) {
                tabla.emitir("=", estado(programa.estadoPorDefecto), null, ESTADO,
                    programa.lineaEstadoPorDefecto);
            }
        }

        if (emitioGotoFin) {
            tabla.emitir("LABEL", null, null, ETIQUETA_FIN, 0);
        }

        return tabla;
    }

    /** Emite en {@link TablaCuadruplos} los cuádruplos correspondientes a cualquier {@link Sentencia}. */
    private void generarSentencia(Sentencia s, boolean enBloque) {
        if (s == null) return;

        // Despacha cálculos, reglas y asignaciones directas
        if (s instanceof Calculo c) {
            generarCalculo(c);
        } else if (s instanceof Regla r) {
            if (enBloque) {
                generarReglaEnBloque(r);
            } else {
                generarRegla(r);
            }
        } else if (s instanceof AsignacionEstado ae) {
            tabla.emitir("=", estado(ae.estado), null, ESTADO, ae.linea);
        } else if (s instanceof AsignacionActuador aa) {
            String valor = generarExpresion(aa.expresion);
            tabla.emitir("=", valor, null, aa.actuador, aa.linea);
        }
        // Despacha bloques anidados y condicionales estructurados
        else if (s instanceof Bloque b) {
            for (Sentencia hija : b.sentencias) {
                generarSentencia(hija, true);
            }
        } else if (s instanceof SiBloque sb) {
            generarSiBloque(sb);
        }
    }

    /** Emite los cuádruplos de una {@link Sentencia} fuera de un bloque estructurado. */
    private void generarSentencia(Sentencia s) {
        generarSentencia(s, false);
    }

    /** Regla corta `si cond entonces estado = X [sino estado = Y];` dentro de un bloque. */
    private void generarReglaEnBloque(Regla regla) {
        String condicion = generarCondicion(regla.condicion);
        String etiquetaFalsa = tabla.nuevaEtiqueta();
        tabla.emitir("JF", condicion, null, etiquetaFalsa, regla.linea);
        tabla.emitir("=", estado(regla.estado), null, ESTADO, regla.linea);

        // Emite rama alternativa si existe o cierra la etiqueta falsa
        if (regla.tieneRamaSino()) {
            String etiquetaFin = tabla.nuevaEtiqueta();
            tabla.emitir("GOTO", null, null, etiquetaFin, regla.linea);
            tabla.emitir("LABEL", null, null, etiquetaFalsa, regla.linea);
            tabla.emitir("=", estado(regla.estadoSino), null, ESTADO, regla.linea);
            tabla.emitir("LABEL", null, null, etiquetaFin, regla.linea);
        } else {
            tabla.emitir("LABEL", null, null, etiquetaFalsa, regla.linea);
        }
    }

    /** Traduce un bloque condicional {@link SiBloque} con saltos condicionales y etiquetas. */
    private void generarSiBloque(SiBloque sb) {
        String condicion = generarCondicion(sb.condicion);
        String etiquetaFalsa = tabla.nuevaEtiqueta();

        tabla.emitir("JF", condicion, null, etiquetaFalsa, sb.linea);
        generarSentencia(sb.entonces, true);

        // Emite bloque sino con etiqueta de cierre si existe rama alternativa
        if (sb.sino != null) {
            String etiquetaFinSi = tabla.nuevaEtiqueta();
            tabla.emitir("GOTO", null, null, etiquetaFinSi, sb.linea);
            tabla.emitir("LABEL", null, null, etiquetaFalsa, sb.linea);
            generarSentencia(sb.sino, true);
            tabla.emitir("LABEL", null, null, etiquetaFinSi, sb.linea);
        } else {
            tabla.emitir("LABEL", null, null, etiquetaFalsa, sb.linea);
        }
    }

    /** Emite los cuádruplos de un {@link Calculo} por expresión u operación y asigna su destino. */
    private void generarCalculo(Calculo calculo) {
        if (calculo == null) return;

        if (calculo.esExpresion()) {
            String valor = generarExpresion(calculo.expresion);
            tabla.emitir("=", valor, null, calculo.destino, calculo.linea);
        } else if (calculo.esOperacion()) {
            String valor = generarOperacion(calculo);
            tabla.emitir("=", valor, null, calculo.destino, calculo.linea);
        }
    }

    /** Emite una operación nombrada (PROMEDIO, MAXIMO, generadores de onda o SUMA encadenada) y devuelve su temporal. */
    private String generarOperacion(Calculo calculo) {
        String op = calculo.operacion == null
            ? "?" : calculo.operacion.toUpperCase(Locale.ROOT);

        // Selecciona los operandos según la categoría de la operación
        switch (calculo.operacion == null ? "" : calculo.operacion.toLowerCase(Locale.ROOT)) {
            case "promedio":
            case "maximo":
                return emitirTemporal(op, calculo.canal(),
                    parametro(calculo, "ventana"), calculo.linea);

            case "seno":
            case "coseno":
            case "cuadrada":
                return emitirTemporal(op, parametro(calculo, "amplitud"),
                    parametro(calculo, "frecuencia"), calculo.linea);

            case "suma": {
                // Encadena los canales de SUMA en cuádruplos binarios sucesivos
                List<String> canales = calculo.canales();
                if (canales.size() < 2) {
                    return emitirTemporal(op, canales.isEmpty() ? null : canales.get(0),
                        null, calculo.linea);
                }
                String acumulado = canales.get(0);
                for (int i = 1; i < canales.size(); i++) {
                    acumulado = emitirTemporal(op, acumulado, canales.get(i), calculo.linea);
                }
                return acumulado;
            }

            default:
                return emitirTemporal(op, null, null, calculo.linea);
        }
    }

    /** Reserva un temporal en {@link TablaCuadruplos}, emite la operación y devuelve su nombre. */
    private String emitirTemporal(String op, String arg1, String arg2, int linea) {
        String temporal = tabla.nuevoTemporal();
        tabla.emitir(op, arg1, arg2, temporal, linea);
        return temporal;
    }

    /** Busca el valor de un {@link Parametro} por nombre dentro de un {@link Calculo}. */
    private static String parametro(Calculo calculo, String nombre) {
        for (Parametro p : calculo.parametros) {
            if (p.nombre != null && p.nombre.equalsIgnoreCase(nombre)) {
                return p.valor;
            }
        }
        return null;
    }

    /** Traduce recursivamente una {@link Expresion} a cuádruplos y devuelve el operando resultado. */
    private String generarExpresion(Expresion expresion) {
        if (expresion == null) return null;

        // Resuelve hojas: literales numéricos, variables y referencias de estado
        if (expresion instanceof Numero numero) {
            return literal(numero.valor);
        }
        if (expresion instanceof Variable variable) {
            return variable.nombre;
        }
        if (expresion instanceof EstadoActual) {
            return ESTADO;
        }
        if (expresion instanceof LiteralEstado literalEstado) {
            return estado(literalEstado.nombre);
        }

        // Emite operaciones unarias (NEG, ABS) y binarias aritméticas
        if (expresion instanceof Negacion negacion) {
            String operando = generarExpresion(negacion.expresion);
            String temporal = tabla.nuevoTemporal();
            tabla.emitir("NEG", operando, null, temporal, negacion.linea);
            return temporal;
        }
        if (expresion instanceof Abs abs) {
            String operando = generarExpresion(abs.expresion);
            String temporal = tabla.nuevoTemporal();
            tabla.emitir("ABS", operando, null, temporal, abs.linea);
            return temporal;
        }
        if (expresion instanceof Binaria binaria) {
            String izquierda = generarExpresion(binaria.izquierda);
            String derecha = generarExpresion(binaria.derecha);
            String temporal = tabla.nuevoTemporal();
            tabla.emitir(binaria.operador, izquierda, derecha, temporal, binaria.linea);
            return temporal;
        }
        return "?";
    }

    /** Traduce recursivamente una {@link Condicion} booleana o relacional y devuelve su temporal. */
    private String generarCondicion(Condicion condicion) {
        if (condicion == null) return null;

        // Emite comparaciones relacionales y conectores booleanos (AND, OR, NOT)
        if (condicion instanceof Comparacion comparacion) {
            String izquierda = generarExpresion(comparacion.izquierda);
            String derecha = generarExpresion(comparacion.derecha);
            String temporal = tabla.nuevoTemporal();
            tabla.emitir(comparacion.operador, izquierda, derecha, temporal,
                comparacion.linea);
            return temporal;
        }
        if (condicion instanceof Conector conector) {
            String izquierda = generarCondicion(conector.izquierda);
            String derecha = generarCondicion(conector.derecha);
            String temporal = tabla.nuevoTemporal();
            String op = conector.tipo == Conector.Tipo.Y ? "AND" : "OR";
            tabla.emitir(op, izquierda, derecha, temporal, conector.linea);
            return temporal;
        }
        if (condicion instanceof Negado negado) {
            String operando = generarCondicion(negado.condicion);
            String temporal = tabla.nuevoTemporal();
            tabla.emitir("NOT", operando, null, temporal, negado.linea);
            return temporal;
        }
        return "?";
    }

    /** Emite una regla de nivel superior: la rama verdadera asigna estado y salta a {@code FIN}. */
    private void generarRegla(Regla regla) {
        String condicion = generarCondicion(regla.condicion);
        String etiquetaVerdadera = tabla.nuevaEtiqueta();
        tabla.emitir("JT", condicion, null, etiquetaVerdadera, regla.linea);

        // Emite el salto a la rama falsa/siguiente y el bloque ganador hacia FIN
        if (regla.tieneRamaSino()) {
            String etiquetaFalsa = tabla.nuevaEtiqueta();
            tabla.emitir("GOTO", null, null, etiquetaFalsa, regla.linea);

            tabla.emitir("LABEL", null, null, etiquetaVerdadera, regla.linea);
            tabla.emitir("=", estado(regla.estado), null, ESTADO, regla.linea);
            tabla.emitir("GOTO", null, null, ETIQUETA_FIN, regla.linea);
            emitioGotoFin = true;

            tabla.emitir("LABEL", null, null, etiquetaFalsa, regla.linea);
            tabla.emitir("=", estado(regla.estadoSino), null, ESTADO, regla.linea);
        } else {
            String etiquetaSiguiente = tabla.nuevaEtiqueta();
            tabla.emitir("GOTO", null, null, etiquetaSiguiente, regla.linea);

            tabla.emitir("LABEL", null, null, etiquetaVerdadera, regla.linea);
            tabla.emitir("=", estado(regla.estado), null, ESTADO, regla.linea);
            tabla.emitir("GOTO", null, null, ETIQUETA_FIN, regla.linea);
            emitioGotoFin = true;

            tabla.emitir("LABEL", null, null, etiquetaSiguiente, regla.linea);
        }
    }

    /** Formatea un literal numérico como entero si no tiene parte decimal. */
    private static String literal(double valor) {
        if (!Double.isInfinite(valor) && !Double.isNaN(valor)
                && valor == Math.rint(valor)) {
            return String.valueOf((long) valor);
        }
        return String.valueOf(valor);
    }

    /** Normaliza el nombre de un estado a mayúsculas. */
    private static String estado(String valor) {
        return valor == null ? null : valor.toUpperCase(Locale.ROOT);
    }
}
