import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * JAVA-001：保持负载不变，比较不同队列容量下的扩容时机。
 * 每次运行一个独立实验，例如 java ThreadPoolQueueExperiment 20。
 */
public class ThreadPoolQueueExperiment {
    private static final int CORE_SIZE = 4;
    private static final int MAX_SIZE = 8;
    private static final int QUEUE_CAPACITY = 1000; // 不传参数时使用 B 组配置
    private static final int TASK_COST_MS = 100;
    private static final int TASKS_PER_SECOND = 60;
    private static final int DURATION_SECONDS = 60;
    private static final int TOTAL_TASKS = TASKS_PER_SECOND * DURATION_SECONDS;

    private final AtomicLong submitted = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();

    public static void main(String[] args) throws InterruptedException {
        int capacity = QUEUE_CAPACITY;
        try {
            if (args.length > 1) {
                throw new IllegalArgumentException();
            }
            if (args.length == 1) {
                capacity = Integer.parseInt(args[0]);
            }
            if (capacity < 1) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            System.err.println("Usage: java ThreadPoolQueueExperiment [positiveQueueCapacity]");
            System.exit(2);
            return;
        }
        new ThreadPoolQueueExperiment().run(capacity);
    }

    private void run(int capacity) throws InterruptedException {
        System.out.println("Queue capacity: " + capacity);
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                CORE_SIZE, MAX_SIZE, 60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(capacity),
                new ThreadPoolExecutor.AbortPolicy());
        ScheduledExecutorService monitor = Executors.newSingleThreadScheduledExecutor();
        try {
            // 单独采样，避免监控任务也在被测队列中等待。
            monitor.scheduleAtFixedRate(new Sampler(pool), 1, 1, TimeUnit.SECONDS);
            submitTasks(pool);
            pool.shutdown();
            if (!pool.awaitTermination(60, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for accepted tasks");
            }
        } finally {
            monitor.shutdownNow();
            if (!pool.isTerminated()) {
                pool.shutdownNow();
                if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                    System.err.println("Worker pool did not terminate");
                }
            }
            monitor.awaitTermination(5, TimeUnit.SECONDS);
        }

        long completed = pool.getCompletedTaskCount();
        System.out.println("Submitted tasks: " + submitted.get());
        System.out.println("Rejected tasks: " + rejected.get());
        System.out.println("Completed tasks: " + completed);
        System.out.println("Largest pool size: " + pool.getLargestPoolSize());
        if (submitted.get() != TOTAL_TASKS || completed + rejected.get() != TOTAL_TASKS) {
            throw new IllegalStateException("Incomplete run: check task counts");
        }
    }

    private void submitTasks(ThreadPoolExecutor pool) throws InterruptedException {
        long intervalNanos = TimeUnit.SECONDS.toNanos(1) / TASKS_PER_SECOND;
        long start = System.nanoTime();
        for (int i = 0; i < TOTAL_TASKS; i++) {
            // 相对同一个起点调度，避免每轮提交的耗时累积到下一轮。
            long remaining = start + i * intervalNanos - System.nanoTime();
            if (remaining > 0) {
                TimeUnit.NANOSECONDS.sleep(remaining);
            }
            submitted.incrementAndGet();
            try {
                pool.execute(ThreadPoolQueueExperiment::executeTask);
            } catch (RejectedExecutionException e) {
                rejected.incrementAndGet();
            }
        }
    }

    private static void executeTask() {
        try {
            Thread.sleep(TASK_COST_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // 只有监控线程访问上次采样值。业务计数器由提交线程写入、监控线程读取。
    private final class Sampler implements Runnable {
        private final ThreadPoolExecutor pool;
        private final long start = System.nanoTime();
        private long lastTime = start;
        private long lastCompleted;

        Sampler(ThreadPoolExecutor pool) {
            this.pool = pool;
        }

        @Override
        public void run() {
            long now = System.nanoTime();
            long completed = pool.getCompletedTaskCount();
            double intervalSeconds = (now - lastTime) / 1_000_000_000.0;
            double throughput = (completed - lastCompleted) / intervalSeconds;
            lastTime = now;
            lastCompleted = completed;

            System.out.println("elapsedExperimentSeconds:" + (now - start) / 1_000_000_000.0);
            System.out.println("Pool size: " + pool.getPoolSize()
                    + " Active threads: " + pool.getActiveCount()
                    + " Largest pool size: " + pool.getLargestPoolSize()
                    + " Queue size: " + pool.getQueue().size()
                    + " Completed tasks: " + completed
                    + " Submitted tasks: " + submitted.get()
                    + " Rejected tasks: " + rejected.get()
                    + " Actual throughput: " + throughput);
        }
    }
}
