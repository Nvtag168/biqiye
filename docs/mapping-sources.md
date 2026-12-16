# 蒙古文键位 → 码位 数据来源调研（translit.json 候选源）

调研时间：2026-12-15。只做记录，**没有**把任何未经核实的映射写进 `app/src/main/assets/translit.json`。

## 一句话结论

公开可用的只有两份完整"按键 → U+码位"数据：Keyman 的 `basic_kbdmonmo`（SIL，MIT，`.kmn` 明文）和 npm 包 `written-mongol-keyboard` 的 README 表。两份都**不能原样满足**"26 键西文键位 → `mongol` = `ᠮᠣᠩᠭᠣᠯ`"：前者是蒙古文专用键位（O/W/U/V 键位互换），后者需要 `ᠨ→ᠩ` 的位置归一。要落地必须先确认键位方案与是否允许上下文规则，这不是 v0.1 单字母表能覆盖的。

## 1. Keyman `basic_kbdmonmo` — Mongolian (Mongolian Script) Basic

- 仓库：<https://github.com/keymanapp/keyboards/tree/master/release/basic/basic_kbdmonmo>
- 发布页：<https://keyman.com/keyboards/basic_kbdmonmo>
- 版本 1.1；keyman.com 页面记录「Last Updated 2019-11-18」。仓库本身仍在活跃维护，但本机网络无法直连 GitHub，**未能核对这个目录的最后提交时间**。
- 许可证 MIT，`(c) 2009-2019 SIL International`。由 Windows 键盘 `KBDMONMO.DLL`（keyboard ID 00000850）于 2019-08-05 自动导入生成。
- 是否公开键位→码位映射：**是**，`source/basic_kbdmonmo.kmn` 全量明文，含 Caps/Shift 变体。
- 是否与「26 键西文键位」一致：**否，差得很远**。实测摘录：

  | 按键 | 输出 | 按键 | 输出 |
  |---|---|---|---|
  | A | U+1820 ᠠ | O | U+1825 ᠥ |
  | E | U+1821 ᠡ | W | U+1823 ᠣ |
  | I | U+1822 ᠢ | U | U+1826 ᠦ |
  | O | U+1825 ᠥ | V | U+1824 ᠤ |
  | N | U+1828 ᠨ（Shift N → U+1829 ᠩ） | H | U+182C ᠬ |
  | G | U+182D ᠭ | C | U+183C ᠼ |
  | M | U+182E ᠮ | L | U+182F ᠯ |

  照这个键位逐键敲 `mongol` 得到的是 `ᠮᠥᠨᠭᠥᠯ`，不是交接文档要求的 `ᠮᠣᠩᠭᠣᠯ`。
- 平台：Windows / macOS / Linux / Web / iOS / Android（Keyman for Android 装 `.kmp` 即可用）。

## 2. Keyman `basic_kbdmonst` — Traditional Mongolian (Standard) Basic

- 仓库：<https://github.com/keymanapp/keyboards/tree/master/release/basic/basic_kbdmonst>
- 发布页：<https://keyman.com/keyboards/basic_kbdmonst>
- 版本 1.0；页面记录「Last Updated 2018-11-09」；MIT。
- 映射公开：同格式（`.kmn`），但本次抓取该文件正文返回空，**未取到具体键位**，不做评价。

## 3. Keyman `mjh_todo` — 卫拉特 / 托忒文风格（Greg Eck）

- 仓库：<https://github.com/keymanapp/keyboards/tree/master/experimental/mjh/mjh_todo>
- 发布页：<https://keyman.com/keyboards/mjh_todo>
- 版本 1.0.2；页面记录「Last Updated 2025-03-31」；MIT；状态标注 **Experimental**；最低 Keyman 14。
- 映射公开：`.kmn` 形式的按键→码位，但它面向 Todo/Oirat 书写风格，与"传统蒙古文 26 键"不是同一套体系。

## 4. npm `written-mongol-keyboard` v1.3.5（sura0111）

- 仓库：<https://github.com/sura0111/writtenMongolianKeyboard>
- 包页：<https://www.npmjs.com/package/written-mongol-keyboard>
- MIT；最后发布约 6 年前（按包页「6 years ago」推断，约 2019–2020），**未核对仓库最后提交时间**。
- 映射公开：**是，README 里直接是完整表**，拉丁字母 → 蒙古文码位，另有 Shift 变体（`shiftn` → `ᠩ` U+1829、`shifto` → `ᠥ`、`shiftu` → `ᠦ`、`shiftc` → `ᠼ`、`shiftz` → `ᠽ` 等）。
- 与「26 键西文键位」一致：**基本一致**（`a`→`ᠠ`、`b`→`ᠪ`、…、`z`→`ᠵ`，纯字母一一对应；`w`→`᠎᠊` 这类特殊值需要注意）。
- 缺口：单字母静态表，不做位置/形态归一。按表敲 `mongol` 得 `ᠮᠣᠨᠭᠣᠯ`（`n` 恒为 U+1828 ᠨ），而验收要求 `ᠮᠣᠩᠭᠣᠯ`（该位置应为 U+1829 ᠩ）。也就是说，即使照抄这张表，验收第 2 条仍然过不了。

