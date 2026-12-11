package tp;

/**
 * Hilo de la simulación (Template Method): repite en bucle la secuencia de transiciones de
 * {@link #getSequence()} hasta que {@link MonitorInterface#fireTransition(int)} devuelve
 * {@code false}, indicando que la simulación terminó (req. 3). Cada subclase solo define su secuencia.
 */
public abstract class Worker implements Runnable{

    private final MonitorInterface monitor;

    protected Worker(MonitorInterface monitor){
        this.monitor = monitor;
    }

    /**
     * @return Índices (0-based) de las transiciones que este hilo dispara en cada ciclo.
     */
    protected abstract int[] getSequence();

    @Override
    public final void run() {   // final: las subclases no cambian el ciclo, solo la secuencia
        //Guardo el recorrido
        int[] sequence = getSequence();
        while (true) {
            for (int transicion : sequence) {
                boolean disparo = monitor.fireTransition(transicion);
                if (!disparo) {
                    return;
                }
            }
        }
    }
}
