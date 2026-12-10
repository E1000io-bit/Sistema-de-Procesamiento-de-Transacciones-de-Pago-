package tp;

import java.nio.file.Path;

/**
 * Corre solo el análisis de invariantes con regex sobre un log que ya existe (no simula ni pisa el log).
 *
 * <p>Uso desde la terminal:
 * <pre>
 *   mvn compile exec:java -Dmain.class=tp.AnalyzeLog
 *   mvn compile exec:java -Dmain.class=tp.AnalyzeLog -Dexec.args="logs/otro.log"
 * </pre>
 */
public class AnalyzeLog {

    public static void main(String[] args) {
        Path log = args.length > 0 ? Path.of(args[0]) : Path.of("logs", "transiciones.log");

        InvariantAnalyzer analyzer = new InvariantAnalyzer(NetConfig.paymentServiceProvider().getTransitionInvariants());
        InvariantReport report = analyzer.analyze(log);

        System.out.println("Invariantes de transicion completos: " + report.getTotal());
        System.out.println(report);
        String leftover = report.getLeftover();
        System.out.println("Sobrante del log: " + (leftover.isEmpty() ? "(vacio)" : leftover));
    }
}
