"""用临时目录验证日报汇总，不接触仓库中的真实日记。"""

import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


SCRIPT = Path(__file__).with_name("daily.py").resolve()
SHELL = "手写前言\n<!-- viewslide:begin -->\n\n<!-- viewslide:end -->\n手写后记\n"


class DailyTest(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.reports = self.root / "docs/reports"
        self.study = self.root / "docs/study"
        self.reports.mkdir(parents=True)
        self.study.mkdir()
        self.digest = self.root / "Daily-Work-Report.md"
        self.index = self.study / "README.md"
        for path in (self.digest, self.index):
            path.write_text(SHELL, encoding="utf-8")

    def run_daily(self, *args, status=0):
        result = subprocess.run([sys.executable, str(SCRIPT), *args], cwd=self.root,
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, status, result.stderr)
        return result.stderr

    def day(self, date, count=3, kind="规划与搭建"):
        report = self.reports / f"{date}.md"
        note = self.study / f"{date}.md"
        report.write_text(
            f"# {date} · 读片规划\n\n[开发日记](../study/{date}.md)\n\n"
            "**今日结论** 已核对坐标。\n\n## 交付与验收\n见 AC-02。\n"
            "## 技术复盘\n先看单位。\n## 遗留问题\n缺实片。\n"
            "## 次日待办\n- [x] 已完成\n- [ ] 比较标记\n", encoding="utf-8")
        questions = "".join(
            f"### {i}. 如何定位？\n<details><summary>参考回答</summary>\n"
            "查看原点。\n\n**追问** 单位呢？\n\n**依据** AC-02\n</details>\n\n"
            for i in range(1, count + 1))
        note.write_text(f"# {date} · 几何与采样\n\n[工作日报](../reports/{date}.md)\n\n"
                        f"**类型** {kind}\n\n**可迁移的结论** 对齐坐标。\n"
                        "## 问题与原理\n单位不同。\n## 复现实验\n查看标记。\n"
                        f"## 模拟面试题\n{questions}"
                        "## 个人练习\n- [x] 口述\n\n我的批注\n", encoding="utf-8")
        return report, note

    def test_backfill_orders_dates_and_preserves_sources_and_manual_text(self):
        report, note = self.day("2027-01-01", 8, "技术实现")
        self.run_daily()
        self.day("2026-12-31")
        original = report.read_bytes(), note.read_bytes()
        self.run_daily()
        digest = self.digest.read_text(encoding="utf-8")
        index = self.index.read_text(encoding="utf-8")
        for output in (digest, index):
            self.assertIn("2027-01-01", output)
            self.assertIn("2026-12-31", output)
            self.assertLess(output.index("2027-01-01"), output.index("2026-12-31"))
            self.assertTrue(output.startswith("手写前言"))
            self.assertTrue(output.endswith("手写后记\n"))
        self.assertIn("已核对坐标。", digest)
        self.assertIn("比较标记", digest)
        self.assertNotIn("已完成", digest)
        self.assertIn("(docs/reports/2027-01-01.md)", digest)
        self.assertIn("(docs/study/2027-01-01.md)", digest)
        self.assertIn("[2027-01-01](2027-01-01.md)", index)
        self.assertIn("几何与采样", index)
        self.assertIn("| 8 |", index)
        self.assertEqual(original, (report.read_bytes(), note.read_bytes()))

    def test_check_is_read_only_and_same_day_updates_without_duplicates(self):
        report, _ = self.day("2026-12-28")
        self.run_daily("--check", status=1)
        self.assertEqual(self.digest.read_text(encoding="utf-8"), SHELL)
        self.run_daily()
        report.write_text(report.read_text(encoding="utf-8").replace("已核对坐标", "已复核"),
                          encoding="utf-8")
        self.run_daily("--check", status=1)
        self.run_daily()
        before = self.digest.read_bytes(), self.index.read_bytes()
        self.run_daily()
        self.run_daily("--check")
        self.assertEqual(before, (self.digest.read_bytes(), self.index.read_bytes()))
        digest = self.digest.read_text(encoding="utf-8")
        self.assertEqual(digest.count("## 2026-12-28"), 1)
        self.assertIn("已复核", digest)
        self.assertNotIn("已核对坐标", digest)

    def test_orphan_day_reports_date_without_overwriting(self):
        self.day("2026-12-27")
        (self.reports / "2026-12-28.md").write_text("未配对", encoding="utf-8")
        self.assertIn("2026-12-28", self.run_daily(status=1))
        self.assertEqual(self.index.read_text(encoding="utf-8"), SHELL)

    def test_wrong_count_for_day_type_is_rejected(self):
        for count, kind in [(2, "规划与搭建"), (6, "规划与搭建"), (7, "技术实现"), (11, "技术实现")]:
            with self.subTest(count=count, kind=kind):
                self.day("2026-12-28", count, kind)
                self.assertIn("题", self.run_daily(status=1))

    def test_invalid_calendar_date_is_rejected(self):
        self.day("2026-02-29")
        self.assertIn("2026-02-29", self.run_daily(status=1))

    def test_fenced_examples_are_not_real_todos_or_questions(self):
        report, note = self.day("2026-12-28", 5)
        example = "```markdown\n### 4. 示例\n- [ ] 伪待办\n```\n"
        for path, heading in ((report, "## 次日待办\n"), (note, "## 模拟面试题\n")):
            body = path.read_text(encoding="utf-8").replace(heading, heading + example)
            path.write_text(body, encoding="utf-8")
        self.run_daily()
        self.assertNotIn("伪待办", self.digest.read_text(encoding="utf-8"))
        self.assertIn("| 5 |", self.index.read_text(encoding="utf-8"))

    def test_questions_without_actual_answers_or_experiment_are_rejected(self):
        for missing in ("查看原点。", "## 复现实验", "**可迁移的结论**", "## 问题与原理"):
            with self.subTest(missing=missing):
                _, note = self.day("2026-12-28")
                body = note.read_text(encoding="utf-8").replace(missing, "", 1)
                note.write_text(body, encoding="utf-8")
                self.run_daily(status=1)

    def test_malformed_input_does_not_partially_update(self):
        for case in ("标题日期", "缺少依据", "缺少练习", "缺少互链", "缺少结论", "缺少复盘", "索引标记"):
            with self.subTest(case=case):
                report, note = self.day("2026-12-28")
                path, old = {
                    "标题日期": (report, "# 2026-12-28"),
                    "缺少依据": (note, "**依据**"),
                    "缺少练习": (note, "- [x] 口述"),
                    "缺少互链": (note, "../reports/2026-12-28.md"),
                    "缺少结论": (report, "**今日结论**"),
                    "缺少复盘": (report, "## 技术复盘"),
                    "索引标记": (self.index, "<!-- viewslide:end -->"),
                }[case]
                path.write_text(path.read_text(encoding="utf-8").replace(old, "", 1), encoding="utf-8")
                self.run_daily(status=1)
                self.assertEqual(self.digest.read_text(encoding="utf-8"), SHELL)


if __name__ == "__main__":
    unittest.main()
