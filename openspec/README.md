# viewslide 的 OpenSpec 工作流

新变更默认使用 [viewslide-java](schemas/viewslide-java/schema.yaml)。[项目配置](config.yaml) 定义了 Java 25 阅片 SDK 的设计、验证和归档要求。

## 打开项目或升级 OpenSpec

在仓库根目录执行 `openspec doctor` 和 `openspec list`，确认根目录与在途变更。日常打开项目无需重新初始化。Codex 中的 `spec init`、`spec new`、`spec verify` 等仍按[项目快捷指令](../docs/Viewslide-Agent操作快捷指令.md#3-openspec-协作)执行。

本项目用 OpenSpec 2.5.0 验证过以下流程。`skillsScope: project` 将技能保留在项目内，Codex 从 `.agents/skills/` 读取，本地生成文件不随 Git 分发。

- **新检出且没有技能** 时，执行 `openspec init --scope project --tools codex`。保留已有的 `viewslide-java` 配置。
- **已有技能且升级过 CLI** 时，先执行 `openspec update --dry-run --json` 核对范围，再执行 `openspec update`。从旧版升级时由 CLI 迁移 `.codex/skills/` 下的 OpenSpec 技能。若当前会话仍显示旧入口，重新打开项目后再检查。

本次迁移保留了 propose、explore、apply、update、sync、archive 六个工作流，并新增 `$openspec` 入口。可用 `openspec config list` 核对本机启用的工作流。Maven 构建和示例不依赖这些技能。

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
openspec list --specs
openspec validate --all --strict
```

查看模板时要显式指定 `--schema viewslide-java`，否则 2.5.0 的 `templates` 命令默认展示内置的 `spec-driven`。首次归档前，`openspec list --specs` 可能为空，增量规格在对应变更的 `specs/` 下。

恢复工作时，将 `<change>` 替换为 `openspec list` 返回的变更名。

- `openspec status --change <change>` 检查五类规划材料。文件齐全后仍要核对用户确认记录和基线。
- `openspec instructions apply --change <change> --json` 读取实施进度和未完成任务。此命令只生成指引，不执行任务。
- `openspec validate <change> --strict` 检查变更格式。验收通过并归档后运行 `openspec validate --specs --strict` 校验主规格。
