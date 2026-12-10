package tp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Analiza el log de disparos para contar cuántas veces se completó cada {@link TransitionInvariant}
 * y detectar si quedaron transiciones residuales sin cerrar ciclo.
 *
 * <p>Extrae los invariantes iterativamente mediante expresiones regulares con grupos de captura,
 * preservando las transiciones intercaladas de otros hilos en cada paso.
 */
public class InvariantAnalyzer {

    private static final Pattern TRANSITION = Pattern.compile("T\\d+");
    private static final String GAP = "(.*?)";

    private final List<TransitionInvariant> invariants;

    // Se calculan en buildPattern():
    // - wrapperGroup[i]: número de grupo de captura que envuelve la rama alternativa del invariante i
    // - gapGroups: números de todos los grupos (.*?) que capturan transiciones intercaladas
    private int[] wrapperGroup;
    private final List<Integer> gapGroups = new ArrayList<>();

    /**
     * @throws IllegalArgumentException si la lista de invariantes está vacía.
     */
    public InvariantAnalyzer(List<TransitionInvariant> invariants) {
        if (invariants.isEmpty()) {
            throw new IllegalArgumentException("No hay invariantes de transición para analizar");
        }
        this.invariants = List.copyOf(invariants);
    }

    /**
     * Procesa el archivo de log y devuelve el conteo por invariante junto con las transiciones
     * sobrantes que no lograron formar un ciclo completo.
     *
     * @param logFile Ruta al archivo generado por {@link TransitionLogger}.
     */
    public InvariantReport analyze(Path logFile) {
        String sequence = readSequence(logFile);
        Pattern pattern = buildPattern();

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (TransitionInvariant inv : invariants) {
            counts.put(inv.getName(), 0);
        }

        Matcher m = pattern.matcher(sequence);
        while (m.find()) {
            // Identifica cuál de las ramas alternativas (?:(...)|(...)) coincidió:
            // exactamente uno de los grupos envolventes será distinto de null.
            int i = 0;
            while (m.group(wrapperGroup[i]) == null) {
                i++;
            }
            counts.merge(invariants.get(i).getName(), 1, Integer::sum);

            // Reconstruye el tramo consumido dejando únicamente lo que estaba en los huecos (.*?).
            // Ej.: si sequence es "T0 T1 T0 T2 T3 T9" y matchea Tarjeta (T0..T3..T9),
            // between captura el "T0" intercalado y la cadena pasa a ser "T0".
            StringBuilder between = new StringBuilder();
            for (int g : gapGroups) {
                if (m.group(g) != null) {        // los huecos de las otras alternativas quedan en null
                    between.append(m.group(g));
                }
            }
            sequence = sequence.substring(0, m.start()) + between + sequence.substring(m.end());

            // Se reinicia el matcher sobre la cadena reducida para evitar problemas de índices
            // y permitir que las transiciones rescatadas formen nuevos matches desde el inicio.
            m = pattern.matcher(sequence);
        }

        return new InvariantReport(counts, sequence);
    }

    /**
     * Lee el log y devuelve las transiciones en orden, pegadas: {@code "T0T1T0T4..."}.
     *
     * <p>De cada línea extrae únicamente el primer campo con formato {@code T<número>}
     * (por ejemplo, de {@code "Tarjeta;T1"} toma {@code "T1"}), desacoplando el análisis del
     * formato o posición del nombre del hilo.
     */
    private String readSequence(Path logFile) {
        StringBuilder sb = new StringBuilder();
        try {
            for (String line : Files.readAllLines(logFile)) {
                for (String field : line.split("[;\\s]+")) {
                    if (TRANSITION.matcher(field).matches()) {
                        sb.append(field);
                        break;
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el log " + logFile, e);
        }
        return sb.toString();
    }

    /**
     * Construye una única regex combinada que reconoce cualquiera de los invariantes en una sola pasada,
     * factorizando el prefijo y sufijo que comparten todos para evitar backtracking innecesario.
     *
     * <p>Estructura generada (ejemplo con Tarjeta, AltoRiesgo y Transferencia):
     * <pre>
     *   T0 (.*?) (?: (T1(.*?)T2(.*?)T3) | (T4(.*?)T5) | (T6(.*?)T7(.*?)T8) ) (.*?) T9
     *       g1        g2   g3      g4      g5   g6      g7   g8      g9       g10
     * </pre>
     * Donde {@code wrapperGroup =} y {@code gapGroups = [1, 3, 4, 6, 8, 9, 10]}.
     */
    private Pattern buildPattern() {
        List<int[]> seqs = new ArrayList<>();
        for (TransitionInvariant inv : invariants) {
            seqs.add(inv.getSequence());
        }
        int shortest = Integer.MAX_VALUE;
        for (int[] seq : seqs) {
            shortest = Math.min(shortest, seq.length);
        }

        // Calcula cuántas transiciones comparten todos al inicio y al final.
        // La condición (prefix + suffix < shortest) evita que prefijo y sufijo se solapen
        // si todos los invariantes fueran idénticos.
        int prefix = 0;
        while (prefix < shortest && sameAt(seqs, prefix, false)) {
            prefix++;
        }
        int suffix = 0;
        while (prefix + suffix < shortest && sameAt(seqs, suffix, true)) {
            suffix++;
        }

        StringBuilder regex = new StringBuilder();
        int group = 0;
        gapGroups.clear();
        wrapperGroup = new int[invariants.size()];
        int[] first = seqs.get(0);

        // 1. Principio común (ej. T0)
        for (int k = 0; k < prefix; k++) {
            if (k > 0) {
                regex.append(GAP);
                gapGroups.add(++group);
            }
            regex.append(token(first[k]));
        }
        if (prefix > 0) {
            regex.append(GAP);
            gapGroups.add(++group);
        }

        // 2. Medio: una alternativa por invariante, cada una envuelta en su grupo
        regex.append("(?:");
        for (int i = 0; i < seqs.size(); i++) {
            int[] seq = seqs.get(i);
            if (i > 0) {
                regex.append('|');
            }
            regex.append('(');
            wrapperGroup[i] = ++group;
            for (int k = prefix; k < seq.length - suffix; k++) {
                if (k > prefix) {
                    regex.append(GAP);
                    gapGroups.add(++group);
                }
                regex.append(token(seq[k]));
            }
            regex.append(')');
        }
        regex.append(')');

        // 3. Final común (ej. T9)
        int[] last = seqs.get(0);
        for (int k = last.length - suffix; k < last.length; k++) {
            regex.append(GAP);
            gapGroups.add(++group);
            regex.append(token(last[k]));
        }

        return Pattern.compile(regex.toString());
    }

    /**
     * Indica si todas las secuencias tienen exactamente la misma transición en una posición dada.
     *
     * @param pos     Desplazamiento 0-based (0 es el inicio si {@code fromEnd} es {@code false},
     *                o el último elemento si es {@code true}).
     * @param fromEnd {@code true} para comparar contando desde el final de cada secuencia.
     */
    private static boolean sameAt(List<int[]> seqs, int pos, boolean fromEnd) {
        int[] ref = seqs.get(0);
        int value = fromEnd ? ref[ref.length - 1 - pos] : ref[pos];
        for (int[] seq : seqs) {
            int v = fromEnd ? seq[seq.length - 1 - pos] : seq[pos];
            if (v != value) {
                return false;
            }
        }
        return true;
    }

    /**
     * Genera el token regex para {@code t} con negative lookahead {@code (?!\d)}, evitando
     * que un número corto coincida con el prefijo de otro más largo (ej. T1 con T10).
     */
    private static String token(int t) {
        return "T" + t + "(?!\\d)";
    }
}
