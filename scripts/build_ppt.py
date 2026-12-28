# 用途：生成 v2.0 课程答辩 PPTX（11 页主稿 + 2 页备用）并同步 docs/答辩PPT.md。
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

# 一处定义，PPT 与 Markdown 讲稿共用。
INK = RGBColor(0x14, 0x24, 0x3D)
INK_2 = RGBColor(0x22, 0x38, 0x55)
PAPER = RGBColor(0xF6, 0xF2, 0xEA)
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


def rgb(value):
    return RGBColor(*value)


def set_bg(slide, color):
    fill = slide.background.fill
    fill.solid()
    fill.fore_color.rgb = color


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


def add_title(slide, text, size=28, color=INK, y=0.48, x=0.72, w=11.9, h=0.72):
    return add_text(slide, x, y, w, h, {"text": text, "size": size, "color": color, "bold": True,
                                         "line_spacing": 1.05}, name="标题")


def add_footer(slide, index, dark=False, backup=False):
    color = RGBColor(0x8C, 0xA0, 0xB5) if dark else RGBColor(0x84, 0x89, 0x90)
    line = RGBColor(0x32, 0x49, 0x62) if dark else LINE_COLOR
    hline(slide, 0.72, 7.06, 11.89, color=line, thickness=0.008)
    add_text(slide, 0.72, 7.13, 9.0, 0.24,
             {"text": "毕业论文（设计）过程管理平台 · v2.0 · 2026-12-28" + (" · 备用页" if backup else ""),
              "size": 9.5, "color": color})
    add_text(slide, 11.4, 7.13, 1.21, 0.24,
             {"text": f"{index:02d} / 13", "size": 9.5, "color": color, "align": PP_ALIGN.RIGHT})


def notes(slide, text):
    slide.notes_slide.notes_text_frame.text = text


def cover_slide(prs, notes_text):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    set_bg(slide, INK)
    # 六步主线在封面底部作为低对比度坐标，不是装饰图案。
    hline(slide, 0.92, 6.03, 11.42, color=RGBColor(0x35, 0x4E, 0x6A), thickness=0.025)
    steps = ["需求文档", "原型", "设计评审", "周报", "代码仓库", "测试报告"]
    for i, label in enumerate(steps):
        cx = 0.98 + i * 2.23
        rect(slide, cx, 5.975, 0.09, 0.09, fill=GOLD if i < 2 else RGBColor(0x68, 0x81, 0x9C),
             shape=MSO_SHAPE.OVAL)
        add_text(slide, cx - 0.16, 6.16, 1.55, 0.3,
                 {"text": label, "size": 10.5, "color": RGBColor(0x8C, 0xA0, 0xB5)})
    add_text(slide, 0.92, 0.82, 10.5, 0.35,
             {"text": "软件工程专业实践课程  ·  课程答辩", "size": 14, "color": GOLD, "bold": True})
    rect(slide, 0.92, 1.55, 0.78, 0.075, fill=ACCENT)
    add_text(slide, 0.92, 1.85, 11.55, 1.08,
             {"text": "同一份事实，三次确认", "size": 46, "color": PAPER, "bold": True,
              "line_spacing": 1.0}, name="封面主标题")
    add_text(slide, 0.92, 3.05, 11.4, 0.75,
             {"text": "毕业论文（设计）过程管理平台的设计与迭代", "size": 25, "color": RGBColor(0xD8, 0xDF, 0xE8)})
    add_text(slide, 0.92, 4.05, 11.6, 0.45,
             {"text": "从一个“只能靠种子数据演示”的原型，到学生、导师、管理员都能真实操作",
              "size": 16, "color": RGBColor(0xA9, 0xBA, 0xCB)})
    hline(slide, 0.92, 4.75, 11.42, color=RGBColor(0x35, 0x4E, 0x6A), thickness=0.012)
    add_text(slide, 0.92, 4.98, 10.8, 0.38,
             {"runs": [("答辩人  ", {"color": RGBColor(0x8C, 0xA0, 0xB5), "size": 14}),
                       ("吴宸", {"color": PAPER, "size": 17, "bold": True}),
                       ("      学号  ", {"color": RGBColor(0x8C, 0xA0, 0xB5), "size": 14}),
                       ("2023012823", {"color": PAPER, "size": 17, "bold": True}),
                       ("      指导教师  ", {"color": RGBColor(0x8C, 0xA0, 0xB5), "size": 14}),
                       ("王彦凯", {"color": PAPER, "size": 17, "bold": True})]})
    add_text(slide, 0.92, 6.87, 10.5, 0.3,
             {"text": "2026 年 12 月 28 日  ·  v2.0 本地课程交付版", "size": 11.5, "color": RGBColor(0x8C, 0xA0, 0xB5)})
    notes(slide, notes_text)
    return slide


