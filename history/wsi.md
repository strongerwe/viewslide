# wsi 阅片服务的解析架构与数据流程

[对照 parsingslice SDK](parsingslice.md) · [查看 Java 25 SDK 设计建议](new.md)

`wsi` 在上传和阅片两条流程中使用切片解析。**上传时**提取层信息、关联图并保存识别结果，**阅片时**把切片标识和 DZI 请求转换为像素区域，再调色、编码、缓存和响应。可复用的基础在 `SlideReader` 及其下层，但部分几何逻辑仍在应用服务，部分类型和错误语义又依赖 HTTP 输出。单独搬走 `sdk/` 目录无法得到独立 SDK。

## 1. 版本与分层

2026-12-28 静态核对 `wsi` 的 `dev` 分支，基准提交 `04453d9`（2026-12-24）。检查范围包括根及模块 POM、配置导入、控制器、上传合并、文件定位、领域接口、7 个 Reader、厂商服务、DCM 提取策略、测试和部署文件，并与 `README.md`、`docs/wsi-交接文档.md`、`docs/切片浏览缓存机制说明-dhc.md` 对照。未运行后端、原生库、外部提取器或真实切片。以下格式表按代码路径归类，不代表通过实片验证。

| 时间及提交 | 可追溯的变化 |
| --- | --- |
| 2026-05，`4d5e5f5`、`6f34b62`、`e54f73d` | 调整 SDK 结构、SDPC 锁和缓存开关 |
| 2026-06 至 08，`47d7043`、`4744b5f`、`21d0d5a`、`3e78e3d` | 接入 DICOM、后端截图，描述接口增加 JSON 导航图，迭代旋转截图 |
| 2026-09 至 10，`192baa4`、`e37b09f`、`8604cd4`、`ce31d39`、`4c769fc` | 调整瓦片大小、KFB、MRXS、CSP 与优云读取逻辑 |

下文按模块定位。以 `wsi-app` 为例，`app/slice/SlideUnifyReadService.java` 位于 `wsi-app/src/main/java/com/mt91360/wsi/` 下，其余 Java 模块按相同规则展开。Reader 的同行 Service 在对应引擎目录的 `service/` 下。

| 模块 | 与解析直接相关的入口和职责 |
| --- | --- |
| `wsi-start` | `src/main/resources/application.yaml` 及导入文件决定本地库、缓存、格式策略和默认颜色 |
| `wsi-client` | `client/slice/SlideDziControllerI.java` 28–75 声明 JSON、瓦片、导出与截图接口。`client/constants/SlideCommonConstants.java`、`client/utils/TileBuildUtils.java` 提供常量、错误图和编码工具 |
| `wsi-adapter` | `adapter/slice/SlideDziController.java` 84–178、216–287 处理响应缓存、条件请求、HTTP 状态和后备瓦片 |
| `wsi-app` | `app/upload/chunk/ChunkMergeService.java` 编排入库。`app/slice/FilePathService.java` 解析路径，`SlideUnifyReadService.java` 协调 Reader，`impl/SlideDziServiceImpl.java` 计算坐标、截图和调色 |
| `wsi-domain` | `domain/reader/SlideReader.java` 21–249 定义读片契约，`reader/context/` 和 `slice/bo/` 承载打开对象、请求几何、解析数据、层信息和响应数据 |
| `wsi-infrastructure` | `infrastructure/pattern/factory/reader/` 路由，`sdk/` 实现不同库，`pattern/factory/dcm/` 按厂商分派，`config/CaffeineConfig.java` 配缓存，`slice/gateway/` 负责持久化 |

根 POM 的编译目标是 Java 25。`wsi-infrastructure/pom.xml` 18–19、60–104 以 `systemPath` 引入 OpenSlide Java 0.13.0，另用 JNA 5.13.0、Caffeine 3.1.8。dcm4che 依赖条目实际写的是 5.30.0，虽有 `dcm.core.version` 属性 5.34.0，不能用该属性代替依赖条目。这里的版本仅记录历史。

