package timotomata.optimizacion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import timotomata.intermedio.Cuadruplo;
import timotomata.intermedio.TablaCuadruplos;

/**
 * Optimizador de código intermedio sobre tablas de cuádruplos.
 *
 * En palabras simples: recibe la lista de cuádruplos que generó el compilador,
 * la copia, le aplica varias limpiezas (como quitar cuentas innecesarias),
 * repite esas limpiezas hasta que ya no cambie nada, y devuelve el resultado
 * con las métricas. La tabla original NUNCA se modifica.
 *
 * Orden de las limpiezas en cada vuelta:
 *   1) propagar constantes  2) plegar constantes  3) simplificar álgebra
 *   4) reducir fuerza       5) mirilla            6) subexpresiones comunes
 *   7) propagar copias      8) eliminar código muerto
 */
public final class OptimizadorCuadruplos {

    // ---------- Constantes de control ----------

    // Si en 12 vueltas no se estabiliza, se corta para no quedar en un ciclo infinito.
    private static final int MAX_PASADAS = 12;

    // Nombres que SIEMPRE deben sobrevivir aunque nadie los lea.
    private static final String ESTADO = "estado";
    private static final String MUESTREO = "muestreo";

    // Operadores que controlan el flujo del programa (no calculan valores).
    private static final Set<String> OPS_CONTROL = Set.of("LABEL", "GOTO", "JT", "JF");

    // Operadores "puros": si se repiten con los mismos datos, se puede reutilizar el resultado.
    private static final Set<String> OPS_PURAS_CSE = Set.of(
        "+", "-", "*", "/", "NEG", "ABS",
        ">", "<", ">=", "<=", "==", "!=",
        "AND", "OR", "NOT", "SUMA"
    );

    // Operadores donde el orden de los operandos da igual (a+b = b+a).
    private static final Set<String> OPS_CONMUTATIVAS = Set.of(
        "+", "*", "==", "!=", "AND", "OR", "SUMA"
    );

    // ---------- Estado de protección ----------

    // Símbolos que no se pueden borrar ni usar como temporales.
    private Set<String> salidasProtegidas = Set.of(ESTADO, MUESTREO);
    private Set<String> simbolosUsuario = Set.of();

    // ---------- Contadores de cuántas veces se aplicó cada técnica ----------
    private int cPropagacionCte;
    private int cPlegadoCte;
    private int cSimplificacionAlg;
    private int cReduccionFuerza;
    private int cSubexprComunes;
    private int cPropagacionCopias;
    private int cMirillaSaltos;
    private int cMirillaFusiones;
    private int cCodigoMuerto;

    // ==========================================================
    //  API PÚBLICA
    // ==========================================================

    /** Versión simple: optimiza sin protecciones extra. */
    public ResultadoOptimizacion optimizar(TablaCuadruplos original) {
        return optimizar(original, Set.of(), Set.of());
    }

    /**
     * Optimiza protegiendo ciertos nombres como "salidas vivas"
     * (por ejemplo, los actuadores declarados por el usuario).
     */
    public ResultadoOptimizacion optimizar(
            TablaCuadruplos original, Collection<String> salidasVivas) {
        return optimizar(original, salidasVivas, Set.of());
    }

