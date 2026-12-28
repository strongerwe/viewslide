# 开发设计

`build-viewslide-sdk` · 第 1 版 · 待评审

[开发构建计划](../../../docs/开发构建计划.md) · [变更提案](proposal.md) · [工程规格](specs/sdk-build/spec.md) · [会话规格](specs/slide-session/spec.md) · [几何规格](specs/region-dzi/spec.md) · [渲染规格](specs/tile-rendering/spec.md)

## 需求与现状

主项目的设计目标是供 Java 25 调用方直接集成的切片解析 SDK。当前没有代码或已发布的接口。上传场景希望只查元数据或取得指定关联图，阅片场景希望同一会话读多次 ROI 和 DZI 瓦片，并可在取图时把颜色参数交给厂商。首版先验证可独立构建、坐标准确、资源可控和调色能力可区分。

历史 [P1–P8](../../../history/parsingslice.md) 及 [W1–W8](../../../history/wsi.md) 显示，统一入口下会出现各引擎重复选层、句柄释放路径分散和错误图污染缓存。新增的原生渲染契约补充 [候选设计](../../../history/new.md) 第 3 至 5 节。会话固定数据源、提供者、能力与基准色彩状态，**每次展示请求可以选择不同风格**。业务识别、网络 API 和存储路径解析留在应用层。

## 验收场景

下列均为计划验证。历史 AC-05、AC-08 用合成插件检验公共契约。原 AC-10 依赖 KFB、Tron 后续接入，保留原编号，当前只在 AC-20 验证通用性能与资源。

| AC | 前置条件与操作 | 预期结果 | 验证方法 |
| --- | --- | --- | --- |
| AC-01 | 同分候选、指定插件、该插件缺库 | 歧义、指定成功、不可用依次可区分 | 测试注册表和独立加载计数 |
| AC-02 | `4096 × 4096`，原生下采样 `[1,4,16]`，读 z=11 和 10 | 分别选 0 和 1 层，输出 `256 × 256` | 比对解码调用和位置标记 |
| AC-03 | `1001 × 769` 的右下角与非法地址 | 输出 `245 × 129` 或 `246 × 130`，非法地址不读 | 描述反算并核对解码尺寸 |
| AC-04 | 无损拼图、左侧越界补白 | 同网格像素相同，10 列白边 | 逐像素比对和步幅断言 |
| AC-05 | 模拟 40 倍 CSP，最高层列 1 | 起点 256，窗口宽 256 | 捕获读入参数 |
| AC-06 | 异常、并发关闭、重复关闭 | 每个已取得资源只释放一次 | 可暂停的假解码器和计数器 |
| AC-07 | 切换版本、调色及处理实现，读失败再重试 | 键隔离，失败不缓存 | 开关缓存对照调用次数和像素 |
| AC-08 | 三层模拟帧索引，跨四帧 | 四象限各 `16 × 16`，缺定位明确失败 | 打乱文件顺序及移除定位信息 |
| AC-09 | 大坐标、溢出、预算、缺图、白图 | 无截断，超限分配前拒绝，缺图可区分 | 记录分配、读取和异常码 |
| AC-11 | 干净 JDK 25 环境运行默认构建 | 无原生依赖，测试数大于零 | 持续集成解析测试报告 |
| AC-12 | 单独示例仅引用已安装构件 | 读出元数据和瓦片并释放 | 隔离 Maven 本地仓库运行示例 |
| AC-13 | 显式验证缺库或缺样本的插件 | 对应验证失败，不影响核心 | 分别运行各构建配置 |
| AC-14 | 主文件改后缀、移除伴随成员 | 完整集可探测，缺件明确失败 | 合成文件集测试 |
| AC-15 | 可选字段、标签缺失 | 保持未知和空值，快照关闭后可用 | 记录 `inspect` 解码次数为零 |
| AC-16 | 仅支持原生瓦片风格 A | 瓦片一次带参返回，区域能力拒绝 | 分别统计原生、软件和编码次数 |
| AC-17 | 原生风格叠加 gamma | 能组合时只执行一次，强制模式不越权 | 对照参数及阶段执行顺序 |
| AC-18 | 并发风格、原图和重置失败 | 颜色不串用，污染句柄被丢弃 | 同步屏障控制交错，检查指针生命周期 |
| AC-19 | 原生解码运行中失败 | 保留错误，不做软件重试或缓存 | 注入解码异常检查调用记录 |
| AC-20 | 冷暖请求后全部关闭 | 性能可复查，活动句柄及在途字节归零 | 固定并发和地址序列测量 |
| AC-21 | 已获授权 SVS 与标定参考 | 至少两层位置及边缘一致 | OpenSlide 实片集成及资源报告 |
| AC-22 | 已核实库和脱敏 SDPC | 层、颜色、通道和状态独立判定 | Sqray 实片与独立厂商参考对照 |

