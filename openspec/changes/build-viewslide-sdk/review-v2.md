# Sqray 只读插件复审

2026-12-31 · `build-viewslide-sdk` · [确认版](design-confirmation.md) · [首轮记录](review.md) · [任务清单](tasks.md)

**6.1 的 ABI 核对和工程检查通过。6.2、6.3、AC-22 仍开放。** 本地试读样本仅限只读试验，未用于正式验收。5.2 的 SVS 条件没有变化。保留首轮 AC 对照表和 R01–R06、V02 的历史结论，本次只更新下列差异。没有发布插件。

## 差异与复核条件

本轮依据 `71d4613` 之上的本地工作区。确认清单 SHA-256 与记录一致，快照、工作区各 7 项通过。macOS arm64 和离线 Ubuntu 20.04 ARM64 容器均使用 JDK 25.0.2 与 Maven 3.9.9。CI 新增合成检查，未运行远程流水线。

| 问题 | 本轮处理 | 证据和限制 |
| --- | --- | --- |
| V02 · 库与签名 | [SqrayLibrary](../../../viewslide-provider/viewslide-sqray/src/main/java/io/github/strongerwe/viewslide/sqray/SqrayLibrary.java) 对照历史 parsingslice `d6e6d1e` 的 Linux ARM 头文件、导出和动态链接结果。选用 JDK 25 FFM，未引入候选 JNA。平台、14 个文件摘要和依赖搜索路径通过后再解析全部只读函数 | [运行条件与版本](../../../viewslide-provider/viewslide-sqray/README.md)。服务标识 `linux-aarch64-f70e14136ed873ce`。C 指针、32 位坐标和枚举、布尔返回、单精度物镜倍率与双精度 MPP 分别绑定。未绑定校正、风格、颜色表接口。库授权及再分发不在本次结论内 |
| V03 · 可选插件误判 | [SqraySlideProvider](../../../viewslide-provider/viewslide-sqray/src/main/java/io/github/strongerwe/viewslide/sqray/SqraySlideProvider.java) 限定当前变体的文件头和正尺寸。缺依赖、未知摘要在装载前拒绝 | 初测仅看 SQ 与尺寸的探针误认相近前缀。修正后 SqrayProviderTest 覆盖改后缀、相近前缀、残缺、错误平台、缺件和未知库。相同引擎内 Sqray 不可用后 GRID 仍可打开、释放 |
| V04 · 在途字节 | [SlideDecoder](../../../viewslide-core/src/main/java/io/github/strongerwe/viewslide/spi/SlideDecoder.java) 新增可选默认方法 `decodePeakBytes`。[RegionPlan](../../../viewslide-core/src/main/java/io/github/strongerwe/viewslide/api/RegionPlan.java) 取插件峰值和通用预算的较大值 | 100 × 100 缩至一个像素时，旧估算 60,012 字节，BGRA 和 RGB 同时存活需 70,000 字节。RegionTest 复现后验证预算 69,999 时零读取，70,000 时成功，退出预算归零。默认方法返回 0，已有实现无须修改 |
| V05 · 试读与验收分离 | [根 POM](../../../pom.xml) 聚合[插件父 POM](../../../viewslide-provider/pom.xml)，由父 POM 和 [Sqray 模块](../../../viewslide-provider/viewslide-sqray/pom.xml) 分开选择合成、试读及验收，按指定集成类核对实际报告 | [拒绝检查脚本](../../../scripts/check-sqray.py) 在隔离副本只用空文件和声明，验证不能用普通单测、试读报告或不完整声明代替验收 |

## 工程验证

命令从根目录运行，使用本地缓存离线重跑。测试数按 Maven 各模块汇总，重复读取同一报告的检查不重复计数。

