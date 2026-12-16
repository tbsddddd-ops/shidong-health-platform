# 部署说明

> 本文描述本地开发、答辩演示与通用 Jar 启动。正式 HTTPS 公网部署、腾讯云轻量服务器、Nginx、systemd、备份和上线开关见 [DEPLOY-TENCENT-LIGHTHOUSE.md](DEPLOY-TENCENT-LIGHTHOUSE.md)。

## 1. 环境要求

- JDK 1.8 及以上（本项目已在 JDK 17 编译运行验证；用较旧的 JDK 8 运行且需要接入大语言模型时，按 4.1 节补充信任库）
- Maven 3.8 及以上
- Node.js 18 及以上、npm
- MySQL 8.0，字符集使用 `utf8mb4`
- 微信开发者工具（运行小程序用户端；版本需支持 `ec-canvas` 自定义组件与 `glass-easel` 组件框架）

## 2. 数据库配置

数据库连接只从环境变量读取，密码不得写入 `application.yml`、脚本或源码。

```powershell
$env:DB_HOST='localhost'
$env:DB_PORT='3306'
$env:DB_NAME='biye'
$env:DB_USERNAME='root'
$env:DB_PASSWORD='你的数据库密码'
$env:DB_USE_SSL='false'                         # 正式部署建议设为 true 并提供有效证书
$env:DB_ALLOW_PUBLIC_KEY_RETRIEVAL='true'      # 关闭 SSL 的本地 MySQL 需要；开启 SSL 后可设为 false
$env:JWT_SECRET='至少32字节的随机密钥'
$env:ADMIN_INITIAL_PASSWORD='至少12位的初始管理员密码'  # 仅首次建库且管理员不存在时需要
```

首次启动时：

1. JDBC URL 通过 `createDatabaseIfNotExist=true` 创建数据库。
2. `src/main/resources/db/schema.sql` 创建六张核心表及 `email_verification_code`、`ai_usage`、`ai_budget_month`、`community_report` 辅助表；旧库由 `DatabaseMigration` 幂等补齐 `sys_user` 新字段与索引。
3. `src/main/resources/db/data.sql` 写入食物、套餐和运动字典种子数据。
4. 管理员不存在时，`BootstrapDataInitializer` 使用 `ADMIN_INITIAL_PASSWORD` 创建 `admin`；未配置或短于12位时启动失败，不会写入固定默认密码。

如果数据库账号没有建库权限，需先由管理员创建 `DB_NAME` 对应的数据库，再在该数据库中执行 `src/main/resources/db/schema.sql`。初始化脚本不再写死库名。

## 3. 构建可执行 Jar

在项目根目录执行：

```powershell
mvn clean package
```

Maven 会自动执行：

1. `npm install`
2. `npm run build`
3. 将 `frontend/dist` 复制到 `target/classes/static`
4. 运行后端测试并打包 Spring Boot 可执行 Jar

`frontend/dist` 是 PC 管理端的产物（仅管理员登录与用户账号管理）。小程序代码包由微信开发者工具单独编译与上传，不进入 Jar。

若只验证后端：

```powershell
mvn '-Dskip.frontend=true' test
```

若只验证前端：

```powershell
cd frontend
npm ci
npm test
npm run build
```

最终产物：

```text
target/health-fitness-platform-1.0.0.jar
```

## 4. 启动与访问

```powershell
java -jar target\health-fitness-platform-1.0.0.jar
```

默认地址：`http://localhost:8080`

可选运行参数：

```powershell
$env:SERVER_PORT='8080'
$env:SERVER_ADDRESS='0.0.0.0'
$env:JWT_SECRET='至少32字节的随机密钥'
$env:JWT_EXPIRE_HOURS='24'
# 可选：AI 配额、微信登录/内容安全、SMTP 邮箱验证码
$env:AI_DAILY_REQUESTS='10'
$env:AI_MONTHLY_COST_LIMIT_YUAN='100'
$env:AI_RESERVATION_YUAN='0.05'
$env:WECHAT_MINI_APP_ID='wxba5db1eee0702c7e'
$env:WECHAT_MINI_APP_SECRET='你的微信 AppSecret'
$env:MAIL_HOST='smtp.exmail.qq.com'
$env:MAIL_USERNAME='你的发件账号'
$env:MAIL_PASSWORD='你的 SMTP 授权码'
$env:MAIL_FROM='你的发件邮箱'
$env:COMMUNITY_ENABLED='true'
$env:COMMUNITY_SECURITY_REQUIRED='false'
java -jar target\health-fitness-platform-1.0.0.jar
```

源码不再提供 JWT 默认密钥。直接运行 Jar 前必须设置 `JWT_SECRET`；`scripts\start.ps1` 在未设置时会生成本次运行使用的临时随机密钥，重启后旧登录令牌失效。正式部署必须显式配置固定密钥。

