# viewslide-sqray

[插件父模块](../README.md) · [SqraySlideProvider](src/main/java/io/github/strongerwe/viewslide/sqray/SqraySlideProvider.java) · [支持矩阵](../../docs/SDK验证与接入.md)

`io.github.strongerwe:viewslide-sqray` 通过 Sqray 读取本地明场 SDPC。模块负责探测文件头、检查原生依赖、提取有效层尺寸和像素间距，并按窗口选择原生整块或区域读取。输出的 RGB8 像素由 [viewslide-core](../../viewslide-core/README.md) 采样，可交给 [viewslide-dzi](../../viewslide-dzi/README.md) 生成展示瓦片。

**只读试接，尚未正式验收。** 提供者 ID 为 `sqray`，通过 ServiceLoader 注册。已在 Ubuntu 20.04 ARM64 隔离容器用 JDK 25.0.2 做过单份样本的本地试读。该样本不用于验收。平台、对照方法及缺口见[复审记录](../../openspec/changes/build-viewslide-sdk/review-v2.md)。

## 选择构建入口

在仓库根目录运行下列命令。默认聚合不包含此插件，以下步骤不需要原生库或切片。拒绝脚本含单模块构建，需先在同一个 Maven 本地仓库安装核心、DZI 和测试工具。

```sh
./mvnw -Ptest-sqray clean verify
./mvnw clean install
python3 scripts/check-sqray.py
```

首项生成 `viewslide-provider/viewslide-sqray/target/viewslide-sqray-0.0.1-SNAPSHOT.jar` 并跑合成测试。最后的脚本在临时工程副本中用占位文件检查试读和验收的拒绝路径，覆盖单模块构建、混用入口、跳过集成测试、缺少输入及错误参考，并扫描各模块的 Surefire 报告。插件运行时只依赖同版 `viewslide-core`。要生成 DZI，请加同版 `viewslide-dzi` 和 JDK 的 `java.desktop`。测试工具不进入运行依赖。

## 运行条件

- 原生调用使用 JDK 25 FFM。已核对的目标为历史 parsingslice 快照 `d6e6d1e` 中的 `sqrayslide/linux_arm`，服务头文件 `sqrayslideservice.h` 的 SHA-256 为 `842da43b11d35f17c4f47d9b7903d3cb1817832446015098ce29606677ea0ec8`。没有可确认的发行版本号，按服务库摘要标识为 `linux-aarch64-f70e14136ed873ce`。
- 核对[库文件清单](src/main/resources/io/github/strongerwe/viewslide/sqray/linux-aarch64.sha256)中的 14 个文件。外部提供完整、可信、只读的库目录和操作系统依赖。实测环境包含 libicu66、libxml2、libnuma1、libstdc++6、libgomp1、字体及 FreeType 运行库。应在隔离环境复核动态链接实际解析位置，避免同名库已被其他模块加载。插件不随包分发厂商文件。
- 只接受 Linux `aarch64`。将 `LD_LIBRARY_PATH` 单独设为库目录绝对路径，不设置 `LD_PRELOAD`。应用启动时指定 `--enable-native-access=ALL-UNNAMED` 和 `-Dsqray.library=/absolute/path/libsqrayslideservice.so`。仅在信任该进程类路径中所有代码时启用原生访问。Maven 测试进程已单独配置此参数。
- 结构探测最多读文件头 58 字节，检查当前变体的 `SQ 00 00` 前缀及偏移 42 起的四个小端正整数。扩展名和该探针都无法证明文件安全或可读。只打开来源可信、经授权且在会话内保持稳定的输入。
- 在加载前校验平台、库摘要和搜索路径，解析全部只读符号后才调用 ABI 探针。错误平台、缺件或摘要不符返回 `PROVIDER_UNAVAILABLE`。不同版本须独立复核头文件、导出、依赖、宽度和所有权，不能只替换摘要或轮试签名。

## 公开 API

以下示例假设 `path` 为调用方提供的本地 `Path`，第 0 层至少为 256 × 256。API 位于 `io.github.strongerwe.viewslide.api`、`.dzi` 和 `.sqray`。

```java
try (var engine = SlideEngine.builder().build();
    var session = engine.open(SlideSource.file(path), OpenOptions.provider("sqray"))) {
  var metadata = session.metadata();
  var mppY = session.metadataExtension(SqraySlideProvider.MPP_Y);
  var roi = session.readRegion(RegionRequest.rgb8(0, 0, 256, 256, 256, 256));
  var viewer = DziRenderer.defaults();
  var layout = DziLayout.png(256, 0);
  var descriptor = viewer.describe(metadata, layout);
  var tile = viewer.readTile(session, layout,
      new TileAddress(descriptor.maxLevel(), 0, 0), RenderOptions.auto());
}
```

