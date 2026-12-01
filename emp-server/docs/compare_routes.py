import json
import re
from pathlib import Path

root = Path(__file__).resolve().parents[1]
controller_dir = root / "src" / "main" / "java" / "com" / "joker" / "emp" / "controller"

# 优先读 openapi.json（标准库即可解析）；没有 json 时才退回 yaml，此时需要 pip install pyyaml
_json_path = Path(__file__).with_name("openapi.json")
if _json_path.exists():
    doc = json.loads(_json_path.read_text(encoding="utf-8"))
else:
    import yaml
    doc = yaml.safe_load((Path(__file__).with_name("openapi.yaml")).read_text(encoding="utf-8"))

actual = set()
for java_file in controller_dir.glob("*.java"):
    text = java_file.read_text(encoding="utf-8")
    class_match = re.search(r'@RequestMapping\("([^"]*)"\)', text)
    base = class_match.group(1) if class_match else ""
    for match in re.finditer(r'@(Get|Post|Put|Delete)Mapping(?:\(([^)]*)\))?', text):
        method = match.group(1).lower()
        args = match.group(2) or ""
        path_match = re.search(r'"([^"]*)"', args)
        sub = path_match.group(1) if path_match else ""
        full = "/" + "/".join(part.strip("/") for part in (base, sub) if part.strip("/"))
        if full == "/":
            full = "/"
        actual.add((method, full))

documented = set()
for path, item in doc["paths"].items():
    for method in ("get", "post", "put", "delete"):
        if method in item:
            documented.add((method, path))

def _match(wild, concrete):
    """通配路由 /files/view/** 匹配文档里的 /files/view/{objectName}。"""
    if not wild.endswith("/**"):
        return wild == concrete
    prefix = wild[:-3].rstrip("/")
    return concrete == prefix or concrete.startswith(prefix + "/")


def _covered(route, docs):
    method, path = route
    if path.endswith("/**"):
        return any(m == method and _match(path, p) for m, p in docs)
    # Java 的 /** 与文档的 {var} 是同一件事，互为等价
    if "{" in path:
        pat = "^" + re.sub(r"\{[^}]+\}", r"[^/]+", path) + "$"
        for m, p in docs:
            if m == method and p.endswith("/**") and _match(p, path):
                return True
    # 文档里的 {var} 视为通配，能覆盖同层任意具体路径
    for m, p in docs:
        if m != method:
            continue
        if p == path:
            return True
        if "{" in p:
            pat = "^" + re.sub(r"\{[^}]+\}", r"[^/]+", p) + "$"
            if re.match(pat, path):
                return True
    return False


missing = sorted(r for r in actual if not _covered(r, documented))
extra = sorted(r for r in documented if not _covered(r, actual))
duplicates = []
for path, item in doc["paths"].items():
    seen = [m for m in ("get", "post", "put", "delete") if m in item]
    if len(seen) > 1:
        duplicates.append((path, seen))

print(f"actual={len(actual)} documented={len(documented)}")
print(f"missing={len(missing)} extra={len(extra)}")
for method, path in missing:
    print("MISSING", method.upper(), path)
for method, path in extra:
    print("EXTRA  ", method.upper(), path)
if duplicates:
    print("DUPLICATE PATHS:")
    for path, methods in duplicates:
        print("-", path, methods)

raise SystemExit(0 if not missing and not extra else 1)
