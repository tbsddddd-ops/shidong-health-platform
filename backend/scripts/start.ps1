param(
  [string]$Jar = "",
  [string]$BaseUrl = "",
  [string]$ApiKey = "",
  [string]$Model = "",
  [string]$TrustStore = "",
  [string]$JwtSecret = "",
  [string]$AdminInitialPassword = ""
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path Env:DB_PASSWORD)) {
  throw "请先设置 DB_PASSWORD 环境变量；数据库密码不得写入脚本。"
}

if (-not [string]::IsNullOrWhiteSpace($JwtSecret)) { $env:JWT_SECRET = $JwtSecret }
if ([string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
  $rng = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
  $bytes = New-Object byte[] 48
  try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
  $env:JWT_SECRET = [Convert]::ToBase64String($bytes)
  Write-Host "JWT：未配置 JWT_SECRET，本次启动使用临时随机密钥；重启后旧登录状态会失效。"
} else {
  Write-Host "JWT：已使用环境变量或参数提供的密钥。"
}
if (-not [string]::IsNullOrWhiteSpace($AdminInitialPassword)) {
  $env:ADMIN_INITIAL_PASSWORD = $AdminInitialPassword
} elseif ([string]::IsNullOrWhiteSpace($env:ADMIN_INITIAL_PASSWORD)) {
  Write-Host "管理员：首次建库需设置 ADMIN_INITIAL_PASSWORD（至少12位）；已有管理员时可忽略。"
}

# 生成层（可选）：密钥与地址只通过参数或环境变量提供，不写入任何文件
if (-not [string]::IsNullOrWhiteSpace($BaseUrl)) { $env:LLM_BASE_URL = $BaseUrl }
if (-not [string]::IsNullOrWhiteSpace($ApiKey)) { $env:LLM_API_KEY = $ApiKey }
if (-not [string]::IsNullOrWhiteSpace($Model)) { $env:LLM_MODEL = $Model }
if ([string]::IsNullOrWhiteSpace($env:LLM_API_KEY) -and -not [string]::IsNullOrWhiteSpace($env:DEEPSEEK_API_KEY)) {
  $env:LLM_API_KEY = $env:DEEPSEEK_API_KEY
  if ([string]::IsNullOrWhiteSpace($env:LLM_BASE_URL)) { $env:LLM_BASE_URL = "https://api.deepseek.com" }
  if ([string]::IsNullOrWhiteSpace($env:LLM_MODEL)) { $env:LLM_MODEL = "deepseek-chat" }
}
if (-not [string]::IsNullOrWhiteSpace($env:LLM_API_KEY) -and [string]::IsNullOrWhiteSpace($env:LLM_BASE_URL)) {
  throw "已提供大语言模型密钥但缺少接口地址，请用 -BaseUrl 或环境变量 LLM_BASE_URL 指定 OpenAI 兼容接口。"
}

$projectRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($Jar)) {
  $Jar = Join-Path $projectRoot "target\health-fitness-platform-1.0.0.jar"
}
if (-not (Test-Path -LiteralPath $Jar)) {
  throw "未找到可执行 Jar：$Jar，请先运行 scripts\package.ps1"
}

Write-Host "启动健康饮食管理与健身平台：$Jar"
$javaArgs = @()
$llmEnabled = -not [string]::IsNullOrWhiteSpace($env:LLM_BASE_URL) -and -not [string]::IsNullOrWhiteSpace($env:LLM_API_KEY)
if (-not $llmEnabled) {
  Write-Host "生成层：未配置 LLM_BASE_URL / LLM_API_KEY，推荐解释使用本地模板。"
} else {
  $modelName = if ([string]::IsNullOrWhiteSpace($env:LLM_MODEL)) { "默认模型" } else { $env:LLM_MODEL }
  Write-Host "生成层：已启用 $($env:LLM_BASE_URL)（$modelName）"
}

# 部分旧版 JDK/JRE 的 cacerts 缺少接口站点根证书，用独立信任库补齐；证书校验保持开启
if ($llmEnabled -or -not [string]::IsNullOrWhiteSpace($TrustStore)) {
  if ([string]::IsNullOrWhiteSpace($TrustStore)) {
    $TrustStore = Join-Path (Join-Path $env:LOCALAPPDATA "biyesheji") "llm-truststore.jks"
  }
  if ($llmEnabled -and -not (Test-Path -LiteralPath $TrustStore)) {
    try {
      $llmHost = ([Uri]$env:LLM_BASE_URL).Host
      Write-Host "生成层：未找到信任库，正在为 $llmHost 生成 $TrustStore"
      & (Join-Path $PSScriptRoot "llm-truststore.ps1") -LlmHost $llmHost -Store $TrustStore | Out-Null
    } catch {
      Write-Warning "信任库生成失败：$($_.Exception.Message)；若接口证书校验不通过，推荐解释会退回本地模板。"
    }
  }
  if (Test-Path -LiteralPath $TrustStore) {
    $javaArgs += "-Djavax.net.ssl.trustStore=$TrustStore"
    $javaArgs += "-Djavax.net.ssl.trustStorePassword=changeit"
    Write-Host "生成层：TLS 信任库 $TrustStore"
  }
}

$javaArgs += "-jar"
$javaArgs += $Jar
java @javaArgs