## 方案与取舍

选择 Maven 聚合与独立插件构件，原因是两个参考项目均用 Maven，本机已有可用的 JDK 25 和 Maven。单 JAR 会让无关厂商依赖进入消费端。过早把 API、SPI 和核心拆为三个构件则增加版本同步成本。首版让三者以包区分，插件、测试工具、DZI 独立发包。未来若 SPI 需要独立演进，再拆分构件并验证旧插件兼容性。

| 拟用组件 | 依据 | 适用范围与当前证据 |
| --- | --- | --- |
| JDK 25，Maven Wrapper 固定 Maven 3.9.9 | 主项目目标与本机版本 | macOS arm64 已核对 Maven 可由 JDK 25.0.2 启动，主项目未构建。普通构建禁止使用预览特性和隐式跳测 |
| JDK 图像编解码能力 | 首版 RGB8、JPEG 和无损 PNG 示例 | DZI 模块使用 `java.desktop` 的无界面图像能力，核心与 SPI 不暴露 `BufferedImage`。目标运行时是否包含所需编码器需验证 |
| OpenSlide Java 0.13.0 | 两个历史 POM 的绑定版本 | 首批试验候选。需确认可获取坐标、原生库版本、平台匹配与分发授权，不依赖历史项目的本地 JAR 路径 |
| JNA 5.13.0 与 Sqray | 历史版本候选 | 仅在 Sqray 插件试验。具体厂商库版本、JDK 25 互操作、目标 CPU 及授权均待核验 |
| 缓存、测试框架、构建插件 | 首先以可关闭缓存接口和合成计数器验证 | 尚未锁定第三方版本。M1 记录候选版本和 Java 25 验证结果，核心首版不要求 Caffeine、Spring 或数据库 |

`viewslide-dzi`、各提供者和 `viewslide-testkit` 依赖 `viewslide-core`。核心通过 `ServiceLoader` 或显式注册发现 `SlideProvider`。由测试工具提供合成插件和共享契约测试，DZI 与插件仅在测试作用域消费测试工具。`examples/standalone` 独立验证公开依赖。原生绑定不进入默认构建。

## SDK 接口与兼容性

以下为拟议签名，类型名和方法在同一版本评审。所有读取返回应用拥有的独立数据或只读视图，诊断不包含私有路径。

| 所属接口 | Java 方法签名 | 语义 |
| --- | --- | --- |
| `SlideEngine` | `SlideMetadata inspect(SlideSource source, OpenOptions options)` | 临时打开并关闭，不读取关联图像素 |
| `SlideEngine` | `SlideSession open(SlideSource source, OpenOptions options)` | 建立一次绑定，调用方负责关闭 |
| `SlideSession` | `SlideMetadata metadata()`、`SlideCapabilities capabilities()` | 不可变层表和本片能力，包含 `RenderCapabilities` |
| `SlideSession` | `Optional<PixelBuffer> readAssociated(AssociatedImageId id)` | 区分缺图、能力不支持和解码失败 |
| `SlideSession` | `PixelBuffer readRegion(RegionRequest request)` | 不施加展示调色，保留已知源色彩信息 |
| `DziRenderer` | `DziDescriptor describe(SlideMetadata metadata, DziLayout layout)` | 由渲染布局生成描述和 XML |
| `DziRenderer` | `EncodedImage readTile(SlideSession session, DziLayout layout, TileAddress address, RenderOptions options)` | 读取 DZI 瓦片，输出编码、尺寸与执行摘要 |
| `DziRenderer` | `PixelBuffer renderRegion(SlideSession session, RegionRequest request, RenderOptions options)` | 按相同色彩策略读取展示区域 |
| `SlideProvider` | `ProbeResult probe(ProbeInput input)`、`Availability availability(RuntimeContext context)`、`SlideDecoder open(ResolvedSource source, OpenOptions options)` | 有界探测，核对运行条件，打开厂商适配器 |
| `SlideDecoder` | `DecodedWindow readWindow(LevelWindow window, PlaneSelection plane)` | 按原生层像素读取，返回实际覆盖区域及像素格式 |
| 可选 `NativeRenderAccess` | `RenderCapabilities renderCapabilities()`、`NativeResult render(NativeRenderRequest request)` | 按操作声明带参读取能力，返回已执行的步骤和真实像素或编码结果 |

