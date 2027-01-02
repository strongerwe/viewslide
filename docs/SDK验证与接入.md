# Java 25 SDK 预览版接入与验证

## 哪些组合已运行

| 组合 | 实测范围 | 结论 |
| --- | --- | --- |
| JDK 25.0.2，macOS arm64，纯 Java | GRID 合成金字塔、帧模拟、RGB8、DZI PNG/JPEG、展示调色与缓存 | 可用于接口预览和插件开发 |
| 同一环境，OpenSlide Java 0.13.0 与 OpenSlide 4.0.0 | JDK 生成的 513 × 257 小端分块 TIFF，单层，内部与边缘标记 | 绑定冒烟通过。相同生成方式的大端样例未被识别 |
| 同版 OpenSlide 与 Hamamatsu NDPI（实验） | 单份本地试读，8 层、16 个 ROI、16 张 PNG。每条路径与同库直接读取的 623,738 个像素一致 | 仅显式注册 `OpenSlideProvider.withExperimentalNdpi()`。未独立标定，未正式验收 |
| 同版 OpenSlide 与 Aperio SVS | [单份本地试读](../openspec/changes/build-viewslide-sdk/review-v5.md)，3 层共 6 个 ROI 和 6 张 PNG，每条路径 222,660 个像素一致。缩略图另核对 499,968 个像素 | 原生 0 层直接对照，另两层按面积采样对照。带 ICC 时保留源通道。**未正式验收**，仍缺授权脱敏确认及独立标定 |
| Sqray `linux-aarch64-f70e14136ed873ce`，Ubuntu 20.04 ARM64 容器，JDK 25.0.2 | [单份明场 SDPC 只读试验](../openspec/changes/build-viewslide-sdk/review-v6.md)。7 层、28 个 ROI、14 张 PNG DZI 与独立 JPEG 解码所得 RGB 摘要一致，另检查 1 张 JPEG 输出尺寸。跨块区域缩小 1.5 倍后，202,300 个像素与面积计算一致 | **未正式验收**。非整数原生层仅有合成验证。待授权脱敏样本及独立标定。未开放关联图、荧光或多焦面 |
| 同版 Sqray 明场句柄校正（实验） | 同一份本地试读。Real、Gorgeous 共 42 个 RGB8 对照和 42 次原图复读一致，另有 24 次双会话并发和 3 次缓存命中 | **未正式验收**。仅显式注册 `SqraySlideProvider.withExperimentalColor()` 后按本片探测，默认关闭 |
| Sqray 独立颜色表 | 仅以合成 BGRA 调用独立原厂程序。未证明与片内参数、公共 gamma 等价 | SDK 不声明此能力 |
| 其他系统、CPU、厂商、通道和焦平面 | 未实测 | 不声明支持 |

本版只处理场景 0 和默认明场平面。核心保留平面选择和插件预检接口。OpenSlide 和 Sqray 均返回 `source-rgb`，没有默认 ICC 转换，通用软件调色保持禁用。进程级厂商状态和带参瓦片目前只有模拟验证。Sqray 的不透明 BGRA 转 RGB8 另有本地试读证据。

## 独立消费

在仓库根目录使用一个新建的 Maven 本地仓库执行下列命令。[example 父工程](../example/README.md) 统一聚合示例，独立于 SDK 根 POM。第二条 Maven 命令验证默认示例，最后一条检查单个示例的运行依赖。要包含 [example-sqray](../example/example-sqray/README.md)，安装和示例验证两步都加 `-Ptest-sqray`。[example-openslide](../example/example-openslide/README.md) 两步都需 `-Ptest-openslide -Dopenslide.library="$LIBRARY"` 和已安装的 Java 绑定。

```sh
repo=$(mktemp -d)
./mvnw -Dmaven.repo.local="$repo" clean install
./mvnw -Dmaven.repo.local="$repo" -f example/pom.xml clean verify
./mvnw -Dmaven.repo.local="$repo" -f example/pom.xml -pl example-consumer org.apache.maven.plugins:maven-dependency-plugin:3.8.1:tree -Dscope=runtime
```

