# example-openslide

[示例父工程](../README.md) · [OpenSlideExample](src/main/java/io/github/strongerwe/viewslide/example/OpenSlideExample.java) · [OpenSlide 插件](../../viewslide-provider/viewslide-openslide/README.md)

示例以 Maven 坐标使用已安装的 SDK。打开一个本地切片会话，选取最高 DZI 层包含图像中心的瓦片，用同一网格读取 ROI 和 PNG，核对尺寸、全部 RGB 像素及关闭后的编码结果。命令行只打印库版本、瓦片尺寸和渲染步骤，不写入图像。

## 编译和测试

按[准备绑定并验证](../../viewslide-provider/viewslide-openslide/README.md#准备绑定并验证)安装 OpenSlide Java 0.13.0，准备匹配的原生库。使用 JDK 25，在仓库根目录执行下列命令，确保两次构建共用 Maven 本地仓库。

```sh
./mvnw -Ptest-openslide -Dopenslide.library="$LIBRARY" clean install
./mvnw -f example/pom.xml -Ptest-openslide -pl example-openslide \
  -Dopenslide.library="$LIBRARY" clean verify
```

[示例测试](src/test/java/io/github/strongerwe/viewslide/example/OpenSlideExampleTest.java) 用 JDK 生成小端分块 TIFF 并核对已知颜色标记，另验证只有 NDPI 后缀的非 TIFF 输入会被拒绝。测试使用实际 OpenSlide 库，无需真实切片。

## 运行

下面使用 macOS 或 Linux 的类路径分隔符。`BINDING_JAR` 为已校验的 Java 绑定，`LIBRARY` 是动态库绝对路径，`TRIAL_SLIDE` 是有本地试读权限的文件。仅在受控环境对可信类路径启用原生访问。

```sh
classpath="example/example-openslide/target/example-openslide-1.jar"
classpath="$classpath:viewslide-core/target/viewslide-core-0.0.1-SNAPSHOT.jar"
classpath="$classpath:viewslide-dzi/target/viewslide-dzi-0.0.1-SNAPSHOT.jar"
classpath="$classpath:viewslide-provider/viewslide-openslide/target/viewslide-openslide-0.0.1-SNAPSHOT.jar"
java --enable-native-access=ALL-UNNAMED -cp "$classpath:$BINDING_JAR" \
  -Dopenslide.library="$LIBRARY" -Dopenslide.sample="$TRIAL_SLIDE" \
  -Dopenslide.experimentalNdpi=true io.github.strongerwe.viewslide.example.OpenSlideExample
```

`openslide.experimentalNdpi` 是本示例用于选择提供者的开关。试读 NDPI 时示例显式注册 `OpenSlideProvider.withExperimentalNdpi()`。删除该参数即恢复默认实例，适用于默认识别范围内的输入。示例不改变全局 SDK 配置，也不执行正式验收。