def build_deck():
    prs = Presentation()
    prs.slide_width = Inches(W)
    prs.slide_height = Inches(H)
    blank = prs.slide_layouts[6]
    md = []

    def md_slide(title, bullets, note_text, backup=False):
        label = "备用" if backup else ""
        md.append({
            "title": title, "bullets": bullets, "notes": note_text, "backup": backup
        })

    # ---------- 01 封面 ----------
    n1 = ("【约 30 秒｜这一页讲什么】各位老师好，我是吴宸，学号 2023012823，指导教师王彦凯。"
          "我们的项目叫毕业论文过程管理平台。今天不按功能清单讲，我想先给一个判断：这个系统要解决的，"
          "不是把材料从聊天窗口搬到网页上，而是让学生、导师、管理员三个人对‘现在做到哪、为什么、下一步做什么’"
          "得到同一个答案。封面底下这条线是原有的六步主线，后面所有的改动都围绕它展开。"
          "【过渡】先看接手时我看到的四个事实。")
    cover_slide(prs, n1)
    md_slide("同一份事实，三次确认",
             ["毕业论文（设计）过程管理平台的设计与迭代",
              "软件工程专业实践课程 · 课程答辩",
              "答辩人：吴宸　学号：2023012823　指导教师：王彦凯　2026-12-28",
              "v2.0 本地课程交付版；主线：六步过程材料 → 论文与答辩 → 管理员维护归属"], n1)

    # ---------- 02 接手基线 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "接手时，问题不是“少一个页面”", size=30, y=0.46)
    add_text(slide, 0.74, 1.25, 11.5, 0.4,
             {"text": "README 写着“全部完成”。重新跑一遍后，我先记下四个可核对的事实：",
              "size": 15.5, "color": MUTED})
    facts = [
        ("2", "种账号", "只有学生与导师；账号、课题、导师归属都靠种子 SQL，系统内没有办法新建。",
         "这是最明显的产品完成度缺口。"),
        ("6", "处按“第一条课题”取数", "从进度到材料、周报、仓库、论文、答辩，多个 Service 都假设一个学生只有第一条课题。",
         "一旦多课题，取到哪条靠 ID，不靠规则。"),
        ("29↔28", "源码与旧答辩稿对不上", "重新按 Controller 注解统计是 29 个请求映射方法；旧稿写 28，表格、讲稿和实际代码各有口径。",
         "最终 v2.0 统一统计为 37。"),
        ("0 / 1.19MB", "前端测试文件 / 主 JS", "前端没有测试脚本；生产构建主包约 1.19 MB，并有超过 500 kB 的警告。",
         "构建成功不等于页面可用。"),
    ]
    y = 1.97
    for big, label, desc, note in facts:
        add_text(slide, 0.74, y, 1.72, 0.74,
                 {"text": big, "size": 27 if len(big) <= 3 else (22 if len(big) <= 6 else 18),
                  "color": ACCENT, "bold": True})
        add_text(slide, 2.58, y + 0.01, 3.72, 0.34,
                 {"text": label, "size": 17, "color": INK, "bold": True})
        add_text(slide, 6.45, y - 0.01, 5.45, 0.72,
                 {"text": desc, "size": 13.2, "color": INK, "line_spacing": 1.12})
        add_text(slide, 6.45, y + 0.74, 5.45, 0.3,
                 {"text": note, "size": 11.5, "color": TEAL, "bold": True})
        hline(slide, 0.74, y + 1.06, 11.84, color=LINE_COLOR, thickness=0.008)
        y += 1.17
    add_text(slide, 0.74, 6.62, 11.84, 0.34,
             {"runs": [("所以本轮先做三件事：", {"size": 16, "color": INK, "bold": True}),
                       ("能管理账号与课题 → 让权限/状态可信 → 用自动化与真实浏览器留下证据。",
                        {"size": 16, "color": ACCENT, "bold": True})]})
    add_footer(slide, 2)
    n2 = ("【约 45 秒｜这一页讲什么】这是 12 月 28 日重新核实的起点，不是文档里的‘已完成’。"
          "第一，系统里只有两种种子账号；第二，多个服务取该学生的第一条课题；第三，源码 29 个映射方法，"
          "旧答辩稿写 28，说明文档没有跟着代码走；第四，前端没有测试，主包约 1.19 MB 还有构建警告。"
          "这些问题不是再加几个按钮就完了，所以我把顺序定成：先让系统能管理真实账号与归属，再让状态可信，"
          "最后补可复现的证据。"
          "【过渡】先看第一步：管理员到底能做什么。")
    notes(slide, n2)
    md_slide("接手时，问题不是“少一个页面”",
             ["基线实际观察：只有学生/导师两种种子账号，无系统内建号建课入口。",
              "6 个 Service 按“第一条课题”取数；旧模型对多课题既不允许也没约束。",
              "源码 29 个请求映射方法 vs 旧答辩稿 28；最终 v2.0 重算为 37。",
              "接手时 0 个前端测试文件；前端主 JS 约 1.19 MB 且有 >500 kB 警告。",
              "本轮顺序：可管理 → 权限/状态可信 → 自动化与真实浏览器证据。"], n2)

    # ---------- 03 管理员工作台 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "管理员第一次能在系统里建出学生、导师和课题", size=27, y=0.45)
    add_text(slide, 0.74, 1.21, 5.95, 0.55,
             {"text": "不是再加两个按钮：从独立工作台到数据库约束，形成一条真实的管理闭环。",
              "size": 15.3, "color": MUTED, "line_spacing": 1.15})
    admin_points = [
        ("8 个接口，独立角色边界", "新增 ADMIN 与 /api/admin/**。学生、导师访问管理员接口 403；管理员也不能进入学生/导师业务接口。"),
        ("账号：创建、改名、启停、重置", "密码 BCrypt 存储，列表/响应不含哈希或明文；表单规则与后端校验一致；停用/重置立即让旧 JWT 失效。"),
        ("课题：唯一学生、分配或改派导师", "一个学生只能有一个当前课题：Service 校验 + project.student_id 唯一索引。改派后原导师的下一次请求就被拒绝。"),
    ]
    yy = 1.98
    for num, (head, body) in enumerate(admin_points, 1):
        badge(slide, 0.75, yy + 0.02, 0.37, str(num), fill=ACCENT, size=14)
        add_text(slide, 1.28, yy - 0.025, 5.38, 0.35,
                 {"text": head, "size": 17.2, "color": INK, "bold": True})
        add_text(slide, 1.28, yy + 0.38, 5.36, 0.75,
                 {"text": body, "size": 13.5, "color": INK, "line_spacing": 1.2})
        yy += 1.30
    hline(slide, 0.75, 5.93, 5.85, color=LINE_COLOR, thickness=0.012)
    add_text(slide, 0.75, 6.08, 5.8, 0.65,
             {"runs": [("实际验收：", {"size": 13.5, "color": TEAL, "bold": True}),
                       ("管理员在 Chrome 页面新建导师、学生、课题；新账号随即登录，学生看到自己的课题，导师名下出现该学生。",
                        {"size": 13.5, "color": INK})]})
    # 右侧：最终代码的新建课题对话框裁切放大
    dialog_crop = crop("v2-admin-project-dialog.png", (366, 146, 1072, 796), "admin-project-dialog.png")
    ix, iy, iw = 7.10, 1.37, 5.34
    _, ih = picture_box(slide, dialog_crop, ix, iy, w=iw)
    # 两个编号放在截图外侧，用短引线指向真实控件（按裁切坐标换算），不遮住控件文字。
    target1_y = iy + ih * ((393 - 146) / 650)
    target2_y = iy + ih * ((760 - 146) / 650)
    badge(slide, ix - 0.36, target1_y - 0.15, 0.30, "1", fill=ACCENT, size=12)
    rect(slide, ix - 0.075, target1_y - 0.012, 0.085, 0.024, fill=ACCENT)
    badge(slide, ix - 0.36, target2_y - 0.15, 0.30, "2", fill=ACCENT, size=12)
    rect(slide, ix - 0.075, target2_y - 0.012, 0.085, 0.024, fill=ACCENT)
    add_text(slide, 6.92, iy + ih + 0.11, 5.60, 0.5,
             {"text": "① 选择学生与导师　② 保存后写入数据库；改派也在这里",
              "size": 11.5, "color": MUTED, "align": PP_ALIGN.LEFT, "line_spacing": 1.15})
    add_footer(slide, 3)
    n3 = ("【约 55 秒｜这一页讲什么】这张图不是画的界面稿，是最终代码在 Chrome 里真实填写的‘新建课题’对话框。"
          "管理员先建学生和导师，再选学生、选导师、维护专业和方向。看三个工程点：第一，管理员是独立角色，"
          "8 个管理接口全部只允许 ADMIN；第二，账号操作真正落到 BCrypt 和数据库，不是只改列表；"
          "第三，‘一个学生一个当前课题’不是 README 里一句约定，而是服务层查重加数据库唯一索引。"
          "我们还验证了重复用户名、弱密码、错角色、停用账号或重复学生课题都会被拒绝；改派后原导师列表为空、新导师可见。"
          "【过渡】管理员建出的学生，接下来要真的走一次退回和重交。")
    notes(slide, n3)
    md_slide("管理员第一次能在系统里建出学生、导师和课题",
             ["最终代码截图：`v2-admin-project-dialog.png` 裁切放大；① 学生/导师归属，② 保存。",
              "独立 `/admin` 工作台与 `/api/admin/**` 8 个接口，服务端仅 ADMIN。",
              "账号：搜索/筛选、创建、改名、启停、重置密码；BCrypt、响应不含哈希/明文。",
              "课题：一个学生一个当前课题（Service + `uk_project_student`），可分配/改派，原归属立即失效。",
              "验证：真实页面建账建课题、新账号登录看到各自数据；重复/跨角色/停用/唯一约束由后端测试覆盖。"], n3)

    # ---------- 04 退回重交路径 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "一次退回，学生和导师看到的是同一条记录", size=28, y=0.43)
    add_text(slide, 0.74, 1.12, 11.8, 0.34,
             {"text": "真实 Chrome 验收路径：新学生提交需求 v1 → 导师退回并写原因 → 学生看到原因重交 v2 → 导师通过。",
              "size": 14.5, "color": MUTED})
    stages = [
        ("v1 提交", "SUBMITTED · 待审核", BLUE, BLUE_SOFT),
        ("导师退回", "RETURNED · 评语必填", RED, RED_SOFT),
        ("学生重交 v2", "旧版保留 · 再审核", ACCENT, ACCENT_SOFT),
        ("导师通过", "APPROVED · 进度 1/6", TEAL, TEAL_SOFT),
    ]
    sx, sy, sw, gap = 0.75, 1.66, 2.54, 0.50
    for i, (head, sub, strong, soft) in enumerate(stages):
        cx = sx + i * (sw + gap)
        rect(slide, cx, sy, sw, 0.72, fill=soft, line=None)
        rect(slide, cx, sy, 0.065, 0.72, fill=strong)
        add_text(slide, cx + 0.19, sy + 0.10, sw - 0.28, 0.32,
                 {"text": head, "size": 16.3, "color": strong, "bold": True})
        add_text(slide, cx + 0.19, sy + 0.43, sw - 0.28, 0.24,
                 {"text": sub, "size": 11.4, "color": INK})
        if i < 3:
            arrow(slide, cx + sw + 0.02, sy + 0.16, gap - 0.04, text="→", size=22, color=strong, h=0.36)
    # 左：导师端截图裁切
    add_text(slide, 0.74, 2.67, 5.9, 0.3,
             {"text": "导师端  /  材料审核抽屉", "size": 14.5, "color": RED, "bold": True})
    advisor_crop = crop("v2-advisor-returned.png", (700, 556, 1275, 682), "advisor-material-returned.png")
    picture_box(slide, advisor_crop, 0.74, 3.04, w=5.92)
    add_text(slide, 0.74, 4.40, 5.92, 0.62,
             {"runs": [("① 退回必须写原因：", {"size": 13.5, "color": RED, "bold": True}),
                       ("“请补充异常流程与数据字典。” 与提交人、时间、评分一起保存，学生端可见。",
                        {"size": 13.5, "color": INK})]})
    add_text(slide, 0.74, 5.27, 5.92, 0.3,
             {"text": "同一条链上的三个后端约束", "size": 12.6, "color": RED, "bold": True})
    add_text(slide, 0.74, 5.63, 5.92, 0.80,
             {"text": "• 退回不填评语 → 400；\n• 待审核重复提交 → 400；\n• 重交追加版本，最新版决定步骤状态，旧版仍可下载。",
              "size": 12.2, "color": INK, "line_spacing": 1.14})
    # 右：学生端退回行 + 通过后的历史
    add_text(slide, 6.98, 2.67, 5.7, 0.3,
             {"text": "学生端  /  看到同一条评语后重交", "size": 14.5, "color": TEAL, "bold": True})
    student_return_crop = crop("v2-student-returned.png", (145, 620, 1285, 842), "student-requirement-returned.png")
    picture_box(slide, student_return_crop, 6.98, 3.04, w=5.62)
    add_text(slide, 6.98, 4.42, 5.62, 0.32,
             {"runs": [("② 学生看到“已退回”与导师评语，按钮变为“重新提交”。",
                        {"size": 13.2, "color": INK, "bold": True})]})
    student_history_crop = crop("v2-student-approved.png", (145, 1020, 1285, 1160), "student-history-approved.png")
    picture_box(slide, student_history_crop, 6.98, 4.94, w=5.62)
    add_text(slide, 6.98, 5.72, 5.62, 0.86,
             {"runs": [("③ 通过后：", {"size": 13.2, "color": TEAL, "bold": True}),
                       ("v2 最新行“已通过”，v1 仍在提交历史中为“已退回”；顶部进度变为 1/6。旧版不覆盖，原因能回看。",
                        {"size": 13.2, "color": INK})]})
    hline(slide, 0.74, 6.55, 11.86, color=LINE_COLOR, thickness=0.01)
    add_text(slide, 0.74, 6.66, 11.86, 0.3,
             {"text": "验证证据：真实浏览器 24 项检查覆盖提交、退回、重交、通过；页面文字与后端 200/400 都做了断言。",
              "size": 12, "color": MUTED})
    add_footer(slide, 4)
    n4 = ("【约 60 秒｜这一页讲什么】这是我最想让大家看的一条路径，不是只有成功截图。"
          "学生在页面选文件提交需求 v1，状态待审核；导师在详情抽屉点退回，必须填原因，这里写了‘请补充异常流程与数据字典’；"
          "学生重新登录后，同一行显示已退回和这条评语，按钮变成重新提交；交 v2 后历史里 v1、v2 都在。"
          "导师通过 v2，学生端最新状态变已通过、进度 1/6，旧版仍可下载。"
          "【过渡】这里有个关键设计问题：为什么重交后进度会变，甚至后面的步骤会暂停？下一页讲这个取舍。")
    notes(slide, n4)
    md_slide("一次退回，学生和导师看到的是同一条记录",
             ["截图来自最终代码：`v2-advisor-returned.png`、`v2-student-returned.png`、`v2-student-approved.png` 的裁切放大。",
              "路径：v1 提交（待审核）→ 导师退回（评语必填）→ 学生看到同一条评语并重交 v2（v1 保留）→ 导师通过（最新已通过，进度 1/6）。",
              "断言真实页面文字与 API 结果；24 项真实 Chrome 验收覆盖，不以写死通过代替交互。"], n4)

    # ---------- 05 进度推导取舍 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, RGBColor(0xEE, 0xF2, 0xF0))
    add_title(slide, "进度不单独入库：退回重交后，后续步骤暂停计入", size=27.5, y=0.46)
    add_text(slide, 0.74, 1.22, 11.86, 0.38,
             {"text": "没有“阶段完成表”。学生端、导师总览、详情都调用 ProjectProgressService，对同一份业务事实算同一个答案。",
              "size": 14.5, "color": MUTED})
    labels = ["需求文档", "原型", "设计评审", "周报", "代码仓库", "测试报告"]
    box_x = [0.92, 2.82, 4.72, 6.62, 8.52, 10.42]
    bw = 1.55
    # 第一行：需求 v1 已通过
    add_text(slide, 0.75, 1.83, 4.0, 0.33,
             {"text": "情况 A　需求 v1 已通过", "size": 15, "color": TEAL, "bold": True})
    for i, label in enumerate(labels):
        fill = TEAL if i == 0 else RGBColor(0xE3, 0xE8, 0xE5)
        fg = WHITE if i == 0 else RGBColor(0x78, 0x86, 0x84)
        rect(slide, box_x[i], 2.23, bw, 0.70, fill=fill, line=None if i == 0 else LINE_COLOR)
        add_text(slide, box_x[i], 2.32, bw, 0.23,
                 {"text": label, "size": 13.2, "color": fg, "bold": i == 0, "align": PP_ALIGN.CENTER})
        add_text(slide, box_x[i], 2.60, bw, 0.23,
                 {"text": "已通过" if i == 0 else ("待提交" if i == 1 else "—"),
                  "size": 10.8, "color": fg, "align": PP_ALIGN.CENTER})
    # 前缀括号与 1/6
    rect(slide, 0.92, 3.055, bw, 0.055, fill=TEAL)
    add_text(slide, 0.92, 3.13, 4.2, 0.30,
             {"text": "连续完成前缀 = 第 1 步　→　已完成 1 / 6", "size": 12.2, "color": TEAL, "bold": True})
    # 第二行：需求重交，连续前缀为 0
    add_text(slide, 0.75, 3.62, 10.5, 0.33,
             {"text": "情况 B　需求 v1 通过后又重交 v2", "size": 15, "color": ACCENT, "bold": True})
    for i, label in enumerate(labels):
        fill = ACCENT if i == 0 else RGBColor(0xE8, 0xE7, 0xE1)
        fg = WHITE if i == 0 else RGBColor(0x8A, 0x88, 0x80)
        rect(slide, box_x[i], 4.02, bw, 0.70, fill=fill, line=None if i == 0 else LINE_COLOR)
        add_text(slide, box_x[i], 4.11, bw, 0.23,
                 {"text": label, "size": 13.2, "color": fg, "bold": i == 0, "align": PP_ALIGN.CENTER})
        add_text(slide, box_x[i], 4.39, bw, 0.23,
                 {"text": "待审核" if i == 0 else "暂不计入", "size": 10.8, "color": fg, "align": PP_ALIGN.CENTER})
    rect(slide, 2.82, 4.855, 9.15, 0.055, fill=RGBColor(0x9D, 0xA6, 0xA3))
    add_text(slide, 2.82, 4.92, 9.15, 0.30,
             {"text": "后面五步即使已有数据，也被“未完成的连续前缀”挡住：已完成 0 / 6", "size": 12.2,
              "color": RED, "bold": True})
    # 底部取舍说明
    hline(slide, 0.74, 5.45, 11.86, color=RGBColor(0xC7, 0xD0, 0xCC), thickness=0.012)
    add_text(slide, 0.74, 5.65, 5.7, 0.34,
             {"text": "为什么这样选", "size": 16, "color": INK, "bold": True})
    add_text(slide, 0.74, 6.04, 5.72, 0.82,
             {"text": "少一张会过期的“阶段完成表”，也少一份要与材料/评审对账的副本；进度永远能从事实重新推导。",
              "size": 14.2, "color": INK, "line_spacing": 1.18})
    add_text(slide, 6.88, 5.65, 5.7, 0.34,
             {"text": "代价与边界", "size": 16, "color": ACCENT, "bold": True})
    add_text(slide, 6.88, 6.04, 5.72, 0.82,
             {"text": "重交会让当前及后续步骤回退；统计要每次计算而不是读一个数。另：周报只要已有 1 篇已批阅即完成，后续新待批阅不回退。",
              "size": 13.2, "color": INK, "line_spacing": 1.15})
    add_footer(slide, 5)
    n5 = ("【约 55 秒｜这一页讲什么】上面是测试里的真实规则：需求 v1 通过时，连续完成前缀是 1，所以 1/6。"
          "如果通过后学生又重交 v2，第一步变待审，连续前缀重新变成 0，后面五步即使已有数据也暂不计入，"
          "这就是为什么要叫‘连续完成前缀’。代价是进度会回退、每次要计算；收益是不会出现‘材料在审、进度却显示全绿’。"
          "周报是特定规则：至少一篇已批阅就完成，之后新提交待批阅不回退，这是测试明确保护的边界。"
          "【过渡】过程材料如此，论文和答辩的状态更容易被误讲成‘支持版本管理’，下一页用状态和门槛来讲。")
    notes(slide, n5)
    md_slide("进度不单独入库：退回重交后，后续步骤暂停计入",
             ["六步：需求 → 原型 → 设计评审 → 周报 → 代码仓库 → 测试报告；不建阶段完成表。",
              "情况 A：需求 v1 已通过，连续完成前缀 1/6。",
              "情况 B：通过后又重交 v2，需求回到待审核，连续完成前缀 0/6；后续五步即使有数据也不计入（界面显示“暂不计入”）。",
              "取舍收益：业务事实唯一来源，不会出现“材料在审、进度全绿”。代价：重交回退，每次计算。",
              "边界：周报至少 1 篇经批阅即完成，后续新待批阅周报不回退；由 `workbench.js` 与后端进度测试保护。"], n5)

    # ---------- 06 论文与答辩状态地图 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "能定稿的是最新版，能答辩的是仍然有效的定稿", size=27, y=0.42)
    add_text(slide, 0.74, 1.12, 11.86, 0.3,
             {"text": "论文与答辩不靠“支持版本管理”五个字，靠四个可判断的门槛和后端状态边界。",
              "size": 14.2, "color": MUTED})
    # 论文轨道
    add_text(slide, 0.76, 1.56, 4.0, 0.3,
             {"text": "论文稿件", "size": 15.5, "color": BLUE, "bold": True})
    def flow_node(x, y, w, h, title, sub, fill, border, fg=INK, sub_color=None, size=14.5):
        rect(slide, x, y, w, h, fill=fill, line=border)
        add_text(slide, x + 0.10, y + 0.085, w - 0.2, h * 0.48,
                 {"text": title, "size": size, "color": fg, "bold": True, "align": PP_ALIGN.CENTER})
        add_text(slide, x + 0.07, y + h * 0.54, w - 0.14, h * 0.34,
                 {"text": sub, "size": 10.3, "color": sub_color or fg, "align": PP_ALIGN.CENTER})
    flow_node(0.76, 1.92, 1.62, 0.70, "提交 v1", "SUBMITTED", BLUE_SOFT, BLUE, BLUE, INK)
    arrow(slide, 2.39, 2.02, 0.28, size=18, color=BLUE, h=0.3)
    flow_node(2.68, 1.92, 1.68, 0.70, "导师审阅", "APPROVED / RETURNED", RGBColor(0xEC, 0xE7, 0xDC), LINE_COLOR, INK, MUTED)
    arrow(slide, 4.37, 2.02, 0.28, size=18, color=BLUE, h=0.3)
    flow_node(4.66, 1.92, 1.62, 0.70, "待定稿", "APPROVED", TEAL_SOFT, TEAL, TEAL, INK)
    arrow(slide, 6.29, 2.02, 0.28, size=18, color=TEAL, h=0.3)
    flow_node(6.58, 1.92, 1.80, 0.70, "学生确认定稿", "最新稿 + 查重率 ≤ 30%", TEAL_SOFT, TEAL, TEAL, INK, size=13.5)
    arrow(slide, 8.39, 2.02, 0.28, size=18, color=TEAL, h=0.3)
    flow_node(8.68, 1.92, 1.70, 0.70, "已定稿", "FINALIZED · final_flag", TEAL, TEAL, WHITE, WHITE)
    # 新版本回路：右侧注释
    add_text(slide, 10.58, 1.89, 2.02, 0.84,
             {"text": "提交 v2\n先清旧 final_flag\n再重新审阅/定稿", "size": 12.2, "color": ACCENT, "bold": True,
              "line_spacing": 1.12})
    # 退回分支
    add_text(slide, 2.70, 2.72, 1.68, 0.27,
             {"text": "退回 ↓", "size": 11.5, "color": RED, "bold": True})
    flow_node(2.68, 3.01, 2.18, 0.50, "RETURNED 退回", "必须填写审阅意见", RED_SOFT, RED, RED, INK, size=12.3)
    add_text(slide, 4.89, 3.06, 0.34, 0.3, {"text": "→", "size": 18, "color": RED, "bold": True})
    add_text(slide, 5.25, 3.04, 4.8, 0.44,
             {"text": "学生提交新版本 → 重新审阅、重新定稿（旧版本仍保留可下载）", "size": 12.8, "color": INK})
    # 定稿守卫条
    rect(slide, 0.76, 3.68, 11.84, 0.42, fill=ACCENT)
    add_text(slide, 0.94, 3.755, 11.5, 0.28,
             {"text": "定稿守卫：只允许最新已通过稿 + 查重率非空且 ≤30% + 未锁定；旧版 v1 即使曾通过，也不能越过 v2 定稿。",
              "size": 13.3, "color": WHITE, "bold": True})
    # 答辩轨道
    add_text(slide, 0.76, 4.30, 4.0, 0.3,
             {"text": "答辩申请与论文锁定", "size": 15.5, "color": BLUE, "bold": True})
    flow_node(0.76, 4.68, 1.78, 0.72, "申请答辩", "SUBMITTED", BLUE_SOFT, BLUE, BLUE, INK)
    arrow(slide, 2.55, 4.80, 0.28, size=18, color=BLUE, h=0.3)
    flow_node(2.85, 4.68, 1.78, 0.72, "资格审查通过", "APPROVED", TEAL_SOFT, TEAL, TEAL, INK, size=13.5)
    arrow(slide, 4.64, 4.80, 0.28, size=18, color=TEAL, h=0.3)
    flow_node(4.94, 4.68, 1.85, 0.72, "录入答辩结果", "COMPLETED · PASS/FAIL", TEAL, TEAL, WHITE, WHITE, size=13.5)
    # 锁定提示
    rect(slide, 7.03, 4.68, 5.57, 0.72, fill=RGBColor(0xEC, 0xE4, 0xD8), line=None)
    rect(slide, 7.03, 4.68, 0.065, 0.72, fill=STALE if False else RED)
    add_text(slide, 7.24, 4.79, 5.22, 0.50,
             {"text": "待审核 / 资格通过 / 已完成：论文锁定。\n提交新论文版本或再次定稿 → 400。", "size": 13.2,
              "color": INK, "line_spacing": 1.12})
    # 退回重新申请
    flow_node(2.85, 5.63, 2.00, 0.50, "RETURNED 退回", "论文解锁 · 可修订", RED_SOFT, RED, RED, INK, size=12.3)
    add_text(slide, 4.88, 5.68, 7.6, 0.36,
             {"text": "→ 交新论文版本 → 重新审阅/定稿 → 重新申请（旧意见与答辩安排清空，重新绑定最新定稿）",
              "size": 12.8, "color": INK})
    rect(slide, 0.76, 6.32, 11.84, 0.42, fill=INK)
    add_text(slide, 0.94, 6.395, 11.5, 0.28,
             {"text": "资格守卫：审查通过前核对关联稿件仍 APPROVED 且 final_flag=true；失效 → 400，申请保持 SUBMITTED。",
              "size": 13.3, "color": PAPER, "bold": True})
    add_footer(slide, 6)
    n6 = ("【约 70 秒｜这一页讲什么】论文不止‘有版本’。第一，定稿的守卫是最新版本、导师已通过、查重率非空且不高于 30%、未锁定；"
          "所以老版本 v1 即使曾经通过，v2 出现后也不能再拿 v1 定稿。第二，答辩的状态边界：提交申请即锁定论文，"
          "资格审查通过、答辩完成都锁定；被退回才解锁，可以交新版本再走；重新申请会绑定新的有效定稿。"
          "第三，导师通过资格审查之前，后端还会再核对申请关联稿件仍然是已通过且 final_flag，失效就 400、申请保持待审核。"
          "这些不是 PPT 写的规则，`AdminAndSecurityTest` 里每一项都有 400 或 200 的断言。"
          "【过渡】状态可信之后，还有一个更隐蔽的问题：权限变更什么时候生效？")
    notes(slide, n6)
    md_slide("能定稿的是最新版，能答辩的是仍然有效的定稿",
             ["论文轨道：提交 v1（SUBMITTED）→ 导师审阅（APPROVED / RETURNED）→ 待定稿（APPROVED）→ 学生确认定稿 → 已定稿（FINALIZED）。",
              "定稿守卫：最新版本 + APPROVED + 查重率非空且 ≤30% + 未锁定；旧版 v1 不能越过 v2 定稿。",
              "新版本先清旧 `final_flag`，旧版仍可下载；退回必须填写审阅意见。",
              "答辩轨道：申请（SUBMITTED，论文锁定）→ 资格审查（APPROVED）→ 录入结果（COMPLETED，PASS/FAIL）。",
              "待审核/资格通过/完成都锁定；只有 RETURNED 解锁，允许交新论文版本、重新定稿、重新申请并绑定最新定稿。",
              "资格通过前核对关联稿件仍 APPROVED + final_flag；失效返回 400，申请仍 SUBMITTED。",
              "重复审核/重复结果/旧稿定稿等均有后端测试；规则见需求附录 C 与设计附录 C。"], n6, backup=False)

    # ---------- 07 旧 Token 失效 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, INK)
    add_title(slide, "停用或重置密码后，旧 Token 下一次请求就是 401", size=26.5, y=0.43, color=PAPER)
    add_text(slide, 0.74, 1.15, 11.86, 0.34,
             {"text": "权限变更不能只影响“下一次登录”。我们让每次受保护请求都重新核对账号当前状态。",
              "size": 14.4, "color": RGBColor(0xC5, 0xD1, 0xDE)})
    add_text(slide, 0.76, 1.78, 5.7, 0.34,
             {"text": "请求到来时，AuthInterceptor 做三件事", "size": 18, "color": GOLD, "bold": True})
    checks = [
        ("01", "先验签 JWT", "取出 userId、role 与 tokenVersion(v)。签名有效还不够。"),
        ("02", "回查 sys_user", "账号存在？enabled=true？token_version 是否等于 v？任一项失败 → 401。"),
        ("03", "按数据库当前角色判路径", "/api/student/** 仅 STUDENT；/api/advisor/** 仅 ADVISOR；/api/admin/** 仅 ADMIN。"),
    ]
    cy = 2.37
    vline(slide, 1.00, cy + 0.31, 2.26, color=RGBColor(0x3A, 0x55, 0x72), thickness=0.018)
    for num, head, body in checks:
        badge(slide, 0.82, cy, 0.38, num, fill=ACCENT, size=11.5)
        add_text(slide, 1.40, cy - 0.02, 5.2, 0.33,
                 {"text": head, "size": 16.2, "color": PAPER, "bold": True})
        add_text(slide, 1.40, cy + 0.36, 5.2, 0.54,
                 {"text": body, "size": 13.1, "color": RGBColor(0xC5, 0xD1, 0xDE), "line_spacing": 1.15})
        cy += 0.93
    hline(slide, 0.76, 5.48, 5.75, color=RGBColor(0x35, 0x4C, 0x65), thickness=0.012)
    add_text(slide, 0.76, 5.65, 5.75, 0.88,
             {"runs": [("代价：", {"size": 13.3, "color": GOLD, "bold": True}),
                       ("每个受保护请求多一次用户主键查询，没有引入 Redis 黑名单；课程单机规模下，这个代价换来立即失效与更少中间件。",
                        {"size": 13.3, "color": RGBColor(0xC5, 0xD1, 0xDE), "line_spacing": 1.18})]})
    # 右侧事件表
    add_text(slide, 6.98, 1.77, 5.6, 0.34,
             {"text": "一次停用、重新启用的完整事件", "size": 18, "color": GOLD, "bold": True})
    cols = [("时刻", 0.62), ("事件", 2.30), ("版本", 0.92), ("结果", 1.58)]
    tx, ty = 6.98, 2.31
    rect(slide, tx, ty, 5.64, 0.38, fill=RGBColor(0x24, 0x3C, 0x58))
    xx = tx + 0.12
    for label, cw in cols:
        add_text(slide, xx, ty + 0.085, cw, 0.23,
                 {"text": label, "size": 11.4, "color": RGBColor(0x9D, 0xB1, 0xC5), "bold": True})
        xx += cw
    rows = [
        ("T0", "登录成功，拿到 JWT", "v=0", "发令牌", BLUE_SOFT, INK),
        ("T1", "管理员停用账号", "0 → 1", "enabled=false", ACCENT_SOFT, INK),
        ("T2", "旧 JWT 调 /api/auth/me", "旧 v=0", "401 失效", RED_SOFT, RED),
        ("T3", "管理员重新启用账号", "1 → 2", "enabled=true", TEAL_SOFT, INK),
        ("T4", "再拿停用前 JWT 调接口", "旧 v=0", "仍 401", RED_SOFT, RED),
        ("T5", "用原密码重新登录", "新 v=2", "200 新会话", TEAL_SOFT, TEAL),
    ]
    ry = ty + 0.38
    for idx, (t, event, ver, result, fill, fg) in enumerate(rows):
        rect(slide, tx, ry, 5.64, 0.55, fill=fill, line=None if idx < len(rows) - 1 else LINE_COLOR)
        xx = tx + 0.12
        vals = [t, event, ver, result]
        for j, (cw, value) in enumerate(zip([c[1] for c in cols], vals)):
            add_text(slide, xx, ry + 0.14, cw, 0.28,
                     {"text": value, "size": 11.4 if j != 1 else 11.9, "color": fg,
                      "bold": j in (0, 3), "font": MONO if j == 2 else FONT})
            xx += cw
        ry += 0.55
    add_text(slide, 6.98, ry + 0.14, 5.64, 0.45,
             {"text": "浏览器真实验收：停用后用旧 JWT 请求 /api/auth/me 得到 401；登录页提示“账号已停用，请联系管理员”。",
              "size": 12.2, "color": RGBColor(0xC5, 0xD1, 0xDE), "line_spacing": 1.15})
    add_footer(slide, 7, dark=True)
    n7 = ("【约 60 秒｜这一页讲什么】以前 JWT 验签通过就认，问题是管理员停用账号或重置密码后，旧 Token 还能用到过期。"
          "我们保留 JWT，但拦截器每次请求回查用户：enabled 是否为真、版本是否一致、按数据库当前角色判路径。"
          "看右边的事件序列：T0 登录发版本 0；T1 管理员停用，版本变成 1 且 enabled=false；T2 旧 JWT 立刻 401。"
          "T3 管理员重新启用，版本继续加；T4 停用前的旧 JWT 仍然是 401；只有 T5 重新登录拿到新版本才 200。"
          "这部分在真实浏览器里用旧 Token 调 /api/auth/me 实测过，不是只做单元测试。"
          "【过渡】真实浏览器验收还抓到一个我们没想到的缺陷，下一页就讲它。")
    notes(slide, n7)
    md_slide("停用或重置密码后，旧 Token 下一次请求就是 401",
             ["`AuthInterceptor` 三步：验签 JWT → 回查 sys_user（存在、enabled、token_version 匹配）→ 按数据库当前角色判路径。",
              "任一账号状态检查失败返回 401；角色不匹配返回 403；角色来自数据库而不是只信 JWT 声明。",
              "事件表：T0 登录 v0；T1 停用（0→1，enabled=false）；T2 旧 JWT /api/auth/me → 401；T3 重新启用（1→2）；T4 停用前 JWT → 仍 401；T5 新登录 v2 → 200。",
              "重置密码同样递增 token_version：旧密码/旧 JWT 失效，新密码可登录。",
              "取舍：每请求一次用户主键查询，课设规模可接受；未引入 Redis 黑名单/多实例压测。"], n7)

    # ---------- 08 真实缺陷 CORS ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "浏览器验收第一次跑，管理员登录就返回了 403", size=28, y=0.43)
    add_text(slide, 0.74, 1.14, 11.86, 0.34,
             {"text": "这是一个被真实页面抓出来的缺陷；修好之前 24 项检查停在管理员登录，不是猜出来的风险。",
              "size": 14.4, "color": MUTED})
    rect(slide, 0.74, 1.73, 6.02, 4.42, fill=CODE_BG, line=CODE_LINE, line_width=1.0)
    add_text(slide, 0.95, 1.91, 5.6, 0.28,
             {"text": "浏览器控制台 / 后端响应 · 最终验收的第一次实跑", "size": 11, "color": RGBColor(0x8D, 0xA6, 0xBC), "font": MONO})
    code_lines = [
        ("POST /api/auth/login", "→  403", GOLD),
        ('{"code":403,', "", RGBColor(0xCD, 0xDA, 0xE8)),
        (' "message":"Invalid CORS request"}', "", RGBColor(0xCD, 0xDA, 0xE8)),
        ("", "", WHITE),
        ("浏览器来源  Origin", "http://127.0.0.1:14173", GOLD),
        ("Vite preview 代理", "→  Spring Boot :18080", RGBColor(0xCD, 0xDA, 0xE8)),
        ("旧白名单", "仅 :5173 的 localhost / 127.0.0.1", RGBColor(0xCD, 0xDA, 0xE8)),
        ("代理保留了 Origin", "→ CORS 校验拒绝", RGBColor(0xF0, 0x9A, 0x8E)),
    ]
    cy = 2.38
    for left, right, col in code_lines:
        if left or right:
            runs = [(left, {"color": col, "bold": bool(right and right.startswith("→  403"))})]
            if right:
                runs.append(("   " + right, {"color": RGBColor(0xCD, 0xDA, 0xE8)}))
            add_text(slide, 0.96, cy, 5.6, 0.3,
                     {"runs": runs, "size": 13.4, "font": MONO, "line_spacing": 1.0})
        cy += 0.36
    add_text(slide, 0.96, 5.55, 5.6, 0.42,
             {"text": "不是用例写死失败：请求真实到达后端，返回了业务以外的 CORS 403。", "size": 11.8,
              "color": RGBColor(0x8D, 0xA6, 0xBC)})
    # 右侧：发现-定位-修复-复跑
    steps = [
        ("A", "发现", "第一次 node scripts/browser-e2e.mjs：管理员登录后 URL 停在 /login，日志抓到 403。", ACCENT),
        ("B", "定位", "生产 preview 不是 5173，旧 CORS 只认 5173；代理转发保留 Origin，Spring 在业务前就拒绝。", ACCENT),
        ("C", "修复", "允许本机来源模式 localhost:[*] / 127.0.0.1:[*]，可用环境变量覆盖；重建 jar，而不是删断言。", TEAL),
        ("D", "复跑", "重建后复跑：24/24 通过；页面脚本错误 0、5xx 0。", TEAL),
    ]
    y = 1.75
    for key, head, body, col in steps:
        badge(slide, 7.10, y + 0.005, 0.35, key, fill=col, size=12.5)
        add_text(slide, 7.60, y - 0.02, 4.94, 0.31,
                 {"text": head, "size": 16.5, "color": col, "bold": True})
        add_text(slide, 7.60, y + 0.35, 4.94, 0.60,
                 {"text": body, "size": 13.0, "color": INK, "line_spacing": 1.16})
        y += 1.05
    rect(slide, 7.10, 6.00, 5.44, 0.58, fill=INK)
    add_text(slide, 7.26, 6.115, 5.1, 0.34,
             {"text": "修复后最终结果：24 / 24 浏览器检查通过", "size": 16.2, "color": PAPER, "bold": True})
    add_footer(slide, 8)
    n8 = ("【约 55 秒｜这一页讲什么】我想讲一个真实返工。第一次跑真实浏览器验收，管理员点登录一直停在登录页，"
          "控制台里是后端返回 403，message 是 Invalid CORS request。原因不是管理员密码错了，也不是登录逻辑错了："
          "生产 preview 用的是 14173 端口，旧 CORS 白名单只有 5173，代理转发还保留浏览器 Origin，Spring 就在业务前拒绝了。"
          "这正是用户用 preview 访问时会遇到的错。我们改成只放开本机 localhost/127.0.0.1 的端口模式，可用环境变量覆盖，"
          "重建后端后重跑 24/24。不是把断言删掉让它绿。"
          "【过渡】这一个缺陷也说明，证据要分层，不是一句‘测试通过’。")
    notes(slide, n8)
    md_slide("浏览器验收第一次跑，管理员登录就返回了 403",
             ["真实捕获：`POST /api/auth/login → 403`，响应体 `Invalid CORS request`；登录页停在 /login。",
              "根因：Vite preview 端口 14173 不在旧白名单（只允许 5173）；代理转发保留浏览器 Origin，Spring CORS 提前拒绝。",
              "修复：允许仅本机来源模式 `http://localhost:[*],http://127.0.0.1:[*]`，可由 `CORS_ALLOWED_ORIGIN_PATTERNS` 覆盖；重建后端而不是删断言。",
              "重建后复跑：真实 Chrome 24/24、页面脚本错误 0、5xx 0；截图更新为最终代码。",
              "其他修复：旧 Token 失效、重复审核、旧稿定稿、答辩待审提交/失效定稿资格审查。"], n8)

    # ---------- 09 四层证据 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "四层证据，分别回答不同的问题", size=30, y=0.43)
    add_text(slide, 0.74, 1.13, 11.86, 0.34,
             {"text": "最终代码实跑 2026-12-28：62 个后端、21 个前端、24 项真实浏览器、70 项独立 API 回归。",
              "size": 14.4, "color": MUTED})
    evidence = [
        ("62", "后端自动化", "JUnit 5 + MockMvc + H2 内存库", "原 47 保留 + 新增 15：管理员、跨角色、旧 Token、重复审核/定稿/答辩边界、唯一索引。", "mvn -q test", TEAL),
        ("21", "前端单元与组件", "Vitest + Vue Test Utils + jsdom", "6 个文件：三角色路由、账号/课题/重置表单、状态推导、单飞锁、API 包装、公共页头组件。", "npm test", BLUE),
        ("24", "真实 Chrome 端到端", "Playwright Core + Vite preview + 独立内存库", "管理员建号建课 → 学生提交 → 导师退回 → 重交 → 通过；改派、停用旧 Token 401、重新启用。", "node scripts/browser-e2e.mjs", ACCENT),
        ("70", "独立 API 验收回归", "Python urllib + 全新 H2 文件库", "保留 v1.1 六步、周报、仓库、测试报告、论文版本/定稿、答辩资格/结果的主链回归。", "python scripts/acceptance-e2e.py", RGBColor(0x8A, 0x62, 0x2E)),
    ]
    y = 1.72
    for number, title, method, desc, command, color in evidence:
        add_text(slide, 0.74, y - 0.035, 1.24, 0.68,
                 {"text": number, "size": 40, "color": color, "bold": True})
        add_text(slide, 2.05, y + 0.01, 3.05, 0.34,
                 {"text": title, "size": 17.0, "color": INK, "bold": True})
        add_text(slide, 2.05, y + 0.40, 3.05, 0.30,
                 {"text": method, "size": 11.2, "color": MUTED})
        add_text(slide, 5.18, y + 0.015, 4.10, 0.71,
                 {"text": desc, "size": 12.7, "color": INK, "line_spacing": 1.15})
        rect(slide, 9.47, y + 0.04, 3.1, 0.55, fill=RGBColor(0xEA, 0xE3, 0xD7), line=None)
        add_text(slide, 9.60, y + 0.15, 2.86, 0.28,
                 {"text": command, "size": 8.7 if len(command) > 28 else 10.2, "color": INK,
                  "font": MONO, "bold": True})
        hline(slide, 0.74, y + 0.87, 11.84, color=LINE_COLOR, thickness=0.008)
        y += 1.05
    add_text(slide, 0.74, 6.11, 11.84, 0.32,
             {"runs": [("统计口径：", {"size": 13.2, "color": INK, "bold": True}),
                       ("37 个请求映射方法 · 8 张表 · 后端 62 = 原 47 + 新 15 · 浏览器报告在 backend/target（构建产物）。",
                        {"size": 13.2, "color": INK})]})
    add_text(slide, 0.74, 6.53, 11.84, 0.34,
             {"runs": [("未验证、不包装成通过：", {"size": 13.2, "color": ACCENT, "bold": True}),
                       ("未部署 · 真实 MySQL 未实测 · 未做压测/覆盖率 · 未做现场答辩彩排",
                        {"size": 13.2, "color": ACCENT, "bold": True})]})
    add_footer(slide, 9)
    n9 = ("【约 50 秒｜这一页讲什么】这些数字回答不同问题，不能互相替代。"
          "62 个后端测试证明接口、权限和状态边界；21 个前端测试证明路由、校验、状态和防重复提交这些纯逻辑与组件；"
          "24 项真实 Chrome 检查证明用户真的能点击、上传、切换角色并看到结果；70 项独立 API 脚本是原六步与论文答辩的回归。"
          "接口数是脚本对注解重新统计的 37，8 张表；这些数字来自最终代码，不是照抄旧稿。"
          "下面一行是我们不宣称的：未部署、真实 MySQL 未实测、未做压力和覆盖率、未做现场彩排。"
          "补充一个刚核对的外部证据：GitHub Actions 的 verify 工作流已经实际运行成功，run #2 对应提交 f89718f。"
          "【过渡】最后把这些边界集中说清楚。")
    notes(slide, n9)
    md_slide("四层证据，分别回答不同的问题",
             ["后端 62：JUnit 5 + MockMvc + H2；原 47 保留 + `AdminAndSecurityTest` 新 15。",
              "前端 21：6 个 Vitest 文件，路由/表单/状态/单飞锁/API 包装/公共页头。",
              "真实 Chrome 24：Playwright Core + 生产 preview + 独立内存库；核心退回重交全链路与改派/停用/重新启用；页错 0、5xx 0。",
              "独立 API 70：Python 对全新 H2 文件库跑 v1.1 六步与论文答辩回归。",
              "统一统计：37 个映射方法、8 张表；主入口 JS 230.73 kB（gzip 87.66 kB），构建无 >500 kB 警告。",
              "未验证不包装：未部署、真实 MySQL 未实测、未压测/覆盖率、未做现场彩排。",
              "已核对远端 CI：GitHub Actions `verify` run #2（head f89718f）completed / success；见验收记录。"], n9)

    # ---------- 10 边界与不做 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, RGBColor(0xEF, 0xEA, 0xE1))
    add_title(slide, "这个版本故意没做满：哪些边界必须当场说清", size=28.5, y=0.45)
    add_text(slide, 0.74, 1.16, 11.86, 0.34,
             {"text": "取舍不是缺陷清单的遮羞布：范围克制换来可交付；但每个代价都要能解释。",
              "size": 14.3, "color": MUTED})
    # 表格式排版：三列，用细分隔线与交替底色，不做统一圆角卡片。
    columns = [0.76, 2.38, 6.40, 11.92]
    header_y = 1.67
    rect(slide, 0.76, header_y, 11.58, 0.4, fill=INK)
    for x, w, text in [(0.92, 1.3, "边界"), (2.55, 3.8, "现在真实做到"), (6.55, 5.2, "代价 / 明确没做")]:
        add_text(slide, x, header_y + 0.085, w, 0.28, {"text": text, "size": 12.8, "color": PAPER, "bold": True})
    boundary_rows = [
        ("管理员", "独立工作台；建学生/导师、改名、启停、重置密码；课题与归属维护；8 个管理接口。",
         "不能通过界面创建管理员、改用户名/角色或删除账号；无审计日志、批量导入；演示管理员仅本地。"),
        ("课题模型", "一个学生一个当前课题；Service 校验 + 数据库唯一索引；改派即时生效，历史不删除。",
         "不支持同一学生并行多课题或完整换题历史；改派后原导师立即失去访问。"),
        ("权限实现", "JWT + 每次请求回查 enabled/角色/token_version；旧 Token 立即 401，重新启用不复活。",
         "每请求多一次用户主键查询；没有 Redis/黑名单、没有多实例或高并发压测，不承诺生产级。"),
        ("数据与外部", "默认 H2 即开即用，上传/仓库/论文/答辩数据真实落库；MySQL 建表与种子已同步。",
         "MySQL 脚本未在真实实例验证；真实 GitHub/Gitee 同步依赖网络；查重率手工填写；未部署。"),
        ("可验证范围", "后端 62、前端 21、真实 Chrome 24、API 70；截图来自最终代码；GitHub Actions verify run #2 success。",
         "未做性能/覆盖率、真实答辩彩排；未做提醒/导出/操作日志/在线预览。"),
    ]
    ry = header_y + 0.40
    row_heights = [0.86, 0.80, 0.86, 0.93, 0.93]
    for i, ((label, yes, cost), rh) in enumerate(zip(boundary_rows, row_heights)):
        fill = PAPER if i % 2 == 0 else RGBColor(0xE7, 0xE0, 0xD5)
        rect(slide, 0.76, ry, 11.58, rh, fill=fill)
        add_text(slide, 0.92, ry + 0.16, 1.30, 0.48, {"text": label, "size": 14.2, "color": INK, "bold": True})
        add_text(slide, 2.55, ry + 0.12, 3.72, rh - 0.15,
                 {"text": yes, "size": 12.6, "color": TEAL, "line_spacing": 1.13})
        add_text(slide, 6.55, ry + 0.12, 5.55, rh - 0.15,
                 {"text": cost, "size": 12.4, "color": RED, "line_spacing": 1.13})
        hline(slide, 0.76, ry + rh - 0.006, 11.58, color=LINE_COLOR, thickness=0.008)
        ry += rh
    add_text(slide, 0.75, 6.72, 11.84, 0.28,
             {"text": "本课程的收口原则：只把完整、可测、说得清的切片留在主分支；没做到的，不在答辩里说成已做到。",
              "size": 12.2, "color": INK, "bold": True})
    add_footer(slide, 10)
    n10 = ("【约 45 秒｜这一页讲什么】我把边界摊开讲。管理员有能力范围，不是完整 RBAC，也不能创建新管理员；"
          "课题是一个学生一个当前课题，不支持并行多课题；权限每请求查库，没有 Redis，也不宣称生产高并发；"
          "MySQL 未真实验证、未部署、没做性能压测和覆盖率，真实仓库同步依赖网络，查重率是学生填的。"
          "可选增强我们没铺，因为必做项还没收口时不加半截功能。"
          "补充一句，远端 GitHub Actions 的 verify run #2 已经实际成功，不是只在本机跑。"
          "【过渡】最后回到开头那个问题：现在三方是否拿到了同一份事实。")
    notes(slide, n10)
    md_slide("这个版本故意没做满：哪些边界必须当场说清",
             ["管理员：有独立工作台、8 接口、账号/课题维护；不创建管理员、不改用户名/角色、不删账号，不做审计/批量导入。",
              "课题模型：一学生一当前课题（Service + DB 唯一索引）；不支持并行多课题，改派即失去原导师访问。",
              "权限：JWT 每请求回查 enabled/角色/token_version；没有 Redis 黑名单/多实例/并发压测，不承诺生产级。",
              "数据：H2 本地运行；MySQL 脚本同步但未实测；仓库同步依赖外网；查重手工填；未部署。",
              "验证：62/21/24/70 本地证据 + GitHub Actions verify run #2 远端成功；未做性能/覆盖率/彩排；提醒/导出/日志/预览未做。"], n10)

    # ---------- 11 收束 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, INK)
    rect(slide, 0.92, 0.90, 0.78, 0.07, fill=ACCENT)
    add_text(slide, 0.92, 1.24, 11.52, 0.96,
             {"text": "现在，退回、重交、通过留下同一条可查的记录", "size": 33, "color": PAPER, "bold": True,
              "line_spacing": 1.1})
    add_text(slide, 0.92, 2.38, 11.4, 0.42,
             {"text": "同一份事实，不靠口头同步。", "size": 20, "color": GOLD})
    # 三列角色语句：用细竖线分隔，不用重复卡片。
    role_blocks = [
        ("学生", "“我知道退回到哪、为什么被退回、下一步要交什么版本。”", GOLD),
        ("导师", "“我只看当前名下学生；审核结果和进度来自同一份数据。”", RGBColor(0x8F, 0xD3, 0xCA)),
        ("管理员", "“我能建号建课题；改派、停用或重置后，权限立即生效。”", RGBColor(0xF0, 0xB7, 0x8E)),
    ]
    xx = 0.92
    for i, (role, quote, col) in enumerate(role_blocks):
        add_text(slide, xx, 3.34, 3.38, 0.34, {"text": role, "size": 15.2, "color": col, "bold": True})
        add_text(slide, xx, 3.75, 3.38, 0.92,
                 {"text": quote, "size": 15.0, "color": PAPER, "line_spacing": 1.28})
        if i < 2:
            vline(slide, xx + 3.58, 3.33, 1.30, color=RGBColor(0x36, 0x50, 0x6C), thickness=0.012)
        xx += 3.94
    hline(slide, 0.92, 5.44, 11.48, color=RGBColor(0x36, 0x50, 0x6C), thickness=0.012)
    add_text(slide, 0.92, 5.63, 11.3, 0.32,
             {"text": "最终可核对的范围", "size": 12.2, "color": RGBColor(0x8C, 0xA0, 0xB5), "bold": True})
    add_text(slide, 0.92, 5.98, 11.3, 0.43,
             {"runs": [("3", {"size": 23, "color": GOLD, "bold": True}),
                       (" 类角色    ", {"size": 13.5, "color": RGBColor(0xC5, 0xD1, 0xDE)}),
                       ("37", {"size": 23, "color": GOLD, "bold": True}),
                       (" 个请求映射    ", {"size": 13.5, "color": RGBColor(0xC5, 0xD1, 0xDE)}),
                       ("8", {"size": 23, "color": GOLD, "bold": True}),
                       (" 张表    ", {"size": 13.5, "color": RGBColor(0xC5, 0xD1, 0xDE)}),
                       ("62 / 21 / 24 / 70", {"size": 23, "color": GOLD, "bold": True}),
                       ("  后端 / 前端 / Chrome / API", {"size": 13.5, "color": RGBColor(0xC5, 0xD1, 0xDE)})]})
    add_text(slide, 0.92, 6.86, 11.4, 0.35,
             {"text": "谢谢，欢迎追问。　答辩人：吴宸　·　指导教师：王彦凯", "size": 12.2, "color": RGBColor(0xA9, 0xBA, 0xCB)})
    notes(slide, "【约 25 秒｜这一页讲什么】回到开头的问题：现在三方是否能对同一份事实达成一致？"
                 "学生看到原因和下一步，导师看到当前名下的进度与结果，管理员能让权限和归属立即生效；这些都有页面、测试和数据库约束。"
                 "最终范围停在三类角色、37 个请求映射、8 张表以及四层验证数字上；未部署和未验证的边界我也已经讲清。"
                 "我的汇报到这里，谢谢老师，欢迎追问。")
    md_slide("现在，退回、重交、通过留下同一条可查的记录",
             ["学生：知道退回到哪、为什么被退回、下一步要交什么版本。",
              "导师：只看当前名下学生；审核结果与进度来自同一份数据。",
              "管理员：能建号建课；改派、停用、重置后权限立即生效。",
              "最终范围：3 类角色、37 个请求映射、8 张表；证据 62 后端 / 21 前端 / 24 真实 Chrome / 70 API。",
              "谢谢，欢迎追问。答辩人：吴宸 · 指导教师：王彦凯。"],
             "【约 25 秒｜这一页讲什么】回到开头的问题：现在三方是否能对同一份事实达成一致？"
             "学生看到原因和下一步，导师看到当前名下的进度与结果，管理员能让权限和归属立即生效；这些都有页面、测试和数据库约束。"
             "最终范围停在三类角色、37 个请求映射、8 张表以及四层验证数字上；未部署和未验证的边界我也已经讲清。"
             "我的汇报到这里，谢谢老师，欢迎追问。", False)

    # ---------- 12 备用：截图索引 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "备用 01｜最终代码截图索引", size=27, y=0.45)
    add_text(slide, 0.74, 1.15, 11.86, 0.34,
             {"text": "全部由 node scripts/browser-e2e.mjs 在最终生产 preview 上实跑生成，位于 docs/screenshots/v2-*.png。",
              "size": 14, "color": MUTED})
    thumbs = [
        ("v2-admin-users.png", "管理员用户管理", 0.74, 1.78),
        ("v2-admin-reassigned.png", "管理员课题管理 / 改派", 6.84, 1.78),
        ("v2-student-returned.png", "学生端：已退回与评语", 0.74, 4.22),
        ("v2-advisor-returned.png", "导师端：退回材料与审核", 6.84, 4.22),
    ]
    for fname, label, x, y in thumbs:
        w = 5.72
        h = 2.18
        # 保持比例、按区域缩放。
        with Image.open(SHOTS / fname) as im:
            iw, ih = im.size
        scale = min(w / iw, h / ih)
        pw, ph = iw * scale, ih * scale
        px = x + (w - pw) / 2
        py = y + (h - ph) / 2
        picture_box(slide, SHOTS / fname, px, py, w=pw, h=ph, border=True)
        add_text(slide, x, y + h + 0.04, w, 0.26,
                 {"text": f"{label}  ·  {fname}", "size": 10.5, "color": MUTED, "align": PP_ALIGN.LEFT})
    add_footer(slide, 12, backup=True)
    backup1_notes = ("【备用，不主动讲】如果老师想看完整页面，按需打开对应原图。这里展示四张有代表性的最终截图："
                     "管理员用户管理、改派后的课题列表、学生端退回评语、导师端材料审核抽屉。"
                     "其余还有项目对话框、提交/通过、停用等 11 张 v2 截图，以及旧的 v1.1 截图只作历史参考。")
    notes(slide, backup1_notes)
    md_slide("备用 01｜最终代码截图索引", ["四张缩略图：管理员用户管理、管理员课题管理/改派、学生端退回与评语、导师端退回材料。"],
             backup1_notes, backup=True)

    # ---------- 13 备用：追问 ----------
    slide = prs.slides.add_slide(blank)
    set_bg(slide, PAPER)
    add_title(slide, "备用 02｜10 个可能的追问：短答 + 证据", size=27, y=0.45)
    qa = [
        ("为什么用 H2，MySQL 算验证了吗？", "零安装、本地可复现；MySQL 脚本已同步但未真实实例验证，报告明写边界。"),
        ("为什么进度不存表？", "避免副本过期；从事实按连续完成前缀算，代价是重交回退、每次计算。"),
        ("怎么防越权？旧 Token 怎么办？", "拦截器回查 enabled/角色/token_version，Service 再校验归属；停用/重置旧 JWT 实测 401。"),
        ("查重率可信吗？", "不可信为真实查重：学生手填，只有 0–100 与 ≤30% 业务门槛，未接第三方服务。"),
        ("一个学生多课题怎么办？", "当前明确一学生一当前课题；DB 唯一索引 + Service 校验，改派可换导师但不做并行多课题。"),
        ("重复审核/重复点击怎么防？", "后端前置状态条件更新 + 唯一索引/事务；前端单飞锁与按钮 loading；测试有重复请求 400。"),
        ("最大返工是什么？", "preview 端口 CORS 403：真实浏览器发现、修本机来源模式、重建复跑 24/24；另修旧稿定稿/答辩锁定。"),
        ("测试数字能复现吗？", "能：mvn test 62、npm test 21、browser-e2e 24、acceptance-e2e 70；验收记录含日期/命令/结果。"),
        ("为什么管理员只有这些功能？", "课程范围补最关键建号建课/启停/改派；不铺审计/批量导入/多管理员，避免半截功能。"),
        ("上线还缺什么？", "强密钥/改演示密码、生产 CORS、真实验证 MySQL、权限/备份/HTTPS/审计/限流/压测；本次未部署。"),
    ]
    col_x = [0.76, 6.83]
    for idx, (q, a) in enumerate(qa):
        col = 0 if idx < 5 else 1
        row = idx if idx < 5 else idx - 5
        x = col_x[col]
        y = 1.56 + row * 1.06
        add_text(slide, x, y, 5.65, 0.30,
                 {"runs": [(f"Q{idx + 1}  ", {"size": 11.5, "color": ACCENT, "bold": True}),
                            (q, {"size": 14.0, "color": INK, "bold": True})], "line_spacing": 1.0})
        add_text(slide, x, y + 0.36, 5.65, 0.60,
                 {"text": a, "size": 11.6, "color": MUTED, "line_spacing": 1.17})
    add_text(slide, 0.76, 6.92, 11.86, 0.2, {"text": "", "size": 1})
    add_footer(slide, 13, backup=True)
    backup2_notes = ("【备用，不主动念】这 10 个追问覆盖：为什么 H2、进度为何不存表、如何防越权与旧 Token、查重可信度、"
                     "多课题边界、重复请求、最大返工、测试复现、管理员范围、上线还缺什么。"
                     "应答时先给短结论，再指向 README 验收记录/测试报告/代码文件，不背不存在的百分比或性能数据。")
    notes(slide, backup2_notes)
    md_slide("备用 02｜10 个可能的追问：短答 + 证据", [f"Q{i+1} {q} —— {a}" for i, (q, a) in enumerate(qa)],
             backup2_notes, backup=True)

    return prs, md, qa


