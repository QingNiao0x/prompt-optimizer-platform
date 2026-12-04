#!/usr/bin/env python3
"""把 README 的 190 个原文块排成单个 HTML，保留原文顺序与全部图片。"""
from __future__ import annotations

import html
import json
import os
import re
import sys
import struct

BASE = r"E:\MyProject\prompt-optimizer-platform\output\0e8a65f4-3d7a-4c1b-9d0e-4f6b2a1c8d55"
BLOCKS_PATH = os.path.join(BASE, "sources", "source_blocks.json")
TYPESET_PATH = os.path.join(BASE, "stage2", "intermediate", "typeset.html")
FORMATTED_PATH = os.path.join(BASE, "stage2", "formatted-prompt-optimizer-platform.html")

blocks = json.load(open(BLOCKS_PATH, encoding="utf-8"))

CSS = r"""
:root {
  --ff-heading: "微软雅黑", "Microsoft YaHei", "PingFang SC", sans-serif;
  --ff-body: "微软雅黑", "Microsoft YaHei", "PingFang SC", sans-serif;
  --ff-code: "Consolas", "Courier New", monospace;
  --fs-title: 27pt;
  --fs-h1: 22pt;
  --fs-h2: 18pt;
  --fs-h3: 14pt;
  --fs-body: 12pt;
  --fs-lead: 13pt;
  --fs-small: 10pt;
  --fs-caption: 9.5pt;
  --fs-table: 10.5pt;
  --fs-code: 9pt;
  --lh-body: 1.75;
  --lh-heading: 1.35;
  --lh-code: 1.45;
  --fw-heading: 700;
  --fw-body: 400;
  --fw-bold: 700;
  --color-primary: #1565C0;
  --color-primary-dark: #0D47A1;
  --color-text: #212121;
  --color-heading: #1A237E;
  --color-muted: #616161;
  --color-border: #D9E2EC;
  --color-surface: #F5F8FC;
  --color-surface-strong: #EAF2FB;
  --color-table-head: #1565C0;
  --color-table-head-text: #FFFFFF;
  --color-table-alt: #F7FAFD;
  --color-code-bg: #F4F6F8;
  --color-code-text: #24313F;
  --color-white: #FFFFFF;
  --color-strong: #0D47A1;
  --spacing-paragraph: 8pt;
  --spacing-block: 14pt;
  --spacing-section: 26pt;
  --spacing-subsection: 18pt;
  --spacing-page-x: 2.3cm;
  --spacing-page-top: 2.4cm;
  --spacing-page-bottom: 2.2cm;
  --radius-card: 4pt;
  --page-content-width: 16cm;
}

@page {
  size: A4;
  margin: var(--spacing-page-top) var(--spacing-page-x) var(--spacing-page-bottom);
  @bottom-center { content: counter(page); }
}

html, body {
  margin: 0;
  padding: 0;
}

body {
  max-width: var(--page-content-width);
  margin-left: auto;
  margin-right: auto;
  background: var(--color-white);
  color: var(--color-text);
  font-family: var(--ff-body);
  font-size: var(--fs-body);
  line-height: var(--lh-body);
}

section[role="body"] {
  width: 100%;
}

h1, h2, h3, h4 {
  font-family: var(--ff-heading);
  line-height: var(--lh-heading);
  font-weight: var(--fw-heading);
}

h1.doc-title {
  margin: 0 0 var(--spacing-block) 0;
  padding: 22pt 20pt;
  background: var(--color-primary);
  color: var(--color-white);
  font-size: var(--fs-title);
  letter-spacing: 0.5pt;
  text-align: left;
  border-radius: var(--radius-card);
}

h2 {
  margin: var(--spacing-section) 0 var(--spacing-block) 0;
  padding-bottom: 5pt;
  color: var(--color-heading);
  font-size: var(--fs-h2);
  border-bottom: 1.5pt solid var(--color-primary);
  text-align: left;
  text-indent: 0;
}

h3 {
  margin: var(--spacing-subsection) 0 8pt 0;
  color: var(--color-primary-dark);
  font-size: var(--fs-h3);
  text-align: left;
  text-indent: 0;
}

p {
  margin: 0 0 var(--spacing-paragraph) 0;
  color: var(--color-text);
  font-family: var(--ff-body);
  font-size: var(--fs-body);
  line-height: var(--lh-body);
  text-align: justify;
  text-indent: 2em;
}

p.label {
  margin-top: 12pt;
  color: var(--color-primary-dark);
  font-weight: var(--fw-bold);
  text-indent: 0;
  text-align: left;
}

p.summary-lead {
  margin-bottom: 8pt;
  color: var(--color-heading);
  font-size: var(--fs-lead);
  font-weight: var(--fw-bold);
  line-height: 1.55;
  text-indent: 0;
  text-align: left;
}

p.summary-text, p.summary-meta {
  text-indent: 0;
  text-align: left;
}

p.summary-meta {
  margin-top: 4pt;
  color: var(--color-primary-dark);
}

p.stage-note {
  margin-top: 10pt;
  margin-bottom: 0;
  padding-top: 8pt;
  border-top: 0.5pt solid var(--color-border);
  color: var(--color-muted);
  font-size: var(--fs-small);
  line-height: 1.65;
  text-indent: 0;
  text-align: left;
}

strong {
  color: var(--color-strong);
  font-weight: var(--fw-bold);
}

em {
  color: var(--color-muted);
}

a {
  color: var(--color-primary);
  text-decoration: underline;
}

code {
  padding: 0 2pt;
  background: var(--color-code-bg);
  color: var(--color-code-text);
  font-family: var(--ff-code);
  font-size: var(--fs-table);
}

table {
  width: 100%;
  border-collapse: collapse;
  margin: 4pt 0 var(--spacing-block) 0;
}

table.executive-summary {
  margin-top: 0;
  margin-bottom: var(--spacing-block);
  background: var(--color-surface);
  border-top: 4pt solid var(--color-primary);
  border-bottom: 0.5pt solid var(--color-border);
}

table.executive-summary td {
  padding: 14pt 16pt 12pt 16pt;
  background: var(--color-surface);
}

table.executive-summary p {
  margin-bottom: 6pt;
}

table.data-table {
  margin-top: 8pt;
  margin-bottom: var(--spacing-block);
}

table.data-table th {
  padding: 6pt 7pt;
  background: var(--color-table-head);
  color: var(--color-table-head-text);
  border: 0.5pt solid var(--color-table-head);
  font-family: var(--ff-heading);
  font-size: var(--fs-table);
  font-weight: var(--fw-bold);
  line-height: 1.45;
  text-align: left;
  text-indent: 0;
}

table.data-table td {
  padding: 5pt 7pt;
  border: 0.5pt solid var(--color-border);
  color: var(--color-text);
  font-family: var(--ff-body);
  font-size: var(--fs-table);
  line-height: 1.55;
  text-align: left;
  text-indent: 0;
  vertical-align: top;
}

table.data-table tr.row-alt td {
  background: var(--color-table-alt);
}

table.data-table td code {
  font-size: var(--fs-code);
}

ul.bullets {
  margin: 4pt 0 var(--spacing-paragraph) 0;
  padding-left: 1.6em;
}

ul.bullets li {
  margin: 0 0 5pt 0;
  color: var(--color-text);
  font-family: var(--ff-body);
  font-size: var(--fs-body);
  line-height: var(--lh-body);
  text-align: justify;
}

p.step {
  margin: 0 0 6pt 0;
  padding-left: 2.2em;
  text-indent: -2.2em;
  text-align: justify;
}

span.step-number {
  display: inline-block;
  min-width: 1.8em;
  color: var(--color-primary);
  font-weight: var(--fw-bold);
}

figure.doc-figure {
  margin: 8pt 0 var(--spacing-block) 0;
  padding: 0;
}

figure.doc-figure p.figure-image {
  margin: 0;
  text-align: center;
  text-indent: 0;
}

figure.doc-figure img {
  max-width: 100%;
  height: auto;
}

figure.doc-figure p.figure-caption {
  margin: 5pt 0 0 0;
  color: var(--color-muted);
  font-size: var(--fs-caption);
  line-height: 1.55;
  text-align: center;
  text-indent: 0;
}

table.code-block {
  margin: 6pt 0 var(--spacing-block) 0;
  border: 0.5pt solid var(--color-border);
  background: var(--color-code-bg);
}

table.code-block td {
  padding: 9pt 10pt;
  background: var(--color-code-bg);
}

p.code-line {
  margin: 0;
  color: var(--color-code-text);
  font-family: var(--ff-code);
  font-size: var(--fs-code);
  line-height: var(--lh-code);
  text-align: left;
  text-indent: 0;
  white-space: pre-wrap;
  word-break: break-all;
}
"""

