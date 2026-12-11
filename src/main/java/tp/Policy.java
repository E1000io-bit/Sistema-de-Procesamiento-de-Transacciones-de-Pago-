package tp;

/**
 * Política de resolución de conflictos para el monitor: decide qué transición despertar
 * cuando hay varias habilitadas con hilos esperando.
 */
public interface Policy {

    /**
     * Elige UNA transición entre las habilitadas.
     *
     * @param m vector de candidatas m = Vs AND Vc ({@code m[t] == true} si {@code t} está sensibilizada, la política la deja disparar y tiene hilos esperando)
     * @return índice de la transición elegida
     * @throws IllegalArgumentException si ninguna transición está en {@code true}.
     */
    int choose(boolean[] m);
}
