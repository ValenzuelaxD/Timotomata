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
 * <p>Aplica de forma iterativa (hasta punto fijo) las optimizaciones
 * independientes de máquina aplicables a Timotomata:
 *
 * <ul>
 *   <li><b>Globales y flujo de datos:</b> propagación de constantes (umbrales y
 *       temporales constantes) y eliminación de código muerto, código
 *       inalcanzable y etiquetas huérfanas.</li>
 *   <li><b>Locales:</b> plegado de constantes, simplificación algebraica,
 *       eliminación de subexpresiones comunes (CSE) y propagación de copias.</li>
 *   <li><b>De ciclo de muestreo:</b> reducción de fuerza ({@code x * 2 -> x + x},
 *       divisiones por potencias de 2 a multiplicación).</li>
 *   <li><b>De mirilla (peephole):</b> colapso de {@code JT/GOTO/LABEL} a
 *       {@code JF}, eliminación de saltos al siguiente cuádruplo, redirección
 *       de saltos encadenados y fusión de temporales de un solo uso.</li>
 * </ul>
 *
 * <p>No modifica la tabla original: devuelve un {@link ResultadoOptimizacion}
 * con ambas tablas y las métricas de reducción para comparar antes vs. después.
 */
public final class OptimizadorCuadruplos {

    private static final int MAX_PASADAS = 12;
    private static final String ESTADO = "estado";
    private static final String MUESTREO = "muestreo";

    private static final Set<String> OPS_CONTROL = Set.of("LABEL", "GOTO", "JT", "JF");
    private static final Set<String> OPS_PURAS_CSE = Set.of(
        "+", "-", "*", "/", "NEG", "ABS",
        ">", "<", ">=", "<=", "==", "!=",
        "AND", "OR", "NOT", "SUMA"
    );
    private static final Set<String> OPS_CONMUTATIVAS = Set.of(
        "+", "*", "==", "!=", "AND", "OR", "SUMA"
    );

    private Set<String> salidasProtegidas = Set.of(ESTADO, MUESTREO);
    private Set<String> simbolosUsuario = Set.of();

    private int cPropagacionCte;
    private int cPlegadoCte;
    private int cSimplificacionAlg;
    private int cReduccionFuerza;
    private int cSubexprComunes;
    private int cPropagacionCopias;
    private int cMirillaSaltos;
    private int cMirillaFusiones;
    private int cCodigoMuerto;

    /** Optimiza la tabla recibida y devuelve el resultado con sus métricas. */
    public ResultadoOptimizacion optimizar(TablaCuadruplos original) {
        return optimizar(original, Set.of(), Set.of());
    }

    /**
     * Optimiza la tabla recibida protegiendo como salidas vivas adicionales los
     * nombres indicados (por ejemplo, los {@code actuador} declarados).
     */
    public ResultadoOptimizacion optimizar(
            TablaCuadruplos original, Collection<String> salidasVivas) {
        return optimizar(original, salidasVivas, Set.of());
    }