    /**
     * Optimiza protegiendo salidas vivas y evitando tratar nombres del usuario
     * (por ejemplo, un sensor llamado "t0") como temporales del compilador.
     */
    public ResultadoOptimizacion optimizar(
            TablaCuadruplos original,
            Collection<String> salidasVivas,
            Collection<String> nombresUsuario) {

        // 1) Armar el conjunto de símbolos que no se pueden borrar.
        Set<String> protegidas = new HashSet<>();
        protegidas.add(ESTADO);
        protegidas.add(MUESTREO);
        if (salidasVivas != null) {
            protegidas.addAll(salidasVivas);
        }
        this.salidasProtegidas = protegidas;

        // 2) Símbolos del usuario: se suman a los protegidos porque tampoco
        //    deben renombrarse como si fueran temporales.
        Set<String> usuario = new HashSet<>(protegidas);
        if (nombresUsuario != null) {
            usuario.addAll(nombresUsuario);
        }
        this.simbolosUsuario = usuario;

        // 3) Reiniciar los contadores de esta ejecución.
        cPropagacionCte = 0;
        cPlegadoCte = 0;
        cSimplificacionAlg = 0;
        cReduccionFuerza = 0;
        cSubexprComunes = 0;
        cPropagacionCopias = 0;
        cMirillaSaltos = 0;
        cMirillaFusiones = 0;
        cCodigoMuerto = 0;

        // 4) Si la tabla está vacía (o es null), devolver un resultado vacío.
        if (original == null || original.size() == 0) {
            TablaCuadruplos vacia = original == null ? new TablaCuadruplos() : original;
            return new ResultadoOptimizacion(vacia, new TablaCuadruplos(), 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0);
        }

        // 5) Copiar los cuádruplos a una lista mutable.
        //    Se usa "Inst" porque los Cuadruplos de la tabla son inmutables.
        List<Inst> lista = new ArrayList<>(original.size());
        for (Cuadruplo c : original.cuadruplos()) {
            lista.add(new Inst(c.op, c.arg1, c.arg2, c.resultado, c.linea));
        }

        // 6) Repetir todas las limpiezas hasta que ninguna cambie nada.
        //    "cambio" es verdadero si al menos una pasada modificó algo.
        int pasadas = 0;
        boolean cambio = true;
        while (cambio && pasadas < MAX_PASADAS) {
            pasadas++;
            cambio = false;
            cambio |= propagarConstantes(lista);
            cambio |= plegarConstantes(lista);
            cambio |= simplificarAlgebraicamente(lista);
            cambio |= reducirFuerza(lista);
            cambio |= optimizarMirilla(lista);
            cambio |= eliminarSubexpresionesComunes(lista);
            cambio |= propagarCopias(lista);
            cambio |= eliminarCodigoMuerto(lista);
        }

        // 7) Renumerar temporales y etiquetas para que queden ordenados (t0, t1... L1, L2...).
        renombrarTemporalesYEtiquetas(lista);

        // 8) Convertir la lista mutable de vuelta a una TablaCuadruplos nueva.
        TablaCuadruplos optimizada = new TablaCuadruplos();
        for (Inst inst : lista) {
            optimizada.emitir(inst.op, inst.arg1, inst.arg2, inst.res, inst.linea);
        }

        // 9) Empaquetar todo en el resultado con las métricas.
        return new ResultadoOptimizacion(
            original,
            optimizada,
            pasadas,
            cPropagacionCte,
            cPlegadoCte,
            cSimplificacionAlg,
            cReduccionFuerza,
            cSubexprComunes,
            cPropagacionCopias,
            cMirillaSaltos,
            cMirillaFusiones,
            cCodigoMuerto
        );
    }

    // ==========================================================
    //  1) PROPAGACIÓN DE CONSTANTES
    //  Reemplaza "x" por su valor constante cuando se sabe de antemano.
    // ==========================================================
    private boolean propagarConstantes(List<Inst> lista) {

        // a) Contar cuántas veces se escribe cada símbolo.
        //    Si se escribe UNA sola vez en el prólogo, es una constante del programa.
        Map<String, Integer> escrituras = new HashMap<>();
        for (Inst i : lista) {
            if (!OPS_CONTROL.contains(i.op) && i.res != null) {
                escrituras.merge(i.res, 1, Integer::sum);
            }
        }

        // globales: constantes que aplican en todo el programa.
        // locales : constantes que solo valen dentro del bloque actual.
        Map<String, String> globales = new HashMap<>();
        Map<String, String> locales = new HashMap<>();
        boolean enPrologo = true;
        boolean cambio = false;

        for (Inst i : lista) {

            // b) Si es una instrucción de control:
            //    - al salir del prólogo ya no se guardan constantes globales nuevas
            //    - al llegar a un LABEL empieza un bloque nuevo (se borran las locales)
            //    - en JT/JF se puede reemplazar la condición por su valor constante
            if (OPS_CONTROL.contains(i.op)) {
                enPrologo = false;
                if ("LABEL".equals(i.op)) {
                    locales.clear();
                    continue;
                }
                if (("JT".equals(i.op) || "JF".equals(i.op)) && i.arg1 != null) {
                    String val = locales.getOrDefault(i.arg1, globales.get(i.arg1));
                    if (val != null) {
                        i.arg1 = val;
                        cPropagacionCte++;
                        cambio = true;
                    }
                }
                continue;
            }

            // c) Reemplazar los operandos por su valor constante, si se conoce.
            //    Primero busca en las locales y si no está, en las globales.
            if (i.arg1 != null) {
                String val = locales.getOrDefault(i.arg1, globales.get(i.arg1));
                if (val != null) {
                    i.arg1 = val;
                    cPropagacionCte++;
                    cambio = true;
                }
            }
            if (i.arg2 != null) {
                String val = locales.getOrDefault(i.arg2, globales.get(i.arg2));
                if (val != null) {
                    i.arg2 = val;
                    cPropagacionCte++;
                    cambio = true;
                }
            }

            // d) Después de escribir en "res", actualizar lo que sabemos:
            //    - se olvida cualquier constante anterior de ese símbolo
            //    - si es una asignación "res = numero", se registra como constante
            if (i.res != null) {
                locales.remove(i.res);
                if ("=".equals(i.op) && i.arg1 != null
                        && !salidasProtegidas.contains(i.res)
                        && esNumero(i.arg1)) {
                    // Si se escribe una sola vez antes de cualquier LABEL,
                    // se considera constante global; si no, constante local.
                    if (enPrologo && escrituras.getOrDefault(i.res, 0) == 1) {
                        globales.put(i.res, i.arg1);
                    } else {
                        locales.put(i.res, i.arg1);
                    }
                }
            }
        }
        return cambio;
    }

