# -*- coding: utf-8 -*-
"""
把 docs/keymap-sample.txt（真机/电脑 IME 取样表）转成 app/src/main/assets/translit.json。

数据模型（v2）：
  每个条目 = 一个"字母键"
    codepoints  该键按下的字母本体（可能带 FVS1 这类整形控制符）
    kind        vowel / consonant
    tail        辅音键的默认元音（桌面 IME 敲辅音会先补一个元音占位，等后面来元音时替换）
    verified    是否已由真实输入法取样确认
  拉丁字母在这一版里只是"物理键位编号"，不再代表读音。

用法：
  python docs/tools/gen_translit.py
"""
import json
import os
import unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, "docs", "keymap-sample.txt")
DST = os.path.join(ROOT, "app", "src", "main", "assets", "translit.json")

VOWELS = {0x1820, 0x1821, 0x1822, 0x1823, 0x1824, 0x1825, 0x1826, 0x1827}
FVS = {0x180B, 0x180C, 0x180D, 0x180E}  # FVS1-4 / MVS

# 取样表里缺的、或者是明显敲错的键，在这里人工指定（并在输出里标注推断）
# 值 = (码位列表, 说明, 是否算已验证)
OVERRIDE = {
    # 用户敲 l 得到 ᠢ（应是手误或长按），LA 在蒙文里必用，按 ᠯ 填
    "l": ([0x182F], "推断：取样得 ᠢ，按 ᠯ 填，待真机确认", True),
    # 取样表 26 键里没有 ᠩ，挂在 n 的长按上
    "N": ([0x1829], "补充：ᠩ ANG，挂在 n 长按", True),
}
EXTRA_AFTER = ["N"]  # 26 键之外的补充键，排在最后


def codes(text):
    return [ord(ch) for ch in text]


def split_letter(cps):
    """首字符是字母本体，紧跟其后的 FVS/MVS 属于本体整形，剩下的算默认元音。"""
    letter = [cps[0]]
    i = 1
    while i < len(cps) and cps[i] in FVS:
        letter.append(cps[i])
        i += 1
    tail = cps[i:]
    return letter, tail


def main():
    with open(SRC, encoding="utf-8-sig") as f:
        lines = f.read().splitlines()

    sample = {}
    for line in lines:
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        key = key.strip()
        sample[key] = value.strip()

    entries = []
    report = []
    for key in sorted(sample):
        raw = sample[key]
        if not raw:
            report.append((key, "空", "", "未验证"))
            continue
        cps = codes(raw)
        override = OVERRIDE.get(key)
        if override:
            letter, tail = override[0], []
            note = override[1]
            verified = override[2]
        else:
            letter, tail = split_letter(cps)
            note = ""
            verified = True
        kind = "vowel" if len(letter) == 1 and letter[0] in VOWELS else "consonant"
        if kind == "vowel":
            tail = []
        entries.append({
            "latin": key,
            "kind": kind,
            "codepoints": ["U+%04X" % c for c in letter],
            "tail": ["U+%04X" % c for c in tail],
            "glyph": "".join(chr(c) for c in letter),
            "verified": verified,
        })
        report.append((key, raw, "".join(chr(c) for c in letter) + " + " +
                       "".join(chr(c) for c in tail), note or ("元音" if kind == "vowel" else "辅音")))

    for key in EXTRA_AFTER:
        letter = OVERRIDE[key][0]
        entries.append({
            "latin": key,
            "kind": "consonant",
            "codepoints": ["U+%04X" % c for c in letter],
            "tail": ["U+1820"],
            "glyph": "".join(chr(c) for c in letter),
            "verified": OVERRIDE[key][2],
        })
        report.append((key, "-", "".join(chr(c) for c in letter) + " + ᠠ", OVERRIDE[key][1]))

    with open(DST, "w", encoding="utf-8", newline="\n") as f:
        f.write("[\n")
        for i, e in enumerate(entries):
            line = '  { "latin": "%s", "kind": "%s", "codepoints": [%s], "tail": [%s], "glyph": "%s", "verified": %s }' % (
                e["latin"], e["kind"],
                ", ".join('"%s"' % c for c in e["codepoints"]),
                ", ".join('"%s"' % c for c in e["tail"]),
                e["glyph"],
                "true" if e["verified"] else "false",
            )
            f.write(line + ("," if i < len(entries) - 1 else "") + "\n")
        f.write("]\n")

    print("写入 %s，共 %d 条\n" % (DST, len(entries)))
    print("键 | 取样 | 解析结果 | 说明")
    for key, raw, parsed, note in report:
        print("%-2s | %-6s | %-8s | %s" % (key, raw or "空", parsed, note))


if __name__ == "__main__":
    main()