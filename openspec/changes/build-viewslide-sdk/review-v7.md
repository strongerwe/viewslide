# SVS 与 SDPC 验收准备复审 · 2027-01-02

**5.2、6.2、6.3 仍开放。** 本轮在 `fa81e02` 及前两轮本地修改之上，只用合成数据和占位文件检查标定与验收入口。未访问真实切片或原始参考，未使用 Sqray 原生库。此前[SVS 试读](review-v5.md)与 [SDPC 试读](review-v6.md)的证据范围不变。

## 发现与修复

| 编号与场景 | 复现和判据 | 处理与回归 |
| --- | --- | --- |
| V19 · AC-13、22、33 · 清单检查顺序 | 在 macOS 上给 Sqray 验收入口传入缺少 `mppX` 的合成参考，旧流程先报告平台不支持。各层几何及基础摘要也在加载库后才比对 | [SqrayReferenceIT](../../../viewslide-provider/viewslide-sqray/src/test/java/io/github/strongerwe/viewslide/sqray/SqrayReferenceIT.java) 在构造切片输入和配置原生库前检查用途、数值、各层网格和摘要。原用例先报 `Invalid mppX`。格式错误的基础摘要及缺少调色标记均在查询原生库前被拒绝 |
| V20 · AC-13、21、22 · 重复声明 | 连续写入试读与验收用途，Java Properties 保留后值，原 SVS 入口继续检查容差，未发现冲突 | [共用预检工具](../../../scripts/java/acceptance/CheckReference.java)在解析过程中检查重复键，包含转义后相同的键。两个插件均拒绝冲突，不回显键值。[OpenSlideReference](../../../viewslide-provider/viewslide-openslide/src/test/java/io/github/strongerwe/viewslide/openslide/OpenSlideReference.java) 在 `System.load` 前复用同一份预检 |
| V21 · AC-02、03、22 · 标定范围 | 合成三层清单把层数缩为二层后仍有第三层字段。另一组原图宽 2049，下一层按步长 2 填 1024，DZI 实际向上取整为 1025，右下角对应的瓦片不同 | 预检拒绝超出层数的编号和当前对照网格无法比较的边缘。合成二层和三层对齐清单通过。限制只适用于这套固定参考窗口，不改变 SDK 选层和边缘读取 |

## 可复现检查

macOS arm64，JDK 25.0.2，Maven 3.9.9，离线依赖。OpenSlide Java 0.13.0 与 OpenSlide 4.0.0 仅用于合成 TIFF 回归。各行有重叠，正常 Java 构建的失败、错误和跳过均为 0。

| 命令或检查 | 实测 |
| --- | --- |
| `python3 scripts/check-references.py` | 9 个正常场景、39 个预期拒绝。覆盖空白模板、试读及验收、授权脱敏声明、重复键、数值边界、窗口、基础摘要、调色区分度及输出隐私 |
| [手册中的 Java 源文件命令](../../../docs/acceptance/README.md) | 两种试读入口及三种正式参数组合均可用合成清单独立预检。包含空格和井号的路径未被回显。两个未填写的模板均拒绝通过 |
| `./mvnw clean install` | 32 项通过。初始 Maven 缓存没有本项目构件，两份拒绝脚本的单模块检查先报依赖无法解析。安装到同一离线仓库后再跑，前提已写入手册。独立预检不依赖这一步 |
| `python3 scripts/check-openslide.py`、`python3 scripts/check-sqray.py` | 17 和 21 种入口拒绝分别通过，扫描所有模块的 Surefire 报告未发现占位库、样本和参考文件名 |
| `./mvnw -Ptest-openslide,test-sqray,benchmark -Dopenslide.library="$LIBRARY" clean install` | 54 项通过。两个插件只在测试输出中包含共用预检类，插件 JAR 未包含预检工具或模板。基准模块仅含测试，打包时提示空 JAR |
| `./mvnw -f example/pom.xml -Ptest-openslide,test-sqray -Dopenslide.library="$LIBRARY" clean verify` | 独立示例 5 项通过 |
| 源码与构件 | JDK 语法树检查 97 个文件、113 个具名类型、105 个重写及 351 处条件和循环。三个默认候选构件均拒绝混入模拟厂商文件 |

## 判定与回退

使用 [SVS 模板](../../../docs/acceptance/svs.properties.example)、[SDPC 模板](../../../docs/acceptance/sdpc.properties.example)和[分项报告](../../../docs/acceptance/report.md)。清单通过只说明字段符合当前验证程序的要求。仍缺样本管理方确认的授权脱敏材料、独立标定和目标平台实测，不能据此更新支持矩阵结论。

本轮未改生产代码、公开 API 或已确认材料。若预检与实际标定不符，保留原清单和失败证据，暂停对应验收。可回退本轮测试源码及父 POM 的测试编译设置，重新执行合成回归。旧检查未覆盖的错误仍需人工复核。
