> **当前状态：v0.4.2.5。** 本文档写于 v0.1.1.1，保留作为最初的工程约定（键位表规范、版本号规则、启用步骤依然有效）。
> 后续的候选词、词库、自造字体的来龙去脉见 [`docs/CHANGELOG.md`](docs/CHANGELOG.md)；
> **当前卡住的问题（字形/字体）见 [`docs/字体问题-接手说明.md`](docs/字体问题-接手说明.md)**，那份文件是给接手排查的人看的。

# Biqiye 蒙古文输入法 v0.1.1.1

一个能在真机启用、并把拉丁转写经映射表上屏为 Unicode 蒙古文的 Android 输入法。
**本版只做这一件事。** 映射表目前是空的（全部 `verified: false`），所以现在按键只会进缓冲、不上屏 —— 这是交接说明要求的初始状态，不是 bug。

- 包名：`com.ren.biqiye`　minSdk 26　targetSdk 36　Kotlin
- 版本：`v0.1.1.1`，versionCode `21`（规则见下文「版本号」）
- 键盘：`InputMethodService` 内的自绘 View（不是 Activity，无 Compose）
- 字体：内置 Noto Sans Mongolian Regular（SIL OFL 1.1）
- 本版不做：竖排渲染、候选词、词库、图片导出、主题皮肤、语音、手写

## 目录

```
biqiye/
├─ app/src/main/
│  ├─ assets/translit.json                       映射表（唯一数据来源，当前为空表）
│  ├─ assets/fonts/NotoSansMongolian-Regular.ttf 内置字体 375,600 字节
│  ├─ java/com/ren/biqiye/
│  │  ├─ MainActivity.kt        设置页：三步启用 + 国产 ROM 说明 + 本机试打
│  │  ├─ SelfCheckActivity.kt   自检页：内置字体验渲染 + 逐码位字形覆盖
│  │  └─ ime/
│  │     ├─ BiqiyeImeService.kt InputMethodService：buffer → 查表 → commitText
│  │     ├─ KeyboardView.kt     26 键自绘键盘，长按出 ö ü š č ǰ
│  │     └─ TranslitTable.kt    translit.json 解析 + 最长后缀匹配
│  ├─ res/xml/method.xml        输入法声明（subtype mn）
│  └─ res/layout/               ime_keyboard / activity_main / activity_self_check
├─ docs/mapping-sources.md      键位映射公开数据源调研（GitHub / Keyman / Gitee）
├─ LICENSE-NotoSansMongolian-OFL.txt   SIL OFL 1.1 原文
├─ debug.keystore               与白驹（diary）同一把签名
└─ build.ps1                    编译并归档 debug APK 到 release/
```

## 编译 / 安装

```powershell
$env:JAVA_HOME = 'D:\AndroidDev\jdk\jdk-17.0.21.1+2'
cd D:\AndroidDev\biqiye
.\gradlew.bat :app:assembleDebug --offline
# 产物：app\build\outputs\apk\debug\app-debug.apk
# 或：.\build.ps1  → 归档成 release\Biqiye-v0.1.1.1.apk
```

装到手机（USB 调试已连上）：

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Gradle 8.11.1 / AGP 8.10.1 / Kotlin 2.1.0，仓库与签名配置照抄 `D:\AndroidDev\diary`（白驹）。

## 三步启用

1. 设置 → 系统 → 语言与输入法 → 输入法 → 勾选「Biqiye 蒙古文输入法」
2. 同一页 → 当前输入法 → 选择「Biqiye 蒙古文输入法」
3. 在任意输入框点出键盘，底部切换键选「Biqiye」

设置页里两个按钮可以直接跳到系统输入法设置和切换到输入法选择器。

国产 ROM 路径（设置页也有同一份说明）：

- 小米 / 红米（HyperOS、MIUI）：设置 → 更多设置 → 输入法 → 管理输入法
- 华为 / 荣耀（EMUI、MagicOS）：设置 → 系统和更新 → 语言和输入法 → 输入法
- OPPO / 一加（ColorOS）：设置 → 系统设置 → 键盘与输入法 → 管理输入法
- vivo（OriginOS）：设置 → 系统管理 → 输入法
- 魅族（Flyme）：设置 → 辅助功能 → 输入法
- 底部切换键被系统隐藏时：长按空格，或点导航栏最右的键盘图标

命令行启用（调试用）：

```powershell
adb shell ime enable com.ren.biqiye/.ime.BiqiyeImeService
adb shell ime set    com.ren.biqiye/.ime.BiqiyeImeService
```

## 映射表怎么补

唯一数据来源是 `app/src/main/assets/translit.json`。代码里**没有**任何内置蒙古文，也不会为了演示临时硬编码。

一条记录：

```json
{ "latin": "o", "codepoints": ["U+1823"], "glyph": "ᠣ", "verified": true }
```

| 字段 | 含义 |
|---|---|
| `latin` | 拉丁键位。单字符即普通键；多字符也可以（如 `"ng"`），解析时按**最长后缀**匹配 |
| `codepoints` | 上屏用的码位，`U+1820` / `0x1820` / `1820` 三种写法都行，可以多码位组合 |
| `glyph` | 该行的可读字形，仅作人工核对用，不参与上屏 |
| `verified` | 只有 `true` **且** `codepoints` 非空才会上屏 |

行为约定：

- `verified: false` 的键在键面下方显示 `─` 占位（拉丁字母保留，否则没法打字），按下只进 buffer，**不上屏**
- 缓冲内容实时显示在键盘顶部（`缓冲：mongol`）
- 没有映射项的字母，键盘照常显示拉丁字母，按下同样只进 buffer
- `codepoints` 为空 = 未填，永远不上屏
- **Release 构建会被拦住**：`assembleRelease` / `bundleRelease` 之前跑 `checkMappingTable`，只要还有 `verified: false` 或 `codepoints` 为空的项就直接 `BUILD FAILED` 并列出是哪几个键。这是「未验证项不得出现在 Release 包」的落地方式

