# 食动外部条件逐项操作手册（2026-12-16）

本手册只覆盖代码之外的账号、云资源、第三方密钥、部署、审核和仓库发布动作。每一步都给出操作位置、命令、成功标准和常见失败原因。控制台菜单名称可能随腾讯云或微信公众平台改版略有变化，但需要填写的内容不变。

## 开始前先准备

把下面 6 个值写到自己的密码管理器中，不要写进聊天截图、Git 或普通文本文件：

| 项目 | 你的值 | 用在哪里 |
|---|---|---|
| 正式域名 | `api.yourdomain.com` | DNS、SSL、Nginx、微信 request 合法域名 |
| 服务器公网 IP | 腾讯云轻量服务器详情页 | SSH、DNS A 记录 |
| 数据库密码 | 自行生成 20 位以上随机密码 | `/etc/shidong/api.env` 和 MySQL 用户 |
| JWT 密钥 | `openssl rand -base64 48` 生成 | `/etc/shidong/api.env` |
| 微信 AppSecret | 公众平台生成/重置 | `/etc/shidong/api.env` |
| DeepSeek API Key | DeepSeek 控制台创建 | `/etc/shidong/api.env` |

推荐上线顺序：**腾讯云与域名 → 备案 → 服务器和数据库 → 后端 HTTPS → 微信平台与小程序上传 → 邮件、DeepSeek、备份和监控 → GitHub 作品集**。社区先关闭；主体迁移和 UGC 条件确认后再开启。

## 当前执行状态（2026-12-16）

### 已完成（当前生产仍在旧服务器）

- 腾讯云服务器已重装为 Ubuntu 22.04，SSH 密钥登录和 22/80/443 防火墙已配置。
- MySQL 8 已创建 `biye` 库与专用用户，仅监听 `127.0.0.1:3306`。
- 后端 Jar 已部署为 `shidong-api` systemd 服务，监听 `127.0.0.1:8080`，本地 HTTP 返回 200。
- JWT 密钥已重新生成；初始管理员密码已轮换为 BCrypt 哈希，旧令牌失效。
- `/etc/shidong/api.env` 权限为 `600 root:root`，行内临时管理员变量已删除。
- DeepSeek API Key 已写入服务器并完成真实调用：`replySource=大语言模型 API`，`ai_usage` 记录 token 与估算费用，`ai_budget_month.reserved` 正常归零。
- 微信 AppSecret 已写入服务器，开发者工具真实 `wx.login` 已登录成功并进入总览页；验收账号已注销。
- 163 邮箱 SMTP 已登录并实发测试邮件成功。
- 域名 `shidongfit.online` 已购买并正常，`api.shidongfit.online` 当前由权威 DNS 解析回旧生产服务器 `111.230.136.120`。
- Let's Encrypt HTTPS 证书已由 Certbot 签发并启用自动续期。
- 公网 Nginx 只转发 `/api/`，`/api/user/admin/` 与 `/` 返回 404；PC 管理端只通过 SSH 隧道访问本地 8080。
- GitHub 公开作品集已清理重建，历史中不含三套视觉方案、密钥或个人路径，CI 通过。
- 新服务器 `106.55.247.108` 已完成 JDK、MySQL、Nginx、SSH 密钥与防火墙准备；后端 Jar、systemd 配置、私有环境配置和最新数据库快照已复制并校验。新后端已启动为预演环境，并复制现有 TLS 证书用于新 IP 直连验收：HTTP 返回 301，HTTPS 下 `/api/user/me` 返回 401、管理后台与根路径返回 404。新服务器当前尚未承载生产 DNS 流量。
- 新旧服务器均已安装每日 MySQL 自动备份（03:20 执行、随机延迟、保留 7 天、gzip 校验、600 权限），并完成真实恢复演练：本地与 COS 最新生产备份还原的 10 张表逐表记录数均与正式库一致。
- COS 私有桶 `shidong-mysql-backup-1333675094` 已配置最小权限 CAM 子用户 `shidong-cos-backup`、30 天生命周期和 COS CLI；旧生产服务器当前上传 `shidong-mysql/`，新预演服务器通过 `/etc/shidong/backup.env` 暂停 COS 上传，避免预演数据混入。
- 新旧服务器均已安装每 5 分钟健康检查：检查 `shidong-api`、Nginx、MySQL、后端 HTTP、根分区、可用内存、TLS 证书和最近一次完整备份（26 小时阈值）；异常与恢复时发送邮件，已验证备份过期告警和恢复邮件。

### 迁移阻塞项（必须先完成）

- 腾讯云备案控制台当前显示“首次备案 - 审核中”，进度为腾讯云审核中、待提交管局；在管局审核通过前不能把生产 DNS 正式切到新服务器。
- 预演环境已使用从旧服务器迁移的现有证书完成 HTTPS 验证；备案通过并切换 DNS 后，再在新服务器重新运行 Certbot 以建立本机自动续期。
- 备案通过后：停止旧后端并做最后一次数据库导出，覆盖导入新库，启动新后端并完成本地 200/401/404 检查，再将 `api.shidongfit.online` 切到新 IP，最后在新服务器重新签发 HTTPS 并做公网验收。

