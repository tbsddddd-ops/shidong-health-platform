# 健康饮食管理与健身平台

本项目严格依据《基于SpringBoot与RAG的健康饮食管理与健身平台的设计与实现》开题报告实现。系统采用 Spring Boot 单体分层架构，按用户、饮食、健身、推荐、社区五大业务域组织代码；用户管理与系统管理归入用户模块，不引入报告之外的业务功能。个性化推荐模块实现「协同过滤候选生成 → 知识库检索增强 → 营养规则区间校验与候选降权/替换 → 受限大模型在安全候选中选菜排序并生成可溯源解释」的检索增强生成链路，最终输出复合菜品并给出每道菜每种食材的克数；模型越界、重复、非法或调用失败时由确定性规则整单回退。小程序端的「AI 菜谱推荐」页把这条链路整体收敛为一个对话流，用一句自然语言收集身高、体重、口味与忌口，抽取结果经白名单校验后写回个人档案，菜品直接渲染在助手气泡内。饮食模块另提供拍照识图；健身模块支持手工计划和目标化每周方案预览；社区模块支持用户发布动态、评论，以及管理员审核。

系统按报告要求交付双端形态：**用户端为原生微信小程序**（独立代码目录 `..\mini`），**PC 端承载后台管理**，包括管理员登录、用户账号查询/启停、社区内容审核和举报处理。两端共用同一套 RESTful 接口与 JWT 认证，后端不区分调用方。PC 管理端使用中性灰阶与翡翠绿令牌；小程序采用 **V3 · 食动 Plog** 暖色方案（页面 `#FFF7F1`、卡片 `#FFFFFF`、珊瑚橙 `#FF6B4A`，辅以紫/绿/琥珀），两端按屏幕形态分别维护视觉令牌。

## 技术栈

- 后端：JDK 1.8 兼容源码、Spring Boot 2.7.18、MyBatis-Plus 3.5.5、JWT、MySQL 8.0
- PC 管理端（`frontend/`）：Vue.js 2.7、Vue Router 3.6、Element UI 2.15、Vite 5，承载管理员登录、用户管理和社区内容审核
- 微信小程序用户端（`D:\STUDY\Poject\Capstone\mini`）：原生 WXML/WXSS/JavaScript，用 `wx.request` 直连自建后端，图表使用 `echarts-for-weixin` 的 `ec-canvas`；不使用第三方 UI 组件库、不引入 npm 依赖、不使用微信云开发
- 部署：PC 管理端构建产物打入 Spring Boot 可执行 Jar，默认端口 `8080`；小程序代码包由微信开发者工具单独管理，不进入 Jar
- 知识库：`src/main/resources/knowledge/nutrition_knowledge.txt` 提供膳食指南条款与营养素参考摄入量区间，`recipe_library.txt` 提供 55 道复合菜品配方，配合 `food_dictionary` 的食材营养值，在应用内切分、向量化并建立内存检索索引，不引入外部向量库或分布式中间件
- 生成层（可选）：`LLM_BASE_URL`、`LLM_API_KEY`、`LLM_MODEL`、`LLM_TIMEOUT_MS`；默认每用户每日 10 个模型请求、全局自然月估算费用上限 100 元，超额或失败自动回退本地规则。未配置时由本地模板生成可溯源解释，不发起外部调用。拍照识图另有 `LLM_VISION_MODEL`（留空回落 `LLM_MODEL`）与 `LLM_VISION_TIMEOUT_MS`（默认 30000），模型必须支持图片输入；模型不可用或调用失败时识图返回 `available=false`，小程序降级为从食物库手动挑选。真实模型效果需用 `scripts/llm-acceptance.ps1` 单独验收。若运行平台的 JDK/JRE 版本较旧、自带 `cacerts` 缺少接口站点根证书，用 `scripts/llm-truststore.ps1` 生成独立信任库（`scripts/start.ps1` 会自动检测并生成），证书校验保持开启

## 业务范围

1. 用户模块：注册登录、JWT 统一认证、健康档案、健康数据看板、用户状态管理。
2. 饮食模块：饮食录入、宏量营养素自动核算、每日营养报告、饮食优化建议、历史记录克隆、套餐模板一键录入、训练日与休息日碳水适配。
3. 健身模块：健身计划、运动打卡、MET 运动消耗核算、增肌/减脂/维持方案建议、RPE、肌肉酸痛、睡眠、情绪标签、连续疲惫调整。
4. 推荐模块：对话式档案收集、菜品营养知识库与检索、协同过滤、口味与健身目标融合、营养规则降权/替换、菜品级食材克数、受限大模型选菜排序与可溯源解释、冷启动、睡眠-营养-疲劳三角、14 天平台期检测，以及饮食 240 例/运动 120 例固定离线评测。
5. 社区模块：用户发布动态、浏览已审核内容、评论和删除本人动态；管理员按待审核/已通过/未通过筛选并执行审核。

## 六张核心表

