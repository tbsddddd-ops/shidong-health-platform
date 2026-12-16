param(
  [string]$BaseUrl = $(if ($env:BASE_URL) { $env:BASE_URL } else { "http://localhost:8080" }),
  [string]$Token = $env:ACCESS_TOKEN,
  [int]$Requests = 30,
  [int]$MaxP95Ms = 2000
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($Token)) { throw "请先设置 ACCESS_TOKEN 环境变量。" }
if ($Requests -lt 1) { throw "Requests 必须大于 0。" }

$BaseUrl = $BaseUrl.TrimEnd('/')
$date = Get-Date -Format "yyyy-MM-dd"
$startDate = (Get-Date).AddDays(-6).ToString("yyyy-MM-dd")
$endpoints = @(
  @{ Name = "健康看板"; Path = "/api/user/dashboard?days=7" },
  @{ Name = "饮食报告"; Path = "/api/diet/report?date=$date" },
  @{ Name = "健身摘要"; Path = "/api/fitness/summary?start=$startDate&end=$date" },
  @{ Name = "目标运动方案"; Path = "/api/fitness/plan/suggestion" },
  @{ Name = "个性化推荐"; Path = "/api/recommendation/daily?date=$date" }
)

function Invoke-Measure {
  param([string]$Path)
  $watch = [System.Diagnostics.Stopwatch]::StartNew()
  $response = Invoke-RestMethod -Method GET -Uri "$BaseUrl$Path" -Headers @{ Authorization = "Bearer $Token" } -ContentType "application/json"
  $watch.Stop()
  if ($response.code -ne 0) { throw "接口 $Path 返回失败：$($response.message)" }
  return $watch.Elapsed.TotalMilliseconds
}

$results = @()
foreach ($endpoint in $endpoints) {
  Invoke-Measure -Path $endpoint.Path | Out-Null
  $samples = @()
  $failures = 0
  for ($i = 0; $i -lt $Requests; $i++) {
    try { $samples += Invoke-Measure -Path $endpoint.Path }
    catch { $failures++ }
  }
  $sorted = @($samples | Sort-Object)
  $p95 = if ($sorted.Count -eq 0) { $null } else {
    $index = [Math]::Max(0, [Math]::Ceiling($sorted.Count * 0.95) - 1)
    $sorted[$index]
  }
  $results += [PSCustomObject]@{
    接口 = $endpoint.Name
    请求数 = $Requests
    失败数 = $failures
    平均毫秒 = [Math]::Round(($samples | Measure-Object -Average).Average, 2)
    最小毫秒 = [Math]::Round(($samples | Measure-Object -Minimum).Minimum, 2)
    最大毫秒 = [Math]::Round(($samples | Measure-Object -Maximum).Maximum, 2)
    P95毫秒 = if ($null -eq $p95) { $null } else { [Math]::Round($p95, 2) }
  }
}

$results | Format-Table -AutoSize

$failed = @($results | Where-Object { $_.失败数 -gt 0 -or $null -eq $_.P95毫秒 -or $_.P95毫秒 -gt $MaxP95Ms })
if ($failed.Count -gt 0) {
  throw "性能门禁失败：要求错误率为 0、P95 <= ${MaxP95Ms}ms；失败接口：$($failed.接口 -join '、')"
}
Write-Host "性能门禁通过：全部接口错误率为 0，P95 <= ${MaxP95Ms}ms。"
