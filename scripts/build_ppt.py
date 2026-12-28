# 用途：生成 v2.0 课程答辩 PPTX（15 页主稿）并同步 docs/答辩PPT.md。
# 结构参考用户提供的既往答辩 PDF：项目背景与开发目标 → 用户画像与需求分析 → 总体架构与技术选型
#   → 迭代路线与最终交付 → 模块介绍 → 技术亮点 → 工程质量 → 迭代协作与过程资产 → 总结与展望 → 结束语。
# 运行：python scripts/build_ppt.py
# 依赖：python-pptx、Pillow；截图来自最终代码的 scripts/browser-e2e.mjs 实跑。
from pathlib import Path

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.oxml.ns import qn
from pptx.util import Inches, Pt

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs" / "答辩PPT.pptx"
MD_OUT = ROOT / "docs" / "答辩PPT.md"
SHOTS = ROOT / "docs" / "screenshots"
ASSETS = ROOT / "backend" / "target" / "ppt-assets"
ASSETS.mkdir(parents=True, exist_ok=True)

INK = RGBColor(0x14, 0x24, 0x3D)
PAPER = RGBColor(0xF7, 0xF4, 0xEE)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)
ACCENT = RGBColor(0xCC, 0x5A, 0x32)
ACCENT_SOFT = RGBColor(0xF7, 0xDF, 0xD1)
TEAL = RGBColor(0x0D, 0x72, 0x6B)
TEAL_SOFT = RGBColor(0xD8, 0xEB, 0xE6)
BLUE = RGBColor(0x2E, 0x5C, 0x8A)
BLUE_SOFT = RGBColor(0xDC, 0xE7, 0xF2)
RED = RGBColor(0xA8, 0x3D, 0x35)
RED_SOFT = RGBColor(0xF7, 0xDE, 0xD9)
MUTED = RGBColor(0x60, 0x6E, 0x7E)
LINE_COLOR = RGBColor(0xD5, 0xCD, 0xBF)
CODE_BG = RGBColor(0x0B, 0x18, 0x29)
CODE_LINE = RGBColor(0x2B, 0x43, 0x5E)
GOLD = RGBColor(0xF0, 0xB7, 0x8E)
FONT = "Microsoft YaHei"
MONO = "Consolas"

W = 13.333
H = 7.5


def _style_run(run, size=16, color=INK, bold=False, italic=False, font=FONT):
    run.font.name = font
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run.font.color.rgb = color
    rpr = run._r.get_or_add_rPr()
    for tag in ("a:ea", "a:cs"):
        element = rpr.find(qn(tag))
        if element is None:
            element = rpr.makeelement(qn(tag), {})
            rpr.append(element)
        element.set("typeface", font)


def add_text(slide, x, y, w, h, paragraphs, anchor=MSO_ANCHOR.TOP, margin=0.0, name=None):
    """paragraphs: str | dict | list[str|dict]；每段可含 runs=[(text, opts)]。"""
    if isinstance(paragraphs, (str, dict)):
        paragraphs = [paragraphs]
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    if name:
        box.name = name
    frame = box.text_frame
    frame.word_wrap = True
    frame.vertical_anchor = anchor
    frame.margin_left = Inches(margin)
    frame.margin_right = Inches(margin)
    frame.margin_top = Inches(margin)
    frame.margin_bottom = Inches(margin)
    for idx, spec in enumerate(paragraphs):
        if isinstance(spec, str):
            spec = {"text": spec}
        paragraph = frame.paragraphs[0] if idx == 0 else frame.add_paragraph()
        paragraph.alignment = spec.get("align", PP_ALIGN.LEFT)
        paragraph.line_spacing = spec.get("line_spacing", 1.14)
        paragraph.space_before = Pt(spec.get("space_before", 0))
        paragraph.space_after = Pt(spec.get("space_after", 0))
        base_size = spec.get("size", 16)
        base_color = spec.get("color", INK)
        base_bold = spec.get("bold", False)
        base_font = spec.get("font", FONT)
        runs = spec.get("runs")
        if runs is None:
            runs = [(spec.get("text", ""), {})]
        for text, opts in runs:
            run = paragraph.add_run()
            run.text = text
            _style_run(
                run,
                size=opts.get("size", base_size),
                color=opts.get("color", base_color),
                bold=opts.get("bold", base_bold),
                italic=opts.get("italic", False),
                font=opts.get("font", base_font),
            )
    return box


def rect(slide, x, y, w, h, fill=None, line=None, line_width=0.75, shape=MSO_SHAPE.RECTANGLE):
    item = slide.shapes.add_shape(shape, Inches(x), Inches(y), Inches(w), Inches(h))
    if fill is None:
        item.fill.background()
    else:
        item.fill.solid()
        item.fill.fore_color.rgb = fill
    if line is None:
        item.line.fill.background()
    else:
        item.line.color.rgb = line
        item.line.width = Pt(line_width)
    item.shadow.inherit = False
    return item


def hline(slide, x, y, w, color=LINE_COLOR, thickness=0.012):
    return rect(slide, x, y, w, thickness, fill=color)


def vline(slide, x, y, h, color=LINE_COLOR, thickness=0.012):
    return rect(slide, x, y, thickness, h, fill=color)


def badge(slide, x, y, diameter, label, fill=ACCENT, color=WHITE, size=14, font=FONT):
    shape = rect(slide, x, y, diameter, diameter, fill=fill, shape=MSO_SHAPE.OVAL)
    frame = shape.text_frame
    frame.margin_left = frame.margin_right = frame.margin_top = frame.margin_bottom = 0
    frame.vertical_anchor = MSO_ANCHOR.MIDDLE
    p = frame.paragraphs[0]
    p.alignment = PP_ALIGN.CENTER
    run = p.add_run()
    run.text = str(label)
    _style_run(run, size=size, color=color, bold=True, font=font)
    return shape


def arrow(slide, x, y, w, text="→", size=21, color=ACCENT, align=PP_ALIGN.CENTER, h=0.38):
    return add_text(slide, x, y, w, h, {"text": text, "size": size, "color": color, "bold": True,
                                       "align": align})


def picture_box(slide, path, x, y, w=None, h=None, border=True, name=None):
    with Image.open(path) as image:
        iw, ih = image.size
    if w is not None and h is None:
        h = w * ih / iw
    elif h is not None and w is None:
        w = h * iw / ih
    pic = slide.shapes.add_picture(str(path), Inches(x), Inches(y), Inches(w), Inches(h))
    if name:
        pic.name = name
    if border:
        rect(slide, x, y, w, h, fill=None, line=LINE_COLOR, line_width=0.8)
    return w, h


def crop(name, box, out_name):
    source = SHOTS / name
    with Image.open(source) as image:
        target = image.crop(box).convert("RGB")
    dest = ASSETS / out_name
    target.save(dest, quality=95)
    return dest


def set_bg(slide, color):
    fill = slide.background.fill
    fill.solid()
    fill.fore_color.rgb = color


def content_bg(slide):
    set_bg(slide, PAPER)


def add_title(slide, text, size=28, color=INK, y=0.34, x=0.87, w=10.9, h=0.72):
    """浅色内容页统一版式：左侧双竖线 + 结论式标题 + 细线，对齐参考答辩稿。"""
    rect(slide, 0.56, y + 0.075, 0.09, 0.50, fill=ACCENT)
    rect(slide, 0.685, y + 0.075, 0.028, 0.50, fill=ACCENT)
    add_text(slide, x, y, w, h, {"text": text, "size": size, "color": color, "bold": True,
                                  "line_spacing": 1.04}, name="标题")
    hline(slide, 0.74, 1.16, 11.86, color=LINE_COLOR, thickness=0.012)
    add_text(slide, 10.15, 0.62, 2.44, 0.25,
             {"text": "GRADUATION THESIS · 2026", "size": 8.8, "color": MUTED,
              "align": PP_ALIGN.RIGHT})


def add_title_dark(slide, text, size=27.5):
    rect(slide, 0.56, 0.43, 0.09, 0.50, fill=ACCENT)
    rect(slide, 0.685, 0.43, 0.028, 0.50, fill=GOLD)
    add_text(slide, 0.87, 0.34, 10.9, 0.72,
             {"text": text, "size": size, "color": PAPER, "bold": True, "line_spacing": 1.04},
             name="标题")
    hline(slide, 0.74, 1.16, 11.86, color=RGBColor(0x35, 0x4C, 0x65), thickness=0.012)


def add_footer(slide, index, dark=False):
    color = RGBColor(0x8C, 0xA0, 0xB5) if dark else RGBColor(0x84, 0x89, 0x90)
    line = RGBColor(0x32, 0x49, 0x62) if dark else LINE_COLOR
    hline(slide, 0.72, 7.06, 11.89, color=line, thickness=0.008)
    add_text(slide, 0.72, 7.13, 9.0, 0.24,
             {"text": "毕业论文（设计）过程管理平台 · v2.0 · 2026-12-28", "size": 9.5, "color": color})
    add_text(slide, 11.4, 7.13, 1.21, 0.24,
             {"text": f"{index:02d} / 15", "size": 9.5, "color": color, "align": PP_ALIGN.RIGHT})


def notes(slide, text):
    slide.notes_slide.notes_text_frame.text = text


def rich(lead, body, lead_color=INK, body_color=INK, lead_size=14.4, body_size=13.6):
    return {"runs": [(lead, {"bold": True, "color": lead_color, "size": lead_size}),
                      (body, {"color": body_color, "size": body_size})],
            "line_spacing": 1.16, "space_after": 7}


def flow_node(slide, x, y, w, h, title, sub, fill, border, fg=INK, sub_color=None, size=14.2, sub_size=10.4):
    rect(slide, x, y, w, h, fill=fill, line=border, line_width=0.9)
    add_text(slide, x + 0.09, y + 0.085, w - 0.18, h * 0.46,
             {"text": title, "size": size, "color": fg, "bold": True, "align": PP_ALIGN.CENTER})
    add_text(slide, x + 0.06, y + h * 0.53, w - 0.12, h * 0.36,
             {"text": sub, "size": sub_size, "color": sub_color or fg, "align": PP_ALIGN.CENTER})


