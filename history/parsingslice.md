# parsingslice 的 SDK 架构与读片流程

[对照 wsi 阅片服务](wsi.md) · [查看 Java 25 SDK 设计建议](new.md)

`parsingslice` 把多种厂商读片库封装成一个 Spring Boot 服务。调用方只需给本地路径，能按需获取元数据、关联图、Deep Zoom 描述和瓦片。它最值得保留的是**简单的调用入口和按需取图**。应优先重做的是**句柄所有权、坐标换算和失败结果**。目前即使方法返回了可解码的 JPEG，也不能据此判定读到了指定区域。

## 1. 快照与演进

2026-12-28 静态核对 `wsi_sdk/parsingslice` 的 `feature-wuq` 分支，基准提交 `d6e6d1e`（2026-04-28）。下文 Java 路径相对 `src/main/java/com/mt91360/parsingslice/`，行号按该快照。检查了 POM、自动配置、生产与测试源码、仓库内的 JAR 接口及原生头文件。没有加载厂商动态库或用真实切片验证。文中的数值例子均为合成输入下的代码推演。

| 时间 | 提交线索 | 设计变化 |
| --- | --- | --- |
| 04-22 至 04-23 | `fbc0b48`、`df7a95f`、`9802f11` | 先接 OpenSlide、SqraySlide，再引入 Tron 骨架 |
| 04-23 至 04-24 | `2d6da7d`、`7a9d817`、`24073ac` | 增加 Spring 装配、统一服务入口和瓦片缓存 |
| 04-27 至 04-28 | `7929da1`、`e0078c0`、`d6e6d1e` | 增加自定义缓存接口和 CSP 路径，后者保留了大量已有瓦片计算逻辑 |

工作区另有未跟踪的 `SlideInfo.java`、测试目录下的 `calculate/DziImgCalculate.java`。前者是另一份字段草稿，后者尝试抽出计算，均未接入本次核对的生产调用链。实际返回类型是 **`SliceInfo`**。

## 2. 依赖与分层

`pom.xml` 将项目打成 Java 25 JAR，依赖 Spring Boot 自动配置 3.5.11、OpenSlide Java 0.13.0、JNA 5.13.0、Caffeine 3.1.8 及内部基础包等。构建时在 `validate` 阶段把 `lib/openslide-java-0.13.0.jar` 安装到本地 Maven 仓库。Java 包和可加载的原生库是两项独立条件。

```mermaid
flowchart TD
    A["Spring Boot 自动配置"] --> B["ParsingsliceService"]
    B -->|瓦片请求| C{"瓦片缓存命中？"}
    C -->|命中| D["返回已编码的字节"]
    C -->|未命中| E["selectSdk + selectParsingslice"]
    B -->|元数据或关联图| E
    E --> F["具体 Parsingslice 实现"]
    F --> G["ParsingsliceGateway"]
    G --> H["OpenSlide Java 或厂商 JNA"]
    H --> I["元数据、区域像素或关联图"]
    I --> J["组装 SliceInfo 或生成图像"]
    J -->|启用缓存且瓦片非空| L["写入瓦片缓存"]
    L --> D
    J -->|直接返回图像| D
    J -->|解析请求| M["返回 SliceInfo"]
    B -->|依据 SliceInfo.parsingSdk| K["AbstractParsingslice 生成 DZI XML"]
```