### 待完成（上线审核）

- 网站 ICP 备案已提交，正在等待腾讯云审核与管局审核；小程序备案仍需在微信公众平台完成并等待审核。
- 微信公众平台还需把 `https://api.shidongfit.online` 加入 request 合法域名并更新隐私保护指引。
- 小程序代码仍需上传版本并提交微信审核。
- COS 异地备份已完成；正式切到新服务器后，将 `/etc/shidong/backup.env` 的 `BACKUP_UPLOAD_ENABLED` 在新服务器改为 `true`，并停用旧服务器。

### 下一步可独立完成

- 微信隐私保护指引在公众平台的最终提交
- 微信 request 合法域名配置与小程序提审
- 备案通过后的生产切换与 COS 上传开关迁移

## 第 1 步：腾讯云实名认证、服务器和域名

### 1.1 实名认证

1. 登录腾讯云控制台，进入“账号中心 → 实名认证”。
2. 个人或企业主体按页面提示完成认证；企业主体后续更适合开通社区 UGC。
3. 成功标准：账号中心显示“已实名认证”。

### 1.2 购买轻量应用服务器

1. 进入“轻量应用服务器 → 新建实例”。
2. 地域选择离主要用户较近的中国大陆地域。中国大陆实例用于后续 ICP 备案。
3. 镜像选择 **Ubuntu 22.04 LTS**。
4. 套餐至少 **2 核 2GB、40GB 系统盘**；预算允许可选 2 核 4GB。
5. 设置 SSH 密钥登录。若只能用密码，使用强密码并妥善保存。
6. 创建后在实例详情页记录公网 IP，记为 `<SERVER_IP>`。
7. 成功标准：腾讯云控制台实例状态为“运行中”，本机可执行 `ssh ubuntu@<SERVER_IP>` 登录（腾讯云 Ubuntu 镜像默认用户名按控制台显示为 `ubuntu`）。

### 1.3 配置轻量服务器防火墙

在“轻量应用服务器 → 实例 → 防火墙”中保留/添加：

| 协议 | 端口 | 来源 | 用途 |
|---|---:|---|---|
| TCP | 22 | 尽量只填写你的当前公网 IP | SSH 管理 |
| TCP | 80 | `0.0.0.0/0` | HTTP 跳转 HTTPS、证书校验 |
| TCP | 443 | `0.0.0.0/0` | HTTPS 业务入口 |

**不要放行 8080 或 3306。** 后端只监听服务器本机 8080，MySQL 只监听本机 3306。

### 1.4 购买域名并配置 DNS

1. 在“域名注册”购买或准备一个域名，完成域名实名认证。
2. 进入“DNS 解析 DNSPod → 添加记录”。
3. 添加记录：
   - 主机记录：`api`（如果完整域名是 `api.yourdomain.com`）
   - 记录类型：`A`
   - 记录值：`<SERVER_IP>`
   - TTL：600
4. 本机检查：`nslookup api.yourdomain.com`，应返回 `<SERVER_IP>`。
5. 成功后把完整域名记为 `<DOMAIN>`。

## 第 2 步：ICP 备案与小程序备案

### 2.1 网站 ICP 备案

1. 进入腾讯云“网站备案”控制台，选择刚才的轻量服务器作为备案实例。
2. 按页面填写主体信息、网站负责人信息、网站名称、域名 `<DOMAIN>` 和用途。
3. 上传证件并完成人脸核验，提交腾讯云初审。
4. 按短信/控制台提示完成工信部短信核验。
5. 等待管局审核；审核通过后在页面底部放置备案号并链接到工信部备案系统。
6. 成功标准：腾讯云备案控制台显示“备案成功”，`<DOMAIN>` 在工信部可查询。

### 2.2 公安联网备案

ICP 通过后按全国互联网安全管理服务平台要求提交网站信息；是否需要公安备案、办理时限和展示方式以当地公安机关及腾讯云页面提示为准。

### 2.3 微信小程序备案

1. 登录微信公众平台小程序后台。
2. 进入“设置 → 基本设置/小程序备案”，按页面填写主体、负责人、小程序信息并上传资料。
3. 等待平台及通信管理部门审核。
4. 成功标准：公众平台小程序备案状态为“备案成功”。小程序备案与网站 ICP 备案是两个流程，两个都要完成。

## 第 3 步：服务器初始化与 MySQL

以下命令在 `ssh ubuntu@<SERVER_IP>` 中执行；需要管理员权限的命令都已带 `sudo`。

### 3.1 安装运行环境

```bash
sudo apt update
sudo apt install -y openjdk-17-jre-headless mysql-server nginx cron rsync curl
sudo systemctl enable --now mysql nginx
java -version
mysql --version
nginx -v
```

