# Aperio SVS 只读试验与修复复审 · 2027-01-01

**5.2 仍开放。** 在 `fa81e02` 之上的本地工作区，用一份 SVS 检验默认 OpenSlide 插件。原生 C、Java 绑定与 SDK 使用同一解码库。对照能发现参数、取色和采样错误，不能独立证明解码正确。只运行试读入口，未将样本声明为授权脱敏。6.2、6.3 未变。

## 发现、修复和复测

| 编号与场景 | 复现与定位 | 处理和回归 |
| --- | --- | --- |
| V14 · AC-21 源通道 | 先登记 RGB8 每通道容差 0，首次试读在 `level0.rgb` 失败。该片带 ICC，原生 C、Java 预乘 ARGB 和 Raster 原始值一致，旧插件与 `BufferedImage.getRGB()` 一致。后者将样本值转换到 sRGB，输出却仍声明 `source-rgb` | [插件](../../../viewslide-provider/viewslide-openslide/src/main/java/io/github/strongerwe/viewslide/openslide/OpenSlideProvider.java)对区域与关联图直接取 Raster 通道。每通道用预乘值加上 `255 − alpha` 合成白底。[合成分块 TIFF](../../../viewslide-provider/viewslide-openslide/src/test/java/io/github/strongerwe/viewslide/openslide/SyntheticTiffTest.java)以线性 RGB 配置标记固定像素，旧实现失败，修复后保留原值，无配置样例也通过 |
| V15 · AC-21 参考路径 | 修正插件后两层标记已通过，但原试读检查也用 `getRGB()`，导致整块对照失败。旧检查与插件原先可能同时转换而互相印证 | [OpenSlideTrialIT](../../../viewslide-provider/viewslide-openslide/src/test/java/io/github/strongerwe/viewslide/openslide/OpenSlideTrialIT.java)直接读取 `paintRegionARGB` 数组。原始 C 参考、试读文件和容差保持不变。另核对关联图集合、缩略图像素和越界拒绝 |
| V16 · AC-13、34 测试报告 | 首次失败时 Surefire 3.5.4 在 XML 写入了样本参数，关闭 `enablePropertiesElement` 仍会在失败时输出属性。用占位文件从根目录重现，连先执行的基础模块报告也含输入路径 | [父 POM](../../../pom.xml)在两个 OpenSlide 实片 profile 关闭用户属性自动转发，[插件 POM](../../../viewslide-provider/viewslide-openslide/pom.xml)只向测试进程的环境传递路径。[拒绝检查](../../../scripts/check-openslide.py)扫描各模块报告。修复后的失败和成功报告均未检出输入文件名，旧报告已由干净构建清除 |

## 本地对照

macOS arm64，JDK 25.0.2，Maven 3.9.9，OpenSlide Java 0.13.0，OpenSlide 4.0.0。绑定 JAR 的 SHA-256 与[插件说明](../../../viewslide-provider/viewslide-openslide/README.md)一致。只记录汇总，样本、图像、位置标记及参考文件不随仓库分发。

1. 直接调用 C 接口探测到 `aperio`，枚举三层。取原生 0、1 层中心附近两个非零起点，原图跨度分别为 1 和 5，按覆盖面积缩至 1 × 1。两处标记和原图右下角三者可区分。用 `purpose=trial`、`vendor=aperio` 和预登记容差生成本地清单。
2. 按[试读命令](../../../viewslide-provider/viewslide-openslide/README.md#试读与验收)运行 `trial-openslide`。SDK 与原生层表、X 轴 MPP、物镜倍率一致。DZI 最大层 16，PNG 边长 256，重叠 0，未启用调色。每层取中心所在瓦片与右下角瓦片，ROI 共用同一网格，比较解码后的像素。

| 原生层 | 原生下采样（约） | DZI 层和原图步长 | 输出尺寸（中心、右下） | 每条路径像素数 | 差异像素 |
| --- | ---: | --- | --- | ---: | ---: |
| 0 | 1 | 16，1 | 256 × 256、128 × 147 | 84,352 | 0 |
| 1 | 4.000177 | 13，8 | 256 × 256、16 × 147 | 67,888 | 0 |
| 2 | 16.000707 | 11，32 | 256 × 256、132 × 37 | 70,420 | 0 |

常规试读只对齐了第 0 层。另两层由一次性本地程序复核，未将非整数比例近似为 4 或 16。复测时取大于等于原生下采样的最小二次幂为步长，确认其小于下一层比例。先按原图半开区间换算本层窗口，左上向下取整，右下向上取整并截到层内。用本层起点乘实际比例后向下取整，作为 C 接口的原图起点。以原图像素为单位，分别计算横纵交集长度占有效采样区间的比例，按面积加权并最终量化。ROI 与 PNG 各对照 222,660 像素。多次运行仅列最后一轮。

3. 关联图仅解码缩略图，499,968 个像素与直接绑定的源通道一致。标签和宏观图仅核对清单，未解码。不存在的关联图返回空。无效瓦片列和越界 ROI 均报 `OUT_OF_BOUNDS`，同一会话随后仍能读取。
4. `inspect` 返回后活动会话和插件句柄均为 0，重新打开的元数据与快照一致。重复关闭后访问报 `SESSION_CLOSED`。退出时活动会话、插件句柄和在途字节均为 0。输入的文件标识、字节数和修改时间未变。

## 工程验证与边界

本机离线执行，各行存在重合用例，不累计。Java 各轮最终失败、错误、跳过均为 0。

| 命令或检查 | 结果 |
| --- | --- |
| `./mvnw clean verify` | 默认 32 项通过 |
| `./mvnw -Ptest-openslide,test-sqray,benchmark -Dopenslide.library="$LIBRARY" clean install` | 53 项通过，含 OpenSlide 5 项。基准模块只有测试代码，打包提示空 JAR |
| `./mvnw -f example/pom.xml -Ptest-openslide,test-sqray -Dopenslide.library="$LIBRARY" clean verify` | 5 项通过。另用独立示例 JAR 本地读取该 SVS，中心 ROI 与 256 × 256 PNG 一致，调色步骤为空 |
| `./mvnw -f viewslide-provider/pom.xml -Ptrial-openslide clean verify` 配合受控输入 | 3 项清单校验和 1 项集成试读通过，四份 Surefire 报告均未发现样本及参考文件名 |
| `python3 scripts/check-openslide.py`、`python3 scripts/check-build.py` | 16 种插件预期拒绝通过。默认构建拒绝全部跳过、错误断言、零用例 |
| `openspec validate build-viewslide-sdk --strict` 与源码检查 | 规格通过。确认材料与快照各 7 项摘要匹配。JDK 语法树检查 96 个 Java 文件、112 个具名类型、104 个重写和 335 个条件或循环块 |

未验证其他平台、SVS 变体、ICC 展示转换或色彩准确性。若需回退，在应用中撤下该插件并保留默认纯 Java 构建。使用旧版时不能假定带 ICC 文件的返回值保留源通道。正式验收仍需样本管理方确认授权与脱敏，并提供独立标定的两层位置、边缘像素、关联图清单和预设容差，再运行 `verify-openslide`。
