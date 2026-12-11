package tp;

/** Hilo de admisión: dispara T0 antes del punto de conflicto en P1. */
public class AdmissionWorker extends Worker{

    private static final int[] SEQUENCE = {0};

    public AdmissionWorker(MonitorInterface monitor){
        super(monitor);
    }

    @Override
    protected int[] getSequence(){
        return SEQUENCE.clone();
    }
}
