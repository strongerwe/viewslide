# viewslide-provider

[模块索引](../README.md) · [父 POM](pom.xml) · [支持矩阵](../docs/SDK验证与接入.md)

这里集中管理读片插件。模块继承 `viewslide-parent`，打包类型为 `pom`。默认构建会处理这个 POM，不生成插件 JAR，也不解析 OpenSlide Java 绑定。应用按格式依赖具体插件，插件通过 `ServiceLoader` 向 [viewslide-core](../viewslide-core/README.md) 注册。

## 选择插件

| 模块与提供者 ID | 可运行的检查 | 实片条件 |
| --- | --- | --- |
| [viewslide-openslide](viewslide-openslide/README.md) · `openslide` | `test-openslide` 读取合成分块 TIFF，`trial-openslide` 只读试验 NDPI 或 SVS | `verify-openslide` 需要授权脱敏 SVS、匹配的库和独立参考 |
| [viewslide-sqray](viewslide-sqray/README.md) · `sqray` | `test-sqray` 仅跑合成检查，`trial-sqray` 使用只读试片和试读参考，可加 `-Dsqray.checkColor=true` 对照两种实验风格 | `verify-sqray` 需要匹配的 Linux ARM64 库、授权脱敏 SDPC 和独立参考 |

OpenSlide 由父 POM 选择模块，子模块校验试读或验收参数和测试报告。NDPI 使用显式实验实例，默认提供者不接受 `hamamatsu`。同一插件每次选择一个 profile。不同插件可以一起启用。请在仓库根目录执行命令，使用 JDK 25。

```sh
# 无需厂商库或切片
./mvnw -Ptest-sqray clean verify

# 先按 OpenSlide 模块说明安装 Java 绑定，并将 LIBRARY 设为动态库绝对路径
./mvnw -Ptest-openslide,test-sqray -Dopenslide.library="$LIBRARY" clean verify
```

若只想重跑插件测试，先把同版核心、DZI 和测试工具安装到本地仓库，然后以本目录的 POM 为入口。两步要使用同一 Maven 仓库。更改上游模块后重新安装。

```sh
./mvnw clean install
./mvnw -f viewslide-provider/pom.xml -Ptest-sqray clean verify
```

## 添加一种格式

1. 在本目录创建 `viewslide-<格式名>/`，目录名与 `artifactId` 相同。子 POM 继承 `io.github.strongerwe:viewslide-provider`，直接依赖同版 `viewslide-core`。绑定依赖和原生启动参数留在具体插件。
2. 实现 [SlideProvider](../viewslide-core/src/main/java/io/github/strongerwe/viewslide/spi/SlideProvider.java) 和 [SlideDecoder](../viewslide-core/src/main/java/io/github/strongerwe/viewslide/spi/SlideDecoder.java)。在 `META-INF/services/io.github.strongerwe.viewslide.spi.SlideProvider` 中写入提供者全限定类名。探测阶段只检查输入结构，加载库和验证平台留给可用性检查。
3. 在本目录的 [pom.xml](pom.xml) 中为子模块声明按需 profile。将合成验证和实片验收分开，缺件或零集成用例时让验收失败。为新模块补充 README，记录平台、参数、能力限制和回退方式。

插件的 ROI 读取、原生调色和状态恢复分别验证。未证实的风格返回 `UNSUPPORTED_FEATURE`。厂商库、原片和独立参考留在受控环境。
