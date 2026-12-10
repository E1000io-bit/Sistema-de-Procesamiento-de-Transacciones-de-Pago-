package tp;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/*
 Orden de llegada en las transiciones temporales (flag sleeping del Monitor): si un hilo ya está
 durmiendo el α de una transición, otro que pida la misma no se le adelanta, ni siquiera si llega
 justo cuando se abre la ventana.
 Son tests de carrera: el primero repite el caso muchas veces porque, sin el flag, el
 adelantamiento ocurre solo a veces (en las pruebas, entre 1 de cada 4 y 1 de cada 6 intentos).
 El logger es estático, por eso estos tests no corren en paralelo.
*/
class MonitorOrderTest {

    private static final long ALPHA_MS = 40;

    @TempDir
    Path tmp;

    // P0 (con tokens) --T0 temporal--> P1. La simulación termina al disparar T0 'target' veces.
    private static NetConfig timedNet(int tokens, int target) {
        return new NetConfig(new int[][]{{1}, {0}}, new int[][]{{0}, {1}}, new int[]{tokens, 0},
                new long[]{ALPHA_MS},
                List.of(new PlaceInvariant("Tokens", new int[]{1, 1}, tokens)),
                List.of(new TransitionInvariant("Fire", new int[]{0})),
                0, target, new int[0]);
    }

    @Test
    void noQueueJump() throws Exception {
        int trials = 60;
        Random random = new Random(42);
        int jumps = 0;

        info("noQueueJump: " + trials + " intentos. A pide T0 y duerme su alfa de " + ALPHA_MS
                + " ms; B pide T0 justo cuando se abre la ventana.");
        for (int i = 0; i < trials; i++) {
            TransitionLogger.init(tmp, "transiciones.log");
            long base = System.nanoTime();
            PetriNet net = new PetriNet(timedNet(2, 1));   // su α empieza a correr acá
            Monitor monitor = new Monitor(net, new RandomPolicy());

            // B pide T0 entre 0 y 1,5 ms después de que se abre la ventana. Se cuela si el monitor
            // deja que dispare antes que A, que ya estaba durmiendo.
            long arrivalB = ALPHA_MS * 1_000_000L + (long) (random.nextDouble() * 1_500_000);
            Thread a = new Thread(() -> monitor.fireTransition(0), "A");
            Thread b = new Thread(() -> {
                while (System.nanoTime() - base < arrivalB) {
                    // espera activa: Thread.sleep no tiene la precisión de microsegundos que hace falta
                }
                monitor.fireTransition(0);
            }, "B");

            a.start();
            awaitSleep(a);
            b.start();
            a.join(5_000);
            b.join(5_000);
            TransitionLogger.close();

            assertFalse(a.isAlive() || b.isAlive(), "Se colgó el intento " + i);
            String first = Files.readAllLines(tmp.resolve("transiciones.log")).get(0);
            if (first.startsWith("B;")) {
                jumps++;
            }
        }
        info("noQueueJump: B se adelanto a A en " + jumps + " de " + trials + " intentos (tiene que ser 0).");
        assertEquals(0, jumps, "B se le adelantó a A en " + jumps + " de " + trials + " intentos");
    }

    @Test
    void fifoOrder() throws Exception {
        TransitionLogger.init(tmp, "transiciones.log");
        PetriNet net = new PetriNet(timedNet(3, 3));
        Monitor monitor = new Monitor(net, new RandomPolicy());

        info("fifoOrder: A, B y C piden T0 con 10 ms de diferencia; solo hay 3 tokens y cada disparo reinicia el alfa.");
        List<Thread> threads = new ArrayList<>();
        for (String name : List.of("A", "B", "C")) {
            Thread t = new Thread(() -> monitor.fireTransition(0), name);
            threads.add(t);
            t.start();
            Thread.sleep(10);   // alcanza para que el hilo ya esté anotado antes de que llegue el siguiente
        }
        for (Thread t : threads) {
            t.join(5_000);
        }
        TransitionLogger.close();

        List<String> fired = Files.readAllLines(tmp.resolve("transiciones.log"));
        info("fifoOrder: orden de disparo " + fired + " (esperado [A;T0, B;T0, C;T0]).");
        assertTrue(threads.stream().noneMatch(Thread::isAlive), "Quedaron hilos colgados");
        assertEquals(List.of("A;T0", "B;T0", "C;T0"), fired);
    }

    private static void info(String message) {
        System.out.println("[MonitorOrderTest] " + message);
    }

    private static void awaitSleep(Thread t) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 2_000;
        while (t.getState() != Thread.State.TIMED_WAITING && System.currentTimeMillis() < deadline) {
            Thread.sleep(1);
        }
        assertEquals(Thread.State.TIMED_WAITING, t.getState(), "El hilo tendría que estar durmiendo su α");
    }
}