    // ==========================================================
    //  2) PLEGADO DE CONSTANTES
    //  Calcula en compilación las cuentas que ya tienen números.
    //  Ejemplo: 3 * 4  ->  12
    // ==========================================================
    private boolean plegarConstantes(List<Inst> lista) {
        boolean cambio = false;
        for (int idx = 0; idx < lista.size(); idx++) {
            Inst i = lista.get(idx);

            // a) Salto condicional con condición constante:
            //    - si siempre salta   -> se vuelve GOTO
            //    - si nunca salta     -> se borra la instrucción
            if (("JT".equals(i.op) || "JF".equals(i.op)) && esNumero(i.arg1)) {
                boolean verdadero = parseNumero(i.arg1) != 0.0;
                boolean salta = "JT".equals(i.op) ? verdadero : !verdadero;
                if (salta) {
                    i.op = "GOTO";
                    i.arg1 = null;
                    i.arg2 = null;
                } else {
                    lista.remove(idx);
                    idx--;
                }
                cPlegadoCte++;
                cambio = true;
                continue;
            }

            // b) Operador unario con número: NEG, ABS o NOT.
            if (("NEG".equals(i.op) || "ABS".equals(i.op) || "NOT".equals(i.op))
                    && esNumero(i.arg1)) {
                double a = parseNumero(i.arg1);
                String valor = switch (i.op) {
                    case "NEG" -> literal(-a);
                    case "ABS" -> literal(Math.abs(a));
                    case "NOT" -> a == 0.0 ? "1" : "0";
                    default -> null;
                };
                if (valor != null) {
                    // El resultado se guarda con una asignación simple.
                    i.op = "=";
                    i.arg1 = valor;
                    i.arg2 = null;
                    cPlegadoCte++;
                    cambio = true;
                }
                continue;
            }

            // c) Operador binario con dos números: se calcula el resultado ya mismo.
            if (esNumero(i.arg1) && esNumero(i.arg2)) {
                double a = parseNumero(i.arg1);
                double b = parseNumero(i.arg2);
                String valor = switch (i.op) {
                    case "+", "SUMA" -> literal(a + b);
                    case "-" -> literal(a - b);
                    case "*" -> literal(a * b);
                    // División entre cero no se toca: se devuelve null.
                    case "/" -> b != 0.0 ? literal(a / b) : null;
                    case ">" -> a > b ? "1" : "0";
                    case "<" -> a < b ? "1" : "0";
                    case ">=" -> a >= b ? "1" : "0";
                    case "<=" -> a <= b ? "1" : "0";
                    case "==" -> a == b ? "1" : "0";
                    case "!=" -> a != b ? "1" : "0";
                    case "AND" -> (a != 0.0 && b != 0.0) ? "1" : "0";
                    case "OR" -> (a != 0.0 || b != 0.0) ? "1" : "0";
                    default -> null;
                };
                if (valor != null) {
                    i.op = "=";
                    i.arg1 = valor;
                    i.arg2 = null;
                    cPlegadoCte++;
                    cambio = true;
                }
            }
        }
        return cambio;
    }

