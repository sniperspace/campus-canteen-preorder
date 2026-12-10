"""
Tiny Markdown -> print-ready HTML converter for REPORT.md.

No dependencies. Produces a single self-contained HTML file with an A4 print
stylesheet, a table of contents, styled tables, code blocks and screenshots,
so the report can be exported to PDF with Ctrl+P -> Save as PDF.

Usage:  python docs/md2html.py      (run from the project root)
"""
import html
import io
import os
import re

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, 'REPORT.md')
DST = os.path.join(HERE, 'REPORT.html')

lines = io.open(SRC, encoding='utf-8').read().split('\n')

out = []
toc_items = []
code_buf = []
table_rows = []
in_code = False
in_ul = False
in_ol = False


def inline(text):
    text = html.escape(text)
    text = re.sub(r'\*\*(.+?)\*\*', r'<strong>\1</strong>', text)
    text = re.sub(r'`(.+?)`', r'<code>\1</code>', text)
    text = re.sub(r'^_(.+)_$', r'<em>\1</em>', text)
    return text


def flush_table():
    global table_rows
    if not table_rows:
        return
    rows = table_rows
    header = rows[0]
    body = rows[2:] if len(rows) > 2 else []
    out.append('<table>')
    out.append('<thead><tr>' + ''.join('<th>%s</th>' % inline(c) for c in header) + '</tr></thead>')
    out.append('<tbody>')
    for row in body:
        cells = (row + [''] * len(header))[:len(header)]
        out.append('<tr>' + ''.join('<td>%s</td>' % inline(c) for c in cells) + '</tr>')
    out.append('</tbody></table>')
    table_rows = []


def close_lists():
    global in_ul, in_ol
    if in_ul:
        out.append('</ul>')
        in_ul = False
    if in_ol:
        out.append('</ol>')
        in_ol = False


i = 0
while i < len(lines):
    raw = lines[i]
    s = raw.strip()

    # fenced code
    if s.startswith('```'):
        if in_code:
            out.append('<pre><code>' + html.escape('\n'.join(code_buf)) + '</code></pre>')
            code_buf = []
            in_code = False
        else:
            close_lists()
            flush_table()
            in_code = True
        i += 1
        continue
    if in_code:
        code_buf.append(raw)
        i += 1
        continue

    # tables
    if re.match(r'^\|.*\|$', s):
        table_rows.append([c.strip() for c in s.strip('|').split('|')])
        i += 1
        continue
    flush_table()

    if s == '':
        close_lists()
        i += 1
        continue

    if s == '---':
        close_lists()
        out.append('<hr>')
        i += 1
        continue

    m = re.match(r'^(#{1,4})\s+(.*)$', s)
    if m:
        close_lists()
        level = len(m.group(1))
        text = inline(m.group(2))
        if level == 1:
            out.append('<h1 class="doc-title">%s</h1>' % text)
        elif level == 2:
            hid = 'sec-%d' % (len(toc_items) + 1)
            plain = re.sub(r'<[^>]+>', '', text)
            # ABSTRACT is a front-matter heading, not a numbered section
            if plain.strip().upper() != 'ABSTRACT':
                toc_items.append((hid, plain))
            out.append('<h2 id="%s">%s</h2>' % (hid, text))
        elif level == 3:
            out.append('<h3>%s</h3>' % text)
        else:
            out.append('<h4>%s</h4>' % text)
        i += 1
        continue

    m = re.match(r'^!\[(.*?)\]\((.*?)\)$', s)
    if m:
        close_lists()
        out.append('<figure><img src="%s" alt="%s"><figcaption>%s</figcaption></figure>'
                   % (m.group(2), m.group(1), html.escape(m.group(1))))
        i += 1
        continue

    m = re.match(r'^[-*]\s+(.*)$', s)
    if m:
        if not in_ul:
            out.append('<ul>')
            in_ul = True
        out.append('<li>%s</li>' % inline(m.group(1)))
        i += 1
        continue

    m = re.match(r'^\d+\.\s+(.*)$', s)
    if m:
        if not in_ol:
            out.append('<ol>')
            in_ol = True
        out.append('<li>%s</li>' % inline(m.group(1)))
        i += 1
        continue

    close_lists()
    out.append('<p>%s</p>' % inline(s))
    i += 1