成功标准：Java、MySQL 8、Nginx 均显示版本，`systemctl status` 为 active。

### 3.2 创建应用目录

```bash
sudo useradd --system --home /opt/shidong --shell /usr/sbin/nologin shidong || true
sudo mkdir -p /opt/shidong/app /opt/shidong/logs /etc/shidong /etc/nginx/ssl
sudo chown -R shidong:shidong /opt/shidong
sudo chmod 750 /etc/shidong
sudo chmod 755 /etc/nginx/ssl
```

### 3.3 创建数据库和专用用户

先生成两个不同的随机密码：一个给 `shidong` 数据库账号，一个给自己备份恢复使用。执行：

```bash
sudo mysql
```

在 MySQL 提示符下执行，尖括号内容替换成真实密码：

```sql
CREATE DATABASE IF NOT EXISTS biye CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'shidong'@'127.0.0.1' IDENTIFIED BY '<数据库密码>';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON biye.* TO 'shidong'@'127.0.0.1';
FLUSH PRIVILEGES;
EXIT;
```

说明：应用首次启动会执行幂等建表/增量迁移，因此启动账号需要 `CREATE/ALTER/INDEX`；它没有 `DROP` 和 `GRANT OPTION` 权限。不要使用 root 作为应用连接账号。

### 3.4 限制 MySQL 监听本机

```bash
sudo grep -R "bind-address" /etc/mysql
```

若 `mysqld.cnf` 中不是 `127.0.0.1`，执行 `sudo nano /etc/mysql/mysql.conf.d/mysqld.cnf`，设置为：

```ini
bind-address = 127.0.0.1
```

然后执行：

```bash
sudo systemctl restart mysql
ss -lntp | grep 3306
```

成功标准：输出显示 `127.0.0.1:3306`，不能显示 `0.0.0.0:3306` 或 `*:3306`。

## 第 4 步：本机构建并上传后端

在 Windows 本机项目目录执行：

```powershell
cd D:\STUDY\Poject\Capstone\main
powershell -File scripts\package.ps1
Test-Path .\target\health-fitness-platform-1.0.0.jar
```

成功标准：`Test-Path` 返回 `True`。然后上传 Jar 和部署模板：

```powershell
scp .\target\health-fitness-platform-1.0.0.jar ubuntu@<SERVER_IP>:/tmp/
scp -r .\deploy ubuntu@<SERVER_IP>:/tmp/shidong-deploy
```

回到服务器：

```bash
sudo install -o shidong -g shidong -m 640 /tmp/health-fitness-platform-1.0.0.jar /opt/shidong/app/health-fitness-platform-1.0.0.jar
ls -l /opt/shidong/app/
```

## 第 5 步：填写生产环境变量

只在服务器上填写真实密钥：

```bash
sudo cp /tmp/shidong-deploy/env.example /etc/shidong/api.env
sudo chmod 600 /etc/shidong/api.env
sudo chown root:root /etc/shidong/api.env
sudo nano /etc/shidong/api.env
```

逐项修改：

- `DB_PASSWORD`：第 3.3 步创建的数据库密码。
- `DB_ALLOW_PUBLIC_KEY_RETRIEVAL=true`：本机回环连接 MySQL 8 默认认证需要；不要对公网数据库使用此设置。
- `JWT_SECRET`：用 `openssl rand -base64 48` 生成，至少 32 字节；设置后不要反复更改，否则用户会全部掉线。
- `LLM_API_KEY`：DeepSeek Key；未配置则 AI 自动使用本地规则。
- `WECHAT_MINI_APP_ID`：保持 `wxba5db1eee0702c7e`。
- `WECHAT_MINI_APP_SECRET`：公众平台 AppSecret，见第 8 步。
- `MAIL_HOST/PORT/USERNAME/PASSWORD/FROM`：企业邮 SMTP，见第 9 步。
- `COMMUNITY_ENABLED=false`：核心版先关闭社区。
- `COMMUNITY_SECURITY_REQUIRED=true`：未来开放社区时保持开启。
- 首次使用空数据库启动时，临时在文件末尾增加 `ADMIN_INITIAL_PASSWORD=<至少12位随机密码>`；首次启动并确认管理员创建后，删除这一行并重启服务。

检查文件权限：

```bash
sudo stat -c '%a %U:%G %n' /etc/shidong/api.env
```

成功标准：`600 root:root`。不要执行会把该文件打印到屏幕的命令，不要复制进 Git。

## 第 6 步：安装 SSL 证书、systemd 和 Nginx

### 6.1 申请并上传 SSL 证书

1. 腾讯云“SSL 证书管理 → 申请免费证书”，绑定 `<DOMAIN>`。
2. 按提示添加 DNS 验证记录并等待证书签发。
3. 下载 **Nginx 类型**证书压缩包，里面应有两个文件：
   - `<DOMAIN>_bundle.crt`
   - `<DOMAIN>.key`