| 场景 | 命令或方法 | 实测 |
| --- | --- | --- |
| AC-01、06、11、13、33 | `./mvnw -Ptest-sqray clean verify` | 默认 32 项加 Sqray 合成 7 项，全部通过。SqrayWindowTest 检查倒数比例、右下补白、非法层、BGRA 顺序、透明像素拒绝、32 位上界和容量。原生坐标 2147483648 在窄化前拒绝 |
| AC-13、34 | `python3 scripts/check-sqray.py` 逐项运行 `./mvnw -Pverify-sqray clean verify` | 缺库、缺样本、缺参考、改写集成类、仅执行普通单测、试读用途、缺授权、未脱敏共 8 种情况均明确失败。未对任何真实样本运行正式验收 |
| AC-13、21 | `./mvnw -Ptest-sqray,test-openslide -Dopenslide.library="$LIBRARY" clean verify` | macOS 合计 40 项通过。OpenSlide 4.0.0 与 Java 0.13.0 仅读合成小端 TIFF。两插件在各自 Maven 测试模块运行 |
| AC-11、12、34、35 | 撤下插件后运行 `./mvnw clean verify`、`python3 scripts/check-build.py`、`python3 scripts/check-artifacts.py` | 核心 1、测试工具 14、DZI 17，全通过。全跳过、错误断言、零测试和三种构件混入厂商文件均被拒。Sqray JAR 另以 `jar tf` 检查，仅含插件类、服务注册、摘要、清单和 Maven 描述 |
| AC-12、35 | 按[独立消费步骤](../../../docs/SDK验证与接入.md)安装并复测 | 最初离线缓存缺少 Jar 插件 3.4.1，另一缓存使用不同的仓库 ID。合并已有 Central 缓存并排除项目坐标后在新仓库中安装成功，独立示例 1 项通过，运行依赖仅 core、dzi、testkit |
| 8.1、8.2 | 使用 JDK 编译器语法树核对生产代码、测试、脚本与示例 | 85 个源文件、100 个具名类型、85 个重写方法和 263 处 if 或 for 结构符合检查。日报工具现有 8 项测试通过 |

核心因新增可选预算方法及预检逻辑重新构建，JAR SHA-256 为 `3e22385941270aca3412a3560e81f9e2198cf930b4eaee3cbc908ea6533c2993`。testkit 和 dzi 的 JAR 与首轮相同。回退时撤下插件与原生路径，重启进程。默认构建不需要任何厂商文件。

## 单份本地试读观察，排除在验收之外

按[试读步骤](../../../viewslide-provider/viewslide-sqray/README.md)运行 `-Ptrial-sqray`。使用无网络、非特权容器，只读挂载一份本地明场 SDPC、库目录和预先准备的试读参考。方法限定为这份文件及上述环境。

- AC-02、22 的探索记录。按预先定位的内嵌 JPEG 块独立解码并拼接参考窗口。初轮每层 5 个对照，随后增加非零列原生块。最终 7 层的 28 个 ROI 和 14 张 PNG DZI 解码后的 RGB8 与参考 SHA-256 全部一致，容差为 0。另有 1 张 JPEG DZI 可解码且尺寸正确，未做有损像素等价判定。两轮有重复窗口，只计最后一轮的 42 项。
- 该试读参考的尺寸、MPP 和物镜倍率包含前期试读观察，不能作为独立的元数据标定。像素比对也不能证明其他变体或图像内容均正确。未将文件名、私有路径、具体参考值或图像放入项目交付物。
- AC-06、33 的补充观察。最粗层窗口预算差一字节时报 `RESOURCE_LIMIT`，越界报 `OUT_OF_BOUNDS`。关闭后插件活动句柄、插件在途 BGRA 字节、引擎会话和在途预算均为 0。计数覆盖 SDK 持有的资源，未测厂商库内部缓存。
- AC-16 至 19、22 的能力边界。未证实的风格和软件 gamma 均返回 `UNSUPPORTED_FEATURE`。未验证任何真实厂商调色、状态恢复、并发校正和独立颜色表。

6.2 仍需授权脱敏 SDPC 及独立标定，6.3 还需核实同一库的校正签名和状态恢复条件，按同参数独立参考复核。正式能力清单保持未验收。

`openspec validate build-viewslide-sdk --strict` 通过，仅表示规格有效。任务清单完成 30/33，剩余 5.2、6.2 和 6.3。
