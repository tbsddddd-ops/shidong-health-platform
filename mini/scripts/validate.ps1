# 小程序静态校验：不需要微信开发者工具，用于快速回归工程结构与基础语法。
# 覆盖：根配置 JSON、页面文件完整性、tabBar 一致性与图标文件、自定义组件路径、JS 语法、
#       WXML 标签与大括号配平、WXSS 括号配平、相对 import 可解析、WXML 表达式不含函数调用、wx:key 不使用下标。
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$problems = New-Object System.Collections.ArrayList
$checks = 0

function Add-Problem {
  param([string]$Message)
  $problems.Add($Message) | Out-Null
}

function Get-RelativePath {
  param([string]$FullPath)
  return $FullPath.Substring($root.Length).TrimStart('\').Replace('\', '/')
}

function Read-JsonFile {
  param([string]$Path)
  $raw = Get-Content -LiteralPath $Path -Raw -Encoding UTF8
  return ($raw | ConvertFrom-Json)
}

$checks++
$appPath = Join-Path $root 'app.json'
$app = $null
if (-not (Test-Path -LiteralPath $appPath)) {
  Add-Problem '缺少 app.json'
} else {
  try { $app = Read-JsonFile -Path $appPath } catch { Add-Problem "app.json 不是合法 JSON：$($_.Exception.Message)" }
}

$pages = @()
if ($app -and $app.pages) { $pages = @($app.pages) }
if ($pages.Count -eq 0) { Add-Problem 'app.json 未声明 pages' }

$checks++
foreach ($page in $pages) {
  foreach ($ext in '.js', '.json', '.wxml', '.wxss') {
    $file = Join-Path $root ($page + $ext)
    if (-not (Test-Path -LiteralPath $file)) { Add-Problem "页面文件缺失：$page$ext" }
  }
  $pageJsonPath = Join-Path $root ($page + '.json')
  if (Test-Path -LiteralPath $pageJsonPath) {
    try { Read-JsonFile -Path $pageJsonPath | Out-Null } catch { Add-Problem "页面 JSON 非法：$page.json" }
  }
}

$checks++
if ($app -and $app.tabBar -and $app.tabBar.list) {
  $tabList = @($app.tabBar.list)
  if ($tabList.Count -lt 2 -or $tabList.Count -gt 5) { Add-Problem "tabBar 项数必须在 2~5 之间，当前 $($tabList.Count)" }
  foreach ($item in $tabList) {
    if ($pages -notcontains $item.pagePath) { Add-Problem "tabBar 页面不在 pages 中：$($item.pagePath)" }
    if ([string]::IsNullOrWhiteSpace($item.text)) { Add-Problem "tabBar 项缺少 text：$($item.pagePath)" }
    foreach ($iconKey in 'iconPath', 'selectedIconPath') {
      $iconValue = $item.$iconKey
      if ([string]::IsNullOrWhiteSpace($iconValue)) {
        Add-Problem "tabBar 项缺少 $iconKey：$($item.pagePath)"
        continue
      }
      if (-not (Test-Path -LiteralPath (Join-Path $root $iconValue))) {
        Add-Problem "tabBar 图标文件不存在：$iconValue"
      }
    }
  }
  if ($tabList | Where-Object { $_.pagePath -like '*login*' }) { Add-Problem '登录页不应出现在 tabBar 内' }
} else {
  Add-Problem 'app.json 缺少 tabBar.list'
}

$checks++
$pcPath = Join-Path $root 'project.config.json'
if (-not (Test-Path -LiteralPath $pcPath)) {
  Add-Problem '缺少 project.config.json'
} else {
  try {
    $pc = Read-JsonFile -Path $pcPath
    if ([string]::IsNullOrWhiteSpace($pc.appid)) { Add-Problem 'project.config.json 缺少 appid' }
    if ($pc.miniprogramRoot -and $pc.miniprogramRoot -ne './') { Add-Problem "miniprogramRoot 应为 './'，当前 $($pc.miniprogramRoot)" }
  } catch { Add-Problem "project.config.json 不是合法 JSON：$($_.Exception.Message)" }
}

$checks++
$jsonFiles = Get-ChildItem -Path $root -Recurse -File -Filter *.json | Where-Object { $_.FullName -notmatch '\\node_modules\\' }
foreach ($jsonFile in $jsonFiles) {
  try { Read-JsonFile -Path $jsonFile.FullName | Out-Null } catch { Add-Problem "JSON 非法：$(Get-RelativePath $jsonFile.FullName)" }
}

$checks++
$componentRefs = New-Object System.Collections.ArrayList
foreach ($jsonFile in $jsonFiles) {
  try { $config = Read-JsonFile -Path $jsonFile.FullName } catch { continue }
  if ($config.usingComponents) {
    foreach ($name in $config.usingComponents.PSObject.Properties.Name) {
      $target = $config.usingComponents.$name
      if ($target -like 'plugin://*' -or $target -like 'weui-miniprogram/*') { continue }
      $base = if ($target.StartsWith('/')) { Join-Path $root $target.TrimStart('/') } else { Join-Path $jsonFile.DirectoryName $target }
      if (-not (Test-Path -LiteralPath ($base + '.js')) -and -not (Test-Path -LiteralPath ($base + '.json'))) {
        Add-Problem "自定义组件路径不存在：$(Get-RelativePath $jsonFile.FullName) -> $target"
      }
      $componentRefs.Add($target) | Out-Null
    }
  }
}

$checks++
$jsFiles = Get-ChildItem -Path $root -Recurse -File -Filter *.js | Where-Object { $_.FullName -notmatch '\\node_modules\\' } | Sort-Object FullName
foreach ($js in $jsFiles) {
  $output = & node --check $js.FullName 2>&1
  if ($LASTEXITCODE -ne 0) { Add-Problem "JS 语法错误：$(Get-RelativePath $js.FullName) -> $($output -join ' ')" }
}

$checks++
$importPattern = "(?:from\s+|require\()\s*['""]([^'""]+)['""]"
foreach ($js in $jsFiles) {
  $content = Get-Content -LiteralPath $js.FullName -Raw -Encoding UTF8
  foreach ($match in [regex]::Matches($content, $importPattern)) {
    $target = $match.Groups[1].Value
    if ($target -notmatch '^\.') { continue }
    $resolved = Join-Path $js.DirectoryName $target
    $candidates = @($resolved, "$resolved.js", (Join-Path $resolved 'index.js'))
    $found = $false
    foreach ($candidate in $candidates) {
      if (Test-Path -LiteralPath $candidate -PathType Leaf) { $found = $true; break }
    }
    if (-not $found) { Add-Problem "import 路径无法解析：$(Get-RelativePath $js.FullName) -> $target" }
  }
}

$checks++
$wxmlFiles = Get-ChildItem -Path $root -Recurse -File -Filter *.wxml
# WXML 里只有 import / include 是单标签写法，其余组件一律靠 `/>` 或成对标签闭合。
$voidTags = @('import', 'include')
foreach ($wxml in $wxmlFiles) {
  $raw = Get-Content -LiteralPath $wxml.FullName -Raw -Encoding UTF8
  $content = [regex]::Replace($raw, '<!--.*?-->', '', [System.Text.RegularExpressions.RegexOptions]::Singleline)
  $stack = New-Object System.Collections.ArrayList
  foreach ($match in [regex]::Matches($content, '<(/?)([a-zA-Z][a-zA-Z0-9-]*)([^>]*?)(/?)>')) {
    $closing = $match.Groups[1].Value
    $tag = $match.Groups[2].Value
    $selfClosing = $match.Groups[4].Value
    if ($closing) {
      if ($stack.Count -eq 0) { Add-Problem "WXML 标签多余闭合：$(Get-RelativePath $wxml.FullName) -> </$tag>"; break }
      $open = $stack[$stack.Count - 1]
      if ($open -ne $tag) { Add-Problem "WXML 标签未配平：$(Get-RelativePath $wxml.FullName) -> 期望 </$open>，实际 </$tag>"; break }
      $stack.RemoveAt($stack.Count - 1)
      continue
    }
    if ($selfClosing -eq '/' -or $voidTags -contains $tag) { continue }
    $stack.Add($tag) | Out-Null
  }
  if ($stack.Count -gt 0) { Add-Problem "WXML 标签未闭合：$(Get-RelativePath $wxml.FullName) -> $($stack -join ', ')" }
  $openBraces = ([regex]::Matches($content, '\{\{')).Count
  $closeBraces = ([regex]::Matches($content, '\}\}')).Count
  if ($openBraces -ne $closeBraces) { Add-Problem "WXML 大括号不配平：$(Get-RelativePath $wxml.FullName) -> {{ $openBraces 个，}} $closeBraces 个" }
  foreach ($match in [regex]::Matches($content, '\{\{[^}]*?([a-zA-Z_$][a-zA-Z0-9_$]*)\s*\(')) {
    Add-Problem "WXML 表达式不支持函数调用：$(Get-RelativePath $wxml.FullName) -> $($match.Value.Trim())"
  }
  foreach ($match in [regex]::Matches($content, 'wx:key\s*=\s*"\{\{\s*(index|idx)\s*\}\}"')) {
    Add-Problem "wx:key 不应使用下标：$(Get-RelativePath $wxml.FullName)"
  }
}

$checks++
foreach ($page in $pages) {
  $wxmlPath = Join-Path $root ($page + '.wxml')
  $jsPath = Join-Path $root ($page + '.js')
  if (-not (Test-Path -LiteralPath $wxmlPath) -or -not (Test-Path -LiteralPath $jsPath)) { continue }
  $wxml = Get-Content -LiteralPath $wxmlPath -Raw -Encoding UTF8
  $js = Get-Content -LiteralPath $jsPath -Raw -Encoding UTF8
  foreach ($match in [regex]::Matches($wxml, '(?:bind|catch)(?::)?[a-zA-Z]+\s*=\s*"([^"]+)"')) {
    $handler = $match.Groups[1].Value.Trim()
    if ($handler -like '*{{*' -or $handler -eq '') { continue }
    if ($js -notmatch "(?m)^\s*(?:async\s+)?$([regex]::Escape($handler))\s*[:(]") {
      Add-Problem "WXML 绑定的处理函数在页面 JS 中不存在：$(Get-RelativePath $wxmlPath) -> $handler"
    }
  }
}

$checks++
$wxssFiles = Get-ChildItem -Path $root -Recurse -File -Filter *.wxss
foreach ($wxss in $wxssFiles) {
  $content = Get-Content -LiteralPath $wxss.FullName -Raw -Encoding UTF8
  $open = ([regex]::Matches($content, '\{')).Count
  $close = ([regex]::Matches($content, '\}')).Count
  if ($open -ne $close) { Add-Problem "WXSS 括号不配平：$(Get-RelativePath $wxss.FullName) -> { $open 个，} $close 个" }
}

Write-Host "小程序静态校验：$($pages.Count) 个页面，$($jsFiles.Count) 个 .js，$($wxmlFiles.Count) 个 .wxml，$($wxssFiles.Count) 个 .wxss"
if ($problems.Count -eq 0) {
  Write-Host "校验通过，无问题。" -ForegroundColor Green
  exit 0
}
Write-Host "发现 $($problems.Count) 个问题：" -ForegroundColor Red
foreach ($problem in $problems) { Write-Host " - $problem" -ForegroundColor Red }
exit 1