    // ==========================================================
    //  3) SIMPLIFICACIÓN ALGEBRAICA
    //  Quita operaciones que no cambian el resultado:
    //  x+0, x-0, x*1, x*0, x/1, x-x, AND/OR con 0 y 1, dobles negaciones.
    // ==========================================================
    private boolean simplificarAlgebraicamente(List<Inst> lista) {
        boolean cambio = false;

        // Recuerda la última definición de cada símbolo DENTRO del bloque actual.
        Map<String, Inst> definicionEnBloque = new HashMap<>();

        for (Inst i : lista) {

            // Al empezar un bloque nuevo se olvida lo anterior.
            if ("LABEL".equals(i.op)) {
                definicionEnBloque.clear();
                continue;
            }

            // "reemplazo" guarda el símbolo/valor que sustituye la operación.
            // Si queda null, la operación se deja como está.
            String reemplazo = null;

            // a) Suma: x+0 = x  y  0+x = x
            if ("+".equals(i.op) || "SUMA".equals(i.op)) {
                if (esCero(i.arg2)) reemplazo = i.arg1;
                else if (esCero(i.arg1)) reemplazo = i.arg2;
            }
            // b) Resta: x-0 = x  y  x-x = 0
            else if ("-".equals(i.op)) {
                if (esCero(i.arg2)) reemplazo = i.arg1;
                else if (i.arg1 != null && i.arg1.equals(i.arg2)) reemplazo = "0";
            }
            // c) Multiplicación: x*1 = x, 1*x = x, x*0 = 0
            else if ("*".equals(i.op)) {
                if (esUno(i.arg2)) reemplazo = i.arg1;
                else if (esUno(i.arg1)) reemplazo = i.arg2;
                else if (esCero(i.arg1) || esCero(i.arg2)) reemplazo = "0";
            }
            // d) División: x/1 = x
            else if ("/".equals(i.op)) {
                if (esUno(i.arg2)) reemplazo = i.arg1;
            }
            // e) AND: x AND 1 = x, 1 AND x = x, x AND 0 = 0
            else if ("AND".equals(i.op)) {
                if (esUno(i.arg2)) reemplazo = i.arg1;
                else if (esUno(i.arg1)) reemplazo = i.arg2;
                else if (esCero(i.arg1) || esCero(i.arg2)) reemplazo = "0";
            }
            // f) OR: x OR 0 = x, 0 OR x = x, x OR 1 = 1
            else if ("OR".equals(i.op)) {
                if (esCero(i.arg2)) reemplazo = i.arg1;
                else if (esCero(i.arg1)) reemplazo = i.arg2;
                else if (esUno(i.arg1) || esUno(i.arg2)) reemplazo = "1";
            }
            // g) Doble NOT: NOT(NOT x) = x
            else if ("NOT".equals(i.op) && i.arg1 != null) {
                Inst prev = definicionEnBloque.get(i.arg1);
                if (prev != null && "NOT".equals(prev.op)) {
                    reemplazo = prev.arg1;
                }
            }
            // h) Doble negación: NEG(NEG x) = x
            else if ("NEG".equals(i.op) && i.arg1 != null) {
                Inst prev = definicionEnBloque.get(i.arg1);
                if (prev != null && "NEG".equals(prev.op)) {
                    reemplazo = prev.arg1;
                }
            }

            // Si se encontró una simplificación, se cambia por "res = reemplazo".
            if (reemplazo != null) {
                i.op = "=";
                i.arg1 = reemplazo;
                i.arg2 = null;
                cSimplificacionAlg++;
                cambio = true;
            }

            // Actualizar las definiciones del bloque:
            // si el símbolo se reescribió, las definiciones viejas que lo usaban ya no valen.
            if (!OPS_CONTROL.contains(i.op) && i.res != null) {
                String escrito = i.res;
                definicionEnBloque.entrySet().removeIf(e ->
                    escrito.equals(e.getValue().arg1) || escrito.equals(e.getValue().arg2));
                // No guardar si la instrucción se define a sí misma (x = x + 1).
                if (!escrito.equals(i.arg1) && !escrito.equals(i.arg2)) {
                    definicionEnBloque.put(escrito, i);
                }
            }
        }
        return cambio;
    }

    // ==========================================================
    //  4) REDUCCIÓN DE FUERZA
    //  Cambia operaciones "caras" por otras más baratas.
    // ==========================================================
    private boolean reducirFuerza(List<Inst> lista) {
        boolean cambio = false;
        for (Inst i : lista) {

            // a) Multiplicar por 2 = sumar el valor consigo mismo.
            //    x*2 -> x+x   y   2*x -> x+x
            if ("*".equals(i.op)) {
                if (esValor(i.arg2, 2.0) && !esNumero(i.arg1)) {
                    i.op = "+";
                    i.arg2 = i.arg1;
                    cReduccionFuerza++;
                    cambio = true;
                } else if (esValor(i.arg1, 2.0) && !esNumero(i.arg2)) {
                    i.op = "+";
                    i.arg1 = i.arg2;
                    cReduccionFuerza++;
                    cambio = true;
                }
            }
            // b) Dividir entre 2, 4 u 8 = multiplicar por 0.5, 0.25 o 0.125.
            //    (Solo si el divisor es exacto y el dividendo no es número.)
            else if ("/".equals(i.op) && !esNumero(i.arg1) && esNumero(i.arg2)) {
                double d = parseNumero(i.arg2);
                if (d == 2.0 || d == 4.0 || d == 8.0) {
                    i.op = "*";
                    i.arg2 = literal(1.0 / d);
                    cReduccionFuerza++;
                    cambio = true;
                }
            }
        }
        return cambio;
    }

