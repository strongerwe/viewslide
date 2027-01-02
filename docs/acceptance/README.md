# SVS 与 SDPC 验收操作手册

在仓库根目录使用 JDK 25。只准备参考文件时，运行第一、二步即可，无需 Maven、原生库或切片。正式验收分别记录 5.2、6.2 和 6.3 的结果，见[验收报告模板](report.md)。

## 1. 准备独立标定

把 [SVS 模板](svs.properties.example)或 [SDPC 模板](sdpc.properties.example)复制到仓库外的受控目录，在副本中填写。文件按 Java Properties 解析，键名和值使用 ASCII，每个键只出现一次。路径用本地变量传入，请勿将文件名、路径、标签、条码或个人信息写进清单。

正式清单使用 `purpose=acceptance`。样本管理方核实本次用途的授权和脱敏后，才能分别填写 `authorized=true`、`deidentified=true`。预检只能验证声明。仅供试读的样本使用独立的 `purpose=trial` 清单，不能改标用于验收。

在首次运行 SDK 之前，独立记录脱敏样本代号、标定来源、工具版本、平台、窗口坐标、预期结果和容差，在受控环境保留版本记录。禁止从被测插件的输出回填预期值。出现差异时保留失败记录，核实原因后再分别复测。

### 5.2 · OpenSlide / Aperio SVS

