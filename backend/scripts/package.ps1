$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
if (-not $maven -and $env:MAVEN_CMD -and (Test-Path -LiteralPath $env:MAVEN_CMD)) { $maven = $env:MAVEN_CMD }
if (-not $maven -and $env:USERPROFILE) {
  $localMaven = Join-Path $env:USERPROFILE 'Documents\Codex\2026-09-14\ge\work\tooling\maven-full\apache-maven-3.9.9\bin\mvn.cmd'
  if (Test-Path -LiteralPath $localMaven) { $maven = $localMaven }
}
if (-not $maven) { throw "未找到 Maven，请将 mvn.cmd 加入 PATH。" }

Push-Location (Join-Path $projectRoot "frontend")
try {
  npm.cmd ci
  if ($LASTEXITCODE -ne 0) { throw "前端依赖安装失败，退出码 $LASTEXITCODE" }
  npm.cmd test
  if ($LASTEXITCODE -ne 0) { throw "前端测试失败，退出码 $LASTEXITCODE" }
} finally {
  Pop-Location
}

Push-Location $projectRoot
try {
  & $maven clean package
  if ($LASTEXITCODE -ne 0) { throw "Maven 打包失败，退出码 $LASTEXITCODE；请先停止占用 target Jar 的本地后端进程。" }
} finally {
  Pop-Location
}
Write-Host "构建完成：target\health-fitness-platform-1.0.0.jar"
