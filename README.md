# Biqiye · ᠪᠢᠴᠢᠶ᠎ᠡ

一款 Android 传统蒙古文输入法，附带从左到右换列的竖排书写页。支持蒙古文、中文拼音和英文，离线运行。当前版本 **v0.9.1.0**，适用于 Android 8.0 及以上。

<p>
  <img src="shots/final900.png" width="32%" alt="蒙古文书写和候选">
  <img src="shots/chinese9.png" width="32%" alt="中文拼音输入">
</p>

## 开始使用

安装后打开 Biqiye，按首页提示在系统设置中启用键盘，再切换至 Biqiye。输入法可以处理你输入的文字，请只安装来源可信的版本。可在设置中查看[隐私政策](PRIVACY.md)。

| 操作 | 效果 |
| --- | --- |
| 轻点分隔，再输入元音 | 在组词内输入 MVS，尚未继续输入时再点一次可取消 |
| 轻点蒙古文候选 | 采用该词原有的 Unicode 字符 |
| 长按空格 | 保留原始输入，中文模式下保留拼音 |
| 左右滑动空格 | 移动光标 |
| 首行按键上滑 | 输入数字 |
| 点击上沿齿轮 | 选择语言、键盘尺寸或字母大小 |
| 设置 → 个人词库 | 导入 UTF-8 TXT 或 JSON 字符串数组，最大 4 MB，最多 5 万词 |

默认使用基于 Noto 的墨锋字体，可在「字体与显示」中关闭。其他应用可能使用不同的字体。中文使用本地词表和拼音切分，长句可能需要逐段选字。示例截图来自 v0.9.0.0。

## 从源码构建

安装 JDK 17 和 Android SDK Platform 36，设置 JAVA_HOME 和 ANDROID_HOME。首次构建需要联网获取 Gradle 和构建依赖。词库与字体已随源码提供。

~~~powershell
.\gradlew.bat :app:checkMappingTable :app:assembleDebug :app:lintRelease
~~~

macOS 或 Linux 使用 ./gradlew。调试包位于 app/build/outputs/apk/debug，包名 com.ren.biqiye.debug，使用本机调试签名，可以和正式版共存。正式包名为 com.ren.biqiye。

### 测试

在独立测试模拟器上运行，避免在含个人数据的设备上运行导入测试。

~~~powershell
.\gradlew.bat :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.ren.biqiye.debug.test/com.ren.biqiye.Check
~~~

### 发布构建

维护者可将环境变量 BIQIYE_SIGNING_FILE 指向仓库外的 Java Properties 文件，包含 storeFile、storePassword、keyAlias、keyPassword 四项。storeFile 使用绝对路径和正斜杠。不要把配置、密钥或备份提交到 Git。Windows 运行 .\build.ps1，缓存完整时可加 -Offline。未配置签名时 Gradle 只能生成未签名的 Release，发布脚本不会归档它。

[更新日志](docs/CHANGELOG.md) · [字体及词库说明](THIRD_PARTY.md) · [源码使用说明](LICENSE.md)
