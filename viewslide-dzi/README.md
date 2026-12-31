# viewslide-dzi

[模块索引](../README.md) · [DziRenderer](src/main/java/io/github/strongerwe/viewslide/dzi/DziRenderer.java) · [完整示例](../example/example-consumer/README.md)

`io.github.strongerwe:viewslide-dzi` 将已打开的切片转换为 Deep Zoom 描述文件、PNG 或 JPEG 瓦片，也能渲染带展示参数的矩形区域。运行时依赖 [viewslide-core](../viewslide-core/README.md)。默认编码器使用 JDK 的 `java.desktop`。

## 从描述到瓦片

以下代码使用 `io.github.strongerwe.viewslide.api` 和 `io.github.strongerwe.viewslide.dzi`，假设 `session` 已经打开。

```java
var renderer = DziRenderer.defaults();
var layout = DziLayout.png(256, 0);
var descriptor = renderer.describe(session.metadata(), layout);
String xml = descriptor.xml();
var address = new TileAddress(descriptor.maxLevel(), 0, 0);
var tile = renderer.readTile(session, layout, address, RenderOptions.auto());
byte[] png = tile.bytes();
```

描述与取图应共用同一份 `DziLayout`。地址依次为展示层、列、行，均从 0 开始。最高展示层对应原图分辨率，原生层由核心按目标采样步长选择。例如 4096 × 4096 的图像最高展示层为 12，在第 11 层每个展示像素覆盖原图的 2 × 2 像素。边缘瓦片按实际范围裁剪，读取尺寸以 `tile.width()` 和 `tile.height()` 为准。

## 调色与缓存

- `renderer.renderRegion(session, request, options)` 用于展示区域，`session.readRegion(request)` 用于不附加展示调色的原始区域。
- 对明确支持的 sRGB 数据，可试用 `RenderOptions.auto().withGamma(1.2)`。用 `tile.summary().steps()` 确认实际处理步骤，用 `cacheHit()` 检查命中。缓存容量由引擎的 `cacheBytes` 配置。
- 厂商风格由插件声明。当前 OpenSlide 和 Sqray 试接均返回 `source-rgb`，未开放通用软件调色。无法执行的请求会报告 `UNSUPPORTED_FEATURE`。

## 验证

在仓库根目录使用 JDK 25 执行 `./mvnw -pl viewslide-dzi -am clean verify`。[合成测试](src/test/java/io/github/strongerwe/viewslide/dzi/)覆盖选层、边缘与重叠、展示参数、状态恢复及缓存隔离。
