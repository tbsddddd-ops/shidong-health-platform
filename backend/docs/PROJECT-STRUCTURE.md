# 项目结构说明（PROJECT-STRUCTURE）

> 本文件是项目的导航总览。**新开对话开始工作前请先读本文件**，需要业务细节时再读根目录 `README.md` 与 `docs/API.md`。
> 最后更新：2026-09-23

## 1. 项目概览

| 项 | 内容 |
| --- | --- |
| 项目名 | 健康饮食管理与健身平台 |
| 来源 | 严格依据《基于SpringBoot与RAG的健康饮食管理与健身平台的设计与实现》开题报告实现 |
| 架构 | Spring Boot 单体分层，按用户 / 饮食 / 健身 / 推荐 / 社区五大业务域组织，社区归入 user 包 |
| 交付形态 | 双端：用户端为原生微信小程序（`D:\STUDY\Poject\Capstone\mini`），PC 端承载用户与社区后台管理 |
| 启动入口 | `http://localhost:8080`（PC 管理端：管理员登录、用户管理、社区内容审核） |
| 初始管理员 | 用户名 `admin`；首次建库时密码来自 `ADMIN_INITIAL_PASSWORD`，源码不内置默认密码 |
| 数据库 | MySQL 8.0，库名默认 `biye` |

## 2. 技术栈

- **后端**：JDK 1.8 兼容源码、Spring Boot 2.7.18、MyBatis-Plus 3.5.5、JWT、MySQL 8.0
- **PC 管理端**（`frontend/`）：Vue.js 2.7.16、Vue Router 3.6.5、Element UI 2.15.14、Axios 1.7.9、Vite 5.4.11、Vitest 2.1.8，包含用户管理与内容审核
- **微信小程序用户端**（`D:\STUDY\Poject\Capstone\mini`）：原生 WXML / WXSS / JavaScript（无框架、无 npm 依赖、无第三方 UI 组件库），`wx.request` 直连自建后端，图表使用 `echarts-for-weixin` 的 `ec-canvas`
- **部署**：PC 管理端构建产物打入 Spring Boot 可执行 Jar，默认端口 `8080`；小程序代码包由微信开发者工具单独管理

> 已移除的旧依赖：`react`、`react-dom`、`three`、`@react-three/fiber`、`gsap`、`@vitejs/plugin-react`（仅旧落地页与动效使用）与 PC 端 `echarts`（可视化统一由小程序 `ec-canvas` 承载）。

## 3. 顶层目录

| 路径 | 体积 | 作用 |
| --- | --- | --- |
| `src/` | 0.14 MB | 后端 Java 源码（见第 4 节） |
| `frontend/` | 207 MB | Vue 2.7 PC 管理端工程（见第 5.1 节），其中 `node_modules` 占主要体积 |
| `..\mini` | — | 微信小程序用户端（独立目录，见第 5.2 节） |
| `pom.xml` | — | Maven 构建配置，前端构建通过插件绑定到 `package` 阶段 |
| `README.md` | — | 技术栈、业务范围、六张核心表、快速启动与测试说明 |
| `数据库密码和用户名.txt` | — | 本地数据库凭据（不要提交到远端仓库） |
| `.gitignore` | — | 忽略 `target/`、`frontend/node_modules/`、`frontend/dist/`、`.env`、`*.log` 等 |
| `.git/` | 154.9 MB | Git 仓库历史 |
| `docs/` | 14.4 MB | 项目文档与截图（见第 8 节） |
| `deliverables/` | 4.4 MB+ | 已入库：`evaluation/` 关键评测材料与原始截图；`defense_ppt/`、`redesign-20261215/`、`ui-redesign-20261216/` 为本地答辩/设计参考，不随主仓库提交 |
| `scripts/` | — | 启动、测试、CI、备份、冒烟与模型验收脚本（见第 7 节） |
| `.github/workflows/ci.yml` | — | 当前 Git 仓库内后端真实 MySQL 测试与 PC 管理端测试/构建/依赖审计 |
| `work/` | 17.6 MB | 本地开发过程产物（默认忽略、不进入 Git）：界面验证截图（`ui-screenshots`、`ui-mobile`、`landing-validation`、`prompt-*-validation`）与设计参考素材 `reference-assets` |
| `target/` | 62.8 MB | Maven 构建产物，含可执行 Jar（**可再生成**） |

