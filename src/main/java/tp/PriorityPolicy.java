package tp;
import java.util.Random;

/**
 * Política con prioridades: intenta elegir la transición de mayor prioridad entre las
 * candidatas y desempata al azar si ninguna tiene prioridad definida.
 */
public class PriorityPolicy implements Policy {

    private final int[] priorityOrder;
    private final Random random;

    /**
     * @param priorityOrder Índices (0-based) ordenados de mayor a menor prioridad. No hace falta
     *                      incluir todas las transiciones: las ausentes compiten al azar si
     *                      ninguna prioritaria está habilitada.
     */
    public PriorityPolicy(int[] priorityOrder) {
        this.priorityOrder = priorityOrder.clone();
        this.random = new Random();
    }

    @Override
    public int choose(boolean[] m) {
        // Si alguna transición priorizada está en m, se elige la primera según el orden
        for (int t : priorityOrder) {
            if (t >= 0 && t < m.length && m[t]) {
                return t;
            }
        }
        // Si ninguna prioritaria está en m, se elige al azar
        return chooseRandom(m);
    }

    private int chooseRandom(boolean[] m) {
        int count = 0;
        for (boolean b : m) {
            if (b) count++;
        }
        if (count == 0) {
            throw new IllegalArgumentException("m no tiene transiciones habilitadas");
        }

        int n = random.nextInt(count);
        for (int t = 0; t < m.length; t++) {
            if (m[t] && n-- == 0) {
                return t;
            }
        }
        throw new IllegalStateException("Inalcanzable");
    }
}