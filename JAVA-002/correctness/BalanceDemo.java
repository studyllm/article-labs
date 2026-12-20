import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;

public class BalanceDemo {
    static void run(int initial, boolean retry) throws Exception {
        if (initial <= 0) throw new IllegalArgumentException();
        AtomicInteger balance = new AtomicInteger(initial);
        CountDownLatch read = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);

        FutureTask<Boolean> t2 = new FutureTask<>(() -> {
            int old = balance.get();
            read.countDown();
            resume.await();
            while (old > 0) {
                if (balance.compareAndSet(old, old - 1)) return true;
                if (!retry) return false;
                old = balance.get();
            }
            return false;
        });
        new Thread(t2, "T2").start();

        // 主线程扮演 T1，等 T2 读完才提交
        read.await();
        boolean first = balance.compareAndSet(initial, initial - 1);
        resume.countDown();
        boolean second = t2.get();
        System.out.printf("%d %s %b %b %d%n",
                initial, retry ? "retry" : "once",
                first, second, balance.get());
    }

    public static void main(String[] args) throws Exception {
        for (int n : new int[]{1, 2}) {
            run(n, false);
            run(n, true);
        }
    }
}
