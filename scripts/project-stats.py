# 用途：从最终源码/测试报告统一统计接口、表、测试与源码规模，供文档和 PPT 引用。
# 运行：python scripts/project-stats.py
import json
import re
from collections import OrderedDict
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent
BACKEND = ROOT / "backend"
FRONTEND = ROOT / "frontend"


def count_endpoints():
    detail = OrderedDict()
    pattern = re.compile(r"^\s*@(Get|Post|Put|Delete|Patch)Mapping\b")
    for file in sorted((BACKEND / "src/main/java/com/example/thesis/controller").glob("*.java")):
        text = file.read_text(encoding="utf-8")
        detail[file.stem] = sum(1 for line in text.splitlines() if pattern.search(line))
    return detail


def count_tables():
    schema = (BACKEND / "src/main/resources/schema.sql").read_text(encoding="utf-8")
    return re.findall(r"CREATE TABLE IF NOT EXISTS\s+(\w+)", schema, flags=re.IGNORECASE)


def count_test_annotations():
    pattern = re.compile(r"@Test\b")
    return sum(
        len(pattern.findall(file.read_text(encoding="utf-8")))
        for file in (BACKEND / "src/test/java").rglob("*.java")
    )


def surefire_results():
    reports = BACKEND / "target/surefire-reports"
    detail = OrderedDict()
    if not reports.exists():
        return detail, 0
    total = 0
    for xml in sorted(reports.glob("TEST-*.xml")):
        root = ET.parse(xml).getroot()
        tests = int(root.attrib.get("tests", 0))
        detail[root.attrib.get("name", xml.stem)] = {
            "tests": tests,
            "failures": int(root.attrib.get("failures", 0)),
            "errors": int(root.attrib.get("errors", 0)),
            "skipped": int(root.attrib.get("skipped", 0)),
        }
        total += tests
    return detail, total


def line_count(paths):
    return sum(len(path.read_text(encoding="utf-8").splitlines()) for path in paths)


def main():
    endpoints = count_endpoints()
    tables = count_tables()
    surefire, total = surefire_results()
    java_main = list((BACKEND / "src/main/java").rglob("*.java"))
    java_test = list((BACKEND / "src/test/java").rglob("*.java"))
    frontend_src = [p for p in (FRONTEND / "src").rglob("*") if p.is_file()]
    frontend_tests = list((FRONTEND / "tests").glob("*.test.js"))
    result = {
        "endpoints": {"total": sum(endpoints.values()), "byController": endpoints},
        "tables": {"total": len(tables), "names": tables},
        "backendTests": {
            "annotationCount": count_test_annotations(),
            "surefireTotal": total,
            "byClass": surefire,
        },
        "source": {
            "javaMainFiles": len(java_main),
            "javaTestFiles": len(java_test),
            "javaMainLines": line_count(java_main),
            "frontendSrcFiles": len(frontend_src),
            "frontendSrcLines": line_count(frontend_src),
            "frontendTestFiles": len(frontend_tests),
            "frontendTestLines": line_count(frontend_tests),
        },
    }
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
