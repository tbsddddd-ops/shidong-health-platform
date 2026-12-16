$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$miniRoot = (Resolve-Path (Join-Path $projectRoot "..\mini")).Path

Write-Host "[1/4] 后端与 PC 管理端测试/构建"
& (Join-Path $projectRoot "scripts\test.ps1")

Write-Host "[2/4] 生产依赖审计（high/critical 门禁）"
Push-Location (Join-Path $projectRoot "frontend")
try {
  npm.cmd audit --omit=dev --audit-level=high --registry=https://registry.npmjs.org
  if ($LASTEXITCODE -ne 0) { throw "生产依赖审计失败，退出码 $LASTEXITCODE" }
} finally { Pop-Location }

Write-Host "[3/4] 小程序静态校验"
& (Join-Path $miniRoot "scripts\validate.ps1")

Write-Host "[4/4] 小程序逻辑测试"
& (Join-Path $miniRoot "scripts\test.ps1")

Write-Host "全项目本地 CI 通过。" -ForegroundColor Green
