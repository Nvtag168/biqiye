# -*- coding: utf-8 -*-
"""自检：按 Biqiye 的上屏规则，用 translit.json 模拟敲一组键，看输出的码位对不对。"""
import json
import os
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
JSON_PATH = os.path.join(ROOT, "app", "src", "main", "assets", "translit.json")
APK_PATH = os.path.join(ROOT, "release", "Biqiye-v0.2.0.0.apk")


def load():
    with open(JSON_PATH, encoding="utf-8") as f:
        rows = json.load(f)
    return {r["latin"]: r for r in rows if r.get("verified")}


def type_keys(table, keys):
    out = []
    for k in keys:
        e = table[k]
        out.extend(int(c.replace("U+", ""), 16) for c in e["codepoints"])
    return out


def show(cps):
    return "".join(chr(c) for c in cps)


def cp_str(cps):
    return " ".join("U+%04X" % c for c in cps)


def main():
    table = load()
    print("已上屏条目：%d 条\n" % len(table))

    # 蒙科立键位：O 在 c 键、U 在 v 键、Ö 在 o 键、Ü 在 u 键；ᠩ 在 n 长按（大写 N）
    cases = [
        ("mongol（ᠮᠣᠩᠭᠣᠯ）", ["m", "c", "N", "g", "c", "l"], [0x182E, 0x1823, 0x1829, 0x182D, 0x1823, 0x182F]),
        ("biqiye（ᠪᠢᠴᠢᠶᠡ）", ["b", "i", "q", "i", "y", "e"], [0x182A, 0x1822, 0x1834, 0x1822, 0x1836, 0x1821]),
        ("bayan（ᠪᠠᠶᠠᠨ）", ["b", "a", "y", "a", "n"], [0x182A, 0x1820, 0x1836, 0x1820, 0x1828]),
        ("sain（ᠰᠠᠢᠨ）", ["s", "a", "i", "n"], [0x1830, 0x1820, 0x1822, 0x1828]),
    ]

    ok_all = True
    for name, keys, expect in cases:
        got = type_keys(table, keys)
        ok = got == expect
        ok_all &= ok
        print("%s 键序 %s" % ("✅" if ok else "❌", " ".join(keys)))
        print("   期望 %s  %s" % (cp_str(expect), show(expect)))
        print("   实得 %s  %s\n" % (cp_str(got), show(got)))

    print("模拟结果：%s\n" % ("全部一致" if ok_all else "有不一致，需要修"))

    if os.path.exists(APK_PATH):
        with zipfile.ZipFile(APK_PATH) as z:
            names = z.namelist()
            ttf = [n for n in names if n.endswith(".ttf")]
            info = z.getinfo("assets/translit.json")
            print("APK：%s（%.1f KB）" % (os.path.basename(APK_PATH), os.path.getsize(APK_PATH) / 1024))
            print("内置映射表：%d 字节，字体：%s" % (info.file_size, ", ".join(ttf)))
            apk_json = json.loads(z.read("assets/translit.json").decode("utf-8"))
            print("APK 内条目：%d 条，全部 verified：%s" % (
                len(apk_json), all(r["verified"] for r in apk_json)))


if __name__ == "__main__":
    main()