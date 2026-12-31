# viewslide-openslide

[插件父模块](../README.md) · [OpenSlideProvider](src/main/java/io/github/strongerwe/viewslide/openslide/OpenSlideProvider.java) · [支持矩阵](../../docs/SDK验证与接入.md)

`io.github.strongerwe:viewslide-openslide` 使用 OpenSlide 读取本地文件，向 [viewslide-core](../../viewslide-core/README.md) 提供图像尺寸、金字塔层表、可用的 X 轴像素间距和物镜倍率、RGB8 区域及关联图。提供者 ID 为 `openslide`。当前只接受底层识别为 `aperio` 或 `generic-tiff` 的输入。已用合成分块 TIFF 验证绑定，真实 SVS 仍待正式验收。

## 准备绑定并验证

从仓库根目录使用 JDK 25 执行以下命令。`BINDING_JAR` 指向 Java 绑定，`LIBRARY` 指向与当前操作系统和 CPU 匹配的 OpenSlide 动态库。

默认 Maven 聚合不包含此模块。试接使用 [OpenSlide Java 0.13.0 官方发行 JAR](https://github.com/openslide/openslide-java/releases/download/v0.13.0/openslide-java-0.13.0.jar)，此次从 Maven Central 请求该坐标返回 404。校验发行文件 SHA-256 后安装到专用 Maven 本地仓库。以下变量均由验证环境提供，文件路径应为绝对路径。

```sh
echo "f6e955054bbdf8ad884a0905321da20e2392c3598c235034dbefff967e3579e0  $BINDING_JAR" | shasum -a 256 -c -
./mvnw -N org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file -Dfile="$BINDING_JAR"
./mvnw -Ptest-openslide -Dopenslide.library="$LIBRARY" clean verify
```

最后一步由 JDK 生成小端分块 TIFF，调用实际 OpenSlide 库。验证进程单独启用 FFM 原生访问。应用需在自己的受控环境加载可信库，使用服务发现注册提供者。测试库为 macOS arm64 的 OpenSlide 4.0.0。保留未知源色彩语义，不声明原生调色支持。

## 读取元数据与缩略图

应用启动时配置 `-Dopenslide.library` 指向动态库绝对路径。使用受信任的类路径时可通过 `--enable-native-access=ALL-UNNAMED` 授予原生访问权限。以下示例使用 `io.github.strongerwe.viewslide.api` 和 `io.github.strongerwe.viewslide.openslide`，假设 `path` 为调用方提供的本地 `Path`。

```java
try (var engine = SlideEngine.builder().build();
    var session = engine.open(SlideSource.file(path), OpenOptions.provider("openslide"))) {
  var metadata = session.metadata();
  var vendor = session.metadataExtension(OpenSlideProvider.VENDOR);
  var thumbnail = session.readAssociated(AssociatedImageId.THUMBNAIL);
}
```

切片缺少缩略图时返回空的 `Optional`。读取 ROI 时由核心选层，插件将本层像素起点换算回原图坐标，保留本层窗口宽高，并将透明部分合成到白色背景。生成展示瓦片需另加 [viewslide-dzi](../../viewslide-dzi/README.md)。

## 授权实片

先审核授权、脱敏及参考来源。预先登记每通道绝对差上限，首轮上限 4。参考值来自独立标定，不能由本插件被测结果回填。不要把原片、标签、私有路径或含身份信息的报告提交到仓库。

```sh
./mvnw -Pverify-openslide clean verify \
  -Dopenslide.library="$LIBRARY" -Dopenslide.sample="$SVS" \
  -Dopenslide.reference="$REFERENCE"
```

参考文件为 Java Properties，需填写 `authorized=true`、`tolerance`、`width`、`height`、`thumbnail` 及右下角像素 `edge.rgb`。另外分别用 `level0.` 和 `level1.` 前缀填写 `width`、`height`、`x`、`y`、`span`、`rgb`。坐标和正方形边长为原图像素，span 需选中对应层。颜色使用 6 位十六进制 RGB，表示按该窗口面积采样到一个像素的独立参考。实片入口需要 ReferenceTest 的实际报告，不能用合成冒烟替代。
