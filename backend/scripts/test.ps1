$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
if (-not $maven -and $env:MAVEN_CMD -and (Test-Path -LiteralPath $env:MAVEN_CMD)) { $maven = $env:MAVEN_CMD }
if (-not $maven -and $env:USERPROFILE) {
  $localMaven = Join-Path $env:USERPROFILE 'Documents\Codex\2026-09-14\ge\work\tooling\maven-full\apache-maven-3.9.9\bin\mvn.cmd'
  if (Test-Path -LiteralPath $localMaven) { $maven = $localMaven }
}
if (-not $maven) { throw "未找到 Maven，请将 mvn.cmd 加入 PATH。" }

Push-Location $projectRoot
try {
  & $maven '-Dskip.frontend=true' test
  if ($LASTEXITCODE -ne 0) { throw "后端测试失败，退出码 $LASTEXITCODE" }
} finally {
  Pop-Location
}

Push-Location (Join-Path $projectRoot "frontend")
try {
  npm.cmd test
  if ($LASTEXITCODE -ne 0) { throw "PC 管理端测试失败，退出码 $LASTEXITCODE" }
  npm.cmd run build
  if ($LASTEXITCODE -ne 0) { throw "PC 管理端构建失败，退出码 $LASTEXITCODE" }
} finally {
  Pop-Location
}
