# example-consumer

[示例索引](../README.md) · [模块 POM](pom.xml) · [StandaloneTest](src/test/java/io/github/strongerwe/viewslide/example/StandaloneTest.java)

这个示例演示外部 Java 工程如何通过 Maven 坐标使用 SDK。它继承 [example 父 POM](../pom.xml)，显式依赖核心、DZI 和测试工具，独立于 SDK 的聚合构建。示例通过 JUnit 运行，无需启动服务。

## 运行示例

在仓库根目录使用 JDK 25 执行两次构建。先把 SDK 安装到临时仓库，再从同一仓库解析依赖。

```sh
repo=$(mktemp -d)
./mvnw -Dmaven.repo.local="$repo" clean install
./mvnw -Dmaven.repo.local="$repo" -f example/pom.xml -pl example-consumer clean verify
```

测试通过时，控制台会出现以下结果。

```text
Synthetic GRID 4096x4096 ROI=256x256 JPEG=256x256 gamma=1.2 JAVA_PIXEL
```

## 示例的调用顺序

1. 用 [viewslide-testkit](../../viewslide-testkit/README.md) 创建合成金字塔，并显式注册提供者。
2. 通过 [viewslide-core](../../viewslide-core/README.md) 打开会话，读取原图范围为 512 × 512 的区域，输出 256 × 256 像素。
3. 通过 [viewslide-dzi](../../viewslide-dzi/README.md) 生成描述，在展示层 11 读取第 1 列、第 0 行的 JPEG，核对尺寸和颜色。
4. 将 gamma 设为 1.2，确认执行摘要记录 `JAVA_PIXEL`，关闭会话后检查活动会话归零。

迁移到业务工程时保留同版本的核心与所需展示模块，按格式选择[具体读片插件](../../viewslide-provider/README.md)。将内存输入替换为 `SlideSource.file(path)`，使用服务发现加载插件。真实切片的可用调色能力由提供者声明。