    // ==========================================================
    //  6) ELIMINACIÓN DE SUBEXPRESIONES COMUNES (CSE)
    //  Si una misma cuenta ya se hizo en el bloque, se reutiliza
    //  su resultado en vez de calcularla otra vez.
    // ==========================================================
    private boolean eliminarSubexpresionesComunes(List<Inst> lista) {
        boolean cambio = false;

        // Mapa: "expresión" -> "símbolo donde quedó el resultado".
        Map<ExprKey, String> disponibles = new HashMap<>();

        for (Inst i : lista) {

            // Cada bloque empieza limpio.
            if ("LABEL".equals(i.op)) {
                disponibles.clear();
                continue;
            }
            // Las instrucciones de control no calculan nada: se ignoran.
            if (OPS_CONTROL.contains(i.op)) {
                continue;
            }

            String escrito = i.res;

            // Solo se reutilizan operadores puros (sumas, comparaciones, etc.).
            if (OPS_PURAS_CSE.contains(i.op) && escrito != null) {
                ExprKey clave = ExprKey.crear(i.op, i.arg1, i.arg2);
                String existente = disponibles.get(clave);

                if (existente != null && !existente.equals(escrito)) {
                    // Ya existía la misma cuenta: se reemplaza por "escrito = existente".
                    i.op = "=";
                    i.arg1 = existente;
                    i.arg2 = null;
                    cSubexprComunes++;
                    cambio = true;
                    // Al reescribir "escrito" se invalidan las expresiones que lo usaban.
                    disponibles.entrySet().removeIf(e ->
                        escrito.equals(e.getKey().a)
                        || escrito.equals(e.getKey().b)
                        || escrito.equals(e.getValue()));
                } else {
                    // No existía: se invalida lo que dependía de "escrito" y se registra la nueva.
                    disponibles.entrySet().removeIf(e ->
                        escrito.equals(e.getKey().a)
                        || escrito.equals(e.getKey().b)
                        || escrito.equals(e.getValue()));
                    // No registrar si sobrescribe uno de sus propios operandos (x = x + 1).
                    if (!escrito.equals(i.arg1) && !escrito.equals(i.arg2)) {
                        disponibles.put(clave, escrito);
                    }
                }
            } else if (escrito != null) {
                // Cualquier otra escritura invalida las expresiones que usaban ese símbolo.
                disponibles.entrySet().removeIf(e ->
                    escrito.equals(e.getKey().a)
                    || escrito.equals(e.getKey().b)
                    || escrito.equals(e.getValue()));
            }
        }
        return cambio;
    }

    // ==========================================================
    //  7) PROPAGACIÓN DE COPIAS
    //  Si "t1 = x", se usa directamente "x" en lugar de "t1".
    // ==========================================================
    private boolean propagarCopias(List<Inst> lista) {

        // Mapa: temporal copiado -> símbolo original.
        Map<String, String> copias = new HashMap<>();
        boolean cambio = false;

        for (Inst i : lista) {

            // Cada bloque empieza sin copias conocidas.
            if ("LABEL".equals(i.op)) {
                copias.clear();
                continue;
            }

            // En un salto, también se puede reemplazar la condición copiada.
            if (OPS_CONTROL.contains(i.op)) {
                if (("JT".equals(i.op) || "JF".equals(i.op))
                        && i.arg1 != null && copias.containsKey(i.arg1)) {
                    i.arg1 = copias.get(i.arg1);
                    cPropagacionCopias++;
                    cambio = true;
                }
                continue;
            }

            // Sustituir operandos que sean copias por su valor original.
            if (i.arg1 != null && copias.containsKey(i.arg1)) {
                i.arg1 = copias.get(i.arg1);
                cPropagacionCopias++;
                cambio = true;
            }
            if (i.arg2 != null && copias.containsKey(i.arg2)) {
                i.arg2 = copias.get(i.arg2);
                cPropagacionCopias++;
                cambio = true;
            }

            // Después de escribir "res", las copias que lo usaban ya no son válidas.
            if (i.res != null) {
                String escrito = i.res;
                copias.entrySet().removeIf(e ->
                    escrito.equals(e.getKey()) || escrito.equals(e.getValue()));

                // Registrar una nueva copia SOLO si el destino es un temporal seguro.
                if ("=".equals(i.op) && esTemporalSeguro(escrito)
                        && i.arg1 != null && !escrito.equals(i.arg1)
                        && !salidasProtegidas.contains(i.arg1)) {
                    copias.put(escrito, i.arg1);
                }
            }
        }
        return cambio;
    }

