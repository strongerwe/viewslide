# Sqray 与明场 SDPC 专项复审 · 2027-01-02

**6.2、6.3 和 AC-22 仍开放。** 在 `fa81e02` 之上的本地工作区，沿用[基础读取](review-v2.md)和[调色试验](review-v3.md)的同一份只读试片与本地参考。样本仅获准本地试读，保留 `purpose=trial`。真实输入只用于 `trial-sqray`，所有 `verify-sqray` 拒绝检查均用占位文件。未更改生产解码器、公开 API 或默认调色策略。

## 发现与处理

| 编号与场景 | 复现 | 修复及复核 |
| --- | --- | --- |
| V17 · AC-13、34 集成测试选择 | 原验收校验只在聚合 POM 执行，试读缺少同等约束。用 `-pl :viewslide-sqray -Dsqray.integration=SqrayWindowTest` 运行 `clean validate`，两种配置都接受了普通单测类 | [聚合 POM](../../../viewslide-provider/pom.xml)负责选择模块。[插件 POM](../../../viewslide-provider/viewslide-sqray/pom.xml)分别限定 `SqrayTrialIT` 和 `SqrayReferenceIT`，检查库、样本、参考文件。单模块改类和同时启用两个入口均失败。用 `-Dtest=*Test` 排除集成测试时，两种入口均在 verify 阶段因缺少实际执行记录失败 |
| V18 · AC-13、34 报告路径 | 在根目录使用试读用途的占位参考触发验收失败。核心、测试工具、DZI、Sqray 共 14 份 Surefire XML 出现了占位样本文件名 | [根 POM](../../../pom.xml)在两个实片入口关闭测试 JVM 自动接收 Maven 用户属性。[插件 POM](../../../viewslide-provider/viewslide-sqray/pom.xml)通过测试进程环境传值。[集成测试](../../../viewslide-provider/viewslide-sqray/src/test/java/io/github/strongerwe/viewslide/sqray/SqrayReferenceIT.java)临时设置库属性并在 finally 恢复，避免错误用途和异常数字回显原始输入。[拒绝检查](../../../scripts/check-sqray.py)扫描所有模块的报告，另把占位文件名写入错误字段验证失败输出 |

两轮最终实片试读均检查了四个模块的 Surefire 目录，每轮 14 份 XML 及同目录文本报告未检出试片、参考文件或库的挂载路径。该检查不覆盖命令历史、进程参数、调试日志或厂商库内部输出。原始文件与报告均不纳入仓库。

## 只读试片结果

Ubuntu 20.04 ARM64 容器，非特权用户，断网，根文件系统、输入和库只读，构建使用临时内存目录。JDK 25.0.2，Maven 3.9.9，Sqray `linux-aarch64-f70e14136ed873ce`。14 个原生依赖及调色资源的摘要与[插件说明](../../../viewslide-provider/viewslide-sqray/README.md)相符。试读前后文件标识、大小和修改时间未变。

