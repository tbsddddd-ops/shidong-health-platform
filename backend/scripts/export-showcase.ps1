param(
  [Parameter(Mandatory = $true)]
  [string]$Destination
)

# 生成可公开投递的作品集目录：只复制白名单源码、文档与最终截图。
# 不修改原始工作目录，不复制 Git 历史、凭据、日志、构建产物和 work/ 调试文件。
$ErrorActionPreference = "Stop"
$mainRoot = Split-Path -Parent $PSScriptRoot
$workspace = Resolve-Path (Join-Path $mainRoot "..")
$miniRoot = Join-Path $workspace "mini"
$dest = [System.IO.Path]::GetFullPath($Destination)
if (Test-Path -LiteralPath $dest) {
  throw "目标目录已存在，请选择新的空目录：$dest"
}
if (-not (Test-Path -LiteralPath $miniRoot)) { throw "未找到小程序目录：$miniRoot" }

$copyPlan = New-Object System.Collections.ArrayList
function Add-File {
  param([string]$Source, [string]$RelativeTarget)
  if (Test-Path -LiteralPath $Source -PathType Leaf) {
    $copyPlan.Add([pscustomobject]@{ Source = (Resolve-Path $Source).Path; Target = $RelativeTarget }) | Out-Null
  }
}
function Add-Tree {
  param([string]$Source, [string]$RelativeTarget, [string[]]$Exclude = @())
  if (-not (Test-Path -LiteralPath $Source)) { return }
  $base = (Resolve-Path $Source).Path
  Get-ChildItem -LiteralPath $base -Recurse -File | ForEach-Object {
    $relative = $_.FullName.Substring($base.Length).TrimStart('\').Replace('\', '/')
    $blocked = $false
    foreach ($part in $Exclude) {
      if ($relative -eq $part -or $relative.StartsWith($part + '/') -or ("/$relative/" -match "/$([regex]::Escape($part))/")) { $blocked = $true; break }
    }
    if (-not $blocked -and $_.Name -notmatch '\.(log|sqlite|db|class)$' -and $_.Name -ne '.env' -and $_.Name -notlike '*.private.*') {
      $target = if ($RelativeTarget) { "$RelativeTarget/$relative" } else { $relative }
      $copyPlan.Add([pscustomobject]@{ Source = $_.FullName; Target = $target }) | Out-Null
    }
  }
}

foreach ($file in @('pom.xml', 'README.md', '.gitignore')) { Add-File (Join-Path $mainRoot $file) "backend/$file" }
foreach ($dir in @('src', 'frontend', 'scripts', 'deploy', 'docs')) {
  Add-Tree (Join-Path $mainRoot $dir) "backend/$dir" @('node_modules', 'dist', 'target', 'work', 'credentials')
}
Add-Tree (Join-Path $mainRoot 'deliverables/evaluation') 'backend/deliverables/evaluation' @('opening-report-pages.png')

$miniExcludes = @('.git', '.github', 'node_modules', 'project.private.config.json', 'miniprogram_npm')
foreach ($item in Get-ChildItem -LiteralPath $miniRoot -Force) {
  if ($miniExcludes -contains $item.Name -or $item.Name -like '*.log') { continue }
  if ($item.PSIsContainer) { Add-Tree $item.FullName "mini/$($item.Name)" $miniExcludes }
  else { Add-File $item.FullName "mini/$($item.Name)" }
}
Add-Tree (Join-Path $mainRoot 'work/v3-ui-acceptance-20261216') 'showcase/screenshots/v3-plog' @('*.log')

$forbidden = @(
  @{ Pattern = 'C:[/\\]Users[/\\][^/\\\s]+'; Label = '个人 Windows 用户目录' },
  @{ Pattern = '10\.142\.\d+\.\d+'; Label = '开发局域网 IP' },
  @{ Pattern = 'sk-[A-Za-z0-9]{24,}'; Label = '疑似模型 API Key' },
  @{ Pattern = 'AKID[A-Za-z0-9]{16,}'; Label = '疑似腾讯云 SecretId' },
  @{ Pattern = ('ghp_[A-Za-z0-9]{20,}|github_' + 'pat_'); Label = '疑似 GitHub Token' },
  @{ Pattern = 'BEGIN (RSA |EC )?PRIVATE KEY'; Label = '私钥内容' }
)
$textExtensions = @('.md', '.txt', '.yml', '.yaml', '.json', '.js', '.java', '.xml', '.ps1', '.sh', '.example', '.sql')
foreach ($entry in $copyPlan) {
  if ($textExtensions -notcontains [IO.Path]::GetExtension($entry.Source)) { continue }
  $content = Get-Content -LiteralPath $entry.Source -Raw -Encoding UTF8
  foreach ($rule in $forbidden) {
    if ($content -match $rule.Pattern) { throw "作品集扫描失败：$($entry.Source) 含$($rule.Label)" }
  }
}

New-Item -ItemType Directory -Path $dest -Force | Out-Null
foreach ($entry in $copyPlan) {
  $target = Join-Path $dest $entry.Target
  $parent = Split-Path -Parent $target
  if (-not (Test-Path -LiteralPath $parent)) { New-Item -ItemType Directory -Path $parent -Force | Out-Null }
  Copy-Item -LiteralPath $entry.Source -Destination $target
}

$readme = @'
# 食动 · 毕业设计作品集

[![CI](https://github.com/tbsddddd-ops/shidong-health-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/tbsddddd-ops/shidong-health-platform/actions/workflows/ci.yml)

> 面向 18–30 岁健康与健身新手的一站式饮食、训练、恢复与营养推荐平台  
> Spring Boot + Vue 2 + 原生微信小程序 + 受限 RAG

## 项目概览

食动将饮食记录、训练打卡、恢复反馈、营养推荐、AI 助手、拍照识别和社区治理整合在一套可运行系统中。用户端为原生微信小程序，管理端为 Vue 2 管理后台，后端使用 Spring Boot 单体分层架构与 MySQL 8。

个性化推荐采用**确定性规则优先、模型受限参与**的链路：

```text
健康档案/行为数据 → 协同过滤候选 → 菜品知识检索
→ 营养规则校验与降权/替换 → 大模型仅在安全候选中选菜排序
→ 服务端二次校验 → 异常整单回退本地规则
```

模型不会自行编造菜品、热量或克数。模型不可用、超时、输出非法或 AI 配额耗尽时，系统保持可用的本地规则回退。

## 界面展示

<table>
  <tr>
    <td align="center"><img src="showcase/screenshots/v3-plog/01-login.png" width="190" alt="登录页"></td>
    <td align="center"><img src="showcase/screenshots/v3-plog/04-dashboard-top.png" width="190" alt="总览页"></td>
    <td align="center"><img src="showcase/screenshots/v3-plog/06-diet.png" width="190" alt="饮食页"></td>
    <td align="center"><img src="showcase/screenshots/v3-plog/07-diet-records.png" width="190" alt="饮食记录操作"></td>
  </tr>
  <tr>
    <td align="center"><img src="showcase/screenshots/v3-plog/08-fitness.png" width="190" alt="运动页"></td>
    <td align="center"><img src="showcase/screenshots/v3-plog/10-community.png" width="190" alt="社区页"></td>
    <td align="center"><img src="showcase/screenshots/v3-plog/12-profile.png" width="190" alt="我的页"></td>
    <td align="center"><img src="showcase/screenshots/v3-plog/14-assistant.png" width="190" alt="AI 助手"></td>
  </tr>
</table>

小程序采用 **V3 · 食动 Plog** 暖色视觉方案：页面 `#FFF7F1`、卡片 `#FFFFFF`、主操作珊瑚橙 `#FF6B4A`，搭配紫 `#7C6CF0`、绿 `#22B573`、琥珀 `#F5A623` 辅助色，适配安全区与 88rpx 核心触控热区。图表实际渲染图见 `showcase/screenshots/v3-plog/16-chart-calorie.png` 至 `21-chart-fitness.png`。

## 核心功能

- **用户与账号安全**：用户名密码登录、微信一键登录、已有账号绑定微信、邮箱验证码找回/绑定、账号自助注销、JWT 版本失效。
- **饮食管理**：食物库、每日目标、宏量营养素核算、训练日/休息日目标、套餐模板、记录克隆与营养建议。
- **运动管理**：按星期计划、运动打卡、MET 消耗核算、RPE/酸痛/睡眠反馈、恢复评分与目标化每周方案。
- **AI 助手**：自然语言档案抽取、菜品推荐、来源引用、Markdown 分段回复与拍照识图降级选择。
- **社区治理**：功能开关、微信文本内容安全、发布审核、评论、用户举报、管理员处理队列。
- **生产保护**：每用户每日 10 次 AI 限额、全局月度 100 元原子预算预占、SMTP 邮件服务与失败回退。

## 技术栈

| 层 | 技术 |
|---|---|
| 用户端 | 原生微信小程序、WXML/WXSS/JavaScript、ECharts 5.5 / ec-canvas |
| 管理端 | Vue 2.7、Vue Router 3、Element UI 2.15、Vite 5 |
| 后端 | Spring Boot 2.7.18、Java 8 兼容源码、MyBatis-Plus 3.5.5、JJWT 0.11.5 |
| 数据 | MySQL 8、应用内 TF-IDF 检索索引、本地菜谱/营养知识库 |
| 外部能力 | 微信登录与内容安全、DeepSeek OpenAI 兼容接口、SMTP、腾讯云 COS 备份模板 |

## 系统架构

```mermaid
flowchart LR
    Mini[原生微信小程序] --> Nginx[Nginx HTTPS]
    Admin[Vue 2 管理后台] --> Nginx
    Nginx --> API[Spring Boot API]
    API --> DB[(MySQL 8)]
    API --> RAG[知识库检索与营养规则引擎]
    API --> LLM[受限大模型/本地回退]
    API --> Mail[SMTP 验证码]
    API --> COS[备份任务]
```

## 质量与评测

| 项目 | 当前结果 |
|---|---|
| 后端自动化测试 | 28 个测试类、100 项测试，0 失败 |
| PC 管理端 | 5 个测试文件、14 项通过，生产构建成功 |
| 小程序 | 静态校验通过，11 项逻辑测试通过，模拟器 8 页面动态验收通过，预览包约 1.5 MB |
| 接口冒烟 | 16 步主链路通过，含举报、注销与旧令牌失效 |
| 推荐离线评测 | 饮食 240 例、运动 120 例，安全硬约束错误 0 |
| 离线排序指标 | 饮食 P@5 60.00%；运动 P@5 70.00% |

上述测评来自固定匿名离线数据，不等同于真实用户线上准确率。真实用户实验与更大规模标注未虚构填写。

## 目录结构

```text
.
├── backend/                       Spring Boot 后端、Vue 2 管理端、测试与部署模板
├── mini/                          原生微信小程序用户端（V3 食动 Plog）
├── showcase/screenshots/v3-plog/  V3 模拟器与图表验收截图
└── .github/workflows/ci.yml       后端、管理端、小程序统一 CI
```

## 快速开始

环境要求：JDK 8/17、Maven 3.8+、MySQL 8、Node.js 18+、微信开发者工具。

```powershell
# 后端与 PC 管理端
cd backend
$env:DB_PASSWORD='<数据库密码>'
$env:JWT_SECRET='<至少32字节随机密钥>'
powershell -File scripts\package.ps1
java -jar target\health-fitness-platform-1.0.0.jar
```

微信小程序使用微信开发者工具导入 `mini/`，默认请求正式 HTTPS 地址 `https://api.shidongfit.online`；本地联调可通过 `health_base_url` storage 临时指向 `http://127.0.0.1:8080`。

## 文档

- [后端与管理端说明](backend/README.md)
- [微信小程序说明](mini/README.md)
- [测试与验收](backend/docs/TESTING.md)
- [接口契约](backend/docs/API.md)
- [设计规范](backend/docs/DESIGN.md)
- [腾讯云部署清单](backend/docs/DEPLOY-TENCENT-LIGHTHOUSE.md)
- [外部条件逐步操作手册](backend/docs/EXTERNAL-ACTIONS-STEP-BY-STEP-20261216.md)

## 边界说明

- 公开仓库不包含 API Key、数据库密码、服务器私钥、管理员凭据、日志或真实用户数据。
- AI 推荐、公共部署与第三方服务均提供本地回退或明确错误提示，不把未配置服务伪装为成功。
- 当前仓库展示源码、测试与模拟器验收证据；公网域名、ICP 备案、SSL、微信审核和真实用户运营状态需以实际部署环境为准。

'@
Set-Content -LiteralPath (Join-Path $dest 'README.md') -Value $readme -Encoding UTF8
$gitignore = @'
node_modules/
dist/
target/
work/
.env
.env.local
*.log
*.private.config.json
'@
Set-Content -LiteralPath (Join-Path $dest '.gitignore') -Value $gitignore -Encoding UTF8
$workflowDir = Join-Path $dest '.github/workflows'
New-Item -ItemType Directory -Path $workflowDir -Force | Out-Null
$workflow = @'
name: ci

on:
  push:
  pull_request:

jobs:
  backend:
    runs-on: ubuntu-latest
    services:
      mysql:
        image: mysql:8.0
        env:
          MYSQL_ROOT_PASSWORD: root
          MYSQL_DATABASE: biye_test
        ports: ['3306:3306']
        options: >-
          --health-cmd="mysqladmin ping -h 127.0.0.1 -proot"
          --health-interval=10s
          --health-timeout=5s
          --health-retries=10
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
          cache: maven
      - run: mvn -B -Dskip.frontend=true test
        working-directory: backend
        env:
          DB_HOST: 127.0.0.1
          DB_PORT: 3306
          DB_NAME: biye_test
          DB_USERNAME: root
          DB_PASSWORD: root
      - uses: actions/setup-node@v4
        with:
          node-version: '20'
          cache: npm
          cache-dependency-path: backend/frontend/package-lock.json
      - run: npm ci && npm test && npm run build
        working-directory: backend/frontend

  mini:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: '20'
      - run: pwsh -NoProfile -File scripts/validate.ps1
        working-directory: mini
      - run: pwsh -NoProfile -File scripts/test.ps1
        working-directory: mini
'@
Set-Content -LiteralPath (Join-Path $workflowDir 'ci.yml') -Value $workflow -Encoding UTF8

Write-Host "作品集已导出：$dest"
Write-Host "文件数：$($copyPlan.Count + 3)；已扫描并排除个人路径、旧内网 IP、疑似密钥和私钥。"
