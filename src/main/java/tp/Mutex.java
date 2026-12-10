package tp;

import java.util.concurrent.Semaphore;

/**
 *  Exclusión mutua del monitor: un semáforo binario justo (FIFO).
 *  Quien llama a {@link #acquire()} es el único dueño hasta que llame a {@link #release()}.
 */
public class Mutex {

    private final Semaphore semaphore;

    public Mutex() {
        this.semaphore = new Semaphore(1, true); // fair = true: los hilos obtienen el mutex en orden de llegada (evita inanición)
    }

    /**
     * Bloquea hasta obtener el mutex. Es ininterrumpible para no perder el interrupt
     * y garantizar que el hilo nunca salga del método sin el lock.
     */
    public void acquire() {
        semaphore.acquireUninterruptibly();
    }

    /**
     * Libera el mutex.
     *
     * @throws IllegalStateException si el permiso ya estaba libre (indica un {@code release}
     *         sin {@code acquire} previo; se corta rápido en vez de romper la exclusión mutua en silencio).
     */
    public void release() {
        if (semaphore.availablePermits() > 0) {
            throw new IllegalStateException("Mutex liberado sin  estar tomado (release de más)");
        }
        semaphore.release();
    }
}