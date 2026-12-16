# 食动公开上线部署清单（腾讯云轻量服务器）

需要按控制台逐步操作的完整版本见 [EXTERNAL-ACTIONS-STEP-BY-STEP-20261216.md](EXTERNAL-ACTIONS-STEP-BY-STEP-20261216.md)。

本清单用于代码侧准备，不代表实名认证、域名、ICP 备案或微信审核已经完成。先部署不含社区的公共核心版，主体迁移和 UGC 资质完成后再打开社区。

## 1. 云资源与外部动作

1. 完成腾讯云账号实名认证，购买轻量应用服务器（建议 Ubuntu 22.04，至少 2 核 2GB）和域名。
2. 完成 ICP 备案与公安备案要求；在微信公众平台完成小程序备案、域名配置和隐私协议更新。
3. 申请 SSL 证书，将证书和私钥只放到服务器 `/etc/nginx/ssl/`，权限 600。
4. 在微信公众平台把已备案的 `https://api.example.com` 配置为 request 合法域名；关闭开发者工具“不校验合法域名”。

## 2. 服务器初始化

```bash
sudo apt update && sudo apt install -y openjdk-17-jre-headless mysql-server nginx
sudo useradd --system --home /opt/shidong --shell /usr/sbin/nologin shidong || true
sudo mkdir -p /opt/shidong/app /opt/shidong/logs /etc/shidong
sudo chown -R shidong:shidong /opt/shidong
```

MySQL 仅监听 `127.0.0.1`。创建独立业务账号并授予 `biye` 库权限，不使用 root；数据库密码通过 `/etc/shidong/api.env` 提供。

## 3. 配置与启动

```bash
sudo cp deploy/env.example /etc/shidong/api.env
sudo chmod 600 /etc/shidong/api.env
sudo chown root:root /etc/shidong/api.env
```

把打包后的 `health-fitness-platform-1.0.0.jar` 上传到 `/opt/shidong/app/`。安装 `deploy/systemd/shidong-api.service` 和 `deploy/nginx/shidong.conf`，替换示例域名和证书路径后执行：

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now shidong-api nginx
sudo nginx -t
curl -i https://api.example.com/api/user/me
curl -i https://api.example.com/
```

安全组只开放 22、80、443；8080 和 3306 不对外开放。生产环境必须保留 `SERVER_ADDRESS=127.0.0.1`、`DB_HOST=127.0.0.1`。

Nginx 只公开小程序所需的 `/api/`；`/api/user/admin/` 与 `/` 返回 404。PC 管理端不提供公网入口，管理员在笔记本建立 `ssh -L 127.0.0.1:8080:127.0.0.1:8080 ubuntu@服务器IP` 后访问 `http://127.0.0.1:8080/`。

## 4. 数据备份

将 `deploy/scripts/backup-mysql.sh` 安装到 `/usr/local/sbin/shidong-backup-mysql`，并安装 `deploy/systemd/shidong-backup-mysql.service` 与 `.timer` 后执行 `systemctl enable --now shidong-backup-mysql.timer`。定时器每天 03:20 运行（带最多 5 分钟随机延迟），以 root 本机认证连接 MySQL，保留 7 天压缩备份并执行 `gzip -t` 和原子落盘。COS 上传由 `/etc/shidong/backup.env` 的 `BACKUP_UPLOAD_ENABLED` 控制；切换服务器时只应让一个生产节点启用上传。

健康检查使用 `deploy/scripts/healthcheck.py`、`shidong-healthcheck.service` 和 `.timer`，每 5 分钟检查后端、Nginx、MySQL、根分区、可用内存、TLS 证书和最近一次完整备份是否超过 26 小时；异常与恢复时发送邮件。安装后应执行一次真实恢复演练并验证告警和恢复邮件。

## 5. 上线顺序与开关

- 核心版：`COMMUNITY_ENABLED=false`，只开放登录、档案、饮食、运动、AI、拍照识别和账号安全。
- 社区版：主体迁移和 UGC 资质确认后设置 `COMMUNITY_ENABLED=true`；配置微信 AppSecret 并设置 `COMMUNITY_SECURITY_REQUIRED=true`，此时发布与评论需要微信登录身份并经过 `msgSecCheck`。仍保留管理员人工审核和用户举报处理。
- 大模型：`AI_DAILY_REQUESTS=10`，`AI_MONTHLY_COST_LIMIT_YUAN=100`，`AI_RESERVATION_YUAN=0.05`；月预算通过数据库原子预占与结算避免并发超额，达到 80% 时应用日志输出告警，达到上限后自动回退本地规则。请在云监控中为日志关键字 `AI 月度费用估算` 和进程存活配置告警。
- 邮箱找回：在腾讯企业邮或腾讯云邮件服务创建 SMTP 账号，填写 `MAIL_*`。若 SMTP 未配置，接口明确返回“邮件服务尚未配置”，不会假装发送成功。
- 微信登录：在公众平台读取 AppID/AppSecret 并仅写入服务器环境文件。AppSecret 不得进入小程序前端或 Git。

## 6. 发布前回归

```powershell
powershell -File scripts\ci.ps1
powershell -File ..\mini\scripts\validate.ps1
powershell -File ..\mini\scripts\test.ps1
```

真机至少验证：微信一键登录、绑定邮箱、邮箱验证码找回、注销账号、拍照授权与上传、AI 连续 10 次后回退本地规则、社区关闭状态、社区开启后的内容安全与举报处理。备份必须做一次真实恢复验证；外部备案和微信提审状态以平台后台为准。