4. 本机上传到服务器：

```powershell
scp <DOMAIN>_bundle.crt <DOMAIN>.key ubuntu@<SERVER_IP>:/tmp/
```

5. 服务器安装：

```bash
sudo install -o root -g root -m 644 /tmp/<DOMAIN>_bundle.crt /etc/nginx/ssl/<DOMAIN>_bundle.crt
sudo install -o root -g root -m 600 /tmp/<DOMAIN>.key /etc/nginx/ssl/<DOMAIN>.key
```

如果证书文件名与 Nginx 模板不同，修改配置中的两个 `ssl_certificate` 路径即可，不要改权限为 777。

### 6.2 安装 systemd 服务

```bash
sudo cp /tmp/shidong-deploy/systemd/shidong-api.service /etc/systemd/system/shidong-api.service
sudo systemctl daemon-reload
sudo systemctl enable --now shidong-api
sudo systemctl status shidong-api --no-pager
```

首次启动会在 MySQL 中创建核心表、辅助表和初始管理员。若启动失败，执行 `sudo journalctl -u shidong-api -n 100 --no-pager` 查看原因。

### 6.3 配置 Nginx HTTPS

```bash
sudo cp /tmp/shidong-deploy/nginx/shidong.conf /etc/nginx/sites-available/shidong.conf
sudo nano /etc/nginx/sites-available/shidong.conf
```

把两处 `api.example.com` 改成 `<DOMAIN>`，把证书路径改成实际文件名。然后：

```bash
sudo ln -sf /etc/nginx/sites-available/shidong.conf /etc/nginx/sites-enabled/shidong.conf
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t
sudo systemctl restart nginx
```

成功标准：

```bash
curl -I https://<DOMAIN>/
sudo ss -lntp | grep -E ':(80|443|8080|3306)'
```

`https://<DOMAIN>/` 返回 HTTP 200；8080 和 3306 只能显示 `127.0.0.1`，不能显示公网地址。

## 第 7 步：配置 DeepSeek 和 AI 配额

1. 登录 DeepSeek 开放平台，完成账号/计费设置并创建 API Key。API Key 只允许在服务器 `/etc/shidong/api.env` 中保存。
2. 在 `/etc/shidong/api.env` 中填写：

```dotenv
LLM_BASE_URL=https://api.deepseek.com
LLM_API_KEY=<DeepSeek Key>
LLM_MODEL=deepseek-chat
LLM_TIMEOUT_MS=20000
AI_DAILY_REQUESTS=10
AI_MONTHLY_COST_LIMIT_YUAN=100
AI_ALERT_PERCENT=80
AI_INPUT_COST_PER_MILLION=2
AI_OUTPUT_COST_PER_MILLION=8
AI_RESERVATION_YUAN=0.05
```

3. 单价默认值只是预算估算参数，不是模型服务商报价承诺。在 DeepSeek 控制台核对当前计费单价，按每百万 token 的人民币价格更新 `AI_INPUT_COST_PER_MILLION` 与 `AI_OUTPUT_COST_PER_MILLION`。
4. 重启后端：

```bash
sudo systemctl restart shidong-api
sudo journalctl -u shidong-api -n 100 --no-pager
```

5. 用小程序登录普通测试账号，在 AI 助手连续发送 1–2 条完整问题；聊天结果应包含菜品或明确缺项提示，不应出现接口 500。
6. 在服务器验证用量记录：

```bash
sudo mysql -e "USE biye; SELECT user_id, usage_date, request_type, model, prompt_tokens, completion_tokens, estimated_cost FROM ai_usage ORDER BY id DESC LIMIT 10; SELECT * FROM ai_budget_month;"
```

7. 如需验证额度保护，可在维护窗口临时设 `AI_DAILY_REQUESTS=2`，重启并连续发 3 条，第三次应回退本地规则；测试后恢复 `10` 并重启。不要为了测试把月度上限改大。
8. 成功标准：日志出现模型成功或自动回退说明；`ai_usage` 有 token/估算费用；`ai_budget_month.reserved` 在请求结束后回到 0 或接近 0，`spent` 累加估算费用。

## 第 8 步：配置微信登录和公众平台

### 8.1 获取 AppSecret

1. 登录微信公众平台小程序后台，确认 AppID 为 `wxba5db1eee0702c7e`。
2. 进入“开发 → 开发管理 → 开发设置 → 开发者 ID”，生成或重置 **AppSecret**；只复制到密码管理器和服务器环境文件。
3. 服务器中更新 `WECHAT_MINI_APP_SECRET=<AppSecret>`，执行 `sudo systemctl restart shidong-api`。
4. 如果重置了 AppSecret，旧值立即失效，要同步更新服务器，否则微信登录和内容安全会返回 503。

### 8.2 配置服务器合法域名

