# viewslide 开发者规范

## Agent 快捷指令

用户在对话中直接下达快捷指令时，按[操作快捷指令手册](docs/Viewslide-Agent操作快捷指令.md)执行。引用、讨论和示例不触发操作。规划阶段先整理历史对接经验和候选方案，保留用户明确的工作范围。

## Java 类型注释

新建 Java 类型时，在类型声明上方添加 Javadoc。若声明带有注解，将 Javadoc 放在第一个注解之前。生产代码和测试代码均遵循此规范。

```java
/**
 * 分布式锁AOP实现类
 *
 * <p>类型：class；源文件：RedissonLockAspect.java</p>
 * <p>创建时间：2026/12/27 20:21</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/27
 */
```

- 用一句中文说明类型的具体用途。保留示例中的空行、段落标签和字段顺序。
- 类型按实际声明填写 `class`、`interface`、`enum`、`record` 或 `@interface`。源文件填写实际文件名，包含 `.java` 扩展名。
- 创建时间使用创建时的本地时间，格式为 `yyyy/MM/dd HH:mm`（24 小时制）。`@since` 填写同一天的日期，格式为 `yyyy/MM/dd`。后续修改保留原创建时间和 `@since`。
- 作者统一为 `@author stronger`，初始版本为 `@version 0.0.1`。
