package tp;

import java.util.StringJoiner;

/**
 * Invariante de transición: conjunto de disparos que, ejecutados, devuelven la red al marcado inicial.
 * Ej.: Tarjeta = T0 T1 T2 T3 T9.
 *
 * <p>Formalmente es un vector de disparos x con C·x = 0 (C = matriz de incidencia), o sea que
 * indica cuántas veces dispara cada transición. Acá se guarda como secuencia ordenada porque
 * hace falta el orden para buscarlo en el log, y en esta red ese orden es único: dentro de
 * cada flujo las transiciones forman una cadena causal (T1 habilita T2, T2 habilita T3).
 */

public class TransitionInvariant {

    private final String name;
    private final int[] sequence;

    /**
     * @param name     Identificador legible del invariante (ej. "Tarjeta").
     * @param sequence Índices de las transiciones en orden causal de disparo.
     * @throws IllegalArgumentException si la secuencia está vacía.
     */
    public TransitionInvariant(String name, int[] sequence) {
        if (sequence.length == 0) {
            throw new IllegalArgumentException("El invariante " + name + " no tiene transiciones");
        }
        this.name = name;
        this.sequence = sequence.clone();
    }

    public String getName() {
        return name;
    }

    public int[] getSequence() {
        return sequence.clone();
    }

    /**
     * Regex de este invariante, para buscarlo en el log aplanado ("T0T1T4T2...").
     *
     * <p>Entre una transición y la siguiente admite cualquier texto, porque los hilos intercalan
     * los disparos de otras transacciones. El hueco {@code (.*?)} es lazy para tomar lo mínimo, y
     * {@code (?!\d)} evita que un número coincida con el comienzo de otro más largo (T1 con T10).
     * En esta red, con T0 a T9, no hace falta, sólo queda por si se cambia a una red con más de 10
     * transiciones.
     */
    public String toRegex() {
        StringJoiner sj = new StringJoiner("(.*?)");
        for (int t : sequence) {
            sj.add("T" + t + "(?!\\d)");
        }
        return sj.toString();
    }

    /** Ej.: "Tarjeta: T0 T1 T2 T3 T9". */
    @Override
    public String toString() {
        StringJoiner sj = new StringJoiner(" ", name + ": ", "");
        for (int t : sequence) {
            sj.add("T" + t);
        }
        return sj.toString();
    }
}