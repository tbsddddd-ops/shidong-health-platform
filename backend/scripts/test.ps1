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
} finally {
  Pop-Location
}

Push-Location (Join-Path $projectRoot "frontend")
try {
  npm.cmd test
  npm.cmd run build
} finally {
  Pop-Location
}