    // ==========================================================
    //  5) OPTIMIZACIÓN DE MIRILLA (peephole)
    //  Mira instrucciones vecinas y las combina o quita si sobran.
    // ==========================================================
    private boolean optimizarMirilla(List<Inst> lista) {
        boolean cambio = false;

        // a) Invertir un salto condicional seguido de GOTO:
        //    (JT/JF cond L1) (GOTO L2) (LABEL L1)
        //    -> (JF/JT cond L2) (LABEL L1)
        for (int i = 0; i + 2 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            Inst c = lista.get(i + 2);
            if (("JT".equals(a.op) || "JF".equals(a.op))
                    && "GOTO".equals(b.op)
                    && "LABEL".equals(c.op)
                    && a.res != null && a.res.equals(c.res)) {
                a.op = "JT".equals(a.op) ? "JF" : "JT";
                a.res = b.res;
                lista.remove(i + 1);
                cMirillaSaltos++;
                cambio = true;
            }
        }

        // b) Borrar un salto que va justamente a la etiqueta de la línea siguiente.
        for (int i = 0; i + 1 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            if (("GOTO".equals(a.op) || "JT".equals(a.op) || "JF".equals(a.op))
                    && "LABEL".equals(b.op)
                    && a.res != null && a.res.equals(b.res)) {
                lista.remove(i);
                i--;
                cMirillaSaltos++;
                cambio = true;
            }
        }

        // c) Saltar etiquetas "trampolín": (LABEL L1) (GOTO L2)
        //    Los saltos que iban a L1 se redirigen directo a L2.
        Map<String, String> saltoDirecto = new HashMap<>();
        for (int i = 0; i + 1 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            if ("LABEL".equals(a.op) && "GOTO".equals(b.op)
                    && a.res != null && b.res != null && !a.res.equals(b.res)) {
                saltoDirecto.put(a.res, b.res);
            }
        }
        if (!saltoDirecto.isEmpty()) {
            for (Inst inst : lista) {
                if (("GOTO".equals(inst.op) || "JT".equals(inst.op) || "JF".equals(inst.op))
                        && saltoDirecto.containsKey(inst.res)) {
                    inst.res = saltoDirecto.get(inst.res);
                    cMirillaSaltos++;
                    cambio = true;
                }
            }
        }

        // d) Fusionar un temporal que se usa UNA sola vez con la asignación siguiente:
        //    (op, a, b, tN) ( = , tN, dst)  ->  (op, a, b, dst)
        Map<String, Integer> usos = contarUsos(lista);
        for (int i = 0; i + 1 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            if (!OPS_CONTROL.contains(a.op)
                    && esTemporalSeguro(a.res)
                    && "=".equals(b.op)
                    && a.res.equals(b.arg1)
                    && b.res != null
                    && usos.getOrDefault(a.res, 0) == 1) {
                a.res = b.res;
                lista.remove(i + 1);
                cMirillaFusiones++;
                cambio = true;
            }
        }

        // e) Fusionar comparación + NOT en la comparación contraria:
        //    (a > b) luego NOT  ->  (a <= b)
        usos = contarUsos(lista);
        for (int i = 0; i + 1 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            String opInv = invertirRelacional(a.op);
            if (opInv != null
                    && esTemporalSeguro(a.res)
                    && "NOT".equals(b.op)
                    && a.res.equals(b.arg1)
                    && b.res != null
                    && usos.getOrDefault(a.res, 0) == 1) {
                a.op = opInv;
                a.res = b.res;
                lista.remove(i + 1);
                cMirillaFusiones++;
                cambio = true;
            }
        }

        // f) Fusionar NOT + salto condicional:
        //    (NOT x -> tN) (JF tN L)  ->  (JT x L)
        usos = contarUsos(lista);
        for (int i = 0; i + 1 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            if ("NOT".equals(a.op)
                    && esTemporalSeguro(a.res)
                    && ("JF".equals(b.op) || "JT".equals(b.op))
                    && a.res.equals(b.arg1)
                    && usos.getOrDefault(a.res, 0) == 1) {
                b.op = "JF".equals(b.op) ? "JT" : "JF";
                b.arg1 = a.arg1;
                lista.remove(i);
                i--;
                cMirillaSaltos++;
                cambio = true;
            }
        }

        // g) Juntar dos etiquetas seguidas en una sola (salvo FIN, que se conserva).
        for (int i = 0; i + 1 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            if ("LABEL".equals(a.op) && "LABEL".equals(b.op)
                    && a.res != null && b.res != null && !a.res.equals(b.res)) {
                // Se decide cuál etiqueta se borra y cuál queda.
                String vieja = "FIN".equals(a.res) ? b.res : a.res;
                String destino = "FIN".equals(a.res) ? a.res : b.res;
                // Los saltos que iban a la etiqueta borrada apuntan a la que queda.
                for (Inst inst : lista) {
                    if (("GOTO".equals(inst.op) || "JT".equals(inst.op) || "JF".equals(inst.op))
                            && vieja.equals(inst.res)) {
                        inst.res = destino;
                    }
                }
                lista.remove("FIN".equals(a.res) ? i + 1 : i);
                i--;
                cMirillaSaltos++;
                cambio = true;
            }
        }

        return cambio;
    }