flush_table()
if in_code and code_buf:
    out.append('<pre><code>' + html.escape('\n'.join(code_buf)) + '</code></pre>')

# ---- table of contents, inserted before section 1 ----
toc = ['<nav class="toc"><h2 class="toc-title">Table of Contents</h2><ol>']
for hid, text in toc_items:
    toc.append('<li><a href="#%s">%s</a></li>' % (hid, text))
toc.append('</ol></nav>')
for index, chunk in enumerate(out):
    if chunk.startswith('<h2 id=') and '>1.' in chunk:
        out.insert(index, '\n'.join(toc))
        break

CSS = """
@page { size: A4; margin: 18mm 15mm; }
* { box-sizing: border-box; }
body { font-family: Georgia, 'Times New Roman', serif; font-size: 10.5pt; line-height: 1.55;
       color: #1a1a1a; max-width: 182mm; margin: 0 auto; padding: 8mm 4mm; background: #fff; }
h1.doc-title { font-family: 'Segoe UI', Arial, sans-serif; font-size: 23pt; text-align: center;
       letter-spacing: .4px; margin: 4mm 0 3mm; color: #0b3d33; }
h2 { font-family: 'Segoe UI', Arial, sans-serif; font-size: 14pt; color: #0b3d33;
     border-bottom: 2px solid #0f6f5c; padding-bottom: 3px; margin: 9mm 0 4mm;
     page-break-after: avoid; }
h3 { font-family: 'Segoe UI', Arial, sans-serif; font-size: 11.5pt; margin: 6mm 0 3mm;
     color: #14443a; page-break-after: avoid; }
h4 { font-family: 'Segoe UI', Arial, sans-serif; font-size: 10.5pt; margin: 5mm 0 2mm; }
p { margin: 0 0 3.2mm; text-align: justify; }
ul, ol { margin: 0 0 3.5mm 6mm; padding-left: 4mm; }
li { margin-bottom: 1.2mm; }
hr { border: 0; border-top: 1px solid #ccc; margin: 6mm 0; }
table { border-collapse: collapse; width: 100%; margin: 3mm 0 5mm; font-size: 8.8pt;
        font-family: 'Segoe UI', Arial, sans-serif; page-break-inside: avoid; }
th { background: #0f6f5c; color: #fff; text-align: left; padding: 2mm 2.2mm; font-weight: 600; }
td { border-bottom: 1px solid #dcdcdc; padding: 1.8mm 2.2mm; vertical-align: top;
     word-break: break-word; }
tr:nth-child(even) td { background: #f6f8f7; }
code { font-family: Consolas, 'Courier New', monospace; font-size: 9pt;
       background: #f2f2ef; padding: 0.5mm 1.2mm; border-radius: 2px; }
pre { background: #f7f7f4; border: 1px solid #e2e2dc; border-left: 3px solid #0f6f5c;
      padding: 3mm; overflow-x: auto; page-break-inside: avoid; margin: 3mm 0 5mm; }
pre code { background: none; padding: 0; font-size: 8.6pt; line-height: 1.45; }
figure { margin: 4mm 0 6mm; text-align: center; page-break-inside: avoid; }
figure img { max-width: 100%; border: 1px solid #d5d5d0; border-radius: 3px; }
figcaption { font-size: 9pt; color: #555; font-style: italic; margin-top: 1.5mm;
             font-family: 'Segoe UI', Arial, sans-serif; }
.toc { page-break-after: always; margin-top: 6mm; }
.toc-title { border-bottom: 2px solid #0f6f5c; }
.toc ol { margin-left: 3mm; font-family: 'Segoe UI', Arial, sans-serif; font-size: 10pt; }
.toc li { margin-bottom: 1.5mm; }
.toc a { color: #14443a; text-decoration: none; }
strong { color: #111; }
@media print { body { padding: 0; } a { color: #000; text-decoration: none; } }
"""

doc = ('<!DOCTYPE html>\n<html lang="en"><head><meta charset="utf-8">\n'
       '<title>Campus Bites - Project Report</title>\n<style>%s</style>\n</head><body>\n%s\n'
       '</body></html>\n') % (CSS, '\n'.join(out))

io.open(DST, 'w', encoding='utf-8').write(doc)
print('wrote %s (%d bytes, %d tables, %d sections)'
      % (DST, len(doc), doc.count('<table>'), len(toc_items)))
