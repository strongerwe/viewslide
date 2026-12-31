# example

[模块索引](../README.md) · [示例父 POM](pom.xml) · [SDK 接入说明](../docs/SDK验证与接入.md)

`example` 是所有示例的 Maven 父工程，打包类型为 `pom`。它独立于 SDK 的构建，统一管理 Java 25、编译和测试插件、JUnit 以及 `viewslide.version`。各示例按需声明依赖，通过 Maven 坐标使用已安装的 SDK。

| 示例 | 验证内容 | 运行条件 |
| --- | --- | --- |
| [example-consumer](example-consumer/README.md) | 打开合成切片、读取 ROI、生成 DZI、读取 JPEG 瓦片、应用 gamma 并关闭会话 | JDK 25，无需厂商库或实片 |
| [example-openslide](example-openslide/README.md) | 同网格比较 ROI 和 PNG，验证关闭后结果 | `-Ptest-openslide`，需要已安装的 Java 绑定和原生库，测试只用合成 TIFF |
| [example-sqray](example-sqray/README.md) | 分别读取原图、厂商风格 PNG 和展示区域，核对复位 | `-Ptest-sqray`，测试不依赖实片。运行示例需要 Linux ARM64、匹配库和明场 SDPC |

## 运行示例

在仓库根目录执行下列命令。两次构建使用同一个 Maven 本地仓库。

```sh
./mvnw clean install
./mvnw -f example/pom.xml clean verify
```

只运行一个示例时，用 `-pl` 选择模块。

```sh
./mvnw -f example/pom.xml -pl example-consumer clean verify
```

要包含 Sqray 示例，在两次构建中都启用同一 profile。

```sh
./mvnw -Ptest-sqray clean install
./mvnw -f example/pom.xml -Ptest-sqray clean verify
```

要包含 OpenSlide 示例，先按[插件说明](../viewslide-provider/viewslide-openslide/README.md)安装 Java 绑定，并将 `LIBRARY` 指向匹配的动态库。

```sh
./mvnw -Ptest-openslide -Dopenslide.library="$LIBRARY" clean install
./mvnw -f example/pom.xml -Ptest-openslide -Dopenslide.library="$LIBRARY" clean verify
```

可在两步中使用 `-Ptest-openslide,test-sqray` 同时运行两个插件的示例。修改 SDK 后重新执行安装。需要排除旧构件影响时，可按[独立消费步骤](../docs/SDK验证与接入.md#独立消费)使用新的本地仓库。

## 新增示例

1. 在本目录下新建 `example-xxx/`，目录名和子 POM 的 `artifactId` 保持一致。
2. 子 POM 继承 `example:example:1`，在父 POM 的 `<modules>` 中登记子目录。已经由父 POM 管理版本的依赖，在子模块只需声明坐标和作用域。
3. 补充可执行测试和模块 README，写明依赖条件、运行命令和预期结果，并将示例加入上表。
