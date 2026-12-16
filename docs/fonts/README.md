# BiqiyeSans 字体从哪里来

`app/src/main/assets/fonts/BiqiyeSans-Regular.ttf` 不是下载的第三方字体，是**用脚本从 Noto 改出来的**，改法全部可复现。

## 为什么改

Noto Sans Mongolian 的 γ 收尾形（`u182D.medV3`、`u182D.fin`、`u182D.finV1`）不带那两个点。
写 `ᠪᠠᠭ᠎ᠠ`（小）的时候，纸面和 Word 里 γ 的收尾是「З + 两点」，Noto 只能画成一个不带点的钩。
编码完全一样，差在字形——所以只能动字体，不能动输入法。

## 改了什么

| 项 | 值 |
| --- | --- |
| 源字体 | `assets/fonts/NotoSansMongolian-Regular.ttf`（Noto Sans Mongolian 2.001，OFL 1.1） |
| 补点的字形 | `u182D.medV3`、`u182D.finV1`，以及 `u182D.fin`（它原本是 `u182C.fin` 的复合引用，先分解成独立轮廓，否则会连 ᠬ 的收尾一起改） |
| 点的来源 | 同一字体内部的 `u182D.med`（现成两个 7 点小方块）——不涉及任何外部字体 |
| 位置 | 点组水平居中、纵向 `DY = -140`，点间距 = 中档（两中心距 245） |
| 名称 | 家族名改成 `Biqiye Sans`，版权行保留 Google，追加 Biqiye 修改说明 |

## 怎么重建

```powershell
cd D:\AndroidDev\biqiye
python tools\make_biqiye_font.py 1 app\src\main\assets\fonts\BiqiyeSans-Regular.ttf -140
```

参数：第一个是点间距档位（0 紧 200 / 1 中 245 / 2 松 290），第二个是输出路径，第三个是纵向位移。
嫌点离笔画太近就调大负值（-160、-180），太远就调小（-120）。

## 授权

原版 Noto Sans Mongolian 是 SIL Open Font License 1.1，允许修改与再分发；条件是不用原名字、保留版权与许可声明、衍生版本继续用 OFL。
本目录的 `OFL.txt` 就是随包分发的许可文本，**发布 APK 或推仓库时必须一起带上**。

以前的 `OnonSoninSans.ttf` 是系统里装的商业字体（`All Rights Reserved`），已从 assets 移除，不能随开源包分发。