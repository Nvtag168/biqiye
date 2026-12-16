# 第三方资源

| 资源 | 来源和处理 | 许可说明 |
| --- | --- | --- |
| Noto Sans Mongolian 3.103 | [Noto Project](https://github.com/notofonts/mongolian)，保留原始字体及元数据 | [SIL OFL 1.1](app/src/main/assets/OFL.txt) |
| Biqiye Brush 1.0 与键面轮廓 | 从上述字体派生，修改笔锋及键面比例，保留原字体的连写表。脚本 tools/build_brush.py 依赖 fonttools 和 uharfbuzz | [SIL OFL 1.1](app/src/main/assets/OFL.txt) |
| words.json | [sura0111 的 written-mongol-keyboard 1.3.5](https://www.npmjs.com/package/written-mongol-keyboard/v/1.3.5)，整理为 27,609 条。已对照该版本发行包的 dist/index.js | [软件包声明的 MIT 与署名](app/src/main/assets/mn-license.txt)。未找到单独的词表授权声明，公开再分发前应向来源方核实 |
| zh.txt | [jieba 0.42.1](https://github.com/fxsjy/jieba) 词频和 [pypinyin 0.53.0](https://github.com/mozillazg/python-pinyin) 读音，由 tools/build_zh.py 构建 | [两项 MIT 声明](app/src/main/assets/zh-license.txt) |
| 构建工具 | [Gradle Wrapper](https://github.com/gradle/gradle) | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |

应用设置中的「字体与词库许可」提供随安装包分发的许可文本。上游各自的许可不代表 Biqiye 全部源码的许可。
