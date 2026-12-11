package tp;

import java.util.concurrent.Semaphore;

/**
 * Colas de espera del monitor: un semáforo justo (iniciado en 0) por cada transición.
 *
 * <p>Contrato de concurrencia: {@link #register(int)}, {@link #awake(int)},
 * {@link #someOneThere()} y {@link #awakeAll()} deben llamarse siempre con el mutex del
 * monitor tomado, por lo que {@code waiting[]} no requiere sincronización propia.
 * Solo {@link #await(int)} se invoca sin el mutex (una vez que el hilo ya lo soltó).
 */
public class Queues {

    private final Semaphore[] queues;
    private final int[] waiting;

    /**
     * @param transitions Cantidad total de transiciones de la red (índices 0-based).
     */
    public Queues(int transitions) {
        this.queues = new Semaphore[transitions];
        this.waiting = new int[transitions];
        for (int t = 0; t < transitions; t++) {
            queues[t] = new Semaphore(0, true); // FIFO dentro de cada transición
        }
    }

    /**
     * Registra al hilo como esperando en {@code t}. Debe llamarse con el mutex tomado,
     * antes de soltarlo para ir a {@link #await(int)}.
     */
    public void register(int t) {
        waiting[t]++;
    }

    /**
     * Bloquea al hilo en la cola de {@code t} (debe llamarse ya sin el mutex).
     *
     * <p>Evita <i>lost wakeups</i>: si {@link #awake(int)} ocurre entre la liberación del mutex
     * y esta llamada, el permiso queda guardado en el semáforo y el hilo continúa sin bloquearse.
     */
    public void await(int t) {
        queues[t].acquireUninterruptibly();
    }

    /**
     * @throws IllegalStateException si no hay hilos registrados esperando en {@code t}.
     */
    public void awake(int t) {
        if (waiting[t] <= 0) {
            throw new IllegalStateException("awake(" + t + ") sin hilos esperando");
        }
        waiting[t]--;
        queues[t].release();
    }

    public boolean[] someOneThere() {
        boolean[] vc = new boolean[waiting.length];
        for (int t = 0; t < waiting.length; t++) {
            vc[t] = waiting[t] > 0;
        }
        return vc;
    }

    public void awakeAll() {
        for (int t = 0; t < waiting.length; t++) {
            while (waiting[t] > 0) {
                awake(t);
            }
        }
    }
}