- `sys_user`：用户、健康档案、目标、偏好、健身计划、身体数据历史
- `food_dictionary`：食物营养字典与套餐模板
- `diet_record`：饮食记录及冗余营养值
- `exercise_dictionary`：运动类型、强度与 MET 值
- `fitness_record`：健身打卡、恢复反馈与计划快照
- `community_post`：社区动态、JSON 评论、审核状态与审核备注

公共上线能力另使用三张辅助表，不改变上述六张核心业务表边界：

- `email_verification_code`：邮箱验证码摘要、用途、过期时间与尝试次数
- `ai_usage`：用户、请求类型、模型 token 与估算费用
- `community_report`：动态举报、处理状态与管理员处理时间

`sys_user` 在原有字段上增加 `email`、`wechat_openid`、`wechat_unionid` 与 `token_version`；旧库由 `DatabaseMigration` 幂等补列。

## 快速启动

1. 安装并启动 MySQL 8.0。
2. 设置数据库环境变量。密码不会写入源码或配置默认值。

```powershell
$env:DB_HOST='localhost'
$env:DB_PORT='3306'
$env:DB_NAME='biye'
$env:DB_USERNAME='root'
$env:DB_PASSWORD='你的数据库密码'
$env:JWT_SECRET='至少32字节的随机密钥'
# 仅首次建库、管理员不存在时需要；至少12位
$env:ADMIN_INITIAL_PASSWORD='你的管理员初始密码'
$env:DB_USE_SSL='false'   # 正式部署建议开启并使用有效证书
$env:AI_DAILY_REQUESTS='10'
$env:AI_MONTHLY_COST_LIMIT_YUAN='100'
$env:COMMUNITY_ENABLED='true'              # 核心版部署可先设为 false
$env:COMMUNITY_SECURITY_REQUIRED='false'   # 正式开放社区建议设为 true
```

3. 构建并运行。需要接入大语言模型时，再设置生成层环境变量；不设置则由本地模板生成可溯源解释。

```powershell
mvn.cmd clean package

# 可选：接入 OpenAI 兼容接口
$env:LLM_BASE_URL='https://api.deepseek.com'
$env:LLM_API_KEY='你的接口密钥'
$env:LLM_MODEL='deepseek-chat'

# 可选：微信登录/内容安全与邮箱验证码；未配置时接口明确返回 503
$env:WECHAT_MINI_APP_ID='wxba5db1eee0702c7e'
$env:WECHAT_MINI_APP_SECRET='你的微信小程序 AppSecret'
$env:MAIL_HOST='smtp.exmail.qq.com'
$env:MAIL_USERNAME='你的发件账号'
$env:MAIL_PASSWORD='你的 SMTP 授权码'
$env:MAIL_FROM='你的发件邮箱'

java -jar target\health-fitness-platform-1.0.0.jar
```

4. 用浏览器打开 `http://localhost:8080`，这是 PC 管理端，提供管理员登录、用户账号管理和社区内容审核。

首次启动自动执行 `schema.sql` 和 `data.sql`。管理员不存在时，系统使用 `ADMIN_INITIAL_PASSWORD` 创建初始管理员：

```text
用户名：admin
密码：由 ADMIN_INITIAL_PASSWORD 提供（源码不再内置默认密码）
```

`scripts\start.ps1` 在未设置 `JWT_SECRET` 时会为本次运行生成临时随机密钥；正式部署必须显式配置固定密钥。普通用户可在小程序登录页使用绑定邮箱验证码重置密码，重置后旧 JWT 因令牌版本变化立即失效；管理员密码仍通过受控运维脚本轮换。

既有数据库可用 `scripts\rotate-admin-password.ps1` 轮换管理员密码，脚本生成随机密码、BCrypt 更新并用 DPAPI 加密保存到 `work/credentials/admin-credential.clixml`；需要本机查看时由本人运行 `scripts\show-admin-credential.ps1`。

### 微信小程序用户端

用户端功能（总览、饮食、运动、社区、我的与 AI 助手）由原生小程序承载，PC 端不提供这些页面。tabBar 为 **总览 / 饮食 / 运动 / 社区 / 我的**五项 C 风格图标 + 文字；AI 助手由首页主卡与悬浮入口进入，相机页从 AI 助手进入：

1. 用微信开发者工具导入 `D:\STUDY\Poject\Capstone\mini`，AppID 使用 `wxba5db1eee0702c7e`。
2. 后端地址在 `config/env.js` 的 `DEFAULT_BASE_URL`，正式版本默认使用 `https://api.shidongfit.online`。本地模拟器联调时，在开发者工具控制台执行 `wx.setStorageSync('health_base_url', 'http://127.0.0.1:8080')` 临时覆盖（`wx.removeStorageSync('health_base_url')` 恢复正式地址）。
3. 勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」。项目自带的 `project.private.config.json` 已写入 `urlCheck: false`，通常情况下无需手动勾选；若该文件缺失或设置被覆盖，再在「详情 → 本地设置」里手动打开。开发与答辩演示阶段使用局域网直连，不涉及公网域名与 HTTPS。
4. 编译后进入登录页（启动前置页，不在 tabBar 内），用自行注册的普通账号登录，登录成功后进入健康看板。
5. 语音转文字依赖微信「同声传译」插件，添加后把声明写入 `app.json` 的 `plugins` 节点；未添加时输入栏自动隐藏麦克风按钮。拍照需在公众平台「用户隐私保护指引」中声明摄像头用途。
6. 拍照识图复用后端的 `LLM_BASE_URL` / `LLM_API_KEY`，需要模型支持图片输入；配置后用 `scripts\llm-acceptance.ps1` 做真实文本与视觉验收。模型不可用时按设计降级为从食物库手工选择，不得把降级结果当成模型验收通过。

