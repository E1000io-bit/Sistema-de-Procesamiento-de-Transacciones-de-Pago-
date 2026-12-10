package tp;

import java.util.Arrays;

/**
 * Semántica temporal de la red: guarda el α de cada transición y desde cuándo está sensibilizada.
 * Ventana de cada transición: [α, ∞) contado desde que quedó sensibilizada (β = ∞).
 *
 * <p>No tiene sincronización propia: la usa {@link PetriNet}, siempre con el mutex del monitor tomado.
 */
public final class TimedTransitions {

    private static final long NOT_ENABLED = -1;

    private final long[] alpha;          // ms; 0 = inmediata
    private final long[] enabledSince;   // ms en que quedó sensibilizada; NOT_ENABLED si no lo está

    /**
     * @param alpha Tiempo de sensibilización en ms por transición (0 = inmediata).
     * @throws IllegalArgumentException si algún α es negativo.
     */
    public TimedTransitions(long[] alpha) {
        for (long a : alpha) {
            if (a < 0) {
                throw new IllegalArgumentException("Los α no pueden ser negativos");
            }
        }
        this.alpha = alpha.clone();
        this.enabledSince = new long[alpha.length];
        Arrays.fill(enabledSince, NOT_ENABLED);
    }

    public boolean isTimed(int t) {
        return alpha[t] > 0;
    }

    public boolean inWindow(int t, long now) {
        return timeToWait(t, now) == 0;
    }

    /**
     * ms que le faltan a t para entrar en su ventana: 0 si es inmediata, si no está sensibilizada
     * o si ya pasó α.
     *
     * <p>Mientras falte tiempo nunca devuelve 0 (todo está en ms enteros, no hay redondeo que lo
     * baje antes de tiempo). Importa porque el Monitor interpreta 0 como "no hay nada que esperar
     * por tiempo" y mandaría al hilo a la cola, donde nadie lo despertaría.
     */
    public long timeToWait(int t, long now) {
        if (!isTimed(t) || enabledSince[t] == NOT_ENABLED) {
            return 0;
        }
        long remaining = alpha[t] - (now - enabledSince[t]);
        return Math.max(0, remaining);
    }

    /** Marca que t quedó sensibilizada en el instante now: desde ahí cuenta su α. */
    public void setEnabledSince(int t, long now) {
        enabledSince[t] = now;
    }

    /** t dejó de estar sensibilizada: se borra la marca de tiempo */
    public void clear(int t) {
        enabledSince[t] = NOT_ENABLED;
    }
}