def write_markdown(md, qa):
    lines = [
        "# 答辩演示文稿（v2.0）",
        "",
        "> 主稿 11 页 + 备用 2 页，共 13 页；16:9；建议答辩 6–7 分钟，主稿讲完留时间给追问。",
        "> 对应 PPTX：`docs/答辩PPT.pptx`（由 `scripts/build_ppt.py` 从本稿与最终截图生成，**讲者备注写在 PPTX 备注区**）。",
        "> 最终代码/验收日期：2026-12-28。数字：37 个请求映射方法 / 8 张表 / 后端 62 / 前端 21 / 真实 Chrome 24 / 独立 API 70。",
        "> 主线：同一份事实怎样让学生、导师、管理员确认“现在做到哪、为什么、下一步做什么”。",
        "> 真实截图来自 `docs/screenshots/v2-*.png`；旧 v1.1 截图只作历史过程记录，不当作本轮新证据。",
        "",
        "---",
        "",
    ]
    for idx, item in enumerate(md, 1):
        kind = "备用页" if item["backup"] else "主稿"
        lines.append(f"## 第 {idx} 页｜{item['title']}（{kind}）")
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
        "## 追问速答（10 条，也可看备用页 02）",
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
        "- 截图先重跑 `node scripts/browser-e2e.mjs`，确认最终代码与 `docs/screenshots/v2-*.png` 都是最新；再用 `python scripts/check_ppt.py` 核对备注、页数、空占位，并用 PowerPoint/WPS 逐页渲染检查版式。",
        "- 验收数字必须来自最终实跑：`docs/验收记录.md` 是事实来源，`scripts/project-stats.py` 统一统计接口/表/测试；README、测试报告、课程报告、本稿与 PPT 同步。",
        "- 本稿不编造用户调研、百分比、性能数据、奖项或部署状态；未做与未验证项见第 10 页与验收记录。",
        "",
    ])
    MD_OUT.write_text("\n".join(lines), encoding="utf-8")


def main():
    prs, md, qa = build_deck()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    prs.save(OUT)
    write_markdown(md, qa)
    print(f"saved {OUT} ({len(prs.slides)} slides)")
    print(f"saved {MD_OUT}")


if __name__ == "__main__":
    main()
