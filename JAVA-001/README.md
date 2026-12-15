# JAVA-001｜线程池队列越大，前 60 秒能完成的任务就越多吗？

同样每秒提交约 60 个任务，为什么把队列容量从 20 调到 1000 后，线程池反而更晚扩容？这个实验用一个 Java 文件复现两组负载，观察工作线程数、排队数量和累计完成量的变化。

[查看实验源码](./ThreadPoolQueueExperiment.java) · JDK 17 · 仅使用标准库，无需 Maven、Gradle 或外部服务。

## 快速运行

在仓库根目录打开终端。先确认 `java -version` 和 `javac -version` 对应 JDK 17，然后依次运行下面的命令。

```sh
cd JAVA-001
javac -encoding UTF-8 -d build ThreadPoolQueueExperiment.java
java -cp build ThreadPoolQueueExperiment 20
java -cp build ThreadPoolQueueExperiment 1000
```

每次启动一个独立 JVM。等第一组自然退出再跑第二组。**每组提交任务约 60 秒，处理完已接收的任务可能还需要十几秒。** 看到最后四行汇总后再结束记录。

命令行唯一可选参数是队列容量，接受正整数。省略时使用源码中的 `QUEUE_CAPACITY`，默认值为 1000。队列会按容量分配数组，请使用合理的测试值。改变命令行参数无需重新编译。

如需保留日志，在完成编译后，可用下面的 PowerShell 命令代替上面的两条运行命令。每次使用新的文件名，以免覆盖之前的结果。

```powershell
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
java -cp build ThreadPoolQueueExperiment 20   | Tee-Object -FilePath "A-20-$stamp.log"
java -cp build ThreadPoolQueueExperiment 1000 | Tee-Object -FilePath "B-1000-$stamp.log"
```

## 两组只改变队列容量

| 配置 | A 组 | B 组 |
| --- | ---: | ---: |
| 核心线程数 / 最大线程数 | 4 / 8 | 4 / 8 |
| ArrayBlockingQueue 容量 | 20 | 1000 |
| 额外工作线程空闲存活时间 | 60 秒 | 60 秒 |
| 模拟阻塞等待 | 100 ms | 100 ms |
| 目标提交速率 | 60 个/秒 | 60 个/秒 |
| 计划提交时间 | 60 秒 | 60 秒 |
| 提交尝试总数 | 3600 | 3600 |

两组使用 `AbortPolicy`。提交方捕获拒绝异常、计数后继续，未实现业务重试。任务用 `Thread.sleep(100)` 模拟占用线程等待下游响应，没有发送网络请求。

程序按同一起点计算每次提交的计划时刻，目标间隔约 16.67 ms。调度晚点时可能连续提交。监控由独立线程每秒采样一次，避免监控任务在被测队列中排队。

## 读日志时先看三个问题

### 1. 什么时候开始扩容？

找到 `Pool size` 首次大于 4 的记录，读上一行的 `elapsedExperimentSeconds`。同时观察 `Queue size`。在这个有界队列实验中，工作线程数达到核心数后，新任务优先尝试入队。入队失败且未达到线程上限时，线程池才尝试新增工作线程。

理想情况下，4 个线程每秒完成约 40 个任务，队列每秒净增约 20 个。队列容量 20 和 1000 对应的估算填满时间分别约为 1 秒和 50 秒。每秒采样只能给出首次**观察到**扩容的时刻，也可能看不到队列恰好满载的瞬间。

### 2. 为什么某一秒更快，累计完成量却更少？

| 字段 | 如何解读 |
| --- | --- |
| `Pool size` / `Active threads` | 当前工作线程数 / 活跃线程数估计值 |
| `Largest pool size` | 同时存在过的最大工作线程数 |
| `Queue size` | 采样时仍在排队的任务数 |
| `Submitted tasks` / `Rejected tasks` | 累计尝试提交数 / 累计拒绝数 |
| `Completed tasks` | 线程池累计完成数，运行中为近似值 |
| `Actual throughput` | 相邻采样间新增完成量 ÷ 实际间隔秒数，单位为个/秒 |

选两组各自最接近第 60 秒的采样点，用累计完成量除以该点实际经过的秒数。不要用最后一行区间吞吐量代替窗口平均值。

### 3. 提交结束后，还有多少任务没做完？

第 60 秒附近查看队列长度、活跃线程数和未完成量。各字段分时读取，可能短暂对不上。之后程序等待业务线程池终止，正常结束时核对：

```text
Submitted tasks = 3600
Completed tasks + Rejected tasks = Submitted tasks
```

如果等待超时、手动中断或程序以非零状态退出，请单独保留该次记录，不把它计作完整运行。排队数降为 0 时，仍可能有任务正在执行。

## 文章中的一次本地实测

下表来自文章原版实验程序在 JDK 17 下的两份完整日志，每组各一次。当前源码增加了容量参数和结束校验，保留了实验的负载与线程池配置。复跑以你自己机器上的输出为准。

| 观测指标 | A 组 · 20 | B 组 · 1000 |
| --- | ---: | ---: |
| 首次观察到超过 4 个工作线程 | 第 1 秒 | 第 50 秒 |
| 历史最大工作线程数 | 7 | 7 |
| 第 60 次采样时刻（秒） | 60.0042 | 60.0126 |
| 此时累计完成（个） | 3595 | 2695 |
| 此时仍在排队（个） | 0 | 898 |
| 截至此时平均吞吐量（个/秒） | 59.91 | 44.91 |
| 最高采样区间吞吐量（个/秒） | 69.89 | 70.07 |
| 最终完成 / 拒绝（个） | 3600 / 0 | 3600 / 0 |

以 A 组为基准，前 60 秒平均吞吐量的相对降幅约为 `(59.91 - 44.91) / 59.91 ≈ 25%`。两组峰值接近，B 组在较长时间内只有 4 个工作线程，后期提速未能在提交结束前追回先前的差距。

**复现时要比较扩容与积压的趋势。** 线程调度、休眠精度和本机负载都会影响采样数据。25% 只描述这两次运行，无法推断其他系统的最优容量。这个实验没有直接测量单任务延迟、P99、堆内存或 GC，也没有验证真实下游的承载能力。

## 参考资料

- [JDK 17 ThreadPoolExecutor](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/ThreadPoolExecutor.html)
- [JDK 17 ArrayBlockingQueue](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/ArrayBlockingQueue.html)

