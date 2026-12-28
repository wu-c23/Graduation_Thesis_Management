# 用途：结构检查最终答辩 PPTX 的页数、备注、文本/空占位，并输出机器可读报告。
# 运行：python scripts/check_ppt.py
# 注意：本脚本不代替 PowerPoint/WPS 逐页渲染目检；渲染结果见 docs/答辩PPT.md 与验收记录。
import json
import re
from pathlib import Path

from pptx import Presentation

ROOT = Path(__file__).resolve().parent.parent
PPTX = ROOT / "docs" / "答辩PPT.pptx"
MD = ROOT / "docs" / "答辩PPT.md"
REPORT = ROOT / "backend" / "target" / "ppt-check-report.json"


def slide_text(slide):
    parts = []
    for shape in slide.shapes:
        if getattr(shape, "has_text_frame", False):
            parts.append(shape.text_frame.text)
        if getattr(shape, "has_table", False):
            for row in shape.table.rows:
                for cell in row.cells:
                    parts.append(cell.text)
    return "\n".join(parts)


def main():
    prs = Presentation(PPTX)
    errors = []
    slides = []
    if len(prs.slides) != 13:
        errors.append(f"expected 13 slides, got {len(prs.slides)}")
    ratio = prs.slide_width / prs.slide_height
    if abs(ratio - 16 / 9) > 0.005:
        errors.append(f"slide ratio is {ratio:.4f}, expected 16:9")
    placeholders = re.compile(r"＿{2,}|_{3,}|姓名：\s*[_＿]|学号：\s*[_＿]|TODO|TBD|lorem", re.IGNORECASE)
    for idx, slide in enumerate(prs.slides, 1):
        text = slide_text(slide)
        notes = slide.notes_slide.notes_text_frame.text.strip() if slide.has_notes_slide else ""
        if not notes:
            errors.append(f"slide {idx}: missing speaker notes")
        if idx <= 11 and not (notes.startswith("【约") and "这一页讲什么" in notes):
            errors.append(f"slide {idx}: main notes should contain time/topic marker")
        if idx >= 12 and not notes.startswith("【备用"):
            errors.append(f"slide {idx}: backup notes should be marked 备用")
        if placeholders.search(text):
            errors.append(f"slide {idx}: found placeholder/TODO text: {placeholders.search(text).group(0)}")
        self_tags = []
        for shape in slide.shapes:
            if getattr(shape, "has_text_frame", False) and len(shape.text_frame.text) > 5000:
                self_tags.append(shape.name)
        slides.append({
            "page": idx,
            "textChars": len(text),
            "notesChars": len(notes),
            "notesPreview": notes[:42],
            "shapeCount": len(slide.shapes),
            "pictureCount": sum(1 for s in slide.shapes if s.shape_type == 13),
            "hasNotes": bool(notes),
        })
    md = MD.read_text(encoding="utf-8") if MD.exists() else ""
    if "讲者备注（已写入 PPTX 备注区）" not in md:
        errors.append("Markdown script missing speaker-notes section marker")
    if "Q10" not in md:
        errors.append("Markdown script missing 10 follow-up questions")
    report = {
        "pptx": str(PPTX.relative_to(ROOT)),
        "slides": len(prs.slides),
        "aspect": "16:9",
        "mainSlides": 11,
        "backupSlides": 2,
        "allSlidesHaveNotes": all(item["hasNotes"] for item in slides),
        "notesTotalChars": sum(item["notesChars"] for item in slides),
        "markdownChars": len(md),
        "errors": errors,
        "slideDetails": slides,
    }
    REPORT.parent.mkdir(parents=True, exist_ok=True)
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({k: v for k, v in report.items() if k != "slideDetails"}, ensure_ascii=False, indent=2))
    if errors:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
