# JAVA-002 · Java 并发编程实验室

两个线程各自增 10 万次，为什么最后连 10 万都不到？从正确性实验开始，再用 JMH 比较三种计数器在不同竞争程度下的吞吐量。

| 文章 | 读者入口 |
|---|---|
| a01 · volatile 与丢失更新 | [原实验](correctness/CounterCorrectnessExperiment.java) · [掘金附录独立示例](correctness/CounterDemo.java) |
| a02 · CAS 失败就能返回余额不足吗？ | [扣减示例](correctness/BalanceDemo.java) · [复现步骤](#balance-demo) · [原计数实验 C、D 组](correctness/CounterCorrectnessExperiment.java) |
| a03 · LongAdder 写入与汇总 | [原实验 E 组](correctness/CounterCorrectnessExperiment.java) |
| a04 · 1 到 64 线程的吞吐量 | [基准源码](benchmark/counter-smoke/src/main/java/study/java002/CounterSmokeBench.java) · [Maven 配置](benchmark/counter-smoke/pom.xml) |

## 先复现自增实验

使用 JDK 17，从仓库根目录运行。正确性实验只需要标准库。

```sh
cd JAVA-002/correctness
javac -encoding UTF-8 -d build CounterCorrectnessExperiment.java CounterDemo.java
java -cp build CounterCorrectnessExperiment
```

每轮共享一个从 0 开始的计数器，两个线程各更新 100000 次，等两者结束后读取。五组各五轮。A 普通 int、B volatile int 都可能丢失更新，某轮恰好得到 200000 也不能证明自增原子性。C 同一实例的同步方法、D AtomicInteger 和 E LongAdder 在本实验结束后应得到 200000。并发写入时 sum() 不保证原子快照。

文章中的 89801 来自原实验 B 组第四轮的本地观察。重跑无需得到相同数字。教学推演只说明可能性，没有还原当时的调度。

在同一目录下，用单引号保留内部类名中的美元符号（PowerShell 或 Bash）。

```sh
javap -classpath build -p -c -v 'CounterCorrectnessExperiment$PlainCounter' 'CounterCorrectnessExperiment$VolatileCounter'
java -cp build CounterDemo
javap -classpath build -p -c -v CounterDemo
```

原实验对照 count 字段的 ACC_VOLATILE 标志与 increment 方法。附录示例把字段改为 plain 和 visible，对应 incA 和 incB，仅用于复现现象。

<a id="balance-demo"></a>
## a02 · 两个线程各扣 1，为什么还剩 1？

使用 JDK 17，在仓库根目录运行以下命令。只需标准库，无需 Maven。

```sh
cd JAVA-002/correctness
javac -encoding UTF-8 -d build BalanceDemo.java
java -cp build BalanceDemo
```

[BalanceDemo.java](correctness/BalanceDemo.java) 比较单次 CAS 和失败后重读两种做法。每轮新建一个共享的 AtomicInteger。主线程充当 T1，工作线程 T2 先读完正余额并暂停，T1 扣掉 1 后才放行 T2。两个 CountDownLatch 固定顺序，两人各申请扣 1，没有其他写者。

输出五列依次为初始余额、T2 策略、T1 是否成功、T2 是否成功和最终余额。

```text
1 once true false 0
1 retry true false 0
2 once true false 1
2 retry true true 0
```

初值为 1 时，两种策略都只允许一人成功。初值为 2 时，T2 首次比较失败仅说明余额不再等于 2。once 直接退出，剩余 1。retry 重读到 1 后将它改为 0，两个请求都成功。若接口约定只有余额不足才返回 false，第三行就暴露了误拒绝。

这是固定交错的教学示例，不用于测量冲突概率或吞吐量。同步方法和原子自增的计数结果见上面的 C、D 组，扣减示例不运行这两组。

## 再测纯写吞吐量

回到仓库根目录。使用 JDK 17、Maven 和 JMH 1.37，首次构建需要下载依赖。先列出三个基准，再以 2 个线程为例运行。

```sh
cd JAVA-002/benchmark/counter-smoke
mvn package
java -jar target/benchmarks.jar -l
java -jar target/benchmarks.jar CounterSmokeBench -t 2 -wi 2 -w 1s -i 5 -r 1s -f 1 -bm thrpt -tu s
```

逐次将 -t 改为 1、2、4、8、16、32、64。命令行覆盖注解默认值，每档预热 2 轮、测量 5 轮，每轮 1 秒，独立 JVM 1 个。只比较同机、相同参数下的 ops/s 与误差区间。基准只测共享计数器更新，不读取终值，不验证正确性，也不代表业务读写混合负载。JMH 的构建模板保留原许可声明。