1. 进入“开发管理 → 开发设置 → 服务器域名”。
2. 在 **request 合法域名** 添加 `https://<DOMAIN>`，不要带 `/api` 路径，不要使用 IP 或 HTTP。
3. 当前项目不使用 web-view、上传文件直传或 WebSocket，不需要额外填写无关域名。
4. 在微信开发者工具“详情 → 本地设置”中取消“不校验合法域名”后，仍能完成登录和首页请求才算配置成功。

### 8.3 更新隐私保护指引

1. 进入“设置 → 服务内容声明 → 用户隐私保护指引”，以服务器最新仓库中的 `backend/docs/WECHAT-PRIVACY-GUIDE.md` 为核对清单。
2. 核实并填写：
   - 摄像头/拍摄照片：仅在用户点击拍照识图时使用，照片不落库。
   - 账号与健康信息：用户名、昵称、邮箱、微信身份、健康档案、饮食和训练记录。
   - 第三方服务：微信登录/内容安全、部署方配置的 SMTP 和 DeepSeek API。
   - 用户权利：小程序“我的”已提供邮箱/微信绑定、退出登录和账号永久注销。
   - 联系渠道：填写你长期可接收请求的邮箱或电话。
3. 不要把“不收集 OpenID/第三方登录”的旧描述继续留在平台声明中。
4. 成功标准：公众平台显示已保存/已更新，且本次提交的小程序版本使用的数据项与指引一致。

### 8.4 核心版发布（社区关闭）

1. 在服务器确认：

```dotenv
COMMUNITY_ENABLED=false
```

2. 用导出的干净版本打开 `mini` 目录，编辑 `mini/config/env.js`：

```js
const DEFAULT_BASE_URL = 'https://<DOMAIN>'
```

该校验域名不是密钥，可以写入小程序代码；微信 AppSecret、数据库密码和大模型 Key 绝不能写入小程序。
3. 微信开发者工具导入 `mini`，使用 AppID，编译后在模拟器检查登录、总览、饮食、运动、AI 和我的。
4. 点击“预览”，用真机扫码并检查：
   - 用户名密码登录；
   - 微信一键登录；
   - “我的 → 账号与安全”绑定微信；
   - 绑定邮箱、发送验证码、邮箱找回密码；
   - 拍照授权、识别/手动挑选和撤销；
   - 账号注销后旧登录状态失效。
5. 开发者工具点击“上传”，填写版本号和更新说明；微信公众平台“版本管理”中设为体验版或提交审核。
6. 成功标准：审核版本能在真机访问 `https://<DOMAIN>`，不再显示“不校验合法域名”提示。

## 第 9 步：配置邮箱 SMTP 和找回密码

1. 准备腾讯企业邮或腾讯云邮件服务的发件账号。若使用企业邮，在邮箱设置中开启 SMTP，并生成“客户端专用密码/授权码”；不要把网页登录密码当作 `MAIL_PASSWORD`。
2. 按邮件服务商要求配置域名 SPF、DKIM，必要时配置 MX。完成 DNS 验证后再测试发信。
3. 在 `/etc/shidong/api.env` 填写：

```dotenv
MAIL_HOST=smtp.exmail.qq.com
MAIL_PORT=465
MAIL_USERNAME=<完整发件邮箱>
MAIL_PASSWORD=<SMTP 授权码>
MAIL_FROM=<完整发件邮箱>
MAIL_SSL_ENABLED=true
```

4. 重启并检查日志：

```bash
sudo systemctl restart shidong-api
sudo journalctl -u shidong-api -n 100 --no-pager
```

5. 真机操作：登录 → 我的 → 绑定邮箱 → 获取验证码，应在 1 分钟内收到 6 位验证码；退出登录后在登录页点“忘记密码”，用同一邮箱验证码重置密码。
6. 成功标准：能收到邮件；验证码错误连续多次会被限制；重置后旧设备立即 401；短时间内重复发送提示稍后再试。
7. 若返回 503“邮件服务尚未配置”或“验证码邮件发送失败”：检查 `MAIL_*` 是否全填、465 是否被服务器出站防火墙拦截、授权码是否过期、发件邮箱是否完成 SMTP 验证。

## 第 10 步：配置腾讯云 COS 备份和恢复演练

### 10.1 创建私有存储桶

1. 腾讯云“对象存储 COS → 创建存储桶”，地域尽量与服务器同地域。
2. 访问权限选择 **私有读写**，关闭公共读和静态网站。
3. 记录桶名、地域和 APPID。
4. 进入“访问管理 CAM → 用户 → 新建用户”，创建仅用于备份的子用户，不启用控制台登录，只生成 SecretId/SecretKey。
5. 只授予该桶下 `shidong-mysql/*` 的对象上传、列举和读取权限，不需要管理员权限或跨桶权限。

### 10.2 安装并配置 COS CLI

按腾讯云 COS CLI 官方安装说明安装 `/usr/local/bin/coscli`，然后执行官方初始化命令录入子用户 SecretId/SecretKey、地域和 endpoint。成功标准：

