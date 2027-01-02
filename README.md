# viewslide

viewslide 是基于 Java 25 的数字病理切片解析 SDK 预览版。默认构建为纯 Java，OpenSlide 和 Sqray 按需接入。真实切片格式尚未通过正式验收。

[开发构建计划](docs/开发构建计划.md) · [SDK 候选设计](history/new.md) · [首版 OpenSpec 提案](openspec/changes/build-viewslide-sdk/proposal.md)

[工作日报汇总](Daily-Work-Report.md) · [开发日记与练习](docs/study/README.md) · [每日收尾与周报规则](docs/reports/README.md)

[Agent 操作快捷指令](docs/Viewslide-Agent操作快捷指令.md) · [开发者规范](AGENTS.md) · [OpenSpec 工作流](openspec/README.md)

## 模块目录

根 [pom.xml](pom.xml) 定义 `viewslide-parent`，管理 Java 25 工具链、版本、测试检查和 SDK 模块聚合。读片插件放在 `viewslide-provider/` 下，示例由独立的 [example 父 POM](example/pom.xml) 聚合。各级子目录名与 Maven `artifactId` 一致。已确认的设计和开发计划保留评审时的路径，当前构建以本表和[接入说明](docs/SDK验证与接入.md)为准。

| 模块说明 | 用途 | 构建方式 |
| --- | --- | --- |
| [viewslide-core](viewslide-core/README.md) | 打开切片、读取元数据与 ROI、管理会话和插件接口 | 默认 |
| [viewslide-dzi](viewslide-dzi/README.md) | 生成 Deep Zoom 描述、展示瓦片和调色区域 | 默认 |
| [viewslide-testkit](viewslide-testkit/README.md) | 用合成坐标图核对读取位置和资源释放 | 默认 |
| [viewslide-provider](viewslide-provider/README.md) | 读片插件的父 POM，管理插件选择和验收条件 | 默认只处理 POM |
| [viewslide-openslide](viewslide-provider/viewslide-openslide/README.md) | 通过 OpenSlide 试接分块 TIFF、Aperio SVS 和显式启用的 NDPI | 按需 |
| [viewslide-sqray](viewslide-provider/viewslide-sqray/README.md) | 通过 Sqray 试接明场 SDPC | 按需 |
| [viewslide-benchmark](viewslide-benchmark/README.md) | 对比关闭缓存、首次读取和命中的耗时 | `-Pbenchmark` |
| [example](example/README.md) | 管理示例的 SDK 依赖版本、编译配置与测试入口 | 独立父 POM |
| [example-consumer](example/example-consumer/README.md) | 用已安装的 SDK 构件验证区域读取和 DZI 瓦片 | 由 `example` 聚合 |
| [example-openslide](example/example-openslide/README.md) | 比较同网格 ROI 与 PNG，支持显式试读 NDPI | `example` 的 `-Ptest-openslide` |
| [example-sqray](example/example-sqray/README.md) | 读取明场 SDPC 的 PNG 瓦片、展示区域并复读原图 | `example` 的 `-Ptest-sqray` |

## 构建与验证

使用 JDK 25，执行 `./mvnw clean verify`，Windows 使用 `mvnw.cmd`。首次运行需从 Maven Central 下载依赖。Wrapper 3.3.2 校验 Maven 3.9.9 的 SHA-256，Unix 启动脚本显式从标准输入读取校验清单以兼容 macOS。

默认验证只用合成数据。核心无运行时依赖，测试工具和 DZI 各自依赖核心。各模块的测试报告位于 `target/surefire-reports`。运行 `python3 scripts/check-build.py` 可核对子项目目录名与 `artifactId`，并在隔离副本重跑正常构建和三项预期失败检查。

第一次接入可从[示例工程](example/README.md)开始，无需真实切片。接入具体格式时，按[插件构建说明](viewslide-provider/README.md)选择对应的 profile。

[SVS 与 SDPC 验收手册](docs/acceptance/README.md)提供独立标定清单、预检命令和报告模板。可用 `python3 scripts/check-references.py` 离线核对模板和合成数据，无需原生库或切片。

[SDK 接入、支持矩阵与回退](docs/SDK验证与接入.md) · [首轮评审](openspec/changes/build-viewslide-sdk/review.md) · [Sqray 复审](openspec/changes/build-viewslide-sdk/review-v2.md) · [调色试读](openspec/changes/build-viewslide-sdk/review-v3.md) · [OpenSlide 试读](openspec/changes/build-viewslide-sdk/review-v4.md)
