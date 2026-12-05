# -*- coding: utf-8 -*-
"""
批量上传 D:\video 课程视频到「云舒艺境」平台（v2，支持边传边删 + 断点续传）。

manifest（upload_manifest.json）按「课程名 -> 课时列表」存储每条视频的
标题/章节/时长/URL/源文件路径/是否已删，因此即使源文件被删除也能重建数据库。

流程：
  1. 管理员登录；
  2. 封面走 /files/upload，视频走 /files/presign-upload + PUT；
     带 courseCode + episode 时落到 video/import/<code>/P<n>.mp4（分课程文件夹），
     不带时走内容哈希去重 video/import/<sha256>-<size>.mp4；
  3. 解析文件名 "<课程>-P<n> <标题>.mp4"，生成 course + lesson 记录（无章节层）；
  4. 全部上传后一次性写库（幂等覆盖）。

用法：
  python upload_videos.py                          # 预览
  python upload_videos.py --limit 1 --apply        # 先传 1 个课程验证
  python upload_videos.py --apply --delete-after   # 全量上传，传完即删源文件
"""
import hashlib
import json
import os
import re
import struct
import subprocess
import sys
import time

import requests

try:
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
except Exception:
    pass

# ---------------- 配置 ----------------
DEFAULT_ROOT = r"D:\video"
BASE_URL = os.environ.get("EMP_API_BASE", "http://127.0.0.1:8080/api")
ADMIN_NO = os.environ.get("EMP_ADMIN_NO", "admin")
ADMIN_PWD = os.environ.get("EMP_ADMIN_PWD", "123456")
DB_NAME = "enterprise_academy"
DB_USER = "root"
DB_PWD = os.environ.get("MYSQL_PASSWORD", "123456")
MANIFEST = os.path.join(os.path.dirname(os.path.abspath(__file__)), "upload_manifest_v2.json")

VIDEO_EXTS = {".mp4"}
IMAGE_EXTS = {".png", ".jpg", ".jpeg", ".webp", ".bmp", ".gif"}
TEMP_MARK = ".bilibili-video-downloader"

# 主键不写死：课程/课时都交给 AUTO_INCREMENT，写库时用 LAST_INSERT_ID() 回填，
# 避免像以前那样把 id 段开在 202 / 40000 造成中间空一大片。
CATEGORY_ID = 15          # course_category.code='dev'（编程开发），旧值 2 已不存在，会撞外键
CATEGORY_LABEL = "编程开发"  # 仅用于打印提示，不再写入数据库

session = requests.Session()


def log(msg):
    print(msg, flush=True)


def sha256_file(path, chunk=4 * 1024 * 1024):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(chunk), b""):
            h.update(block)
    return h.hexdigest()


def dur(path):
    try:
        with open(path, "rb") as f:
            f.seek(0, 2); n = f.tell(); f.seek(0)
            while f.tell() < n - 8:
                p = f.tell(); h = f.read(8)
                if len(h) < 8: break
                s = struct.unpack(">I", h[:4])[0]; t = h[4:8]
                if s == 1: s = struct.unpack(">Q", f.read(8))[0]
                if s == 0: s = n - p
                if s < 8: break
                if t == b"moov":
                    end = p + s
                    while f.tell() < end - 8:
                        p2 = f.tell(); h2 = f.read(8)
                        if len(h2) < 8: break
                        s2 = struct.unpack(">I", h2[:4])[0]; t2 = h2[4:8]
                        if s2 == 1: s2 = struct.unpack(">Q", f.read(8))[0]
                        if s2 < 8: break
                        if t2 == b"mvhd":
                            v = f.read(1)[0]; f.read(3)
                            if v == 1:
                                f.read(16); ts = struct.unpack(">I", f.read(4))[0]
                                d = struct.unpack(">Q", f.read(8))[0]
                            else:
                                f.read(8); ts = struct.unpack(">I", f.read(4))[0]
                                d = struct.unpack(">I", f.read(4))[0]
                            return int(d / ts) if ts else 0
                        f.seek(p2 + s2)
                    return 0
                f.seek(p + s)
    except Exception:
        return 0
    return 0


