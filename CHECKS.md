# 豆浆发布检查

每个版本（含修复版）交付前进行三轮自审，再由指定账号在 Antigravity 使用 Gemini Neon 极高（Extra High）复核最终候选。历史记录仅适用于对应提交。

- 提交前准备相对上一发布版的源码差异、必要的上下文、测试结果与已知限制。排除签名材料、凭据、Cookie 和真实账号数据。
- 记录版本号、受审提交、实际使用的模型及配置、审核结论和问题处理结果。重点核对登录验证、个人记录隔离、标记与评分、界面回归和覆盖升级。
- 无法接入 Gemini 或无法确认指定配置时，标记为「未提交」，并准备可交给 Gemini 的审核包。已发送但未收到结论时标记为「待反馈」。自查、构建成功和自动化测试不能替代 Gemini 的审核结论。

## 0.99.8 个人试用验证

[签名提交 be743eb](https://github.com/treedlly-coder/doubean-pixel10/commit/be743eb1e5d9cfe97cea66a847356a2b97937157) 由 [Actions 52929337774](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52929337774) 构建。版本代码 990008，产物 18315700527。APK 共 3,789,028 字节，ZIP 内的 APK 与单独交付件逐字节一致。

- **第一轮**　[功能构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927063870)通过 151 项单元测试、94 项离线检查、14 项页面标记和 7 项会话跳转检查，浅色、深色各通过 36 项对比度检查。[浏览器](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927063958)和 [Android WebView](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927063824)均以模拟内容复核。首轮测试曾遗漏推荐候选所需的封面，已补齐测试数据。
- **第二轮**　[Android 16 界面](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927063971)通过 222 个检查点。「最新＋差评」横竖屏两次切换后仍保留，长评重开可回到原段落。888 人评价的样本在门槛为 1000 人时排除、500 人时显示。测试脚本重开筛选后先滑动到对应选项。模拟保存后核对收到 403，重开后仅查记录，合计只写入一次。[Android 17 屏幕测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927064219)通过 67 个检查点。自动补充与手动补试均不被重复刷新取消。另查验[详情与评论](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927064243)、[底栏与导航](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927063892)。[30 次独立冷启动](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927063961)均在 1080 × 2424、420 dpi 模拟器上首次点击即打开分类筛选，尚未确认此前偶发漏点的根因。
- **第三轮**　[Android 17 采样](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52927063859)从 27,691 条记录中筛出 412 条规则，覆盖 26 类和 386 个方法。第一次采样时出现一次发送返回键后仍停在全屏海报，原提交重跑通过。[15 次独立大图返回](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52928338893)均一次返回到详情。该项为模拟器验证，首次失败原因未确定。与功能构建对比，最终签名包的 DEX、清单、资源和账号脚本一致。两包核验原证书。[Android 16 与 17 断网模拟器](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52930228695)实测从 0.99.5 覆盖升级到 0.99.8。壁纸取色偏好保留，ART 配置安装与 speed-profile 编译通过。

APK SHA-256 为 `dc9805c13956cb48a4aa7253baf8be6906280d1df54d493ec96ac154a256c446`。ZIP SHA-256 为 `2ef40964bc20e7132810224b0076d09ccc36538396166e998c5fac0bad837422`。

**外审通过**　核实与 0.99.5 为同一 Gemini 账号，选用 Neon 高。五份文本的末尾标记、五张模拟器截图、受审提交、版本代码和两份文件摘要均已对照。外审依据代码差异、关键上下文、截图和测试记录，没有独立运行 APK。P0 与 P1 均为零，无交付前必改项。同意机主在 Pixel 10、Android 17 上从 0.99.5 原签名覆盖安装试用。未公开发布。

### 非阻断观察与复核范围

- 刚打开大图就快速返回仍需真机观察。补测的 15 次界面均正确返回，窗口焦点诊断字段为空，无法据此确定首次异常原因。
- 审核材料未附未改动的标记脚本全文。对外审提出的断网及超时错误码疑问，随后从受审 APK 提取原脚本做了 6 项离线模拟。写入断网、写入 502、回读网络错误或中断都得到 unconfirmed，写入与回读 403 分别得到 write-denied 和 check-denied。每例仅模拟一次写入。Kotlin 的提交超时映射为 write-timeout，和 unconfirmed 均保留待核对状态。模拟不能覆盖所有真实网络故障。
- 人数等横向选项位于边缘且仅部分可见时，可能需手动滑动至完整显示。搜索结果缺少评分时，即使有评价人数也不单独展示。
- 已登录升级、真实豆瓣写入与回读、真机高刷、触感、功耗、任意壁纸取色与冷启动首次点击仍待个人试用验证。

## 0.99.5 个人试用验证

[签名提交 d12ee6e](https://github.com/treedlly-coder/doubean-pixel10/commit/d12ee6e79752cda5104554c958ff390dfd38e6b1) 由 [Actions 52920765209](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52920765209) 构建。版本代码 990005，产物 18312510204。APK 共 3,772,644 字节，比 0.99.0 增加 16 KiB。ZIP 内的 APK 与单独交付件逐字节一致。

- **第一轮**　132 项单元测试、94 项离线检查、14 项标记和 7 项会话跳转检查通过。浅色与深色各 36 项对比度检查通过。[浏览器](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919632965)和 [Android WebView](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919633054)使用模拟资料复核账号与评分路径。标记和账号脚本与原签名包相同。
- **第二轮**　[Android 16 界面](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919633166)通过 205 个检查点，含首页 62.5 万人、分类探索 888 人、横屏与两倍字号。[Android 17 屏幕测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919632980)通过 73 个检查点。手动补试期间重复点击未取消原请求。1080 × 2424、420 dpi 下两次冷启动均在首次点击时打开分类筛选。上版偶发问题的根因尚未确定。[详情与评论](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919633035)通过 66 个检查点，模拟验证先读短评、长评再补充、前后台恢复、403 与延迟 429。另查验[底栏和加载期间导航](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919633053)。
- **第三轮**　[Android 17 采样](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919633028)从 27,973 条记录中筛出 367 条规则，覆盖 25 类和 342 个方法。与[功能测试提交 f9e9dca 的签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52919633117)逐项比对，DEX、清单和资源一致，仅 ART 配置、版本控制和签名元数据变化。两版均按原证书核验。[Android 16、17 断网模拟器](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52921623965)从 0.99.0 原签名包升级成功。壁纸取色开关保留，配置安装和 speed-profile 编译通过。

APK SHA-256 为 `c6c9e0a369d7444fa613516e0c789c415646886757dad628b9949de4bc0741f9`。ZIP SHA-256 为 `4b7a96e6e0d0d04e476c0df762d7b28d779a0ad98f145e0e23c470f424c7f71a`。

**外审通过**　沿用 0.99.0 的 Gemini 账号，使用 Neon 高。审核对照五份文本、五张模拟器截图、文件末尾标记、候选提交、版本代码、APK 和 ZIP 摘要，未独立运行 APK。P0、P1 和交付前必改项均为零。同意机主在 Pixel 10、Android 17 上从 0.99.0 原签名覆盖安装试用。未公开发布。

### 四项非阻断观察与验证范围

- 旋转屏幕后可能回到热门短评并重置星级筛选。已验证前后台重进和公开评分资料的短时复用，尚未实测评论子筛选在旋转后的保留。
- 当天首次自动补充推荐来源时，手动刷新仍可能打断补充，保留主列表。已通过测试的防重复刷新保护范围为手动补试期间。
- 固定 A 配色通过对比度检查。跟随壁纸取色时，图书卡文字与不同底色的对比度仍需在多种壁纸下确认。
- 冷启动筛选首次点击两次均通过，样本较少，继续观察偶发漏点。

尚未在 Pixel 10 真机验证高刷、功耗、振感、豆瓣联网评论时延、已登录升级和实际评分写入。

## 0.99.0 个人试用验证

[签名候选 890064c](https://github.com/treedlly-coder/doubean-pixel10/commit/890064cf116f25b564fa19de2fedbfe82ae94d38) 由 [Actions 52892595151](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52892595151) 构建。版本代码 990000，产物 18301130043。APK 共 3,756,260 字节，与 ZIP 内的 APK 逐字节一致。

- **第一轮**　123 个 JVM 测试、94 项离线检查、14 项标记检查和 7 项会话跳转检查通过。[浏览器模拟](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52890481047)和 [Android WebView](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52890480913) 验证了模拟登录及评分路径。按依赖要求使用 37.1 编译，最低和目标 API 仍为 36 和 37。
- **第二轮**　[Android 16 界面回归](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52890480901)通过 203 个检查点，覆盖大字、横屏和筛选。[Android 17 专项](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52890622398)通过 67 个检查点，验证空结果重新计时、成功刷新后清除翻页错误、跨日弱网后仅手动补试一次。早期测试中右端滑块拖动曾误触返回。限定手势排除区域后，同一轨迹在搜索筛选面板调整成功。
- **第三轮**　[Android 17 采样](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52890480947)重跑从 27,456 条记录中筛出 356 条规则，覆盖 24 个类与 332 个方法。最终签名包和受测 10dc050 的 classes.dex 相同。校验包名、证书、对齐、版本及 ART 配置后，在 [API 36 和 37 断网模拟器](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52893333561)从 0.98.1 原签名包覆盖安装，动态取色设置保留，配置安装和 speed-profile 编译通过。

APK SHA-256 为 `f46fe3f186fed4bfb561101ac1044de37f7ed10204887596231e3480bc6137d8`。ZIP SHA-256 为 `02e295539b965f47ab6886b98e2e9997126cc66f718ebf4d076139c84ec15249`。

**外审通过**　沿用 0.98.1 的 Gemini 账号，使用 Neon 高审阅五份材料与五张模拟器截图，核对文件末尾标记、提交号、版本代码和两份摘要。无 P0、P1 或交付前必改项，同意机主在 Pixel 10 上个人试用。外审依据代码、截图和测试记录，未单独运行 APK。未公开发布。

### 本次非阻断意见与验证范围

- 手动补试在发请求前消耗当日机会。主列表完成后短时间内再次刷新可能取消进行中的补试。后续可在补试期间单独限制重复手动刷新。
- 首轮 ART 采样冷启动时点击「分类筛选」未进入探索页，未见崩溃，原代码与脚本重跑通过，原因尚未确定。
- [详情返回](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52888694571)和[账号慢加载导航](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52888694585)在较早提交 005406f 通过。Android 17 搜索滑块实测横拖，关闭弹层用系统返回键。外审 UI 材料中未改动的 AccountPanel 仅有片段。
- 尚未验证 Pixel 10 真机上的已登录升级、实网登录与评分、封面请求、边缘侧滑返回、高刷、振感及功耗。

## 0.98.1 个人试用验证

[签名候选 b81bf9c](https://github.com/treedlly-coder/doubean-pixel10/commit/b81bf9c62704b799fda79b8998046d76b8c2f2b5) 由 [Actions 52755578842](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52755578842) 构建。应用目录与[首次构建 772bcdd](https://github.com/treedlly-coder/doubean-pixel10/commit/772bcdddc093f1e4bf8cb57191462e8dde683784) 仅 ART 配置不同。两次 release 的 classes.dex 逐字节一致。

- **第一轮**　两次构建均通过 117 个 JVM 测试、94 项本地检查、14 项模拟标记检查、7 项会话跳转检查。覆盖跨日与缓存恢复、12 天推荐去重、两小时边界、刷新失败保护、数字别名、按查询区分 403 和带字节顺序标记的拒绝响应。[浏览器模拟](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52754097490)及 [Android WebView](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52754097561) 通过，8 个模拟评分场景各提交一次并回读。
- **第二轮**　[Android 17 专项](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52754097515)用模拟时钟和离线样本确认短时返回不重复读取、过期后仅请求一次、手动刷新无变化、超时保留列表、次日冷启动轮换书卡。核对两次旋转后徽标和分栏、资料提示，头像未重复解码。[慢加载](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52754097407)时仍可滚动、侧滑和切换底栏。[返回手势](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52754097473)在测试中加入 138 像素的未复位下拉量，执行系统侧滑取消后检查偏移归零。延迟 429 和两次 403 的旧回归也通过。
- [首次界面回归](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52754097507)在大字冷启动时没有找到「今日推荐」。磁盘恢复时，正式版图片解析器不会接受模拟器用的本地资源地址。只在离线测试中恢复这类封面，保留正式版网址校验和原断言。[整套复测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52755408478)通过 196 个界面检查点，包括强制重启、横屏和 200% 字号。[Android 17 专项复测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52755408409)也通过。
- **第三轮**　[Android 17 采集](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52754097453)从 27,814 条记录筛出 353 条应用规则，涵盖 25 个类、328 个方法。核对 R8 映射、DEX 校验和、方法数、签名证书、APK 和 ZIP 的 CRC、清单、内嵌提交及账号脚本。[最终覆盖测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52756463076)用 0.98 原包升级至签名候选，在 API 36 与 37 的断网模拟器上均保留动态取色，接受 ART 编译配置，speed-profile 编译与彩色、单色杯形图标检查均通过。
- 原始签名产物 18242313680，APK 共 3,739,981 字节，SHA-256 为 `cf889288298ed196a958e7058998429ac6c0f18fbf0dbdc8f4cefe32471bbb55`，ZIP 为 `1be086fd04fb4575d061bebe2e39b6a8d51a096df4a657a2efddd63b98614673`。仅限个人试用，未创建公开 Release。
- 没有使用真实豆瓣账号。还需在 Pixel 10 真机上验证已登录升级、真实登录与评分回读、实际网络和接口变动、手指下拉未松开时侧滑取消、振感和功耗。模拟日期验证了刷新和内容选择逻辑，不能推断豆瓣真实榜单每天都会变化。仍有既有 Material3 弹层与滑块接口弃用提示。

[Gemini Neon 高复核记录](https://gemini.google.com/app/bf8c8b5fe7279323)使用豆浆 0.26、0.98 与 PiliPixel 共用账号。Gemini 回报五份文本的末尾标记、完整候选提交号、版本代码及 APK、ZIP 摘要，逐一描述五张模拟器截图。四项旧问题已核对。结论为通过，P0、P1 均为零，无交付前必改项。同意将本次签名包交给机主从 0.98 覆盖安装，在 Pixel 10 上个人试用。外审依据代码、测试结果和截图，没有独立执行安装包。

### 0.98.1 新增的三项非阻断意见

1. **失败后重试得到空列表**　`ShelfFeeds.refresh` 可能沿用前次网络错误文案和失败时间。旧错误已超过五分钟且首页仍然过期时，再回到该栏目可能反复检查。建议每次空结果都更新失败时间和提示，区分本次请求异常和真实空列表。
2. **榜单底部提示**　Top250 翻页曾失败，两小时后首页自动刷新成功，底部仍可能写着「加载失败，重试」。点击仍有效。建议成功替换首屏时一并清除翻页错误状态。
3. **跨日弱网**　前夜缓存不足两小时，次日首次打开遇到断网，图书或电影的补充来源可能当天都不再尝试，手动刷新仍可更新主列表。建议仅允许用户主动刷新时补试一次，继续遵守访问限制和自动请求上限。

以上三项为本次审核新发现的 P2，未在受审包中追加改动。

## 0.98 个人试用验证

- [签名提交 2dd3503](https://github.com/treedlly-coder/doubean-pixel10/commit/2dd3503d6eec96b81c5e060d19a52be83f839d54) 生成本次交付件。[首个构建 566c025](https://github.com/treedlly-coder/doubean-pixel10/commit/566c02508603045193b46ecd8fd7e34634705922) 与它的应用目录仅编译配置不同。两次打包的 classes.dex 逐字节相同。其余提交只涉及测试或说明。
- 第一轮检查匿名读取、账号与标记。[签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52736550321) 通过 106 个 JVM 测试、94 项本地检查、14 项页面标记和 7 项会话跳转检查。[浏览器模拟](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735127558) 验证图书与影视两站的身份、标记和拒绝处理。[Android WebView](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735127606) 模拟的 8 个评分场景各提交一次并回读。没有访问用户的真实豆瓣账号。
- 第二轮检查交互和图片。[Android 16 界面](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735127553) 通过 196 个检查点，涉及搜索与分类、筛选、剧透、长评、标记、横屏与大字等。[账号慢响应](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735127613) 期间可滚动、切换标签和侧滑返回，最后一行位于底栏上方。[屏幕初测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735127627) 的截图中出现 Pixel Launcher 无响应弹窗，按返回后仍在详情。[重测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735721989) 通过，两次 Activity 重建未重复解码头像，核对了大图重试、深色长评及圆形开孔左右横屏。
- [手势初测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735127774) 通过。一次[补测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735721931) 未记录到大图手势取消，原因未确定。调整测试设备启动顺序，加入前台窗口记录，保留原断言。[下一次补测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52736753645) 已通过返回和延迟限流，双重拒绝用例误选轮播里不可见的第二条。改用实际可见的第五条后，[整组复测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52738124327) 通过。确认大图、长评取消与返回路径，验证 403 后单独读短评、先切评论再延迟 12 秒返回 429 时无短评请求、评分和短评相继被拒后长评页不再提示可读短评。[屏幕专项](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52736753643) 再次通过。
- 第三轮检查签名、编译配置和升级。[Android 17 断网采集](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52735127605) 从 27,598 条 ART 记录筛出 331 条应用规则，包括 24 个类、307 个方法。签名构建核对 R8 映射、DEX 校验和及方法数。核对原始 ZIP、APK 的 CRC、文件清单、签名证书、内嵌提交及两份账号脚本。[0.95 覆盖 0.98 测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52737300766) 在 Android 16 和 17 两个模拟器上安装旧签名包，开启动态取色后覆盖安装同证书新包，设置保留。两端均接受 ART 编译配置，speed-profile 编译以及彩色与单色图标描边检查通过。
- 交付产物 18235435852。APK 共 3,739,981 字节，SHA-256 为 `65af07613f84004903a0f2358bc3412a252ed8946fd24dd3b64e6262a7596fef`，ZIP 为 `c2c5619b17f6b16c95a70fa62eff0f7512d3f8a640e5f4c3a152614ebe7f1e78`。
- 账号和评分用模拟页面验证。尚待 Pixel 10 真机验证带登录态升级、真实账号切换与头像、真实评分回读、弱网、手机上的返回手势、振感、刷新率、耗电和启动耗时。编译提示现有 Material3 底部弹层与评分范围滑块接口已弃用，本版仍可构建。

- Gemini Neon 高逐一回报了五份材料的末尾标记、完整签名提交和 APK、ZIP 的 SHA-256，并描述了五张模拟截图。复核同意向机主交付本候选，在 Pixel 10 上从 0.95 覆盖试用。P0、P1 均为零，无交付前必改项。外审依据应用变更、关键源码、测试输出和截图，未自行执行安装包，也未逐行检查所有未改动模块。

### 0.98 非阻断项

1. 旋转屏幕重建页面后，昵称、头像、账号提示和记录能保留，但当次验证徽标、分栏读取提示或资料错误提示可能消失。复测覆盖昵称与解码次数，没有核对徽标。
2. 外文原名或别名末尾含空格和四位数字时，若主标题使用中文，可能把原作排在续集之前。例如搜索「Blade Runner 2049」时会把末尾数字看作可选年份。查询原文仍保留，受影响的是前 30 个结果的排序。
3. 下拉大图尚未松手就侧滑返回并取消，图片可能暂时停在下移位置。常规的返回与取消已复测通过，组合手势尚待实机复现。
4. 公开接口以去掉查询参数的路径记录 403。因此单次拒绝后换搜索词或筛选条件也可能短暂受限。若限流 JSON 进入首字符判断时仍带字节顺序标记，可能漏记冷却。属于异常响应边界，未在实际豆瓣流量中证实。

另需在真机复测一次大图取消，早期缺失回调的原因仍未证实。请保留现有标记提交、回读和身份隔离流程。

## 0.95 个人试用验证

- [应用提交 a7dc1c4](https://github.com/treedlly-coder/doubean-pixel10/commit/a7dc1c4bc0a4a2f94831e87f095483ea6f2297be) 生成本次唯一交付包。版本代码 950000，最低 API 36，目标 API 37，包名 com.github.bumblebee202111.doubean.pixel10。交付前另有 263752b 构建，仅用于对照编译配置。各轮界面测试均从相同的应用源码和资源出发，在临时副本中注入离线数据。签名包使用原始应用代码和实采编译配置。签名后应用目录保持不变。
- 第一轮核对请求与账号。在 [Android 构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52523010101) 中通过 96 个 JVM 测试。初测错误地要求协程返回同一异常对象，后改为核对异常类型、状态码和请求次数。另有 94 项本地检查、14 项模拟页面标记和 7 项会话跳转检查通过。[浏览器模拟](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52521347668)通过图书和影视的头像、昵称、身份和拒绝流程。[Android WebView](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52521347773)覆盖八个模拟评分用例，均只发出一次提交并回读。
- 第二轮核对交互。[Android 16 界面](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52521347732)通过 196 个检查点，包括筛选、连续快速返回、横屏 200% 字号和图片重试。[Android 17 导航](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52522623454)验证资料加载中点按「发现」返回、系统侧滑、末行与底部导航间距。首次遇到冷启动空界面树和一次滑动未返回，补充重读空树及系统日志，用与详情测试一致的单次手势复测通过，未确定首次侧滑未返回的原因。[Android 17 手势及限制测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52523297725)覆盖详情、大图、长评侧滑取消和逐层返回，单次下拉触发一次阈值反馈。网页 403 后进入评论单独请求一次短评，429 后热门和最新均无新请求。初测共用模拟条目地址导致命中短评缓存，改为两个独立条目后复测通过。[图像与屏幕专项](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52523596335)验证大图重试带动底图恢复，初次进入和更换头像地址各解码一次。开启模拟圆形开孔，向左、向右横屏核对了顶栏边距，另检查夜间长评截图。
- 第三轮核对优化包与升级。[Android 17 断网采集](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52521570352)从真实运行的 ART 记录筛出 284 条规则，其中 24 个类、260 个方法。R8 映射和 DEX 校验确认包内编译配置包含应用启动与界面类型。加入配置前后的 classes.dex 相同。[签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52523010101)产物 18144987906，APK 共 3,723,597 字节。核对 V3 证书、对齐、ZIP 清单、CRC、内嵌提交、账号与评分脚本。[原签名覆盖验证](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52523759254)在 Android 16 和 17 分别从 0.9.1 离线升级，动态取色设置保留。两个系统均接受了 ART 配置并通过 speed-profile 编译，彩色与单色图标描边检查也通过。
- APK SHA-256 为 `9e323972a3ffcded5dd2dfbc21ebb5b828bece94be63f9f1a424512e09ea9ad1`，ZIP 为 `8cc449e995200687f09a92bf50886d2fe998bd0407ec67dedcbc668e0893b664`。
- 账号、登录、评分及错误场景使用模拟数据。原包升级未登录。尚待 Pixel 10 真机验证已登录升级、真实头像与换号、真实评分回读、网页验证、弱网、屏幕开孔、振感、实际刷新率、耗电和启动耗时。
- Gemini Neon 高已核对五份材料的末尾标记、五张模拟器截图、完整提交号及两份校验值。同意交付原签名 APK 和 ZIP 供 Pixel 10 个人覆盖试用。P0、P1 均为零，无交付前必修项。外审基于变更、关键源码及测试证据，未独立运行 APK。

### 0.95 非阻断项

- 网页补充或评分分布先被拒绝，随后短评也受限时，可能同时显示两条含义冲突的提示。评分分布被拒后，长评页可能只说明前一步的失败。
- 主资料显示后若立刻切入评论，限流结果到达前可能已经发出一次短评请求。收到 429 后会取消在途请求并停止继续加载。
- 长评侧滑预览没有显示评论页顶部切换条。完成返回时可能轻微跳动，取消回弹时露出的边缘可能接收点击。
- 若刷新账号资料的同时清除图片缓存，失败头像的重试状态可能未更新。
- 账号读取中侧滑返回的首次异常尚未定因。Activity 重建时可能短暂显示占位，需在真机复测。
- 本次采集覆盖启动、分类、滚动、详情、评论、长评和搜索，未专门覆盖个人页、大图、筛选、探索与年度榜单。侧载后的编译时机由系统决定，不保证首次启动就有可测提升。

## 0.9.1 个人试用验证

- [应用提交 90b73f7](https://github.com/treedlly-coder/doubean-pixel10/commit/90b73f7f7bd7dbded0529765ad752b2c776368d3) 来自 pixel10/0.9。首包 036c265 仅作开发测试。自审时调整弹窗触觉的窗口归属、清图后头像重取时机和备用图刷新逻辑。此后只增加测试和文档，应用源码未变。
- 第一轮核对账号和网络。91 个 JVM 测试通过，覆盖相同地址不同来源、并发读者取消、限流异常、同账号重新登录和迟到的头像回调。另有 94 项本地检查、14 项页面识别、7 项会话跳转检查通过。[浏览器测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52493586700)覆盖图书和影视的通用头像描述、同账号链接昵称、空列表、身份不符、验证和限流。[Android WebView 测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52493586701)的模拟概览读取三组记录，零次写入。八种模拟评分场景每种只提交一次并回读。
- 第二轮核对界面。[Android 16 Compose 回归](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52493586985)有 196 个 UI 检查点，另检查会话头像只解码一次、评分分布返回高亮、筛选清除、手动重试图片和三类系统触觉调用。[Android 17 导航](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52493586802)验证账号读取中切页、滚动和侧滑返回。810 × 1800 下末行中间评分下沿为 1611，胶囊按钮上沿为 1643。[Android 17 手势专项](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52494878350)验证侧滑取消、关闭大图、逐层返回与清除图片缓存。初测的单向短滑被系统识别为返回，改用明确的折返和取消动作验证。
- 第三轮核对[签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52493586812)和安装包。产物 18133141680，APK 共 3,707,213 字节。版本代码 900001，应用 ID、ABI 范围、目标 API 和签名与 0.9.0 一致。核对 V3 签名、对齐、校验清单、CRC、内嵌提交及账号和评分脚本。[Android 16 和 17 原包升级](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52494567023)均从 0.9.0 覆盖到 0.9.1，保留壁纸取色开关。独立测试程序从已安装应用中读取自适应图标，在两套系统上核对 432 像素彩色和单色前景、96 像素彩色小图的杯口、双侧和底部。
- APK SHA-256 为 `bfc23fe1857aa89bc1ecf1145eb2dff64cdb4ce79082512b105b18f064badd41`，ZIP 为 `09a27f91cb1e735e36e297c360841e1e6a153a3d71132a8adb56c29486f62e0a`。
- 账号、评分和异常测试均为模拟数据。升级测试使用未登录的原签名包。仍需 Pixel 10 真机核对带登录态升级、真实头像、账号切换、验证流程、评分写入和回读、振感、横屏开孔和高刷新率表现。
- Gemini Neon 高核对五份文本的末尾标记、应用提交和 APK、ZIP 校验值后，对 90b73f7 的原签名包给出个人覆盖试用通过结论，P0、P1 和交付前必修问题均为零。外审采用源码、截图和测试记录，未独立运行 APK。保留四项 P2 观察，供下一版复测。大图重试成功后，底层详情海报可能仍停留在占位图。横屏开孔处，顶栏与头图边缘可能有色差。主动重读资料且头像地址改变时，可能重复请求一次。进程被系统回收后直接恢复到「我的」时，可能短暂显示未登录。另记录原有局限，横屏 200% 字号时发现页胶囊会轻微覆盖部分操作区，个别分段选择器未使用统一触觉，异常网页中的换行仍可能影响昵称回退。以上不阻断个人试用。

## 0.9.0 个人试用验证

- [应用提交 7bdc132](https://github.com/treedlly-coder/doubean-pixel10/commit/7bdc1325025f6fb5fd0c2ad602871ce42ab22bab) 以 0.30.1 为基线。版本代码从 300001 升到 900000。应用 ID、API 36 下限、API 37 目标及 arm64 架构沿用旧版。[签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52475951760)产物 18124949804，APK 共 3,690,829 字节。APK SHA-256 为 `bf3b7e06bee8e44cbb697ee71686ef07b7b58d6ae7f66bfc9cb8529353c2210a`，ZIP 为 `008a4226faf43e200aca3280654decccdcb99de4f0a62420cc73983bb7d54258`。
- 首包 d934f29 完成三轮自审和 Gemini Neon 高初审，准许个人试用，未交付。初审列出 7 项非阻断建议。修订后处理了昵称混入网页菜单文案、仅补头像时误提示、头像错误回调时序、跨站账号隔离与整页刷新、状态栏颜色、年份为空和头像 URL 校验。头像继续禁用通用磁盘和内存缓存，切页可能重新下载。整页刷新清除原资料，单独刷新遇限流保留当前资料并显示错误。
- 修订包第一轮检查账号和写入。最初复现了推荐区唯一用户链接被误当作本人的问题，收紧账号来源后复测排除该情况。[浏览器](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52476110899)覆盖空记录、数字 ID、分开返回昵称与头像、身份不符、菜单后缀、嵌套编辑文案、限流和验证。[新增用例初测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52475951812)误以为缺失昵称字段必定是空字符串，按解析器无有效资料时返回空对象的约定修正断言，未改变应用。[Android WebView](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52475951784)在首组列表前拿到模拟资料，概览读取三组记录，零次提交。八个模拟评分用例各提交一次。
- 第二轮检查交互。[Android 16 界面回归](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52475951735)完成 183 个检查点，含模拟头像、昵称、豆瓣 ID、复制菜单、标记按需读取、长评字号与行距、受限短评、剧照重试和横屏 200% 字号。界面测试以本地 B2 素材代替头像和封面，不代表真实头像网络加载成功。
- [首包导航检查](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52472766752)曾在固定四次滑动后看到末行被底栏遮挡。改为观测网格停止且已滚动到底的状态，保留原断言并增加中间列标题和评分检查。[修订包 Android 17 导航验证](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52475951753)在 810 × 1800 下，中间列末行标题下沿 1570、评分下沿 1611，胶囊按钮上沿 1643。图书读取中可切页和返回。在 810 × 1330 下，等候影视数据时仍可滚动和侧滑返回。
- 第三轮核对安装包和升级。88 个 JVM 测试通过。构建核对签名、对齐、目标 API 和依赖。本地复核 APK 内提交、账号和评分脚本、V3 证书、校验清单及 ZIP 一致性。首包升级测试曾有模拟器弹窗干扰，停在旧版设置阶段，重跑通过。[修订包覆盖安装](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52476726757)用原签名包在 Android 16 和 17 未登录时从 0.30.1 升到 0.9.0，原有壁纸取色选项保持开启。
- Gemini Neon 高在同一会话复审了修订包，返回三份追加材料的完整末尾标记、应用提交和 APK、ZIP 校验值。终审批准 7bdc132 的签名包在项目所有者的 Pixel 10 上个人试用。无 P0 或 P1，初审 7 条均已修正或确认为可接受的取舍。
- 终审另留两项 P2 观察。若资料接口不可用且网页头像的替代文本只有“头像”等通用名称，备用解析可能漏掉链接中的昵称，界面会提供重试。横屏显示未折叠的详情页时，挖孔安全区边角可能与顶栏有轻微色差。
- 以上仅覆盖模拟数据和模拟器，仍待 Pixel 10 真机确认真实登录、头像和昵称、账号切换、登录态升级、验证码、真实评分写入和回读、系统返回及高刷新率体验。未对真实豆瓣账号写入数据。本次没有创建公开 Release 或标签。

## 0.30.1 验证范围

- [应用提交 f4952b1](https://github.com/treedlly-coder/doubean-pixel10/commit/f4952b152b31d82871160145d85dff79a35121ee) 对应版本代码 300001，沿用 0.30.0 的应用 ID、API 36 下限、API 37 目标和 V3 证书。[签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52459171196)产物 18119530490 包含一个 3,621,029 字节的 arm64 APK 和校验清单。APK SHA-256 为 `52838bc799ba2d81e8d65738d0d9fc1ca92cc182449f6ffffed9776213972e66`，ZIP 为 `e8e3b438584ba53be2906e7850ef4b19db9854655433ae8f7ffb49c4f6110de6`。
- 第一轮检查登录和记录读取。自动读取账号概览时，WebView 不再加入界面。切出「我的」即取消读取并释放资源，中断后返回可重新读取。图书和影视各有 25 秒自动读取上限。手动登录和安全验证保留可见网页。[浏览器表单](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52459171092)与[Android WebView 用例](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52459171050)通过。模拟概览只读三次，未提交标记。8 个模拟评分用例各提交一次。两个版本 APK 内的 account.js 和 mark.js 与源码逐字节相同。
- 第二轮检查导航和布局。首次模拟页面未通过核验，改用断网模拟器内存响应，要求登录判定为 ACTIVE。[Android 17 新旧版对照](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52460303770)在 810 × 1800 界面复现 0.30.0 透明 WebView 铺满屏幕，点击「发现」被拦截。0.30.1 读取时可用胶囊和系统返回离开。列表底边从 1627 延伸至 1800，胶囊两侧可起手滑动。到底时末项文字下沿为 1570，胶囊按钮上沿为 1643。[界面回归](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52459171033)通过 165 个检查点，含短评、快速返回、个人记录和横屏 200% 字号。
- [账号滚动与返回专项](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52463165328)在 810 × 1330 的 Android 17 模拟器上使用应用原有 account.js 和离线响应，先读完三组图书记录，再等待影视响应。0.30.0 无法滚动，0.30.1 可滚到「我的豆列」，未等请求结束即可从屏幕边缘划回发现页。两版的系统侧滑返回均有效，未复现用户真机返回失效。早期测试脚本曾因日志位置编译失败，另有两轮被模拟器桌面弹窗干扰。修正测试准备后保留原断言，新旧两组均完成。
- 第三轮检查覆盖安装。79 个 JVM 单元测试通过。首次 Android 17 测试未取得旧版界面，未计为通过。调整冷启动等待和系统弹窗识别后，[重测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52460694587)在 Android 16、17 模拟器离线未登录状态下验证原签名包从 0.30.0 覆盖升级且保留壁纸取色设置。两版 ZIP 和 APK 均通过哈希核对，两个 APK 均通过签名验证。本地另查了签名证书、APK 内提交号及 ZIP 内外文件一致性。
- Gemini Neon 高初审要求补充滚动和系统返回对照。补交 52463165328 日志后，最终批准 f4952b1 签名包供个人试用，无 P0 或 P1 阻断项。复核撤销了键盘弹出时重复留白的疑虑。保留轻微 P2，个人记录的报错和切站区域不能单独滚动，极短屏幕或超大字号可能压缩操作空间。
- 未在 Pixel 10 真机或真实账号上验证。未采集用户设备的主线程堆栈，无法排除其他卡顿原因。未测试已登录态升级、真实登录、安全验证、账号切换及实际评分写入。真实会话下不可见 WebView 的调度和兼容性仍待真机确认。仅交付个人试用包，未创建公开 Release 或标签。

## 0.30.0 验证范围

- [应用提交 30d9ce4](https://github.com/treedlly-coder/doubean-pixel10/commit/30d9ce45ca354e7c6a96da12c3ca7a52fb197888) 的版本代码为 300000，最低 API 36，目标 API 37。沿用 0.27.0 应用 ID 和 V3 证书。[签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52454622928) 的原始产物为 18116189631，APK 共 3,621,029 字节，较 0.27.0 减少 16,604 字节。APK SHA-256 为 `29d94b13807879e63ceddb52d6a232575fa7104b478a6141baee735c1f3cc81d`，ZIP 为 `1785e169ccd63945f2f79912e7f6c076e4ebb4b0e3d72d1007af7afa63aa15b3`。
- 三轮自审分别检查依赖与账号、短评交互与界面、签名与覆盖升级。79 个单元测试通过，release 依赖图已排除 material-icons-extended。[浏览器模拟表单](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52454622890)及[Android WebView 测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52454622895)通过，8 个模拟评分用例各提交一次。未操作真实账号。
- 首次界面检查只读到图标范围。将无障碍说明移至整个标签后，通过点击左右两端并测量按钮尺寸验证触控范围。早期候选包初次加载 10 条短评时可能从第 7 条开始，已去除占位与页尾共享的定位标识。[最终界面测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52454622938)在同一源码的离线模拟构建中通过 165 个检查点，覆盖底栏两端切换、短评首条、续页、首屏复用、受限筛选、连续快速返回及横屏 200% 字号。
- [签名覆盖升级](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52455299098)使用同一份签名包。Android 16 和 17 模拟器均从 0.27.0 升级，离线未登录状态下保留了壁纸取色设置。工作流提交 3832305 只更新了升级验证脚本。
- 未实测 Pixel 10 真机、120 Hz 流畅度、预测性返回中断、登录态升级、账号切换或真实评分写入与回读。旧版实网请求最新短评遇 403 后已停止。本次只用模拟响应验证受限回退，最新短评等线上接口的可用性仍取决于豆瓣。
- Gemini Neon 高首审有条件允许 b09a027 个人试用。首审附件末尾被截断。补交完整写入保护和脚本、工作流、原始校验值及本地交叉验证结果，并修订首审的 7 项建议。最终在 30d9ce4 验证了 27 个图标的实际解析，模拟 403 后未发出人物、作品及版本查询。Gemini Neon 高对 30d9ce4 的最终结论为个人试用通过，无 P0 或 P1 阻断项。未创建公开 Release。
- 剩余 P2 项包括受限时用姓名首字代替头像，普通网络故障导致部分详情缺失时沿用 30 秒后手动重载，以及探索或年度榜单受限后仍显示手动重试入口。上述情况均不会触发自动重试。

## 0.27.0 验证范围

- [受审提交](https://github.com/treedlly-coder/doubean-pixel10/commit/d8aaaa6a13e9f2ce064f56736be92b1c5c197b3b) 的版本代码为 270000，最低 API 36，目标 API 37。沿用 0.26.0 应用 ID 和 V3 证书。只发布 [签名构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52441143349)产物 18111531576，APK SHA-256 为 `29fc626519b6d839303b6fbefa5c48289ecbc0fcec082082879cecbba207e9e8`，ZIP 为 `aa810ef1b5c78b8183ef0a549d3100c9f436b4fb86a69edb7a48814acaee6dc7`。
- 三轮自审覆盖账号和请求限制、评论及返回导航、签名与升级。浏览器表单 52441143408、Android 模拟 52441143367 均通过，8 个模拟评分用例分别只发起一次提交。[覆盖安装](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52441976166)在 Android 16 模拟器离线未登录状态从 0.26.0 升级后保留了取色设置。
- Gemini Neon 高首审暂缓。旧候选 52438865400 在评论页连续快速返回时停留在详情。已改为按目标页判断返回方向，在连续两次按键间不等待。[最终回归](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52441143372)通过 135 个检查点，覆盖受限短评、快速返回、人物、横屏 200% 字号。Gemini Neon 高最终复核结果为通过，快速返回问题已修复，无剩余 P0 或 P1 阻断项，准予按下列限制发布个人版。
- [公开只读测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52438380384)在取得 20 条热门图书短评后请求最新短评收到 HTTP 403，随即停止。此项未通过，后续仅用模拟数据验证受限时的提示与本地排序。真实最新列表、各来源人物简介和长评解析尚未完整验证。长评失败提示较笼统，人物匹配及繁体加年份搜索可能漏项。
- 尚未实测 Pixel 10、Android 17、120 Hz、预测性返回中断、已登录态覆盖升级、真实登录和账号切换、实际评分写入和回读。

- [正式发布及回下载验证](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52444690895)通过。首次创建 Release 返回 403，随后在与受审版本一致的升级工作流快照下单独创建并验证标签，发布上述签名原件。标签 v0.27.0 对应 d8aaaa6，分支另含发布记录及绑定最终产物的升级流程。旧候选的升级检查不作为发布依据。

## 0.26.0 验证范围

- [应用及签名构建提交](https://github.com/treedlly-coder/doubean-pixel10/commit/a611a2893363cb5e7757938934ab0c326c037bc3) 版本代码 260000，最低 API 36，目标 API 37，沿用 0.25.0 的应用 ID 和 V3 签名证书。仅发布 [原构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52413517499) 产物 18099672627，APK SHA-256 为 `820b7d47f2ba658a80ac87b8d1aaa4c29fd297b6b5b409ebd7424c7a20ed872b`。
- 三轮自审覆盖账号和评分、界面与数据回退、版本签名及产物。五项检查通过。Android 模拟评分 8 例各提交一次，Compose 103 个检查点通过，包含 155% 字号横竖屏。
- [覆盖安装补测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52428829369) 在 API 36 离线未登录模拟器上验证旧版到原签名新包的升级，保留壁纸取色设置。补测仅改动工作流。
- Gemini 网页版 Neon 高首轮有条件通过。补交账号与策略源码、Git 树、日志、构建关联、升级测试和横屏截图后，静态复审通过，无 P0/P1。个人版发布条件为使用同一受审 APK，提供校验摘要，并在发行说明披露验证范围。
- 未实测 Pixel 10、Android 17、真实登录态迁移和评分写入回读、返回手势中断、120 Hz 及横屏 200% 字号。后续优先处理跨栏目剧照限流、星级分布业务码、极大字号横屏高度。其余关注点包括首图重试时机、骨架和按钮截断、联合署名分隔符、退出时 Cookie 持久化时序及跨站点身份标识不同导致缓存重置。

## 0.25.0 验证范围

- [签名构建提交](https://github.com/treedlly-coder/doubean-pixel10/commit/4882db0c8b1b2e78345eb4d01cf8b85b6c922938) 版本代码 250000，最低 API 36，目标 API 37，沿用 0.24.0 应用 ID 和签名。APK SHA-256 为 `031f27faa1513f54fe620733c8c9b4dfae36fafdf237789dd085a8b380b568f7`。
- [Android 账号模拟](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52304650152)、[Chromium 模拟](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52304650123)、[界面回归](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52306236037)、[正式构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52306235810)、[公开数据](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52305240401) 已通过。三轮自审涵盖账号写入边界、解析与筛选测试、界面操作、签名与压缩包核验。模拟器通过 75 个检查点。
- 公开测试从书、影、剧样本各读取 20 条短评，并验证目录、演职信息、评分分布和原有搜索。服务端未可靠按时间返回短评，时间排序限定在已加载的内容内。
- 2026 年 12 月 28 日，使用 Gemini 网页版 Neon 高静态复核。结论为通过，未发现 P0/P1 阻断问题。3 项 P2 为多人署名或非标准字段导致漏匹配、版本页失败或无作者时提示不准确、影视网页补充字段可能遗漏。5 组 P3 涉及切换动画、展开状态、评论加载与剧透提示、星级条触控与重播、人物联想顺序及列表定位。保留原受审构建。
- Android 16 模拟器只使用模拟账号和测试数据。没有在 Pixel 10 实测覆盖安装、真实打分、预测性返回中断或 120 Hz 帧率。

## 0.24.0 验证范围

- [构建提交](https://github.com/treedlly-coder/doubean-pixel10/commit/b3fbc5ba2b1ccc9b28ab45cf4e905bc142114250) 使用版本代码 240000，最低 API 36，目标 API 37。APK SHA-256 为 `ccf44485b12ecfc1b49d3193acf6d56a0f05d25816bb03dc20e9198ce8849697`。沿用 0.23.0 的应用 ID 与证书。签名、16 KiB 对齐和安装包内的账号脚本均已核对。
- [Account form fixtures](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52295377676)、[Android shelf fixtures](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52295377668)、[Public catalog checks](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52298939516)、[Doubean Pixel 10](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52298939496)、[Compose UI smoke](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52298939491) 均有通过记录。修正年代参数后，「剧情、美国、1990 年代、8.5 分以上」首批命中 24 部。年度榜单 4 年共 20 组，按实际非空条目显示。历史图书翻页与人物联想通过。冷门实测图书 21 本、电影 4 部、电视剧 7 部，分别请求 1、1、3 页。
- 三轮自审已完成。界面回归通过 64 个检查点。测试对可访问性服务未就绪的情况进行有限重试，应用源码与构建提交相同。验证了快速标记选择四星后出现确认框，取消后可回到搜索。Chromium 和 Android 账号模拟另配 26 个异常场景，登录与提交脚本保持不变。
- 2026-12-28，Gemini 网页版 Neon 高静态复核。初审核准个人使用，同时指出影视跨类建议词过滤和冷门筛选空页。修正后，复核确认主要问题已解决，未发现 P0 或 P1，要求的最终界面回归已通过。剩余非阻断风险包括高频联想触发站点限流和清除账号后立刻强杀时 Cookie 刷盘尚未完成。
- 仅模拟账号和 Android 16 模拟器。未在 Pixel 10 真机实测覆盖安装、真实登录、真实写入、振动及 120 Hz 帧时间。

## 0.23.0 验证范围

- [构建提交](https://github.com/treedlly-coder/doubean-pixel10/commit/3f78f0699d1b615e01bddbe360289a4c752431b0) 的 [单元测试、R8、签名和 16 KiB 对齐](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52290363669) 均通过。包名、签名证书与 0.22.0 一致，版本代码 230000，目标 API 37。APK SHA-256 为 `75edeeba02fbb3b4da1b6186ddefe7d72bf6f6c54b959d5324a701816037a7b4`。
- [公开搜索实测](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52290363743) 通过。正式 Kotlin 客户端查询「三体」两页得到 30 条图书和 29 条影视记录。ISBN、英文剧名、作者、演员、备用接口和书影剧五星分布均通过。
- [Compose 模拟器](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52290363850) 通过 44 个界面检查点。包含电视剧筛选、第二页模拟超时及重试、原生详情、返回保留第二页、海报下滑关闭、个人网格和侧滑查看评论。
- [Android 账号模拟](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52290363752) 通过。检查桌面记录归属、验证和评分回读。此前的 [Chromium 测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52287421848) 与本版使用同一组账号 JS。另有 26 个本地模拟异常场景通过。未操作真实账号。
- 2026-12-28，三轮自审后提交 Gemini 网页版 Neon 高。初审提出桌面站分页混入其他账号的风险，修订版通过账号归属和验证重置解决。翻页重试移至列表末尾，「全部」搜索错开请求。Neon 高补丁复审允许个人自用，无 P0 或 P1 阻断。两次均为静态审阅，修订后的自动化结果另行复核。
- 已知限制包括个人列表续页验证后可能需要点「刷新」，桌面详情失败时可能暂不显示相关推荐。未做 Pixel 10 真机覆盖安装、真实评分、120 Hz 帧率和预测性返回中途取消测试。

## 0.22.0 验证范围

- [构建提交 3853f29](https://github.com/treedlly-coder/doubean-pixel10/commit/3853f29cfe67fb61789d0b54cb3fdf4972a88b32) 的 [单元测试、R8、签名与对齐检查](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52280222213) 通过。核对签名证书与 0.21.0 一致，包名不变，versionCode 为 220000，应用标签为豆浆，目标 API 37。APK SHA-256 为 `0cb31c6eda19412966d2f41e4100b67dee99d66d47f0605451dfc638ef3ce4e6`。
- [公开数据](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52280222216) 验证了三种条目的星级数组和分类搜索结果，包含按 ISBN 搜书。单测覆盖星级顺序、异常值、网页回退、筛选、缓存、图书资料和标记隔离。
- [Chromium 离线表单](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52280222255) 覆盖书和影视的只改标记、评分、记录冲突、拒绝和回读。成品内标记提交脚本与 0.21.0 逐字节一致，读取脚本新增记录状态字段。
- [Android 16 模拟账号场景](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52280222337) 和 [Compose 界面](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52280222263) 均通过。核对图书优先、搜索入口、星级分布、选星、侧滑查看短评、个人网格与设置。界面截图使用合成图书及海报。
- 未在 Pixel 10 真机上验证升级、登录、写入个人评分、帧率或实际启动耗时。
### 0.22.0 外部静态审核 · 2026-12-28

Gemini 网页版 Neon，思考等级「高（超级详尽）」，已收到反馈。受审提交 `3853f29cfe67fb61789d0b54cb3fdf4972a88b32`。材料覆盖 54 个应用、配置和测试文件，附构建记录、变更统计和模拟评分测试结果。审核仅针对提交材料，未运行真实账号、真机或发布 APK。后续版本使用相同网页配置，发送前核对模式选择器显示「Neon 高」。审核对话仅保留在账号内。

结论为有条件放行个人试用，未发现确证的 P0/P1 阻断。以下问题仍未修复。

- P2。评分分布接口遇 403/429 时，部分详情会被缓存，缓存命中时不再补取图表。推荐区进入组合后可能继续访问同一站点。建议记录受限状态，暂停可选请求并支持冷却后补取。
- P2。收藏页进入详情后清空记录，返回时从第一页重新读取。应保留同账号正常浏览的分页、滚动位置和视图状态，换号时清空，写入后按需更新。
- P3。Activity 重建可能丢失详情及在途评分反馈。恢复时先只读核验，不自动重发。发现与搜索需区分验证、拒绝、限流和普通网络错误。列表图标需替换为 AutoMirrored 版本。

待验收项目包括 Android 17 真机覆盖升级、保留会话、真实登录与标记回读、受限后的图表恢复、收藏多页返回和配置变更。

## 0.21.0 验证范围

- PresentationTest 检查缺失数量、真实零值、头像来源、账号切换、退出清理和演职员数据。
- 模拟浏览器检查分类合计、其他用户记录拒绝和评分确认。Android 模拟器使用虚构记录，未连接用户的真实账号。
- 真机需关注浅色和深色、壁纸配色、长标题、切换分类及详情返回的位置。评分以豆瓣核对结果为准。

# 0.20.8 验证记录

- 原生确认取代手机网页编辑，评分和标记独立，保留只读请求与明确确认写入的区分。
- Chrome 模拟想看转看过并评分、在看、不打分标记、旧记录冲突、校验字段缺失、保存被拒、回读被拒和响应未更新，检查原有隐私设置、短评及标签。
- Android 模拟器保留正式版请求范围检查，测试只允许一次确认写入。应用内使用站点提供的防伪信息，测试页面只使用虚构数据。
- 上述模拟不能代替用户账号在豆瓣实际站点上的写入测试。

## 0.20.7 验证记录

- 后台读取标记的 WebView 只允许 GET。旧版构造评分提交请求的代码已移除。用户在应用内可见的豆瓣表单中完成保存。
- 离线测试覆盖三种标记、没有评分、不匹配的回读、原有标签和隐私选项、表单保存遇到 403，以及未确认时不提交。模拟站点不代表实际账号的写入权限。
- 需要真机确认豆瓣实际页面上的按钮、星级选择和保存结果。如果出现验证要求，请通过豆瓣页面自行完成。

## 0.20.6 验证记录

- 评分页跳到移动站时，检查站点、栏目及条目编号。仅在尚未执行评分脚本时允许切换一次到同站个人页。只允许对目标条目发起一次已确认的提交。
- Android WebView 测试保留正式版对网址和请求次数的检查，只用本地响应代替网络。覆盖直接评分和图书、电影、电视剧分别跳转到移动页后再读取和评分的流程。
- Chrome 测试模拟从个人页读取表单、保存及回到详情核对。实际登录与豆瓣服务器接受写入仍需真机核验。

## 0.20.5 验证记录

- [匿名短评检查](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52249783551) 从电影、剧集、图书各读取 20 条短评。日志只记录响应结构和数量。
- 评分测试使用合成表单，包含回读延迟、响应丢失、拒绝、限流与服务器要求验证。检查每次确认只提交一次。模拟器仅在临时调试工程里拦截全部评分请求。
- 真机仍需验证豆瓣账号的写入权限、实际表单格式和保存结果。未向任何真实账号写入评分。


## 本地已执行

- JDK 21 编译并运行正式工程中的 WebPolicy 和 AccountState，66 个断言通过。覆盖指定站点、异常 URL、错误端口、受限制内容、假成功地址、缺少标记及明确登录状态。
- Node 执行正式代码中的网页核验脚本，14 个模拟页面场景及 7 个同源跳转场景通过。覆盖正反标记、标记冲突、错误页面、未知来源。模拟对象没有访问真实豆瓣账号。
- 解析资源 XML、SDK 版本目录和工作流 YAML，检查工作流中的 Bash 语法、Wrapper JAR 完整性及 WebView 创建位置。

复现前两组检查需要 Python 3.11+、JDK 21、Node.js 20+。

```sh
python tools/offline_checks.py
```

## 0.20.4 登录和记录恢复

- [发布构建](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52247763288)采用正式应用源代码。只有读到符合当前条件的列表或明确空列表，才报告已读取。账号菜单只用于页面登录判断。
- [Chrome 回归用例](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52247763397)模拟两个站点的三种状态、手机号登录页、安全验证、分页、错误账号、访问被拒绝和限流。使用拦截的响应，未发起真实评分。
- [匿名页面检查](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52245571201)发现构建机匿名请求电影站和读书站的个人入口时均返回 HTTP 403，移动站跳转到登录页。该结果不代表手机收到同样的响应。

- [Android 模拟器测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52247763329)只在一次性测试副本内将网络响应替换为合成页面。API 36 x86_64 的 WebView 测试验证界面显示、返回后读取移动端电影、从站内网页解析读书列表，以及 HTTP 403 分类。合成页面会自行跳转，不测试真实图形验证码或个人会话。测试入口和模拟数据不包含在正式 APK 中。

## 读书与影视列表回归测试

[旧版复现](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52243438362)使用合成网页测试两种场景。第一种的封面链接排在标题之前，封面没有替代文字。第二种的列表入口位于个人页面标题旁，账号菜单没有个人资料链接。两种场景在读书站和电影站均能触发 0.20.2 的同一错误。该测试无法确定用户实际网页返回的是哪一种结构。

[新版浏览器测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52244022871)在隔离的 Chrome 页面中测试上述结构，同时检查分页、空列表、登录页、验证页、不同账号路径及站外链接。所有页面均为本地模拟，未执行真实评分写入。

## 我的记录与评分

- 运行上述脚本时还会检查 18 个模拟账号操作，包括仅阅读时不提交、原有评分改变、站点不一致和提交后读回不一致。
- 独立浏览器工作流会用合成页面检查表单与书影音列表，不登录实际账号。测试用例拦截全部请求。
- [公开评分测试](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52241004412) 中电影、电视剧、新书列表的样本和移动端详情都返回了总分与评价人数。
- 真机核验需确认三个栏目各自的分数、个人记录分页、提交后刷新与原页是否一致。仅对自己确实打算评分的条目点确认。请勿把模拟结果当成账号写入已经成功。

## 公开数据检查

[匿名请求记录](https://github.com/treedlly-coder/doubean-pixel10/actions/runs/52236623801)显示，电影、电视剧、新书集合及各一条移动端详情可取到 JSON 和简介。带电影站来源的电影海报请求返回 JPEG。相同电影的网页请求最终跳转到安全验证站点，响应没有详情字段。该检查仅反映当时构建机的网络结果，没有使用个人账号。脚本报告响应类型和字段，运行成功本身不能证明所有请求成功。

## 构建与真机检查表

Android 编译、单元测试和签名结果以 [对应提交的构建记录](https://github.com/treedlly-coder/doubean-pixel10/actions/workflows/pixel.yml) 为准。模拟页面覆盖登录标记、冲突、公开资料页、站外跳转与同源个人页验证。以下真机行为还需在 Pixel 10 上确认。

| 项目 | 通过条件 |
| --- | --- |
| Android 编译与 JUnit | 调试编译、打包、CatalogTest 和 Release 优化均成功 |
| 安装与升级 | 验签、16 KB 对齐、版本号、旧包覆盖和首次启动分别通过 |
| 公开浏览 | 三个栏目、搜索和详情均有正常结果，返回位置稳定，断网后提示可恢复 |
| 验证码 | 官方网页可完成当次要求的验证，切到短信再返回时仍可继续，不重复发送 |
| 会话 | 个人页记录与当前账号一致，重启后能核验，清除后失效。需同时测失效、取消、断网 |
| 页面与图片 | 测试字体放大、返回手势取消、封面放大与关闭、浅深色切换 |
| 性能 | 分别记录冷启动、滚动帧时间与内存，再采集 Baseline Profile。检查宽色域窗口能否还原 |

未作出 120 fps、HDR 内容显示、AOT 提速或真实登录成功的结论。