安全控制：`AdminController` 的管理员权限按数据库当前角色检查；登录接口对“客户端地址 + 用户名”实施 5 次/5 分钟的单实例失败限流，超限返回 429；Web 响应带 CSP、`X-Content-Type-Options`、`X-Frame-Options`、`Referrer-Policy` 和权限策略，HTTPS 请求另带 HSTS。数据库 SSL 通过 `DB_USE_SSL` 显式开启。

`server.address` 默认绑定 `0.0.0.0`（可用 `SERVER_ADDRESS` 覆盖），小程序在局域网内可直接访问 `http://<电脑局域网IP>:8080`（用 `ipconfig` 查看该 IP）；若连不上请检查 Windows 防火墙是否放行 8080 端口。

Windows 每次重启会重新分配 TCP 保留段，用 `netsh interface ipv4 show excludedportrange protocol=tcp` 查看；若 8080 落入保留段，非管理员进程无法绑定，此时用 `$env:SERVER_PORT='18080'`（或其它可用端口）启动，并同步修改小程序 `config/env.js` 的 `DEFAULT_BASE_URL` 与防火墙放行规则。

PC 端现在提供管理员登录、用户账号管理和社区内容审核；用户端请改用微信小程序，见 4.2。

### 4.1 接入大语言模型（可选）

生成层的地址、密钥与模型名只从环境变量读取，不写入源码或配置默认值；留空时推荐解释改用本地模板，功能保持可用。

```powershell
$env:LLM_BASE_URL='https://api.deepseek.com'   # OpenAI 兼容接口地址，无需带 /chat/completions
$env:LLM_API_KEY='你的接口密钥'
$env:LLM_MODEL='deepseek-chat'
$env:LLM_TIMEOUT_MS='20000'
# 可选：拍照识图专用的多模态模型，留空则回落 LLM_MODEL
$env:LLM_VISION_MODEL='你的多模态模型名'
$env:LLM_VISION_TIMEOUT_MS='30000'
java -jar target\health-fitness-platform-1.0.0.jar
```

配置成功后，`/api/recommendation/chat` 的 `replySource` 与 `/api/recommendation/daily` 的 `knowledge.explanationSource` 均返回 `大语言模型 API`；调用失败或超时会回落到本地模板，接口始终可用。

拍照识图 `POST /api/diet/vision` 复用同一套 `LLM_BASE_URL` / `LLM_API_KEY`，需要**能接受图片输入的模型**：把模型名填在 `LLM_VISION_MODEL`，留空则回落到 `LLM_MODEL`。模型不支持图片、调用失败或解析失败时接口返回 `available=false`，小程序端自动降级为「从食物库挑选」。`LLM_VISION_TIMEOUT_MS` 默认 30000。

真实模型是否可用必须单独验收，不能由 Mock 或降级结果推断。启动真实模型后，用普通测试账号执行：

```powershell
$env:LLM_TEST_USERNAME='验证用普通账号'
$env:LLM_TEST_PASSWORD='验证用普通账号密码'
powershell -File scripts\llm-acceptance.ps1
```

脚本要求对话 `replySource=大语言模型 API`、识别 `source=大语言模型视觉识别`，并自动撤销识图写入的饮食记录。未配置真实密钥或模型不支持视觉时，脚本会失败；不得把本地模板或食物库降级结果当作模型验收通过。

若启动日志出现 `PKIX path building failed`，说明运行平台的 JDK/JRE 自带 `cacerts` 缺少接口站点证书链上的 CA（较旧的 JDK 8 常见）。此时用 `scripts/llm-truststore.ps1` 生成独立信任库，并用启动参数指向它；该脚本只导入接口站点证书链上的公开 CA，不关闭证书校验。

```powershell
powershell -File scripts\llm-truststore.ps1 -LlmHost api.deepseek.com
java "-Djavax.net.ssl.trustStore=$env:LOCALAPPDATA\biyesheji\llm-truststore.jks" "-Djavax.net.ssl.trustStorePassword=changeit" -jar target\health-fitness-platform-1.0.0.jar
```

使用 `scripts/start.ps1` 时无需手动执行上述两步：检测到生成层已配置而信任库不存在时，脚本会先自动生成再挂载。

### 4.2 运行微信小程序用户端

小程序代码在独立目录 `D:\STUDY\Poject\Capstone\mini`，AppID 为 `wxba5db1eee0702c7e`。

1. 用微信开发者工具导入该目录。
2. 后端地址在 `config/env.js` 的 `DEFAULT_BASE_URL`，默认是 `http://127.0.0.1:8080`。真机预览时用 `wx.setStorageSync('health_base_url', 'http://电脑局域网IP:8080')` 临时覆盖，不要把个人内网 IP 写入仓库。
3. 勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」。项目自带的 `project.private.config.json` 已写入 `urlCheck: false`，通常无需手动勾选；若该文件缺失或设置被覆盖，再在「详情 → 本地设置」里打开。
4. 编译后进入登录页，注册一个普通用户即可体验全部用户端功能。
5. 可选：语音转文字依赖微信「同声传译」插件，在公众平台「设置 → 第三方设置 → 插件管理」添加后把声明写入 `app.json` 的 `plugins` 节点；未添加时页面自动隐藏麦克风按钮。
6. 用到摄像头时，在公众平台「设置 → 服务内容声明 → 用户隐私保护指引」中声明摄像头用途，否则真机首次拍照会被系统拦截。

