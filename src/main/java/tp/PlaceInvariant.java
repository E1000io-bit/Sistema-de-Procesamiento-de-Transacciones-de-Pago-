package tp;
import java.util.Arrays;

/**
 * Invariante de plaza: ecuación lineal sobre el marcado que se cumple en todo marcado
 * alcanzable de la red: sum(weights[i] * marking[i]) == value.
 *
 * <p>Ej.: el invariante del gateway, M(P2) + M(P3) + M(P4) + M(P7) = 1, dice que el gateway
 * (P7) está libre o lo está usando exactamente una transacción (en P2, P3 o P4).
 */

public class PlaceInvariant {

    private final String name;
    private final int[] weights; // un peso por plaza (índice i = plaza Pi); 0 si la plaza no participa
    private final int value;

    /**
     * @param name    Identificador legible del invariante (ej. "Gateway").
     * @param weights Vector de pesos por plaza; su longitud define la cantidad de plazas de la red.
     * @param value   Constante esperada de la suma ponderada.
     */
    public PlaceInvariant(String name, int[] weights, int value) {
        this.name = name;
        this.weights = Arrays.copyOf(weights, weights.length);  // evita mutaciones externas del arreglo
        this.value = value;
    }

    /**
     * Evalúa si un marcado dado satisface la ecuación del invariante.
     *
     * @param marking Vector con la cantidad de tokens por plaza.
     * @return true si el marcado cumple la ecuación.
     * @throws IllegalArgumentException si el marcado y el invariante tienen distinta cantidad
     *         de plazas. Se lanza en vez de devolver false porque es un error de configuración,
     *         no una violación del invariante.
     */
    public boolean holds(int[] marking) {
        if (marking.length != weights.length) {
            throw new IllegalArgumentException("El marcado tiene " + marking.length
                                               + " plazas y el invariante " + name
                                               + " espera " + weights.length);
        }
        int sum = 0;
        for (int p = 0; p < weights.length; p++) {
            sum += weights[p] * marking[p];
        }
        return sum == value;
    }

    public String getName() {
        return name;
    }

    /**
     * Formato legible para informes y mensajes de error.
     * Ej.: "Gateway: M(P2) + M(P3) + M(P4) + M(P7) = 1".
     */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(name).append(": ");
        boolean first = true;
        for (int p = 0; p < weights.length; p++) {
            if (weights[p] == 0) continue;
            if (!first) sb.append(" + ");
            if (weights[p] != 1) sb.append(weights[p]).append("*");
            sb.append("M(P").append(p).append(")");
            first = false;
        }
        return sb.append(" = ").append(value).toString();
    }
}