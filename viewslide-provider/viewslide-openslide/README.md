# viewslide-openslide

[插件父模块](../README.md) · [OpenSlideProvider](src/main/java/io/github/strongerwe/viewslide/openslide/OpenSlideProvider.java) · [支持矩阵](../../docs/SDK验证与接入.md)

`io.github.strongerwe:viewslide-openslide` 使用 OpenSlide 读取本地文件，向 [viewslide-core](../../viewslide-core/README.md) 提供图像尺寸、金字塔层表、可用的 X 轴像素间距和物镜倍率、RGB8 区域及关联图。提供者 ID 为 `openslide`。默认只接受底层识别为 `aperio` 或 `generic-tiff` 的输入。另有显式启用的 Hamamatsu NDPI 本地试读入口。真实 SVS 仍待正式验收。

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

## NDPI 本地试读

默认实例继续接受 `aperio` 和 `generic-tiff`。试读 NDPI 时显式注册实验实例。该配置额外接受通过 TIFF / BigTIFF 文件头探测且 `OpenSlide.detectVendor` 返回 `hamamatsu` 的文件。厂商标识不保证具体格式、通道、焦平面或所有文件变体可用。扩展名不参与判定。仅打开来自可信来源、允许本地读取且在会话期间保持稳定的输入。

```java
try (var engine = SlideEngine.builder()
        .services(null)
        .register(OpenSlideProvider.withExperimentalNdpi())
        .build();
    var session = engine.open(SlideSource.file(path), OpenOptions.provider("openslide"))) {
  var renderer = DziRenderer.defaults();
  var layout = DziLayout.png(256, 0);
  var desc = renderer.describe(session.metadata(), layout);
  var address = new TileAddress(desc.maxLevel(), 0, 0);
  var roi = session.readRegion(RegionRequest.rgb8(desc.grid(address)));
  var tile = renderer.readTile(session, layout, address, RenderOptions.auto());
}
```

`services(null)` 可避免显式实例和默认服务发现注册相同 ID。其他所需插件可一并显式注册。回退时关闭实验引擎并恢复默认服务发现。完整命令行示例见 [example-openslide](../../example/example-openslide/README.md)。

## 试读与验收

先按上方说明安装绑定，再在根目录执行 `./mvnw clean install`，确保核心与 DZI 已安装。以下命令从插件父 POM 启动，仅选一项执行。将输入与参考文件保存在受控环境，路径使用绝对路径。试读和验收使用不同的样本、参考和测试类，不将原片、标识、标签、参考值或原始报告提交到仓库。

```sh
# 本地试读，只生成 OpenSlideTrialIT 对照结果
./mvnw -f viewslide-provider/pom.xml -Ptrial-openslide clean verify \
  -Dopenslide.library="$LIBRARY" -Dopenslide.sample="$TRIAL_SLIDE" \
  -Dopenslide.reference="$TRIAL_REFERENCE"

# 仅对已授权脱敏且独立标定的 Aperio SVS 运行
./mvnw -f viewslide-provider/pom.xml -Pverify-openslide clean verify \
  -Dopenslide.library="$LIBRARY" -Dopenslide.sample="$SVS" \
  -Dopenslide.reference="$ACCEPTANCE_REFERENCE"
```

参考文件采用 Java Properties。提供者须先核实样本用途、授权、脱敏和参考来源，程序只检查声明及实测结果。

| 字段 | 要求 |
| --- | --- |
| 试读用途 | `purpose=trial`，`vendor=hamamatsu` 或 `vendor=aperio`。试读不会成为正式验收证据 |
| 验收用途 | `purpose=acceptance`、`authorized=true`、`deidentified=true`。仅接受 Aperio，`vendor` 省略时为 `aperio`。旧清单使用前须重新核实用途和脱敏声明 |
| `width`、`height` | 原图正整数尺寸，与第 0 层一致 |
| `level0.` 和 `level1.` 两组 | 均需 `width`、`height`、`x`、`y`、`span`、`rgb`。尺寸使用本层像素。起点和正方形边长使用原图像素，窗口须在图内。缩至 1 × 1 时 `span` 应使 SDK 选到对应层。RGB 为独立参考的面积采样结果 |
| `edge.rgb`、`thumbnail` | 最高 DZI 层右下角像素，以及是否有缩略图。后者只能为 `true` 或 `false` |
| `tolerance` | 预先登记每通道绝对差上限，取 0 至 4 的整数。所有 RGB 值为六位十六进制，不带前缀。禁止从被测插件回填 |

[共享检查](src/test/java/io/github/strongerwe/viewslide/openslide/OpenSlideReference.java) 在读取前检验参考字段，随后核对实际厂商、两层尺寸与位置、边缘 PNG、缩略图是否存在以及关闭计数。两种入口都要求指定集成类的测试真实执行，普通单测或旧报告不能替代。

[试读检查](src/test/java/io/github/strongerwe/viewslide/openslide/OpenSlideTrialIT.java) 还会逐层核对原生尺寸和倍率。仅对倍率为 2 的整数次幂且尺寸与 DZI 精确对齐的层，选取中心所在瓦片与右下角瓦片，同一地址只计一次。把原图 ROI、PNG 解码结果分别与直接调用 OpenSlide Java 的结果逐像素对照，固定容差为 0，并报告实际覆盖层数。该项验证同库一致性。未对齐层不计入逐像素结论，SVS 验收仍需独立标定。

工程拒绝路径可用 `python3 scripts/check-openslide.py` 复测。脚本在临时工程中使用占位文件，不需要实片。仍需已安装的 Java 绑定及前述 SDK 依赖。实测记录和限制见[OpenSlide 复审](../../openspec/changes/build-viewslide-sdk/review-v4.md)。
