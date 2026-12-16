# 食动管理 · 微信小程序用户端

《基于 SpringBoot 与 RAG 的健康饮食管理与健身平台》的**用户端**，与后端 / PC 管理端仓库 `D:\STUDY\Poject\Capstone\main` 分开管理。

PC 端现在提供管理员登录、用户账号管理和社区内容审核；看板、饮食、健身、推荐、个人中心和社区发布全部由本小程序承载。两端共用同一套 RESTful 接口与 JWT，后端不区分调用方。

## 技术形态

- 原生微信小程序：WXML / WXSS / JavaScript，无框架、无 TypeScript
- 不使用第三方 UI 组件库，不引入 npm 依赖，不做分包
- 不使用微信云开发，全部请求经 `wx.request` 直连自建后端
- 图表使用 `echarts-for-weixin` 的 `ec-canvas`（基于官方代码；`ec-canvas/wx-canvas.js` 补充 `removeEventListener` 空实现，避免 ECharts 5 `dispose` 报错）
- AppID：`wxba5db1eee0702c7e`

## 视觉与交互

- 采用 **V3 · 食动 Plog（Foodie Social）** 暖色方案：页面奶油底 `#FFF7F1`、白色卡片 `#FFFFFF`、浅桃次级面 `#FDF1E9`、正文 `#33221B`、次文字 `#8C7164`、分隔线 `#F5E5D9`，珊瑚橙 `#FF6B4A`（深压 `#E8502E`）为主操作色，紫 `#7C6CF0`、绿 `#22B573`、琥珀 `#F5A623` 作辅助色；整体取自 `main/deliverables/ui-redesign-20261216/v3-foodie-plog.html` 定稿原型。
- 首页为 Plog 杂志结构：日期 + 头像首字问候 → 食物摄影 Hero（真实周期指标贴纸 + 拍照 CTA）→ 三枚数据胶囊 → Bento 快捷区（左侧真实食物照片大卡「拍照记录」，右侧粉「AI 配餐」/ 紫「训练」/ 橙「发 Plog」三张小卡）→ 身体状态卡 → 趋势图表卡；数据口径不变，全部来自 `GET /api/user/dashboard?days=` 与恢复接口。
- 设计令牌集中在 `app.wxss` 的 `page { --... }` 中，各页通过 `var()` 复用；主图素材在 `images/theme/`（`plog-hero.jpg` 同时用于首页 Hero 与登录首屏、`plog-bento.jpg`、`ai-mascot.jpg`、`fitness-hero.jpg`），Bento 图标在 `images/icons/`（Phosphor Fill，MIT，透明 PNG）。
- AI 助手识别：饭团吉祥物头像用于 AI 对话页（`recommendation` 顶栏与助手气泡头像），饭团 + 深色「AI」角标的悬浮球出现在首页、饮食、运动、社区右下角，点击进入 `recommendation`；首页悬浮球在首屏隐藏、下滑后淡入，其余三页滚动时缩成小尺寸、停下后恢复，避免压住 Bento 快捷卡与列表右侧数据。
- 页面标题 48–54rpx/800、卡片标题 32rpx/800、正文 26–28rpx，卡片圆角 32–46rpx；核心触控热区不小于 88rpx；保留原生导航栏（`#FFF7F1` 黑字，五个 tab 页不重复显示导航标题，由页面内大标题承担）与安全区适配，摄像头页面独立全屏深色取景、强调色改珊瑚橙。
- 原生 tabBar：白底、常态 `#B39C90`、选中 `#FF6B4A`，图标换成 Phosphor Fill 实心图标（`chart-bar / bowl-food / barbell / users-three / user`）渲染的 81×81 PNG；目的地为总览、饮食、运动、社区、我的，登录与相机不在 tabBar。
- ECharts 改用暖色主题：白底 tooltip、浅桃网格与坐标轴、珊瑚橙主序列（柱状走 `#FF9A75 → #FF6B4A` 竖向渐变）、紫色 `#7C6CF0` 与琥珀 `#F5A623` 辅助序列，营养素环形图用紫/粉/琥珀三色；多系列图图例统一置于顶部居中、纵轴不再写刻度名称（单位并入系列名），趋势数据按日期升序绘制；`fitness-hero.jpg` 用于运动页摄影主卡，避免明显可识别人脸。