也可以用命令行打开项目（需先在「设置 → 安全设置」中打开微信开发者工具的服务端口，否则 `cli.bat` 会提示 IDE service port disabled）：

```powershell
& 'C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat' open --project D:\STUDY\Poject\Capstone\mini
```

`wx.request` 不受浏览器同源策略约束，因此后端 CORS 白名单维持原有 PC 开发端口即可，无需为小程序放宽。本地开发与答辩演示可继续使用局域网直连；正式公开上线、域名备案、HTTPS、微信 request 合法域名和社区/UGC 开关按腾讯云部署清单执行。

## 5. 部署验收

后端与接口：

1. 访问 `http://localhost:8080`，确认 PC 管理端静态资源由内嵌容器返回，页面只有管理员登录入口。
2. 用 `admin` 和 `ADMIN_INITIAL_PASSWORD` 登录管理端，在用户管理中检查分页搜索/启停账号，在内容审核中检查分页筛选和审核。
3. 确认普通用户访问 `/api/user/admin/**` 返回 `403`；非 ADMIN 角色无法进入管理端页面。
4. 确认无 Token 或失效 Token 访问受保护接口时返回 `401`。
5. 设置 `ADMIN_PASSWORD` 后运行 `scripts\smoke-test.ps1`，确认 16 步接口冒烟全部通过；脚本不再内置管理员默认密码。

小程序用户端（微信开发者工具模拟器 + 真机）：

6. 注册并登录，确认 401 时自动跳回登录页。
7. 健康看板：7/14/30 天切换，4 张指标卡、5 张图表（含睡眠-营养-疲劳三角关联）与平台期提示正常。
8. 饮食管理：录入、修改、删除、克隆、套餐模板一键录入、营养报告与优化建议正常。
9. 健身管理：按星期增删改计划、运动打卡（含 RPE/酸痛/睡眠/情绪标签/恢复日）、本周恢复反馈与趋势图正常。
10. 个性化推荐：每日方案、规则校验条、知识库折叠面板、对话式推荐（含缺失字段提示与档案回写提示）、平台期检测正常。
11. 个人中心：保存健康档案、退出登录正常。
12. 真机验证局域网直连（把 `DEFAULT_BASE_URL` 换成电脑局域网 IP）与不同机型下的页面适配。

## 6. 备份、CI 与外部待验项

数据库备份：

```powershell
$env:DB_PASSWORD='数据库密码'
powershell -File scripts\backup-mysql.ps1

# 只检查 mysqldump 与目标，不连接数据库、不写文件
powershell -File scripts\backup-mysql.ps1 -ValidateOnly
```

备份默认写入 `backups/<库名>-<时间>.sql`，使用 `--single-transaction --routines --triggers`，密码通过 `MYSQL_PWD` 临时传递，不进入命令行参数。`backups/` 已忽略，不提交 Git。

本地全项目 CI：

```powershell
powershell -File scripts\ci.ps1
```

该脚本依次运行后端与 PC 测试/构建、生产依赖 high/critical 审计、小程序静态校验和 11 项逻辑测试。主仓库与 `mini/` 当前是两个相邻目录，且 `mini/` 尚未初始化 Git；推送到公开 GitHub 作品集前，应通过安全导出流程把两端整理到同一展示仓库，或分别建立独立仓库和 CI。

真实 DeepSeek 文本与视觉调用已于 2026-12-14 通过验收；微信公众平台 UGC 场景声明已提交，隐私保护指引后台显示已更新。仍需手机扫码完成带摄像头的微信真机实测；远端 GitHub 仓库创建/推送后独立小程序 CI 才会实际运行。真实用户在线实验、线上准确率和更大规模用户标注统一列为后续工作。

2026-12-14 的本地验收已使用 DeepSeek 真实接口通过文本与视觉调用；小程序公众平台已提交 UGC 场景声明，隐私保护指引后台显示已更新。真机还需用手机扫描 `work\device-preview-20261214\preview-qr.png` 确认摄像头与实际安全区。管理员既有密码轮换见 `scripts\rotate-admin-password.ps1`，DPAPI 加密凭据保存在 `work\credentials\` 且不进入 Git。

## 7. 日志与停止

- 日志默认输出到控制台，级别由 `logging.level.com.gzgs.health` 控制。
- 前台运行时按 `Ctrl+C` 停止。
- 后台服务运行时根据操作系统进程管理工具停止对应 Java 进程。
- 数据结构采用幂等建表和种子数据，重复启动不会重复插入食物和运动字典。
