package tp;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Valida los T-invariantes de un log de transiciones con una única expresión regular,
 * conservando los números de línea originales para reportar entradas incoherentes.
 *
 * <p>Ejecución por terminal (desde la raíz del proyecto):
 * {@code java src/tp/ValidateInvariants.java logs/transiciones_aleatoria_1.txt}
 */
public class ValidateInvariants {

    private static final Pattern INVARIANTS_REGEX = Pattern.compile(
            "T0(.*?)"
                    + "(?:T1(.*?)T2(.*?)T3"   // tarjeta
                    + "|T4(.*?)T5"            // alto riesgo
                    + "|T6(.*?)T7(.*?)T8)"    // transferencia
                    + "(.*?)T9");

    private static final Pattern TRANSITION = Pattern.compile("T\\d");

    /**
     * Para cada transicion, las transiciones que pueden haber disparado justo antes dentro
     * del mismo invariante (T0 no tiene: abre un invariante nuevo). Refleja los caminos de
     * {@link #INVARIANTS_REGEX}; si se cambia uno, hay que actualizar el otro.
     */
    private static final Map<String, List<String>> PREVIOUS_IN_PATH = Map.of(
            "T1", List.of("T0"),
            "T2", List.of("T1"),
            "T3", List.of("T2"),
            "T4", List.of("T0"),
            "T5", List.of("T4"),
            "T6", List.of("T0"),
            "T7", List.of("T6"),
            "T8", List.of("T7"),
            "T9", List.of("T3", "T5", "T8"));

    private static final String DEFAULT_LOG_NAME = "transiciones.log";

    // Cada transición elegida es exclusiva de un único invariante y representa su paso final
    // antes del join (T9), por lo que su frecuencia total en el log coincide con la del flujo.
    private static final Map<String, String> TYPE_BY_TRANSITION = new LinkedHashMap<>();

    static {
        TYPE_BY_TRANSITION.put("T3", "Tarjeta");
        TYPE_BY_TRANSITION.put("T5", "Alto riesgo");
        TYPE_BY_TRANSITION.put("T8", "Transferencia");
    }

    /** Una linea del log: numero de linea (desde 1), texto original y transicion disparada. */
    private record LogEntry(int lineNumber, String text, String transition) {
    }

    /** Resultado de la validacion: entradas que sobraron, cuantos invariantes y en cuantas pasadas. */
    private record Result(List<LogEntry> remaining, int total, int iterations) {
    }