def build_deck():
    prs = Presentation()
    prs.slide_width = Inches(W)
    prs.slide_height = Inches(H)
    blank = prs.slide_layouts[6]
    md = []

    def md_add(title, bullets, note_text, section=None):
        md.append({"title": title, "bullets": bullets, "notes": note_text, "section": section})

    # ============================================================
    # 01 封面
    # ============================================================
    slide = prs.slides.add_slide(blank)
    set_bg(slide, INK)
    hline(slide, 0.92, 6.03, 11.42, color=RGBColor(0x35, 0x4E, 0x6A), thickness=0.025)
    steps = ["需求文档", "原型", "设计评审", "周报", "代码仓库", "测试报告"]
    for i, label in enumerate(steps):
        cx = 0.98 + i * 2.23
        rect(slide, cx, 5.975, 0.09, 0.09, fill=GOLD if i < 2 else RGBColor(0x68, 0x81, 0x9C),
             shape=MSO_SHAPE.OVAL)
        add_text(slide, cx - 0.16, 6.16, 1.55, 0.3,
                 {"text": label, "size": 10.5, "color": RGBColor(0x8C, 0xA0, 0xB5)})
    add_text(slide, 0.92, 0.82, 10.5, 0.35,
             {"text": "SOFTWARE ENGINEERING  ·  2026 期末答辩", "size": 13.5, "color": GOLD, "bold": True})
    rect(slide, 0.92, 1.52, 0.78, 0.075, fill=ACCENT)
    add_text(slide, 0.92, 1.84, 11.55, 1.08,
             {"text": "同一份事实，三次确认", "size": 46, "color": PAPER, "bold": True,
              "line_spacing": 1.0}, name="封面主标题")
    add_text(slide, 0.92, 3.03, 11.4, 0.70,
             {"text": "毕业论文（设计）过程管理平台的设计与迭代", "size": 25, "color": RGBColor(0xD8, 0xDF, 0xE8)})
    add_text(slide, 0.92, 3.98, 11.6, 0.45,
             {"text": "从“只能靠种子数据演示”的原型，到学生、导师、管理员都能真实操作的课程交付版",
              "size": 15.5, "color": RGBColor(0xA9, 0xBA, 0xCB)})
    hline(slide, 0.92, 4.75, 11.42, color=RGBColor(0x35, 0x4E, 0x6A), thickness=0.012)
    add_text(slide, 0.92, 4.98, 10.8, 0.38,
             {"runs": [("答辩人  ", {"color": RGBColor(0x8C, 0xA0, 0xB5), "size": 14}),
                       ("吴宸", {"color": PAPER, "size": 17, "bold": True}),
                       ("      学号  ", {"color": RGBColor(0x8C, 0xA0, 0xB5), "size": 14}),
                       ("2023012823", {"color": PAPER, "size": 17, "bold": True}),
                       ("      指导教师  ", {"color": RGBColor(0x8C, 0xA0, 0xB5), "size": 14}),
                       ("王彦凯", {"color": PAPER, "size": 17, "bold": True})]})
    add_text(slide, 0.92, 6.87, 11.0, 0.3,
             {"text": "2026 年 12 月 28 日  ·  v2.0 本地课程交付版", "size": 11.5, "color": RGBColor(0x8C, 0xA0, 0xB5)})
    n1 = ("【约 25 秒｜这一页讲什么】各位老师好，我是吴宸，学号 2023012823，指导教师王彦凯。"
          "今天答辩的题目是毕业论文过程管理平台。我们的主线是‘同一份事实，三次确认’：学生、导师、管理员对现在做到哪、"
          "为什么、下一步做什么得到同一个答案。封面下方是原有六步主线。接下来我按项目背景与目标、用户与需求、架构选型、"
          "迭代路线、模块、技术亮点、工程质量、过程资产和总结展望来汇报。")
    notes(slide, n1)
    md_add("同一份事实，三次确认",
           ["毕业论文（设计）过程管理平台的设计与迭代",
            "SOFTWARE ENGINEERING · 2026 期末答辩",
            "答辩人：吴宸　学号：2023012823　指导教师：王彦凯　2026-12-28",
            "v2.0 本地课程交付版；主线：六步过程材料 → 论文与答辩 → 管理员维护归属"], n1, "封面")

    # ============================================================
    # 02 项目背景与开发目标
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "项目背景与开发目标", size=30)
    add_text(slide, 0.78, 1.29, 11.7, 0.32,
             {"text": "项目从课程原型接手：先重跑基线，再决定补什么、保留什么、在哪收口。",
              "size": 14.0, "color": MUTED})
    # 左列：现状与痛点
    add_text(slide, 0.78, 1.78, 5.55, 0.38,
             {"text": "现状与痛点（接手时实测）", "size": 19, "color": ACCENT, "bold": True})
    left_items = [
        ("01  管理靠种子。", "只有学生/导师两种账号；账号、课题、导师归属只能改 SQL，系统内无法建出真实新用户。"),
        ("02  归属假设脆弱。", "6 个 Service 取该学生的“第一条课题”；一旦多课题，谁有权限、进度算哪条都没有规则。"),
        ("03  状态边界不牢。", "材料、周报、论文、答辩有退回/重交/重复提交；旧版对重复审核、旧稿定稿与旧 Token 约束不足。"),
        ("04  工程证据不足。", "接手时 0 个前端测试文件，主 JS 约 1.19 MB 且有构建警告；源码 29 个映射方法、旧答辩稿写 28。"),
    ]
    y = 2.29
    for lead, body in left_items:
        add_text(slide, 0.82, y, 5.42, 0.90,
                 {"runs": [(lead, {"size": 14.2, "color": ACCENT, "bold": True}),
                            (body, {"size": 13.0, "color": INK})], "line_spacing": 1.18})
        y += 0.94
    vline(slide, 6.52, 1.82, 3.88, color=LINE_COLOR, thickness=0.015)
    # 右列：目标
    add_text(slide, 6.82, 1.78, 5.55, 0.38,
             {"text": "我们的开发目标", "size": 19, "color": TEAL, "bold": True})
    right_items = [
        ("01  可管理。", "补管理员工作台：页面创建学生/导师与课题，分配或改派导师，启停、重置密码真实落库。"),
        ("02  可追溯。", "保留六步、论文版本与答辩闭环；退回重交保留历史，定稿、资格、结果都有状态依据。"),
        ("03  可信。", "服务端三角色隔离；停用/重置旧 Token 立即失效；一学生一当前课题；重复审核/定稿被拒。"),
        ("04  可验证。", "一条命令复跑后端、前端、真实 Chrome 与 API 回归；文档、截图、PPT 与最终代码同口径。"),
    ]
    y = 2.29
    for lead, body in right_items:
        add_text(slide, 6.86, y, 5.62, 0.90,
                 {"runs": [(lead, {"size": 14.2, "color": TEAL, "bold": True}),
                            (body, {"size": 13.0, "color": INK})], "line_spacing": 1.18})
        y += 0.94
    rect(slide, 0.78, 6.22, 11.74, 0.54, fill=ACCENT_SOFT)
    rect(slide, 0.78, 6.22, 0.075, 0.54, fill=ACCENT)
    add_text(slide, 1.02, 6.33, 11.28, 0.34,
             {"text": "从“只能靠种子数据演示的原型”，到“可管理、可追溯、可复验的课程交付版”。",
              "size": 16.0, "color": INK, "bold": True})
    add_footer(slide, 2)
    n2 = ("【约 55 秒｜这一页讲什么】先说为什么做这一轮迭代。左边四点是我接手时实际核对到的：管理靠种子、6个Service按第一条课题取数、"
          "状态与重复操作约束不足、工程证据也不足。右边是目标：给学生导师原有流程补管理员入口，让系统可管理；用退回重交、论文版本和答辩结果保证可追溯；"
          "用服务端校验、旧Token即时失效、一学生一课题保证可信；最后用多层测试和可复跑脚本让结果可验证。"
          "这里的数字不是估计：47 个后端测试、0 个前端测试、1.19 MB 主包和 29 对 28 的接口口径，都来自基线实查。"
          "【过渡】目标从哪来？下一页看三类真实用户和他们要完成的任务。")
    notes(slide, n2)
    md_add("项目背景与开发目标",
           ["接手基线：仅学生/导师种子账号；6 个 Service 取第一条课题；0 个前端测试、1.19 MB 主 JS；29 个映射 vs 旧稿 28。",
            "开发目标一：可管理——管理员页面创建学生/导师与课题，分配/改派，启停/重置真实落库。",
            "开发目标二：可追溯——保留六步、论文与答辩闭环；退回重交保留历史，定稿/资格/结果有据。",
            "开发目标三：可信——服务端三角色隔离、旧 Token 立即失效、一学生一当前课题、重复审核/定稿被拒。",
            "开发目标四：可验证——一条命令复跑后端、前端、真实 Chrome 与 API 回归；文档/截图/PPT 同口径。"], n2,
           "01 项目背景与目标")

    # ============================================================
    # 03 用户画像与需求分析
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "用户画像与需求分析", size=30)
    add_text(slide, 0.78, 1.29, 11.7, 0.32,
             {"text": "三类角色围绕同一份课题数据协作：不是三个孤立后台，而是同一条业务事实的三个视角。",
              "size": 14.0, "color": MUTED})
    personas = [
        ("学生", "提交者 / 修订者", TEAL,
         [("特点：", "需要清楚现在到哪、下一步要交什么版本。"),
          ("痛点：", "退回原因、历史版本、进度口径分散，容易反复沟通。"),
          ("诉求：", "在线提交/重交、查看导师反馈、论文定稿、申请答辩。")]),
        ("导师", "审核者 / 指导者", BLUE,
         [("特点：", "同时指导多名学生，需要反复审核材料和论文。"),
          ("痛点：", "逐个催问，缺全局视图，审核与待办分散。"),
          ("诉求：", "一屏总览、只看当前名下学生、按状态审核并录入结果。")]),
        ("管理员", "维护者 / 归属管理者（v2.0）", ACCENT,
         [("特点：", "开课前要维护学生/导师账号、课题与导师归属。"),
          ("痛点：", "旧版只有种子 SQL；多课题时“取第一条”不可靠。"),
          ("诉求：", "页面建号建课、启停/重置、改派且数据库约束生效。")]),
    ]
    col_x = [0.78, 4.80, 8.82]
    for i, (role, tagline, color, items) in enumerate(personas):
        x = col_x[i]
        if i > 0:
            vline(slide, x - 0.23, 1.78, 2.75, color=LINE_COLOR, thickness=0.012)
        add_text(slide, x, 1.74, 3.72, 0.46, {"text": role, "size": 24, "color": color, "bold": True})
        add_text(slide, x, 2.23, 3.72, 0.28, {"text": tagline, "size": 11.6, "color": MUTED})
        yy = 2.63
        for lead, body in items:
            add_text(slide, x, yy, 3.72, 0.64,
                     {"runs": [(lead, {"size": 13.3, "color": color, "bold": True}),
                                (body, {"size": 13.0, "color": INK})], "line_spacing": 1.14})
            yy += 0.62
    hline(slide, 0.78, 4.76, 11.78, color=LINE_COLOR, thickness=0.012)
    add_text(slide, 0.80, 4.93, 11.7, 0.34,
             {"text": "新增管理员场景：把“改 SQL 配账号”变成可操作、可校验的管理闭环",
              "size": 18, "color": ACCENT, "bold": True})
    flow = [("建学生 / 导师", 1.48), ("建课题 / 选导师", 0.86), ("启停 / 重置", 0.58), ("改派归属", 0.54)]
    xx = 0.86
    for text, gap in flow:
        rect(slide, xx, 5.40, 2.30, 0.56, fill=ACCENT_SOFT, line=None)
        add_text(slide, xx, 5.55, 2.30, 0.28,
                 {"text": text, "size": 14.2, "color": INK, "bold": True, "align": PP_ALIGN.CENTER})
        xx += 2.30
        if xx < 9.6:
            arrow(slide, xx + 0.04, 5.50, 0.52, text="→", size=19, color=ACCENT, h=0.32)
            xx += 0.60
    add_text(slide, 0.82, 6.12, 11.68, 0.32,
             {"text": "权限由后端强制：原导师改派后立即失去访问；停用或重置后，旧 JWT 下一次请求即 401。",
              "size": 12.8, "color": MUTED})
    add_text(slide, 0.80, 6.53, 11.7, 0.32,
             {"text": "学生负责提交与修订　·　导师负责审核与结果　·　管理员负责账号与归属",
              "size": 15.0, "color": TEAL, "bold": True})
    add_footer(slide, 3)
    n3 = ("【约 55 秒｜这一页讲什么】用户画像有三类。学生关心‘我现在到哪、下一步交什么’，痛点是退回原因与版本分散；"
          "导师同时指导多名学生，需要一屏看到进度和待办，按当前归属审核；管理员是 v2.0 新增的维护角色，以前只能改 SQL，"
          "现在要在页面建号建课、启停重置和改派。下面一条流程是管理员新增场景，从建号到建课题再到启停改派，"
          "所有权限由后端强制，不靠隐藏菜单。"
          "【过渡】三类用户和这些需求，对应什么样的系统架构？")
    notes(slide, n3)
    md_add("用户画像与需求分析",
           ["学生（提交/修订）：清楚当前步骤和下一步；痛点是退回原因/版本/进度分散；诉求为提交重交、反馈、定稿、答辩。",
            "导师（审核/指导）：多学生反复审核；痛点是逐个催问、缺全局；诉求为一屏总览、按归属审核、结果待办同步。",
            "管理员（维护/归属，v2.0）：维护账号、课题与导师；痛点是种子 SQL；诉求为页面建号建课、启停重置、改派生效。",
            "新增管理员场景流程：建学生/导师 → 建课题/选导师 → 启停或重置 → 改派归属。",
            "权限由后端强制：原导师改派即失访；停用/重置旧 JWT 下一次请求 401。"], n3,
           "02 用户与需求")

    # ============================================================
    # 04 总体架构与技术选型
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "总体架构与技术选型", size=30)
    add_text(slide, 0.80, 1.28, 7.45, 0.31,
             {"text": "保持单体 + 前后端分离：学生、导师、管理员共用一个 Web SPA 与同一套业务 API。",
              "size": 13.4, "color": MUTED})
    # 客户端
    rect(slide, 0.80, 1.68, 7.15, 0.62, fill=BLUE_SOFT, line=BLUE, line_width=0.9)
    add_text(slide, 0.98, 1.77, 6.80, 0.44,
             {"runs": [("浏览器 SPA", {"size": 15.0, "color": BLUE, "bold": True}),
                        ("　Vue 3 · Element Plus（按需）· Vite · Vue Router　｜　三类角色入口",
                         {"size": 12.0, "color": INK})]})
    arrow(slide, 3.93, 2.31, 0.65, text="↓", size=21, color=BLUE, h=0.30)
    # API
    rect(slide, 0.80, 2.60, 7.15, 0.98, fill=INK, line=None)
    add_text(slide, 0.98, 2.68, 6.80, 0.30,
             {"text": "Spring Boot 3.3.5 单体 API", "size": 15.2, "color": PAPER, "bold": True})
    add_text(slide, 0.98, 2.99, 6.80, 0.26,
             {"text": "Controller → Service → MyBatis-Plus Mapper　·　统一响应与异常",
              "size": 11.6, "color": RGBColor(0xC5, 0xD1, 0xDE)})
    add_text(slide, 0.98, 3.27, 6.80, 0.25,
             {"text": "JWT AuthInterceptor → 回查 enabled / 当前角色 / token_version",
              "size": 11.0, "color": RGBColor(0xC5, 0xD1, 0xDE)})
    arrow(slide, 3.93, 3.59, 0.65, text="↓", size=19, color=INK, h=0.26)
    # 数据与外部
    lower = [
        (0.80, "H2｜8 张表", "开发/测试独立库 · 唯一索引 · 事务 · 自动建表/种子", TEAL_SOFT, TEAL),
        (3.29, "本地 uploads/", "材料与论文文件 · UUID 命名 · 路径/归属校验", ACCENT_SOFT, ACCENT),
        (5.78, "GitHub / Gitee API", "公开仓库提交统计 · 同步失败保留 FAILED · 手工兜底", BLUE_SOFT, BLUE),
    ]
    for x, title, sub, fill, border in lower:
        rect(slide, x, 3.86, 2.17, 0.67, fill=fill, line=border, line_width=0.8)
        add_text(slide, x + 0.08, 3.95, 2.01, 0.23,
                 {"text": title, "size": 11.8, "color": INK, "bold": True, "align": PP_ALIGN.CENTER})
        add_text(slide, x + 0.06, 4.22, 2.05, 0.26,
                 {"text": sub, "size": 8.1, "color": MUTED, "align": PP_ALIGN.CENTER})
    # 工程深度
    hline(slide, 0.80, 4.69, 7.12, color=LINE_COLOR, thickness=0.012)
    add_text(slide, 0.80, 4.80, 7.10, 0.32,
             {"text": "工程深度：可信与简化的平衡", "size": 17.2, "color": ACCENT, "bold": True})
    depth = [
        ("后端强制权限：", "三角色路径隔离；Service 再校验归属与文件下载。"),
        ("旧 Token 即失效：", "enabled + token_version 每请求回查，停用/重置生效。"),
        ("数据库兜底：", "学生课题与评审轮次唯一；状态用前置条件更新。"),
        ("不建阶段表：", "进度/待办从事实推导；H2 零安装，一键复验。"),
    ]
    y = 5.20
    for lead, body in depth:
        add_text(slide, 0.82, y, 7.08, 0.34,
                 {"runs": [("▸ ", {"size": 12.2, "color": ACCENT, "bold": True}),
                            (lead, {"size": 12.2, "color": INK, "bold": True}),
                            (body, {"size": 12.0, "color": INK})]})
        y += 0.37
    # 右侧技术栈
    vline(slide, 8.28, 1.55, 4.96, color=LINE_COLOR, thickness=0.014)
    add_text(slide, 8.68, 1.55, 3.7, 0.42,
             {"text": "技术栈", "size": 21, "color": INK, "bold": True})
    stack = ["Vue 3", "Element Plus + Vite", "Spring Boot 3", "MyBatis-Plus", "H2 / MySQL 8 脚本",
             "JWT + BCrypt", "Vitest + Playwright", "GitHub Actions"]
    yy = 2.08
    for i, item in enumerate(stack):
        add_text(slide, 8.68, yy, 3.72, 0.43,
                 {"text": item, "size": 22.5 if i < 4 else 18.0, "color": INK if i != 0 else ACCENT,
                  "bold": True, "line_spacing": 1.0})
        yy += 0.49 if i < 4 else 0.44
    add_text(slide, 8.68, 6.30, 3.72, 0.45,
             {"text": "坚持既有技术栈\n不引入微服务 / MQ / Redis", "size": 11.2, "color": MUTED,
              "line_spacing": 1.2})
    add_footer(slide, 4)
    n4 = ("【约 65 秒｜这一页讲什么】架构保持简单：浏览器 SPA 用 Vue3、Element Plus 按需引入和 Vite，里面是学生、导师、管理员三类入口；"
          "后端是 Spring Boot 单体，Controller→Service→Mapper；请求先过 JWT 拦截器，再回查用户启用状态、角色和 token_version。"
          "数据层是 H2 的 8 张表与本地 uploads，外部 GitHub/Gitee 只做可选统计，失败可手工兜底。"
          "左下四条工程深度是重点：权限后端强制、旧 Token 即时失效、唯一约束/条件更新兜底、进度由事实推导而不建阶段表。"
          "右边技术栈保留了课程已有栈，没有为显得努力而引入微服务或消息队列。"
          "【过渡】这些技术选择是怎样分阶段落地的？看迭代路线。")
    notes(slide, n4)
    md_add("总体架构与技术选型",
           ["浏览器 SPA：Vue 3 + Element Plus（按需引入）+ Vite + Vue Router；学生/导师/管理员三类入口。",
            "Spring Boot 3.3.5 单体：Controller → Service → MyBatis-Plus Mapper；JWT AuthInterceptor 回查 enabled/角色/token_version。",
            "数据与文件：H2/MySQL 脚本（8 表、唯一索引、事务）、本地 uploads（UUID/路径/归属校验）、GitHub/Gitee 公开 API 可选同步与手工兜底。",
            "工程深度：三角色后端隔离；旧 Token 即时失效；一学生一课题、评审轮次唯一；前置状态条件更新；无阶段表、进度由事实推导。",
            "技术栈：Vue 3、Element Plus、Vite、Spring Boot 3、MyBatis-Plus、H2/MySQL、JWT+BCrypt、Vitest+Playwright、GitHub Actions。"], n4,
           "03 总体架构与技术选型")

    # ============================================================
    # 05 迭代路线与最终交付
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "迭代路线与最终交付", size=30)
    add_text(slide, 0.80, 1.28, 11.7, 0.32,
             {"text": "六轮迭代：从课程 MVP 到论文答辩闭环，再到 v2.0 可管理、可信、可复验的交付。",
              "size": 14.0, "color": MUTED})
    rows = [
        ("R1", "第 1–2 周", "工程骨架：H2 种子库、健康检查、JWT/BCrypt 登录、学生/导师基础页"),
        ("R2", "第 3 周", "过程材料：上传/外链、退回重交、设计评审、历史版本与鉴权下载"),
        ("R3", "第 4 周", "过程补齐：周报、仓库同步与手工兜底、测试报告统计、六步真实进度"),
        ("R4", "第 5–6 周 / v1.0", "导师总览、六步全链路联调、初版文档与答辩交付"),
        ("R5", "v1.1 · 11 月", "论文与答辩：版本审阅/定稿、资格审查/结果、总览聚合与文档增强"),
        ("R6", "v2.0 · 12 月", "管理员/8接口/工作台、旧 Token 失效、唯一课题、状态加固、四层验收与 PPT"),
    ]
    y = 1.80
    hline(slide, 0.80, y, 11.7, color=INK, thickness=0.020)
    y += 0.052
    for idx, (tag, time_text, task) in enumerate(rows):
        add_text(slide, 0.82, y + 0.095, 0.72, 0.34,
                 {"text": tag, "size": 18.5, "color": ACCENT if tag == "R6" else INK, "bold": True})
        add_text(slide, 1.62, y + 0.135, 1.72, 0.28,
                 {"text": time_text, "size": 12.6, "color": MUTED, "bold": True})
        add_text(slide, 3.22, y + 0.105, 7.35, 0.34,
                 {"text": task, "size": 14.0, "color": INK})
        add_text(slide, 10.76, y + 0.11, 1.66, 0.30,
                 {"text": "已完成", "size": 13.4, "color": TEAL, "bold": True, "align": PP_ALIGN.RIGHT})
        y += 0.60
        hline(slide, 0.80, y, 11.7, color=LINE_COLOR, thickness=0.009)
    rect(slide, 0.80, 5.72, 11.70, 0.93, fill=TEAL_SOFT, line=None)
    rect(slide, 0.80, 5.72, 0.075, 0.93, fill=TEAL)
    add_text(slide, 1.04, 5.84, 11.22, 0.30,
             {"text": "最终交付包", "size": 13.0, "color": TEAL, "bold": True})
    add_text(slide, 1.04, 6.15, 11.22, 0.42,
             {"text": "可运行源码 + H2 初始化/演示账号 + 自动化测试/验证脚本/CI + 验收记录与截图 + 文档 + 15 页答辩 PPT。",
              "size": 13.5, "color": INK, "bold": True})
    add_text(slide, 0.82, 6.75, 11.70, 0.24,
             {"text": "范围说明：管理员入口是经用户授权对 v1 冻结口径的调整；交付为本地课程版，不含线上部署与真实 MySQL 实测。",
              "size": 10.8, "color": MUTED})
    add_footer(slide, 5)
    n5 = ("【约 55 秒｜这一页讲什么】迭代分六轮：前四周按课程任务完成骨架、材料、设计评审、周报、仓库、测试报告和六步进度；"
          "第五六周做导师总览和初版交付；v1.1 追加论文版本、定稿和答辩；v2.0 按授权补管理员入口和可信加固。"
          "每一轮的交付都形成代码、测试和文档，而不是只写计划。最终交付包包括源码、H2 初始化、测试/脚本/CI、验收记录、截图、文档和本 PPT。"
          "范围上要说明，管理员是经授权调整 v1 冻结口径；仍是本地课程版，没有线上部署，MySQL 未实测。"
          "【过渡】下面进入模块介绍，先看最明显补上的管理员工作台。")
    notes(slide, n5)
    md_add("迭代路线与最终交付",
           ["R1 第1–2周：工程骨架、H2 种子、健康检查、JWT/BCrypt 登录、学生/导师基础页。",
            "R2 第3周：上传/外链、退回重交、设计评审、历史与鉴权下载。",
            "R3 第4周：周报、仓库同步/手工兜底、测试报告、六步进度。",
            "R4 第5–6周/v1.0：导师总览、联调、初版文档与交付。",
            "R5 v1.1：论文版本审阅/定稿、答辩资格/结果、总览聚合与文档增强。",
            "R6 v2.0：ADMIN/8 接口/工作台、旧 Token 失效、唯一课题、状态加固、四层验收与 PPT。",
            "最终交付：源码 + H2 初始化 + 测试/脚本/CI + 验收记录/截图/文档/15 页 PPT；本地课程版，未部署、MySQL 未实测。"], n5,
           "04 迭代路线与最终交付")

    # ============================================================
    # 06 模块：管理员工作台
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "管理员工作台：让账号、课题与归属真实可管理", size=27.5)
    admin_bullets = [
        ("独立入口与角色边界", "新增 ADMIN 与 /api/admin/**（8 个接口）；学生/导师访问 403，管理员也不能进入学生/导师业务接口。"),
        ("用户管理：一个页面完成维护", "关键词/角色/状态筛选；新建学生或导师、改名、启停、重置密码；危险操作二次确认。"),
        ("密码与会话可信", "密码 BCrypt 存储，列表/响应不含哈希或明文；停用或重置递增 token_version，旧 JWT 立即 401，重新启用不复活。"),
        ("课题与归属约束", "创建/编辑论文元数据，分配或改派；Service 校验 + project.student_id 唯一索引；改派后原导师立即失去访问。"),
        ("真实验收", "Chrome 页面建号建课 → 新账号登录看到自己课题 → 导师看到名下学生 → 改派、停用、重新启用全部生效。"),
    ]
    yy = 1.48
    for i, (lead, body) in enumerate(admin_bullets, 1):
        badge(slide, 0.80, yy + 0.02, 0.34, str(i), fill=ACCENT if i < 4 else TEAL, size=12.5)
        add_text(slide, 1.27, yy - 0.02, 5.40, 0.28,
                 {"text": lead, "size": 15.6, "color": INK, "bold": True})
        add_text(slide, 1.27, yy + 0.32, 5.40, 0.57,
                 {"text": body, "size": 12.6, "color": INK, "line_spacing": 1.15})
        yy += 0.94
    picture_box(slide, SHOTS / "v2-admin-disabled.png", 7.05, 1.46, w=5.58)
    add_text(slide, 7.05, 5.40, 5.58, 0.25,
             {"text": "最终代码 · 管理员工作台（真实 Chrome，停用后的 e2e 数据）",
              "size": 10.3, "color": MUTED})
    hline(slide, 7.05, 5.83, 5.58, color=LINE_COLOR, thickness=0.012)
    facts = [("8", "管理接口"), ("3", "角色隔离"), ("1 : 1", "学生 : 当前课题")]
    xx = 7.05
    for big, small in facts:
        add_text(slide, xx, 5.95, 1.85, 0.34,
                 {"text": big, "size": 20.5, "color": ACCENT, "bold": True})
        add_text(slide, xx, 6.33, 1.85, 0.24,
                 {"text": small, "size": 10.9, "color": MUTED})
        xx += 1.86
    add_text(slide, 0.82, 6.24, 5.90, 0.55,
             {"runs": [("后端测试 ", {"size": 12.5, "color": TEAL, "bold": True}),
                        ("AdminAndSecurityTest 15 项", {"size": 12.5, "color": INK, "bold": True}),
                        ("：建号建课题、重复/弱密码/错角色/停用、旧 JWT 401、改派隔离、唯一约束与管理员保护。",
                         {"size": 12.0, "color": MUTED})], "line_spacing": 1.16})
    add_footer(slide, 6)
    n6 = ("【约 60 秒｜这一页讲什么】模块一是我这轮补得最明显的管理员工作台。右边是最终代码在 Chrome 里的真实页面，"
          "可以看到已停用学生那一行和改派后的导师。左边五点是关键：一是独立角色和 8 个接口，服务端强制边界；"
          "二是用户搜索筛选、创建、改名、启停、重置都在页面；三是 BCrypt 存储、响应不暴露哈希/明文，停用/重置后旧 JWT 立即失效；"
          "四是课题元数据、分配/改派以及一学生一当前课题，服务和数据库索引双兜底；五是刚才那些都经过真实页面和 15 个新后端测试验证。"
          "【过渡】账号和课题能建出来之后，学生与导师怎样完成一次真实的过程材料退回重交？")
    notes(slide, n6)
    md_add("管理员工作台：让账号、课题与归属真实可管理",
           ["独立 ADMIN 与 /api/admin/** 8 接口；学生/导师 403；管理员不进入学生/导师业务。",
            "用户管理：搜索、角色/状态筛选、新建学生/导师、改名、启停、重置；危险操作确认。",
            "BCrypt 存储、不返回哈希/明文；停用/重置递增 token_version，旧 JWT 立即 401，重新启用不复活。",
            "课题：创建/编辑元数据、分配/改派；Service + `uk_project_student`；原导师立即失去访问。",
            "真实验收：Chrome 建号建课→登录看各自数据→改派/停用/重新启用；`AdminAndSecurityTest` 15 项。"], n6,
           "05 模块一：管理员工作台")

    # ============================================================
    # 07 模块：过程材料退回重交
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "过程材料：退回—重交—通过，三方看到同一条记录", size=27.5)
    stages = [
        ("v1 提交", "SUBMITTED · 待审核", BLUE, BLUE_SOFT),
        ("导师退回", "RETURNED · 评语必填", RED, RED_SOFT),
        ("学生重交 v2", "旧版保留 · 再审核", ACCENT, ACCENT_SOFT),
        ("导师通过", "APPROVED · 进度 1/6", TEAL, TEAL_SOFT),
    ]
    sx, sy, sw, gap = 0.76, 1.40, 2.58, 0.49
    for i, (head, sub, strong, soft) in enumerate(stages):
        cx = sx + i * (sw + gap)
        rect(slide, cx, sy, sw, 0.70, fill=soft, line=None)
        rect(slide, cx, sy, 0.065, 0.70, fill=strong)
        add_text(slide, cx + 0.18, sy + 0.09, sw - 0.25, 0.30,
                 {"text": head, "size": 15.8, "color": strong, "bold": True})
        add_text(slide, cx + 0.18, sy + 0.42, sw - 0.25, 0.23,
                 {"text": sub, "size": 11.0, "color": INK})
        if i < 3:
            arrow(slide, cx + sw + 0.02, sy + 0.16, gap - 0.04, text="→", size=21, color=strong, h=0.34)
    add_text(slide, 0.76, 2.38, 5.9, 0.28,
             {"text": "导师端  /  材料审核抽屉", "size": 14.3, "color": RED, "bold": True})
    advisor_crop = crop("v2-advisor-returned.png", (700, 556, 1275, 682), "advisor-material-returned.png")
    picture_box(slide, advisor_crop, 0.76, 2.73, w=5.92)
    add_text(slide, 0.76, 4.05, 5.92, 0.64,
             {"runs": [("① 退回必须写原因：", {"size": 13.1, "color": RED, "bold": True}),
                       ("“请补充异常流程与数据字典。” 与提交人、时间、评分一起保存，学生端可见。",
                        {"size": 13.1, "color": INK})]})
    add_text(slide, 0.76, 5.03, 5.92, 0.28,
             {"text": "同一条链上的三个后端约束", "size": 12.8, "color": RED, "bold": True})
    add_text(slide, 0.76, 5.37, 5.92, 0.95,
             {"text": "• 退回不填评语 → 400；\n• 待审核重复提交 → 400；\n• 重交追加版本，最新版决定步骤状态，旧版仍可下载。",
              "size": 12.4, "color": INK, "line_spacing": 1.18})
    add_text(slide, 7.02, 2.38, 5.62, 0.28,
             {"text": "学生端  /  看到同一条评语后重交", "size": 14.3, "color": TEAL, "bold": True})
    student_return_crop = crop("v2-student-returned.png", (145, 620, 1285, 842), "student-requirement-returned.png")
    picture_box(slide, student_return_crop, 7.02, 2.73, w=5.58)
    add_text(slide, 7.02, 3.98, 5.58, 0.30,
             {"text": "② 学生看到“已退回”与评语，按钮变为“重新提交”。",
              "size": 12.4, "color": INK, "bold": True})
    student_history = crop("v2-student-approved.png", (145, 1020, 1285, 1160), "student-history-approved.png")
    picture_box(slide, student_history, 7.02, 4.45, w=5.58)
    add_text(slide, 7.02, 5.20, 5.58, 0.90,
             {"runs": [("③ 通过后：", {"size": 12.5, "color": TEAL, "bold": True}),
                       ("v2 最新行“已通过”，v1 在提交历史中仍为“已退回”；顶部进度 1/6。旧版不覆盖，原因能回看。",
                        {"size": 12.5, "color": INK})], "line_spacing": 1.14})
    hline(slide, 0.76, 6.47, 11.86, color=LINE_COLOR, thickness=0.01)
    add_text(slide, 0.76, 6.60, 11.84, 0.28,
             {"text": "验证证据：真实浏览器 24 项检查覆盖提交、退回、重交、通过；断言页面文字与后端 200/400，不是只断言元素存在。",
              "size": 11.5, "color": MUTED})
    add_footer(slide, 7)
    n7 = ("【约 65 秒｜这一页讲什么】模块二是一条真实退回重交路径，不是只有成功截图。"
          "学生在最终页面提交需求 v1，状态待审核；导师在详情抽屉点退回，必须填原因，这里写的是‘请补充异常流程与数据字典’；"
          "学生重新登录后，同一行显示已退回和这条评语，按钮变成重新提交；交 v2 后历史里 v1、v2 都保留。"
          "导师通过 v2，学生端最新状态变已通过、进度变 1/6，旧版仍可下载。左下的三个后端约束说明原因必填、待审不可重交、最新版决定状态。"
          "整条流程由真 Chrome 实跑覆盖。"
          "【过渡】过程材料走完后，论文版本和答辩状态还有更复杂的门槛。")
    notes(slide, n7)
    md_add("过程材料：退回—重交—通过，三方看到同一条记录",
           ["真实 Chrome 路径：v1 提交（待审核）→ 导师退回（评语必填）→ 学生看到同一评语并重交 v2（v1 保留）→ 导师通过（最新已通过，进度 1/6）。",
            "最终代码截图裁切放大：导师端 v2-advisor-returned.png；学生端 v2-student-returned.png / v2-student-approved.png。",
            "后端约束：退回无评语 400；待审核重复提交 400；重交追加版本、最新版决定状态、旧版仍可下载。",
            "真实浏览器 24 项验收覆盖提交、退回、重交、通过；断言页面与 API 真实结果。"], n7,
           "06 模块二：过程材料")

    # ============================================================
    # 08 模块：论文稿件
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "论文稿件：版本只追加，只有最新通过稿能定稿", size=28)
    add_text(slide, 0.82, 1.29, 11.7, 0.32,
             {"text": "论文独立于六步材料：每个版本保留文件、题目、说明、查重率与导师意见，不覆盖历史。",
              "size": 14.0, "color": MUTED})
    # 主流程
    add_text(slide, 0.82, 1.78, 3.5, 0.28,
             {"text": "论文版本主流程", "size": 15.4, "color": BLUE, "bold": True})
    flow_node(slide, 0.82, 2.15, 1.80, 0.76, "提交 v1", "SUBMITTED", BLUE_SOFT, BLUE, BLUE, INK)
    arrow(slide, 2.66, 2.31, 0.35, size=20, color=BLUE, h=0.32)
    flow_node(slide, 3.04, 2.15, 2.03, 0.76, "导师审阅", "APPROVED / RETURNED", RGBColor(0xEC, 0xE7, 0xDC), LINE_COLOR, INK, MUTED, 14.3, 10.0)
    arrow(slide, 5.11, 2.31, 0.35, size=20, color=BLUE, h=0.32)
    flow_node(slide, 5.49, 2.15, 1.82, 0.76, "待定稿", "APPROVED", TEAL_SOFT, TEAL, TEAL, INK)
    arrow(slide, 7.35, 2.31, 0.35, size=20, color=TEAL, h=0.32)
    flow_node(slide, 7.73, 2.15, 2.13, 0.76, "学生确认定稿", "最新稿 + 查重 ≤30%", TEAL_SOFT, TEAL, TEAL, INK, 13.8, 10.2)
    arrow(slide, 9.89, 2.31, 0.35, size=20, color=TEAL, h=0.32)
    flow_node(slide, 10.27, 2.15, 1.96, 0.76, "已定稿", "FINALIZED · final_flag", TEAL, TEAL, WHITE, WHITE, 14.3, 9.6)
    # 退回与新版本回路
    rect(slide, 0.82, 3.25, 5.55, 0.92, fill=RED_SOFT, line=None)
    rect(slide, 0.82, 3.25, 0.065, 0.92, fill=RED)
    add_text(slide, 1.04, 3.35, 5.18, 0.27,
             {"text": "退回 RETURNED：必须填写审阅意见", "size": 13.8, "color": RED, "bold": True})
    add_text(slide, 1.04, 3.68, 5.18, 0.40,
             {"text": "学生提交新版本 v2 → 重新审阅、重新定稿；旧版本仍保留可下载。",
              "size": 12.3, "color": INK})
    rect(slide, 6.60, 3.25, 5.63, 0.92, fill=ACCENT_SOFT, line=None)
    rect(slide, 6.60, 3.25, 0.065, 0.92, fill=ACCENT)
    add_text(slide, 6.82, 3.35, 5.20, 0.27,
             {"text": "已定稿后又提交 v2", "size": 13.8, "color": ACCENT, "bold": True})
    add_text(slide, 6.82, 3.68, 5.20, 0.40,
             {"text": "先清除同课题旧 final_flag → v2 进入 SUBMITTED，重新审阅/定稿。",
              "size": 12.3, "color": INK})
    # 定稿四道门槛
    add_text(slide, 0.82, 4.43, 6.0, 0.30,
             {"text": "定稿的四道门槛（缺一即 400）", "size": 15.8, "color": INK, "bold": True})
    guards = [
        ("01", "最新版本", "旧 v1 即使曾通过，v2 出现后也不能再拿 v1 定稿。"),
        ("02", "已通过", "只有导师审阅为 APPROVED 的稿件才能确认定稿。"),
        ("03", "查重率 ≤ 30%", "查重率必须非空、0–100；超阈值不允许定稿。"),
        ("04", "未锁定", "答辩 SUBMITTED / APPROVED / COMPLETED 时论文锁定。"),
    ]
    gx = 0.82
    for num, label, detail in guards:
        rect(slide, gx, 4.85, 2.78, 1.16, fill=RGBColor(0xEE, 0xE8, 0xDD), line=None)
        add_text(slide, gx + 0.14, 4.95, 0.44, 0.27,
                 {"text": num, "size": 12.5, "color": ACCENT, "bold": True})
        add_text(slide, gx + 0.60, 4.93, 2.05, 0.28,
                 {"text": label, "size": 13.8, "color": INK, "bold": True})
        add_text(slide, gx + 0.14, 5.34, 2.52, 0.55,
                 {"text": detail, "size": 11.2, "color": INK, "line_spacing": 1.16})
        gx += 2.94
    rect(slide, 0.82, 6.25, 11.70, 0.48, fill=ACCENT)
    add_text(slide, 1.02, 6.355, 11.30, 0.30,
             {"text": "并发/重复保护：条件更新检查影响行数；重复定稿或旧稿被拒，新版本清旧标记并清理失败上传文件。",
              "size": 13.1, "color": WHITE, "bold": True})
    add_footer(slide, 8)
    n8 = ("【约 60 秒｜这一页讲什么】模块三看论文稿件。先看上面主流程：v1 提交 SUBMITTED，导师审阅给出 APPROVED 或 RETURNED，"
          "APPROVED 后是待定稿，学生确认后才 FINALIZED。如果退回，必须填意见；学生交 v2 后重新审阅、重新定稿，旧版还在。"
          "已定稿后再交新版本，先清掉旧 final_flag，所以定稿永远指向最新。下方四道门槛：必须最新版本、必须已通过、查重率非空且不超过 30%、且未被答辩锁定，"
          "缺一就返回 400。定稿用条件更新防并发重复，旧版本 v1 即使通过也不能绕过 v2 定稿。"
          "【过渡】论文定稿后如何进入答辩？下一页看资格、结果与锁定。")
    notes(slide, n8)
    md_add("论文稿件：版本只追加，只有最新通过稿能定稿",
           ["主流程：提交 v1（SUBMITTED）→ 导师审阅（APPROVED/RETURNED）→ 待定稿（APPROVED）→ 学生确认定稿 → 已定稿（FINALIZED）。",
            "退回必须填写审阅意见；退回后交新版本，重新审阅/定稿，旧版仍可下载。",
            "已定稿后再提交 v2：清除同课题旧 final_flag，v2 进入 SUBMITTED，重新审阅/定稿。",
            "定稿四道门槛（缺一 400）：最新版本；已通过；查重率非空且 0–100、≤30%；未锁定（答辩 SUBMITTED/APPROVED/COMPLETED 锁定）。",
            "条件更新防并发重复；重复定稿/旧稿定稿被拒；失败上传文件清理。"], n8,
           "07 模块三：论文稿件")

    # ============================================================
    # 09 模块：答辩申请与结果
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "答辩管理：能答辩的是仍然有效的定稿", size=29)
    add_text(slide, 0.82, 1.29, 11.7, 0.32,
             {"text": "申请、资格、安排与结果都挂在同一课题；论文锁定与解锁跟随答辩状态。",
              "size": 14.0, "color": MUTED})
    flow_node(slide, 0.82, 1.86, 2.30, 0.80, "论文定稿", "FINALIZED · 有效定稿", TEAL_SOFT, TEAL, TEAL, INK, 15.0, 10.3)
    arrow(slide, 3.15, 2.05, 0.38, size=21, color=BLUE, h=0.34)
    flow_node(slide, 3.57, 1.86, 2.30, 0.80, "申请答辩", "SUBMITTED", BLUE_SOFT, BLUE, BLUE, INK, 15.0, 10.5)
    arrow(slide, 5.90, 2.05, 0.38, size=21, color=TEAL, h=0.34)
    flow_node(slide, 6.32, 1.86, 2.45, 0.80, "资格审查通过", "APPROVED", TEAL_SOFT, TEAL, TEAL, INK, 14.6, 10.4)
    arrow(slide, 8.80, 2.05, 0.38, size=21, color=TEAL, h=0.34)
    flow_node(slide, 9.22, 1.86, 3.02, 0.80, "录入答辩结果", "COMPLETED · PASS / FAIL", TEAL, TEAL, WHITE, WHITE, 14.6, 10.4)
    # 退回与解锁
    rect(slide, 0.82, 2.95, 11.72, 0.82, fill=RED_SOFT, line=None)
    rect(slide, 0.82, 2.95, 0.065, 0.82, fill=RED)
    add_text(slide, 1.06, 3.055, 2.26, 0.31,
             {"text": "RETURNED 退回 →", "size": 14.5, "color": RED, "bold": True})
    add_text(slide, 3.22, 3.045, 9.10, 0.31,
             {"text": "论文解锁：可提交新版本 → 重新审阅/定稿 → 重新申请", "size": 14.2, "color": INK, "bold": True})
    add_text(slide, 3.22, 3.38, 9.10, 0.28,
             {"text": "原审核意见、答辩安排、成绩与结果清空；重新申请时绑定当前有效定稿版本。", "size": 12.3, "color": MUTED})
    # 三条守卫
    guards = [
        ("资格守卫", "审查通过前核对关联 thesis_draft_id 属于同课题、仍 APPROVED 且 final_flag=true；失效 → 400，申请保持 SUBMITTED。", BLUE),
        ("锁定守卫", "SUBMITTED / APPROVED / COMPLETED 时提交新论文或再次定稿 → 400；只有 RETURNED 解锁。", ACCENT),
        ("结果守卫", "仅 APPROVED 可录入答辩时间、地点、委员会、成绩 0–100 与 PASS/FAIL；重复录入 → 400。", TEAL),
    ]
    y = 4.06
    for idx, (head, body, color) in enumerate(guards, 1):
        badge(slide, 0.84, y + 0.10, 0.40, str(idx), fill=color, size=13)
        add_text(slide, 1.40, y + 0.03, 2.18, 0.33,
                 {"text": head, "size": 16.0, "color": color, "bold": True})
        add_text(slide, 3.55, y + 0.005, 8.92, 0.65,
                 {"text": body, "size": 14.1, "color": INK, "line_spacing": 1.18})
        if idx < 3:
            hline(slide, 0.86, y + 0.78, 11.58, color=LINE_COLOR, thickness=0.009)
        y += 0.83
    rect(slide, 0.82, 6.54, 11.70, 0.30, fill=RGBColor(0xEA, 0xE3, 0xD7), line=None)
    add_text(slide, 0.96, 6.575, 11.42, 0.24,
             {"text": "每课题一条答辩记录：待审核/已通过/已完成不可重复申请；答辩完成仍可查看成绩、安排与评语。",
              "size": 11.8, "color": INK})
    add_footer(slide, 9)
    n9 = ("【约 55 秒｜这一页讲什么】模块四看答辩。上面流程：先有有效定稿才能申请，申请后是 SUBMITTED，导师资格审查通过是 APPROVED，"
          "最后录入结果 PASS/FAIL 变成 COMPLETED。三条守卫：资格守卫在通过前回查关联论文仍然 APPROVED 且 final_flag=true，失效就 400、申请还是待审核；"
          "锁定守卫规定待审核、资格通过、已完成三种状态都不能再改论文，被退回 RETURNED 才解锁，旧意见和安排清空，重新申请会绑定最新有效定稿；"
          "结果守卫只有资格通过后才能录成绩和安排，重复录入被拒。每课题只有一条答辩记录。"
          "【过渡】前面几个模块背后，导师总览怎么把六步进度和这些状态汇总成一个答案？")
    notes(slide, n9)
    md_add("答辩管理：能答辩的是仍然有效的定稿",
           ["主流程：论文定稿 FINALIZED → 申请答辩 SUBMITTED → 资格审查通过 APPROVED → 录入结果 COMPLETED（PASS/FAIL）。",
            "RETURNED 退回即解锁：可提交新版本 → 重新审阅/定稿 → 重新申请；旧审核意见、答辩安排、成绩清空并绑定最新定稿。",
            "资格守卫：通过前核对关联 thesis_draft_id 属同课题、仍 APPROVED 且 final_flag=true；失效 400，申请保持 SUBMITTED。",
            "锁定守卫：SUBMITTED/APPROVED/COMPLETED 提交新论文或再定稿 400；只有 RETURNED 解锁。",
            "结果守卫：仅 APPROVED 可录时间/地点/委员会/成绩0–100/PASS/FAIL；重复结果 400。每课题一条记录，重复申请被拒。"], n9,
           "08 模块四：答辩管理")

    # ============================================================
    # 10 模块：导师总览与进度推导
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "导师总览与进度：不存阶段表，一屏算出同一答案", size=27.5)
    add_text(slide, 0.82, 1.29, 11.7, 0.32,
             {"text": "学生端、导师总览、学生详情都调用 ProjectProgressService；没有“阶段完成表”，进度从业务事实实时推导。",
              "size": 13.6, "color": MUTED})
    labels = ["需求文档", "原型", "设计评审", "周报", "代码仓库", "测试报告"]
    box_x = [0.94, 2.83, 4.72, 6.61, 8.50, 10.39]
    bw = 1.55
    add_text(slide, 0.84, 1.81, 5.4, 0.30,
             {"text": "情况 A　需求 v1 已通过", "size": 15.0, "color": TEAL, "bold": True})
    for i, label in enumerate(labels):
        fill = TEAL if i == 0 else RGBColor(0xE3, 0xE8, 0xE5)
        fg = WHITE if i == 0 else RGBColor(0x78, 0x86, 0x84)
        rect(slide, box_x[i], 2.20, bw, 0.66, fill=fill, line=None if i == 0 else LINE_COLOR)
        add_text(slide, box_x[i], 2.28, bw, 0.23,
                 {"text": label, "size": 13.0, "color": fg, "bold": i == 0, "align": PP_ALIGN.CENTER})
        add_text(slide, box_x[i], 2.55, bw, 0.23,
                 {"text": "已通过" if i == 0 else ("待提交" if i == 1 else "—"),
                  "size": 10.5, "color": fg, "align": PP_ALIGN.CENTER})
    rect(slide, 0.94, 2.995, bw, 0.055, fill=TEAL)
    add_text(slide, 0.94, 3.07, 4.2, 0.28,
             {"text": "连续完成前缀 = 第 1 步　→　已完成 1 / 6", "size": 12.0, "color": TEAL, "bold": True})
    add_text(slide, 0.84, 3.53, 10.5, 0.30,
             {"text": "情况 B　需求 v1 通过后又重交 v2", "size": 15.0, "color": ACCENT, "bold": True})
    for i, label in enumerate(labels):
        fill = ACCENT if i == 0 else RGBColor(0xE8, 0xE7, 0xE1)
        fg = WHITE if i == 0 else RGBColor(0x8A, 0x88, 0x80)
        rect(slide, box_x[i], 3.90, bw, 0.66, fill=fill, line=None if i == 0 else LINE_COLOR)
        add_text(slide, box_x[i], 3.98, bw, 0.23,
                 {"text": label, "size": 13.0, "color": fg, "bold": i == 0, "align": PP_ALIGN.CENTER})
        add_text(slide, box_x[i], 4.25, bw, 0.23,
                 {"text": "待审核" if i == 0 else "暂不计入", "size": 10.5, "color": fg, "align": PP_ALIGN.CENTER})
    rect(slide, 2.83, 4.695, 9.11, 0.055, fill=RGBColor(0x9D, 0xA6, 0xA3))
    add_text(slide, 2.83, 4.76, 9.11, 0.28,
             {"text": "后面五步即使已有数据，也被“未完成的连续前缀”挡住：已完成 0 / 6", "size": 12.0,
              "color": RED, "bold": True})
    hline(slide, 0.76, 5.25, 11.86, color=LINE_COLOR, thickness=0.012)
    add_text(slide, 0.78, 5.42, 5.6, 0.31,
             {"text": "为什么这样选", "size": 15.6, "color": INK, "bold": True})
    add_text(slide, 0.78, 5.79, 5.68, 0.73,
             {"text": "少一张会过期的“阶段完成表”，也少一份要与材料/评审对账的副本；总览、详情、学生端永远从同一事实推导。",
              "size": 13.5, "color": INK, "line_spacing": 1.17})
    add_text(slide, 6.78, 5.42, 5.6, 0.31,
             {"text": "导师总览读到什么 / 代价与边界", "size": 15.6, "color": ACCENT, "bold": True})
    add_text(slide, 6.78, 5.79, 5.72, 0.83,
             {"text": "一屏给出学生数、材料/周报/论文/答辩待办、六步矩阵、完成率与最近动态。代价：重交会回退、每次计算；周报已有 1 篇已批阅即完成，后续新待批阅不回退。",
              "size": 12.6, "color": INK, "line_spacing": 1.15})
    add_footer(slide, 10)
    n10 = ("【约 60 秒｜这一页讲什么】模块五是导师总览背后的进度设计。情况 A：需求 v1 已通过，连续完成前缀是 1，所以 1/6；"
           "情况 B：通过后又重交 v2，第一步回到待审核，连续前缀变成 0，后面五步即使已有数据也被挡住、暂不计入。"
           "代价是重交回退、每次计算；收益是没有过期副本，学生端、总览、详情都得到同一个答案。周报特例是至少一篇已批阅即完成，后续新待审不回退。"
           "导师总览就用这套事实一屏给出六步矩阵、待办、完成率和最近动态。"
           "【过渡】业务功能讲完，技术亮点先看权限：旧 Token 为什么在停用后立刻 401？")
    notes(slide, n10)
    md_add("导师总览与进度：不存阶段表，一屏算出同一答案",
           ["学生端、导师总览、详情共用 ProjectProgressService；不建阶段完成表。",
            "六步：需求 → 原型 → 设计评审 → 周报 → 代码仓库 → 测试报告；按连续完成前缀统计。",
            "情况 A 需求 v1 已通过 → 1/6；情况 B 通过后重交 v2 → 需求待审核、前缀 0/6，后面五步即使有记录也暂不计入。",
            "收益：业务事实唯一来源，不会“材料在审、进度全绿”；代价：重交回退、每次计算。",
            "周报边界：至少 1 篇已批阅即完成，后续新待审不回退；总览一屏展示学生数、各类待办、六步矩阵、完成率、最近动态。"], n10,
           "09 模块五：导师总览与进度")

    # ============================================================
    # 11 技术亮点：权限即时失效
    # ============================================================
    slide = prs.slides.add_slide(blank)
    set_bg(slide, INK)
    add_title_dark(slide, "技术亮点：权限变更即时生效，旧 Token 下一次请求即 401", size=25.5)
    add_text(slide, 0.82, 1.28, 11.7, 0.32,
             {"text": "权限变更不能只影响“下一次登录”。每个受保护请求都回查账号当前状态，而不是只信 JWT 里的旧声明。",
              "size": 13.5, "color": RGBColor(0xC5, 0xD1, 0xDE)})
    add_text(slide, 0.84, 1.78, 5.7, 0.34,
             {"text": "请求到来时，AuthInterceptor 做三件事", "size": 17.2, "color": GOLD, "bold": True})
    checks = [
        ("01", "先验签 JWT", "取出 userId、role 与 tokenVersion(v)。签名有效还不够。"),
        ("02", "回查 sys_user", "存在？enabled=true？token_version 是否等于 v？任一失败 → 401。"),
        ("03", "按当前角色判路径", "/student/** 仅 STUDENT；/advisor/** 仅 ADVISOR；/admin/** 仅 ADMIN。"),
    ]
    cy = 2.31
    vline(slide, 1.07, cy + 0.33, 2.24, color=RGBColor(0x3A, 0x55, 0x72), thickness=0.018)
    for num, head, body in checks:
        badge(slide, 0.86, cy, 0.39, num, fill=ACCENT, size=11.5)
        add_text(slide, 1.44, cy - 0.02, 5.10, 0.32,
                 {"text": head, "size": 16.0, "color": PAPER, "bold": True})
        add_text(slide, 1.44, cy + 0.35, 5.10, 0.54,
                 {"text": body, "size": 12.9, "color": RGBColor(0xC5, 0xD1, 0xDE), "line_spacing": 1.15})
        cy += 0.91
    hline(slide, 0.82, 5.38, 5.70, color=RGBColor(0x35, 0x4C, 0x65), thickness=0.012)
    add_text(slide, 0.82, 5.55, 5.70, 0.95,
             {"runs": [("设计取舍：", {"size": 13.0, "color": GOLD, "bold": True}),
                         ("每请求多一次用户主键查询，没有引入 Redis 黑名单；换来停用/重置即时失效与更少中间件。同时用前置状态条件更新防重复审核。",
                          {"size": 13.0, "color": RGBColor(0xC5, 0xD1, 0xDE), "line_spacing": 1.17})]})
    add_text(slide, 7.04, 1.78, 5.54, 0.34,
             {"text": "一次停用、重新启用的完整事件", "size": 17.2, "color": GOLD, "bold": True})
    cols = [("时刻", 0.58), ("事件", 2.30), ("版本", 0.92), ("结果", 1.50)]
    tx, ty = 7.04, 2.31
    rect(slide, tx, ty, 5.58, 0.37, fill=RGBColor(0x24, 0x3C, 0x58))
    xx = tx + 0.12
    for label, cw in cols:
        add_text(slide, xx, ty + 0.08, cw, 0.23,
                 {"text": label, "size": 11.1, "color": RGBColor(0x9D, 0xB1, 0xC5), "bold": True})
        xx += cw
    rows = [
        ("T0", "登录成功，拿到 JWT", "v=0", "发令牌", BLUE_SOFT, INK),
        ("T1", "管理员停用账号", "0 → 1", "enabled=false", ACCENT_SOFT, INK),
        ("T2", "旧 JWT 调 /api/auth/me", "旧 v=0", "401 失效", RED_SOFT, RED),
        ("T3", "管理员重新启用账号", "1 → 2", "enabled=true", TEAL_SOFT, INK),
        ("T4", "再拿停用前 JWT 调接口", "旧 v=0", "仍 401", RED_SOFT, RED),
        ("T5", "用原密码重新登录", "新 v=2", "200 新会话", TEAL_SOFT, TEAL),
    ]
    ry = ty + 0.37
    for idx, (t, event, ver, result, fill, fg) in enumerate(rows):
        rect(slide, tx, ry, 5.58, 0.53, fill=fill, line=None if idx < len(rows) - 1 else LINE_COLOR)
        xx = tx + 0.12
        vals = [t, event, ver, result]
        for j, (cw, value) in enumerate(zip([c[1] for c in cols], vals)):
            add_text(slide, xx, ry + 0.135, cw, 0.27,
                     {"text": value, "size": 11.2 if j != 1 else 11.6, "color": fg,
                      "bold": j in (0, 3), "font": MONO if j == 2 else FONT})
            xx += cw
        ry += 0.53
    add_text(slide, 7.04, ry + 0.13, 5.58, 0.54,
             {"text": "浏览器真实验收：停用后用旧 JWT 请求 /api/auth/me 得到 401；登录页提示“账号已停用，请联系管理员”。",
              "size": 12.0, "color": RGBColor(0xC5, 0xD1, 0xDE), "line_spacing": 1.15})
    add_footer(slide, 11, dark=True)
    n11 = ("【约 60 秒｜这一页讲什么】技术亮点一是权限即时失效。旧实现只验 JWT 签名，停用或重置后旧 Token 还能用到过期。"
           "我们保留 JWT，但拦截器每次请求回查数据库：用户存在、enabled=true、token_version 匹配，再按数据库当前角色判路径。"
           "右边事件序列：T0 登录拿到 v0；T1 管理员停用，版本变1且禁用；T2 旧 JWT 立刻 401；T3 重新启用版本继续增加；"
           "T4 停用前旧 JWT 仍然 401；T5 用原密码重新登录拿到新版本才 200。"
           "取舍是每请求一次用户主键查询，没有引入 Redis；在课程单机规模下可接受。浏览器和测试都实测了 401。"
           "【过渡】这些保证不是只靠单元测试，真实浏览器验收还抓到了一个生产构建上的缺陷。")
    notes(slide, n11)
    md_add("技术亮点：权限变更即时生效，旧 Token 下一次请求即 401",
           ["AuthInterceptor：验签 JWT（取 userId/role/tokenVersion）→ 回查 sys_user（存在、enabled、版本匹配）→ 按当前角色判路径。",
            "任一账号状态失败 401；角色不匹配 403；角色来自数据库当前值。",
            "事件：T0 登录 v0；T1 停用 0→1 enabled=false；T2 旧 JWT /api/auth/me → 401；T3 重新启用 1→2；T4 旧 JWT 仍 401；T5 新登录 v2 → 200。",
            "重置密码同样递增版本：旧密码/旧 JWT 失效、新密码可登录。",
            "取舍：每请求一次用户主键查询，无 Redis 黑名单/多实例压测；配合前置状态条件更新防重复审核。"], n11,
           "10 技术亮点")

    # ============================================================
    # 12 工程质量
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "工程质量：测试、构建与 CI 的证据链", size=30)
    add_text(slide, 0.80, 1.28, 11.7, 0.33,
             {"text": "最终代码实跑 2026-12-28：62 个后端、21 个前端、24 项真实浏览器、70 项独立 API；远端 CI 也已成功。",
              "size": 13.8, "color": MUTED})
    evidence = [
        ("62", "后端自动化", "JUnit 5 + MockMvc + H2 内存库", "原 47 保留 + 新增 15：管理员、跨角色、旧 Token、重复审核/定稿/答辩边界、唯一索引。", "mvn -q test", TEAL),
        ("21", "前端单元与组件", "Vitest + Vue Test Utils + jsdom", "6 个文件：三角色路由、账号/课题/重置表单、状态推导、单飞锁、API 包装、公共页头组件。", "npm test", BLUE),
        ("24", "真实 Chrome 端到端", "Playwright Core + Vite preview + 独立内存库", "管理员建号建课 → 学生提交 → 导师退回 → 重交 → 通过；改派、停用旧 Token 401、重新启用。", "node scripts/browser-e2e.mjs", ACCENT),
        ("70", "独立 API 验收回归", "Python urllib + 全新 H2 文件库", "保留 v1.1 六步、周报、仓库、测试报告、论文版本/定稿、答辩资格/结果的主链回归。", "python scripts/acceptance-e2e.py", RGBColor(0x8A, 0x62, 0x2E)),
    ]
    y = 1.75
    for number, title, method, desc, command, color in evidence:
        add_text(slide, 0.80, y - 0.035, 1.24, 0.68,
                 {"text": number, "size": 39, "color": color, "bold": True})
        add_text(slide, 2.08, y + 0.005, 3.05, 0.33,
                 {"text": title, "size": 16.6, "color": INK, "bold": True})
        add_text(slide, 2.08, y + 0.385, 3.05, 0.30,
                 {"text": method, "size": 11.0, "color": MUTED})
        add_text(slide, 5.18, y + 0.01, 4.10, 0.69,
                 {"text": desc, "size": 12.5, "color": INK, "line_spacing": 1.14})
        rect(slide, 9.47, y + 0.04, 3.08, 0.52, fill=RGBColor(0xEA, 0xE0, 0xCE), line=None)
        add_text(slide, 9.58, y + 0.148, 2.88, 0.27,
                 {"text": command, "size": 8.5 if len(command) > 28 else 10.0, "color": INK,
                  "font": MONO, "bold": True})
        hline(slide, 0.80, y + 0.86, 11.78, color=LINE_COLOR, thickness=0.008)
        y += 1.04
    add_text(slide, 0.80, 6.08, 11.78, 0.31,
             {"runs": [("统计与构建：", {"size": 12.5, "color": INK, "bold": True}),
                         ("37 映射方法 · 8 表 · 主入口 230.73 kB · 无大包构建警告 · 远端 CI verify run #2 success。",
                          {"size": 12.5, "color": INK})]})
    add_text(slide, 0.80, 6.50, 11.78, 0.31,
             {"runs": [("边界不包装：", {"size": 12.9, "color": ACCENT, "bold": True}),
                         ("未部署 · 真实 MySQL 未实测 · 未做压测/覆盖率 · 未做现场答辩彩排 · 未做提醒/导出/操作日志/在线预览。",
                          {"size": 12.9, "color": ACCENT, "bold": True})]})
    add_footer(slide, 12)
    n12 = ("【约 55 秒｜这一页讲什么】工程质量用四层证据回答不同问题。62 个后端测试证明接口权限和状态边界；"
           "21 个前端测试证明路由、表单、状态和防重复提交；24 项真实 Chrome 验收证明用户能在生产 preview 上点击、上传、切换角色；"
           "70 项独立 API 回归保护原六步与论文答辩。工程上还有：37 个映射方法、8 张表、主入口 230.73 kB 且无构建警告，"
           "GitHub Actions verify 的 run #2 实际 completed/success。"
           "下面橙字是不宣称的边界：未部署、真实 MySQL 未实测、没做压测覆盖率和现场彩排，也没铺可选增强。"
           "【过渡】这些数字背后有真实返工和过程资产，下一页用一次 CORS 403 说明。")
    notes(slide, n12)
    md_add("工程质量：测试、构建与 CI 的证据链",
           ["后端 62：JUnit5+MockMvc+H2；原 47 保留 + AdminAndSecurityTest 新 15。",
            "前端 21：6 个 Vitest 文件；路由、表单、状态、单飞锁、API 包装、公共页头。",
            "真实 Chrome 24：管理员建号建课 → 学生提交 → 导师退回 → 重交 → 通过；改派/停用/重新启用；页面脚本错误0、5xx0。",
            "独立 API 70：Python 对全新 H2 文件库跑 v1.1 六步与论文答辩回归。",
            "统计/构建：37 映射、8 表、主入口 230.73 kB（gzip87.66）、无 >500kB 警告；GitHub Actions verify run #2 success。",
            "边界不包装：未部署、真实 MySQL 未实测、未压测/覆盖率、未现场彩排；未做提醒/导出/日志/在线预览。"], n12,
           "11 工程质量")

    # ============================================================
    # 13 迭代协作与过程资产
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "迭代协作与过程资产：把返工写成可复跑的流程", size=28)
    add_text(slide, 0.80, 1.28, 11.7, 0.32,
             {"text": "1 人开发，用 Git 小步提交、自动化与文档把每次修改沉淀成可复验的资产。",
              "size": 13.8, "color": MUTED})
    # 左：真实缺陷
    add_text(slide, 0.80, 1.73, 5.75, 0.30,
             {"text": "一次真实返工：生产 preview 的管理员登录 403", "size": 16.2, "color": ACCENT, "bold": True})
    rect(slide, 0.80, 2.08, 5.70, 1.10, fill=CODE_BG, line=CODE_LINE, line_width=0.9)
    code_lines = [
        ("POST /api/auth/login", "→  403", GOLD, True),
        ('{"code":403, "message":"Invalid CORS request"}', "", RGBColor(0xCD, 0xDA, 0xE8), False),
        ("Origin :14173  ≠  旧白名单 :5173", "", GOLD, False),
        ("preview 代理保留 Origin，Spring 提前拒绝", "", RGBColor(0xF0, 0x9A, 0x8E), False),
    ]
    cy = 2.215
    for left, right, col, bold in code_lines:
        if left or right:
            runs = [(left, {"color": col, "bold": bold})]
            if right:
                runs.append(("   " + right, {"color": col, "bold": bold}))
            add_text(slide, 0.98, cy, 5.36, 0.28,
                     {"runs": runs, "size": 10.8, "font": MONO, "line_spacing": 1.0})
        cy += 0.235
    add_text(slide, 0.82, 3.24, 5.68, 0.30,
             {"text": "发现 → 定位 → 修复 CORS 来源 → 重建 → 复跑 24/24", "size": 12.3,
              "color": INK, "bold": True})
    add_text(slide, 0.82, 3.68, 5.68, 0.29,
             {"text": "过程资产  /  可复跑的证据", "size": 15.8, "color": TEAL, "bold": True})
    assets = [
        ("验收记录.md", "：基线、实跑、失败/修复、最终哈希与未验证项"),
        ("11 张 v2-*.png", "：最终 Chrome 截图（退回重交 / 管理）"),
        ("验证脚本", "：verify.ps1、browser-e2e.mjs、project-stats.py"),
        ("CI 配置", "：三 job 工作流，verify run #2 已成功"),
        ("答辩资产", "：15 页 PPTX / 讲稿 / 生成与检查脚本"),
    ]
    yy = 4.07
    for lead, item in assets:
        add_text(slide, 0.84, yy, 5.68, 0.30,
                 {"runs": [("▸ ", {"size": 11.5, "color": TEAL, "bold": True}),
                             (lead, {"size": 11.5, "color": INK, "bold": True}),
                             (item, {"size": 11.3, "color": INK})]})
        yy += 0.37
    vline(slide, 6.72, 1.76, 4.98, color=LINE_COLOR, thickness=0.014)
    # 右：迭代闭环
    add_text(slide, 7.02, 1.75, 5.40, 0.30,
             {"text": "迭代闭环：首轮 v2.0 提交链", "size": 16.2, "color": BLUE, "bold": True})
    commits = [
        ("2f8966c", "后端管理员、唯一约束、状态加固与 15 个测试"),
        ("4b20fa7", "前端工作台、可测性、浏览器验收与 CI 配置"),
        ("84af882", "需求/设计/手册/报告同步与首版答辩 PPT"),
        ("f89718f", "验证截图隔离，避免污染已提交证据"),
        ("b1a2494", "远端 CI 成功与干净副本复验补记"),
    ]
    yy = 2.14
    for sha, desc in commits:
        rect(slide, 7.03, yy + 0.03, 0.93, 0.32, fill=RGBColor(0xEA, 0xE0, 0xCE), line=None)
        add_text(slide, 7.11, yy + 0.085, 0.83, 0.22,
                 {"text": sha, "size": 9.5, "color": INK, "font": MONO, "bold": True, "align": PP_ALIGN.CENTER})
        add_text(slide, 8.10, yy + 0.035, 4.40, 0.35,
                 {"text": desc, "size": 12.3, "color": INK})
        yy += 0.49
    hline(slide, 7.03, 4.63, 5.10, color=LINE_COLOR, thickness=0.012)
    add_text(slide, 7.03, 4.77, 5.40, 0.30,
             {"text": "证据闭环（本机 + 远端）", "size": 15.8, "color": ACCENT, "bold": True})
    loop = [
        "提交前读状态、查 diff，并跑测试与构建",
        "真 Chrome 发现 CORS 403 → 修复 → 24/24",
        "clone H2：npm ci + verify 退出 0，改动 0",
        "最终推送哈希一致；CI run #2 success",
    ]
    yy = 5.16
    for idx, item in enumerate(loop, 1):
        badge(slide, 7.04, yy + 0.02, 0.27, str(idx), fill=ACCENT if idx in (2, 3) else BLUE, size=10.4)
        add_text(slide, 7.43, yy, 4.90, 0.28, {"text": item, "size": 11.6, "color": INK})
        yy += 0.36
    add_text(slide, 0.82, 6.59, 11.66, 0.28,
             {"text": "结论：每个数字都能从代码/命令/日志复跑，每次返工都有下一轮防回归。",
              "size": 12.3, "color": INK, "bold": True})
    add_footer(slide, 13)
    n13 = ("【约 60 秒｜这一页讲什么】过程资产不是堆文档，而是让返工可复现。左边是真实缺陷：第一次跑真实浏览器，管理员登录返回 403 Invalid CORS request；"
           "定位是 preview 端口 14173 不在旧白名单 5173，代理保留了 Origin。修复本机来源模式后重建后端、复跑 24/24。"
           "右边是首轮五个小步提交：后端加固、前端与验收、文档 PPT、截图污染修复、验收补记。"
           "过程资产包括验收记录、11 张最终截图、一条命令脚本、CI 配置和可重复生成的 PPT。"
           "最后从 GitHub 重新 clone，npm ci 和 verify 都成功，运行后已跟踪文件零改动；远端 CI run #2 也成功。"
           "【过渡】最后用一页总结已经交付什么、后面还缺什么。")
    notes(slide, n13)
    md_add("迭代协作与过程资产：把返工写成可复跑的流程",
           ["真实返工：真实 Chrome 首次跑管理员登录 403 `Invalid CORS request`；根因 preview 14173 不在旧白名单 5173、代理保留 Origin。修复本机来源模式、重建后 24/24。",
            "首轮 v2.0 提交链：2f8966c 后端加固与测试 → 4b20fa7 前端可测/Chrome/CI → 84af882 文档与首版 PPT → f89718f 截图证据隔离 → b1a2494 CI/干净副本补记。",
            "过程资产：docs/验收记录.md、11 张 v2 截图、scripts/verify.ps1 / browser-e2e.mjs / project-stats.py、.github/workflows/ci.yml、答辩PPT/讲稿/生成器/check_ppt.py。",
            "证据闭环：干净副本 npm ci + verify 退出0、运行后已跟踪改动0；GitHub Actions verify run #2 success；未验证项逐条明示。"], n13,
           "12 迭代协作与过程资产")

    # ============================================================
    # 14 总结与展望
    # ============================================================
    slide = prs.slides.add_slide(blank)
    content_bg(slide)
    add_title(slide, "总结与展望", size=30)
    add_text(slide, 0.80, 1.28, 11.7, 0.32,
             {"text": "课程版本已经完成本地闭环；生产化与增强项是下一步，不在本次宣称完成。",
              "size": 14.0, "color": MUTED})
    vline(slide, 6.48, 1.82, 4.46, color=LINE_COLOR, thickness=0.014)
    add_text(slide, 0.80, 1.80, 5.45, 0.38,
             {"text": "已经交付（本地已实测）", "size": 19.0, "color": TEAL, "bold": True})
    delivered = [
        ("可管理。", "ADMIN + /api/admin/** 8 接口 + 用户/课题工作台；账号创建/改名/启停/重置，课题元数据、分配/改派。"),
        ("业务闭环。", "六步过程材料、退回重交、论文版本审阅/定稿、答辩申请/资格/结果；导师总览与进度推导。"),
        ("可信边界。", "三角色后端隔离；旧 Token 即时失效；一学生一当前课题；重复审核/定稿/答辩结果被拒。"),
        ("工程证据。", "后端 62、前端 21、真实 Chrome 24、API 70；37 映射/8 表；主入口 230.73 kB；CI 成功；干净副本可复验。"),
        ("交付资产。", "README、验收记录、测试报告、手册、演示脚本、15 页答辩 PPTX/讲稿、生成与检查脚本；代码已推送 GitHub。"),
    ]
    yy = 2.32
    for lead, body in delivered:
        add_text(slide, 0.84, yy, 5.38, 0.69,
                 {"runs": [("▸ ", {"size": 13.0, "color": TEAL, "bold": True}),
                             (lead, {"size": 13.3, "color": INK, "bold": True}),
                             (body, {"size": 13.0, "color": INK})], "line_spacing": 1.16})
        yy += 0.77
    add_text(slide, 6.84, 1.80, 5.60, 0.38,
             {"text": "下一步展望（本次未做）", "size": 19.0, "color": ACCENT, "bold": True})
    future = [
        ("数据。", "在真实 MySQL 8 实例执行并回归 schema/data，补备份、迁移与恢复验证。"),
        ("部署与安全。", "HTTPS/域名/服务器，替换演示密码与开发 JWT 密钥，收敛 CORS，密钥托管/审计/限流。"),
        ("稳定性。", "做并发/性能压测；按规模评估令牌黑名单/多实例会话策略，补齐监控与告警。"),
        ("功能。", "提醒/导出/操作日志/在线预览按课程需求选做；接入真实查重或继续明确手工填写边界。"),
        ("质量。", "把真实浏览器回归扩展到论文/答辩/手机窄屏；补覆盖率与无障碍检查。"),
    ]
    yy = 2.32
    for lead, body in future:
        add_text(slide, 6.84, yy, 5.62, 0.72,
                 {"runs": [("▸ ", {"size": 13.0, "color": ACCENT, "bold": True}),
                             (lead, {"size": 13.3, "color": INK, "bold": True}),
                             (body, {"size": 13.0, "color": INK})], "line_spacing": 1.16})
        yy += 0.77
    rect(slide, 0.80, 6.46, 11.66, 0.38, fill=INK)
    add_text(slide, 1.00, 6.525, 11.30, 0.25,
             {"text": "收口判断：课程可交付版本已经完成并本地验证；未部署、未在真实 MySQL 验证、未做生产级压测与安全加固。",
              "size": 12.2, "color": PAPER, "bold": True})
    add_footer(slide, 14)
    n14 = ("【约 55 秒｜这一页讲什么】最后总结。左边是已经交付并本地实测的：可管理的管理员入口、六步/论文/答辩业务闭环、"
           "三角色与旧 Token/唯一课题/重复操作的可信边界、四层测试与构建/CI 证据，以及文档和 15 页 PPT。"
           "右边必须明确标注是下一步、本次没做：真实 MySQL 实例、生产部署和安全加固、并发性能压测、查重接入或可选增强、以及更广的浏览器与覆盖率。"
           "课程可交付版本已经完成；但它是本地课程系统，不是已上线生产产品。"
           "【过渡】我的汇报到这里，接下来请老师批评指正。")
    notes(slide, n14)
    md_add("总结与展望",
           ["已经交付（本地实测）：管理员入口与工作台；六步/论文/答辩业务闭环；三角色/旧 Token/唯一课题/重复操作边界；62/21/24/70 与 CI/干净副本证据；文档/截图/PPT/脚本。",
            "下一步展望（本次未做）：真实 MySQL 8 执行/回归/备份；生产部署 HTTPS/密钥/CORS/审计/限流；并发性能压测；提醒/导出/日志/预览或真实查重；扩展浏览器/窄屏/覆盖率。",
            "收口判断：课程可交付版本已完成并本地验证；未部署、MySQL 未实测、未做生产级压测与安全加固。"], n14,
           "13 总结与展望")

    # ============================================================
    # 15 结束语
    # ============================================================
    slide = prs.slides.add_slide(blank)
    set_bg(slide, INK)
    hline(slide, 0.92, 5.98, 11.42, color=RGBColor(0x35, 0x4E, 0x6A), thickness=0.020)
    add_text(slide, 0.92, 0.84, 10.5, 0.34,
             {"text": "GRADUATION THESIS · 2026", "size": 13.0, "color": GOLD, "bold": True})
    rect(slide, 0.92, 1.48, 0.78, 0.075, fill=ACCENT)
    add_text(slide, 0.92, 2.10, 11.4, 1.08,
             {"text": "谢谢各位老师，请批评指正", "size": 43, "color": PAPER, "bold": True})
    add_text(slide, 0.92, 3.48, 11.4, 0.55,
             {"text": "同一份事实，让每一次提交、退回与通过都有据可查。", "size": 22, "color": GOLD})
    add_text(slide, 0.92, 4.53, 11.4, 0.38,
             {"text": "答辩人：吴宸　·　学号：2023012823　·　指导教师：王彦凯", "size": 16, "color": RGBColor(0xD8, 0xDF, 0xE8)})
    add_text(slide, 0.92, 6.23, 11.4, 0.32,
             {"text": "毕业论文（设计）过程管理平台　·　v2.0 本地课程交付版　·　2026-12-28", "size": 11.5,
              "color": RGBColor(0x8C, 0xA0, 0xB5)})
    n15 = ("【约 15 秒｜这一页讲什么】结束语。我的汇报到这里。感谢各位老师，请批评指正。"
           "如果老师需要核对任何数字，验收记录、测试报告和最终截图都在仓库，欢迎追问。")
    notes(slide, n15)
    md_add("谢谢各位老师，请批评指正",
           ["同一份事实，让每一次提交、退回与通过都有据可查。",
            "答辩人：吴宸 · 学号 2023012823 · 指导教师 王彦凯",
            "毕业论文（设计）过程管理平台 · v2.0 本地课程交付版 · 2026-12-28"], n15,
           "14 结束语")

    return prs, md