    /** Devuelve el operador relacional con el sentido contrario (o null si no es relacional). */
    private static String invertirRelacional(String op) {
        if (op == null) return null;
        return switch (op) {
            case ">" -> "<=";
            case "<" -> ">=";
            case ">=" -> "<";
            case "<=" -> ">";
            case "==" -> "!=";
            case "!=" -> "==";
            default -> null;
        };
    }

    // ==========================================================
    //  8) ELIMINACIÓN DE CÓDIGO MUERTO
    //  Quita lo que nunca se ejecuta y lo que nunca se usa.
    // ==========================================================
    private boolean eliminarCodigoMuerto(List<Inst> lista) {
        boolean cambio = false;

        // a) Borrar instrucciones que están después de un GOTO sin etiqueta en medio:
        //    nunca se pueden ejecutar.
        boolean inalcanzable = false;
        for (int i = 0; i < lista.size(); i++) {
            Inst inst = lista.get(i);
            if ("LABEL".equals(inst.op)) {
                // Una etiqueta puede ser destino de un salto: vuelve a ser alcanzable.
                inalcanzable = false;
                continue;
            }
            if (inalcanzable) {
                lista.remove(i);
                i--;
                cCodigoMuerto++;
                cambio = true;
                continue;
            }
            if ("GOTO".equals(inst.op)) {
                inalcanzable = true;
            }
        }

        // b) Borrar etiquetas a las que nadie salta.
        Set<String> etiquetasUsadas = new HashSet<>();
        for (Inst inst : lista) {
            if ("GOTO".equals(inst.op) || "JT".equals(inst.op) || "JF".equals(inst.op)) {
                if (inst.res != null) etiquetasUsadas.add(inst.res);
            }
        }
        for (int i = 0; i < lista.size(); i++) {
            Inst inst = lista.get(i);
            if ("LABEL".equals(inst.op) && !etiquetasUsadas.contains(inst.res)) {
                lista.remove(i);
                i--;
                cCodigoMuerto++;
                cambio = true;
            }
        }

        // c) Borrar escrituras cuyo resultado nadie lee jamás
        //    (nunca se tocan las salidas protegidas).
        Map<String, Integer> usos = contarUsos(lista);
        for (int i = lista.size() - 1; i >= 0; i--) {
            Inst inst = lista.get(i);
            if (OPS_CONTROL.contains(inst.op)) continue;
            if (inst.res == null || salidasProtegidas.contains(inst.res)) continue;
            if (usos.getOrDefault(inst.res, 0) == 0) {
                lista.remove(i);
                cCodigoMuerto++;
                cambio = true;
            }
        }

        return cambio;
    }

