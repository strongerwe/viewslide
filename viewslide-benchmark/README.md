# viewslide-benchmark

[模块索引](../README.md) · [CacheBenchmarkTest](src/test/java/io/github/strongerwe/viewslide/bench/CacheBenchmarkTest.java)

本模块比较同一组 DZI 瓦片在三种缓存状态下的耗时，并核对图像内容和关闭后的资源。它通过测试依赖使用 [viewslide-testkit](../viewslide-testkit/README.md) 和 [viewslide-dzi](../viewslide-dzi/README.md)，应用无需依赖此模块。

## 运行

在仓库根目录使用 JDK 25 执行下列命令。测试无需厂商库或实片。

```sh
./mvnw -Pbenchmark clean verify
cat viewslide-benchmark/target/benchmark.csv
```

每次使用 4096 × 4096 的合成坐标图，单线程按行读取第 11 层的 8 × 8 个地址。瓦片为 PNG，边长 256，重叠为 0，gamma 为 1.2。

| CSV 中的 mode | 缓存条件 | 检查内容 |
| --- | --- | --- |
| `off` | 禁用缓存 | 记录 64 张瓦片的对照字节 |
| `cold` | 新建 32 MiB 空缓存 | 首次请求均未命中，结果与对照逐字节一致 |
| `hit` | 先将同样的 64 个地址读入 32 MiB 缓存 | 计时阶段全部命中，结果与对照逐字节一致 |

## 解释结果

`count` 为每组的计时请求数，`p50_us` 和 `p95_us` 为微秒。先检查 `errors`、`handles`、`inflight_bytes` 是否为 0，再比较耗时。`peak_heap_pool_bytes` 是 JVM 各堆内存池峰值之和，各峰值可能来自不同时刻。

比较两版实现时保持 JDK、工作负载及机器条件一致。该测试没有固定性能门槛，结果仅描述合成数据及这组地址的行为。