按[试读命令](../../../viewslide-provider/viewslide-sqray/README.md#本地试读与验收分开运行)先使用默认参数，再显式加 `-Dsqray.checkColor=true`。两轮各 49 项通过。以下结果按单轮列出，重复检查不累加。沿用之前登记的基础 JPEG 解码参考和同版厂商库直接调用所得风格参考，RGB8 每通道容差为 0，MPP 与物镜倍率绝对容差为 0.000001。

| 检查 | 结果 |
| --- | --- |
| AC-02、03、22 层与边缘 | 7 层的有效宽高和步长一致。每层核对原点整块、相邻整块、跨块和右下 ROI，以及内部和右下裁边 PNG。28 个 ROI、14 张 PNG 的 RGB8 摘要全部一致。另 1 张 JPEG 只检查解码与尺寸 |
| AC-02、22 非整数缩放请求 | 在已核对的跨块窗口内取左上 255 × 255，缩至 170 × 170。将每个输入像素均分成四格，每个输出像素取 3 × 3 格，逐通道加总后加 4 再整除 9。7 层共 202,300 个输出像素，差异 0。该算法独立核对面积采样，输入沿用已核对的原图窗口 |
| AC-06、19、33 异常与释放 | 默认实例拒绝实验风格和 gamma。越界返回 `OUT_OF_BOUNDS`，同一会话随后复读第 0 层整块仍与参考一致。重复关闭后访问元数据返回 `SESSION_CLOSED`。最粗层 128 × 128 缩至一个像素时，预算比每像素 7 字节少 1 字节即报 `RESOURCE_LIMIT`。退出时活动会话、句柄及在途字节计数为 0 |
| AC-16 至 19、22、25、26 调色与复位 | 仅显式开启的轮次运行[调色对照](../../../viewslide-provider/viewslide-sqray/src/test/java/io/github/strongerwe/viewslide/sqray/SqrayColorReference.java)。Real 用 AUTO，Gorgeous 用 NATIVE。两种风格共 28 个展示区域和 14 张 PNG 一致，42 次原图复读一致。执行步骤只有 `NATIVE_STATE`。强制软件风格、软件 gamma、风格叠加 gamma、独立颜色表均被拒绝 |
| AC-18、22 并发和缓存 | 6 个线程在 2 个会话交错执行原图、Real 与 Gorgeous 共 24 次，均符合参考。4 MiB 缓存下，三种 PNG 首读均未命中，重读全部命中且像素相符。最后句柄与在途 BGRA 字节计数为 0 |

## 合成与故障注入

- [SqrayColorTest](../../../viewslide-provider/viewslide-sqray/src/test/java/io/github/strongerwe/viewslide/sqray/SqrayColorTest.java)用带右下补白的合成层检查非整数原生比例。原图 32 × 32，第二层由 16 × 16 去掉右、下各 3 像素，缩小系数 0.4 对应下采样 2.5。原图右下 7 × 7 缩为 2 × 2 时，只读第二层从 (10, 10) 开始的 3 × 3 窗口。以层号、纵横坐标分别编码 RGB，四个输出均符合手算。实片的七层步长都是 2 的整数次幂，未验证非整数原生层实片。
- 同一测试检查正常返回、注入解码错误及复位读窗之后的 FFM 缓冲作用域均已关闭。解码失败后复位成功可以重试。复位失效前先让 Real 缓存命中，再用 Gorgeous 触发故障。无论解码是否同时失败，旧请求均在查缓存前返回 `SESSION_CLOSED`，主错和附加错误顺序符合预期。实际试片没有人为制造原生故障。
- [SqrayWindowTest](../../../viewslide-provider/viewslide-sqray/src/test/java/io/github/strongerwe/viewslide/sqray/SqrayWindowTest.java)复核 BGRA 转换、非不透明像素拒绝、补白和 32 位寻址边界。SDK 计数与作用域检查不衡量厂商内部内存。进程级状态故障隔离（AC-27）仍只在通用模拟用例中验证。

## 工程回归

macOS arm64，JDK 25.0.2，Maven 3.9.9，离线本地仓库。以下构建的 Java 用例均无失败、错误或跳过，重合用例不相加。

| 命令或检查 | 结果 |
| --- | --- |
| `./mvnw clean verify` | 默认 32 项通过 |
| `./mvnw -Ptest-openslide,test-sqray,benchmark -Dopenslide.library="$LIBRARY" clean install` | 54 项通过，其中 Sqray 合成 16 项、OpenSlide 5 项。基准模块只有测试代码，打包提示空 JAR |
| `./mvnw -f example/pom.xml -Ptest-openslide,test-sqray -Dopenslide.library="$LIBRARY" clean verify` | 独立示例 5 项通过 |
| `python3 scripts/check-sqray.py`、`python3 scripts/check-openslide.py` | 分别 19 和 16 种预期拒绝通过 |
| `python3 scripts/check-build.py`、`python3 scripts/check-artifacts.py` | 默认构建拒绝全跳过、故意断言失败及零测试。三个默认候选构件均拒绝模拟厂商文件 |
| 源码与 OpenSpec | JDK 语法树检查 96 个文件、112 个具名类型、104 个重写、342 处条件及循环。确认材料与快照各 7 项匹配，严格校验通过 |

正式验收仍需另行提供经确认授权、脱敏且有独立位置与颜色标定的 SDPC，按[调色验证](../../../viewslide-provider/viewslide-sqray/README.md#调色验证)分别核对基础和风格结果。本次不扩大变体、平台、软件调色或色彩准确性声明。可撤下实验实例并重建默认提供者以停用调色，或移除可选插件退回纯 Java 构建。
