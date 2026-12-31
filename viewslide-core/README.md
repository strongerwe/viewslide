# viewslide-core

[模块索引](../README.md) · [API 源码](src/main/java/io/github/strongerwe/viewslide/api/) · [SPI 源码](src/main/java/io/github/strongerwe/viewslide/spi/)

核心模块管理切片的打开、区域读取和关闭。构件为 `io.github.strongerwe:viewslide-core`，无第三方运行时依赖。读取具体文件需要相应的[格式插件](../viewslide-provider/README.md)。只想试用接口时可用 [viewslide-testkit](../viewslide-testkit/README.md) 在内存中创建合成切片。

## 读取一个区域

以下代码使用 `io.github.strongerwe.viewslide.api`，假设已有一个与插件匹配的本地 `Path path`，原图至少为 1024 × 512。

```java
var source = SlideSource.file(path);
try (var engine = SlideEngine.builder().build();
    var session = engine.open(source, OpenOptions.defaults())) {
  var metadata = session.metadata();
  var request = RegionRequest.rgb8(512, 0, 512, 512, 256, 256);
  var pixels = session.readRegion(request);
  System.out.println(metadata.providerId() + " " + pixels.width() + "x" + pixels.height());
}
```

前四个参数是原图上的左上角坐标和覆盖宽高，最后两个是输出宽高。上例覆盖 `[512, 1024) × [0, 512)`，返回紧密排列的 256 × 256 RGB8 像素。默认拒绝越界和放大，确有需要时分别使用 `pad(0xffffff)` 和 `upscale()`。

## 选择入口

- 只查元数据时使用 `engine.inspect(source, options)`，调用结束时自动释放本次打开的资源。重复读区域时复用 `SlideSession`。
- 默认按输入结构和可用性选择插件。出现歧义时可用 `OpenOptions.provider("openslide")` 指定提供者。指定后仍会检查文件和运行环境。
- 原始区域用 `readRegion`。要生成瓦片或对展示图调色，请使用 [viewslide-dzi](../viewslide-dzi/README.md)。插件通过 SPI 声明可选能力。
- 使用 try-with-resources 关闭会话和引擎。引擎可通过 `maxInFlightBytes` 控制在途缓冲预算，`readTimeout` 限制调用方等待时间，已经进入原生库的读取可能继续占用资源直至返回。

## 验证

在仓库根目录使用 JDK 25 执行 `./mvnw -pl viewslide-core -am clean verify`。核心测试检查像素缓冲的行步幅和数据所有权。会话、选层、插件及异常路径的合成测试见 [viewslide-testkit](../viewslide-testkit/README.md)。
