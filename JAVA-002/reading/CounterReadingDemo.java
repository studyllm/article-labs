import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.LongSupplier;

public class CounterReadingDemo {
    enum Mode { ADDER_SPLIT, ATOMIC_SPLIT, ATOMIC_BOUND }

    // Fixed two-slot teaching model. No access to JDK internals.
    static void scan(ExecutorService pool, int da, int db, boolean unit) throws Exception {
        var a = new AtomicLong(50);
        var b = new AtomicLong(80);
        var seen = new java.util.ArrayList<Long>();
        seen.add(a.get() + b.get());
        long first = a.get();
        Future<Long> middle = pool.submit(() -> {
            if (unit) {
                for (int i = 0; i < da; i++) seen.add(a.incrementAndGet() + b.get());
            } else seen.add(a.addAndGet(da) + b.get());
            long afterA = a.get() + b.get();
            if (unit) {
                for (int i = 0; i < db; i++) seen.add(a.get() + b.incrementAndGet());
            } else seen.add(a.get() + b.addAndGet(db));
            return afterA;
        });
        long mid = middle.get(5, TimeUnit.SECONDS);
        long second = b.get();
        long mixed = first + second;
        long end = a.get() + b.get();
        if (mid != 160 || mixed != 140 || end != 170 ||
                seen.contains(mixed) != unit || seen.size() != (unit ? 41 : 3))
            throw new AssertionError("scan");
        System.out.printf("model %s read=%d+%d result=%d afterA=%d end=%d seen=%s%n",
                unit ? "40x1" : "30+10", first, second, mixed, mid, end, seen);
    }

    // Both increments complete before either separate read.
    static void issue(ExecutorService pool, Mode mode) throws Exception {
        var adder = new LongAdder();
        var atomic = new AtomicLong();
        var gate = new CyclicBarrier(2);
        LongSupplier total = mode == Mode.ADDER_SPLIT ? adder::sum : atomic::get;
        Callable<Long> task = () -> {
            long own = 0;
            if (mode == Mode.ADDER_SPLIT) adder.increment();
            else own = atomic.incrementAndGet();
            gate.await(5, TimeUnit.SECONDS);
            return mode == Mode.ATOMIC_BOUND ? own : total.getAsLong();
        };
        var x = pool.submit(task);
        var y = pool.submit(task);
        long u = x.get(10, TimeUnit.SECONDS);
        long v = y.get(10, TimeUnit.SECONDS);
        long low = Math.min(u, v), high = Math.max(u, v);
        if (total.getAsLong() != 2 || high != 2 ||
                low != (mode == Mode.ATOMIC_BOUND ? 1 : 2))
            throw new AssertionError(mode);
        System.out.printf("api %s sorted=%d,%d total=%d%n", mode, low, high, total.getAsLong());
    }

    public static void main(String[] args) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            scan(pool, 30, 10, false);
            scan(pool, 30, 10, true);
            for (Mode mode : Mode.values()) issue(pool, mode);
        } finally {
            pool.shutdownNow();
        }
    }
}
