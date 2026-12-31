# example-sqray

[示例父工程](../README.md) · [SqrayExample](src/main/java/io/github/strongerwe/viewslide/example/SqrayExample.java) · [插件与参考格式](../../viewslide-provider/viewslide-sqray/README.md)

这个示例用一个明场 SDPC 会话读取最高层左上角的 PNG 瓦片和同网格展示区域，比较调色前后的原图。默认读原图。选择 `sqray.real` 或 `sqray.gorgeous` 时显式启用实验插件，要求厂商完成校正。未知风格、缺少能力或调色失败均报错。程序只输出 PNG 尺寸、步骤和缓存状态，不保存切片内容。

## 编译与合成检查

在仓库根目录使用 JDK 25，两次 Maven 构建共用一个本地仓库。插件和示例都用 `test-sqray` 选入。运行依赖为同版 core、dzi 和 sqray，testkit 和 JUnit 只用于测试。

```sh
./mvnw -Ptest-sqray clean install
./mvnw -f example/pom.xml -Ptest-sqray -pl example-sqray clean verify
```

[SqrayExampleTest](src/test/java/io/github/strongerwe/viewslide/example/SqrayExampleTest.java) 在无原生库环境使用合成图检查无调色访问、不支持风格时拒绝和选项映射。运行 Maven 测试不会读取本地切片。

## 本地只读运行

限已核对的 Linux ARM64 环境。按[插件运行条件](../../viewslide-provider/viewslide-sqray/README.md#运行条件)准备只读库目录及颜色资源。将 `SQ_LIB` 和 `TRIAL_SDPC` 分别设为该目录及允许本地读取的明场文件绝对路径。保持输入稳定，仅使用可信类路径。

```sh
export LD_LIBRARY_PATH="$SQ_LIB"
cp="example/example-sqray/target/example-sqray-1.jar"
cp="$cp:viewslide-core/target/viewslide-core-0.0.1-SNAPSHOT.jar"
cp="$cp:viewslide-dzi/target/viewslide-dzi-0.0.1-SNAPSHOT.jar"
cp="$cp:viewslide-provider/viewslide-sqray/target/viewslide-sqray-0.0.1-SNAPSHOT.jar"
for style in "" sqray.real sqray.gorgeous
do
  java --enable-native-access=ALL-UNNAMED -cp "$cp" \
    -Dsqray.library="$SQ_LIB/libsqrayslideservice.so" \
    -Dsqray.sample="$TRIAL_SDPC" -Dsqray.style="$style" \
    io.github.strongerwe.viewslide.example.SqrayExample
done
```

无风格时预期 `steps=[]`。两种风格须在本片上可区分，预期 `steps=[NATIVE_STATE]`。SDK 仍负责采样与 PNG 编码。仅需原图时保留空风格即可。示例不判定像素颜色是否正确，完整对照见[调色验证](../../viewslide-provider/viewslide-sqray/README.md#调色验证)。
