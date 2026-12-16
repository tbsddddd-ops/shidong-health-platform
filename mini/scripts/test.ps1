$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$node = (Get-Command node -ErrorAction SilentlyContinue).Source
if (-not $node) { throw "未找到 node，请安装 Node.js 18 以上版本。" }
$tests = Get-ChildItem (Join-Path $root 'tests') -Filter '*.test.js' | Sort-Object Name | ForEach-Object { $_.FullName }
if ($tests.Count -eq 0) { throw "未找到小程序逻辑测试。" }
& $node --test @tests
