# viewslide-testkit

[模块索引](../README.md) · [合成数据入口](src/main/java/io/github/strongerwe/viewslide/testkit/SyntheticSlides.java) · [测试用例](src/test/java/io/github/strongerwe/viewslide/testkit/)

`io.github.strongerwe:viewslide-testkit` 提供可预测的内存切片和可观察的模拟插件。它只依赖 [viewslide-core](../viewslide-core/README.md)。业务工程做集成测试时可按 `test` 作用域引入，无需厂商库和样本。

## 核对读取位置

以下片段使用 `io.github.strongerwe.viewslide.api` 和 `io.github.strongerwe.viewslide.testkit`。创建一张 4096 × 4096 的合成切片，三个原生层相对于原图的下采样倍数依次为 1、4、16。

```java
var source = SyntheticSlides.coordinateGrid(4096, 4096, 1, 4, 16);
var provider = SyntheticSlides.provider();
try (var engine = SlideEngine.builder().register(provider).build();
    var session = engine.open(source, OpenOptions.defaults())) {
  var roi = session.readRegion(RegionRequest.rgb8(512, 32, 1, 1, 1, 1));
  System.out.printf("%06x%n", roi.rgb(0, 0));
}
```

预期输出 `100100`。[CoordinateGrid](src/main/java/io/github/strongerwe/viewslide/testkit/CoordinateGrid.java) 将顶部 8 行设为白色，其余行的对角线设为红色。其他位置每隔 32 个像素改变红、绿通道的值，可以据此定位偏移、轴交换或缩放错误。

## 观察插件行为

[GridProvider](src/main/java/io/github/strongerwe/viewslide/testkit/GridProvider.java) 的 `last` 记录最后一次原生层窗口，`reads` 记录解码次数，`opens` 和 `closes` 可核对资源释放。将 `available` 设为 `false` 可检查缺库时的错误处理。并发和关闭测试可参考 [LifecycleTest](src/test/java/io/github/strongerwe/viewslide/testkit/LifecycleTest.java)。

在仓库根目录使用 JDK 25 执行 `./mvnw -pl viewslide-testkit -am clean verify`。合成验证覆盖插件选择、区域换算、异常和会话生命周期，真实文件格式与原生库仍需各插件独立验证。
