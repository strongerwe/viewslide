# 首轮实现评审

2026-12-28 · `build-viewslide-sdk` · [设计第 2 版确认](design-confirmation.md) · [任务清单](tasks.md)

**结论为纯 Java 预览可构建，真实 SVS 与 SDPC 尚未验收。** 共 34 个场景，32 个有本机合成、工程或失败路径证据，AC-21 和 AC-22 缺少实片证据。插件失败路径通过只证明能阻止缺件验证。保留 5.2、6.1、6.2、6.3 四项开放任务，不归档、不自动发布。

## 复核范围

本次差异相对 `71d4613` 的工作区，包含尚未提交的新文件。两次 SHA256SUMS 复查分别覆盖送审材料和快照的 7 个文件，全部相同。未改确认稿。

- [核心](../../../viewslide-core/src/main/java/io/github/strongerwe/viewslide) 提供 API、SPI、会话、几何、渲染和缓存，无外部运行依赖。
- [合成插件及测试](../../../viewslide-testkit/src) 提供 GRID、文件集、错误和屏障。GRID 由尺寸与原生下采样参数生成。其他数据均为测试现场生成，无患者原片。
- [DZI 与渲染测试](../../../viewslide-dzi/src) 覆盖布局、像素、编码、三种模拟厂商方式和软件颜色。测试工具只在测试作用域出现。
- [独立消费](../../../example/example-consumer)、[基准](../../../viewslide-benchmark)、[OpenSlide](../../../viewslide-provider/viewslide-openslide)、[Sqray](../../../viewslide-provider/viewslide-sqray) 相互独立。分发范围和调用方处理见[接入说明](../../../docs/SDK验证与接入.md)。

环境为 macOS 27.3.1 arm64，Oracle OpenJDK 25.0.2，Maven 3.9.9。Wrapper 3.3.2 的发行包 SHA-256 为 `4ec3f26fb1a692473aea0235c300bd20f0f9fe741947c82c1234cefd76ac3a3c`，另以发行站 SHA-512 核对。有效 POM 确认 Enforcer 3.6.2、Compiler 3.14.1、Surefire 3.5.4、JUnit Jupiter 5.12.2。测试版本依据为本次 Java 25 编译与执行结果。

## 执行与证据

命令以仓库根为起点。实测用临时 Maven 用户目录和独立本地仓库，依赖齐备后加 `-o` 离线重跑。报告路径为可再生成的构建输出，不提交含机器路径的原始日志。

| 代号 | 命令和操作 | 实际结果 |
| --- | --- | --- |
| B | `./mvnw --version`、`./mvnw validate`、`./mvnw -N org.apache.maven.plugins:maven-help-plugin:3.5.2:effective-pom` | 工具链与上文一致。临时切至 OpenJDK 24.0.2 时 validate 报不满足 [25,26)，未编译 |
| T | `./mvnw clean verify` | 核心 1、测试工具 13、DZI 17，合计 31，失败、错误、跳过均为 0。各模块 `target/surefire-reports/TEST-*.xml` 可按下表类名查找 |
| N | `python3 scripts/check-build.py` | 仅复制项目源码及构建输入。正常构建通过，注入全跳过、断言错误、零测试分别因 No executed tests、Failures 1、No tests were executed 被拒 |
| C | 按[隔离安装命令](../../../docs/SDK验证与接入.md)运行 clean install、独立 clean verify 及 dependency:tree | 首次新仓库从公共仓库解析。复测用另一个空仓库与排除本项目坐标的公共依赖副本，独立测试 1 个通过，仅解析 core、dzi、testkit 三个 SDK 构件 |
| P | 根项目 `./mvnw org.apache.maven.plugins:maven-dependency-plugin:3.8.1:tree -Dscope=runtime` 和 `python3 scripts/check-artifacts.py` | 核心无运行依赖，另两个仅依赖核心。工作区与干净副本哈希一致，三个模拟违规包均被拒 |
| O | 运行[绑定验证](../../../viewslide-provider/viewslide-openslide/README.md)的 `-Ptest-openslide clean verify` | 默认 31 个和 SyntheticTiffTest 1 个通过。真实动态库、纯合成小端 TIFF，分开复跑成功 |
| F | 分别运行 `./mvnw -Pverify-openslide clean verify`、`./mvnw -Pverify-sqray clean verify` | 两个入口逐项缺库、缺样本、缺参考均失败。仅为检查文件存在性使用无敏感内容的测试文件。临时副本移出 ReferenceTest 时 OpenSlide 零用例失败。Sqray 文件齐备但 ABI 未证实仍失败，未调用原生函数 |
| M | `./mvnw -Pbenchmark verify` | 默认测试和 CacheBenchmarkTest 均通过，明细见下表。未设时间门槛 |
| R | 撤下插件 profile 再执行 T、P。执行 `python3 -m unittest discover -s scripts -p 'test_*.py'` 和 `openspec validate build-viewslide-sdk --strict` | 默认 31 个和已有日报工具 8 个通过，构件哈希不变。严格校验通过，仅代表规格有效 |