## 目录结构

```
mini/
├── app.js / app.json / app.wxss   tabBar 为实心图标 + 文字 5 项；登录页为启动前置页，不在 tabBar
├── project.config.json            AppID 与编译配置
├── sitemap.json
├── config/env.js                  BASE_URL 与 getBaseUrl()，可用 storage 覆盖便于真机联调
├── api/index.js                   authApi / userApi / dietApi / fitnessApi / recommendationApi
├── utils/
│   ├── request.js                 封装 wx.request：注入 Bearer JWT、解析 {code,message,data}、
│   │                              401 统一提示并跳登录、403 提示无权访问
│   ├── format.js                  formatNumber / formatDateTime / parseJsonList 等
│   ├── dict.js                    餐次、星期、强度文案、情绪标签、活动水平、健身目标枚举
│   └── charts.js                  ECharts 图表配置与 renderChart（ec-canvas 生命周期复用）
├── images/tabbar/                 V3 10 个 81×81 PNG：总览 / 饮食 / 运动 / 社区 / 我的各含常态（暖灰）与选中态（珊瑚橙）
├── images/icons/                  Bento 宫格面性图标 4 个（相机 / 星光 / 哑铃 / 铅笔，Phosphor Fill，MIT）
├── images/theme/                  首页摄影主图、Bento 拍照卡食物图、AI 饭团吉祥物与运动主题图
├── ec-canvas/                     echarts-for-weixin 官方文件（约 994 KB，主包主要体积来源）
├── components/food-picker/        识图降级时使用的「从食物库挑选」浮层
├── scripts/
│   ├── validate.ps1               静态校验
│   ├── test.ps1                   Node 原生逻辑测试
│   ├── gen-c-tabbar-icons.py     旧 C 方案 tabBar 图标生成脚本（历史）
│   └── gen-tabbar-icons.py        旧主题图标脚本，仅保留历史兼容
├── tests/                          format / dict / chat-format 纯逻辑测试（无 npm 依赖）
└── pages/
    ├── login/                     用户名 + 密码登录与注册
    ├── dashboard/                 总览：V3 Plog 首页（问候头、食物摄影 Hero、数据胶囊、Bento 快捷区、身体状态、7/14/30 天趋势、恢复反馈、平台期、AI 悬浮球）
    ├── diet/                      饮食：日期切换、目标对比、按餐次分组、增删改、克隆、套餐模板、报告
    ├── fitness/                   运动：本周恢复、按星期计划、运动打卡、负荷与恢复趋势图
    ├── recommendation/            AI 助手：满高对话流，菜品直接渲染在助手气泡内
    ├── community/                 社区互动：发布、浏览、评论、删除本人动态
    ├── camera/                    拍照识图：自定义导航、全屏取景、餐次选择，拍照后回传推荐页
    └── profile/                   我的：健康档案编辑与退出登录
```

页面目录名与后端业务域一一对应。

## 运行步骤