[example-consumer](../example/example-consumer/pom.xml) 显式声明 SDK 依赖，版本由[示例父 POM](../example/pom.xml) 的 `viewslide.version` 统一管理。只读元数据或 ROI 的应用依赖 `viewslide-core` 及适用的提供者。DZI 需再加 `viewslide-dzi` 与 JDK 的 `java.desktop`。仅示例及模拟测试使用 `viewslide-testkit`。完整的打开、区域、瓦片、gamma 与关闭断言见 [StandaloneTest](../example/example-consumer/src/test/java/io/github/strongerwe/viewslide/example/StandaloneTest.java)。

## 从旧接口迁移

| 旧用法 | 新入口 | 需要注意 |
| --- | --- | --- |
| 一次解析基本信息 | `engine.inspect(source, options)` | 未知 MPP、物镜倍率为空。读取标签或缩略图另开会话 |
| 打开后反复取区域 | `session.readRegion(RegionRequest.rgb8(...))` | 原图像素坐标，左闭右开。默认严格越界。需要补白或放大分别调用 `pad(0xffffff)`、`upscale()` |
| 生成描述、取 DZI | `DziRenderer.describe` 与 `readTile` | 共用同一布局。瓦片参数为层、列、行。地址校验发生在缓存与解码之前 |
| 调整瓦片色彩 | `RenderOptions.auto().withStyle("vendor.style").withGamma(1.2)` | 风格由提供者声明。查看 `summary().steps()` 和 `summary().cacheHit()`，不要把软件 gamma 当作厂商校正 |
| Sqray 原厂调色 | `RenderOptions.auto().withStyle(SqraySlideProvider.REAL)` 或 `GORGEOUS` | 先看本会话的 `TILE` / `REGION` 规则。仅 `NATIVE_STATE`，与 gamma 组合会被拒绝。详见[实验入口](../viewslide-provider/viewslide-sqray/README.md#明场句柄调色实验) |
| 调整展示区域 | `renderer.renderRegion(...)` | 通过 `pixels()` 取结果。展示配置不会改变 `readRegion` 的原图语义 |

用 try-with-resources 同时托管引擎和会话。输入及借入执行器由调用方管理。有限读取期限包括排队，超时不会中断已进入底层的函数，关闭可能等待。身份不完整时缓存仅限单次会话。需要跨会话复用时，以 `source.identified(domain, id, revisionSupplier)` 提供覆盖所有有效成员的版本。保持文件稳定，探针应快速、无副作用。路径和修改时间不足以证明内容一致。

## 增加一种格式

在 [viewslide-provider](../viewslide-provider/README.md) 下建立与 `artifactId` 同名的子模块，继承 `viewslide-provider`，并在其父 POM 的专用 profile 中注册。默认构建仅聚合父 POM。应用按需依赖具体插件 JAR。

通过 `SlideDecoder.decodePeakBytes(window)` 可申报读取原生窗口时同时存活的像素缓冲总字节数。默认返回 0，沿用核心估算。核心在分配前按两种估算的较大值预留。Sqray 按每个输入像素 4 字节 BGRA 加 3 字节 RGB 申报。启用本片校正后另考虑复位读窗与目标 RGB8 同时存活，N 个输入像素取 `max(7N, 3N + 448)`。打开时的固定标记和会话持有的三组 8 × 8 RGB8 参考不计入请求预算。此预算不包含厂商库自行管理的内部缓存。

在单独模块依赖核心，实现 [SlideProvider](../viewslide-core/src/main/java/io/github/strongerwe/viewslide/spi/SlideProvider.java) 和 [SlideDecoder](../viewslide-core/src/main/java/io/github/strongerwe/viewslide/spi/SlideDecoder.java)，通过 `META-INF/services` 或引擎构建器注册。描述与结构探测不加载厂商库。当前探测入口最多读取 64 KiB，最多访问 32 次，在读前读后检查 1 秒时限。插件必须配合限制，核心无法抢占阻塞的系统调用。只允许稳定的授权根及其成员。

- 在 `validateWindow` 核对平面与厂商整数范围。在 `readWindow` 把层像素窗口转换为厂商坐标。返回独立的像素和实际覆盖，资源清理归插件。
- 关联图、压缩块与类型化元数据通过可选接口提供。元数据扩展必须返回独立不可变的快照。
- 在 `NativeRenderAccess` 按 `TILE` 和 `REGION` 分别声明规则。直接编码时须在 `matches` 检查布局、完整采样网格、色彩、格式和质量。核心检查返回声明、编码格式和解码尺寸。厂商实际颜色、覆盖与压缩质量还需独立参考验证。
- 句柄状态实现 `StatefulRenderAccess`。如共享进程状态，所有相关提供者必须在同一核心类加载器中返回相同的非空 `processScope()`。无法协调或验证恢复时禁用该规则。进程级恢复失败后隔离状态保持到进程退出。

## 故障与回退

| 错误 | 调用方处理 |
| --- | --- |
| `AMBIGUOUS_FORMAT`、`PROVIDER_UNAVAILABLE` | 指定已验证的提供者，必要时撤下问题插件并重建引擎 |
| `INCOMPLETE_SOURCE`、`SOURCE_CHANGED` | 补齐成员，关闭旧会话，确认版本后重开 |
| `OUT_OF_BOUNDS`、`INVALID_REQUEST`、`RESOURCE_LIMIT` | 校正原图范围、层列行和颜色参数，缩小请求或调整预算 |
| `UNSUPPORTED_FEATURE` | 对等价 RGB8 参数可显式改走 `SOFTWARE`。私有风格没有等价路径时向调用方报告 |
| `TIMEOUT`、`DECODE_FAILED`、`STATE_RESTORE_FAILED` | 记录错误码和阶段，保留附加异常。禁止以原图或背景替代失败结果。恢复失败时弃用受影响会话或库 |

停用展示缓存时用 `cacheBytes(0)` 重建引擎，默认值即为 0。移除可选插件时撤下对应 JAR 和服务声明，重新运行默认构建。运行中出现原生解码错误时禁止静默切换算法。切换实现需确认输入色彩空间、处理顺序及有效参数等价。

## 分发边界与重测

- 按[验收手册](acceptance/README.md)准备 SVS、SDPC 标定清单，先用 JDK 25 独立预检，再在匹配的平台执行实片验证。用[报告模板](acceptance/report.md)分别记录基础读取和实验调色的证据及未覆盖项。
- `./mvnw clean verify` 后执行 `python3 scripts/check-artifacts.py`。只检查三个默认构件的目录、嵌入 POM、构件字节与编译输出。脚本会在内存副本里加入模拟受限文件并要求拒绝。检查不替代依赖授权审计。
- 候选清单只含本仓库的核心、DZI、测试工具和对应 POM，遵循仓库 [LICENSE](../LICENSE)。SDK 运行时只依赖 JDK 与本项目核心。JUnit 和 Maven 插件用于构建验证。Wrapper 脚本保留上游许可头。外部绑定、动态库、样例切片和第三方参考图不随候选包提供。
- `./mvnw -Pbenchmark verify` 生成 `viewslide-benchmark/target/benchmark.csv`。单并发、64 个固定 PNG 瓦片，检查冷暖结果逐字节相等。各堆内存池峰值之和用于观察，不能视为进程总内存或同一时刻的峰值。
- 插件入口与样本条件分别见 [OpenSlide](../viewslide-provider/viewslide-openslide/README.md) 和 [Sqray](../viewslide-provider/viewslide-sqray/README.md)。[首轮评审](../openspec/changes/build-viewslide-sdk/review.md) 列出各 AC 的实测和缺口，[Sqray 复审](../openspec/changes/build-viewslide-sdk/review-v2.md) 更新了 6.1 和 6.2 的进度，[调色复审](../openspec/changes/build-viewslide-sdk/review-v3.md) 记录 6.3 的对照、限制和回退。[OpenSlide 复审](../openspec/changes/build-viewslide-sdk/review-v4.md) 记录 NDPI 试读、5.2 的验收限制与实际覆盖。