- 元数据宽高扣除本层右、下补白。层比例取厂商相对缩小系数的倒数。标准 `mpp()` 保存 X 轴像素间距，扩展键 `MPP_Y`、`TILE_WIDTH`、`TILE_HEIGHT` 分别提供 Y 轴间距、原生块宽高。
- ROI 用原图像素指定起点和覆盖范围。核心选层后，完整对齐的单块走 `read_tile_bgra`，传列、行和层号。其他窗口走 `read_region_bgra`，起点与尺寸使用本层像素。超出有符号 32 位范围时在分配和调用前报 `UNSUPPORTED_FEATURE`。DZI 由核心和 DZI 模块按展示网格采样与编码。
- 每次读由插件分配 BGRA 缓冲，在局部 Arena 内复制为紧密 RGB8，透明度不为 255 时报 `DECODE_FAILED`。同一句柄串行访问，关闭时释放一次。没有调用返回厂商分配图像指针的函数。
- 只开放默认明场平面与 `source-rgb`。关联图、荧光、多焦面、ICC 转换和软件 gamma 均未开放。厂商风格仅限下方实验入口。撤回时关闭会话及引擎，移除插件、原生路径和专用启动参数，重启进程。

## 明场句柄调色（实验）

默认 `ServiceLoader` 和无参构造只开放原图。只有明确调用 `SqraySlideProvider.withExperimentalColor()` 的实例才加载三参开关并在打开时试读标记。使用该实例时关闭自动发现，避免重复注册同一个提供者 ID。需要其他插件时可一并显式注册。

```java
var provider = SqraySlideProvider.withExperimentalColor();
try (var engine = SlideEngine.builder().services(null).register(provider).build();
    var session = engine.open(SlideSource.file(path), OpenOptions.provider("sqray"))) {
  var viewer = DziRenderer.defaults();
  var layout = DziLayout.png(256, 0);
  var desc = viewer.describe(session.metadata(), layout);
  var address = new TileAddress(desc.maxLevel(), 0, 0);
  var region = RegionRequest.rgb8(desc.grid(address));
  var color = RenderOptions.auto().withStyle(SqraySlideProvider.REAL);
  var tile = viewer.readTile(session, layout, address, color);
  var display = viewer.renderRegion(session, region, color);
  var raw = session.readRegion(region);
}
```

- 在原有 14 个文件外，实验入口还固定同目录 `3d.bin` 的 SHA-256 为 `da83ceb524ca332675d1ac1c423433c24142ffff0456567ee0ffdc4272d9aa29`。这是试读环境的资源约束。缺失或不匹配时实验实例不可用，默认实例不要求此文件。
- 用 `session.capabilities().render().rules()` 分别查询 `TILE` 与 `REGION`。本片通过探测后可用 `sqray.real`（Real 1）与 `sqray.gorgeous`（Gorgeous 2）。支持 `AUTO` 和 `NATIVE`。在当前层读 BGRA 前设置句柄，读取后关闭校正，再由核心采样和编码。摘要中只有 `NATIVE_STATE`。命中缓存时查看 `cacheHit()`，该次不再调用厂商开关。
- 开关返回 void。打开实验会话时，在第 0 层中心取 8 × 8 像素，依次读原图、Real、复位、Gorgeous、复位。两次复位须与原图一致。尺寸不足或三组像素无法两两区分时，保留基础读取，拒绝风格。均匀背景可能使可用风格被保守禁用。这个探测只验证当前窗口的行为，不能证明整片颜色准确。
- 同一会话串行处理。每次真正调色前、设置后、复位后复读该窗口。设置未生效报 `DECODE_FAILED`。复位失败报 `STATE_RESTORE_FAILED` 并隔离关闭句柄，若同时解码失败，复位错误附在主错上。失败结果不进缓存。
- 当前颜色空间为 `source-rgb`。风格与公共 gamma、亮度、对比度的组合，强制软件风格和独立颜色表均报 `UNSUPPORTED_FEATURE`。没有 ICC 或原生压缩块直出承诺。示例与回退方法见 [example-sqray](../../example/example-sqray/README.md)。撤回调色时关闭实验引擎并用默认提供者重建。

## 本地试读与验收分开运行

从 [SDPC 标定模板](../../docs/acceptance/sdpc.properties.example)准备正式清单。按[验收手册](../../docs/acceptance/README.md)使用 JDK 25 独立预检。核对调色时加 `--color`。集成测试在调用原生库前复用相同规则，按 `-Dsqray.checkColor=true` 启用调色检查。

`SQ_LIB` 为绝对目录。样本、参考文件和原始报告留在受控环境，不提交路径、标识、标签、像素或样本摘要。集成测试先核对参考用途。只读试片只能用第一条 Maven 命令。

```sh
export LD_LIBRARY_PATH="$SQ_LIB"
./mvnw -Ptrial-sqray clean verify \
  -Dsqray.library="$SQ_LIB/libsqrayslideservice.so" \
  -Dsqray.sample="$TRIAL_SDPC" -Dsqray.reference="$TRIAL_PROPERTIES"

# 仅在确认授权、脱敏及独立标定后，对验收样本执行
./mvnw -Pverify-sqray clean verify \
  -Dsqray.library="$SQ_LIB/libsqrayslideservice.so" \
  -Dsqray.sample="$ACCEPTANCE_SDPC" -Dsqray.reference="$ACCEPTANCE_PROPERTIES"
```

