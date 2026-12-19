import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

public class CounterCorrectnessExperiment {
    private static final int ROUNDS = 5;
    private static final int INCREMENTS = 100_000;
    private static final int EXPECTED = 2 * INCREMENTS;

    interface Counter {
        void increment();
        long value();
    }

    // 每轮创建新对象，初始值为 0。两个线程共享该对象。
    static final class PlainCounter implements Counter {
        private int count;

        public void increment() {
            // A：普通 int 自增
            count ++;
        }

        public long value() { return count; }
    }

    static final class VolatileCounter implements Counter {
        private volatile int count;

        public void increment() {
            // B：与 A 组保持相同的自增表达式
            count ++;
        }

        public long value() { return count; }
    }

    static final class SynchronizedCounter implements Counter {
        private int count;

        public synchronized void increment() {
            count ++;
            // C：选择锁对象和同步范围，保护整个自增操作
        }

        public long value() { return count; }
    }

    static final class AtomicCounter implements Counter {
        private final AtomicInteger count = new AtomicInteger();

        public void increment() {
            // D：调用原子递增方法
            count.incrementAndGet();
        }

        public long value() { return count.get(); }
    }

    static final class AdderCounter implements Counter {
        private final LongAdder count = new LongAdder();

        public void increment() {
            // E：调用 LongAdder 的递增方法
            count.increment();
        }

        public long value() { return count.sum(); }
    }

    public static void main(String[] args) throws InterruptedException, ExecutionException {
        System.out.println("轮次\t组别\t实现\t期望值\t实际值\t差值");
        runGroup("A", "int", PlainCounter::new);
        runGroup("B", "volatile int", VolatileCounter::new);
        runGroup("C", "synchronized", SynchronizedCounter::new);
        runGroup("D", "AtomicInteger", AtomicCounter::new);
        runGroup("E", "LongAdder", AdderCounter::new);
    }

    private static void runGroup(String group, String name, Supplier<Counter> factory)
            throws InterruptedException, ExecutionException {
        for (int round = 1; round <= ROUNDS; round++) {
            try {
                long actual = runRound(factory.get());
                System.out.printf("%d\t%s\t%s\t%d\t%d\t%d%n",
                        round, group, name, EXPECTED, actual, EXPECTED - actual);
            } catch (ExecutionException e) {
                if (!(e.getCause() instanceof UnsupportedOperationException)) {
                    throw e;
                }
                System.err.printf("%s 组 %s 待实现，跳过本组。%n", group, name);
                return;
            }
        }
    }

    private static long runRound(Counter counter) throws InterruptedException, ExecutionException {
        Runnable work = () -> {
            for (int i = 0; i < INCREMENTS; i++) {
                counter.increment();
            }
        };

        // 两个独立任务共用计数器。FutureTask 只用于把工作线程的异常传回主线程。
        FutureTask<Void> first = new FutureTask<>(work, null);
        FutureTask<Void> second = new FutureTask<>(work, null);
        Thread t1 = new Thread(first, "counter-1");
        Thread t2 = new Thread(second, "counter-2");
        t1.start();
        t2.start();
        t1.join();
        t2.join();
        first.get();
        second.get();
        return counter.value();
    }
}