> 说明：根目录曾经存在的 `tmp/`（441 MB 无头浏览器调试 profile 与截图）已于 2026-09-17 删除；它是纯临时产物，需要时可重建，不要提交。
> 同日一并清理了 work/ 下的旧版本备份、运行日志与一次性 .cjs 验证脚本。

## 4. 后端结构（`src/`）

```
src/
├── main/
│   ├── java/com/gzgs/health/
│   │   ├── common/          公共返回体、异常处理、工具类
│   │   ├── config/          MyBatis-Plus、跨域、静态资源等配置
│   │   ├── security/        JWT 生成校验与登录拦截器
│   │   ├── user/            用户模块：注册登录、健康档案、数据看板、用户状态管理、社区动态与审核
│   │   ├── diet/            饮食模块：饮食录入、宏量营养素核算、每日营养报告、历史克隆、套餐模板、拍照识图
│   │   ├── fitness/         健身模块：健身计划、运动打卡、MET 消耗核算、RPE / 酸痛 / 睡眠 / 情绪反馈
│   │   ├── recommendation/  推荐模块：对话式档案抽取、协同过滤、口味与目标融合、营养规则校验、菜品级组餐与用量求解、冷启动、恢复三角、平台期检测
│   │   │   └── rag/         检索增强生成：知识库加载与切分、内存向量索引与检索、营养规则引擎、大语言模型调用、RAG 链路编排
│   │       （每个业务包内均为 controller / service / mapper / entity 四层）
│   └── resources/
│       ├── application.yml  端口、数据源、JWT、AI 配额、微信/邮件、社区开关与 MyBatis-Plus 配置
│       ├── knowledge/nutrition_knowledge.txt  菜品营养知识库资料（膳食指南条款、参考摄入量区间）
│       ├── knowledge/recipe_library.txt       菜谱库（55 道复合菜品：类型、菜系、口味、餐次槽位、基准配方克数）
│       ├── knowledge/food_profile.txt         食材微量营养素与结构过敏原档案（进入知识索引与忌口过滤）
│       ├── db/food-dictionary-seed.sql        食物字典种子数据（936 条，随 data.sql 一并加载）
│       ├── db/schema.sql    核心表、辅助表和字段定义
│       └── db/data.sql      初始数据（食物字典、运动字典等）
└── test/java/com/gzgs/health/   28 个测试类（当前 98 项）：饮食、拍照识图、健身与目标方案、受限选菜、240+120 例双推荐评测、MockMvc、真实 MySQL 关键链路、推荐主流程、对话式推荐、知识索引、营养规则、RAG、社区、账号安全、AI 配额、JWT、用户
```

关键配置（`application.yml`）：

