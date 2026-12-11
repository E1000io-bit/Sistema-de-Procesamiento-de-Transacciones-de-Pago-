package tp;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Monitor de concurrencia que guía la ejecución de la red de Petri: los hilos piden disparos con
 * {@link #fireTransition(int)} y el monitor decide cuándo puede avanzar cada uno. Es agnóstico a
 * la red: no nombra ninguna transición concreta.
 *
 * <p>Usa signal and exit: el hilo que despierta a otro le deja el mutex, por eso al salir no lo
 * libera. Ese traspaso es lo que obliga a que el {@link Mutex} sea un semáforo, sin dueño.
 */
public class Monitor implements MonitorInterface {

    private final Mutex mutex;
    private final Queues queues;
    private final PetriNet rdp;
    private final Policy policy;

    /**
     * {@code sleeping[t]}: hay un hilo durmiendo el α de {@code t} fuera del mutex. Mientras sea
     * true, ningún otro hilo dispara {@code t} aunque ya la vea habilitada: dispara primero el que
     * empezó a esperar, y no se le cuela el que llega justo cuando se abre la ventana.
     * Solo se lee y se escribe con el mutex tomado.
     */
    private final boolean[] sleeping;

    /**
     * Lo pone en true finish(): cuando se completaron los invariantes pedidos o cuando se cortó
     * la simulación por un error. Lo leen los hilos que despiertan de una cola.
     */
    private volatile boolean finished = false;

    public Monitor(PetriNet rdp, Policy policy) {
        this.rdp = rdp;
        this.policy = policy;
        this.mutex = new Mutex();
        this.queues = new Queues(rdp.getTransitionCount());
        this.sleeping = new boolean[rdp.getTransitionCount()];
    }

    @Override
    public boolean fireTransition(int transition) {
        mutex.acquire();

        while (true) {
            // break [simulación terminada]: se completaron los invariantes, o se cortó por un error
            if (finished || rdp.isFinished()) {
                finish();
                return false;
            }

            boolean k = !sleeping[transition] && rdp.isEnable(transition);

            if (k) {
                // [k == true]: t se puede disparar
                try {
                    rdp.fire(transition);
                    rdp.checkPlaceInvariants();
                    TransitionLogger.record(transition, Thread.currentThread().getName());

                } catch (PlaceInvariantException e) {
                    abort("Se violó un invariante de plaza después de disparar T" + transition);
                    throw e;

                } catch (IOException e) {
                    abort("No se pudo escribir el log después de disparar T" + transition);
                    throw new UncheckedIOException(e);
                }

                boolean[] vc = queues.someOneThere();  // con hilos esperando
                boolean[] vs = vsWithoutSleeping();
                boolean[] m = and(vs, vc);

                if (!isEmpty(m)) {
                    // [m != 0]: la política elige a quién despertar.
                    // Signal and exit: el hilo despertado hereda el mutex, por eso acá no hay release().
                    int next = policy.choose(m);
                    // Antes de awake(): después el mutex ya es del hilo despertado
                    TransitionLogger.writeDecision(m, next);
                    queues.awake(next);

                } else {
                    // [m == 0]: nadie para despertar
                    mutex.release();
                }
                return true;
            }

            // [k == false]: t no se puede disparar
            if (!sleeping[transition] && rdp.timeToWait(transition) > 0) {
                // Tiene marcado pero todavía no pasó α: duerme fuera del mutex y reintenta.
                waitTimeWindow(transition);
            } else {
                // Sin marcado, o con otro hilo ya durmiendo el α de t: se anota y espera su turno.
                // register(t) va antes del release(): así el próximo hilo que entre ya lo ve
                // en someOneThere(), aunque todavía no se haya bloqueado en la cola.
                queues.register(transition);
                mutex.release();
                queues.await(transition);

                if (finished) {
                    // Lo despertó finish() con awakeAll(): no tiene el mutex, así que no lo libera.
                    return false;
                }
                // Lo despertó awake(t): heredó el mutex.
            }
        }
    }

    /**
     * Vs sin las transiciones que tienen un hilo durmiendo su α: ese hilo ya las tiene reservadas.
     * Si no se las saca, {@code m} puede elegir despertar a otro hilo de su cola, que solo volvería
     * a anotarse sin que nadie recalcule {@code m}, y el despertar se gastaría en vano.
     */
    private boolean[] vsWithoutSleeping() {
        boolean[] vs = rdp.vectorEnable();
        for (int t = 0; t < vs.length; t++) {
            if (sleeping[t]) {
                vs[t] = false;
            }
        }
        return vs;
    }

    /** m = Vs AND Vc, posición por posición. */
    private boolean[] and(boolean[] vs, boolean[] vc) {
        boolean[] m = new boolean[vs.length];
        for (int i = 0; i < vs.length; i++) {
            m[i] = vs[i] && vc[i];
        }
        return m;
    }

    /** true si m == 0, es decir, si no hay ninguna transición para despertar. */
    private boolean isEmpty(boolean[] m) {
        for (boolean b : m) {
            if (b) {
                return false;
            }
        }
        return true;
    }

    /**
     * Semántica temporal: suelta el mutex, duerme lo que le falta a t para entrar en su
     * ventana de tiempo y vuelve a tomar el mutex. Marca {@code sleeping[t]} durante todo el
     * trayecto, incluida la espera por recuperar el mutex: ahí es cuando otro hilo podría
     * colarse.
     */
    private void waitTimeWindow(int t) {
        long ms = rdp.timeToWait(t);
        sleeping[t] = true;
        mutex.release();
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        mutex.acquire();
        sleeping[t] = false;
    }

    /**
     * Corta la simulación por un error. Se llama con el mutex tomado, antes de volver a tirar
     * la excepción: avisa por consola y hace finish() para que el resto de los hilos termine.
     */
    private void abort(String reason) {
        System.err.println("Simulacion cortada por " + Thread.currentThread().getName() + ": " + reason);
        finish();
    }

    /**
     * Fin de la simulación: despierta a todos los hilos que estaban en las colas y suelta el
     * mutex. Se llama con el mutex tomado.
     */
    private void finish() {
        finished = true;
        queues.awakeAll();
        mutex.release();
    }
}
