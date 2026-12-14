"""核对当前项目使用的单路径 Spring MVC 注解与重构记录第 6 节。"""

from collections import Counter
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
DOC = ROOT / "docs/backend-refactoring.md"
SOURCE = ROOT / "backend/src/main/java/cn/edu/tju/takeout"
BASE = re.compile(r'@RequestMapping\("([^"]+)"\)')
ACTION = re.compile(r'@(Get|Post|Put|Patch|Delete)Mapping\b(?:\("([^"]+)"\))?')
HANDLER = re.compile(r'public\s+ApiResponse<[^\n]+?>\s+(\w+)\(')
ROW = re.compile(r'^\| \[(\w+Controller)\]\(([^)]+)\) \| `(\w+)` \| `([^`]+)` \|', re.M)


def source_rows(path):
    code = path.read_text(encoding="utf-8")
    base = BASE.search(code)
    actions = list(ACTION.finditer(code))
    if not base or not actions:
        raise ValueError(f"无法解析控制器前缀或接口注解，请核对 {path}")
    for index, action in enumerate(actions):
        end = actions[index + 1].start() if index + 1 < len(actions) else len(code)
        block = code[action.end():end]
        method = HANDLER.search(block)
        if not method or block.lstrip().startswith("("):
            raise ValueError(f"请核对 {path} 中 {action.group()} 的注解或返回类型")
        route = f"{action[1].upper()} {base[1]}{action[2] or ''}"
        yield path.stem, "../" + path.relative_to(ROOT).as_posix(), method[1], route


def main():
    paths = sorted(SOURCE.rglob("*Controller.java"))
    actual = Counter(row for path in paths for row in source_rows(path))
    section = DOC.read_text(encoding="utf-8").split("## 6.", 1)[1].split("## 7.", 1)[0]
    documented = Counter(ROW.findall(section))
    for label, diff in [("文档缺少", actual - documented), ("文档多出", documented - actual)]:
        for row in diff.elements():
            print(label, *row, file=sys.stderr)
    if not actual or actual != documented:
        return 1
    print(f"已核对 {len(paths)} 个控制器、{sum(actual.values())} 个接口。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
