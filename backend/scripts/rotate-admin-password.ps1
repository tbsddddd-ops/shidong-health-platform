param(
  [string]$DbHost = $(if ($env:DB_HOST) { $env:DB_HOST } else { "localhost" }),
  [int]$DbPort = $(if ($env:DB_PORT) { [int]$env:DB_PORT } else { 3306 }),
  [string]$DbName = $(if ($env:DB_NAME) { $env:DB_NAME } else { "biye" }),
  [string]$DbUsername = $(if ($env:DB_USERNAME) { $env:DB_USERNAME } else { "root" }),
  [string]$VerifyUrl = ""
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) { throw "请先设置 DB_PASSWORD 环境变量。" }
$projectRoot = Split-Path -Parent $PSScriptRoot
$mysql = (Get-Command mysql.exe -ErrorAction SilentlyContinue).Source
if (-not $mysql) {
  $candidate = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
  if (Test-Path -LiteralPath $candidate) { $mysql = $candidate }
}
if (-not $mysql) { throw "未找到 mysql.exe。" }
$python = (Get-Command python.exe -ErrorAction SilentlyContinue).Source
if (-not $python) { throw "未找到 python.exe，无法调用本机 bcrypt 库生成哈希。" }

$env:MYSQL_PWD = $env:DB_PASSWORD
$count = & $mysql "--host=$DbHost" "--port=$DbPort" "--user=$DbUsername" --batch --skip-column-names $DbName -e "SELECT COUNT(*) FROM sys_user WHERE username='admin' AND role='ADMIN';"
if ([int]$count -ne 1) { throw "管理员记录不唯一，停止轮换：count=$count" }

$chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*"
$rng = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
$bytes = New-Object byte[] 24
try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
$plain = -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })
$py = "import sys, bcrypt`nvalue = sys.stdin.read().strip().encode('utf-8')`nprint(bcrypt.hashpw(value, bcrypt.gensalt(rounds=10)).decode('ascii'))"
$hash = ($plain | & $python -c $py).Trim()
if ($hash -notmatch '^\$2[aby]\$') { throw "BCrypt 哈希生成失败。" }

$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = $mysql
$psi.Arguments = "--host=$DbHost --port=$DbPort --user=$DbUsername $DbName"
$psi.UseShellExecute = $false
$psi.RedirectStandardInput = $true
$psi.RedirectStandardOutput = $true
$psi.RedirectStandardError = $true
$proc = [System.Diagnostics.Process]::Start($psi)
$proc.StandardInput.WriteLine("START TRANSACTION;")
$proc.StandardInput.WriteLine("UPDATE sys_user SET password='$hash' WHERE username='admin' AND role='ADMIN';")
$proc.StandardInput.WriteLine("COMMIT;")
$proc.StandardInput.Close()
$stdout = $proc.StandardOutput.ReadToEnd()
$stderr = $proc.StandardError.ReadToEnd()
$proc.WaitForExit()
if ($proc.ExitCode -ne 0) { throw "管理员密码更新失败：$stderr" }

$credentialDir = Join-Path $projectRoot "work\credentials"
New-Item -ItemType Directory -Path $credentialDir -Force | Out-Null
$credentialPath = Join-Path $credentialDir "admin-credential.clixml"
[pscustomobject]@{ username = "admin"; password = (ConvertTo-SecureString $plain -AsPlainText -Force); updatedAt = (Get-Date).ToString("o") } | Export-Clixml -LiteralPath $credentialPath -Force

if (-not [string]::IsNullOrWhiteSpace($VerifyUrl)) {
  $body = @{ username = "admin"; password = $plain } | ConvertTo-Json
  $response = Invoke-RestMethod -Method POST -Uri ($VerifyUrl.TrimEnd('/') + "/api/user/auth/login") -ContentType "application/json; charset=utf-8" -Body ([Text.Encoding]::UTF8.GetBytes($body))
  if ($response.code -ne 0 -or $response.data.user.role -ne "ADMIN") { throw "新管理员密码登录验证失败。" }
}
Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
Write-Host "管理员密码已轮换，DPAPI 加密凭据：$credentialPath"