```bash
/usr/local/bin/coscli ls cos://<桶名>/
```

能列出桶内对象且不显示 AK/SK。切勿把 SecretKey 写进脚本或 Git。

### 10.3 配置 MySQL 备份账号

在服务器创建 `/root/.my.cnf`：

```ini
[client]
user=root
password=<本机 root 密码>
host=127.0.0.1
```

执行：

```bash
sudo chmod 600 /root/.my.cnf
```

如果 root 使用 socket 认证，改用单独的只读备份数据库账号，并授予 `SELECT, LOCK TABLES, SHOW VIEW, TRIGGER, EVENT`。

### 10.4 安装备份脚本并同步到 COS

```bash
sudo install -o root -g root -m 700 /tmp/shidong-deploy/scripts/backup-mysql.sh /usr/local/sbin/shidong-backup-mysql
sudo nano /usr/local/sbin/shidong-backup-mysql
```

把最后一行取消注释，并将 `<桶名>` 改成你的桶：

```bash
/usr/local/bin/coscli cp "<备份文件路径>" "cos://<桶名>/shidong-mysql/"
```

将脚本中的 `$BACKUP_DIR/${DB_NAME}-${STAMP}.sql.gz` 传给 coscli，然后手动执行：

```bash
sudo /usr/local/sbin/shidong-backup-mysql
ls -lh /var/backups/shidong/mysql/
/usr/local/bin/coscli ls cos://<桶名>/shidong-mysql/
```

成功标准：本地出现 `.sql.gz`，COS 出现同名对象。

### 10.5 配置每天自动备份和 COS 生命周期

```bash
sudo crontab -e
```

添加：

```cron
20 3 * * * /usr/local/sbin/shidong-backup-mysql >>/var/log/shidong-backup.log 2>&1
```

在 COS 控制台为该桶的 `shidong-mysql/` 前缀配置生命周期：**30 天后删除对象**。本地脚本已保留 7 天。

### 10.6 必须做一次恢复演练

1. 下载最新备份到临时目录并解压。
2. 创建独立的恢复测试库，不要覆盖生产库：

```bash
mysql -h127.0.0.1 -uroot -p -e "CREATE DATABASE biye_restore CHARACTER SET utf8mb4;"
gunzip -c /var/backups/shidong/mysql/biye-<时间>.sql.gz | mysql -h127.0.0.1 -uroot -p biye_restore
mysql -h127.0.0.1 -uroot -p -e "USE biye_restore; SHOW TABLES; SELECT COUNT(*) FROM sys_user; SELECT COUNT(*) FROM food_dictionary;"
```

3. 成功标准：表数量和用户/食物记录可读。验证完成后在确认库名为 `biye_restore` 的前提下删除测试库：`DROP DATABASE biye_restore;`。
4. 观察一天后的 `/var/log/shidong-backup.log`，不能有 `ERROR` 或 `Access denied`。

## 第 11 步：云监控和告警

1. 在轻量服务器控制台开启云监控 Agent/实例监控。
2. 添加至少以下告警：
   - CPU 持续 5 分钟 > 80%；
   - 内存 > 85%；
   - 系统盘使用率 > 80%；
   - 实例离线/重启；
   - HTTPS 根路径探测非 200。
3. 告警接收人填写你的手机、邮箱和微信。
4. 在腾讯云日志服务或服务器日志监控中为关键字 `AI 月度费用估算` 设置告警；达到 80% 预算时立即检查 DeepSeek 账单。
5. 每周看一次：

```bash
sudo systemctl status shidong-api nginx mysql --no-pager
sudo journalctl -u shidong-api --since "7 days ago" -p warning --no-pager
df -h
free -m
```

成功标准：人为关闭一次测试服务或使用测试阈值后能收到告警，再恢复正常。

## 第 12 步：可选——以后开放社区

只有主体和 UGC 资质允许、隐私指引已更新、AppSecret 已生效后再做：

1. 在微信公众平台重新核对“用户生成内容场景声明”：文本动态、文本评论、人工审核、举报处理。
2. 真机用微信登录账号完成：发布文本 → 待审核 → 管理员审核 → 评论 → 其他账号举报 → 管理员处理。
3. 用用户名密码账号绑定微信后重复发布/评论，确认“绑定微信”解决内容安全检测所需的 OpenID。
4. 服务器把环境改为：

```dotenv
COMMUNITY_ENABLED=true
COMMUNITY_SECURITY_REQUIRED=true
```

5. `sudo systemctl restart shidong-api`。
6. 成功标准：正常文本可发布；违法/高风险测试文本被拦截或进入人工审核；未绑定微信的用户名账号被明确提示先绑定；举报出现在 PC 管理端内容审核页。
7. 如果测试失败，立即把 `COMMUNITY_ENABLED` 改回 `false` 并重启，社区入口会返回“社区功能暂未开放”，不影响饮食、运动和 AI 核心版。

