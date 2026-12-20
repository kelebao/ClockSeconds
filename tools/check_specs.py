#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Check ClockSeconds spec routing consistency.

Run from any cwd. Exits non-zero on failure so pre-commit/CI can block bad commits.
"""
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
SPECS = ROOT / "docs" / "specs"
QUICK = ROOT / "工程速查.md"
AGENTS = ROOT / "AGENTS.md"
README = ROOT / "README.md"
TEMPLATE = ROOT / "deliverables" / "通用-工程速查模板.md"

REQUIRED_QUICK_TERMS = [
    "改状态栏图标",
    "改桌面组件",
    "构建与出包",
    "发版",
    "判断“是否修好”",
    "临时文件、截图和清理",
    "快速命令",
    "收尾与清理规则",
    "默认不做逐任务清理记录",
    "删除前必须列出完整清单，未经用户确认不得执行",
    "repo_cleanup.sh --audit",
    "项目目录组织规则",
    "源码、构建脚本、规范文档保持在固定路径，不因日期变化而移动",
    "临时验证文件规则",
    "浏览器 trace / HAR / 性能 trace",
    "不能只看 output、qa、test 等目录名",
]

NEW_SPEC_RULE_TERMS = [
    "新建规范触发条件",
    "不要新建规范的情况",
    "新建规范前必须暂停并提示用户手动确认",
    "只有用户明确确认后，才允许创建文件",
]

AGENTS_RULE_TERMS = [
    "项目目录组织规则",
    "源码、构建脚本、规范文档保持在固定路径，不因日期变化而移动",
    "临时验证文件规则",
    "浏览器 trace / HAR / 性能 trace",
    "不能只看 output、qa、test 等目录名",
]

STALE_PATHS = [
    "docs/README_",
    "docs/当前版本说明.md",
    "docs/发布规范.md",
    "docs/出包规范-debug-release.md",
    "docs/项目铁律与判定约定.md",
    "docs/状态栏图标兼容原则.md",
    "docs/防负优化-状态栏图标上色.md",
    "docs/组件省电规范.md",
    "docs/specs/工程速查.md",
]

BINARY_SUFFIXES = {
    ".png", ".jpg", ".jpeg", ".gif", ".webp", ".apk", ".p12", ".pfx",
    ".jks", ".db", ".pyc", ".jar", ".so", ".dll", ".exe", ".zip",
}


def fail(message):
    print("ERROR: " + message, file=sys.stderr)
    raise SystemExit(1)


def read_text(path):
    try:
        return path.read_text(encoding="utf-8")
    except FileNotFoundError:
        fail("missing file: " + str(path))
    except UnicodeDecodeError:
        fail("not UTF-8 text: " + str(path))


def markdown_doc_links(text):
    links = []
    i = 0
    while True:
        i = text.find("](", i)
        if i < 0:
            return links
        j = text.find(")", i + 2)
        if j < 0:
            return links
        target = text[i + 2:j].strip()
        if target.startswith("<") and target.endswith(">"):
            target = target[1:-1]
        target = target.split("#", 1)[0].split("?", 1)[0]
        if target.startswith("docs/"):
            links.append(target)
        i = j + 1


def tracked_text_files():
    raw = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT)
    files = []
    for item in raw.split(b"\0"):
        if not item:
            continue
        path = ROOT / item.decode("utf-8")
        if path.suffix.lower() in BINARY_SUFFIXES or not path.is_file():
            continue
        files.append(path)
    for extra in [AGENTS, QUICK, TEMPLATE]:
        if extra.is_file() and extra not in files:
            files.append(extra)
    return files


def main():
    if not SPECS.is_dir():
        fail("docs/specs directory not found")

    agents_text = read_text(AGENTS)
    quick_text = read_text(QUICK)

    if "工程速查.md" not in agents_text:
        fail("AGENTS.md does not reference docs/specs/工程速查.md")
    if "按任务读取规范" not in agents_text:
        fail("AGENTS.md missing section: 按任务读取规范")
    if "规范维护" not in agents_text:
        fail("AGENTS.md missing section: 规范维护")

    template_text = read_text(TEMPLATE)
    for label, text in [("AGENTS.md", agents_text), ("通用-工程速查模板.md", template_text)]:
        for term in NEW_SPEC_RULE_TERMS:
            if term not in text:
                fail(label + " missing new-spec rule term: " + term)

    for term in AGENTS_RULE_TERMS:
        if term not in agents_text:
            fail("AGENTS.md missing rule term: " + term)

    for term in REQUIRED_QUICK_TERMS:
        if term not in quick_text:
            fail("工程速查.md missing route term: " + term)

    specs = sorted(p.name for p in SPECS.glob("*.md") if p.name != "工程速查.md")
    if not specs:
        fail("no spec files found under docs/specs")
    missing_routes = [name for name in specs if name not in quick_text]
    if missing_routes:
        fail("工程速查.md missing routes: " + ", ".join(missing_routes))

    checked_links = 0
    for source in [README, AGENTS, QUICK]:
        text = read_text(source)
        for link in markdown_doc_links(text):
            checked_links += 1
            if not (ROOT / link).exists():
                fail(str(source.relative_to(ROOT)) + " has broken docs link: " + link)

    stale_hits = []
    for path in tracked_text_files():
        if path.relative_to(ROOT).as_posix() == "tools/check_specs.py":
            continue
        try:
            text = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue
        for stale in STALE_PATHS:
            if stale in text:
                stale_hits.append(str(path.relative_to(ROOT)) + " -> " + stale)
    if stale_hits:
        fail("stale moved-doc paths found:\n  " + "\n  ".join(stale_hits))

    print("[check_specs] specs=%d routed=%d links=%d stale=0" % (len(specs), len(specs), checked_links))
    print("[check_specs] OK")


if __name__ == "__main__":
    main()