- 地址与端口 `${SERVER_ADDRESS:0.0.0.0}`、`${SERVER_PORT:8080}`；正式部署必须设置 `SERVER_ADDRESS=127.0.0.1`
- 数据源 `jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/${DB_NAME:biye}`，账号 `${DB_USERNAME:root}`，密码 `${DB_PASSWORD}`（**无默认值，必须用环境变量提供**）
- `spring.sql.init.mode=always`，每次启动执行 `schema.sql` 与 `data.sql`
- JWT 密钥 `${JWT_SECRET}`（无默认值），有效期 `${JWT_EXPIRE_HOURS:24}` 小时；`sys_user.token_version` 用于重置密码后使旧令牌失效
- 生成层 `${LLM_BASE_URL}`、`${LLM_API_KEY}`、`${LLM_MODEL}`、`${LLM_TIMEOUT_MS:8000}`（可选，地址与模型默认空；留空时推荐链路改用本地模板生成解释）；视觉识别层 `${LLM_VISION_MODEL}`（留空回落 `LLM_MODEL`）、`${LLM_VISION_TIMEOUT_MS:30000}`，只被拍照识图使用
- 配额 `${AI_DAILY_REQUESTS:10}`、`${AI_MONTHLY_COST_LIMIT_YUAN:100}`、`${AI_ALERT_PERCENT:80}`、`${AI_RESERVATION_YUAN:0.05}`；模型不可用、失败或超额均回退本地规则
- 微信与邮件 `${WECHAT_MINI_APP_ID}`、`${WECHAT_MINI_APP_SECRET}`、`${MAIL_HOST}`、`${MAIL_USERNAME}`、`${MAIL_PASSWORD}`、`${MAIL_FROM}`；`${COMMUNITY_ENABLED}` 与 `${COMMUNITY_SECURITY_REQUIRED}` 控制社区开放和内容安全
- MyBatis-Plus 开启下划线转驼峰、逻辑删除字段 `deleted`

## 5. 前端结构（双端）

用户端已迁移到原生微信小程序，PC 端收敛为后台管理，两端共用同一套 RESTful 接口与 JWT。

### 5.1 PC 管理端（`frontend/`）

```
frontend/
├── index.html
├── vite.config.js
├── package.json / package-lock.json
├── public/            brand-mark.svg
├── dist/              构建产物（可再生成）
├── node_modules/      依赖（可重装）
└── src/
    ├── main.js           应用入口
    ├── App.vue           根组件
    ├── api/              接口层：http.js（Axios 实例与拦截器）、modules.js（authApi + adminApi）
    ├── router/           路由表 index.js（`/login` 为唯一公开路由，`/` 重定向到 `/admin/users`）与守卫测试
    ├── layout/           AppLayout.vue 管理端框架（左侧导航 + 顶栏 + 退出登录）
    ├── views/            LoginForm.vue（管理员登录）、AdminUsers.vue（用户查询/启停）、AdminPosts.vue（社区审核与举报处理）
    ├── components/       DataTablePanel.vue、PageIntro.vue
    ├── plugins/          Element UI 按需注册（element.js）
    ├── utils/            format.js、responsive.js
    └── styles/           global.css 全局样式
```

已移除的旧前端资产：面向用户的落地页、登录注册页和用户业务页面，以及仅被它们使用的图表与动效组件。PC 管理端不再依赖 `echarts`。

`/login` 是唯一公开路由，未登录或已登录但角色不是 `ADMIN` 的访问一律回登录页；`/` 重定向到 `/admin/users`。

### 5.2 微信小程序用户端（`D:\STUDY\Poject\Capstone\mini`）

小程序与后端仓库分开管理，用微信开发者工具导入，代码包不进入 Jar：