HTML_TEMPLATE = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="docx-page-size" content="A4">
<title>Prompt Optimizer Platform 项目说明</title>
<style>
__CSS__
</style>
</head>
<body>
<section role="body">
__BODY__
</section>
</body>
</html>
"""

INLINE_RE = re.compile(r"(`[^`\n]+`|\[[^\]\n]+\]\([^)\n]+\)|\*\*[^*\n]+\*\*|\*[^*\n]+\*)")


def inline(text: str) -> str:
    parts: list[str] = []
    pos = 0
    for m in INLINE_RE.finditer(text):
        parts.append(html.escape(text[pos:m.start()], quote=False))
        tok = m.group(0)
        if tok.startswith("`"):
            parts.append("<code>%s</code>" % html.escape(tok[1:-1], quote=False))
        elif tok.startswith("["):
            lm = re.match(r"\[([^\]]+)\]\(([^)]+)\)$", tok)
            if lm:
                label_text = lm.group(1)
                href_text = lm.group(2)
                # 外部 http(s) 链接改为内联文本，避免把网络资源写入 Word 文档。
                if re.match(r"^https?://", href_text, re.I):
                    if label_text.strip() == href_text.strip():
                        parts.append(html.escape(label_text, quote=False))
                    else:
                        parts.append(
                            "%s（%s）"
                            % (inline(label_text), html.escape(href_text, quote=False))
                        )
                else:
                    label = inline(label_text)
                    href = html.escape(href_text, quote=True)
                    parts.append('<a href="%s">%s</a>' % (href, label))
            else:
                parts.append(html.escape(tok, quote=False))
        elif tok.startswith("**"):
            parts.append("<strong>%s</strong>" % inline(tok[2:-2]))
        elif tok.startswith("*"):
            parts.append("<em>%s</em>" % inline(tok[1:-1]))
        else:
            parts.append(html.escape(tok, quote=False))
        pos = m.end()
    parts.append(html.escape(text[pos:], quote=False))
    return "".join(parts)


def is_separator_row(cells: list[str]) -> bool:
    return bool(cells) and all(re.fullmatch(r":?-{2,}:?", c.strip()) for c in cells)


def split_row(line: str) -> list[str]:
    s = line.strip()
    if s.startswith("|"):
        s = s[1:]
    if s.endswith("|"):
        s = s[:-1]
    return [c.strip() for c in s.split("|")]


def table_html(text: str) -> str:
    rows = []
    for line in text.splitlines():
        if not line.strip():
            continue
        if "|" not in line:
            continue
        cells = split_row(line)
        if is_separator_row(cells):
            continue
        rows.append(cells)
    if not rows:
        return "<p>%s</p>" % inline(text)
    width = max(len(r) for r in rows)
    rows = [r + [""] * (width - len(r)) for r in rows]
    head, body = rows[0], rows[1:]
    out = ['<table class="data-table">', "<thead><tr>"]
    for cell in head:
        out.append("<th>%s</th>" % inline(cell))
    out.append("</tr></thead><tbody>")
    for idx, row in enumerate(body):
        cls = ' class="row-alt"' if idx % 2 == 1 else ""
        out.append("<tr%s>" % cls)
        for cell in row:
            out.append("<td>%s</td>" % inline(cell))
        out.append("</tr>")
    out.append("</tbody></table>")
    return "\n".join(out)


def unordered_list_html(lines: list[str]) -> str:
    out = ['<ul class="bullets">']
    for line in lines:
        content = re.sub(r"^\s*[-*]\s+", "", line).strip()
        if content:
            out.append("<li>%s</li>" % inline(content))
    out.append("</ul>")
    return "\n".join(out)


def ordered_steps_html(lines: list[str]) -> str:
    out = []
    for line in lines:
        m = re.match(r"^\s*(\d+)\.\s+(.*)$", line)
        if not m:
            continue
        out.append(
            '<p class="step"><span class="step-number">%s.</span>%s</p>'
            % (m.group(1), inline(m.group(2).strip()))
        )
    return "\n".join(out)


def image_width(path: str) -> int:
    base = os.path.basename(path).lower()
    portrait = {"three-features.png", "quick-start-steps.png"}
    if base in portrait:
        return 360
    if base == "plan-mode-flow.png":
        return 500
    return 560


def image_figure(block: dict) -> tuple[str, str, str] | None:
    m = re.search(r'src="([^"]+)"', block.get("html", ""))
    if not m:
        return None
    path = m.group(1).replace("\\", "/")
    alt = re.search(r'alt="([^"]*)"', block.get("html", ""))
    width = image_width(path)
    alt_text = html.escape(alt.group(1) if alt else "", quote=True)
    fig = (
        '<figure class="doc-figure">\n'
        '<p class="figure-image"><img src="%s" alt="%s" width="%d"></p>\n'
        '</figure>'
        % (html.escape(path, quote=True), alt_text, width)
    )
    return fig, path, alt_text


def is_caption(text: str) -> bool:
    s = text.strip()
    return bool(re.fullmatch(r"\*[^*\n]+\*", s))


def caption_html(text: str) -> str:
    return '<p class="figure-caption">%s</p>' % inline(text.strip()[1:-1])


def code_table(group: list[dict]) -> str:
    raw_lines: list[str] = []
    for b in group:
        raw_lines.extend((b.get("text") or "").splitlines())
    while raw_lines and not raw_lines[0].strip():
        raw_lines.pop(0)
    if raw_lines and raw_lines[0].lstrip().startswith("```"):
        raw_lines.pop(0)
    while raw_lines and not raw_lines[-1].strip():
        raw_lines.pop()
    if raw_lines and raw_lines[-1].strip() == "```":
        raw_lines.pop()
    out = ['<table class="code-block"><tbody><tr><td>']
    if not raw_lines:
        raw_lines = [""]
    for line in raw_lines:
        escaped = html.escape(line, quote=False).replace(" ", "&nbsp;")
        out.append('<p class="code-line">%s</p>' % (escaped if escaped else "&nbsp;"))
    out.append("</td></tr></tbody></table>")
    return "\n".join(out)


body_parts: list[str] = []
i = 0
summary_started = False

while i < len(blocks):
    b = blocks[i]
    bid = b["id"]
    btype = b.get("type")
    text = b.get("text") or ""
    comments = "<!-- src:%s -->" % bid

    if btype == "heading":
        level = int(b.get("level") or 2)
        classes = ' class="doc-title"' if level == 1 else ""
        body_parts.append("%s\n<h%d%s>%s</h%d>" % (comments, level, classes, inline(text.strip()), level))
        i += 1
        continue

    if btype == "image":
        fig_data = image_figure(b)
        if not fig_data:
            i += 1
            continue
        fig, _, _ = fig_data
        extra_comment = ""
        if i + 1 < len(blocks) and blocks[i + 1].get("type") == "paragraph" and is_caption(blocks[i + 1].get("text", "")):
            cap = blocks[i + 1]
            extra_comment = "\n<!-- src:%s -->" % cap["id"]
            fig = fig.replace("</figure>", "\n%s\n</figure>" % caption_html(cap.get("text", "")))
            i += 1
        body_parts.append("%s%s\n%s" % (comments, extra_comment, fig))
        i += 1
        continue

    # 原文首部：标题 + 摘要区
    if bid == "b-0002":
        body_parts.append('<table class="executive-summary"><tbody><tr><td>')
        body_parts.append("%s\n<p class=\"summary-lead\">%s</p>" % (comments, inline(text.strip())))
        i += 1
        continue
    if bid in ("b-0003", "b-0004"):
        cls = "summary-text" if bid == "b-0003" else "summary-meta"
        body_parts.append("%s\n<p class=\"%s\">%s</p>" % (comments, cls, inline(text.strip())))
        i += 1
        continue
    if bid == "b-0005":
        cleaned = re.sub(r"^\s*>\s?", "", text.strip())
        cleaned = " ".join(line.strip() for line in cleaned.splitlines() if line.strip())
        body_parts.append("%s\n<p class=\"stage-note\">%s</p>" % (comments, inline(cleaned)))
        body_parts.append("</td></tr></tbody></table>")
        i += 1
        continue

    stripped = text.strip()

    # 代码块（可能跨多个原文块）
    if stripped.startswith("```"):
        group = [b]
        j = i + 1
        # 同块已闭合则只取当前块
        lines = stripped.splitlines()
        closed = len(lines) >= 2 and lines[-1].strip() == "```"
        while not closed and j < len(blocks) and blocks[j].get("type") == "paragraph":
            group.append(blocks[j])
            j += 1
            g_lines = (blocks[j - 1].get("text") or "").splitlines()
            if g_lines and g_lines[-1].strip() == "```":
                closed = True
        comments_group = "\n".join("<!-- src:%s -->" % x["id"] for x in group)
        body_parts.append("%s\n%s" % (comments_group, code_table(group)))
        i = j
        continue

    # 空锚点
    if re.fullmatch(r"\s*<a\s+[^>]*></a>\s*", text):
        body_parts.append(comments)
        i += 1
        continue

    # Markdown 表格
    if any(line.strip().startswith("|") for line in text.splitlines()):
        body_parts.append("%s\n%s" % (comments, table_html(text)))
        i += 1
        continue

    lines = [line for line in text.splitlines() if line.strip()]

    # 无序列表
    if lines and all(re.match(r"^\s*[-*]\s+", line) for line in lines):
        body_parts.append("%s\n%s" % (comments, unordered_list_html(lines)))
        i += 1
        continue

    # 有序步骤（保留原编号，避免 Word 自动编号重复）
    if lines and all(re.match(r"^\s*\d+\.\s+", line) for line in lines):
        body_parts.append("%s\n%s" % (comments, ordered_steps_html(lines)))
        i += 1
        continue

    # 引用段
    if stripped.startswith(">"):
        cleaned = re.sub(r"^\s*>\s?", "", stripped)
        cleaned = " ".join(line.strip() for line in cleaned.splitlines() if line.strip())
        body_parts.append("%s\n<p class=\"stage-note\">%s</p>" % (comments, inline(cleaned)))
        i += 1
        continue

    # 独立加粗标签行
    cls = "label" if re.fullmatch(r"\*\*[^*\n]+\*\*[：:]", stripped) else ""
    p_class = ' class="%s"' % cls if cls else ""
    body_parts.append("%s\n<p%s>%s</p>" % (comments, p_class, inline(stripped.replace("\n", " "))))
    i += 1

body_html = "\n".join(body_parts)
final_html = HTML_TEMPLATE.replace("__CSS__", CSS).replace("__BODY__", body_html)

# 供 inject_source_blocks.py 的占位稿（只用于原文覆盖门禁）
placeholders = "\n".join('<div data-src-block="%s"></div>' % b["id"] for b in blocks)
typeset_html = HTML_TEMPLATE.replace("__CSS__", CSS).replace("__BODY__", placeholders)

os.makedirs(os.path.dirname(TYPESET_PATH), exist_ok=True)
with open(TYPESET_PATH, "w", encoding="utf-8") as f:
    f.write(typeset_html)
with open(FORMATTED_PATH, "w", encoding="utf-8") as f:
    f.write(final_html)

print(json.dumps({
    "blocks": len(blocks),
    "headings": sum(1 for b in blocks if b.get("type") == "heading"),
    "images": sum(1 for b in blocks if b.get("type") == "image"),
    "typeset": TYPESET_PATH,
    "formatted": FORMATTED_PATH,
    "bytes": len(final_html.encode("utf-8")),
}, ensure_ascii=False))
