# StudyLLM Article Labs

配套 [StudyLLM](https://github.com/studyllm) 技术文章的**公开实验说明**：任务设计、对照结果、可公开提示词与复现要点。

私有写作仓库里的完整笔记不会全部公开；本仓只保留脱敏后、读者可核对的最小材料。

## 怎么用

1. 读文章 → 打开下表对应 lab 目录
2. 按该目录 `README.md` 复现或对照数据
3. 产品代码仍在各自开源仓（如 `resume-preview`），本仓不替代产品仓库

## 实验索引

| ID     | 主题                                     | 文章                                                                                                              | Lab                 | 状态  |
| ------ | -------------------------------------- | --------------------------------------------------------------------------------------------------------------- | ------------------- | --- |
| AI-001 | 一次 README 优化对照（控上下文 vs 大上下文的 Token 差异） | [同样改一份 README，为什么 Token 差了 7 倍？](https://juejin.cn/post/7717510104395972642) | [AI-001](./AI-001/) | 已执行 |
| JAVA-001 | Java 线程池队列容量与扩容时机 | 前 60 秒平均吞吐量对照（文章待发布） | [JAVA-001](./JAVA-001/) | 已执行 |
| JAVA-002 | Java 并发计数 | volatile、同步方法、原子更新与 JMH 吞吐量 | [JAVA-002](./JAVA-002/) | 已执行 |
| JAVA-002-a02 | Java 并发条件扣减 | CAS 失败就能返回余额不足吗？用两个线程验证 | [复现说明](./JAVA-002/README.md#balance-demo) · [BalanceDemo.java](./JAVA-002/correctness/BalanceDemo.java) | 已执行 |
| JAVA-002-a03 | Java 并发计数与发号 | LongAdder.sum() 为什么不保证原子快照？从两槽模型里的 140 说起（文章待发布） | [复现说明](./JAVA-002/README.md#reading-demo) · [CounterReadingDemo.java](./JAVA-002/reading/CounterReadingDemo.java) | 已执行 |

## 目录约定

```text
article-labs/
├── README.md           # 本索引
├── LICENSE
├── AI-001/
│   └── README.md
├── JAVA-001/
│   ├── README.md
│   └── ThreadPoolQueueExperiment.java
└── JAVA-002/
    ├── README.md
    ├── correctness/
    │   ├── CounterCorrectnessExperiment.java
    │   ├── CounterDemo.java
    │   └── BalanceDemo.java
    ├── reading/
    │   └── CounterReadingDemo.java
    └── benchmark/counter-smoke/
```