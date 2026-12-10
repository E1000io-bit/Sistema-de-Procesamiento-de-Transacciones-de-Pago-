package tp;

/**
 * Interfaz del monitor de concurrencia, tal como la pide la consigna.
 */
public interface MonitorInterface {

    /**
     * Intenta disparar la transición indicada. Si no está sensibilizada, el hilo
     * se bloquea hasta que pueda dispararla.
     *
     * @param transition índice (0-based) de la transición a disparar
     * @return true si la transición se disparó; false si la simulación ya terminó
     *         y el hilo tiene que dejar de pedir disparos
     * @throws PlaceInvariantException si el disparo dejó la red violando un invariante de plaza;
     *         la simulación se corta antes de que se propague
     * @throws java.io.UncheckedIOException si no se pudo escribir el log del disparo;
     *         la simulación se corta antes de que se propague
     */
    boolean fireTransition(int transition);
}