## 第 13 步：发布公开 GitHub 作品集

**不要直接把当前完整开发仓库推到公开 GitHub。** 当前主目录包含 `work/`、测试截图、日志和大量未提交改动。只用已经安全导出的目录：

`D:\STUDY\Poject\Capstone\showcase-output\shidong-showcase-release-20261216`

如果之后源码又修改，请重新运行导出脚本到一个新的空目录：

```powershell
cd D:\STUDY\Poject\Capstone\main
powershell -File scripts\export-showcase.ps1 -Destination ..\showcase-output\shidong-showcase-new
```

### 13.1 创建 GitHub 空仓库

1. 登录 GitHub，右上角 `+ → New repository`。
2. Repository name 建议：`shidong-health-platform`。
3. Visibility 选择 **Public**（投简历展示作品需要公开）。
4. **不要勾选** “Add a README file”“Add .gitignore”“Choose a license”，因为导出目录里已经有 README 和 `.gitignore`。
5. 点击 Create repository，复制 HTTPS 或 SSH 地址，记为 `<GITHUB_REPO>`。

### 13.2 本地检查后推送

在 PowerShell 中只进入 release 导出目录：

```powershell
cd D:\STUDY\Poject\Capstone\showcase-output\shidong-showcase-release-20261216
git init -b main
git config user.name "你的 GitHub 显示名"
git config user.email "你的 GitHub 邮箱"
git add .
git status --short
```

推送前做敏感文件检查：

```powershell
git diff --cached --name-only | Select-String -Pattern '(^|/)work/|credentials|project\.private\.config|\.env$|\.log$|\.clixml$'
```

成功标准：**没有输出**。再检查：

```powershell
git diff --cached --name-only | Measure-Object
git commit -m "chore: publish graduation project portfolio"
git remote add origin <GITHUB_REPO>
git push -u origin main
```

推送后在 GitHub 页面检查：

1. 首页 README 能显示项目介绍、C 方案截图和目录。
2. Actions 中 `ci` 自动运行；后端、PC 和小程序两个 job 均为绿色。
3. 仓库 Settings 添加 Description 和 Topics，例如 `spring-boot`, `wechat-miniprogram`, `vue2`, `rag`。
4. 在个人主页 Pinned repositories 中置顶该仓库。

### 13.3 可选：同步到 Gitee 私有仓库

如果学校或个人还要求 Gitee：

1. 在 Gitee 创建空私有仓库，不要初始化 README。
2. 在同一 release 目录执行：

```powershell
git remote add gitee <GITEE_REPO_URL>
git push gitee main
```

3. Gitee Go 若使用云端流水线，按仓库内 `.github/workflows/ci.yml` 的同样的命令配置两个任务：后端/PC 和小程序；不要把服务器生产环境变量复制到流水线。
4. Gitee 和 GitHub 都只从 release 目录推送，不要从 `main/work` 原始目录推送。

## 第 14 步：第一次正式上线验收

按顺序执行，每项通过后再进入下一项。

### 14.1 服务器与网络

```bash
sudo systemctl status shidong-api nginx mysql --no-pager
curl -i https://<DOMAIN>/api/user/me
curl -i https://<DOMAIN>/api/user/admin/users
curl -i https://<DOMAIN>/
sudo ss -lntp
```

通过标准：三个服务 active；普通 API 返回 401 统一 JSON，管理员接口与根路径返回 404；防火墙公网只开放 22/80/443。

### 14.2 PC 管理员

1. 在笔记本 PowerShell 建立 SSH 隧道：`ssh -i $key -N -L 127.0.0.1:8080:127.0.0.1:8080 ubuntu@<SERVER_IP>`。
2. 浏览器访问 `http://127.0.0.1:8080/`，不要访问公网根路径。
3. 用新库管理员 `admin` 和已轮换的新密码登录。
4. 检查用户管理分页、内容审核页和举报队列能加载。

### 14.3 小程序核心功能

用两个不同微信号测试：

1. 用户名密码注册、登录、退出和 Token 失效跳登录页。
2. 微信一键登录首次创建账号；用户名账号在“我的”绑定微信。
3. 邮箱绑定、SMTP 收到验证码、退出后用邮箱重置密码，旧设备请求返回 401。
4. 健康档案保存，体脂留空时看板显示“未填写”。
5. 饮食录入、编辑、克隆、套餐模板、删除和营养报告。
6. 健身计划、打卡、恢复评分、趋势图和目标方案预览。
7. AI 助手发送两条问题，验证正常回复和额度用量表。
8. 拍照授权、拍照识别；模型不可用时从食物库挑选并写入。
9. “我的”注销一个一次性测试账号，确认其饮食/训练/动态/用量记录被删除且不能重新登录。
10. 社区在核心版应返回/显示暂未开放，其他核心功能不受影响。

### 14.4 数据与备份

