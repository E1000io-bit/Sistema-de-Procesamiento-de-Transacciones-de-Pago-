package tp;

/** Hilo de cierre: dispara T9 después del join de los flujos en P9. */
public class SettlementWorker extends Worker{

    private static final int[] SEQUENCE = {9};

    public SettlementWorker(MonitorInterface monitor){
        super(monitor);
    }

    @Override
    protected int[] getSequence(){
        return SEQUENCE.clone();
    }
}