    /**
     * Optimiza la tabla protegiendo salidas vivas y evitando tratar símbolos
     * declarados por el usuario (por ejemplo, un sensor llamado {@code t0})
     * como temporales del compilador.
     */
    public ResultadoOptimizacion optimizar(
            TablaCuadruplos original,
            Collection<String> salidasVivas,
            Collection<String> nombresUsuario) {
        Set<String> protegidas = new HashSet<>();
        protegidas.add(ESTADO);
        protegidas.add(MUESTREO);
        if (salidasVivas != null) {
            protegidas.addAll(salidasVivas);
        }
        this.salidasProtegidas = protegidas;

        Set<String> usuario = new HashSet<>(protegidas);
        if (nombresUsuario != null) {
            usuario.addAll(nombresUsuario);
        }
        this.simbolosUsuario = usuario;

        cPropagacionCte = 0;
        cPlegadoCte = 0;
        cSimplificacionAlg = 0;
        cReduccionFuerza = 0;
        cSubexprComunes = 0;
        cPropagacionCopias = 0;
        cMirillaSaltos = 0;
        cMirillaFusiones = 0;
        cCodigoMuerto = 0;

        if (original == null || original.size() == 0) {
            TablaCuadruplos vacia = original == null ? new TablaCuadruplos() : original;
            return new ResultadoOptimizacion(vacia, new TablaCuadruplos(), 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0);
        }

        List<Inst> lista = new ArrayList<>(original.size());
        for (Cuadruplo c : original.cuadruplos()) {
            lista.add(new Inst(c.op, c.arg1, c.arg2, c.resultado, c.linea));
        }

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

        renombrarTemporalesYEtiquetas(lista);

        TablaCuadruplos optimizada = new TablaCuadruplos();
        for (Inst inst : lista) {
            optimizada.emitir(inst.op, inst.arg1, inst.arg2, inst.res, inst.linea);
        }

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

    // =============================================================
    //  1. PROPAGACIÓN DE CONSTANTES (PRÓLOGO DOMINANTE + BLOQUE)
    // =============================================================

    private boolean propagarConstantes(List<Inst> lista) {
        // Contar cuántas veces se escribe cada símbolo en todo el programa.
        Map<String, Integer> escrituras = new HashMap<>();
        for (Inst i : lista) {
            if (!OPS_CONTROL.contains(i.op) && i.res != null) {
                escrituras.merge(i.res, 1, Integer::sum);
            }
        }

        // Constantes definidas en el prólogo (antes de cualquier salto o etiqueta)
        // con escritura única: dominan todo el programa (p. ej. umbrales).
        Map<String, String> globales = new HashMap<>();
        // Constantes vigentes en el bloque básico actual (se limpian en cada LABEL).
        Map<String, String> locales = new HashMap<>();
        boolean enPrologo = true;
        boolean cambio = false;

        for (Inst i : lista) {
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

            if (i.res != null) {
                locales.remove(i.res);
                if ("=".equals(i.op) && i.arg1 != null
                        && !salidasProtegidas.contains(i.res)
                        && esNumero(i.arg1)) {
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

    // =============================================================
    //  2. PLEGADO DE CONSTANTES (LOCAL)
    // =============================================================

    private boolean plegarConstantes(List<Inst> lista) {
        boolean cambio = false;
        for (int idx = 0; idx < lista.size(); idx++) {
            Inst i = lista.get(idx);

            // Saltos condicionales con condición constante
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

            // Operaciones unarias con operando constante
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
                    i.op = "=";
                    i.arg1 = valor;
                    i.arg2 = null;
                    cPlegadoCte++;
                    cambio = true;
                }
                continue;
            }

            // Operaciones binarias con ambos operandos constantes
            if (esNumero(i.arg1) && esNumero(i.arg2)) {
                double a = parseNumero(i.arg1);
                double b = parseNumero(i.arg2);
                String valor = switch (i.op) {
                    case "+", "SUMA" -> literal(a + b);
                    case "-" -> literal(a - b);
                    case "*" -> literal(a * b);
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

    // =============================================================
    //  3. SIMPLIFICACIÓN ALGEBRAICA (LOCAL)
    // =============================================================

    private boolean simplificarAlgebraicamente(List<Inst> lista) {
        boolean cambio = false;
        Map<String, Inst> definicionEnBloque = new HashMap<>();

        for (Inst i : lista) {
            if ("LABEL".equals(i.op)) {
                definicionEnBloque.clear();
                continue;
            }

            String reemplazo = null;
            if ("+".equals(i.op) || "SUMA".equals(i.op)) {
                if (esCero(i.arg2)) reemplazo = i.arg1;
                else if (esCero(i.arg1)) reemplazo = i.arg2;
            } else if ("-".equals(i.op)) {
                if (esCero(i.arg2)) reemplazo = i.arg1;
                else if (i.arg1 != null && i.arg1.equals(i.arg2)) reemplazo = "0";
            } else if ("*".equals(i.op)) {
                if (esUno(i.arg2)) reemplazo = i.arg1;
                else if (esUno(i.arg1)) reemplazo = i.arg2;
                else if (esCero(i.arg1) || esCero(i.arg2)) reemplazo = "0";
            } else if ("/".equals(i.op)) {
                if (esUno(i.arg2)) reemplazo = i.arg1;
            } else if ("AND".equals(i.op)) {
                if (esUno(i.arg2)) reemplazo = i.arg1;
                else if (esUno(i.arg1)) reemplazo = i.arg2;
                else if (esCero(i.arg1) || esCero(i.arg2)) reemplazo = "0";
            } else if ("OR".equals(i.op)) {
                if (esCero(i.arg2)) reemplazo = i.arg1;
                else if (esCero(i.arg1)) reemplazo = i.arg2;
                else if (esUno(i.arg1) || esUno(i.arg2)) reemplazo = "1";
            } else if ("NOT".equals(i.op) && i.arg1 != null) {
                Inst prev = definicionEnBloque.get(i.arg1);
                if (prev != null && "NOT".equals(prev.op)) {
                    reemplazo = prev.arg1;
                }
            } else if ("NEG".equals(i.op) && i.arg1 != null) {
                Inst prev = definicionEnBloque.get(i.arg1);
                if (prev != null && "NEG".equals(prev.op)) {
                    reemplazo = prev.arg1;
                }
            }

            if (reemplazo != null) {
                i.op = "=";
                i.arg1 = reemplazo;
                i.arg2 = null;
                cSimplificacionAlg++;
                cambio = true;
            }

            if (!OPS_CONTROL.contains(i.op) && i.res != null) {
                String escrito = i.res;
                // Invalidar definiciones cuyo operando acaba de ser sobrescrito
                definicionEnBloque.entrySet().removeIf(e ->
                    escrito.equals(e.getValue().arg1) || escrito.equals(e.getValue().arg2));
                if (!escrito.equals(i.arg1) && !escrito.equals(i.arg2)) {
                    definicionEnBloque.put(escrito, i);
                }
            }
        }
        return cambio;
    }

    // =============================================================
    //  4. REDUCCIÓN DE FUERZA (CICLO DE MUESTREO / LOCAL)
    // =============================================================

    private boolean reducirFuerza(List<Inst> lista) {
        boolean cambio = false;
        for (Inst i : lista) {
            // x * 2  ó  2 * x  ->  x + x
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
            // División exacta por potencias de 2 -> multiplicación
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

    // =============================================================
    //  5. ELIMINACIÓN DE SUBEXPRESIONES COMUNES (CSE)
    // =============================================================

    private boolean eliminarSubexpresionesComunes(List<Inst> lista) {
        boolean cambio = false;
        // Expresión disponible -> nombre de variable/temporal que ya guarda su valor.
        // Se limpia en cada LABEL porque otro camino podría haber modificado operandos.
        Map<ExprKey, String> disponibles = new HashMap<>();

        for (Inst i : lista) {
            if ("LABEL".equals(i.op)) {
                disponibles.clear();
                continue;
            }
            if (OPS_CONTROL.contains(i.op)) {
                continue;
            }

            String escrito = i.res;
            if (OPS_PURAS_CSE.contains(i.op) && escrito != null) {
                ExprKey clave = ExprKey.crear(i.op, i.arg1, i.arg2);
                String existente = disponibles.get(clave);
                if (existente != null && !existente.equals(escrito)) {
                    i.op = "=";
                    i.arg1 = existente;
                    i.arg2 = null;
                    cSubexprComunes++;
                    cambio = true;
                    disponibles.entrySet().removeIf(e ->
                        escrito.equals(e.getKey().a)
                        || escrito.equals(e.getKey().b)
                        || escrito.equals(e.getValue()));
                } else {
                    disponibles.entrySet().removeIf(e ->
                        escrito.equals(e.getKey().a)
                        || escrito.equals(e.getKey().b)
                        || escrito.equals(e.getValue()));
                    // Si la instrucción sobrescribe uno de sus propios operandos
                    // (p. ej. x = x + 1), el valor ya no corresponde a la expresión
                    // con el nuevo valor de ese operando.
                    if (!escrito.equals(i.arg1) && !escrito.equals(i.arg2)) {
                        disponibles.put(clave, escrito);
                    }
                }
            } else if (escrito != null) {
                disponibles.entrySet().removeIf(e ->
                    escrito.equals(e.getKey().a)
                    || escrito.equals(e.getKey().b)
                    || escrito.equals(e.getValue()));
            }
        }
        return cambio;
    }

    // =============================================================
    //  6. PROPAGACIÓN DE COPIAS (LOCAL POR BLOQUE BÁSICO)
    // =============================================================

    private boolean propagarCopias(List<Inst> lista) {
        Map<String, String> copias = new HashMap<>();
        boolean cambio = false;

        for (Inst i : lista) {
            if ("LABEL".equals(i.op)) {
                copias.clear();
                continue;
            }
            if (OPS_CONTROL.contains(i.op)) {
                if (("JT".equals(i.op) || "JF".equals(i.op))
                        && i.arg1 != null && copias.containsKey(i.arg1)) {
                    i.arg1 = copias.get(i.arg1);
                    cPropagacionCopias++;
                    cambio = true;
                }
                continue;
            }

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

            if (i.res != null) {
                String escrito = i.res;
                // Invalidar cualquier copia que dependa del símbolo reescrito
                copias.entrySet().removeIf(e ->
                    escrito.equals(e.getKey()) || escrito.equals(e.getValue()));
                if ("=".equals(i.op) && esTemporalSeguro(escrito)
                        && i.arg1 != null && !escrito.equals(i.arg1)
                        && !salidasProtegidas.contains(i.arg1)) {
                    copias.put(escrito, i.arg1);
                }
            }
        }
        return cambio;
    }

    // =============================================================
    //  7. OPTIMIZACIÓN DE MIRILLA (PEEPHOLE)
    // =============================================================

    private boolean optimizarMirilla(List<Inst> lista) {
        boolean cambio = false;

        // 7a. Saltos redundantes:
        //   (JT, c, -, L1) ; (GOTO, -, -, L2) ; (LABEL, -, -, L1)  ->  (JF, c, -, L2) ; (LABEL, -, -, L1)
        //   (JF, c, -, L1) ; (GOTO, -, -, L2) ; (LABEL, -, -, L1)  ->  (JT, c, -, L2) ; (LABEL, -, -, L1)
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

        // 7b. Salto incondicional o condicional a la etiqueta inmediatamente siguiente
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

        // 7c. Redirección de saltos a saltos: LABEL L1 seguido de GOTO L2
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

        // 7d. Fusión de temporal de un solo uso:
        //   (op, a, b, tN) seguido de (=, tN, -, destino)  ->  (op, a, b, destino)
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

        // 7e. Inversión de operador relacional negado:
        //   (<=, a, b, tN) seguido de (NOT, tN, -, dst)  ->  (>, a, b, dst)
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

        // 7f. Fusión de NOT con salto condicional:
        //   (NOT, x, -, tN) seguido de (JF, tN, -, L)  ->  (JT, x, -, L)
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

        // 7g. Fusión de etiquetas consecutivas:
        //   (LABEL, -, -, L1) seguida de (LABEL, -, -, L2) -> redirigir saltos y dejar una
        for (int i = 0; i + 1 < lista.size(); i++) {
            Inst a = lista.get(i);
            Inst b = lista.get(i + 1);
            if ("LABEL".equals(a.op) && "LABEL".equals(b.op)
                    && a.res != null && b.res != null && !a.res.equals(b.res)) {
                String vieja = "FIN".equals(a.res) ? b.res : a.res;
                String destino = "FIN".equals(a.res) ? a.res : b.res;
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

    // =============================================================
    //  8. ELIMINACIÓN DE CÓDIGO MUERTO / INALCANZABLE (GLOBAL)
    // =============================================================

    private boolean eliminarCodigoMuerto(List<Inst> lista) {
        boolean cambio = false;

        // 8a. Código inalcanzable tras GOTO hasta la siguiente LABEL
        boolean inalcanzable = false;
        for (int i = 0; i < lista.size(); i++) {
            Inst inst = lista.get(i);
            if ("LABEL".equals(inst.op)) {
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

        // 8b. Etiquetas huérfanas (ningún salto apunta a ellas)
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

        // 8c. Asignaciones/cálculos cuyo resultado nunca se lee (excepto salidas protegidas)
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

    // =============================================================
    //  RENUMERACIÓN LIMPIA DE TEMPORALES Y ETIQUETAS
    // =============================================================

    private void renombrarTemporalesYEtiquetas(List<Inst> lista) {
        Map<String, String> mapaTemps = new LinkedHashMap<>();
        Map<String, String> mapaEtiqs = new LinkedHashMap<>();
        int nextT = 0;
        int nextL = 1;

        for (Inst i : lista) {
            if (!OPS_CONTROL.contains(i.op) && esTemporalSeguro(i.res)
                    && !mapaTemps.containsKey(i.res)) {
                String nuevo;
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

        for (Inst i : lista) {
            if (i.arg1 != null && mapaTemps.containsKey(i.arg1)) {
                i.arg1 = mapaTemps.get(i.arg1);
            }
            if (i.arg2 != null && mapaTemps.containsKey(i.arg2)) {
                i.arg2 = mapaTemps.get(i.arg2);
            }
            if (i.res != null) {
                if (OPS_CONTROL.contains(i.op) && mapaEtiqs.containsKey(i.res)) {
                    i.res = mapaEtiqs.get(i.res);
                } else if (!OPS_CONTROL.contains(i.op) && mapaTemps.containsKey(i.res)) {
                    i.res = mapaTemps.get(i.res);
                }
            }
        }
    }

    // =============================================================
    //  AUXILIARES
    // =============================================================

    private boolean esTemporalSeguro(String s) {
        return ResultadoOptimizacion.esTemporal(s) && !simbolosUsuario.contains(s);
    }

    private static Map<String, Integer> contarUsos(List<Inst> lista) {
        Map<String, Integer> usos = new HashMap<>();
        for (Inst i : lista) {
            if (i.arg1 != null) usos.merge(i.arg1, 1, Integer::sum);
            if (i.arg2 != null) usos.merge(i.arg2, 1, Integer::sum);
        }
        return usos;
    }

    private static boolean esEtiquetaNumerada(String s) {
        if (s == null || s.length() < 2 || s.charAt(0) != 'L') return false;
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static boolean esNumero(String s) {
        if (s == null || s.isEmpty()) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static double parseNumero(String s) {
        return Double.parseDouble(s);
    }

    private static boolean esCero(String s) {
        return esNumero(s) && parseNumero(s) == 0.0;
    }

    private static boolean esUno(String s) {
        return esNumero(s) && parseNumero(s) == 1.0;
    }

    private static boolean esValor(String s, double esperado) {
        return esNumero(s) && parseNumero(s) == esperado;
    }

    private static String literal(double valor) {
        if (!Double.isInfinite(valor) && !Double.isNaN(valor)
                && valor == Math.rint(valor)) {
            return String.valueOf((long) valor);
        }
        return String.valueOf(valor);
    }

    /** Representación mutable interna de un cuádruplo durante las pasadas. */
    private static final class Inst {
        String op;
        String arg1;
        String arg2;
        String res;
        final int linea;

        Inst(String op, String arg1, String arg2, String res, int linea) {
            this.op = op;
            this.arg1 = arg1;
            this.arg2 = arg2;
            this.res = res;
            this.linea = linea;
        }
    }

    /** Clave canónica de una expresión para CSE (normaliza el orden en conmutativas). */
    private record ExprKey(String op, String a, String b) {
        static ExprKey crear(String op, String a, String b) {
            if (OPS_CONMUTATIVAS.contains(op) && a != null && b != null && a.compareTo(b) > 0) {
                return new ExprKey(op, b, a);
            }
            return new ExprKey(op, a, b);
        }
    }
}
