package tp;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resultado del análisis de invariantes de transición generado por {@link InvariantAnalyzer}.
 */
public class InvariantReport {

    private final Map<String, Integer> countByInvariant;   // conserva el orden de NetConfig
    private final String leftover;

    /**
     * @param counts   Cantidad de ciclos completos por nombre de invariante.
     * @param leftover Cadena residual con las transiciones que no cerraron ningún invariante
     *                 ({@code ""} si toda la traza quedó cubierta).
     */
    public InvariantReport(Map<String, Integer> counts, String leftover) {
        this.countByInvariant = Collections.unmodifiableMap(new LinkedHashMap<>(counts));
        this.leftover = leftover;
    }

    /**
     * @return Cantidad de veces que se completó el invariante {@code name} (0 si no existe).
     */
    public int getCount(String name) {
        return countByInvariant.getOrDefault(name, 0);
    }

    /**
     * @return Suma de todos los invariantes completados, sin distinguir tipo.
     */
    public int getTotal() {
        int total = 0;
        for (int c : countByInvariant.values()) {
            total += c;
        }
        return total;
    }

    /**
     * @return Transiciones sueltas que quedaron sin formar ciclos completos (ej. {@code "T0T0T1T2"}),
     *         o {@code ""} si no sobró ninguna.
     */
    public String getLeftover() {
        return leftover;
    }

    /**
     * Formatea un resumen con la cantidad y el porcentaje de participación de cada invariante (req. 8).
     */
    @Override
    public String toString() {
        int total = getTotal();
        StringBuilder sb = new StringBuilder("Invariantes por tipo:");
        for (Map.Entry<String, Integer> e : countByInvariant.entrySet()) {
            double pct = total == 0 ? 0 : 100.0 * e.getValue() / total;
            sb.append(String.format("%n  %-15s %4d  (%5.1f %%)", e.getKey(), e.getValue(), pct));
        }
        return sb.toString();
    }
}