- 按 [OpenSlide 字段说明](../../viewslide-provider/viewslide-openslide/README.md#试读与验收)登记原图和第 0、1 层尺寸。每层选择有区分度的区域，记录用原图像素表示的左上角 `x,y` 和正方形边长 `span`，两个窗口都须完全在图内。
- 选择使输出 1 × 1 时命中目标层的边长。边长应不小于目标层的实际下采样倍数，并小于下一层的实际倍数（如有）。第 1 层边长应大于第 0 层。实际倍数及选层还需读片确认。
- 按覆盖面积计算标记的源 RGB8，另登记最高 DZI 层最后一个有效像素、缩略图有无及每通道容差 0 至 4。使用六位十六进制 RGB，不带前缀。不要将 ICC 显示转换后的值当作源通道参考。正式入口只接受 Aperio。Hamamatsu NDPI 仅可试读。

### 6.2 与 6.3 · Sqray / 明场 SDPC

- 记录实际层数、原生块宽高、两个方向的像素间距和物镜倍率。块宽高至少 128，间距和倍率为有限正数，绝对容差均为 0.000001。按实际层数复制完整段并连续编号，首层从 0 开始。
- 本套对照使用至少两层、步长为 `2^shift` 的金字塔。首层 `shift=0`，之后严格递增。每层填写扣除右下补白的尺寸。对照要求本层宽高乘步长等于原图宽高，保证右下完整 ROI 和向上取整的 DZI 网格使用同一边界。其他网格需另选参考窗口，预检失败不能据此推断插件读片失败。
- 按[窗口坐标表](../../viewslide-provider/viewslide-sqray/README.md#本地试读与验收分开运行)取得每层两块相邻原生块、跨块区域、右下区域、内部及右下 PNG 对应的像素。按行拼接紧密的 RGB8 字节，计算 64 位小写十六进制 SHA-256。像素容差为 0。对照 PNG 时先解码，不对压缩文件求摘要。
- 只检查基础读取时可留空或省略 `color.*`。验证调色时按[原厂参考获取方法](../../viewslide-provider/viewslide-sqray/README.md#调色验证)，在 SDK 之外使用相同库、资源和参数，为每层的 `tile`、`cross`、`interior` 各登记 Real、Gorgeous 两份摘要。每类窗口至少要有一层能区分原图和两种风格。

## 2. 独立预检

将 `SVS_REF`、`SDPC_REF` 设为各自清单的绝对路径。按目标选择命令，每行都可独立运行。

```sh
java scripts/java/acceptance/CheckReference.java verify-openslide "$SVS_REF"
java scripts/java/acceptance/CheckReference.java verify-sqray "$SDPC_REF"
java scripts/java/acceptance/CheckReference.java verify-sqray "$SDPC_REF" --color
```

试读时将入口分别换成 `trial-openslide`、`trial-sqray`，并使用对应的试读清单。仅 Sqray 支持 `--color`。预检返回 0 表示清单通过。返回非零时先处理用途、缺项、重复键、数值范围、几何或摘要错误。错误信息使用固定提示或字段名，不输出原始内容。预检不核实真实授权、参考来源、库版本、切片格式或像素。

只想测试流程时运行 `python3 scripts/check-references.py`。脚本在临时目录用合成值填充两个模板，覆盖正常和拒绝路径，检查输出不包含占位路径或参考值，退出后清理副本。

## 3. 在对应平台执行验收

仅在样本管理方已确认授权和脱敏、独立标定完成后运行。选择与样本相符的命令。下列命令从仓库根目录构建所需模块。集成测试在加载原生库之前再次校验本次读入的清单。不要混用同一插件的试读与验收 profile，不要跳过测试。

**5.2**　按[绑定准备说明](../../viewslide-provider/viewslide-openslide/README.md#准备绑定并验证)安装 Java 绑定。将 `LIBRARY` 和 `SVS` 分别设为匹配的 OpenSlide 动态库与验收切片的绝对路径。

```sh
./mvnw -Pverify-openslide clean verify \
  -Dopenslide.library="$LIBRARY" -Dopenslide.sample="$SVS" -Dopenslide.reference="$SVS_REF"
```

**6.2 和 6.3**　按[运行条件](../../viewslide-provider/viewslide-sqray/README.md#运行条件)准备 Linux ARM64 的库目录 `SQ_LIB`、验收切片 `SDPC` 和清单。第一条 Maven 命令检查基础读取，第二条还要求校正资源并检查两种风格。每轮 `clean` 前在受控环境记录上一轮结果。

```sh
export LD_LIBRARY_PATH="$SQ_LIB"
./mvnw -Pverify-sqray clean verify \
  -Dsqray.library="$SQ_LIB/libsqrayslideservice.so" \
  -Dsqray.sample="$SDPC" -Dsqray.reference="$SDPC_REF"

./mvnw -Pverify-sqray clean verify -Dsqray.checkColor=true \
  -Dsqray.library="$SQ_LIB/libsqrayslideservice.so" \
  -Dsqray.sample="$SDPC" -Dsqray.reference="$SDPC_REF"
```

## 4. 判定与留证

检查本轮 Maven 退出状态和对应插件的 `target/surefire-reports`。要求指定用例实际执行、无失败、无错误、未跳过，并核对本轮输出。将脱敏汇总填入[报告](report.md)。

| 任务 | 正式用例与输出 | 需单独确认 |
| --- | --- | --- |
| 5.2 | `ReferenceTest.svs`，`OpenSlide acceptance` | 两层位置、右下边缘、缩略图有无、重复关闭与资源归零 |
| 6.2 | `SqrayReferenceIT.authorizedSample`，`Sqray acceptance:` | 各层原点、跨块、右下、PNG、缩放及原图复读，JPEG 仅验证解码与尺寸 |
| 6.3 | 同一用例另有 `Sqray acceptance color` | 两种风格的区域和 PNG、逐次复位、并发和缓存隔离。当前软件 gamma 及不支持的组合应明确拒绝 |

只有基础输出时，6.3 保持未验证。几何错误、超容差、串色、未释放资源或未执行指定测试均不能计为通过。试读、合成和故障注入分别记录。对外仅发布已验证的格式变体、平台和版本组合，保留未覆盖项。命令行、进程环境、原始清单、测试日志及构建目录留在受控环境。

## 工程回归

需要复核 Maven 入口时，先在同一个本地仓库安装同版核心、DZI 和测试工具，供单模块拒绝用例解析依赖。OpenSlide 检查另需已安装的 Java 绑定。以下脚本对实际验收入口只使用占位输入。

```sh
./mvnw clean install
python3 scripts/check-openslide.py
python3 scripts/check-sqray.py
```