## 测试

```powershell
# 后端单元测试、JWT 权限测试
mvn.cmd '-Dskip.frontend=true' test

# 前端路由范围测试与生产构建
cd frontend
npm.cmd test
npm.cmd run build

# 接口冒烟测试（需先启动后端；覆盖小程序依赖的全部接口与管理员链路）
$env:ADMIN_PASSWORD='当前管理员密码'
powershell -File scripts\smoke-test.ps1

# 小程序静态校验与逻辑测试
powershell -File ..\mini\scripts\validate.ps1
powershell -File ..\mini\scripts\test.ps1

# 全项目本地 CI（后端、PC 管理端、依赖审计、小程序）
powershell -File scripts\ci.ps1
```

当前后端自动化测试覆盖饮食营养核算、套餐拆解、历史克隆、训练日/休息日目标闭合、MET 消耗、连续疲惫调整、目标运动方案、协同过滤相似度与邻居判定、结构化过敏过滤、冷启动、营养规则校验、缺失食物组、恢复三角、14 天平台期、知识库切分与检索排序、菜品级组餐与食材克数、全天烹调油与脂肪供能比修正、受限模型选菜回退、240+120 例双推荐评测、MockMvc、真实 MySQL 关键链路、注册登录、微信绑定、密码重置令牌失效、AI 配额、JWT、登录限流、安全响应头、管理员初始化、分页与社区举报/审核，共 100 项（本轮全量执行 100/100 通过；真实 MySQL 集成测试需要 `DB_PASSWORD`）。

PC 管理端由 Vitest 覆盖路由范围、admin-only 守卫行为、Element UI 注册和共享组件，共 5 个测试文件 14 项；生产依赖审计无 high/critical。小程序有静态校验与 11 项 Node 原生逻辑测试（含助手回复分段）。`scripts/smoke-test.ps1` 对已启动的服务执行 16 步接口冒烟，覆盖小程序依赖的全部接口、目标运动方案、拍照识图、输入校验、越权与未登录断言、管理员用户管理、社区举报/审核以及账号注销与令牌失效。

真实用户在线实验列为后续工作；当前报告的是固定离线评测与工程验证结果，不声明线上真实用户准确率。

## 文档

- `docs/API.md`：接口清单与请求字段
- `docs/PROJECT-STRUCTURE.md`：后端、PC 管理端与小程序用户端的目录结构
- `docs/DEPLOYMENT.md`：MySQL 8 部署与可执行 Jar 验收
- `docs/DEPLOY-TENCENT-LIGHTHOUSE.md`：腾讯云轻量服务器生产部署与外部条件清单
- `docs/EXTERNAL-ACTIONS-STEP-BY-STEP-20261216.md`：实名认证、服务器、备案、SSL、微信、邮件、DeepSeek、COS、GitHub 的逐步操作手册
- `docs/DESIGN.md`：PC 管理端与小程序 V3 食动 Plog 设计规范（C 方案为历史记录）
- `docs/USER_MANUAL.md`：小程序用户端操作手册与管理员操作手册
- `docs/TESTING.md`：测试范围、基础性能测试与验收清单
- `docs/ALGORITHM_EXPERIMENT.md`：协同过滤候选生成、知识库检索增强与营养规则区间校验的推荐链路说明与对照实验方案
- `docs/HARDENING-2026-12-14.md`：安全、分页、依赖、CI、备份与外部验收整改记录
- `docs/WECHAT-PRIVACY-GUIDE.md`：微信隐私保护指引与 UGC 场景声明对照稿
- `docs/SUMMARY.md`：按时间排列的交付与整改记录

## 导出公开作品集

投递简历或发布 GitHub 展示仓库前，不要直接提交当前完整工作目录。运行安全导出脚本，只复制白名单源码、文档、设计稿和最终截图，并自动扫描个人路径、旧内网 IP、疑似 API Key 与私钥：

```powershell
powershell -File scripts\export-showcase.ps1 -Destination ..\showcase-output\shidong-showcase
```

目标目录必须尚不存在。导出结果中的 `backend/` 与 `mini/` 保持相对结构，并自带排除构建产物、日志和本地配置的 `.gitignore` 及统一 CI 工作流。

## 明确不在范围内

微信一键登录与既有账号绑定已实现；其他第三方登录、智能设备接入、社交点赞/关注/私信、外部消息推送、微服务、Redis、消息队列、在线支付、广告和医疗诊断仍不在范围内。用户端只提供原生小程序形态，不再提供 PC 端用户业务页面。