QA = [
    ("为什么用 H2，MySQL 算验证了吗？", "H2 零安装、本地可复现；MySQL 脚本已同步但未在真实实例验证，验收记录明写边界。"),
    ("为什么进度不存表？", "避免副本过期；从事实按连续完成前缀计算，代价是重交会回退、每次计算。"),
    ("怎么防越权？旧 Token 怎么办？", "拦截器回查 enabled/角色/token_version，Service 再校验归属；停用/重置旧 JWT 实测 401。"),
    ("查重率可信吗？", "不作为真实查重：学生手填，只有 0–100 和 ≤30% 业务门槛，未接第三方服务。"),
    ("一个学生多课题怎么办？", "当前明确一学生一当前课题；DB 唯一索引 + Service 校验，改派只更换导师归属。"),
    ("重复审核/重复点击怎么防？", "后端前置状态条件更新 + 唯一索引/事务；前端单飞锁和按钮 loading；测试有重复请求 400。"),
    ("最大返工是什么？", "preview 端口 CORS 403：真实浏览器发现、修复本机来源模式、重建复跑 24/24；另修旧稿定稿/答辩锁定。"),
    ("测试数字能复现吗？", "能：mvn test 62、npm test 21、browser-e2e 24、acceptance-e2e 70；验收记录含日期/命令/结果。"),
    ("为什么管理员只有这些功能？", "按课程范围补最关键建号建课/启停/改派；不铺审计/批量导入/多管理员，避免半截功能。"),
    ("上线还缺什么？", "强密钥/替换演示密码、生产 CORS/HTTPS、真实 MySQL 验证、备份/审计/限流/压测；本次未部署。"),
]


