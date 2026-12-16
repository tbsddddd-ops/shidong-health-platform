param(
  [string]$OutputDir = "",
  [string]$DbHost = $(if ($env:DB_HOST) { $env:DB_HOST } else { "localhost" }),
  [int]$DbPort = $(if ($env:DB_PORT) { [int]$env:DB_PORT } else { 3306 }),
  [string]$DbName = $(if ($env:DB_NAME) { $env:DB_NAME } else { "biye" }),
  [string]$DbUsername = $(if ($env:DB_USERNAME) { $env:DB_USERNAME } else { "root" }),
  [switch]$ValidateOnly
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
  throw "请先设置 DB_PASSWORD 环境变量；脚本不会接收或保存明文密码参数。"
}
$projectRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($OutputDir)) {
  $OutputDir = Join-Path $projectRoot "backups"
}
$dump = (Get-Command mysqldump.exe -ErrorAction SilentlyContinue).Source
if (-not $dump) {
  $candidates = @(
    "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.exe",
    "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.com"
  )
  $dump = $candidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
}
if (-not $dump) { throw "未找到 mysqldump.exe，请安装 MySQL 8 客户端或加入 PATH。" }
if ($ValidateOnly) {
  Write-Host "备份脚本检查通过：$dump"
  Write-Host "目标：$DbUsername@$DbHost`:$DbPort/$DbName -> $OutputDir"
  exit 0
}

New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
$timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$target = Join-Path $OutputDir ("{0}-{1}.sql" -f $DbName, $timestamp)
$previousPassword = $env:MYSQL_PWD
try {
  $env:MYSQL_PWD = $env:DB_PASSWORD
  & $dump "--host=$DbHost" "--port=$DbPort" "--user=$DbUsername" "--single-transaction" "--routines" "--triggers" "--no-tablespaces" "--default-character-set=utf8mb4" "--result-file=$target" $DbName
  if ($LASTEXITCODE -ne 0) { throw "mysqldump 退出码：$LASTEXITCODE" }
} finally {
  if ($null -eq $previousPassword) { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue } else { $env:MYSQL_PWD = $previousPassword }
}
$file = Get-Item -LiteralPath $target
Write-Host "备份完成：$($file.FullName)（$($file.Length) 字节）"
