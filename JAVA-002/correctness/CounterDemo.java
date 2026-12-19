import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntSupplier;

public class CounterDemo {
    private int plain;
    private volatile int visible;
    private int locked;
    private final AtomicInteger atomic = new AtomicInteger();
    private final LongAdder adder = new LongAdder();

    void incA() { plain++; }
    void incB() { visible++; }
    synchronized void incC() { locked++; }

    static int run(Runnable increment, IntSupplier value) throws Exception {
        Runnable work = () -> {
            for (int i = 0; i < 100_000; i++) {
                increment.run();
            }
        };
        FutureTask<Void> first = new FutureTask<>(work, null);
        FutureTask<Void> second = new FutureTask<>(work, null);
        Thread t1 = new Thread(first);
        Thread t2 = new Thread(second);
        t1.start();
        t2.start();
        t1.join();
        t2.join();
        first.get();
        second.get();
        return value.getAsInt();
    }

    public static void main(String[] args) throws Exception {
        for (char group : "ABCDE".toCharArray()) {
            for (int round = 1; round <= 5; round++) {
                CounterDemo c = new CounterDemo();
                int actual = switch (group) {
                    case 'A' -> run(c::incA, () -> c.plain);
                    case 'B' -> run(c::incB, () -> c.visible);
                    case 'C' -> run(c::incC, () -> c.locked);
                    case 'D' -> run(c.atomic::incrementAndGet, c.atomic::get);
                    case 'E' -> run(c.adder::increment, () -> (int) c.adder.sum());
                    default -> throw new AssertionError();
                };
                System.out.printf("%c  round=%d  count=%d  gap=%d%n",
                        group, round, actual, 200_000 - actual);
            }
        }
    }
}