1. 执行一次手动备份并确认本地和 COS 都有新文件。
2. 按第 10.6 节完成一次恢复测试。
3. 确认 `ai_usage` 和 `ai_budget_month` 有记录，`community_report` 在社区未开放时为空。

### 14.5 安全与密钥

1. 在 GitHub/Gitee 搜索仓库，确认没有真实 `WECHAT_MINI_APP_SECRET`、`LLM_API_KEY`、数据库密码、JWT 密钥和管理员密码。
2. 确认 `/etc/shidong/api.env` 权限 600、`/etc/nginx/ssl/*.key` 权限 600。
3. 确认 MySQL 3306 和 Java 8080 没有被公网访问。
4. 确认网站 HTTPS 证书到期前 30 天会收到腾讯云通知，并提前续期替换。

## 第 15 步：故障排查速查

| 现象 | 先查什么 | 修复动作 |
|---|---|---|
| 502 Bad Gateway | `systemctl status shidong-api`、`journalctl` | 检查 api.env、数据库密码、8080 是否被占用 |
| 数据库 Public Key 错误 | `DB_USE_SSL` 与 `DB_ALLOW_PUBLIC_KEY_RETRIEVAL` | 本机回环未启用 SSL 时将 allow 设为 true；生产不要暴露 3306 |
| 小程序提示合法域名不合法 | 微信公众平台 request 域名 | 必须是 `https://<DOMAIN>`，无路径；关闭开发者工具“不校验域名” |
| 微信一键登录 503 | `WECHAT_MINI_APP_ID/SECRET` | 更新 AppSecret、重启后端、确认服务器能访问微信接口 |
| 邮箱 503 | `MAIL_*` 与 465 出站 | 使用客户端授权码；检查 DNS 和 SMTP 开关 |
| 社区无法发布 | `COMMUNITY_ENABLED`、`COMMUNITY_SECURITY_REQUIRED` | 核心版保持关闭；开启后用户名账号先绑定微信 |
| AI 一直走本地规则 | LLM 配置、余额、ai_usage | 看 DeepSeek 余额/Key；确认模型名和价格参数 |
| 备份没有同步 COS | `coscli ls`、cron 日志 | 检查 AK/SK、桶名、脚本中 coscli 行是否取消注释 |
| Actions 失败 | GitHub Actions job 日志 | 先在相同导出目录本地执行 `backend/scripts/ci.ps1` 或单项命令复现 |
| 更新后所有人掉线 | JWT_SECRET 被更改 | 恢复原 JWT_SECRET；以后轮换需提前通知并接受用户重新登录 |

更新 Jar 的固定顺序：

```bash
sudo systemctl stop shidong-api
sudo /usr/local/sbin/shidong-backup-mysql
sudo install -o shidong -g shidong -m 640 /tmp/health-fitness-platform-1.0.0.jar /opt/shidong/app/health-fitness-platform-1.0.0.jar
sudo systemctl start shidong-api
curl -i https://<DOMAIN>/api/user/me
```

回滚时把上一版 Jar 重新安装回 `/opt/shidong/app/` 并启动；数据库结构变更前必须先做备份，不要用旧 Jar 强行连接已升级但结构不兼容的数据库。

## 第 16 步：完成登记表

每完成一步在此打勾，并把证据保存在个人密码管理器或学校指定位置，不要放进公开仓库：

- [ ] 腾讯云实名认证
- [ ] 轻量服务器已创建并记录 `<SERVER_IP>`
- [ ] DNS A 记录解析到服务器
- [ ] 网站 ICP 备案成功
- [ ] 小程序备案成功
- [ ] MySQL 仅监听 127.0.0.1
- [ ] 后端 systemd 运行，Jar 路径正确
- [ ] SSL 证书已安装且 HTTPS 返回 200
- [ ] Nginx 443 有效，8080/3306 公网不可达
- [ ] 初始管理员已创建，临时初始密码变量已移除
- [ ] 微信 AppSecret 生效，合法域名已配置
- [ ] 隐私保护指引按最新代码更新
- [ ] SMTP 实收验证码并完成密码找回
- [ ] DeepSeek 真实调用成功，`ai_usage` 有记录、预算表可用
- [x] 服务器本地每日备份已运行，最新备份恢复演练通过
- [x] 服务健康检查和邮件告警完成，告警与恢复邮件测试成功
- [x] COS 异地备份上传、下载恢复和备份过期告警均验证通过
- [ ] 两个微信号完成核心功能、拍照、注销真机验收
- [ ] 公开 GitHub 作品集推送成功，Actions 绿色
- [ ] 仓库中没有密钥、个人路径、内网 IP、日志和真实用户数据
- [ ] 如开放社区：UGC 资质、内容安全、人工审核和举报闭环均已通过

只有全部外部条件真实完成后，才能在简历或答辩中写明“已公网部署并上线”。如果只完成 GitHub 发布，应表述为“已公开源码与演示截图，可本地运行”，不要写成“已上线运营”。


