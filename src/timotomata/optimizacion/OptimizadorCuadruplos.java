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
 * Optimizador iterativo de código intermedio sobre tablas de cuádruplos.
 * Recibe una {@link TablaCuadruplos} generada por {@code GeneradorCuadruplos}, aplica
 * optimizaciones locales, globales y de mirilla hasta punto fijo sin mutar la entrada,
 * y devuelve un {@link ResultadoOptimizacion} con la tabla optimizada y sus métricas.
 */
public final class OptimizadorCuadruplos {

    // Constantes de control de pasadas y clasificación de operadores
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

    // Estado de protección de símbolos y contadores de métricas por técnica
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
        // Configura salidas protegidas y símbolos de usuario que no deben eliminarse ni renombrarse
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

        // Reinicia contadores de métricas para esta ejecución
        cPropagacionCte = 0;
        cPlegadoCte = 0;
        cSimplificacionAlg = 0;
        cReduccionFuerza = 0;
        cSubexprComunes = 0;
        cPropagacionCopias = 0;
        cMirillaSaltos = 0;
        cMirillaFusiones = 0;
        cCodigoMuerto = 0;

        // Retorna rápido si la entrada está vacía o copia los cuádruplos a una lista mutable
        if (original == null || original.size() == 0) {
            TablaCuadruplos vacia = original == null ? new TablaCuadruplos() : original;
            return new ResultadoOptimizacion(vacia, new TablaCuadruplos(), 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0);
        }

        List<Inst> lista = new ArrayList<>(original.size());
        for (Cuadruplo c : original.cuadruplos()) {
            lista.add(new Inst(c.op, c.arg1, c.arg2, c.resultado, c.linea));
        }

        // Aplica todas las pasadas en ciclo hasta punto fijo o alcanzar MAX_PASADAS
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

        // Renumera temporales/etiquetas sobrevivientes y reconstruye la tabla inmutable de salida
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