## 2. Reader 是如何选中的

```mermaid
flowchart TD
    A["路径或目录"] --> B["SlideReaderFactory.getStrategy"]
    B --> C["提取扩展名或识别目录"]
    C --> D["ConfigurableFileTypeStrategy"]
    E["application-slide-file.yaml 中的 fileTypes"] --> F["FileTypeConfigLoader"]
    F --> D
    D --> G["按名称选一个 SlideReader Bean"]
    G --> H{"requireFormatCheck"}
    H -->|关闭| I["open"]
    H -->|开启| J{"supportsFormat"}
    J -->|通过| I
    J -->|拒绝| K["报告不支持"]
    I --> L["getSlideInfo 与后续读图"]
    L -->|DCM| M["按 Manufacturer 选择 DcmRegionExtractor"]
```

1. `application.yaml` 3–15 的快照导入 `application-slide-local.yaml` 和 `application-slide-file.yaml`。`config/FileTypeConfigLoader.java` 19–46 绑定顶层 `fileTypes`，`ConfigurableFileTypeStrategy.java` 40–68 缓存扩展名策略。交接文档写的 `slide.format-mapping` 在 `SlideParserConfig.java` 69–88、337–365 有声明和日志，当前选取 Reader 的主链使用前者。
2. `SlideReaderFactory.java` 53–76、95–151 对目录先找直接子项 `.dcm`，再找 `.mrxs`，目录内匹配使用区分大小写的 `endsWith`。普通文件取末尾后缀转小写。未知后缀回到 `default` 配置，当前指向 OpenSlide。
3. `ConfigurableFileTypeStrategy.java` 95–169 同时提供颜色参数、名称映射与可选格式检查。按名称选出一个 Bean 后才调用 `supportsFormat`，检查失败不会遍历其他 Reader。`requireFormatCheck=true` 也不必然意味着检查文件内容，例如 Tron 主要看普通文件和扩展名。
4. `SlideUnifyReadService.findSupportingReader`（350–410）按路径选 Reader、打开、取元数据，元数据失败时尝试关闭。成功后在 `SlideContextWrapper` 内传递 `Object slide`、`readerName` 和 `SlideParseInfoBo`。取瓦片时再按名称找 Reader，编译器无法核对原生对象与 Reader 是否成对。

### 配置与实现矩阵

下表对应 `application-slide-file.yaml` 1–217。`default` 只表示尝试。README 列出的 `vms/vmu/svslide/isyntax` 等没有各自独立的策略条目。