本机有 Homebrew OpenSlide 4.0.0，但默认聚合、干净副本和独立消费未引入绑定或使用实片。Linux 无厂商库 CI 已配置，未在远程运行。Windows 启动脚本未实测。

## 场景逐项对照

下表的测试类均以对应源码名定位，T 的断言使用 GRID 或同模块的手工构造输入。表内将预期和已观察结果放在同一行，缺失证据独立注明。

| AC | 命令与差异位置 | 预期与实测 |
| --- | --- | --- |
| 01 | T · Registry、SessionTest | 同分歧义，显式指定成功，缺库拒绝，另一插件独立可用，符合 |
| 02 | T · RegionPlan、GeometryTest | 4096² 原生比例 1/4/16，z=11、10 选 0、1，窗口 x=512、256 即原图 512、1024，输出均为 256²，符合 |
| 03 | T · DziDescriptor、GeometryTest | 1001 × 769 的 z=9 角块分别为 245 × 129、246 × 130，非法地址不新增读取 |
| 04 | T · RegionTest、GeometryTest | 512² 拼图去重叠逐像素一致。负起点默认拒绝，补边前 10 列白色，输出 15000 字节 |
| 05 | T · GeometryTest | 模拟宽 100000、40 倍，最高层列 1 的原生读窗为 [256,512) |
| 06 | T · LifecycleTest、SessionTest、ProviderContractTest | 双开独立、重复关闭只释放一次。打开回滚和读取清理双失败保留主错及附加异常 |
| 07 | T · DisplayCache、CacheTest、RenderingTest | 版本、实现和 1.201/1.204 分离，失败后重试重新解码。开关缓存图像字节与实际处理步骤一致 |
| 08 | T · RegionTest | 乱序三层索引的四象限各 16² 标记相符，移除定位报 INCOMPLETE_SOURCE |
| 09 | T · RegionTest、LifecycleTest | 端点溢出、预算不足、缺图、白像素和解码错误分别处理。前两者在读前拒绝 |
| 11 | B、T、N、P · 根 POM、Wrapper、CI | 三构件、31 个合成用例、独立默认构建通过。远程 CI 未运行 |
| 12 | C · StandaloneTest | 4096² 元数据，256² ROI 与 JPEG 同位置，gamma 1.2 摘要为 JAVA_PIXEL，关闭后活动会话 0 |
| 13 | F、R · Maven profiles | 缺件或零集成用例不能通过，默认构建独立可用 |
| 14 | T · ProbeInput、ResolvedSource、ProviderContractTest | 错后缀仍能识别，缺成员、相对逃逸和根外符号链接拒绝。单文件与目录完整输入成功 |
| 15 | T · SessionTest | inspect 关联图解码次数 0，MPP 和倍率未知，标签为空，关闭后缩略图标记仍红 |
| 16 | T · RenderBridge、RenderingTest | 原生瓦片一次，无软件调色与重编码，强制原生 ROI 读前拒绝。另验仅支持区域时按区域读取再编码 |
| 17 | T · RenderingTest | 厂商 A 与软件 gamma 顺次各一次，强制软件不设置状态，强制原生组合在读前失败 |
| 18 | T · RenderingTest | 句柄互斥下 A、B、原图分别红、绿、白。普通读错恢复基准，重置失败后句柄失效并关闭 |
| 19 | T · RenderingTest | 厂商读错保留阶段，输出色彩不符拒绝，失败均不写缓存，下一次实际读取 |
| 20 | M · CacheBenchmarkTest | 三组各 64 次，图像逐字节相同，三组错误、结束句柄与在途字节均 0 |
| 21 | O、F · OpenSlideProvider、ReferenceTest | **未运行真实 SVS**。预设逐通道绝对差 ≤4，需授权、两层参考、边缘和缩略图清单。合成 TIFF 验证不能替代 |
| 22 | F · Sqray 接入边界 | **未运行真实 SDPC**。缺匹配 ABI、授权样本和同版本独立标定。未验证基础读取、通道、释放、原生风格与恢复 |
| 23 | T · ProviderContractTest | 服务发现与显式重复、SPI 2 分别被拒，加载计数 0 |
| 24 | T · ProviderContractTest、SessionTest | 最小插件和扩展插件同窗口输出一致，未实现关联图与标签缺失可区分，独立快照关闭后可用 |
| 25 | T · RenderingTest | 直传、状态、BGRA 路径与摘要一致，模拟临时表三次取得、三次归还，含转换失败 |
| 26 | T · CacheTest | 黑白缩为 1 像素后 gamma 2 为 180，零对比度加 0.25 亮度为 191。仅缩放前调色的强制原生被拒。非法数值不查缓存、不读图 |
| 27 | T · LibraryScope、RenderingTest | 两引擎同库恢复失败，等待者、热缓存及重开均拒绝，独立库正常，双错保留主次 |
| 28 | T · CacheTest | 域甲 A、甲 B、乙 A、甲 A 依次红绿蓝红，实际解码三次 |
| 29 | T · CacheTest | 无可信版本的会话独立，预热后和解码中换版报 SOURCE_CHANGED，无迟到写入 |
| 30 | T · GeometryTest | T=256、重叠 1，合法角块 257²，非法层、列、行不增加缓存查询及解码次数 |
| 31 | T · GeometryTest | 固定步长 2，角点黄、左邻绿、上邻红，整块与显式网格完全一致 |
| 32 | T · LifecycleTest、CacheTest | 250 ms 超时后真实退出前仍保留预算，两次并发关闭均等待，借入执行器可用，迟到结果未缓存 |
| 33 | T · RegionTest | 宽 4294967296 的 x=2147483648 成功按 64 位读取，模拟 32 位插件拒绝且解码为 0 |
| 34 | B、N · CheckTests、check-build.py | JDK 24.0.2 在编译前失败，报告全跳过、空测试与坏断言均失败 |
| 35 | C、P · check-artifacts.py | 无源码相对依赖或私有构件。三个候选包只含预期元数据与项目类，模拟受限文件均被拒 |

