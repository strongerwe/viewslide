"""在仓库根目录汇总本地工作日报与开发日记。"""

import argparse
import re
import sys
from datetime import date
from pathlib import Path


REPORTS = Path("docs/reports")
STUDY = Path("docs/study")
LIMITS = {"规划与搭建": (3, 5), "技术实现": (8, 10)}
BEGIN, END = "<!-- viewslide:begin -->", "<!-- viewslide:end -->"


def read_day(path, peer):
    body = path.read_text(encoding="utf-8")
    # 示例代码中的 Markdown 片段不参与标题、题目和待办计数。
    body = re.sub(r"^ {0,3}(`{3,}|~{3,})[^\n]*\n.*?^ {0,3}\1 *$", "（代码块）",
                  body, flags=re.M | re.S)
    prefix = f"# {path.stem} · "
    title = body.partition("\n")[0]
    if not title.startswith(prefix) or not title[len(prefix):].strip():
        raise ValueError(f"{path} 首行应为 {prefix}主题")
    if f"(../{peer.name}/{path.name})" not in body:
        raise ValueError(f"{path} 缺少指向 {peer / path.name} 的链接")
    return title[len(prefix):].strip(), body


def field(body, label):
    values = re.findall(rf"^\*\*{label}\*\* +(\S.*)$", body, re.M)
    if len(values) != 1:
        raise ValueError(f"应有一行「**{label}** 内容」")
    return values[0].strip()


def section(body, title):
    parts = re.split(rf"^## {title} *$", body, flags=re.M)
    if len(parts) != 2:
        raise ValueError(f"「## {title}」应出现一次")
    content = re.split(r"^## ", parts[1], maxsplit=1, flags=re.M)[0].strip()
    if not content:
        raise ValueError(f"「## {title}」应出现一次且有内容")
    return content


def check_study(body):
    kind = field(body, "类型")
    if kind not in LIMITS:
        raise ValueError("日记类型应为规划与搭建或技术实现")
    field(body, "可迁移的结论")
    section(body, "问题与原理")
    section(body, "复现实验")
    questions = re.split(r"^### ", section(body, "模拟面试题"), flags=re.M)[1:]
    low, high = LIMITS[kind]
    if not low <= len(questions) <= high:
        raise ValueError(f"{kind}应有 {low}–{high} 题，实际 {len(questions)} 题")
    for number, question in enumerate(questions, 1):
        answer = re.search(r"<details><summary>参考回答</summary>(.*?)</details>", question, re.S)
        if not re.match(rf"{number}\. +\S", question) or not answer:
            raise ValueError(f"检查第 {number} 题编号及折叠回答")
        if not re.split(r"^\*\*(?:追问|依据)\*\*", answer[1], flags=re.M)[0].strip():
            raise ValueError(f"第 {number} 题缺少参考回答正文")
        field(question, "追问")
        field(question, "依据")
    exercises = re.findall(r"^- \[[ xX]\] \S", section(body, "个人练习"), re.M)
    if not 1 <= len(exercises) <= 3:
        raise ValueError("个人练习应有 1–3 个勾选项")
    return kind, len(questions)


def summarize(day):
    if not re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", day):
        raise ValueError("文件名应为 YYYY-MM-DD.md")
    date.fromisoformat(day)
    name = f"{day}.md"
    title, report = read_day(REPORTS / name, STUDY)
    topic, note = read_day(STUDY / name, REPORTS)
    kind, count = check_study(note)
    for label in ("交付与验收", "技术复盘", "遗留问题"):
        section(report, label)
    conclusion = field(report, "今日结论")
    pending = re.search(r"^- \[ \] (.+)$", section(report, "次日待办"), re.M)
    digest = (f"## {day} · {title}\n\n"
              f"[工作日报]({REPORTS.as_posix()}/{name}) · [开发日记与 {count} 道题]({STUDY.as_posix()}/{name})\n\n"
              f"**今日结论** {conclusion}")
    if pending:
        digest += f"\n\n**次日优先** {pending[1]}"
    topic = topic.replace("|", r"\|")
    row = f"| [{day}]({name}) | {topic} | {kind} | {count} | [日报](../reports/{name}) |"
    return digest, row


def render():
    reports, notes = ({p.stem for p in folder.glob("[0-9]*.md")} for folder in (REPORTS, STUDY))
    if reports != notes:
        raise ValueError("日报与日记未配对 " + ", ".join(sorted(reports ^ notes)))
    if not reports:
        raise ValueError("未找到按日期配对的日报和日记")
    blocks = []
    rows = ["| 日期 | 学习主题 | 类型 | 题数 | 交付 |", "| --- | --- | --- | ---: | --- |"]
    for day in sorted(reports, reverse=True):
        try:
            block, row = summarize(day)
        except ValueError as exc:
            raise ValueError(f"{day} {exc}") from exc
        blocks.append(block)
        rows.append(row)
    return {Path("Daily-Work-Report.md"): "\n\n".join(blocks), STUDY / "README.md": "\n".join(rows)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="仅检查格式与汇总是否最新")
    args = parser.parse_args()
    updates = {}
    try:
        for path, content in render().items():
            old = path.read_text(encoding="utf-8")
            if old.count(BEGIN) != 1 or old.count(END) != 1 or old.index(BEGIN) > old.index(END):
                raise ValueError(f"{path} 汇总标记缺失、重复或顺序错误")
            new = old.partition(BEGIN)[0] + f"{BEGIN}\n\n{content}\n\n{END}" + old.partition(END)[2]
            if new != old:
                updates[path] = new
        if args.check and updates:
            raise ValueError("待更新 " + "、".join(map(str, updates)))
        for path, new in updates.items():
            path.write_text(new, encoding="utf-8")
            print(f"已更新 {path}")
    except (ValueError, OSError) as exc:
        print(exc, file=sys.stderr)
        return 1
    if not updates:
        print("日报汇总和日记索引已同步")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