| 配置键与格式检查 | 实现与关键行 | 区域读取与限制 |
| --- | --- | --- |
| `default, svs, tif, tiff, bif, ndpi, mrxs, scn`，关 | `sdk/openslide/OpenSlideReader.java` 101–236、272–316、391–473、525–651 | 目录取首个匹配的 MRXS 主文件。检测厂商后 `new OpenSlide`，按层号差选层，用真实的 `getLevelDownsample` 算读宽高，再 `readRegion`。图像超过瓦片边长才进入该段缩放分支 |
| `sdpc`，开 | `sdk/sqrayslide/SqraySlideReader.java` 175–216、377–398、421–544，`SqraySlideService.java` 605–755、774–808、992–1099 | 从厂商读瓦片尺寸。把原生缩放值取倒数，比较前两层比值，在 2 倍和约 4 倍的规则间选择。区域锁内读 BGRA，可经 ICC 处理，随后尝试裁边。4 倍分支将每两个 DZI 层映射到一个原生层 |
| `csp`，开 | `sdk/kfbioslide/KfbioSlideReader.java` 303–410，`KfbioSlideService.java` 424–523、549–550、621–711 | `GetCspReader` 打开。按 DZI 步长换层，`CspReadImg` 用 `scanRatio / 2^level` 请求区域，复制后解码。`getTileJpeg` 底层返回 `null`，普通 DZI 走 `getRegionImage` |
| `kfb`，开 | `sdk/kfbslide/KfbSlideReader.java` 315–410，`KfbSlideService.java` 607–631、702–803 | 与 CSP 是两套库。`kfbslide_get_level_dimensions` 取尺寸，`kfbslide_get_image_roi_stream` 取 ROI，复制后通过另一库的 `DeleteImageDataFunc` 释放。直接瓦片方法也为空实现，区域方法额外写盘 |
| `tmap`，开 | `sdk/uyunsdk/UyunSdkReader.java` 160–205、400–465，`UyunSdkService.java` 145–203、513–562 | 通过 `OpenTmapFile` 打开，按扫描倍率与层号求比例，先问 `GetImageSize` 再调 `GetCropImageData`，组装 BGR 图并编码。Reader 后续又解码缩放，按路径计数的关闭逻辑有风险 |
| `tron`，开 | `sdk/tronsdk/TronSdkReader.java` 56–125、240–260、401–417，`TronSdkImageExtractor.java` 35–37、865–930 | `open` 返回路径字符串，进程调用 `tron_image_extractor` 并通过临时文件取图。`extractTile` 仍标有 TODO，直接转区域调用，截图复用它。DZI 层号与外部工具 LOD 的对应关系待验证 |
| `dcm`，开 | `sdk/dcmslide/DcmSlideReader.java` 86–196、320–395、523–579 | 当前主路径要求目录，按约定文件名组层，结合 dcm4che 读取头部，按厂商选提取策略。`getTileJpeg` 返回空数组，`extractTile` 另走区域提取，详见第 4 节 |

## 3. 两条业务流程

### 3.1 上传后解析与入库

```text
单文件合并到临时文件 ────┐
                         ├─ buildAndStorePreviewImages → getSliceParseInfo
目录恢复相对布局并选入口 ─┘                             │
                         ┌──────────────────────────────┘
                         ↓
         open → getSlideInfo → 逐层 getLevelInfo → 关联图和可选识别
                         ↓                         finally 关闭
          预览图存储 → 保存文件及切片记录 → 单独保存解析信息 → 推送结果
```

- `ChunkMergeService.java` 184–245、617–774、863–887 区分单文件与目录。MRXS 选主文件并保留伴随目录，DCM 传目录根。`buildAndStorePreviewImages`（504–521）把本地入口和是否识别标签的决策交给统一服务，再分别保存缩略、标签及宏观图。
- `SlideUnifyReadService.java` 187–241、255–312 依次获取基础属性、层表和三类图。识别开关决定是否调用 `LabelRecognitionService`，关闭识别仍会读取标签图。缺图一般替换为 1 × 1 JPEG。打开、读取等步骤在 `try` 内失败时会返回空 BO，`finally` 尝试关闭。选 Reader 位于 `try` 之前，关闭本身也可能抛错，因此失败表现不完全一致。
- `ChunkMergeService` 227–235、268–299、765–774 更新切片实体，再单独保存层表、层数、像素宽高和物理间距。像素尺寸用 `Math.toIntExact` 转换，解析表保存异常被记录并忽略。文件上传成功状态不能单独证明元数据完整可读。

### 3.2 在线描述、瓦片和截图

