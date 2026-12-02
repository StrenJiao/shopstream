"""Build the ShopStream design report DOCX from the Markdown source.

The Markdown uses a deliberately small subset: headings, paragraphs, bullets,
pipe tables, fenced code, images and explicit page breaks.  This keeps the
document easy to edit while producing a properly styled Word report.
"""
import os
import re
import sys
from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK, WD_TAB_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

BASE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(BASE, "ShopStream-Design-Report.md")
OUT = os.path.join(BASE, "ShopStream-Design-Report.docx")

NAVY = RGBColor(0x17, 0x32, 0x4D)
TEAL = RGBColor(0x1F, 0x7A, 0x8C)
AMBER = RGBColor(0xB8, 0x70, 0x1C)
GREY = RGBColor(0x5B, 0x67, 0x70)
LIGHT_GREY = RGBColor(0xF2, 0xF4, 0xF6)

BODY_FONT = "Calibri"
CODE_FONT = "Consolas"


def set_cell_shading(cell, hex_color):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:fill"), hex_color)
    tc_pr.append(shd)


def set_cell_margins(cell, top=60, bottom=60, left=90, right=90):
    tc_pr = cell._tc.get_or_add_tcPr()
    mar = OxmlElement("w:tcMar")
    for tag, value in (("top", top), ("bottom", bottom), ("start", left), ("end", right)):
        node = OxmlElement(f"w:{tag}")
        node.set(qn("w:w"), str(value))
        node.set(qn("w:type"), "dxa")
        mar.append(node)
    tc_pr.append(mar)


def add_field(paragraph, instruction):
    run = paragraph.add_run()
    run.font.size = Pt(8)
    run.font.color.rgb = GREY
    fld_begin = OxmlElement("w:fldChar")
    fld_begin.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = instruction
    fld_sep = OxmlElement("w:fldChar")
    fld_sep.set(qn("w:fldCharType"), "separate")
    txt = OxmlElement("w:t")
    txt.text = "1"
    fld_end = OxmlElement("w:fldChar")
    fld_end.set(qn("w:fldCharType"), "end")
    run._r.append(fld_begin)
    run._r.append(instr)
    run._r.append(fld_sep)
    run._r.append(txt)
    run._r.append(fld_end)


def add_page_number_footer(section):
    footer = section.footer
    footer.is_linked_to_previous = False
    p = footer.paragraphs[0]
    p.text = ""
    p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    p.paragraph_format.space_after = Pt(0)

    run = p.add_run("ShopStream  ·  Page ")
    run.font.size = Pt(8)
    run.font.color.rgb = GREY
    add_field(p, " PAGE ")
    of = p.add_run(" of ")
    of.font.size = Pt(8)
    of.font.color.rgb = GREY
    add_field(p, " NUMPAGES ")

    header = section.header
    header.is_linked_to_previous = False
    hp = header.paragraphs[0]
    hp.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    run = hp.add_run("ShopStream  ·  Design Report")
    run.font.size = Pt(8)
    run.font.color.rgb = GREY
    run.italic = True


def add_bottom_border(paragraph, color="1F7A8C", size=8):
    p_pr = paragraph._p.get_or_add_pPr()
    borders = OxmlElement("w:pBdr")
    bottom = OxmlElement("w:bottom")
    bottom.set(qn("w:val"), "single")
    bottom.set(qn("w:sz"), str(size))
    bottom.set(qn("w:space"), "4")
    bottom.set(qn("w:color"), color)
    borders.append(bottom)
    p_pr.append(borders)


def style_document(doc):
    normal = doc.styles["Normal"]
    normal.font.name = BODY_FONT
    normal.font.size = Pt(11)
    normal.font.color.rgb = RGBColor(0x22, 0x22, 0x22)
    normal.paragraph_format.space_after = Pt(6)
    normal.paragraph_format.line_spacing = 1.15
    rpr = normal.element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.insert(0, rfonts)
    rfonts.set(qn("w:eastAsia"), BODY_FONT)

    for level, size, color, before, after in (
        (1, 17, NAVY, 20, 8),
        (2, 13.5, TEAL, 14, 5),
        (3, 11.5, NAVY, 10, 4),
    ):
        style = doc.styles[f"Heading {level}"]
        style.font.name = BODY_FONT
        style.font.size = Pt(size)
        style.font.bold = True
        style.font.color.rgb = color
        style.paragraph_format.space_before = Pt(before)
        style.paragraph_format.space_after = Pt(after)
        style.paragraph_format.keep_with_next = True