def esc(s):
    return str(s).replace("\\", "\\\\").replace("'", "\\'")


def login():
    r = session.post(BASE_URL + "/auth/login",
                     json={"employeeNo": ADMIN_NO, "password": ADMIN_PWD}, timeout=30)
    r.raise_for_status()
    data = r.json()
    if data.get("code") != 0:
        raise RuntimeError("登录失败: " + str(data.get("message")))
    session.headers.update({"Authorization": "Bearer " + data["data"]["token"]})
    log("登录成功: " + str(data["data"]["user"].get("employeeNo")))


def upload_small(path, folder):
    with open(path, "rb") as f:
        r = session.post(BASE_URL + "/files/upload",
                         files={"file": (os.path.basename(path), f)},
                         data={"folder": folder}, timeout=120)
    r.raise_for_status()
    data = r.json()
    if data.get("code") != 0:
        raise RuntimeError("封面上传失败: " + str(data.get("message")))
    return data["data"]["url"]


def upload_large(path, code=None, episode=None, retries=6):
    size = os.path.getsize(path)
    digest = sha256_file(path)
    name = os.path.basename(path)
    last_err = None
    for attempt in range(1, retries + 1):
        try:
            payload = {"fileName": name, "contentType": "video/mp4", "folder": "video",
                       "sha256": digest, "size": size}
            if code and episode:
                payload["courseCode"] = code
                payload["episode"] = episode
            r = session.post(BASE_URL + "/files/presign-upload", json=payload, timeout=60)
            r.raise_for_status()
            data = r.json()
            if data.get("code") != 0:
                raise RuntimeError("预签名失败: " + str(data.get("message")))
            info = data["data"]
            if info.get("deduplicated"):
                return info["url"], True
            with open(path, "rb") as f:
                body = f.read()
            put = requests.put(info["uploadUrl"], data=body,
                               headers={"Content-Type": "video/mp4"}, timeout=1800)
            if put.status_code not in (200, 204):
                raise RuntimeError("PUT HTTP %d: %s" %
                                   (put.status_code, put.text[:120]))
            return info["url"], False
        except Exception as e:
            last_err = e
            if attempt < retries:
                wait = 3 * attempt
                log("  !! 重试 %d/%d (%s) 等 %ds: %s" %
                    (attempt, retries, name[:22], wait, str(e)[:80]))
                time.sleep(wait)
    raise last_err


def parse_lesson(filename):
    """文件名 -> (集号, 标题)。

    标题只保留 "P<集号> <分区间-小节名>"，前面的整段课程名不重复带进标题
    （如 "课程名-P2 基础篇-01.Redis入门课程介绍" -> "P2 基础篇-01.Redis入门课程介绍"）。
    """
    stem = os.path.splitext(filename)[0]
    m = re.match(r".*-P(\d+)\s*(.*)$", stem)
    if not m:
        return 0, stem
    idx = int(m.group(1))
    rest = (m.group(2) or stem).strip()
    return idx, "P%d %s" % (idx, rest)


def load_manifest():
    if os.path.exists(MANIFEST):
        try:
            with open(MANIFEST, "r", encoding="utf-8") as f:
                return json.load(f)
        except Exception:
            return {}
    return {}


def save_manifest(m):
    # 原子写：先写临时文件再替换，避免中断导致 manifest 半截损坏
    tmp = MANIFEST + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(m, f, ensure_ascii=False, indent=2)
        f.flush()
        os.fsync(f.fileno())
    os.replace(tmp, MANIFEST)