```
mini/
├── app.js / app.json / app.wxss   C「专业运动实验室」深色令牌；tabBar 为总览 / 饮食 / 运动 / 社区 / 我的五项；登录页与相机页不在 tabBar
├── project.config.json            AppID wxba5db1eee0702c7e
├── sitemap.json
├── config/env.js                  BASE_URL 与 getBaseUrl()，可用 storage 覆盖便于真机联调
├── api/index.js                   authApi / userApi / dietApi / fitnessApi / recommendationApi / communityApi
├── utils/
│   ├── request.js                 封装 wx.request：注入 Bearer JWT、解析 {code,message,data}、
│   │                              401 统一提示并跳登录、403 提示无权访问
│   ├── format.js                  formatNumber / formatDateTime / parseJsonList 等
│   ├── dict.js                    餐次、星期、强度文案、情绪标签、活动水平、健身目标枚举
│   └── charts.js                  ECharts 图表配置与 renderChart（深色轴、网格、tooltip，荧光绿/电光蓝/暖橙系列）
├── images/tabbar/                 10 个 81×81 PNG：总览 / 饮食 / 运动 / 社区 / 我的各含常态与选中态
├── ec-canvas/                     echarts-for-weixin 官方文件（ec-canvas.js/wxml/wxss、wx-canvas.js、echarts.js）
├── components/food-picker/        识图降级时使用的“从食物库挑选”浮层
├── scripts/
│   ├── validate.ps1               静态校验：配置 JSON、页面文件、tabBar 一致性与图标文件存在性、组件路径、
│   │                              JS 语法、WXML/WXSS 配平、相对 import、WXML 表达式与处理函数绑定
│   ├── test.ps1                   Node 原生逻辑测试（当前 11 项）
│   └── gen-c-tabbar-icons.py      C 方案 tabBar 图标生成脚本
├── README.md                      小程序用户端的运行说明、接口依赖与联调排查
└── pages/
    ├── login/                     用户名密码、注册、微信一键登录、邮箱验证码找回
    ├── dashboard/                 健康看板：7/14/30 天切换、指标卡、5 张 ec-canvas 图、恢复反馈、平台期
    ├── diet/                      饮食管理：日期切换、目标对比、按餐次列表、增删改、克隆、套餐模板、报告
    ├── fitness/                   健身管理：按星期计划、运动打卡、本周恢复反馈、负荷与恢复趋势图
    ├── recommendation/            AI 助手：整页对话流，Markdown 回复与菜品卡直接渲染在助手气泡内
    ├── community/                 食动社区：发布、浏览、评论、举报、删除本人动态
    ├── camera/                    拍照识图：自定义导航、全屏取景、餐次选择，拍照后回传推荐页
    └── profile/                   我的：健康档案、邮箱/微信绑定、退出登录与账号注销
```

页面目录名与后端业务域一一对应。小程序不使用第三方 UI 组件库、不引入 npm、不做分包、不使用微信云开发，全部请求经 `wx.request` 直连自建后端。

## 6. 六张核心数据表

| 表 | 用途 |
| --- | --- |
| `sys_user` | 用户、健康档案、目标、偏好、健身计划、身体数据历史 |
| `food_dictionary` | 食物营养字典与套餐模板 |
| `diet_record` | 饮食记录及冗余营养值 |
| `exercise_dictionary` | 运动类型、强度与 MET 值 |
| `fitness_record` | 健身打卡、恢复反馈与计划快照 |
| `community_post` | 社区动态、JSON 评论、审核状态与审核备注 |

辅助表：`email_verification_code`（邮箱验证码）、`ai_usage`（模型 token/估算费用）、`ai_budget_month`（月度并发预算预占）、`community_report`（举报队列）。`sys_user` 另含邮箱、微信 OpenID/UnionID 和令牌版本字段。

## 7. 构建、运行与测试

数据库环境变量（密码不落盘）：

```powershell
$env:DB_HOST='localhost'; $env:DB_PORT='3306'; $env:DB_NAME='biye'
$env:DB_USERNAME='root';  $env:DB_PASSWORD='你的数据库密码'
```

Maven 不在 PATH 时，本机可用完整路径：

```
mvn.cmd
```

`scripts/` 下提供的脚本：