## 5. Gitee `openkylin/fcitx-aoyun`（奥云蒙古文输入法）

- 仓库：<https://gitee.com/openkylin/fcitx-aoyun>
- 本次浅克隆 HEAD：`a4ca39b`，2023-08-01，提交信息 `add OyunUI`。
- 形态：Linux/fcitx 插件（C++），不是 Android 输入法；Android 版无开源。
- 映射公开：**没有独立的"按键→码位"表**。`data/dict.oyun` 是约 12 MB 的**词库**，`data/gbks2t.tab` 是中文简繁对照表，转换规则写在 `src/` 的 C++ 里且强依赖词库。属于"词库+规则"型，与 v0.1「不做词库」的边界冲突，也不符合 26 键西文键位的单字母查表模型。

## 6. 闭源 / 商业（仅供了解，取不到映射）

- ALMAS 传统蒙古文输入法（MongolFont）：<http://mongolfont.com/cn/android/index.html>，闭源。
- Onon 输入法：<https://ime.onon.cn/zh-CN/download>，页面标注 Android 版「研发中」。
- 奥云蒙古文输入法 Android 公测版（内蒙古大学 / 奥云，2019-08 起）：闭源，下载入口在 ime.nmgoyun.com。

## 调研限制（如实记录）

- 本机直连 github.com / raw.githubusercontent.com / fonts.gstatic.com 均超时或被重置，GitHub 仓库页面只能通过抓取代理拿到部分内容，**所有"最后提交时间"都没能直接核对**，上文的日期均来自 keyman.com / npm 的包更新时间。
- 未找到可确认的「Android 开源蒙古文 InputMethodService 工程」；搜索结果里指向 Android 端的都是闭源商业输入法。

## 给 translit.json 的建议

1. 先定键位：走 Keyman `basic_kbdmonmo` 的蒙古文专用键位，还是走西文 26 键（`written-mongol-keyboard` 那种）？两者互相冲突，必须二选一。
2. 若坚持西文 26 键 + 验收串 `mongol → ᠮᠣᠩᠭᠣᠯ`，单字母表不够，需要位置相关规则（`n` 在 `g` 前取 ᠩ）。这属于映射表格式扩展，需要先确认 `translit.json` 是否允许 `latin` 为多字符（当前代码已支持最长后缀匹配，多字符 key 可以直接放进去，但**内容必须由用户提供**）。
3. 任何来源抄进 `translit.json` 之前，`verified` 保持 `false`，并在真机上按验收串逐字核对后再置 `true`；Release 构建会被 `checkMappingTable` 任务拦住，不会把未验证项打出去。

## 2026-12-15 更新：键位源已确定，改为"复刻桌面键位"

上面所有调研都被真机取样取代了。用户在自己的 Windows 电脑上用日常输入法（蒙科立 9.0.0.6 已装）逐键敲了一遍取样表 `docs/keymap-sample.txt`，得到的就是实际键位。结论：

- 这套键位**不是拉丁转写**，是字母键盘：`c=ᠣ`、`v=ᠤ`、`o=ᠥ`、`u=ᠦ`、`k=ᠺ`、`q=ᠴ`、`x=ᠱ`，一个键对一个蒙古文字母。拉丁字母只是键位编号，**不代表读音**。
- 取样里每个辅音键后面都带了一个 `ᠠ`（`b=ᠪᠠ`、`d=ᠳ᠋ᠠ`），那是桌面 IME 的"默认元音占位符"，不是字母本体。所以 v0.2 只取整串的第一个字母（`d` 保留 FVS1，因为它属于字形整形），不补占位元音——补了会让词尾辅音多出一个 `ᠠ`。
- `ᠩ`（U+1829）在 26 键里没有，挂在 `n` 长按。
- `l` 取样得到 `ᠢ`，按手误处理，填 `ᠯ`（U+182F），标了"待真机确认"。

映射由 `docs/tools/gen_translit.py` 从取样表生成，`docs/tools/check_keymap.py` 负责模拟敲键自检（`m c N g c l → ᠮᠣᠩᠭᠣᠯ` 等一组验收串）。
