# 食动管理 · 微信小程序用户端

《基于 SpringBoot 与 RAG 的健康饮食管理与健身平台》的**用户端**，与后端 / PC 管理端仓库 `D:\STUDY\Poject\Capstone\main` 分开管理。

PC 端现在提供管理员登录、用户账号管理和社区内容审核；看板、饮食、健身、推荐、个人中心和社区发布全部由本小程序承载。两端共用同一套 RESTful 接口与 JWT，后端不区分调用方。

## 技术形态

- 原生微信小程序：WXML / WXSS / JavaScript，无框架、无 TypeScript
- 不使用第三方 UI 组件库，不引入 npm 依赖，不做分包
- 不使用微信云开发，全部请求经 `wx.request` 直连自建后端
- 图表使用 `echarts-for-weixin` 的 `ec-canvas`（`ec-canvas/` 目录为官方文件原样入库）
- AppID：`wxba5db1eee0702c7e`

## 视觉与交互

- 采用 **C · 专业运动实验室**深色方案：页面 `#0B1012`、卡片 `#11191D`、次级面 `#182328`，主文字 `#F3F7F4`，荧光绿 `#C7F464` 作为唯一高亮主操作色，电光蓝 `#4EA5FF` 与暖橙 `#FFB466` 用于图表辅助系列。
- 设计令牌集中在 `app.wxss` 的 `page { --... }` 中，各页通过 `var()` 复用；摄影主卡用于首页 AI 与登录首屏，避免明显可识别人脸。
- 页面标题 50–54rpx/700、卡片标题 31rpx/650、正文 26rpx，核心触控热区不小于 88rpx；保留原生导航栏与安全区适配，摄像头页面独立全屏取景。
- tabBar 目的地为总览、饮食、运动、社区、我的；AI 助手由首页摄影主卡和右下角悬浮入口进入，登录与相机均不在 tabBar。
- ECharts 沿用原有实例生命周期，坐标与网格使用深色中性阶，主系列荧光绿，辅助系列电光蓝/暖橙，tooltip 使用深色面板。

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
├── images/tabbar/                 C 方案 10 个 81×81 PNG：总览 / 饮食 / 运动 / 社区 / 我的各含常态与选中态
├── ec-canvas/                     echarts-for-weixin 官方文件（约 994 KB，主包主要体积来源）
├── components/food-picker/        识图降级时使用的「从食物库挑选」浮层
├── scripts/
│   ├── validate.ps1               静态校验
│   ├── test.ps1                   Node 原生逻辑测试
│   ├── gen-c-tabbar-icons.py      C 方案 tabBar 图标生成脚本
│   └── gen-tabbar-icons.py        旧主题图标脚本，仅保留历史兼容
├── tests/                          format / dict / chat-format 纯逻辑测试（无 npm 依赖）
└── pages/
    ├── login/                     用户名 + 密码登录与注册
    ├── dashboard/                 总览：摄影 AI 主卡、悬浮入口、身体指标、7/14/30 天趋势、恢复反馈与平台期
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
3. 配置后端地址：`config/env.js` 的 `DEFAULT_BASE_URL` 默认是 `http://127.0.0.1:8080`，适用于微信开发者工具模拟器。真机预览时不要修改已提交文件，在开发者工具控制台执行 `wx.setStorageSync('health_base_url', 'http://电脑局域网IP:8080')` 临时覆盖；`wx.removeStorageSync('health_base_url')` 可恢复默认。正式发布改为已备案 HTTPS 域名。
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
- 2026-12-15 已完成 C 方案微信开发者工具模拟器验收，覆盖登录、总览、饮食、运动、社区、AI 助手、我的、拍照、食物选择面板与相机帮助浮层；截图见 `..\main\work\device-preview-20261214\c-theme\`，验收结论见 `..\main\docs\TESTING.md` 第 5.7 节。
- 接口可用性由 `..\main\scripts\smoke-test.ps1` 覆盖（16 步，包含本小程序依赖的全部接口、社区发布/审核/举报/评论/删除、账号注销与令牌失效，其中拍照识图按是否配置视觉模型分别断言写入撤销链路与降级不写库）。
- 真实 DeepSeek 文本与视觉模型已通过验收；仍需手机扫码完成真机摄像头取景、隐私授权和不同机型安全区实测。真实用户在线体验、线上准确率和更大规模标注统一列为后续工作。
- 独立 GitHub Actions 工作流位于 `.github/workflows/ci.yml`；当 `mini/` 建立远程仓库并推送后，远端会自动执行静态校验与 11 项逻辑测试。当前目录尚未配置 Git remote，因此本机通过 `main/scripts/ci.ps1` 执行统一门禁。
