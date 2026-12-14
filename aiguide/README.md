# 学习通 AI 学习助手 v2.0（Android）

面向超星学习通课程学习的辅助工具。当前采用“用户主动截屏/选图 → 中文 OCR → AI 讲解”的方式；不读取学习通后台画面，不自动点击选项、切换题目或提交作答。

## v2.0 功能
- 中文 OCR：从用户主动选择的截图中识别题干、选项、中文和常见数字内容。
- AI 讲解：支持 DeepSeek、OpenAI 及兼容 Chat Completions 的 HTTPS 接口。
- 学习场景：课程内容理解、章节练习与知识点巩固、考后复盘与错题解析。
- 音量 +：在本应用前台时开始/继续分析当前题目。
- 音量 -：暂停当前请求。
- 不自动切题、不自动点击、不自动提交或交卷。
- 填空参考内容可复制，或放入本应用自己的练习输入框编辑；不会向学习通注入键盘输入。
- 本地保存最近 100 条分析记录。

## 学习通使用方式
1. 在学习通课程页面或已完成的练习复盘页面中，按系统方式自行截图。
2. 打开本应用，选择“选择截图 OCR”。
3. 检查 OCR 文字是否完整，必要时手动修正。
4. 选择学习场景，点击“提交 AI 分析”。
5. 阅读知识点、思路和解析。若切换了截图，重新选择新图片即可。

本应用不提供正在进行的计分考试代答，不绕过监考或平台权限，也不在后台隐蔽操作学习通。

## API 设置
- DeepSeek 默认地址：`https://api.deepseek.com/chat/completions`
- OpenAI 默认地址：`https://api.openai.com/v1/chat/completions`
- 也可使用其他兼容 Chat Completions 的 HTTPS 接口。
- API Key 只保留在当前运行内存，不写入本地偏好设置；关闭应用后需重新输入。请勿将密钥提交到 GitHub。

## 本地编译
1. 使用 Android Studio 打开项目根目录（包含 `settings.gradle.kts` 的目录）。
2. 安装 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。
3. 执行 `gradle assembleDebug`，或在 Android Studio 选择 Build → Build APK(s)。
4. APK 输出路径：`app/build/outputs/apk/debug/app-debug.apk`。

## 手机云端编译（GitHub Actions）
1. 在 GitHub 新建仓库，将本目录中的所有文件上传到仓库根目录。
2. 打开仓库的 Actions 页面，选择 `Build 学习通 AI 学习助手 APK`。
3. 点击 `Run workflow`，等待构建完成。
4. 在运行记录的 Artifacts 中下载 `StudyAssistant-debug-apk`，解压后安装 `app-debug.apk`。

## 权限与隐私
应用仅请求网络权限；截图由用户通过 Android 系统图片选择器主动提供。没有屏幕录制、无障碍服务或后台读取其他应用内容的能力。AI 请求会把用户提交的题目文字发送到所配置的 AI 服务商，请勿上传个人信息或敏感内容。