| 步骤 | 真实调用与数据变化 |
| --- | --- |
| 描述 | `GET /dzi/{identifier}.dzi` 在本接口返回 JSON。控制器 84–106 先查描述缓存。`SlideDziServiceImpl` 136–153、263–310 按标识与合作方定位文件，`getDziDimension` 交给 Reader 返回宽高、瓦片尺寸、导航图，服务填重叠量 0 |
| 瓦片命中 | `GET /dzi/{identifier}_files/{level}/{x}_{y}.jpg` 在控制器 129–163 查 `tileRespnseCache`。命中时比较 `If-None-Match`，匹配返回 304，否则返回缓存字节。未命中才进入服务 |
| 选择颜色与路径 | 服务 163–204、321–352、390–430 用请求参数或文件类型默认颜色。瓦片路径按 `identifier` 查路径缓存，未命中按实体 ID 查询。`FilePathService.java` 43–133 处理已有绝对路径、拼接本地目录或将显式对象存储 URI 下载到本地 |
| 打开与几何 | 服务 640–879 调用 `openFile` 获取对象及切片信息，取瓦片宽高中较小值。由原图最大边算 DZI 最大层，按 `2^(最大层-请求层)` 计算层尺寸、瓦片范围及原图窗口。对 SDPC 单独处理边界，缓存坐标，填充 `TileExtractionContext` |
| 取图与输出 | 统一服务 72–81 按名字调用 `extractTile`，正常返回后关闭。各 Reader 内部仍会重新选层或算边界。服务 483–538 对非默认颜色解码、调色并重新编码，失败可能回到原图。控制器 153–163、266–287 构造 ETag 和 JPEG 响应 |
| 截图与导出 | 服务 440–475、930–1057 将四角变成轴对齐包围盒及交集，`extractShotTile` 后按旋转情况补边或透视变换。导出 208–246 另选导出层，按移位估算层尺寸后调用 `getRegionJpeg` |

`SlideDziServiceImpl` 在普通瓦片和截图两种场景中赋予同一上下文不同的含义。普通请求 870–876 的 `x/y` 是瓦片序号，`srcX/srcY` 已经映射到原图。截图 994–1023 的 `x/y` 与 `srcX/srcY` 填包围盒起点，宽高用裁剪后的交集。`OpenSlideReader` 425–427 与 480–481 分别直接使用和再次乘以步长。若截图越过左上边界，还需区分负的请求起点与实际读取起点。新接口应分开表示这几种量。

## 4. DICOM 目录为何需要单独验收

`DcmSlideReader` 62、86–196 先枚举目录中的小写 `.dcm` 文件，检查非空及首个文件头的传输语法。打开时按 `_Label`、`_Overview`、`_Thumbnail` 分出关联图，用 `_Layer数字.dcm` 识别层文件并按编号升序排序。它将第一层当最高分辨率层，读总像素矩阵、帧宽高、帧数、厂商、扫描参数等。第一层号和厂商文件命名是当前实现假设。

`pattern/factory/dcm/DcmRegionExtractorFactory.java` 27–72 以厂商信息匹配策略，无匹配时使用默认实现。**每个策略都要单独验证能否返回指定位置的区域。**

| 策略 | `extractRegion` 在当前快照中的行为 |
| --- | --- |
| `impl/ShengqiangDcmRegionExtractor.java` 80–170、179–230 | 打开选中层文件，按 `2^level` 换算坐标，使用 Sqray 库读 BGRA，再转图和裁边。有实际区域调用。参数错误或原生读取失败提前返回时可能绕过末尾关闭 |
| `impl/LeicaDcmRegionExtractor.java` 56–108 | 从所选层文件尝试读取第 0 帧，未利用请求矩形定位帧并裁剪。三类关联图方法返回空数组 |
| `impl/AnbipingDcmRegionExtractor.java` 51–94 | 主体解码代码被注释，区域返回 `null`，关联图返回空数组 |
| `impl/DefaultDcmRegionExtractor.java` 42–112 | 优先读片段列表索引 1 或原始像素字节，出现异常才尝试 ImageIO 第 0 帧。未按区域选帧或拼接。后面另有 `getRegionJpeg`，此调用链进入的是 `extractRegion` |

还有一个可以从源码逐步复算的层表问题。假设目录正确识别了 3 层。