1. 先启动后端（`main` 仓库的 `scripts\start.ps1`，默认 `http://localhost:8080`），并按需注册一个普通用户。若 8080 无法绑定（Windows 每次重启会重新分配 TCP 保留段，用 `netsh interface ipv4 show excludedportrange protocol=tcp` 查看），改用 `$env:SERVER_PORT='18080'` 启动，并同步修改下一步的地址。
2. 用微信开发者工具导入本目录，AppID 使用 `wxba5db1eee0702c7e`。
3. 后端地址：`config/env.js` 的 `DEFAULT_BASE_URL` 已设为正式 HTTPS 地址 `https://api.shidongfit.online`。本地联调可在开发者工具控制台执行 `wx.setStorageSync('health_base_url', 'http://127.0.0.1:8080')` 临时覆盖，`wx.removeStorageSync('health_base_url')` 恢复正式地址。
4. 勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」。项目自带的 `project.private.config.json` 已写入 `urlCheck: false`，通常无需手动勾选；若该文件缺失或设置被覆盖，再在「详情 → 本地设置」里打开。开发和答辩演示阶段使用局域网直连，不涉及公网域名、备案与 HTTPS 上线。
5. 编译后进入登录页，登录成功即进入健康看板。
6. 可选：语音转文字依赖微信「同声传译」插件。在微信公众平台的「设置 → 第三方设置 → 插件管理」添加该插件，再把插件声明写入 `app.json` 的 `plugins` 节点。未添加插件时页面会自动隐藏麦克风按钮，不影响其他功能。
7. 用到摄像头时，需在微信公众平台「设置 → 服务内容声明 → 用户隐私保护指引」中声明摄像头用途，否则真机首次拍照会被系统拦截。
8. 拍照识图复用后端的 `LLM_BASE_URL` / `LLM_API_KEY`，模型必须支持图片输入；使用 `main/scripts/llm-acceptance.ps1` 做真实验收。模型不可用、调用失败或解析失败时接口返回 `available=false`，小程序自动降级为「从食物库挑选」。

命令行打开项目（需先在「设置 → 安全设置」中打开微信开发者工具的服务端口，否则会提示 IDE service port disabled）：

```powershell
& 'C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat' open --project D:\STUDY\Poject\Capstone\mini
```

## 联调排查

| 现象 | 处理 |
|---|---|
| 提示“无法连接后端服务” | 检查 `config/env.js` 的地址；真机预览不能用 `localhost`，必须是电脑局域网 IP |
| 真机连不上 | 手机需从 5G/蜂窝网络切到与电脑相同的 Wi-Fi；用 `ipconfig` 核对 WLAN IP；确认后端运行并可从局域网访问（默认 8080） |
| 报域名不合法 | 确认已勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」 |
| 登录后立刻被弹回登录页 | Token 失效或后端重启导致密钥变化，重新登录即可 |
| 图表空白 | `ec-canvas` 用 `lazyLoad`，需要数据就绪后再 `init`；确认接口已返回对应序列（`fitnessTrend` 与 `bodyTrend` 只包含有数据的日期） |
| 拍照后提示无法识别 | 后端未配置可用的模型，或模型对这张照片没有识别出食物库中的食物；页面会给出「从食物库挑选」的降级入口 |
| 输入栏没有麦克风按钮 | 微信「同声传译」插件未添加或不可用，页面自动隐藏该按钮 |
| 相机页没有画面 | 需在真机或开发者工具中授权摄像头权限；开发者工具模拟器的相机模拟画面为纯色 |

## 接口依赖

当前使用的后端接口：

- 认证与账号安全：`POST /api/user/auth/login`、`POST /api/user/auth/register`、`POST /api/user/auth/wechat`、`POST /api/user/auth/email/code`、`POST /api/user/auth/password/reset`、`GET|PUT|DELETE /api/user/me`、`PUT /api/user/me/email`、`POST /api/user/me/wechat`
- 看板：`GET /api/user/dashboard?days=`
- 饮食：`GET /api/diet/foods`、`GET|POST /api/diet/records`、`PUT|DELETE /api/diet/records/{id}`、`POST /api/diet/records/{id}/clone`、`POST /api/diet/templates/{id}/apply`、`GET /api/diet/report`
- 拍照识图：`POST /api/diet/vision`，请求体 `{image(base64), mediaType, mealType, recordDate}`，返回 `{available, model, items, unmatched, records, message, source}`；识别出的食物按食物库匹配后直接写入对应餐次，未配置视觉模型或解析失败时 `available=false` 且不写库
- 健身：`GET /api/fitness/exercises`、`GET|PUT /api/fitness/plan`、`GET|POST /api/fitness/records`、`PUT|DELETE /api/fitness/records/{id}`、`GET /api/fitness/summary`、`GET /api/fitness/adjustment`
- 推荐：`GET /api/recommendation/recovery`（健康看板的睡眠-营养-疲劳三角）、`POST /api/recommendation/chat`（AI 助手的唯一数据来源，超时 30 秒；模型额度耗尽或失败时回退本地规则）
- 社区：`GET|POST /api/user/community/posts`、`POST /api/user/community/posts/{id}/comments`、`DELETE /api/user/community/posts/{id}`、`POST /api/user/community/posts/{id}/reports`

