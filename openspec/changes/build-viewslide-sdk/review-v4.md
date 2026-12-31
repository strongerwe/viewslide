# OpenSlide 试读与验收复审 · 2027-01-01

**5.2 仍待已授权脱敏的 Aperio SVS 和独立参考。** 本轮在 `6244b1b` 之上的本地工作区进行，保留此前 Sqray 改动。NDPI 试读仅用于验证当前 Java 适配与原生 OpenSlide 输出的一致性。没有对该文件运行正式验收。

## 问题、处理与复测

| 编号与场景 | 复现结果 | 处理与证据 |
| --- | --- | --- |
| V11 · AC-13、34 | 旧工程对不存在的 `trial-openslide` 仅给出警告，运行默认测试后仍显示构建成功。旧验收逻辑只检查授权，缺失的缩略图声明会被当作 false | [插件父 POM](../../../viewslide-provider/pom.xml) 分开选入合成、试读、验收。[参考校验](../../../viewslide-provider/viewslide-openslide/src/test/java/io/github/strongerwe/viewslide/openslide/OpenSlideReference.java) 先检查用途、声明、参考字段、容差及坐标边界。3 项新测试在旧校验上失败，修复后均通过 |
| V12 · AC-13、21、34 | 单独选择 OpenSlide 子模块时父 POM 的 validate 不执行。改写测试类后只跑 3 项普通测试即可得到成功状态 | 把两种入口的前置检查放在[OpenSlide 子 POM](../../../viewslide-provider/viewslide-openslide/pom.xml)，用 CheckTests 检查指定集成类的实际执行数。重跑 `-Pverify-openslide -pl :viewslide-openslide -Dopenslide.test=OpenSlideReferenceTest` 已在 validate 阶段拒绝。试读与验收混用也失败 |
| V13 · AC-01、02、06 | 该 NDPI 通过 TIFF 结构探测。原生库识别为 `hamamatsu`，默认 SDK 在 vendor 阶段返回 `UNSUPPORTED_FORMAT` | [OpenSlideProvider](../../../viewslide-provider/viewslide-openslide/src/main/java/io/github/strongerwe/viewslide/openslide/OpenSlideProvider.java) 新增实例工厂 `withExperimentalNdpi()`。仅实验实例扩充可接受的厂商集合，默认服务发现保持原行为。实际试读也断言默认拒绝。非 TIFF 输入改后缀仍被拒绝 |

## NDPI 本地只读对照

使用用户提供的一份本地 NDPI。环境为 macOS arm64、JDK 25.0.2、Maven 3.9.9、OpenSlide Java 0.13.0、OpenSlide 4.0.0。核对了绑定 JAR 的 SHA-256，见[运行说明](../../../viewslide-provider/viewslide-openslide/README.md)。文件、路径、参考值和图像均不随工程交付。

1. 在 SDK 外直接调用 OpenSlide C 接口，记录前两层尺寸、各自中心附近的非零位置标记、最高分辨率右下角和缩略图是否存在。取各层一个原生像素，原图跨度分别为 1、2。预设 RGB8 每通道容差 0，三处标记均可区分。参考用途为 `trial`。
2. `./mvnw -f viewslide-provider/pom.xml -Ptrial-openslide clean verify` 按说明提供本地库、试片与参考。两层参考一致，右下角 PNG 裁边和末像素一致。该片无 thumbnail，读取返回空。此结果未验证存在缩略图时的解码能力。关闭后会话、插件句柄和引擎在途预算均为 0。
3. [OpenSlideTrialIT](../../../viewslide-provider/viewslide-openslide/src/test/java/io/github/strongerwe/viewslide/openslide/OpenSlideTrialIT.java) 再用独立 Java 原生句柄复读同一输入。8 层倍率从 1 到 128，全部与 DZI 网格精确对齐。逐层取中心所在瓦片和右下角瓦片。16 个 ROI 与 16 张无损 PNG 各自对照 623,738 个像素，差异均为 0。多次回归仅列最后一轮。
4. 原生窗口仍按本层宽高读取，起点按倍率转换为原图坐标。此样本不需要修改选层、坐标、采样或白底合成逻辑。结果不覆盖非整数倍率、其他 Hamamatsu 变体、非默认平面、ICC 或原生调色。两种对照共用同一解码库，无法独立判定厂商解码是否正确。

## 工程验证

各行含重复用例，不累加。使用已缓存的依赖离线运行。安装与独立消费使用初始不含本项目坐标的新 Maven 仓库。

| 场景 | 检查 | 结果 |
| --- | --- | --- |
| AC-11、12 | `./mvnw clean install` 和 `./mvnw -f example/pom.xml clean verify` | 默认 SDK 32 项及默认示例 1 项通过，均不需要厂商库 |
| AC-06、11、13 | `./mvnw -Ptest-openslide,test-sqray,benchmark -Dopenslide.library="$LIBRARY" clean install` | 52 项通过。核心 1、测试工具 14、DZI 17、Sqray 15、OpenSlide 4、基准模块 1。OpenSlide 使用合成分块 TIFF 与清单测试 |
| AC-12、35 | `./mvnw -f example/pom.xml -Ptest-openslide,test-sqray -Dopenslide.library="$LIBRARY" clean verify` | 3 个示例共 5 项通过。[example-openslide](../../../example/example-openslide/README.md) 运行依赖只有 core、dzi、openslide 和 OpenSlide Java。单独运行示例 JAR 试读本地 NDPI，得到 256 × 256 PNG，原图窗口与瓦片一致，调色步骤为空 |
| AC-13、34 | `python3 scripts/check-openslide.py` | 16 种预期拒绝均通过。覆盖缺件、错误测试类、混用入口、无集成用例、用途不符、缺少授权、未脱敏和错误厂商。全部使用占位文件 |
| AC-11、34、35 | `python3 scripts/check-build.py`、`python3 scripts/check-artifacts.py` | 默认构建通过，全部跳过、错误断言、零用例均被拒绝。默认三个构件拒绝模拟厂商文件 |
| 8.1、8.2 | JDK 语法树与交付检查 | 96 个 Java 文件、112 个具名类型、104 个重写、330 个条件或循环块通过检查。插件试读报告 XML 未记录样本参数或文件名 |

## 遗留与回退

正式入口只认 `purpose=acceptance`、`authorized=true`、`deidentified=true` 和实际识别为 Aperio 的样本。历史清单须经管理方核实后补齐用途和脱敏声明。下一步需要独立标定的两层位置、边缘 RGB、关联图清单和预登记容差，按 AC-21 另行复测。5.2、6.2、6.3 均未勾选。

关闭实验引擎并恢复默认服务发现即可停用 NDPI。需要撤下插件时移除对应依赖、原生库参数和构建 profile，保留默认纯 Java 构建。