def setup_page(doc):
    section = doc.sections[0]
    section.page_width = Cm(21.0)
    section.page_height = Cm(29.7)
    section.top_margin = Cm(2.2)
    section.bottom_margin = Cm(2.0)
    section.left_margin = Cm(2.3)
    section.right_margin = Cm(2.3)


def cover(doc):
    # top rule
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(10)
    p.paragraph_format.space_after = Pt(0)
    run = p.add_run("UNIVERSITY OF MISKOLC")
    run.bold = True
    run.font.size = Pt(12)
    run.font.color.rgb = TEAL
    add_bottom_border(p, "1F7A8C", 12)

    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(6)
    run = p.add_run("Faculty of Mechanical Engineering and Informatics")
    run.font.size = Pt(10)
    run.font.color.rgb = GREY

    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(55)
    p.paragraph_format.space_after = Pt(0)
    run = p.add_run("ShopStream")
    run.bold = True
    run.font.size = Pt(44)
    run.font.color.rgb = NAVY

    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(18)
    run = p.add_run("A Distributed E-Commerce Platform")
    run.font.size = Pt(20)
    run.font.color.rgb = TEAL

    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(3)
    run = p.add_run("Semester Project  ·  Design Report")
    run.bold = True
    run.font.size = Pt(15)
    run.font.color.rgb = AMBER

    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(40)
    run = p.add_run("Development of Distributed Web Applications")
    run.font.size = Pt(11)
    run.font.color.rgb = GREY

    table = doc.add_table(rows=4, cols=2)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    table.autofit = False
    settings = [
        ("Author", "[Your name]  (Neptun: [your code])"),
        ("Lecturer", "Fadi Atallah"),
        ("Submission", "4 December 2026"),
        ("Repository", "https://github.com/[your-username]/shopstream"),
    ]
    for row, (label, value) in zip(table.rows, settings):
        row.cells[0].width = Cm(3.2)
        row.cells[1].width = Cm(12.8)
        p0 = row.cells[0].paragraphs[0]
        r0 = p0.add_run(label)
        r0.bold = True
        r0.font.size = Pt(10)
        r0.font.color.rgb = NAVY
        p1 = row.cells[1].paragraphs[0]
        r1 = p1.add_run(value)
        r1.font.size = Pt(10)
        r1.font.color.rgb = RGBColor(0x22, 0x22, 0x22)

    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(90)
    run = p.add_run("One command. Five business services. Three infrastructure services.")
    run.italic = True
    run.font.size = Pt(9.5)
    run.font.color.rgb = GREY
    run2 = p.add_run("\nDocker  ·  Kafka  ·  Elasticsearch  ·  Redis  ·  Spring Cloud")
    run2.font.size = Pt(9.5)
    run2.font.color.rgb = GREY

    main = doc.add_section(WD_SECTION.NEW_PAGE)
    main.page_width = Cm(21.0)
    main.page_height = Cm(29.7)
    main.top_margin = Cm(2.2)
    main.bottom_margin = Cm(2.0)
    main.left_margin = Cm(2.3)
    main.right_margin = Cm(2.3)
    add_page_number_footer(main)


def add_runs(paragraph, text, size=11, color=None):
    """Add text with **bold** and `code` inline markup."""
    tokens = re.split(r"(\*\*.*?\*\*|`[^`]+`)", text)
    for token in tokens:
        if not token:
            continue
        if token.startswith("**") and token.endswith("**") and len(token) > 4:
            run = paragraph.add_run(token[2:-2])
            run.bold = True
            run.font.size = Pt(size)
            if color:
                run.font.color.rgb = color
        elif token.startswith("`") and token.endswith("`") and len(token) > 2:
            run = paragraph.add_run(token[1:-1])
            run.font.name = CODE_FONT
            run.font.size = Pt(size - 1.5)
            run.font.color.rgb = RGBColor(0x9C, 0x3D, 0x3D)
        else:
            run = paragraph.add_run(token)
            run.font.size = Pt(size)
            if color:
                run.font.color.rgb = color