def write_markdown(md, qa):
    lines = [
        "# 答辩演示文稿（v2.0，15 页主稿）",
        "",
        "> 结构参照用户提供的既往答辩 PDF 标准：项目背景与开发目标 → 用户画像与需求分析 → 总体架构与技术选型 → 迭代路线与最终交付 → 模块介绍 → 技术亮点 → 工程质量 → 迭代协作与过程资产 → 总结与展望 → 结束语。",
        "> 主稿 15 页，16:9；建议答辩 6–8 分钟，讲完留时间给追问。对应 PPTX：`docs/答辩PPT.pptx`，由 `scripts/build_ppt.py` 同步生成，**讲者备注写在 PPTX 备注区**。",
        "> 最终代码/验收日期：2026-12-28。最终数字：37 个请求映射方法 / 8 张表 / 后端 62 / 前端 21 / 真实 Chrome 24 / 独立 API 70；主入口 JS 230.73 kB。",
        "> 主线：同一份事实怎样让学生、导师、管理员确认“现在做到哪、为什么、下一步做什么”。",
        "> 真实截图来自 `docs/screenshots/v2-*.png`；旧 v1.1 截图只作历史过程记录，不当作本轮新证据。",
        "",
        "---",
        "",
    ]
    for idx, item in enumerate(md, 1):
        lines.append(f"## 第 {idx} 页｜{item['title']}")
        lines.append("")
        if item.get("section"):
            lines.append(f"*所属板块：{item['section']}*")
            lines.append("")
        for bullet in item["bullets"]:
            lines.append(f"- {bullet}")
        lines.append("")
        lines.append("**讲者备注（已写入 PPTX 备注区）**")
        lines.append("")
        for para in item["notes"].split("\n"):
            lines.append(f"> {para}")
            lines.append(">")
        if lines[-1] == ">":
            lines.pop()
        lines.append("")
        lines.append("---")
        lines.append("")
    lines.extend([
        "## 可能的追问：10 个短答与证据",
        "",
        "| # | 可能的追问 | 短答与证据 |",
        "|---|---|---|",
    ])
    for i, (q, a) in enumerate(qa, 1):
        lines.append(f"| Q{i} | {q} | {a} |")
    lines.extend([
        "",
        "## 生成与检查口径",
        "",
        "- 修改内容：编辑 `scripts/build_ppt.py` 中的文字/讲者备注/版式后，运行 `python scripts/build_ppt.py`，同时更新 PPTX 与本 Markdown；不要只手改 PPTX。",
        "- 截图需先重跑 `node scripts/browser-e2e.mjs` 并确认来自最终代码；再用 `python scripts/check_ppt.py` 核对页数、备注、空占位，并用 PowerPoint/WPS 或 LibreOffice 逐页渲染检查版式。",
        "- 验收数字必须来自最终实跑：`docs/验收记录.md` 是事实来源，`scripts/project-stats.py` 统一统计接口/表/测试；README、测试报告、课程报告、本稿与 PPT 同步。",
        "- 本稿不编造用户调研、百分比、性能数据、奖项或部署状态；未做与未验证项见第 12–14 页与验收记录。",
        "",
    ])
    MD_OUT.write_text("\n".join(lines), encoding="utf-8")


def main():
    prs, md = build_deck()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    prs.save(OUT)
    write_markdown(md, QA)
    print(f"saved {OUT} ({len(prs.slides)} slides)")
    print(f"saved {MD_OUT}")


if __name__ == "__main__":
    main()