试读要求 `purpose=trial` 和实际执行的 `SqrayTrialIT` 报告。验收要求 `purpose=acceptance`、`authorized=true`、`deidentified=true` 和实际执行的 `SqrayReferenceIT` 报告。两个入口互斥，单独构建插件也会检查测试类和输入文件。声明由样本管理方核实，程序无法证明授权、脱敏及标定来源。不得把试读文件改标为验收参考。默认只检查 6.2 的基础读取。6.3 需按下方说明启用调色验证。

两个实片入口均关闭 Maven 用户属性向所有测试 JVM 的自动转发。请沿用上述命令，路径由插件传入本模块测试进程的环境。应用启动时仍用 `-Dsqray.library`。命令行、调试日志和本机进程环境仍可能包含路径，请在受控环境运行，不要上传原始构建目录。

参考采用外部 Java Properties。预先登记 `levels`、`tileWidth`、`tileHeight`、`mppX`、`mppY`、`objective`。每层从 0 起以 `level.<i>.` 为前缀填写 `width`、`height`、`shift` 和下表六个摘要。当前对照程序选择两层及以上、各层缩放为 2 的整数次幂且能容纳下表全部窗口的样本。首层 shift 为 0，之后严格递增。各层有效宽高乘步长应与原图宽高一致，确保右下窗口与 DZI 边界对齐。块宽高均至少为 128。其他金字塔及小尺寸样本须另定参考窗口。

令 `W,H` 为本层有效尺寸，`A,B` 为原生块宽高，`step = 2^shift`，`z = maxLevel - shift`。ROI 表内起点和尺寸为本层像素，换算为原图时都乘以 step。DZI 使用 PNG、边长 256、重叠 0，列行取整数商。

| 字段后缀 | 独立参考区域 |
| --- | --- |
| `tile` | 原生块 (0, 0)，尺寸 A × B |
| `nextTile` | 原生块 (1, 0)，左上角 (A, 0)，尺寸 A × B |
| `cross` | 左上角 (A − 128, B − 128)，尺寸 256 × 256 |
| `edge` | 右下角 128 × 128 |
| `interior` | z 层的 (A / 256, B / 256) 整块 |
| `corner` | z 层的 ((W − 1) / 256, (H − 1) / 256)，裁到有效边界 |

逐行从左到右、从上到下取独立标定的 RGB8 字节，计算小写十六进制 SHA-256。PNG 解码后按同一规则比较。像素容差为 0，MPP 和物镜倍率绝对容差为 0.000001，JPEG 输出仅验证可解码和尺寸。禁止从被测插件回填预期值。

每层还从已通过摘要核对的 `cross` 左上角取 255 × 255，按面积缩至 170 × 170，用半像素网格独立计算期望值。无需新增参考字段。该检查覆盖 1.5 倍的缩小请求。非整数原生层另用 2.5 倍合成数据验证，详见 [SDPC 复审](../../openspec/changes/build-viewslide-sdk/review-v6.md)。

## 调色验证

仅在 `trial-sqray` 或 `verify-sqray` 的集成命令上追加 `-Dsqray.checkColor=true`。例如本地试读可以这样运行。

```sh
export LD_LIBRARY_PATH="$SQ_LIB"
./mvnw -Ptrial-sqray clean verify -Dsqray.checkColor=true \
  -Dsqray.library="$SQ_LIB/libsqrayslideservice.so" \
  -Dsqray.sample="$TRIAL_SDPC" -Dsqray.reference="$TRIAL_PROPERTIES"
```

1. 在基础参考中为每层补充 `color.<i>.<area>.<style>`，其中 `area` 为上表的 `tile`、`cross`、`interior`，`style` 为 `real`、`gorgeous`，每层 6 个摘要。每种窗口至少有一层可区分原图及两种风格。缺项、无区分度或参数不合法时验证失败。
2. 在被测 SDK 之外，使用完全相同的库和资源取得独立输出。打开两个明场句柄，在第一个上依次执行 `sqrayslide_apply_color_correction(handle, true, style)`、读窗、关闭同一风格、原图复读。在校正开启期间用第二个句柄对照原图。整块用 `read_tile_bgra`，跨块和展示瓦片对应的窗口用 `read_region_bgra`，坐标沿用上表。校验 BGRA 的 A 为 255，逐像素输出 R、G、B 后计算摘要。原图与独立的基础参考相符后，才使用两种风格的摘要。
3. [SqrayColorReference](src/test/java/io/github/strongerwe/viewslide/sqray/SqrayColorReference.java) 逐层比较 `renderRegion` 的整块、跨块以及 `readTile` 的无损 PNG，RGB8 容差均为 0。逐次复读原图。另跑两个会话共 24 次并发请求及原图、两种风格的缓存复测。确认报告中包含 `Sqray trial color` 或 `Sqray acceptance color`，仅有基础输出不能证明调色通过。

试读数据始终保留 `purpose=trial`。正式验收继续使用单独的授权脱敏样本、独立参考及 `verify-sqray`。详见[调色复审](../../openspec/changes/build-viewslide-sdk/review-v3.md)。