def add_paragraph(doc, text):
    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(6)
    add_runs(p, text)
    return p


def add_bullet(doc, text):
    p = doc.add_paragraph(style="List Bullet")
    p.paragraph_format.space_after = Pt(3)
    p.paragraph_format.left_indent = Cm(0.65)
    p.paragraph_format.first_line_indent = Cm(-0.35)
    add_runs(p, text)


def add_numbered(doc, text):
    p = doc.add_paragraph(style="List Number")
    p.paragraph_format.space_after = Pt(3)
    p.paragraph_format.left_indent = Cm(0.75)
    p.paragraph_format.first_line_indent = Cm(-0.35)
    add_runs(p, text)


def add_code(doc, lines):
    if not lines:
        return
    table = doc.add_table(rows=1, cols=1)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    table.columns[0].width = Cm(16.2)
    cell = table.rows[0].cells[0]
    cell.width = Cm(16.2)
    set_cell_shading(cell, "F2F4F6")
    set_cell_margins(cell, 80, 80, 120, 120)
    p = cell.paragraphs[0]
    p.paragraph_format.space_after = Pt(0)
    p.paragraph_format.line_spacing = 1.0
    for i, line in enumerate(lines):
        run = p.add_run(line if line else " ")
        run.font.name = CODE_FONT
        run.font.size = Pt(8.4)
        run.font.color.rgb = RGBColor(0x1E, 0x2A, 0x35)
        if i < len(lines) - 1:
            run.add_break()
    spacer = doc.add_paragraph()
    spacer.paragraph_format.space_after = Pt(2)
    spacer.paragraph_format.line_spacing = 0.8


def add_image(doc, path, caption=None):
    full = path if os.path.isabs(path) else os.path.join(BASE, path)
    if not os.path.exists(full):
        add_paragraph(doc, f"[missing image: {path}]")
        return
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(8)
    p.paragraph_format.space_after = Pt(3)
    p.add_run().add_picture(full, width=Cm(16.0))
    if caption:
        cp = doc.add_paragraph()
        cp.alignment = WD_ALIGN_PARAGRAPH.CENTER
        cp.paragraph_format.space_after = Pt(12)
        run = cp.add_run(caption.strip("*"))
        run.italic = True
        run.font.size = Pt(9)
        run.font.color.rgb = GREY


def add_table(doc, rows):
    data = [r for r in rows if not re.fullmatch(r"\|[\s:|-]+\|", r.strip())]
    if not data:
        return
    parsed = []
    for row in data:
        cells = [c.strip() for c in row.strip().strip("|").split("|")]
        parsed.append(cells)
    cols = max(len(r) for r in parsed)
    table = doc.add_table(rows=0, cols=cols)
    table.style = "Table Grid"
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = True

    for r_index, values in enumerate(parsed):
        cells = table.add_row().cells
        for c_index in range(cols):
            cell = cells[c_index]
            set_cell_margins(cell)
            text = values[c_index] if c_index < len(values) else ""
            p = cell.paragraphs[0]
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.0
            if r_index == 0:
                run = p.add_run(text)
                run.font.size = Pt(9)
                run.bold = True
                run.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
                set_cell_shading(cell, "17324D")
                p.paragraph_format.keep_with_next = True
            else:
                add_runs(p, text, size=9)
                if r_index % 2 == 0:
                    set_cell_shading(cell, "EEF4F7")
        # keep a row together
        tr_pr = table.rows[-1]._tr.get_or_add_trPr()
        cant = OxmlElement("w:cantSplit")
        tr_pr.append(cant)
        if r_index == 0:
            header = OxmlElement("w:tblHeader")
            header.set(qn("w:val"), "true")
            tr_pr.append(header)

    spacer = doc.add_paragraph()
    spacer.paragraph_format.space_after = Pt(4)
    spacer.paragraph_format.line_spacing = 0.7