最小调用示例使用测试工具生成的数据。`SlideEngine` 与 `SlideSession` 实现 `AutoCloseable`。示例仅说明契约，尚无可编译实现。

```java
var source = SyntheticSlides.coordinateGrid(4096, 4096, 1, 4, 16);
try (var engine = SlideEngine.builder().register(SyntheticSlides.provider()).build();
     var session = engine.open(source, OpenOptions.defaults())) {
    var renderer = DziRenderer.defaults();
    var layout = DziLayout.jpeg(256, 0);
    var info = session.metadata();
    var roi = session.readRegion(RegionRequest.rgb8(512, 0, 512, 512, 256, 256));
    var tile = renderer.readTile(session, layout, new TileAddress(11, 1, 0),
            RenderOptions.auto().withGamma(1.2));
}
```

示例的 ROI 和瓦片覆盖同一范围。前者输出无展示调色的 RGB8，后者输出带 gamma 的 JPEG，二者比对几何标记。旧 `parseSliceInfo` 映射到 `inspect`，`getDziImg` 和 `getDziTile` 映射到 `readTile`。旧接口需要的 JSON、占位图和缓存头只在上层转换。缺图、非法地址和解码失败分别处理。

## 切片读取与数据约定

### 数据源和探测

允许普通文件、带入口和相对成员的文件集、只读目录。输入由调用方管理，SDK 只负责自己打开的流。`ProbeInput` 限制探测字节、成员数量和时间。按布局过滤，内容结构优先于后缀，核对能力及可用性后再应用优先级。相同证据和优先级返回 `AMBIGUOUS_FORMAT`。显式指定时仍校验结构和依赖。缺成员、缺库、无法识别分别为 `INCOMPLETE_SOURCE`、`PROVIDER_UNAVAILABLE`、`UNSUPPORTED_FORMAT`。源版本变化停止复用。

`SlideMetadata` 记录场景、层、关联图描述及来源。各层宽高采用 `long`，两轴比例表示一个该层像素覆盖的原图像素数，物镜倍率和 µm/px 单独记录。未知可选值不写零。无有效尺寸或层表不一致时报告 `INVALID_METADATA` 并回滚打开。保留通道和焦平面选择接口，缺少原始通道能力时不以伪彩结果代替。

### 几何和像素

- 原生 0 层分辨率最高。ROI 起点和范围均按原图像素，左上原点，左闭右开。步长按原图区域宽高分别除以输出宽高，选两轴下采样均不超过步长的最粗层。左上向下取整、右下向上取整，按滤波邻域扩展后裁到合法范围。固定全局采样网格，下采样按面积，需要放大时须显式允许，使用双线性。
- DZI 最大层 `M = ceil(log2(max(W,H)))`，实现用整数位数。步长 `s=2^(M-z)`，层宽 `Wz=ceil(W/s)`。横向 `[max(0,col×T-O), min(Wz,(col+1)×T+O))`，纵向同理。`T` 为展示瓦片边长，`0 ≤ O < T`。网格映射到原图只乘一次步长，末像素仅归一化真实相交部分。原生存储块大小不改变展示网格。
- `1001 × 769` 在 `z=9` 的列 1 行 1，`T=256`，重叠 0 时原图交集 `[512,1001) × [512,769)`，输出 `245 × 129`。重叠 1 时从 `(510,510)` 开始，输出 `246 × 130`。禁止逐块裁白边。
- `STRICT` 越界返回 `OUT_OF_BOUNDS`，显式 `PAD` 在请求网格补背景。紧密 RGB8 为自上而下、R/G/B 各 8 位，步幅为三倍宽度。测试格按原图坐标生成颜色和边界标记。无损模式按相同采样方式逐像素对照，JPEG 核对实际尺寸和标记位置，颜色误差阈值按参考样本在试接前登记。

### 调色请求如何到达厂商 SDK

`RenderOptions` 是请求级不可变值。公开参数先覆盖 gamma、亮度、对比度和校正风格，预留饱和度、通道增益、ICC 及有命名空间的厂商选项。`RenderCapabilities` 分开描述瓦片和 ROI 的参数范围、支持组合、输入与输出色彩空间、读前可设置状态以及能返回像素还是压缩结果。仅有校正开关的提供者不能据此宣称支持任意 gamma。

