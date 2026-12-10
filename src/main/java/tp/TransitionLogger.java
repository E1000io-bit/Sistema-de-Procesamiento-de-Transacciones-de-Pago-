package tp;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Logger estático de la simulación: registra la secuencia de disparos para verificar invariantes
 * y contabiliza las decisiones tomadas cuando hay conflictos (2 o más transiciones candidatas).
 *
 * <p>No tiene sincronización propia: {@link #record(int, String)} y
 * {@link #writeDecision(boolean[], int)} deben llamarse siempre bajo el mutex del monitor.
 */
public class TransitionLogger {

    private static BufferedWriter invariantsWriter;
    private static BufferedWriter decisionsWriter;
  
    private static int[] vecesCandidata;  // en decisiones con 2 o mas candidatas
    private static int[] vecesElegida;  // en decisiones con 2 o mas candidatas

    private TransitionLogger() {}

    /**
     * Sobrecarga pensada para tests: usa {@code "decisiones.log"} e inicializa los contadores
     * de conflicto bajo demanda.
     */
    public static void init(Path outputDirectory, String resultsLog) throws IOException {
        init(outputDirectory, resultsLog, "decisiones.log", 0);
    }

    /**
     * Crea (o pisa) los archivos de salida de la corrida.
     *
     * @param outputDirectory   Carpeta destino donde se guardarán ambos logs.
     * @param resultsLog        Nombre del archivo con la traza de disparos.
     * @param decisionsLog      Nombre del archivo con el resumen de conflictos.
     * @param transitionsAmount Cantidad de transiciones de la red.
     */
    public static void init(Path outputDirectory, String resultsLog, String decisionsLog, int transitionsAmount) throws IOException {

        Files.createDirectories(outputDirectory);

        vecesCandidata = new int[transitionsAmount];
        vecesElegida = new int[transitionsAmount];

        Path parent = outputDirectory.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        // Sin opciones = CREATE + TRUNCATE_EXISTING: cada corrida empieza de cero
        invariantsWriter = Files.newBufferedWriter(outputDirectory.resolve(resultsLog), StandardCharsets.UTF_8);
        decisionsWriter = Files.newBufferedWriter(outputDirectory.resolve(decisionsLog), StandardCharsets.UTF_8);
    }

    /** Escribe la línea de los invariantes. */
    public static void record(int transition, String threadName) throws IOException {
        if (invariantsWriter == null) {
            throw new IllegalStateException("TransitionLogger no inicializado: llamar a TransitionLogger.init(...) primero");
        }
        writeInvariant(transition, threadName);
    }

    /** Vuelca y cierra el archivo. Llamar despues de que todos los hilos terminaron. */
    public static void close() throws IOException {
        try {
            if (invariantsWriter != null) {
                invariantsWriter.close();
            }
        } finally {
            invariantsWriter = null;
            try {
                if (decisionsWriter != null) {
                    decisionsWriter.close();
                }
            } finally {
                decisionsWriter = null;
            }
        }
    }

    /**
     * Cuenta una decisión de la política: wakeable = m (candidatas) y next = la elegida.
     * La llama el monitor con el mutex tomado y ANTES de awake(next): después del awake el
     * mutex ya es del hilo despertado y dos hilos tocarían los contadores a la vez.
     *
     * @param wakeable Vector de candidatas ({@code m = Vs AND Vc}).
     * @param next     Índice de la transición elegida por la política.
     */
    public static void writeDecision(boolean[] wakeable, int next) {
 
        List<Integer> candidates = new ArrayList<>();

        for (int t = 0; t < wakeable.length; t++) {
            if (wakeable[t]) {
                candidates.add(t);
            }
        }
        if (candidates.size() < 2) {
            return;
        }
        if (vecesCandidata.length < wakeable.length) {   // si se inicializó sin la cantidad de transiciones
            vecesCandidata = new int[wakeable.length];
            vecesElegida = new int[wakeable.length];
        }

        candidates.forEach( t -> vecesCandidata[t]++ );
        vecesElegida[next]++;

    }

    /**
     * Escribe el resumen final de conflictos en {@code decisionsLog}.
     * Toma {@code sequence[1]} porque en cada invariante de transición la segunda transición
     * es la que compite en el punto de conflicto (P1).
     */
    public static void decisionsResult(NetConfig netConfig) {

        List<TransitionInvariant> invariants = netConfig.getTransitionInvariants();

        for (int i = 0; i < invariants.size(); i++) {
            write(decisionsWriter, formatLine(invariants.get(i).getName(), invariants.get(i).getSequence()[1]));
        }
    }

    private static String formatLine(String nombre, int transicion) {
        return nombre + " candidato: " + vecesCandidata[transicion] + ", elegido: " + vecesElegida[transicion];
    }

    // Privados: siempre se ejecutan con el monitor Logger.class ya tomado

    private static void writeInvariant(int transition, String threadName) {

        String line = String.join(";", threadName, "T" + Integer.toString(transition));

        write(invariantsWriter, line);
    }

    private static void write(BufferedWriter writer, String line) {

        if (writer == null) {
            throw new IllegalStateException("Logger no inicializado: llamar a TransitionLogger.init(...) primero");
        }

        try {
            writer.write(line);
            writer.newLine();

        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo escribir en el archivo de rastreo", e);
        }
    }
}