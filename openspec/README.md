# viewslide 的 OpenSpec 工作流

新变更默认使用 [viewslide-java](schemas/viewslide-java/schema.yaml)。[项目配置](config.yaml) 定义了 Java 25 阅片 SDK 的设计、验证和归档要求。

## 在 Codex 中发起变更

例如，要讨论切片尺寸查询，可以输入以下需求。

> $openspec-propose 为 SDK 设计切片尺寸查询能力。说明宽高的单位、适用层级和失败行为。先给我看提案、规格和设计。

1. 在 `openspec/changes/<change>/` 下写提案，再并行编写增量规格和设计。用同一组验收编号（如 `AC-001`）关联场景、设计、任务和评审证据。
2. 用户确认当前版本后，记录 `design-confirmation.md` 和确认基线，再生成 `tasks.md`。OpenSpec 根据文件是否存在判断进度，实施前还需核对确认依据和文件内容。
3. 用 `$openspec-apply-change` 按任务实施。验证通过后勾选任务，将评审结果记入 `review.md`。验收通过后用 `$openspec-archive-change` 归档并核对主规格。

## 在仓库根目录检查

```sh
openspec schema validate viewslide-java
openspec templates --schema viewslide-java
openspec list
openspec list --specs
```

已有变更时，将 `<change>` 替换为实际变更名。用 `openspec status --change <change>` 查看进度，用 `openspec validate <change> --strict` 校验变更。归档后运行 `openspec validate --specs --strict` 校验主规格。
