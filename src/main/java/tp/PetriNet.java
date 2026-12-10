package tp;

import java.util.Arrays;
import java.util.List;


/**
 * Red de Petri temporal genérica: no sabe nada de la red de pagos, todo sale de NetConfig.
 *
 * <p>Contrato con el Monitor: todos los métodos se llaman con el mutex del monitor tomado,
 * por eso no hay sincronización propia (igual que Queues).
 *
 * <p>Consultas principales sobre el estado de la red:
 * <ul>
 *   <li>{@link #vectorEnable()}: sensibilizadas solo por marcado, sin mirar el tiempo (Vs).</li>
 *   <li>{@link #isEnable(int)}: marcado suficiente y, si es temporal, ya está en su ventana [α, ∞).</li>
 *   <li>{@link #timeToWait(int)}: ms que faltan para entrar en la ventana. Es mayor que 0 solo si
 *       tiene marcado y todavía no pasó α; en cualquier otro caso es 0.</li>
 *   <li>{@link #isFinished()}: ya se disparó {@code targetInvariants} veces la transición de cierre.</li>
 * </ul>
 */
public final class PetriNet {

    private final int[][] pre;
    private final int[][] post;
    private final int[] marking;
    private final List<PlaceInvariant> placeInvariants;
    private final TimedTransitions timed;
    private final int[] firings;                 // disparos por transición
    private final int completionTransition;
    private final int targetInvariants;
    private int completedInvariants;

    /**
     * Crea la red en el marcado inicial de {@code cfg}, que ya tiene que cumplir los invariantes de plaza.
     *
     * @param cfg Configuración de la red.
     * @throws PlaceInvariantException si el marcado inicial viola algún invariante de plaza.
     */
    public PetriNet(NetConfig cfg) {
        this.pre = cfg.getPre();                 // los getters ya devuelven copias
        this.post = cfg.getPost();
        this.marking = cfg.getInitialMarking();
        this.placeInvariants = cfg.getPlaceInvariants();
        this.timed = new TimedTransitions(cfg.getAlpha());
        this.firings = new int[getTransitionCount()];
        this.completionTransition = cfg.getCompletionTransition();
        this.targetInvariants = cfg.getTargetInvariants();
        this.completedInvariants = 0;

        checkPlaceInvariants();                  // falla rápido: una configuración mal cargada se detecta acá, no en el primer disparo

        // Las que arrancan sensibilizadas empiezan a contar su α desde ahora
        updateEnabledSince(new boolean[getTransitionCount()], -1);
    }

    /**
     * Indica si {@code t} se puede disparar ya: tiene marcado suficiente y, si es temporal,
     * cumplió su α.
     */
    public boolean isEnable(int t) {
        checkTransition(t);
        return isMarkingEnabled(t) && timed.inWindow(t, now());
    }

    /**
     * Dispara la transición indicada actualizando el marcado: M' = M - pre[.][t] + post[.][t].
     *
     * @throws IllegalStateException si la transición no tiene tokens suficientes o aún no cumplió su α.
     */
    public void fire(int t) {
        if (!isEnable(t)) {
            throw new IllegalStateException("T" + t + " no está habilitada (marcado " + Arrays.toString(marking) + ")");
        }
        boolean[] before = vectorEnable();

        for (int p = 0; p < marking.length; p++) {
            marking[p] += post[p][t] - pre[p][t];
        }
        firings[t]++;
        if (t == completionTransition) {
            completedInvariants++;
        }

        updateEnabledSince(before, t);
    }

    /**
     * Verifica que el marcado actual cumpla todos los invariantes de plaza (requisito 12).
     *
     * @throws PlaceInvariantException si alguno no se cumple; el mensaje incluye la ecuación
     *         violada y el marcado.
     */
    public void checkPlaceInvariants() {
        for (PlaceInvariant inv : placeInvariants) {
            if (!inv.holds(marking)) {
                throw new PlaceInvariantException("No se cumple " + inv + " con el marcado "
                        + Arrays.toString(marking));
            }
        }
    }

    /**
     * Calcula Vs, la sensibilización solo por marcado (el tiempo no se mira: una transición
     * temporal con tokens pero antes de su α figura como sensibilizada).
     */
    public boolean[] vectorEnable() {
        boolean[] vs = new boolean[getTransitionCount()];
        for (int t = 0; t < vs.length; t++) {
            vs[t] = isMarkingEnabled(t);
        }
        return vs;
    }

    public long timeToWait(int t) {
        checkTransition(t);
        if (!isMarkingEnabled(t)) {
            return 0;
        }
        return timed.timeToWait(t, now());
    }

    public boolean isFinished() {
        return completedInvariants >= targetInvariants;
    }

    public int getTransitionCount() {
        return pre[0].length;
    }

    public int[] getMarking() {
        return marking.clone();
    }

    public int[] getFirings() {
        return firings.clone();
    }

    public int getCompletedInvariants() {
        return completedInvariants;
    }

    private boolean isMarkingEnabled(int t) {
        for (int p = 0; p < marking.length; p++) {
            if (marking[p] < pre[p][t]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Actualiza desde cuándo está sensibilizada cada transición, comparando con el estado previo:
     * <ul>
     *   <li>recién sensibilizada: arranca a contar α ahora</li>
     *   <li>la que se acaba de disparar y sigue sensibilizada: es una sensibilización nueva, reinicia α</li>
     *   <li>dejó de estar sensibilizada: se borra la marca de tiempo</li>
     *   <li>seguía sensibilizada y no se disparó: no se toca (conserva lo que ya esperó)</li>
     * </ul>
     *
     * @param before Vector de sensibilización por marcado previo al disparo.
     * @param fired  Índice de la transición disparada, o {@code -1} en la inicialización.
     */
    private void updateEnabledSince(boolean[] before, int fired) {
        long now = now();
        boolean[] after = vectorEnable();
        for (int t = 0; t < after.length; t++) {
            if (!after[t]) {
                timed.clear(t);
            } else if (!before[t] || t == fired) {
                timed.setEnabledSince(t, now);
            }
        }
    }

    private void checkTransition(int t) {
        if (t < 0 || t >= getTransitionCount()) {
            throw new IllegalArgumentException("Transición inexistente: T" + t);
        }
    }

    // nanoTime y no currentTimeMillis: el reloj monotónico no salta si cambia la hora del
    // sistema. Resolución de 1 ms.
    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}