| 模式 | 选择与执行规则 |
| --- | --- |
| `AUTO` | 先尝试满足全部要求的原生路径。允许已声明兼容的“原生校正 → 软件 gamma”组合。顺序或语义无法保证时只在软件能实现全部要求且有未调色输入时走软件路径，否则报 `UNSUPPORTED_FEATURE` |
| `NATIVE` | 请求的颜色处理必须全部由厂商完成，缺少能力在读取前报错。公共裁剪、缩放或格式转换仍由几何和编码要求决定 |
| `SOFTWARE` | 禁用可选原生校正，取未施加本次风格的像素。厂商无法提供所需输入或风格无等价实现时明确拒绝 |

渲染器把公共几何结果、所需操作、有效参数及预期输出交给 `NativeRenderAccess`。原生瓦片读要求其地址与目标网格可精确对应，否则检查带参区域读能力。只有覆盖范围、分辨率、像素含义、重叠、颜色、编码和质量全部匹配时才直接返回编码结果。其他路径先得到带真实覆盖位置的像素，按计划完成剩余步骤，避免重复应用 ICC、风格或 gamma。原始 `EncodedTileAccess` 只负责无额外变换的压缩块读取。

来自历史源码的限制需要单独复核。`parsingslice` 的 `SqrayslideLibrary.java` 312 声明校正开关和风格，`wsi` 的 `SqraySlideLibrary.java` 597 只声明开关，`SqraySlideService.java` 1978–2045 的带色彩方法使用软件校正。实际接入前对照目标版本头文件和动态库核实 ABI、支持的切片类型和可恢复性。不能根据方法名推定原生能力，也不在同一未知库上尝试不同签名。

## 资源与异常处理

引擎拥有注册表、预算和自有执行器。会话拥有解码器，解码器拥有句柄、流及插件索引。打开中途失败逆序回滚。所有原生输出按厂商约定复制并在唯一清理位置释放。公开像素不依赖原生缓冲寿命。

- 默认单会话串行。参数能随调用传入时使用请求局部对象。句柄级设置须在独占区内完成保存、设置、读取、复制与恢复，原图读取共用同一互斥机制。进程级状态需同库全局互斥或进程隔离。无法安全恢复时禁用共享，恢复失败隔离句柄并结束该会话，禁止写缓存。
- 关闭依次进入 `CLOSING`、`CLOSED`。拒绝新读，等待在途操作退出后释放一次。关闭后读报告 `SESSION_CLOSED`。清理失败标为 `CLOSE_FAILED`，若读取也失败则主错误优先，保留附加原因。
- 端点、步长、像素和缓冲容量以受检运算核对。非法尺寸和溢出返回 `INVALID_REQUEST`，超过解码与内存预算返回 `RESOURCE_LIMIT`。原生运行失败返回 `DECODE_FAILED`，禁止返回普通图掩盖错误。
- 首版不做全局句柄池。可选展示缓存按字节限额，只存已校验的成功结果，缓存键含数据版本、插件与库版本、场景、平面、布局、位置、实际颜色步骤与参数、编码和质量。无可信版本仅会话内复用。相邻 gamma 有效值不能因显示精度共键。

## 验证、发布与回滚

命令及阶段出口见 [开发构建计划](../../../docs/开发构建计划.md)。默认持续集成跑 AC-01 至 AC-09、AC-11、AC-14 至 AC-19 的合成部分。独立消费另跑 AC-12，缺库环境跑 AC-13，基线报告跑 AC-20。真实组合分别跑 AC-21、AC-22 和对应回归。历史 AC-10 的真实插件部分留待后续变更。

每个实际样本登记脱敏 ID、参考来源、库与平台、输入坐标、预期和实际结果。发布记录保留未验证项，评审核对新增生产类型和测试类型的 Javadoc、释放计数、异常、并发与敏感数据。几何错位、句柄未释放、串色、未执行测试均阻止对应候选发布。只有已验证的等价路径可切换，其他情况撤下受影响插件或由上层回到旧版本，保留回归样本。

## 待确认事项

第 1 版评审范围为 [计划](../../../docs/开发构建计划.md)、[提案](proposal.md)、四份增量规格和本设计。以下建议尚未记录为已确认决定。

1. 构建拟采用 Java 25，通过 Maven Wrapper 固定 Maven 3.9.9，核心、DZI、测试工具独立构件，厂商插件按需构建。若需改成 Gradle，构建与消费验证入口需同步调整。
2. 首批拟分别试接 OpenSlide/SVS 与 Sqray/SDPC。先以可准备授权样本和匹配库的平台验证，暂不承诺跨平台发布。若只交付核心预览，AC-21、22 继续标为未验证。
3. 展示默认 `AUTO`，只允许经声明且顺序明确的组合。强制原生不能满足时拒绝，原生运行出错不隐式改色或回退。若要求所有平台完全统一色彩算法，需另选统一软件基线并调整验收。