    /** Propaga constantes globales del prólogo y locales por bloque básico. */
    private boolean propagarConstantes(List<Inst> lista) {
        // Cuenta escrituras por símbolo para detectar constantes únicas del prólogo
        Map<String, Integer> escrituras = new HashMap<>();
        for (Inst i : lista) {
            if (!OPS_CONTROL.contains(i.op) && i.res != null) {
                escrituras.merge(i.res, 1, Integer::sum);
            }
        }

        Map<String, String> globales = new HashMap<>();
        Map<String, String> locales = new HashMap<>();
        boolean enPrologo = true;
        boolean cambio = false;

        // Propaga en control de flujo y reinicia constantes locales al entrar a cada LABEL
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

            // Sustituye operandos arg1 y arg2 por su valor constante conocido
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

            // Actualiza o invalida el registro de constantes tras escribir el destino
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

    /** Evalúa en tiempo de compilación saltos y operaciones con literales numéricos. */
    private boolean plegarConstantes(List<Inst> lista) {
        boolean cambio = false;
        for (int idx = 0; idx < lista.size(); idx++) {
            Inst i = lista.get(idx);

            // Pliega saltos condicionales con condición constante a GOTO o los elimina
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

            // Pliega operadores unarios (NEG, ABS, NOT) sobre literales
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

            // Pliega operadores binarios aritméticos, relacionales y lógicos entre constantes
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

    /** Aplica identidades algebraicas y elimina dobles negaciones en el bloque. */
    private boolean simplificarAlgebraicamente(List<Inst> lista) {
        boolean cambio = false;
        Map<String, Inst> definicionEnBloque = new HashMap<>();

        for (Inst i : lista) {
            if ("LABEL".equals(i.op)) {
                definicionEnBloque.clear();
                continue;
            }

            // Evalúa identidades aritméticas (+0, -0, x-x, *1, *0, /1)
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
            }
            // Evalúa identidades lógicas (AND/OR con 0 y 1) y cancela dobles negaciones
            else if ("AND".equals(i.op)) {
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

            // Aplica el reemplazo encontrado y actualiza las definiciones vivas del bloque
            if (reemplazo != null) {
                i.op = "=";
                i.arg1 = reemplazo;
                i.arg2 = null;
                cSimplificacionAlg++;
                cambio = true;
            }

            if (!OPS_CONTROL.contains(i.op) && i.res != null) {
                String escrito = i.res;
                definicionEnBloque.entrySet().removeIf(e ->
                    escrito.equals(e.getValue().arg1) || escrito.equals(e.getValue().arg2));
                if (!escrito.equals(i.arg1) && !escrito.equals(i.arg2)) {
                    definicionEnBloque.put(escrito, i);
                }
            }
        }
        return cambio;
    }

    /** Sustituye multiplicaciones por 2 y divisiones por potencias de 2 por operaciones más baratas. */
    private boolean reducirFuerza(List<Inst> lista) {
        boolean cambio = false;
        for (Inst i : lista) {
            // Convierte x * 2 o 2 * x en x + x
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
            // Convierte divisiones por 2, 4 u 8 en multiplicación por su recíproco exacto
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

    /** Reutiliza resultados de expresiones puras ya calculadas en el bloque usando {@link ExprKey}. */
    private boolean eliminarSubexpresionesComunes(List<Inst> lista) {
        boolean cambio = false;
        Map<ExprKey, String> disponibles = new HashMap<>();

        for (Inst i : lista) {
            if ("LABEL".equals(i.op)) {
                disponibles.clear();
                continue;
            }
            if (OPS_CONTROL.contains(i.op)) {
                continue;
            }

            // Reutiliza una expresión pura ya disponible o la registra invalidando dependientes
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
                    // No registrar si sobrescribe uno de sus propios operandos (p. ej. x = x + 1)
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

    /** Reemplaza usos de temporales copiados por su operando original dentro del bloque. */
    private boolean propagarCopias(List<Inst> lista) {
        Map<String, String> copias = new HashMap<>();
        boolean cambio = false;

        // Reinicia copias en LABEL y propaga en condiciones de saltos JT/JF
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

            // Sustituye operandos que referencian temporales copiados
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

            // Invalida copias afectadas por la escritura y registra nuevas copias seguras
            if (i.res != null) {
                String escrito = i.res;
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

    /** Aplica optimizaciones de mirilla sobre saltos, etiquetas y fusiones de temporales. */
    private boolean optimizarMirilla(List<Inst> lista) {
        boolean cambio = false;

        // Invierte salto condicional sobre GOTO: (JT/JF c L1) ; (GOTO L2) ; (LABEL L1) -> (JF/JT c L2)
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

        // Elimina saltos hacia la etiqueta inmediatamente siguiente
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

        // Redirige saltos a etiquetas trampolín (LABEL L1 ; GOTO L2)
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

        // Fusiona temporal de un solo uso con su asignación inmediata: (op, a, b, tN) ; (=, tN, dst)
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

        // Invierte relacional seguido de NOT: (rel, a, b, tN) ; (NOT, tN, dst) -> (invRel, a, b, dst)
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

        // Fusiona NOT con salto condicional: (NOT, x, tN) ; (JF/JT, tN, L) -> (JT/JF, x, L)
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

        // Unifica etiquetas consecutivas priorizando conservar FIN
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

    /** Devuelve el operador relacional negado equivalente o {@code null} si no aplica. */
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

    /** Elimina código inalcanzable, etiquetas huérfanas y escrituras no leídas. */
    private boolean eliminarCodigoMuerto(List<Inst> lista) {
        boolean cambio = false;

        // Descarta instrucciones inalcanzables después de GOTO hasta la siguiente LABEL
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

        // Elimina etiquetas huérfanas sin ningún salto entrante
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

        // Elimina escrituras cuyo destino nunca se lee (respetando salidas protegidas)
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

    /** Renumera consecutivamente temporales y etiquetas sobrevivientes sin colisionar con símbolos de usuario. */
    private void renombrarTemporalesYEtiquetas(List<Inst> lista) {
        Map<String, String> mapaTemps = new LinkedHashMap<>();
        Map<String, String> mapaEtiqs = new LinkedHashMap<>();
        int nextT = 0;
        int nextL = 1;

        // Primera pasada: asigna nombres consecutivos libres a temporales y etiquetas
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

        // Segunda pasada: aplica el renombrado en operandos y destinos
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

    /** Verifica con {@link ResultadoOptimizacion#esTemporal} que el símbolo sea un temporal y no de usuario. */
    private boolean esTemporalSeguro(String s) {
        return ResultadoOptimizacion.esTemporal(s) && !simbolosUsuario.contains(s);
    }

    /** Cuenta cuántas veces aparece cada símbolo como operando en la lista de instrucciones. */
    private static Map<String, Integer> contarUsos(List<Inst> lista) {
        Map<String, Integer> usos = new HashMap<>();
        for (Inst i : lista) {
            if (i.arg1 != null) usos.merge(i.arg1, 1, Integer::sum);
            if (i.arg2 != null) usos.merge(i.arg2, 1, Integer::sum);
        }
        return usos;
    }

    /** Indica si la cadena corresponde a una etiqueta numerada del tipo {@code L<n>}. */
    private static boolean esEtiquetaNumerada(String s) {
        if (s == null || s.length() < 2 || s.charAt(0) != 'L') return false;
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    /** Comprueba si una cadena puede interpretarse como literal numérico {@code double}. */
    private static boolean esNumero(String s) {
        if (s == null || s.isEmpty()) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Convierte una cadena numérica validada a {@code double}. */
    private static double parseNumero(String s) {
        return Double.parseDouble(s);
    }

    /** Indica si la cadena representa el literal numérico cero. */
    private static boolean esCero(String s) {
        return esNumero(s) && parseNumero(s) == 0.0;
    }

    /** Indica si la cadena representa el literal numérico uno. */
    private static boolean esUno(String s) {
        return esNumero(s) && parseNumero(s) == 1.0;
    }

    /** Indica si la cadena representa exactamente el valor numérico esperado. */
    private static boolean esValor(String s, double esperado) {
        return esNumero(s) && parseNumero(s) == esperado;
    }

    /** Formatea un valor numérico omitiendo decimales cuando es entero exacto. */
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

        /** Crea una instrucción mutable a partir de los campos de un {@link Cuadruplo}. */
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
        /** Construye una clave ordenando los operandos si el operador es conmutativo. */
        static ExprKey crear(String op, String a, String b) {
            if (OPS_CONMUTATIVAS.contains(op) && a != null && b != null && a.compareTo(b) > 0) {
                return new ExprKey(op, b, a);
            }
            return new ExprKey(op, a, b);
        }
    }
}