| 责任 | 主要源码 | 边界 |
| --- | --- | --- |
| 装配 | `ParsingsliceAutoConfiguration.java` 42–149、`ParsingsliceProperties.java` 19–175 | 绑定 `mt91360.sdk.parsingslice`，创建引擎、网关、缓存和服务。启动入口由 `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 提供 |
| 统一入口 | `ParsingsliceService.java` 28–175、184–272 | 校验路径、按后缀选枚举、从注入列表找首个匹配实现、读写瓦片缓存 |
| 文件级操作 | `sdk/Parsingslice.java` 20–113、`sdk/AbstractParsingslice.java` 29–41 | 负责本地普通文件校验，声明解析、取图、描述方法，共用 XML 格式化 |
| 引擎操作 | `sdk/ParsingsliceGateway.java` 18–109 | 泛型 `T` 对应厂商对象。网关同时负责打开、元数据、DZI 坐标计算、取图、编码，未声明关闭方法 |
| 数据模型 | `SliceInfo.java` 22–131、`TileSizeCalculateDTO.java` 22–49 | 前者混合文件信息、扫描参数、层信息、关联图字节和厂商字段。后者同时携带读入尺寸、层号、缩放值和生成错误图的标记 |

### 格式如何选中

`ParsingSdkEnums.java` 18–21 提供默认后缀。文件名末段转小写并加点，配置数组非空则**替换**默认数组。按下表从上到下取首个匹配项。配置发生重叠时没有冲突报告，也没有基于文件内容的候选比较。

| 默认后缀 | 路由及底层 | 快照中的实现程度 |
| --- | --- | --- |
| `.ndpi .svs .bif .tif .tiff` | `openslide` → `OpenSlide` | 总开关生效时装配，具备打开、读属性、区域读取和关联图路径。是否能打开具体文件仍由底层决定 |
| `.sdpc` | `sqrayslide` → `SqrayslideLibrary` | 实现 BGRA 区域读和 JPEG 瓦片拼接后备路径。装配条件与属性名存在偏差 |
| `.csp` | `cspslide` → `CspslideLibrary` | 具备获取配置、关联图与 `CspReadImg` 的代码，坐标和释放逻辑有明确缺陷，见第 5 节 |
| `.tron` | `tronslide` | 枚举可命中，自动配置未注册对应 Bean。`sdk/tronslide/TronslideParsingslice.java` 33–60 和 `TronslideParsingsliceGateway.java` 25–70 仍返回 `null` 或空数组 |

Sqray、CSP 的初始化器向各自 `Holder` 设置库路径并尝试加载。仓库 `native-libs/` 内能看到 OpenSlide 和 SqraySlide 目录，Sqray 带 Windows、Linux AMD 和 ARM 对应目录及头文件。没有同级 CSP 库目录，需另行核对部署来源。不能由目录名推断可用平台。

## 3. 一次请求经过哪些步骤

### 3.1 元数据和关联图

1. `parseSliceInfo(path)` 在具体实现里转成 `parseSlice(path, false, false, false)`。三个布尔值依次控制缩略图、标签图和玻片宏观图。
2. `createFile` 要求路径存在且 `isFile()` 为真。`sliceObject` 打开底层对象，`sliceInfo` 提取引擎属性。文件名、后缀、大小、路径、引擎名和展示瓦片尺寸由具体 `Parsingslice` 补齐。
3. 同次 `parseSlice` 可复用刚打开的对象取多张图。单独请求 `getLabelImg` 等会重新走文件入口。参见 `sdk/openslide/OpenslideParsingslice.java` 35–114、`sdk/sqrayslide/SqrayslideParsingslice.java` 39–157、`sdk/cspslide/CspslideParsingslice.java` 38–117。
4. `buildDziXml` 从 `SliceInfo.parsingSdk` 反查实现，直接将配置的尺寸、重叠量和 0 层宽高填入模板，无需重新开片。非正宽高被抬到至少 1。默认值为 256 像素、0 重叠、`jpg`，见 `DefaultConstants.java` 17–27。

| 网关 | 元数据与关联图处理 |
| --- | --- |
| `sdk/openslide/OpenslideParsingsliceGateway.java` 42–59、108–201、477–525 | 读 vendor、物镜倍率、MPP X、层数和原图宽高。最低分辨率层生成缩略图，默认最大边 600。缺少 label 时尝试从 macro 左侧裁出约三分之一，再失败则生成空白图。单独缺少 macro 时返回空数组 |
| `sdk/sqrayslide/SqrayslideParsingsliceGateway.java` 176–262、746–853 | 读类型、层数、0 层尺寸、条码和原生瓦片宽高。用 X/Y 两轴每像素微米数的均值填分辨率，倍率不合理时可用 `10 / MPP` 估算。部分原生图像指针在复制后用 `sqrayslide_free_memory` 释放 |
| `sdk/cspslide/CspslideParsingsliceGateway.java` 148–215、431–478 | 读扫描仪、图像配置、ROI 数量与层数。ROI 详情被读取和打印，公共对象只保留数量等字段。缩略图、标签、预览分别走 `CspReadThumb`、`CspReadLabel`、`CspReadPreview` |

三条路径对“测得、估算、缺失、人工生成”缺少统一标识。例如，只有单轴 MPP 与两轴均值都进入 `scanningRes`，从宏观图裁出的标签与厂商原标签都进入 `labelImg`。后续做测量或识别时无法仅凭字段还原来源。

### 3.2 瓦片与区域读取

`ParsingsliceService.getDziImg`（95–124）先查缓存，未命中才路由。三个具体实现都会取底层对象、再构造一次不含关联图的 `SliceInfo`，然后进网关。对正常非负层号，主要计算意图如下。

- 设原图为 `W × H`，最大 DZI 层号 `M = ceil(log2(max(W,H)))`，DZI 层 `z` 越大越清晰。相对原图的步长为 `s = 2^(M-z)`，层宽高向上取整。
- `x,y` 起初是瓦片列、行。乘展示瓦片边长 `T` 得到 DZI 层像素起点，再乘 `s` 才是原图像素位置。边缘可见宽高需受该层剩余尺寸限制。
- 每个网关再各自选原生层并决定读取尺寸。`TileSizeCalculateDTO.openSlideLevel` 在多个引擎复用，同名字段无法说明 `x,y` 是哪一层的像素。

| 分支 | 实际取图过程 |
| --- | --- |
| OpenSlide | 网关 228–350 按 `M-z` 限制到现有层号区间，取该层实际下采样值 `d`，用 `ceil(readW × s / d)` 算读取宽度。210–218、366–448 以原图起点调用 `readRegion`，必要时补白、转 RGB、编码 |
| SqraySlide | 网关 868–1034 做 4 像素对齐，以 `2^l × 1.5` 阈值选层，按二次幂换到该层坐标。358–475 读取 BGRA、转换 RGB、尝试裁边和 JPEG 编码，失败可走 482–619 的多瓦片拼接。275–349 再解码、缩放到白底方形画布并编码 |
| CSP | 网关 219–265、495–611 复用了 OpenSlide 风格的计算。381–385 把起点转给 `readTiles`，621–694 再构造 `CspImageInfo`，用倍率调用 `CspReadImg`，复制数据后解码。`readAllTiles` 是另一方法，普通 DZI 请求没有走全量遍历 |

### 3.3 缓存存的是什么

`cache/CacheMemoryRepository.java` 54–56 对路径、层号、列、行拼接值取摘要。缓存对象是**最终编码的瓦片字节**，与 Sqray 网关内的原生对象表互相独立。

| 实现 | 行为 |
| --- | --- |
| `cache/caffeine/CaffeineCacheMemoryRepository.java` 65–147 | 默认方案。按写入时间过期，按条数限制，达到阈值可缩容。可选读写防御性复制，默认关闭 |
| `cache/memory/InMemoryCacheMemoryRepository.java` 65–188 | 锁保护的 FIFO 和过期清理。写入时扫描过期项，直接保存和返回数组引用 |
| `cache/custom/CustomCacheMemoryRepository.java` 23–35 | 调用外部 `CustomCacheMemoryGateway`。传给名为 `filePath` 的形参的已经是合成键，另传层、列、行 |

默认过期时间 10 分钟，最大 150000 条，触发和保留系数分别为 0.75、0.6。条数无法直接换算为稳定的内存上限。`clearAllCache` 清的是瓦片，不能代替原生句柄关闭。

## 4. 两组可以复算的偏差

**非二倍金字塔。** 假设原图 `4096 × 4096`，原生层下采样为 `[1,4,16]`，请求 `z=11, x=1, y=0, T=256`。此时 `M=12`、`s=2`，期望覆盖原图横向 `[512,1024)`，输出宽 256。OpenSlide 网关选中原生第 1 层，读宽 `ceil(256 × 2 / 4) = 128`。普通内部瓦片在编码前没有恢复到 256 的步骤。此例说明选层、读入尺寸和输出尺寸需要独立表达。

**CSP 发生两次坐标换算。** 设原图宽 100000、扫描倍率 40、原生和展示瓦片边长均为 256。最高 DZI 层第 1 列的 0 层起点为 256。`createBufferedImage` 将其传给 `readTiles` 后，`tile.x = 256 × 256 = 65536`。该方法又先算出 `imageWidth = ceil(100000 / 40) = 2500`，于是 `tile.width = min(256, 2500 - 65536) = -63036`。这个非法入参在调用原生库前就能推导出来，无需假设厂商如何处理负值。

## 5. 遗留问题与处理顺序

下表中代码位置均指上述文件。优先级依据错误区域、资源失控及排障影响评估，未做线上故障统计。

| 编号 | 触发条件与源码证据 | 后果与建议 |
| --- | --- | --- |
| P1 | OpenSlide 网关 42–46 每次 `new OpenSlide(file)`。仓库 JAR 的公开接口确认它实现 `Closeable`，文件级实现未见配对关闭。Sqray 网关 50–164 将对象放进静态表，命中累加引用，未见成功后的归还、淘汰和锁移除 | 多文件长时访问存在句柄和表项累积风险。让一次打开返回明确可关闭的会话，复用与否由独立租约管理 |
| P2 | Sqray 网关 101–123 在层数无效时先关闭再抛出，外层校验捕获又关闭。CSP 网关 64–136 查表但打开成功直接返回，未见入表或调用 `DestroyCspReader`。663 和 693 在同一读失败路径两次调用 `CspDestroyImage` | 正常关闭不足与异常重复释放并存。将每个资源的释放收敛到唯一所有者，注入失败并计数，原生库是否容忍重复释放待核验 |
| P3 | `sdk/cspslide/jna/CspslideLibrary.java` 48–82 记录了关联图的释放责任。网关 431–478 成功后直接复制返回，未见相应释放 | 关联图缓冲区与 reader 生命周期不同。按厂商约定在复制后单独释放，覆盖异常路径 |
| P4 | 第 4 节两例。CSP 网关 202–214 把逐层扫描倍率放入 `levelDownsamples`，591–596 当作下采样因子使用。Sqray 315–316 混用原图宽高与 DZI 层偏移，446 和 319–336 还有内容裁边与二次编码 | 可能出现错位、边缘伸缩、接缝和质量损失。把光学倍率、原生层比例、区域和输出网格分开，禁止瓦片按内容自动裁边 |
| P5 | `AbstractParsingslice` 40 读取配置重叠量，三个网关 235、871、496 均写死 0。CSP 230 固定 256，XML 模板默认固定 `jpg`。坐标乘法和移位大量使用 `int` | 修改瓦片尺寸、重叠量或编码后，描述可能与实际图不匹配。描述和取图应共享同一份不可变配置，并检查负层号、越界和溢出 |
| P6 | OpenSlide 54–55 直接解析倍率和 MPP 字符串。读取失败有时抛异常，有时转为 `ImgByteUtils.java` 34–45 生成的灰色 JPEG。服务 120–122 只判断字节非空 | 缺少可选属性可能阻断有效读片，错误图可能进入成功缓存。区分未知属性、关联图缺失、坏文件和解码失败，只有成功像素允许缓存 |
| P7 | `ParsingsliceAutoConfiguration` 64–87 的条件写作 `qrayslide`，属性及路由用 `sqrayslide`。`CspslideLibraryInit.java` 26–38、62–85 捕获并记录异常，测试分支中 `result` 固定为真 | 路由关掉后仍可能尝试加载库，Bean 存在也不能代表库可用。统一启用状态并报告实际探测结果 |
| P8 | 缓存键缺源版本、配置和渲染参数，且可共享可变数组。缓存未命中后的打开、解码和写入分开执行。Sqray 的部分操作以库实例为同步对象 | 同路径换片可能命中旧图，并发冷请求可能重复解码，不同文件也可能串行。按版本和渲染参数隔离，按字节限额，对同键合并加载，并单独核验厂商线程安全性 |

## 6. 复用边界与验证

建议保留路径便捷方法、按需读取关联图的语义、厂商接口映射和可替换缓存的思路。迁移时优先用合成网格验证第 4 节，随后验证每次成功打开、失败打开、读取异常和重复关闭的资源计数。测试目录的 `Demo`、`OpenslideSdkTest`、`SqrayslideTest`、`CspTest`、`TronTest` 主要是 `main` 入口，不能据此认定跨格式一致性已通过自动化测试。

下一步的接口、几何规则和插件验收见 [新 SDK 设计](new.md)。其中的多通道和焦平面是扩展建议。虽然随库头文件 `native-libs/sqrayslide/linux_amd/include/sqrayslideservice.h` 357、401、455 声明了相关函数，当前公共 `Parsingslice` 接口没有暴露这些请求维度。