补全步骤：

1. 拿到经过核实的键位→码位数据（候选来源见 [docs/mapping-sources.md](docs/mapping-sources.md)，其中列出 Keyman `basic_kbdmonmo`、npm `written-mongol-keyboard` 等公开表的差异与局限）
2. 填进 `translit.json`，先保持 `verified: false`
3. 真机逐字核对，通过后改 `verified: true`
4. 自检页确认字形覆盖，`adb logcat -s BiqiyeIme` 可以看到每一次 `char=` 与 `commit` 的码位
5. 全部验证完再出 Release 包

## 版本号

`v大.功能.bug.UI`，versionCode = **大×100 + 功能×10 + bug×10 + UI**（把交接文档里漏掉的 UI 位也算进去，这样才和白驹实际在用的序列对得上）：

| 白驹实际 | versionCode | 公式 |
|---|---|---|
| v1.7.0.9 | 179 | 100+70+0+9 |
| v1.7.1.8 | 188 | 100+70+10+8 |
| v1.7.2.4 | 194 | 100+70+20+4 |
| **本工程 v0.1.1.1** | **21** | 0+10+10+1 |

起始版本 `v0.1.1.1`，之后依次递增。注意白驹 1.8.x 段的 versionCode 是手工跳增的（v1.8.5.0 = 210、v1.8.6.9 = 225），已偏离公式，不是另一套算法。

## 字体与许可

- 文件：`app/src/main/assets/fonts/NotoSansMongolian-Regular.ttf`（375,600 字节，family = Noto Sans Mongolian，v24）
- 许可：SIL Open Font License 1.1，原文在仓库根目录 `LICENSE-NotoSansMongolian-OFL.txt`，版权行：`Copyright 2022 The Noto Project Authors (https://github.com/notofonts/mongolian)`
- 用途：自检页用 `Typeface.createFromAsset` 加载内置字体验渲染，不依赖系统字体
- 已核验：`fontTools` 读到 cmap 含 U+1800–U+18AF 全段蒙古文码位；自检页对样例逐码位 `Paint.hasGlyph` 全部返回「有字形」

## 本机实测记录（2026-12-15）

设备：HUAWEI ABR-AL80，Android 15（API 35），1080×2280，density 420。本机没有可用的 AVD / emulator 镜像（`sdk\emulator` 未安装），因此装在真机上验证。

- 安装 + `ime enable` / `ime set` 成功，系统输入法列表里能看到 Biqiye
- 键盘弹出正常，26 键 + 退格 / 空格 / 回车齐全，未验证的键显示 `─`：`shots/01-keyboard.png`
- 依次点 `m o n g o l`，缓冲条显示 `缓冲：mongol`，输入框仍为空（映射未填，按设计不上屏）：`shots/02-mongol-buffer.png`
- 连续 20 次按键（`mongolmongolmongolmo`），logcat 20 行 `char=` 全部按序到达，缓冲 20 字无丢失，进程存活、`logcat -b crash` 为空：`shots/03-twenty-keys.png`
- 长按 `o` → `ö`、长按 `s` → `š` 正常入缓冲；退格删缓冲、空缓冲时发 `KEYCODE_DEL`；空格 / 回车发对应键事件
- 自检页：字体加载成功（375,600 字节），样例连写渲染，6 个码位全部「有字形」：`shots/04-self-check.png`

## 验收对照

| # | 验收项 | 状态 |
|---|---|---|
| 1 | 真机安装、系统设置里启用并切换为默认键盘 | **通过**（真机 ABR-AL80 / Android 15 实测） |
| 2 | 微信输入框输入 `mongol` 上屏 `ᠮᠣᠩᠭᠣᠯ`，字形连写 | **阻塞**：`translit.json` 没有真实映射，代码按约束不会自造。补表后才会 commitText |
| 3 | 连续 20 次按键不崩、不丢字 | **通过**（logcat 20/20，缓冲 20 字，无崩溃） |
| 4 | 三张截图自证 | 键盘界面 `shots/01-keyboard.png`、自检页 `shots/04-self-check.png` 已有；微信上屏截图**做不出来**，以 `shots/02-mongol-buffer.png`（缓冲状态）与 `shots/03-twenty-keys.png`（20 键）替代 |

第 2 条卡在两件事上，都写清楚：

1. **映射缺失**：`translit.json` 全部 `verified: false`，按键只进缓冲。要过验收必须由你提供核实过的键位→码位数据。调研里两份公开表的差异见 `docs/mapping-sources.md`——尤其注意验收串 `mongol → ᠮᠣᠩᠭᠣᠯ` 需要 `n` 在该位置取 `U+1829 ᠩ`，单字母静态表给的是 `U+1828 ᠨ`，这一点必须由你定。
2. **接收方字体**：这台华为机的**系统字体没有蒙古文字形**（自检页「系统侧提示」实测）。`commitText` 只负责送码位，微信显示成什么样取决于系统/微信自带字体。所以在当前这台机器上，即使映射补全，微信里大概率也是方框。要真正"微信里看到连写蒙古文"，还需要系统侧有蒙古文字体，或微信自带该字体 —— 这不在输入法可控范围内。

## 下一步（v0.2 起再说）

- 补 `translit.json`（需要你给数据）
- 若确认需要 `ᠨ→ᠩ` 这类位置规则，`latin` 支持多字符 key 的能力已经在代码里了，可以直接加 `"ng"` 条目，但要先确认规则
- 竖排渲染、候选词、词库等按交接说明留到后续版本
