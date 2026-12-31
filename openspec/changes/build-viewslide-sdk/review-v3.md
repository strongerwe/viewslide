# Sqray 明场调色复审 · 2027-01-01

**6.3 已有实验实现和一次单样本本地对照，仍未通过正式验收。** 本轮在 `6244b1b` 上的本地工作区进行，沿用 [6.1 与 6.2 的环境及限制](review-v2.md)。现有 SDPC 只允许本地试读，未作为授权脱敏样本。5.2、6.2、6.3 保持开放。

## 适配决策与回归

| 编号与场景 | 核对结果 | 调整和验证 |
| --- | --- | --- |
| V06 · AC-16、22、25 | parsingslice `d6e6d1e` 的 `SqrayslideLibrary.java` 第 312 行包含风格，wsi `04453d9` 的 `SqraySlideLibrary.java` 第 597 行只传开关。旧服务另有软件校正 | 对照 Linux ARM 包的 `sqrayslideservice.h` 第 301 行、`sqray_base.h` 第 74–77 行与服务库导出。[SqrayLibrary](../../../viewslide-provider/viewslide-sqray/src/main/java/io/github/strongerwe/viewslide/sqray/SqrayLibrary.java) 只在显式启用后绑定句柄、单字节 bool、32 位枚举三参接口，限定同一套 14 个库及配套 `3d.bin`。未尝试两参调用 |
| V07 · AC-18、19、27 | 校正函数返回 void，无公开状态回读。仅检查 Java 标志无法发现设置或复位被忽略 | [SqrayColor](../../../viewslide-provider/viewslide-sqray/src/main/java/io/github/strongerwe/viewslide/sqray/SqrayColor.java) 保存本片中心 8 × 8 的三种快照，两个风格均可辨别且复位一致才启用。每次执行核对原图、设置与复位。沿用核心会话串行和失败隔离。不同句柄对照未见串色，进程级状态故障仍只有合成证据 |
| V08 · AC-07、17、25、26 | 厂商风格、通用 gamma 和独立颜色表缺少等价依据 | 只声明 `TILE`、`REGION` 的 `NATIVE_STATE`。校正在原生 BGRA 读取时生效，随后转 RGB8、公共采样和编码。禁止直接透传、混合调色和静默回退。沿用核心按操作、风格、模式、布局、实现与源身份隔离的缓存 |
| V09 · AC-33 | 复位窗口与尚未交付的 RGB8 同时存活。最初 1 像素测试实际申报 448 字节，少 3 字节 | [SqrayDecoder](../../../viewslide-provider/viewslide-sqray/src/main/java/io/github/strongerwe/viewslide/sqray/SqrayDecoder.java) 对已声明风格的会话预留两种峰值的较大者，1 像素为 451 字节，16 × 16 为 1792 字节。会话固定快照、打开时的探测及厂商内部缓存另计 |
| V10 · AC-13、22、34 | 基础试读通过不能证明调色执行 | [集成对照](../../../viewslide-provider/viewslide-sqray/src/test/java/io/github/strongerwe/viewslide/sqray/SqrayColorReference.java) 通过 `-Dsqray.checkColor=true` 单独启用。保留用途和授权检查，先检查每层独立参考以及每种窗口是否存在可区分的标记。仅绑定基础读取时，基础对照通过，调色入口按预期失败 |

## 合成验证和工程检查

macOS arm64，JDK 25.0.2、Maven 3.9.9，本地离线执行。以下各行存在重复用例，不累加。