1. `DcmSlideReader.parseLayer` 566–579 仅设置文件和层号，逐层读属性的代码已注释。`open` 177–193 单独填充首层，其余层的尺寸字段可能保持 0。
2. `getLevelInfo` 320–333 接受 `0 ≤ level < 3`，实际访问 `layers.get(level - 1)`。传 0 会访问下标 -1，传 1 又会取到首层。
3. `SlideUnifyReadService.buildLevelInfoJson` 255–291 捕获单层异常后继续，用原始层号决定是否追加逗号。第 0 层失败、第 1 层成功时会形成以 `[,` 开头的无效 JSON。超过 990 字符停止追加，最终超过 1000 字符还会截字符串。

因此验收至少要分别检查层表可解析性、层级真实性和跨帧区域位置。仅检查状态码、图像非空或层数大于零都可能漏掉错误。

## 5. 缓存与资源所有权

`config/CaffeineConfig.java` 103–195 和 `application-slide-local.yaml` 4–12 的快照配置如下。Caffeine 条目写入后 20 分钟、访问后 10 分钟过期，先满足的条件生效。部署覆盖值需另查。

| 对象 | 快照上限 | 路径与注意事项 |
| --- | --- | --- |
| `slicePathCache` | 2000 条 | 标识到本地路径。服务 96–118 启动时先 `list()`，随后最多取前 1000 条尝试预热 |
| `tileRespnseCache` | 3000 条 | 这里沿用源码拼写。存 JPEG 和 ETag。控制器 144–161 先读，开关控制写入 |
| `tileCoordinatesCache` | 3000 条 | 路径、层、列、行到坐标。Reader 还可能再维护边界缓存，例如 `UyunSdkReader` 75–77、421–431 的普通并发 Map |
| `tileInfoCache` | 1000 条 | Sqray、KFB、CSP 服务按 `slide_info_` 加路径缓存字段 Map，见各 Service 的 613–625、496–508、432–444 行 |
| `tileParserCache` | 20 条 | 创建了带 OpenSlide 移除关闭回调的 Bean。核对当前生产调用未发现 Reader 的存取，`OpenSlideReader.open` 203 仍直接新建实例，构造器也未配置 `softValues`。不能照交接文档将它计为已生效的句柄复用 |
| `dziInfoCache` | 未见上限或 TTL | 控制器 70、88–102 的静态并发 Map，值含导航图。键含合作方和颜色，服务生成描述时只收到标识和合作方 |

文件路径还有一层独立缓存。`FilePathService` 101–130 从对象 URI 取 `versionId`，下载时传给存储接口，本地目标却仅按桶和对象路径生成。已有非空文件会提前返回。相同对象键切换版本时可能复用旧内容。上传流程也会存普通路径或目录前缀，不能假定所有路径都会触发对象下载，更不能假定下载单个对象能恢复整套 MRXS 或 DCM。

## 6. 优先处理的风险

