# Doubean 0.20.1 · Pixel 10

从 [原作者 0.15.0 正式版提交](https://github.com/Bumblebee202111/doubean-public/commit/c75f02c41f844ade1013eb7ce6bbdee11840ba2e) 提取 Gradle Wrapper、启动图标与 Compose 主题资源，保留原 MIT 许可。主题改用 Expressive 动效，去掉旧系统判断。公开快照缺少可直接使用的认证仓库和部分网络模型，所以本工程重新实现了应用入口、数据读取、界面与账号流程。没有合并 0.16.x 的业务源码。包名和证书指纹用于保持安装身份。

**验证范围**　详见 [检查记录](CHECKS.md)。安装包由 GitHub Actions 构建和签名。实际登录是否成功，以豆瓣个人记录页面为准。

## 版本范围

| 功能 | 实现方式 |
| --- | --- |
| 发现 | 电影、电视剧、图书。按栏目缓存已加载结果和滚动位置，手动刷新失败时保留旧数据 |
| 搜索 | 输入停顿 350 ms 后请求，离开或更改关键词即取消。电影与电视剧共用影视建议，服务端提供明确子类型时才分开过滤 |
| 详情 | 移动端数据优先，先显示简介和资料，另从网页补充评论。详情请求失败保留列表已有信息。海报使用带来源的独立请求 |
| 账号 | 在应用内打开豆瓣 HTTPS 官方登录页，密码、验证方式与短信由豆瓣页面处理。网页标记核验支持已登录、未登录与暂无法判断三个结果 |
| 个人记录 | 影视、图书、豆列、标记和评分由站内网页提供。用户主动打开完整搜索、更多或加载失败时的原页也使用网页 |
| 图像与交互 | 动态取色、系统字体、共享海报、详情返回手势、分类切换和登录确认触觉、双指缩放。仅查看大图时按设备能力请求宽色域，退出时还原 |
| 精简 | 不含音乐、动态、小组、后台轮询、Root 读取、手动导入凭据。外部网页仍由豆瓣控制，可能显示其站内导航 |

本版没有把网页会话转换成原生 App 令牌，不读取登录表单、短信或 Cookie 内容。网页与公开目录使用独立的网络会话。首页、详情和搜索的缓存仅限当前运行期间。未迁移旧版原生账号数据，升级后可能需要重新登录。旧应用数据不会由本工程主动删除。

## 编译

需要 JDK 21、Android SDK Platform 37、Build Tools 37.0.0 及初次下载依赖所需的网络。用 Android Studio 打开包含 settings.gradle.kts 的目录，设置 SDK 路径。命令行也可用 ANDROID_HOME 指向 SDK。

Windows 可以双击 build-debug.cmd 执行测试并构建调试包。终端命令如下。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Linux 或 macOS 在工程根目录执行

```sh
bash gradlew :app:testDebugUnitTest :app:assembleDebug
```

调试产物为 app/build/outputs/apk/debug/app-debug.apk，应用 ID 以 .test 结尾，可与日用版共存。Release 使用 com.github.bumblebee202111.doubean.pixel10 和 versionCode 200001。minSdk 36，targetSdk 37，原生库只允许 arm64-v8a。首次构建本地 release 产物未签名。

包内没有签名密钥、密码、访问令牌或个人数据。构建工作流在 pixel10/0.20 分支推送应用、构建配置或检查代码时或手动触发时运行，不创建 Release。它依赖仓库中已有的四个 SIGNING_* Secrets，按预设证书指纹校验、检查包名和对齐、输出 SHA-256。没有旧签名时，请只测试 .test 版本。

## 登录验证路径

1. 进入「我的」，点击「去登录」。应显示 accounts.douban.com，按官方页面提供的选项完成登录。如出现图形或短信验证，请在原页面操作。
2. 如登录完成后没有自动返回，点击「核验登录」。核验会打开豆瓣电影「我的影视」。程序会多次检查页面导航区的账户菜单、退出或登录入口。显式核验时若导航区缺少标记，会由电影站或读书站同源请求检查 /mine/ 是否成功跳转到个人页。若电影站无法核验，可以点「读书核验」再试。只打开某人的个人资料不能触发成功。验证页、异常请求和冲突结果会保留上次记录。
3. 回到「我的」打开个人记录，核对内容。这里只保存上次核验是否成功的布尔值，不保存账号或密码。关闭应用并重启后，点击「核验登录」检查站点是否保留会话。为避免冷启动初始化 Chromium，本版不在后台自动打开网页。
4. 「清除本机网页登录状态」只清理本应用的 WebView 页面存储和 Cookie，不会注销豆瓣账号。清除后再进个人记录应要求登录。

网页结构、图形验证兼容性及服务可用性仍需真机测试。若遇到验证循环，不要重复请求短信。请只记录页面标题、所在域名、错误提示与操作步骤，勿分享验证码、账号、完整链接或 Cookie。

## 性能采集

进入「我的 → 检查屏幕能力」查看系统报告的刷新率、ARR、宽色域及 HDR 支持。该值为查询瞬间的系统报告，不能代表应用实际帧率。未锁定刷新率或把普通海报转换为 HDR。

附带 [Baseline Profile 采集脚本](tools/collect_profile.py)。仅在启用 USB 调试并连接一台测试机后手动执行。要求 Python 3.11+、adb、JDK 21 和 Android SDK。脚本安装独立 .collect 包，重置的只是采集版的编译记录，不触碰日用版。采集包关闭 R8 和调试，使用测试签名。按提示滚动、搜索、打开详情与长评并返回，无需输入账号。

```sh
python tools/collect_profile.py
```

采集成功且包含本应用类时，脚本才写入 app/src/main/baseline-prof.txt。已有文件不会覆盖。重新构建 Release 后检查 APK 内 assets/dexopt，并对比同一设备采集前后的启动数据。本次没有纳入任何虚构的设备采样。

参考 [Android 官方手动采集说明](https://developer.android.com/topic/performance/baselineprofiles/manually-create-measure)。