- [SqrayColorTest](../../../viewslide-provider/viewslide-sqray/src/test/java/io/github/strongerwe/viewslide/sqray/SqrayColorTest.java) 初始 6 个行为测试全部失败。加入状态核对、资源和预算检查后共 8 项通过。包括同一会话 60 次并发、无效风格与组合在缓存和目标解码前拒绝、未生效的开关、失败后重新解码、复位失败隔离、双失败保留主错和打开回滚。故障由模拟句柄注入。
- `./mvnw -Ptest-sqray,test-openslide,benchmark -Dopenslide.library="$LIBRARY" clean verify` 共 49 项通过。核心 1、测试工具 14、DZI 17、Sqray 15、OpenSlide 合成 TIFF 1、基准模块 1。包含 M4 的状态、缓存、软件采样和独立像素处理测试。未使用 SVS。
- `python3 scripts/check-sqray.py` 共 10 种预期拒绝通过，新增错误调色开关和缺少风格参考两项。全程只用临时占位文件。未向正式验收入口传入试读样本。
- `python3 scripts/check-build.py` 默认 32 项通过，跳过全部、错误断言、零用例均被拒绝。`python3 scripts/check-artifacts.py` 检查默认三个构件，均拒绝模拟厂商文件。
- AC-12、35 采用不含本项目旧坐标的离线仓库。默认 `./mvnw clean install` 和 `./mvnw -f example/pom.xml clean verify` 通过。两步增加 `-Ptest-sqray` 后，SDK 47 项、示例 3 项通过。[example-sqray](../../../example/example-sqray/README.md) 的运行依赖树只有 core、dzi、sqray。
- `openspec validate build-viewslide-sdk --strict` 通过。工作区与确认快照各 7 项摘要一致。任务仍为 30/33。插件与示例 JAR 未包含厂商动态库、颜色资源或切片。
- 8.1、8.2 以 JDK 编译器语法树检查源码、测试、示例和 Java 脚本，共 91 个文件、107 个具名类型、104 个重写、307 个条件或循环块。核心 API、锁和缓存实现无修改。新增诊断不输出切片路径、像素或参考摘要。

## 单份本地试读，排除在验收之外

环境为 Ubuntu 20.04 ARM64 断网非特权容器、JDK 25.0.2、厂商库 `linux-aarch64-f70e14136ed873ce`。库、试片与参考均只读挂载。具体坐标、摘要格式和运行命令见[调色验证](../../../viewslide-provider/viewslide-sqray/README.md#调色验证)。容差预设为 RGB8 每个通道差值 0。

1. 在 SDK 外使用独立 JDK FFM 程序直接调用同一厂商 C 接口，不导入 viewslide。7 层分别取原生整块、跨块区域、展示瓦片对应的区域，共 21 个窗口。原图均与先前独立 JPEG 解码的参考一致。每个窗口两种风格与原图两两可区分，关闭开关后原图恢复。校正开启期间另一个句柄的对应原图也一致。
2. `-Ptrial-sqray -Dsqray.checkColor=true` 保留 28 个基础区域、14 张 PNG 和 1 张 JPEG 尺寸检查。Real 使用 AUTO，Gorgeous 使用 NATIVE。每个风格的 14 个展示区域、7 个 PNG 共计 42 个结果与厂商独立参考一致，逐次复读原图共 42 次一致。执行摘要仅含一次 `NATIVE_STATE`。强制软件风格、软件 gamma、风格叠加 gamma 和未开放的颜色表都被拒绝。
3. 6 个工作线程、2 个会话交错执行原图和两种风格共 24 次，全部与独立参考一致。另一会话以 4 MiB 缓存分别冷读三种 PNG 后重读，首次全部未命中、重读命中 3 次且像素一致。退出时 SDK 记录的活动句柄与在途 BGRA 字节归零。多轮重复试验只列最后一轮。
4. 独立运行示例 JAR，默认原图与两个风格均返回 256 × 256 PNG。原图步骤为空，两种风格均为 `NATIVE_STATE`。示例只核对调用和复读，精确像素结论来自集成对照。

## 独立颜色表与剩余风险

`libsqrayslidebase.so` 导出 `InitColorCollectTable`、`BgraColorCorrect`、`DisposeColorCorrectTable`。单独的断网程序未挂载切片，使用 16 × 16 合成不透明 BGRA、各三项均为 1 的 RGB 和 HSV 数组、3 × 3 单位矩阵、gamma 1 与 1.2、两个风格、关闭并行。创建两张表，分别在 finally 释放一次。4 次转换均返回成功，输入未变，输出不透明且有像素变化。没有独立标定证明参数含义、颜色正确性或与公共 gamma 的等价关系。该路径未并入 SDK。

单个中心窗口可能落在背景区，也不能代表整片。需要授权脱敏 SDPC、独立的元数据和颜色标定、目标平台复测，才能重新评估 6.2、6.3。尚无发布或再分发结论。回退时关闭实验引擎，改回无参提供者或默认服务发现。默认读片不绑定校正函数。