## 性能和构件

GRID 版本 1，单并发，4096²，原生比例 1/4/16，z=11 行优先 8 × 8，T=256，重叠 0，PNG，gamma 1.2。命中组提前加载相同地址，缓存容量 32 MiB。分位数采用最近秩。峰值列为各 JVM 堆内存池峰值之和，包含同一测试进程的其他分配，不代表同时刻 RSS。仅报告本机观察，不作为实片吞吐或服务承诺。

| 模式 | 次数 | P50 µs | P95 µs | 堆池峰值和 B | 错误 | 结束句柄 | 结束在途 B |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 关闭 | 64 | 6481 | 10339 | 178443592 | 0 | 0 | 0 |
| 首次加载 | 64 | 6631 | 7003 | 232969544 | 0 | 0 | 0 |
| 命中 | 64 | 61 | 86 | 145061832 | 0 | 0 | 0 |

| 默认 JAR，版本 0.0.1-SNAPSHOT | 文件条目 | SHA-256 |
| --- | ---: | --- |
| viewslide-core | 64 | `2e9ff405694ca7937e3bf3b18466f5d999909dc0213b7afe7faa52470c26fc30` |
| viewslide-testkit | 8 | `ab7ebd5824f66edf7f21966f47fa06e821927e7ca57d74471c27e47777513e71` |
| viewslide-dzi | 9 | `997b62d64e018a85a285f81809e3f1c9c4d686a6b3d9c5ff6e5567b4ea5047b9` |

## 复查记录与遗留事项

| 编号 | 发现与处置 | 回归 |
| --- | --- | --- |
| R01 | 注册阶段保持无原生加载，提供者和解码器独立。探测访问受限，插件须配合时限 | AC-01、14、23、24 通过 |
| R02 | 补上原生瓦片缺能力时的区域协商。仅在读取前选路，运行中失败不改算法。测试用厂商实现不能证明 Sqray 行为 | AC-16 至 19、25、26 通过，AC-22 开放 |
| R03 | 将数据域、版本、路径选择、精确颜色参数和实现版本纳入键，完成时复查版本和截止时间 | AC-07、28、29、32 通过 |
| R04 | 在扩展重叠前验地址，边缘使用原步长与有效覆盖。核心只开放单场景明场。厂商坐标在插件预检 | AC-02 至 05、08、09、30、31、33 通过 |
| R05 | 先获得同库或会话互斥保护，再短暂进入引擎状态检查。失败句柄从独占读区退出后关闭，防止与并发关闭互等。已隔离库禁止重新查询原生可用性 | AC-06、18、19、27、32 通过。进程级协调要求同一核心类加载器 |
| R06 | macOS 的 sha256sum 需用显式标准输入，保留发行包校验。一次并行 clean 干扰测试类生成，改为串行或独立副本验证。检查脚本按 Surefire 的实际零测试信息判定 | B、T、N、C、P、R 通过 |
| V01 | OpenSlide 4.0.0 对 JDK 默认大端样例报告 Cannot read dircount，独立命令同样失败。测试明确使用小端样例，记录未覆盖组合 | 小端通过，大端样例失败，未扩展为全平台结论 |
| V02 | 历史 Sqray Linux ARM 库为 ELF，校正函数存在历史签名差异。保留验证入口，阻止未知 ABI 调用 | 仅 F 通过，任务 6.1 至 6.3 保持开放 |

对本次 77 个 Java 文件使用 JDK 25 编译器语法树与覆盖关系检查。91 个具名类型的中文说明、类型名、实际文件、创建时间、作者、版本、since 及首注解顺序符合 AGENTS.md。70 个重写方法均独立标注 @Override。检查 215 处 if 和 for，含 else 分支，均使用大括号。复核诊断、文档和样例不写入患者身份、原始标签图、私有绝对路径或秘钥。插件自行构造的异常及扩展快照仍需由插件保证脱敏和不可变。

仅以纯 Java 模块为候选。移除提供者 JAR 后重建引擎，或通过 cacheBytes(0) 停用展示缓存。仅已确认等价的公共 RGB8 调整可显式回退到软件。不同风格语义和失败中的请求不得自动替换。后续实片验证补充样本授权、独立标定和对照结果，沿用问题编号写入下一轮评审。