接口契约、请求字段与统一响应体 `{code, message, data}` 见 `..\main\docs\API.md`。

后端保留但本端不再调用：`/api/recommendation/daily`、`/api/recommendation/plateau`、`/api/recommendation/knowledge`。推荐页已收敛为一个对话流，每日方案、知识依据与平台期分别通过对话结果、气泡内推荐依据文字与看板平台期卡体现。

## 验收

- 静态校验：执行 `powershell -File scripts\validate.ps1`，覆盖根配置 JSON、页面文件完整性、tabBar 一致性与图标文件存在性、自定义组件路径、JS 语法、相对 import 解析、WXML 标签与大括号配平、WXSS 括号配平、WXML 表达式不含函数调用、`wx:key` 不使用下标，以及 WXML 绑定处理函数是否存在。
- 逻辑测试：执行 `powershell -File scripts\test.ps1`，使用 Node 内置测试运行器覆盖格式化、体脂显示、JSON 容错、百分比边界、日期显示、枚举、强度文案和助手回复分段，共 11 项，不引入 npm 依赖。
- 人工验收清单见 `..\main\docs\TESTING.md` 第 5.2 节。
- 2026-12-16 已完成 V3「食动 Plog」微信开发者工具模拟器动态验收（iPhone 15 Pro Max、基础库 3.17.3）：8 个页面、登录/注册/找回态、5 个 tab 页、AI 助手、相机页、社区有帖/503 失败态、ECharts 5 图与 FAB 两态均通过。最终截图与图表导出见 `..\main\work\v3-ui-acceptance-20261216\`。
- 本轮代码审查修复：原生 `button` 默认 184px 宽度导致饮食「编辑/克隆/删除」溢出与个人页自定义添加按钮过宽；注册/找回态表单与登录 Hero 重叠；`ec-canvas` 缺少 `removeEventListener` 导致 `dispose` 报错；tab 切回时饮食/社区 FAB 可能停留在缩小态。修复后动态几何检查全部在屏内、控制台 0 error。
- 历史：2026-12-15 完成 C 方案微信开发者工具模拟器验收；该视觉方案已由 V3 替代，历史截图见 `..\main\work\device-preview-20261214\c-theme\`，验收结论见 `..\main\docs\TESTING.md` 第 5.7 节。
- 接口可用性由 `..\main\scripts\smoke-test.ps1` 覆盖（16 步，包含本小程序依赖的全部接口、社区发布/审核/举报/评论/删除、账号注销与令牌失效，其中拍照识图按是否配置视觉模型分别断言写入撤销链路与降级不写库）。
- 真实 DeepSeek 文本与视觉模型已通过验收；仍需手机扫码完成真机摄像头取景、隐私授权和不同机型安全区实测。真实用户在线体验、线上准确率和更大规模标注统一列为后续工作。
- 独立 GitHub Actions 工作流位于 `.github/workflows/ci.yml`；公开作品集仓库的 `mini/` 目录推送后，远端会自动执行静态校验与 11 项逻辑测试。本地 `mini/` 目录本身未初始化 Git remote，因此本机通过 `main/scripts/ci.ps1` 执行统一门禁。