| 脚本 | 作用 |
| --- | --- |
| `start.ps1` | 启动 Jar；需 `DB_PASSWORD`，未配置 `JWT_SECRET` 时生成本次运行的临时随机密钥；支持 `-AdminInitialPassword`、生成层参数和 TLS 信任库 |
| `llm-truststore.ps1` | 为生成层接口准备 JVM 信任库：以当前 JDK/JRE 的 `cacerts` 为底，导入接口站点证书链上的 CA（参数 `-LlmHost`，默认输出 `%LOCALAPPDATA%\biyesheji\llm-truststore.jks`） |
| `package.ps1` | 前端 `npm ci` + `npm run build`，再执行 Maven 打包 |
| `test.ps1` | 后端单元测试（`-Dskip.frontend=true test`） |
| `ci.ps1` | 全项目本地 CI：后端与 PC 测试/构建、生产依赖审计、小程序静态校验与逻辑测试 |
| `backup-mysql.ps1` | 使用 `mysqldump` 备份到 `backups/`，密码仅通过 `MYSQL_PWD` 临时传递；支持 `-ValidateOnly` |
| `llm-acceptance.ps1` | 使用普通测试账号验证真实文本模型与视觉模型调用，自动撤销识图写入记录 |
| `rotate-admin-password.ps1` | 生成随机管理员密码、BCrypt 更新并保存当前用户 DPAPI 加密凭据 |
| `show-admin-credential.ps1` | 仅在当前 Windows 用户会话中解密显示管理员凭据 |
| `smoke-test.ps1` | 16 步接口冒烟；覆盖社区举报和账号注销，管理员密码必须通过参数或 `ADMIN_PASSWORD` 提供 |
| `performance-smoke.ps1` | 基础性能压测，需先设置 `ACCESS_TOKEN`（参数 `-Requests`，默认 30） |

手动命令：

```powershell
# 构建（前端 + 后端）
mvn clean package

# 运行
java -jar target\health-fitness-platform-1.0.0.jar

# 后端测试 / 前端测试与构建
mvn -Dskip.frontend=true test
cd frontend; npm.cmd test; npm.cmd run build
```

## 8. 文档索引（`docs/`）

| 文件 | 内容 |
| --- | --- |
| `API.md` | 接口清单与请求字段 |
| `DESIGN.md` | 设计说明 |
| `DEPLOYMENT.md` | MySQL 8 部署与可执行 Jar 验收 |
| `USER_MANUAL.md` | 用户操作手册 |
| `TESTING.md` | 测试范围、基础性能测试与验收清单 |
| `PERFORMANCE.md` | 性能测试数据 |
| `ALGORITHM_EXPERIMENT.md` | 协同过滤候选生成、知识库检索增强与营养规则区间校验的推荐链路说明与对照实验方案 |
| `SUMMARY.md` | 项目总结 |
| `screenshots/` | 界面截图 |
| `PROJECT-STRUCTURE.md` | **本文件** |

## 9. 维护约定

- **可再生成、不要提交**：`target/`、`frontend/node_modules/`、`frontend/dist/`、临时截图与调试 profile。
- **凭据**：数据库密码只通过环境变量 `DB_PASSWORD` 提供；`数据库密码和用户名.txt` 与 `.env` 不入库。
- **安全默认值**：JWT 密钥必须来自 `JWT_SECRET`；首次管理员密码来自 `ADMIN_INITIAL_PASSWORD`；本地凭据文件和 `.tmp-crop-img*.png` 已加入 `.gitignore`，不删除用户文件但避免误提交。
- **业务边界**：微信一键登录及既有账号绑定已实现；其他第三方登录、智能设备接入、点赞/关注/私信、消息推送、微服务、Redis、消息队列、在线支付、广告、医疗诊断仍不在范围内，不要自行扩展。
- **双端形态**：用户端功能只在小程序（`D:\STUDY\Poject\Capstone\mini`）实现，PC 端（`frontend/`）保留管理员登录、用户账号管理和社区内容审核。新增用户侧功能请写进小程序，不要再往 PC 端加用户业务页面。
- **接口契约**：小程序与 PC 管理端共用同一套 RESTful 接口与 JWT，后端默认不区分调用方。新增能力优先做成两端通用的接口（如 `POST /api/diet/vision` 由小程序调用、结果仍复用既有饮食记录表），避免为某一端另起一套数据。
- **文档同步**：目录结构或运行方式发生变化时，请更新本文件。
- **完整整改记录**：见 `docs/HARDENING-2026-12-14.md`。