def import_sql(sql_text):
    p = subprocess.run(["mysql", "-u" + DB_USER, "-p" + DB_PWD, "-N", "-B",
                        "--default-character-set=utf8mb4", DB_NAME],
                       input=("SET NAMES utf8mb4;\n" + sql_text).encode("utf-8"),
                       stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if p.returncode != 0:
        raise RuntimeError("SQL 导入失败: " + p.stderr.decode("utf-8", "replace")[:500])
    return p.stdout.decode("utf-8", "replace").strip()


def load_course_codes_from_db():
    """课程名 → course_code 直接从数据库读取，不再依赖 course_codes.json。
    course_code 是视频存储路径 video/import/<code>/P<n>.mp4 的目录名。"""
    sql = ("SELECT title, course_code FROM course "
           "WHERE deleted_at IS NULL AND course_code IS NOT NULL AND course_code <> '';")
    # 用 -N -B 让 mysql 不输出表头与边框，避免首行被当成数据
    try:
        out = import_sql(sql)
    except Exception as e:
        log("读取课程 code 失败，将退回内容寻址路径: " + str(e))
        return {}
    mapping = {}
    for line in out.splitlines():
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        title, code = parts[0].strip(), parts[1].strip()
        if not title or title == "title":  # 跳过表头
            continue
        mapping[title] = {"code": code}
    return mapping


def show_menu():
    print("\n" + "=" * 55)
    print("  课程视频批量上传工具 —— 云舒艺境")
    print("=" * 55)
    print("  1. 预览课程列表（不上传）")
    print("  2. 测试上传（仅上传前 1 个课程，不删源文件）")
    print("  3. 全量上传（上传全部课程 + 写数据库）")
    print("  4. 全量上传 + 传完自动删除本地源文件")
    print("  5. 只上传文件（不写数据库）")
    print("  0. 退出")
    print("=" * 55)
    return input("请输入数字选择功能：").strip()


def run(root, apply_, limit, skip_db, delete_after):
    if not os.path.isdir(root):
        log("目录不存在: " + root); return

    manifest = load_manifest()
    course_codes = load_course_codes_from_db()
    courses = sorted([d for d in os.listdir(root)
                      if os.path.isdir(os.path.join(root, d))])
    merged = {}
    for c in courses:
        merged.setdefault(c.lower(), c)
    for c in manifest.keys():
        merged.setdefault(c.lower(), c)
    all_courses = sorted(merged.values(), key=lambda x: x.lower())
    canon = {c.lower(): c for c in all_courses}
    for old in list(manifest.keys()):
        target = canon.get(old.lower())
        if target and target != old:
            manifest[target] = manifest.pop(old)
    if limit:
        all_courses = all_courses[:limit]

    total = sum(len(manifest.get(c, {}).get("lessons", [])) for c in all_courses)
    log("\n发现 %d 个课程（manifest 已记录 %d 条课时），模式=%s" %
        (len(all_courses), total, "执行" if apply_ else "预览"))

    if not apply_:
        for c in all_courses:
            rec = manifest.get(c, {})
            n = len(rec.get("lessons", []))
            src = "manifest" if c not in courses else "目录"
            log("  [%s] %s (%d 课时)" % (src, c[:60], n))
        return

    login()
    new_uploads = 0
    reused = 0

    for cname in all_courses:
        rec = manifest.get(cname)
        if rec is None:
            rec = {"cover": "", "lessons": []}
            manifest[cname] = rec
        cdir = os.path.join(root, cname)
        log("\n=== 课程: %s (%d 课时已传) ===" % (cname[:40], len(rec["lessons"])))

        # 封面
        if not rec.get("cover") and os.path.isdir(cdir):
            covers = []
            for dp, _dn, fn in os.walk(cdir):
                for f in fn:
                    if os.path.splitext(f)[1].lower() in IMAGE_EXTS:
                        covers.append(os.path.join(dp, f))
            if covers:
                covers.sort()
                rec["cover"] = upload_small(covers[0], "cover")
                save_manifest(manifest)

        # 扫描源目录中尚未记录的视频
        if os.path.isdir(cdir):
            existing = {l["file"] for l in rec["lessons"]}
            found = []
            for dp, _dn, fn in os.walk(cdir):
                for f in fn:
                    ext = os.path.splitext(f)[1].lower()
                    if ext in VIDEO_EXTS and TEMP_MARK not in f:
                        found.append(os.path.join(dp, f))
            found.sort(key=lambda p: parse_lesson(os.path.basename(p))[0] or 0)
            for v in found:
                key = v.replace("\\", "/").lower()
                if key in existing:
                    continue
                idx, title = parse_lesson(os.path.basename(v))
                code = course_codes.get(cname, {}).get("code")
                url, dedup = upload_large(v, code=code, episode=idx)
                if dedup:
                    reused += 1
                else:
                    new_uploads += 1
                rec["lessons"].append({
                    "file": key, "idx": idx, "title": title,
                    "duration": dur(v),
                    "url": url, "deleted": False,
                })
                save_manifest(manifest)
                if delete_after:
                    try:
                        os.remove(v)
                        rec["lessons"][-1]["deleted"] = True
                        save_manifest(manifest)
                    except OSError:
                        pass

    save_manifest(manifest)
    log("\n上传阶段完成：新传 %d，去重复用 %d" % (new_uploads, reused))

    if not skip_db:
        sql = []
        titles = []
        for cname in all_courses:
            rec = manifest[cname]
            lessons = rec.get("lessons", [])
            if not lessons:
                continue
            titles.append(cname)
            sql.append(
                "INSERT INTO course (title,category_id,thumbnail_url,summary,status,created_at,updated_at) "
                "VALUES ('%s',%d,'%s','%s',2,NOW(),NOW());" %
                (esc(cname), CATEGORY_ID,
                 esc(rec.get("cover", "")), esc("共 %d 节课程视频" % len(lessons))))
            # 拿到刚插入的课程 id，课时挂在它下面
            sql.append("SET @cid := LAST_INSERT_ID();")
            for l in lessons:
                sql.append(
                    "INSERT INTO course_lesson (course_id,title,duration_seconds,video_url,sort_no,created_at,updated_at) "
                    "VALUES (@cid,'%s',%d,'%s',%d,NOW(),NOW());" %
                    (esc(l["title"]), l.get("duration", 0),
                     esc(l["url"]), l.get("idx", 1) or 1))
        if titles:
            # 幂等覆盖：先按课程名清掉上一次导入的行（课时跟着删），再重新插入
            quoted = ",".join("'%s'" % esc(t) for t in titles)
            cleanup = (
                "DELETE FROM course_lesson WHERE course_id IN (SELECT id FROM course WHERE title IN (%s));\n"
                "DELETE FROM course WHERE title IN (%s);\n" % (quoted, quoted))
            out = import_sql(cleanup + "\n".join(sql))
        log("数据库导入完成: " + (out or "ok"))
    log("\n全部完成。")


def main():
    while True:
        choice = show_menu()
        if choice == "0":
            log("再见！")
            break
        elif choice == "1":
            run(DEFAULT_ROOT, apply_=False, limit=0, skip_db=False, delete_after=False)
        elif choice == "2":
            n = input("上传前几个课程？（直接回车默认 1）：").strip()
            limit = int(n) if n.isdigit() and int(n) > 0 else 1
            run(DEFAULT_ROOT, apply_=True, limit=limit, skip_db=False, delete_after=False)
        elif choice == "3":
            confirm = input("确认全量上传并写数据库？(y/n)：").strip().lower()
            if confirm == "y":
                run(DEFAULT_ROOT, apply_=True, limit=0, skip_db=False, delete_after=False)
            else:
                log("已取消。")
        elif choice == "4":
            confirm = input("确认全量上传并删除本地源文件？删除后不可恢复！(y/n)：").strip().lower()
            if confirm == "y":
                run(DEFAULT_ROOT, apply_=True, limit=0, skip_db=False, delete_after=True)
            else:
                log("已取消。")
        elif choice == "5":
            confirm = input("确认只上传文件（不写数据库）？(y/n)：").strip().lower()
            if confirm == "y":
                run(DEFAULT_ROOT, apply_=True, limit=0, skip_db=True, delete_after=False)
            else:
                log("已取消。")
        else:
            log("无效选项，请输入 0-5 之间的数字。")
        input("\n按回车键返回菜单...")


if __name__ == "__main__":
    main()