    // ==========================================================
    //  RENUMERACIÓN FINAL
    //  Deja los temporales como t0, t1... y las etiquetas como L1, L2...
    //  sin pisar nombres del usuario.
    // ==========================================================
    private void renombrarTemporalesYEtiquetas(List<Inst> lista) {
        // Mapa: nombre viejo -> nombre nuevo.
        Map<String, String> mapaTemps = new LinkedHashMap<>();
        Map<String, String> mapaEtiqs = new LinkedHashMap<>();
        int nextT = 0;
        int nextL = 1;

        // Primera pasada: asignar un nombre nuevo a cada temporal/etiqueta sobreviviente.
        for (Inst i : lista) {
            if (!OPS_CONTROL.contains(i.op) && esTemporalSeguro(i.res)
                    && !mapaTemps.containsKey(i.res)) {
                String nuevo;
                // Si el nombre "tN" ya lo usa el usuario, se salta al siguiente.
                do {
                    nuevo = "t" + (nextT++);
                } while (simbolosUsuario.contains(nuevo));
                mapaTemps.put(i.res, nuevo);
            }
            if ("LABEL".equals(i.op) && esEtiquetaNumerada(i.res)
                    && !mapaEtiqs.containsKey(i.res)) {
                mapaEtiqs.put(i.res, "L" + (nextL++));
            }
        }

        // Segunda pasada: aplicar los nombres nuevos en todas las instrucciones.
        for (Inst i : lista) {
            if (i.arg1 != null && mapaTemps.containsKey(i.arg1)) {
                i.arg1 = mapaTemps.get(i.arg1);
            }
            if (i.arg2 != null && mapaTemps.containsKey(i.arg2)) {
                i.arg2 = mapaTemps.get(i.arg2);
            }
            if (i.res != null) {
                // Si es un salto, "res" es una etiqueta; si no, es un temporal.
                if (OPS_CONTROL.contains(i.op) && mapaEtiqs.containsKey(i.res)) {
                    i.res = mapaEtiqs.get(i.res);
                } else if (!OPS_CONTROL.contains(i.op) && mapaTemps.containsKey(i.res)) {
                    i.res = mapaTemps.get(i.res);
                }
            }
        }
    }

    /**
     * Un símbolo es "temporal seguro" si tiene forma de temporal (tN)
     * Y no es un nombre que declaró el usuario.
     */
    private boolean esTemporalSeguro(String s) {
        return ResultadoOptimizacion.esTemporal(s) && !simbolosUsuario.contains(s);
    }

    /** Cuenta cuántas veces aparece cada símbolo como operando (arg1 o arg2). */
    private static Map<String, Integer> contarUsos(List<Inst> lista) {
        Map<String, Integer> usos = new HashMap<>();
        for (Inst i : lista) {
            if (i.arg1 != null) usos.merge(i.arg1, 1, Integer::sum);
            if (i.arg2 != null) usos.merge(i.arg2, 1, Integer::sum);
        }
        return usos;
    }

    /** Dice si el texto es una etiqueta numerada: L seguida solo de dígitos (L1, L2...). */
    private static boolean esEtiquetaNumerada(String s) {
        if (s == null || s.length() < 2 || s.charAt(0) != 'L') return false;
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    /** Dice si el texto se puede leer como un número (ej. "3", "-2.5"). */
    private static boolean esNumero(String s) {
        if (s == null || s.isEmpty()) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Convierte un texto ya validado a número double. */
    private static double parseNumero(String s) {
        return Double.parseDouble(s);
    }

    /** Dice si el texto es el número 0. */
    private static boolean esCero(String s) {
        return esNumero(s) && parseNumero(s) == 0.0;
    }

    /** Dice si el texto es el número 1. */
    private static boolean esUno(String s) {
        return esNumero(s) && parseNumero(s) == 1.0;
    }

    /** Dice si el texto es exactamente el número esperado. */
    private static boolean esValor(String s, double esperado) {
        return esNumero(s) && parseNumero(s) == esperado;
    }

    /** Convierte un double a texto, sin ".0" cuando el valor es entero (12 en vez de 12.0). */
    private static String literal(double valor) {
        if (!Double.isInfinite(valor) && !Double.isNaN(valor)
                && valor == Math.rint(valor)) {
            return String.valueOf((long) valor);
        }
        return String.valueOf(valor);
    }

    /**
     * Versión "editable" de un cuádruplo.
     * Se usa solo dentro del optimizador para poder cambiar op/arg1/arg2/res
     * mientras se aplican las pasadas.
     */
    private static final class Inst {
        String op;
        String arg1;
        String arg2;
        String res;
        final int linea;

        /** Crea una instrucción editable copiando los datos de un Cuadruplo. */
        Inst(String op, String arg1, String arg2, String res, int linea) {
            this.op = op;
            this.arg1 = arg1;
            this.arg2 = arg2;
            this.res = res;
            this.linea = linea;
        }
    }

    /**
     * Clave para comparar expresiones iguales.
     * Si el operador es conmutativo (+, *, ==...), ordena los operandos
     * para que "a+b" y "b+a" cuenten como la misma expresión.
     */
    private record ExprKey(String op, String a, String b) {
        static ExprKey crear(String op, String a, String b) {
            if (OPS_CONMUTATIVAS.contains(op) && a != null && b != null && a.compareTo(b) > 0) {
                // Si "a" va después de "b" alfabéticamente, se intercambian.
                return new ExprKey(op, b, a);
            }
            return new ExprKey(op, a, b);
        }
    }
}
