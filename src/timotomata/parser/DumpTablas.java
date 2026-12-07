package timotomata.parser;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import timotomata.lexer.TipoToken;

/**
 * Utilidad de mantenimiento que exporta a Markdown las producciones, conjuntos
 * FIRST/FOLLOW y tabla LL(1) definidos en {@link Gramatica}.
 */
public class DumpTablas {

    // Acumulador de líneas Markdown generadas para el volcado.
    private static final List<String> LINEAS = new ArrayList<>();

    /** Agrega una línea al búfer de salida Markdown. */
    private static void linea(String s) {
        LINEAS.add(s);
    }

    /** Genera el volcado de {@link Gramatica} y lo imprime o escribe en el archivo indicado. */
    public static void main(String[] args) throws Exception {
        volumetricas();
        String salida = String.join("\n", LINEAS) + "\n";

        if (args.length == 0) {
            System.out.print(salida);
        } else {
            java.nio.file.Files.writeString(java.nio.file.Path.of(args[0]),
                salida, java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /** Formatea en Markdown las producciones, FIRST/FOLLOW, tabla LL(1) y conflictos de {@link Gramatica}. */
    private static void volumetricas() {
        // Sección de producciones
        linea("### PRODUCCIONES");
        for (int p = 0; p < Gramatica.NUM_PROD; p++) {
            StringBuilder sb = new StringBuilder();
            sb.append("| ").append(p).append(" | `")
              .append(Gramatica.NOMBRES_NT[Gramatica.idNoTerminal(Gramatica.PRODUCCIONES[p][0])]);
            boolean primera = true;
            for (int i = 1; i < Gramatica.PRODUCCIONES[p].length; i++) {
                sb.append(primera ? " → " : " ")
                  .append(nombre(Gramatica.PRODUCCIONES[p][i]));
                primera = false;
            }
            if (primera) sb.append(" → ε");
            linea(sb + "` |");
        }

        // Sección de conjuntos FIRST y FOLLOW
        linea("### FIRSTFOLLOW");
        for (int nt = 0; nt < Gramatica.NUM_NT; nt++) {
            linea(String.format("| `%s` | %s | %s | %s |",
                Gramatica.NOMBRES_NT[nt],
                lista(Gramatica.FIRST[nt]),
                Gramatica.FIRST_EPS[nt] ? "si" : "no",
                lista(Gramatica.FOLLOW[nt])));
        }

        // Sección de tabla predictiva LL(1) y conflictos
        linea("### LL1");
        for (int nt = 0; nt < Gramatica.NUM_NT; nt++) {
            StringBuilder sb = new StringBuilder();
            for (TipoToken t : TipoToken.values()) {
                int p = Gramatica.TABLA[nt][t.ordinal()];
                if (p == -1) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append('`').append(t).append("`→").append(p);
            }
            linea(String.format("| `%s` | %s |", Gramatica.NOMBRES_NT[nt], sb));
        }

        linea("### CONFLICTOS");
        linea(String.valueOf(Gramatica.conflictos()));
    }

    /** Devuelve el nombre legible de un símbolo terminal ({@link TipoToken}) o no terminal de {@link Gramatica}. */
    private static String nombre(int sym) {
        return Gramatica.esTerminal(sym)
            ? TipoToken.values()[sym].name()
            : Gramatica.NOMBRES_NT[Gramatica.idNoTerminal(sym)];
    }

    /** Convierte un conjunto de terminales ({@link BitSet}) en una lista separada por comas. */
    private static String lista(BitSet bs) {
        if (bs.isEmpty()) return "—";
        List<String> l = new ArrayList<>();
        for (int t = bs.nextSetBit(0); t >= 0; t = bs.nextSetBit(t + 1))
            l.add(TipoToken.values()[t].name());
        return String.join(", ", l);
    }
}