| 编号 | 代码证据及触发方式 | 影响与改造建议 |
| --- | --- | --- |
| W1 | 第 4 节的层索引、片段和第 0 帧读取。不同坐标可能走相同帧 | 优先防止返回错误位置的组织图。按文件集、层、帧位置及通道建立索引，缺少足够信息时明确拒绝区域读 |
| W2 | 普通瓦片在服务 658 打开，越界等分支 760–814 可直接返回。统一服务 72–98、135–177 的部分方法在成功后才关闭，`getLevelInfo` 直接返回未关闭。`OpenSlideReader` 198–201 的获取许可代码已注释，238–262 仍释放 | 越界、解码抛错或并发时可积累句柄，配置的许可数不能约束该路径。让取得会话的一层用统一作用域关闭，成功获得许可后才归还 |
| W3 | `UyunSdkService` 145–203 每次打开调用 `OpenTmapFile`，关闭时按路径计数，大于 1 直接返回。`KfbioSlideService` 352–421 复制三类关联图后未见 `CspDestroyImage`，对应 JNA 约定见 `jna/KfbioSlideLibrary.java` 222–250 | 两次打开若产生不同句柄，先关闭的句柄可能漏掉。区分路径、句柄和图像缓冲区，逐个资源验证释放次数 |
| W4 | `KfbSlideService.getRegionImage` 795–803 在返回前调用 `ImageFileCreateTools.saveBufferedImage`，工具 68–85 建目录并写 JPEG，文件名主要取层与坐标 | 读图会尝试产生额外文件，可能覆盖、残留敏感图像或增加磁盘压力。取消默认落盘，调试导出应由调用方显式开启并限制目录及保留时间 |
| W5 | 服务 648–675、881–894 可把失败转换为非空错误图。控制器 153–163 会缓存非空结果，216–247 在结果为空时直接返回并缓存父层整张瓦片 | 故障可能显示成正常背景。父瓦片覆盖四个子区域，未截取对应象限就代用会改变视野。例如子列行 `(3,2)` 对应父 `(1,1)` 的右上部分。失败和替代响应应与成功缓存隔离 |
| W6 | 应用服务与 Reader 重算坐标。CSP、TMAP、DCM 的部分实现固定 256，描述可来自配置或其他元数据。OpenSlide 430–435 每瓦片遍历全部层，Sqray 以首两层推断整座金字塔，多个 Service 还按内容裁边 | 非二倍、非等比、稀疏层或非默认瓦片尺寸可能出现接缝。一次打开建立不可变层表，统一计算输出网格，厂商层只转换底层要求的单位 |
| W7 | `sdk/kfbioslide/model/CspConfig.java` 21–27 的宽高是 `int`，`KfbioSlideService` 509–512 用整数相除存入 `Map<String,Object>`，Reader 309–320 用 `(long)` 直接取值 | 正常装箱为 `Integer`，直接按 `Long` 拆箱会失败。统一结构化层对象，并校验维度、单位和上下界。层表存储应整体序列化，禁止字符串截断 |
| W8 | 控制器 250–270 用两位小数拼颜色键，默认瓦片键不含源版本及默认色彩配置版本。`FilePathService` 114–130 直接复制到最终文件。`TronSdkImageExtractor` 884–899 在带超时等待前同步读子进程输出到 EOF | 调色参数可能共键，换片可能返回旧结果，并发下载可能读到部分文件，进程阻塞时可能到不了超时检查。版本化缓存、原子发布文件集、异步限量消费子进程输出并覆盖整体超时 |

## 7. 部署与验证边界

- `sdk/openslide/init/OpenSlideLibraryInitializer.java` 24–38 设路径并加载库。Sqray、CSP、KFB 通过各自初始化器和 JNA Holder 管理。`DcmSlideLibraryInitializer.java` 27–36 的加载语句已注释，另有 `app/config/OpenCvLibraryInitializer.java` 25–46 调用 `loadShared`。Tron 依赖外部进程。注册了 Reader、启用了配置、库加载成功和可正确读片需要分别记录。
- `Dockerfile` 24–26 复制 OpenSlide、Sqray、Uyun。当前仓库 `native-libs/` 中有 CSP、DCM、KFB、OpenSlide、Tron、Uyun，未见对应 Sqray 目录。若仅用本快照作构建上下文，需要补齐来源并核对其他库及外部程序的部署。未验证实际镜像或外部挂载。
- `wsi-app/src/test/` 下的 `SlideUnifyReadServiceTest.java` 104–180 等用模拟 Reader 检查关联图、识别、层信息与异常。根 POM 的 Surefire 配置默认跳过测试。现有测试可提供调用场景，无法代替多厂商真实 ROI、并发关闭、内存及像素比对。工作区未跟踪的适配层测试目录及上传状态实现草稿不作为已交付的解析能力依据。

建议先迁移独立 Reader 的基础属性和原始区域读取，再把两个应用场景一起接到 [统一的会话及渲染契约](new.md)。数据库、合作方逻辑、路径落地、标签识别、HTTP 缓存和截图业务继续由服务负责。