def build():
    doc = Document()
    style_document(doc)
    setup_page(doc)
    cover(doc)

    raw = open(SRC, encoding="utf-8").read()
    # Drop the Markdown cover block; the DOCX cover is generated above.
    body = raw.split("\\pagebreak", 1)[1]
    lines = body.split("\n")

    i = 0
    in_code = False
    code_lines = []
    table_rows = []
    pending_caption = None

    def flush_table():
        nonlocal table_rows
        if table_rows:
            add_table(doc, table_rows)
            table_rows = []

    while i < len(lines):
        line = lines[i]
        stripped = line.strip()

        if stripped.startswith("```"):
            if in_code:
                add_code(doc, code_lines)
                code_lines = []
                in_code = False
            else:
                flush_table()
                in_code = True
            i += 1
            continue

        if in_code:
            code_lines.append(line)
            i += 1
            continue

        if stripped == "\\pagebreak":
            flush_table()
            doc.add_page_break()
            i += 1
            continue

        if stripped.startswith("|"):
            table_rows.append(stripped)
            i += 1
            continue
        flush_table()

        if not stripped:
            i += 1
            continue

        image_match = re.match(r"!\[(.*?)\]\((.*?)\)", stripped)
        if image_match:
            pending_caption = None
            add_image(doc, image_match.group(2))
            i += 1
            # the next non-empty line is the caption if it starts with '*'
            while i < len(lines) and not lines[i].strip():
                i += 1
            if i < len(lines) and lines[i].strip().startswith("*") and lines[i].strip().endswith("*"):
                pending_caption = lines[i].strip()
                # replace the last caption paragraph by adding it after the image
                cp = doc.add_paragraph()
                cp.alignment = WD_ALIGN_PARAGRAPH.CENTER
                cp.paragraph_format.space_after = Pt(12)
                run = cp.add_run(pending_caption.strip("*"))
                run.italic = True
                run.font.size = Pt(9)
                run.font.color.rgb = GREY
                i += 1
            continue

        if stripped.startswith("### "):
            doc.add_heading(stripped[4:], level=3)
        elif stripped.startswith("## "):
            doc.add_heading(stripped[3:], level=2)
        elif stripped.startswith("# "):
            doc.add_heading(stripped[2:], level=1)
        elif stripped.startswith("- [ ] "):
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Cm(0.65)
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.0
            box = p.add_run("☐  ")
            box.font.name = "Segoe UI Symbol"
            box.font.size = Pt(10.5)
            add_runs(p, stripped[6:], size=10.5)
        elif stripped.startswith("- "):
            add_bullet(doc, stripped[2:])
        elif re.match(r"^\d+\.\s", stripped):
            # keep the number in the text but use a hanging-indent paragraph
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Cm(0.75)
            p.paragraph_format.first_line_indent = Cm(-0.35)
            p.paragraph_format.space_after = Pt(3)
            add_runs(p, stripped)
        elif stripped.startswith("**") and stripped.endswith("**"):
            p = doc.add_paragraph()
            run = p.add_run(stripped.strip("*"))
            run.bold = True
            run.font.size = Pt(11)
        elif stripped.startswith("*") and stripped.endswith("*"):
            p = doc.add_paragraph()
            run = p.add_run(stripped.strip("*"))
            run.italic = True
            run.font.size = Pt(9.5)
            run.font.color.rgb = GREY
        else:
            add_paragraph(doc, stripped)
        i += 1

    if table_rows:
        add_table(doc, table_rows)
    if code_lines:
        add_code(doc, code_lines)

    # document properties
    doc.core_properties.title = "ShopStream - Design Report"
    doc.core_properties.subject = "Distributed e-commerce semester project"
    doc.core_properties.author = "[Your name]"
    doc.core_properties.keywords = "Docker, Kafka, Elasticsearch, Redis, Spring Cloud"

    doc.save(OUT)
    print("wrote", OUT, os.path.getsize(OUT), "bytes")


if __name__ == "__main__":
    build()