    /** Busca DEFAULT_LOG_NAME desde el directorio de trabajo; gana el que este más cerca de la raíz. */
    private static Path findDefaultLog() throws IOException {

        Path root = Path.of("").toAbsolutePath();
        try (Stream<Path> paths = Files.walk(root)) {
            return paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().equals(DEFAULT_LOG_NAME))
                    .min(Comparator.comparingInt(Path::getNameCount))
                    .orElseThrow(() -> new FileNotFoundException(
                            "No se encontro " + DEFAULT_LOG_NAME + " dentro de " + root));
        }
    }

    private static List<LogEntry> parse(List<String> lines) {

        List<LogEntry> entries = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i).strip();
            Matcher matcher = TRANSITION.matcher(text);
            if (matcher.find()) {
                entries.add(new LogEntry(i + 1, text, matcher.group()));
            }
        }
        return entries;
    }

    /**
     * Elimina iterativamente los invariantes completos en pasadas por lotes (marcando caracteres
     * consumidos en lugar de cortar el String en cada match) para preservar el mapeo hacia los
     * {@link LogEntry} y sus números de línea originales.
     */
    private static Result validate(List<LogEntry> entries) {

        List<LogEntry> remaining = new ArrayList<>(entries);
        int iterations = 0;
        int total = 0;

        while (true) {
            // Cadena compacta con solo las transiciones, y en que caracter empieza cada una.
            StringBuilder compact = new StringBuilder();
            int[] startOfEntry = new int[remaining.size()];
            for (int i = 0; i < remaining.size(); i++) {
                startOfEntry[i] = compact.length();
                compact.append(remaining.get(i).transition());
            }

            boolean[] consumed = new boolean[compact.length()];
            int matches = 0;
            Matcher matcher = INVARIANTS_REGEX.matcher(compact);
            while (matcher.find()) {
                matches++;
                // Se consume todo el match menos lo que quedo capturado en los grupos.
                for (int c = matcher.start(); c < matcher.end(); c++) {
                    consumed[c] = true;
                }
                for (int g = 1; g <= matcher.groupCount(); g++) {
                    if (matcher.start(g) < 0) {
                        continue;
                    }
                    for (int c = matcher.start(g); c < matcher.end(g); c++) {
                        consumed[c] = false;
                    }
                }
            }

            if (matches == 0) {
                break;
            }

            List<LogEntry> next = new ArrayList<>();
            for (int i = 0; i < remaining.size(); i++) {
                if (!consumed[startOfEntry[i]]) {
                    next.add(remaining.get(i));
                }
            }
            remaining = next;
            total += matches;
            iterations++;
        }
        return new Result(remaining, total, iterations);
    }

    /**
     * Verifica que las transiciones sobrantes sean invariantes incompletos: cada transicion
     * debe continuar un invariante que haya quedado abierto antes en el log.
     *
     * @return las entradas que no encajan en ningun invariante (vacio si todo es coherente)
     */
    private static List<LogEntry> findIncoherent(List<LogEntry> leftover) {

        // Cantidad de invariantes abiertos segun su ultima transicion disparada.
        Map<String, Integer> open = new HashMap<>();
        List<LogEntry> incoherent = new ArrayList<>();

        for (LogEntry entry : leftover) {
            String transition = entry.transition();
            if (transition.equals("T0")) {
                open.merge("T0", 1, Integer::sum);
                continue;
            }
            String from = PREVIOUS_IN_PATH.getOrDefault(transition, List.of()).stream()
                    .filter(previous -> open.getOrDefault(previous, 0) > 0)
                    .findFirst()
                    .orElse(null);
            if (from == null) {
                incoherent.add(entry);
                continue;
            }
            open.merge(from, -1, Integer::sum);
            if (!transition.equals("T9")) {
                open.merge(transition, 1, Integer::sum);
            }
        }
        return incoherent;
    }

    private static String joinLineNumbers(List<LogEntry> entries) {
        return entries.stream()
                .map(entry -> String.valueOf("Línea: " + entry.lineNumber + ". Flujo: " + entry.text))
                .collect(Collectors.joining("\n"));
    }

    public static void main(String[] args) {

        if (args.length > 1) {

            System.out.println("COMANDO POR TERMINAL: java ~/ValidateInvariants.java {logPath} ");
            System.exit(2);
        }

        List<String> lines;
        try {
            Path logPath;
            if (args.length == 1) {
                logPath = Path.of(args[0]);
            } else {
                logPath = findDefaultLog();
                System.out.println("Sin argumentos, usando: " + logPath);
            }
            lines = Files.readAllLines(logPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("No se pudo leer el archivo: " + e.getMessage());
            System.exit(2);
            return;
        }

        List<LogEntry> entries = parse(lines);

        Map<String, Integer> transitions = new LinkedHashMap<>();
        for (LogEntry entry : entries) {
            transitions.merge(entry.transition(), 1, Integer::sum);
        }

        Result result = validate(entries);

        System.out.println("Disparos en el log: " + entries.size() + "\n");
        System.out.println("Invariantes encontrados: " + result.total()
                + " (en " + result.iterations() + " pasadas)");
        TYPE_BY_TRANSITION.forEach((transition, type) ->
                System.out.printf("  %-14s %d%n", type, transitions.getOrDefault(transition, 0)));

        List<LogEntry> incoherent = findIncoherent(result.remaining());

        if (incoherent.isEmpty()) {
            System.out.println("\nRESULTADO: OK - todas las transiciones forman invariantes válidos");
            if (!result.remaining().isEmpty()) {
                System.out.println("Sobran " + result.remaining().size()
                        + " transiciones de invariantes incompletos: \n\n"
                        + joinLineNumbers(result.remaining()));
            }
            System.exit(0);
        }
        System.out.println("\n RESULTADO: ERROR - transiciones que no corresponden a ningun invariante valido: \n");
        for (LogEntry entry : incoherent) {
            System.out.printf("Linea %d: %s%n", entry.lineNumber(), entry.text());
        }
        System.exit(1);
    }
}