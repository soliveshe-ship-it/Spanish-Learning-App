# 西语记忆助手 Android 1.4

这是可构建的 Android 工程源码，**不是已编译 APK**。内置原本地 HTML 学习页面、词库、例句和新词储备。采用 Android 原生 TextToSpeech，优先本地拉美语音，支持正常和慢速朗读，不生成语音文件；应用本身不申请网络权限。语音引擎由手机提供，可能需要安装语音包。

## 构建方法

### Android Studio
1. 解压后用 Android Studio 打开含 `settings.gradle` 的根目录。
2. 安装 Android SDK Platform 35、Build Tools 35.0.0，使用 JDK 17，等待 Gradle 同步。
3. 选择 Build > Build Bundle(s) / APK(s) > Build APK(s)（不同版本菜单文字略异），或运行 `gradle :app:assembleDebug`（Gradle 8.9）。
4. 安装 `app/build/outputs/apk/debug/app-debug.apk`。

### GitHub Actions（无需在电脑安装 Android SDK）
1. 创建一个私有 GitHub 仓库，将本工程的全部内容（包括 `.github/workflows/build-apk.yml`）上传到仓库根目录。不要公开私人词库。
2. 打开 Actions > Build Android APK > Run workflow。成功后，在该次运行的 Artifacts 下载 SpanishLearning-APK，解压得到 app-debug.apk。
3. 将 APK 发到安卓手机。允许来自该文件管理器的安装权限后即可安装。

## 使用
- 顶部新增「默认」「检测」：默认隐藏清单中文，检测只显示中文释义，例句不自动展开；切换及刷新不改变学习记录，例句弹窗仍显示双语和朗读。每次启动默认隐藏中文。
- 原地刷新 18 个旧词、2 个新词和 3 个短句；词库储备不足时自动减少数量，不重复已掌握词。
- 点击记忆按钮即在应用内保存。例句窗口可调用安卓语音。备份及导入使用系统文件选择器；同步指令可复制给 ChatGPT。
- 调试 APK 的签名来自构建机器；若以后用不同机器的调试签名安装更新，需要先导出备份，卸载旧版再安装。长期使用建议采用固定私有发布签名。
- 当前工程尚未在安卓 SDK 中完成编译或手机安装测试；请以实际构建和运行结果为准。

V1.4：新增三种学习场景；默认自动按待记词数切换（≤50：15新5旧；51–100：10新10旧；>100：2新18旧）。手动选择可关闭自动切换，设置下轮生效。
