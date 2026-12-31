# 设计确认记录

## 设计第 2 版 · 2026-12-28 · 首次确认 v1

**已确认采用 `build-viewslide-sdk` 第 2 版作为 Java 25 数字病理切片解析 SDK 的开发基线。** 本次确认针对下表中的 7 份送审材料，共 34 个验收场景。实施与验收情况另行记录。

- **需求来源**　将 parsingslice 与 wsi 的读片经验提炼为独立 SDK，支持按格式扩展，并可在取得 DZI 瓦片或展示区域时使用厂商提供的色彩能力。
- **确认依据**　当前项目对话展示第 2 版、R01–R06 的处理、34 个场景与 7 份材料后，用户直接回复「确认设计」。记录时间为 2026-12-28 14:54（Asia/Shanghai）。
- **版本关系**　第 1 版在 `d7bf51a0232f4b6d81ec92cd41e12242e50f83ed` 中可查，未作为实施基线。第 2 版是第一次正式确认，因此快照目录使用 `baseline/v1/`。送审原文中的“拟议”“待确认”保留以便逐字核对，本记录说明其确认状态。
- **工作区依据**　确认时分支为 `0.0.1-SNAPSHOT`，HEAD 为 `71d461351a10ca1610818c82342d7000968117c3`。该提交提供仓库上下文，7 份修订材料当时均未提交，确认内容以快照为准。

### 确认材料与恢复依据

| 已确认材料 | 原路径（相对仓库根目录） | 基线快照（相对本记录） |
| --- | --- | --- |
| 提案 | [openspec/changes/build-viewslide-sdk/proposal.md](proposal.md) | [快照](baseline/v1/openspec/changes/build-viewslide-sdk/proposal.md) |
| 开发设计、接口契约与调用样例 | [openspec/changes/build-viewslide-sdk/design.md](design.md) | [快照](baseline/v1/openspec/changes/build-viewslide-sdk/design.md) |
| 区域与 DZI 规格（9 项） | [openspec/changes/build-viewslide-sdk/specs/region-dzi/spec.md](specs/region-dzi/spec.md) | [快照](baseline/v1/openspec/changes/build-viewslide-sdk/specs/region-dzi/spec.md) |
| 构建与分发规格（8 项） | [openspec/changes/build-viewslide-sdk/specs/sdk-build/spec.md](specs/sdk-build/spec.md) | [快照](baseline/v1/openspec/changes/build-viewslide-sdk/specs/sdk-build/spec.md) |
| 切片会话规格（7 项） | [openspec/changes/build-viewslide-sdk/specs/slide-session/spec.md](specs/slide-session/spec.md) | [快照](baseline/v1/openspec/changes/build-viewslide-sdk/specs/slide-session/spec.md) |
| 调色与缓存规格（10 项） | [openspec/changes/build-viewslide-sdk/specs/tile-rendering/spec.md](specs/tile-rendering/spec.md) | [快照](baseline/v1/openspec/changes/build-viewslide-sdk/specs/tile-rendering/spec.md) |
| 开发构建计划 | [docs/开发构建计划.md](../../../docs/开发构建计划.md) | [快照](baseline/v1/docs/开发构建计划.md) |

快照按原仓库相对路径保存。单独还原时在上述 HEAD 的独立副本上按原路径覆盖这 7 份文件，原文引用的历史分析与开发规则沿用该提交。首次确认时[文件清单](baseline/v1/SHA256SUMS)的 SHA-256 为 `280a04c7535de456de6f29b743332b3cd90aff3fb8c4de66bbc599fef73ee3dc`。

在仓库根目录分别核对快照和当前材料，两个命令都应有 7 项通过。发现变化时先说明差异及受影响的 AC。涉及范围或契约变化时重新确认，保留此前快照及有效验证记录。

```sh
(cd openspec/changes/build-viewslide-sdk/baseline/v1 && shasum -a 256 -c SHA256SUMS)
shasum -a 256 -c openspec/changes/build-viewslide-sdk/baseline/v1/SHA256SUMS
```

### 已批准的范围与第 1 版差异

保留 AC-01 至 AC-09、AC-11 至 AC-22，新增 AC-23 至 AC-35。原 AC-10 的 KFB 与 Tron 实片及外部进程部分后置，通用性能和资源观察由 AC-20 覆盖。

| 评审项 | 已确认的行为与样例 | 受影响原场景 | 新场景 |
| --- | --- | --- | --- |
| R01 插件接口 | SPI 主版本 1，按提供者 ID 注册。解码器提供元数据、能力、读取窗口及关闭。关联图、原生渲染、压缩块和类型化元数据按能力扩展 | AC-01、06、14、15 | AC-23、24 |
| R02 颜色 | 展示默认 `AUTO`，支持 `NATIVE` 和 `SOFTWARE`。分开声明读时传参、状态设置、厂商像素处理和 Java 处理。公共处理按采样、对比度、亮度、gamma 和量化执行。AC-26 两个软件参考值为 180 和 191 | AC-16 至 AC-19、22 | AC-25、26 |
| R03 缓存 | 跨会话复用必须有可信的隔离域、数据集 ID 和版本。换版报 `SOURCE_CHANGED`。相同版本的红、绿、蓝、红样例应只解码三次 | AC-07 | AC-28、29 |
| R04 几何 | ROI 使用原图半开区间，DZI 先检查索引再计算重叠，边缘保留固定步长。1001 × 769 的第 9 层右下瓦片在重叠 0 和 1 时分别为 245 × 129 和 246 × 130 | AC-02 至 AC-05、08、09 | AC-30、31 |
| R05 资源 | 超时只结束调用方等待，释放须等原生调用退出。恢复失败按句柄或进程作用域隔离。厂商坐标超出范围时禁止截断 | AC-06、09、18、20 | AC-27、32、33 |
| R06 工程 | JDK 25、Maven Wrapper 3.9.9、核心与 DZI 和测试工具独立构件。默认构建不得全跳过。独立消费验证依赖与打包边界 | AC-11 至 AC-13、20 至 22 | AC-34、35 |

`SlideEngine.inspect` 自行关闭，`open` 返回由调用方关闭的会话。`SlideSession.readRegion` 返回无本次展示调色的 `PixelBuffer`。`DziRenderer.describe` 生成描述，`readTile` 返回 `EncodedImage`，`renderRegion` 返回 `RenderedRegion`。两种展示结果通过 `summary()` 报告执行路径。完整签名、数值范围、异常语义和样例以设计快照及四份规格为准。

### 未验证项与交付边界

- 尚未运行 SDK 构建、合成读片、性能或真实切片测试。M1 仍需锁定编译及测试组件版本并验证工具链。34 项均为待验证预期。
- 首批试接 OpenSlide/SVS 和 Sqray/SDPC，可先交付纯 Java 核心预览。绑定版本、ABI、平台、原生库、样本授权、独立参考与像素容差逐组合核实。基础读片与原生调色分开验收，不随包分发厂商库。
- 不能安全恢复的共享状态路径禁用。不可中断调用会延长关闭等待，首版不承诺强制终止。暂不引入全局句柄池、HTTP 服务和业务存储。
