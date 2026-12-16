param(
  [string]$BaseUrl = $(if ($env:BASE_URL) { $env:BASE_URL } else { "http://localhost:8080" }),
  [string]$Username = $(if ($env:LLM_TEST_USERNAME) { $env:LLM_TEST_USERNAME } else { "" }),
  [string]$Password = $(if ($env:LLM_TEST_PASSWORD) { $env:LLM_TEST_PASSWORD } else { "" })
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($Username) -or [string]::IsNullOrWhiteSpace($Password)) {
  throw "请通过 LLM_TEST_USERNAME / LLM_TEST_PASSWORD 或参数提供普通测试账号，脚本不会修改其档案。"
}
$BaseUrl = $BaseUrl.TrimEnd('/')
$visionRecords = @()

function Invoke-Api {
  param([string]$Method, [string]$Path, $Body, [string]$Token = "")
  $headers = @{}
  if ($Token) { $headers.Authorization = "Bearer $Token" }
  $params = @{
    Method = $Method
    Uri = "$BaseUrl$Path"
    Headers = $headers
    ContentType = "application/json; charset=utf-8"
    TimeoutSec = 120
    UseBasicParsing = $true
  }
  if ($null -ne $Body) {
    $params.Body = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 12))
  }
  $response = Invoke-WebRequest @params
  $json = $response.Content | ConvertFrom-Json
  if ($json.code -ne 0) { throw "接口 $Path 返回失败：$($json.message)" }
  return $json.data
}

try {
  $login = Invoke-Api -Method POST -Path '/api/user/auth/login' -Body @{ username = $Username; password = $Password }
  $token = $login.token
  $chat = Invoke-Api -Method POST -Path '/api/recommendation/chat' -Token $token -Body @{
    message = '我身高175厘米，体重70公斤，想减脂，口味清淡，忌口虾'
    applyProfile = $false
  }
  if ($chat.replySource -ne '大语言模型 API') {
    throw "对话推荐未走真实大语言模型：$($chat.replySource)"
  }
  if ($null -eq $chat.plan) { throw "对话推荐未返回完整方案，missing=$($chat.missing -join ',')" }
  $selectionSource = $chat.plan.selectionSource
  if ([string]::IsNullOrWhiteSpace($selectionSource)) { throw "推荐方案缺少 selectionSource" }

  $imagePath = Join-Path $PSScriptRoot 'smoke-vision-sample.png'
  if (-not (Test-Path -LiteralPath $imagePath)) { throw "缺少视觉验收样例：$imagePath" }
  $imageBase64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($imagePath))
  $vision = Invoke-Api -Method POST -Path '/api/diet/vision' -Token $token -Body @{
    image = $imageBase64
    mediaType = 'image/png'
    mealType = '午餐'
  }
  $visionRecords = @($vision.records)
  if (-not $vision.available) {
    throw "视觉模型未完成真实调用：source=$($vision.source)；message=$($vision.message)"
  }
  if ($vision.source -ne '大语言模型视觉识别') {
    throw "视觉识别来源不符合预期：$($vision.source)"
  }
  Write-Host "真实模型验收通过：replySource=$($chat.replySource), selectionSource=$selectionSource, vision=$($vision.source), 识别项=$(@($vision.items).Count)"
} finally {
  try {
    if ($token) {
      foreach ($record in $visionRecords) {
        if ($record.id) { Invoke-Api -Method DELETE -Path "/api/diet/records/$($record.id)" -Token $token | Out-Null }
      }
    }
  } catch {
    Write-Warning "清理视觉验收记录失败：$($_.Exception.Message)"
  }
}
