param(
  [string]$BaseUrl = $(if ($env:BASE_URL) { $env:BASE_URL } else { "http://localhost:8080" }),
  [string]$Username = "",
  [string]$AdminUsername = $(if ($env:ADMIN_USERNAME) { $env:ADMIN_USERNAME } else { "admin" }),
  [string]$AdminPassword = $(if ($env:ADMIN_PASSWORD) { $env:ADMIN_PASSWORD } else { "" })
)

# 冒烟测试：覆盖微信小程序用户端依赖的全部后端接口，以及 PC 管理端的用户管理链路。
# 运行前需先启动后端（scripts\start.ps1）并保证 MySQL 可用。
$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($AdminPassword)) {
  throw "请通过 -AdminPassword 或 ADMIN_PASSWORD 提供管理员密码，脚本不再内置默认密码。"
}
$BaseUrl = $BaseUrl.TrimEnd('/')
$today = Get-Date -Format "yyyy-MM-dd"
$tomorrow = (Get-Date).AddDays(1).ToString("yyyy-MM-dd")
$yesterday = (Get-Date).AddDays(-1).ToString("yyyy-MM-dd")
$weekStart = (Get-Date).AddDays(-6).ToString("yyyy-MM-dd")
if ([string]::IsNullOrWhiteSpace($Username)) {
  $Username = "smoke_" + [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
}
$password = "Smoke@123456"
$totalSteps = 16
$step = 0

function Write-Step {
  param([string]$Text)
  $script:step++
  Write-Host "[$script:step/$($script:totalSteps)] $Text"
}

function Invoke-Api {
  param([string]$Method, [string]$Path, $Body = $null, [string]$Token = "")
  $headers = @{}
  if ($Token) { $headers.Authorization = "Bearer $Token" }
  $params = @{
    Method = $Method
    Uri = "$BaseUrl$Path"
    Headers = $headers
    ContentType = "application/json; charset=utf-8"
    TimeoutSec = 120
  }
  if ($null -ne $Body) {
    $json = $Body | ConvertTo-Json -Depth 10
    $params.Body = [System.Text.Encoding]::UTF8.GetBytes($json)
  }
  $response = Invoke-WebRequest @params -UseBasicParsing
  $content = if ($response.RawContentStream) {
    [System.Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray())
  } else {
    $response.Content
  }
  $response = $content | ConvertFrom-Json
  if ($response.code -ne 0) { throw "接口 $Path 返回失败：$($response.message)" }
  return $response.data
}

function Get-ApiStatus {
  param([string]$Method, [string]$Path, $Body = $null, [string]$Token = "")
  $headers = @{}
  if ($Token) { $headers.Authorization = "Bearer $Token" }
  $params = @{
    Method = $Method
    Uri = "$BaseUrl$Path"
    Headers = $headers
    ContentType = "application/json; charset=utf-8"
    UseBasicParsing = $true
    TimeoutSec = 30
  }
  if ($null -ne $Body) {
    $json = $Body | ConvertTo-Json -Depth 10
    $params.Body = [System.Text.Encoding]::UTF8.GetBytes($json)
  }
  try {
    $response = Invoke-WebRequest @params
    return [int]$response.StatusCode
  } catch {
    $status = $_.Exception.Response.StatusCode
    if ($null -eq $status) { throw }
    if ($status -is [int]) { return [int]$status }
    return [int]$status.value__
  }
}

function Assert-Value {
  param($Condition, [string]$Label)
  if (-not $Condition) { throw "断言失败：$Label" }
}

$dietRecordIds = New-Object System.Collections.ArrayList
$fitnessRecordIds = New-Object System.Collections.ArrayList

Write-Step "注册普通用户"
$registered = Invoke-Api -Method POST -Path "/api/user/auth/register" -Body @{
  username = $Username
  password = $password
  nickname = "冒烟测试用户"
}
Assert-Value ($registered.username -eq $Username) "注册接口返回用户名"
Assert-Value ($registered.role -eq "USER") "注册账号角色固定为 USER"

Write-Step "登录并获取 JWT"
$login = Invoke-Api -Method POST -Path "/api/user/auth/login" -Body @{ username = $Username; password = $password }
$token = $login.token
Assert-Value (-not [string]::IsNullOrWhiteSpace($token)) "登录接口返回 token"
Assert-Value ($login.user.id -eq $registered.id) "登录接口返回用户信息"

Write-Step "读取并更新个人健康档案"
$me = Invoke-Api -Method GET -Path "/api/user/me" -Token $token
Assert-Value ($me.username -eq $Username) "GET /api/user/me 返回当前登录用户"
$profile = Invoke-Api -Method PUT -Path "/api/user/me" -Token $token -Body @{
  nickname = "冒烟测试用户"
  gender = "男"
  age = 25
  height = 175
  weight = 70
  bodyFat = 18
  activityLevel = "中度活动"
  fitnessGoal = "减脂"
  dietaryPreferences = @("中式", "清淡")
  allergies = @("虾")
}
$savedAllergies = if ($profile.allergies -is [string]) { @($profile.allergies | ConvertFrom-Json) } else { @($profile.allergies) }
$savedPreferences = if ($profile.dietaryPreferences -is [string]) { @($profile.dietaryPreferences | ConvertFrom-Json) } else { @($profile.dietaryPreferences) }
Assert-Value ($savedAllergies -contains "虾") "健康档案忌口字段已保存"
Assert-Value ($savedPreferences -contains "中式") "健康档案饮食偏好已保存"
Assert-Value ($profile.fitnessGoal -eq "减脂") "健康档案健身目标已保存"

Write-Step "读取食物字典与套餐模板"
$foods = Invoke-Api -Method GET -Path "/api/diet/foods?templates=false&limit=30" -Token $token
Assert-Value ((@($foods)).Count -ge 1) "食物字典返回至少 1 条可选食物"
$templates = Invoke-Api -Method GET -Path "/api/diet/foods?templates=true" -Token $token
Assert-Value ($null -ne $templates) "套餐模板查询返回结果"
$food = @($foods)[0]

Write-Step "饮食记录新增、修改、克隆与删除"
$created = Invoke-Api -Method POST -Path "/api/diet/records" -Token $token -Body @{
  foodId = $food.id
  quantity = 150
  mealType = "午餐"
  recordDate = $today
  remark = "冒烟测试"
}
$dietRecordIds.Add($created.id) | Out-Null
Assert-Value ($created.foodName) "新增饮食记录返回食物名称"
Assert-Value ($created.calories -gt 0) "新增饮食记录已核算热量"
$updated = Invoke-Api -Method PUT -Path "/api/diet/records/$($created.id)" -Token $token -Body @{
  quantity = 200
  mealType = "晚餐"
  recordDate = $today
  remark = "冒烟测试-已修改"
}
Assert-Value ($updated.quantity -eq 200) "饮食记录修改生效"
$cloned = Invoke-Api -Method POST -Path "/api/diet/records/$($created.id)/clone?targetDate=$tomorrow" -Token $token
$dietRecordIds.Add($cloned.id) | Out-Null
Assert-Value ($cloned.id -ne $created.id) "克隆生成新的饮食记录"
Assert-Value ($cloned.quantity -eq 200) "克隆记录沿用源记录克数"
Invoke-Api -Method DELETE -Path "/api/diet/records/$($created.id)" -Token $token | Out-Null
$dietRecordIds.Remove($created.id) | Out-Null
$afterDelete = Invoke-Api -Method GET -Path "/api/diet/records?start=$today&end=$today" -Token $token
Assert-Value ((@($afterDelete | Where-Object { $_.id -eq $created.id })).Count -eq 0) "删除后的饮食记录不再出现在列表中"

Write-Step "套餐模板一键录入与当日营养报告"
if ((@($templates)).Count -ge 1) {
  $template = @($templates)[0]
  $applied = Invoke-Api -Method POST -Path "/api/diet/templates/$($template.id)/apply?date=$today&mealType=$([uri]::EscapeDataString('加餐'))" -Token $token
  Assert-Value ((@($applied)).Count -ge 1) "套餐模板录入生成饮食记录"
  foreach ($item in @($applied)) { $dietRecordIds.Add($item.id) | Out-Null }
} else {
  Write-Warning "未找到套餐模板，跳过模板一键录入校验。"
}
$records = Invoke-Api -Method GET -Path "/api/diet/records?start=$weekStart&end=$tomorrow" -Token $token
Assert-Value ((@($records)).Count -ge 1) "饮食记录列表按日期区间返回数据"
$report = Invoke-Api -Method GET -Path "/api/diet/report?date=$today" -Token $token
Assert-Value ((@($report.records)).Count -ge 1) "当日营养报告包含记录明细"
Assert-Value ($null -ne $report.total.calories) "当日营养报告包含营养合计"
Assert-Value ($null -ne $report.target.calories) "当日营养报告包含目标值"
Assert-Value ((@($report.advice)).Count -ge 1) "当日营养报告包含饮食建议"
Assert-Value ($null -ne $report.trainingDay) "当日营养报告包含训练日标记"
$macroEnergy = [double]$report.target.protein * 4 + [double]$report.target.fat * 9 + [double]$report.target.carbs * 4
Assert-Value ([Math]::Abs($macroEnergy - [double]$report.target.calories) -lt 0.2) "宏量营养目标与总热量闭合"

Write-Step "读取运动项目与保存健身计划"
$exercises = Invoke-Api -Method GET -Path "/api/fitness/exercises" -Token $token
Assert-Value ((@($exercises)).Count -ge 1) "运动项目字典返回至少 1 条"
$exercise = @($exercises)[0]
$plan = Invoke-Api -Method PUT -Path "/api/fitness/plan" -Token $token -Body @{
  items = @(
    @{ exerciseId = $exercise.id; durationMinutes = 30; intensityLevel = 3; dayOfWeek = "星期一" }
  )
}
Assert-Value ((@($plan)).Count -eq 1) "健身计划按星期保存返回 1 条"
Assert-Value ((@($plan))[0].exerciseName) "健身计划回填运动名称"
$planReload = Invoke-Api -Method GET -Path "/api/fitness/plan" -Token $token
Assert-Value ((@($planReload)).Count -eq 1) "健身计划可重新读取"
$suggestion = Invoke-Api -Method GET -Path "/api/fitness/plan/suggestion" -Token $token
Assert-Value ($suggestion.fitnessGoal -eq "减脂") "目标运动方案使用当前健身目标"
Assert-Value ((@($suggestion.items)).Count -ge 3) "目标运动方案返回完整训练与恢复安排"
Assert-Value ([int]$suggestion.recoveryDays -ge 1) "目标运动方案至少包含 1 个恢复日"

Write-Step "运动打卡新增、修改、摘要、恢复反馈与删除"
$checkin = Invoke-Api -Method POST -Path "/api/fitness/records" -Token $token -Body @{
  exerciseId = $exercise.id
  durationMinutes = 30
  intensityLevel = 3
  rpe = 3
  muscleSoreness = 2
  sleepHours = 7.5
  emotionTags = @("状态良好")
  recordDate = $today
  recoveryDay = $false
  remark = "冒烟测试"
}
$fitnessRecordIds.Add($checkin.record.id) | Out-Null
$dietYesterday = Invoke-Api -Method POST -Path "/api/diet/records" -Token $token -Body @{
  foodId = $food.id
  quantity = 120
  mealType = "早餐"
  recordDate = $yesterday
  remark = "冒烟测试第二天营养"
}
$dietRecordIds.Add($dietYesterday.id) | Out-Null
$checkinSecond = Invoke-Api -Method POST -Path "/api/fitness/records" -Token $token -Body @{
  exerciseId = $exercise.id
  durationMinutes = 20
  intensityLevel = 2
  rpe = 3
  muscleSoreness = 2
  sleepHours = 7.5
  emotionTags = @("状态良好")
  recordDate = $yesterday
  recoveryDay = $false
  remark = "冒烟测试第二天"
}
$fitnessRecordIds.Add($checkinSecond.record.id) | Out-Null
Assert-Value ($checkin.record.caloriesBurned -gt 0) "运动打卡返回计算后的消耗热量"
Assert-Value ((@($checkin.record.emotionTags)) -contains "状态良好") "运动打卡返回情绪标签数组"
Assert-Value ($null -ne $checkin.nutritionReminder) "训练日打卡返回练后营养补充提示"
Assert-Value ($null -ne $checkin.adjustment) "运动打卡返回训练调整建议"
$fitnessUpdated = Invoke-Api -Method PUT -Path "/api/fitness/records/$($checkin.record.id)" -Token $token -Body @{
  durationMinutes = 45
  intensityLevel = 4
  rpe = 4
  muscleSoreness = 2
  sleepHours = 6.5
  emotionTags = @("疲惫")
  recordDate = $today
  recoveryDay = $false
  remark = "冒烟测试-已修改"
}
Assert-Value ($fitnessUpdated.durationMinutes -eq 45) "运动记录修改生效"
$fitnessRecords = Invoke-Api -Method GET -Path "/api/fitness/records?start=$today&end=$today" -Token $token
Assert-Value ((@($fitnessRecords)).Count -ge 1) "运动记录列表返回打卡数据"
Assert-Value ((@((@($fitnessRecords))[0].emotionTags)) -contains "疲惫") "运动记录列表保留情绪标签"
$summary = Invoke-Api -Method GET -Path "/api/fitness/summary?start=$weekStart&end=$today" -Token $token
$todaySummary = @($summary | Where-Object { $_.date -eq $today })
Assert-Value ($todaySummary.Count -eq 1) "训练摘要返回当天聚合（仅含存在记录的日期）"
Assert-Value ($null -ne $todaySummary[0].caloriesBurned) "训练摘要包含运动消耗"
Assert-Value ($null -ne $todaySummary[0].trainingLoad) "训练摘要包含训练负荷"
Assert-Value ($null -ne $todaySummary[0].recoveryScore) "训练摘要包含恢复评分"
$adjustment = Invoke-Api -Method GET -Path "/api/fitness/adjustment" -Token $token
Assert-Value ($null -ne $adjustment.needsAdjustment) "恢复反馈返回是否需要调整"
Write-Step "个性化推荐：每日方案、恢复三角、知识库、平台期与对话"
$daily = Invoke-Api -Method GET -Path "/api/recommendation/daily?date=$today" -Token $token
Assert-Value ((@($daily.meals)).Count -ge 1) "每日方案返回按餐次分组的菜品"
Assert-Value ($null -ne $daily.ruleChecks) "每日方案返回营养规则校验"
Assert-Value ($null -ne $daily.knowledge) "每日方案返回可溯源知识库解释"
$recovery = Invoke-Api -Method GET -Path "/api/recommendation/recovery?days=14" -Token $token
Assert-Value ((@($recovery.dates)).Count -eq 14) "睡眠-营养-疲劳三角返回 14 天序列"
Assert-Value ($null -ne $recovery.correlations.sleepAndFatigue) "三角关联返回睡眠-疲劳相关系数"
Assert-Value ($null -ne $recovery.correlations.nutritionAndFatigue) "三角关联返回营养-疲劳相关系数"
Assert-Value ($null -ne $recovery.correlations.sleepAndNutrition) "三角关联返回睡眠-营养相关系数"
$knowledge = Invoke-Api -Method GET -Path "/api/recommendation/knowledge?keyword=$([uri]::EscapeDataString('蛋白质'))&top=5" -Token $token
Assert-Value ($knowledge.indexSize -gt 0) "知识库检索返回索引规模"
Assert-Value ((@($knowledge.matches)).Count -ge 1) "知识库检索返回命中片段"
$plateau = Invoke-Api -Method GET -Path "/api/recommendation/plateau" -Token $token
Assert-Value ($null -ne $plateau.triggered) "平台期检测返回触发标记"
Assert-Value ($plateau.periodDays -eq 14) "平台期检测窗口为 14 天"
$chat = Invoke-Api -Method POST -Path "/api/recommendation/chat" -Token $token -Body @{
  message = "我身高175，体重78公斤，想减脂，忌口虾，口味清淡"
  date = $today
  applyProfile = $false
}
Assert-Value (-not [string]::IsNullOrWhiteSpace($chat.reply)) "对话式推荐返回回复文本"
Assert-Value ($null -ne $chat.extracted) "对话式推荐返回档案抽取结果"
Assert-Value ($null -ne $chat.missing) "对话式推荐返回缺失字段提示"
Invoke-Api -Method DELETE -Path "/api/fitness/records/$($checkin.record.id)" -Token $token | Out-Null
$fitnessRecordIds.Remove($checkin.record.id) | Out-Null
$afterFitnessDelete = Invoke-Api -Method GET -Path "/api/fitness/records?start=$today&end=$today" -Token $token
Assert-Value ((@($afterFitnessDelete | Where-Object { $_.id -eq $checkin.record.id })).Count -eq 0) "删除后的运动记录不再出现在列表中"

Write-Step "拍照识图：食物识别写入与撤销"
# 合成占位图（256×256 PNG）：只为跑通接口契约，不是真实食物照片，真机验收用相机实拍。
# 最小尺寸过小的图片会被模型接口以 400 拒绝，因此这里用一张正常尺寸的图。
# 识图样例图：scripts\smoke-vision-sample.png（一张仿真番茄照片）。用它能把
# “识别 → 命中食物字典 → 写入饮食记录 → 撤销”整条链路跑通。
# 样例图缺失或未配置可用的视觉模型时，脚本自动退回 available=false / 未写库分支，断言依然成立。
$sampleImage = Join-Path $PSScriptRoot "smoke-vision-sample.png"
if (Test-Path -LiteralPath $sampleImage) {
  $probeImage = [Convert]::ToBase64String([System.IO.File]::ReadAllBytes($sampleImage))
} else {
  # 退路：一张 256×256 合成 PNG，只保证接口契约可跑（模型可能识别不出食物）。
  $probeImage = "iVBORw0KGgoAAAANSUhEUgAAAQAAAAEACAYAAABccqhmAAAAAXNSR0IArs4c6QAAAARnQU1BAACxjwv8YQUAAAAJcEhZcwAADsMAAA7DAcdvqGQAAAV8SURBVHhe7dRLchzXFUVRzdSz8nA8JjXsthwUFUHyACBQQH0ya6/G6rDDwrsn9x//+++ffwFNf+w/AB0CAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECAGECcHL/+fe/7mb/b85PAE5kP8gj2N/IuQjAwe0Hd2T72zk+ATiY/ajObP82jkcADmA/nGe0fzPHIAAPtB9Jwb4BjyUAD7AfRdW+C/cnAHey4+eHfSvuRwBubMfO2/btuD0BuKEdOO/bN+S2BOAGdtRcbt+U2xCAK9oR83X7xlyXAFzJDpfr2bfmegTgCnaw3Ma+O18nAF+wA+X29gZ8jQB80g6T+9lb8HkC8Ak7SO5vb8LnCMCFdog8zt6GywnABXaAPN7eiMsIwAft8DiOvRUfJwAfsIPjePZmfIwAvGOHxnHt7XifAPzGDozj2xvyewLwhh0W57G35G0C8IodFOezN+V1AvCKHRPntHflJQEYOyLOa2/LSwLwkx0Q57c35lcC8JMdD+e3N+ZXAvCPHQ7PY2/NDwLg40/Ym/OdAAhAwt6c7/IB2KHwvPb2CMCLkfC89vbEA7AD4fntBuoEgJTdQJ0AkLIbqMsGYIdBx26hTADI2S2UCQA5u4UyASBnt1CWDMAOgp7dRJUAkLSbqBIAknYTVQJA0m6iSgBI2k1UCQBJu4kqASBpN1ElACTtJqpyAdgh0LS7qMoF4JsdAz27iSoBIGk3USUAJO0mqgSApN1ElQCQtJuoEgCSdhNVAkDSbqJKAEjaTVQlA/DNDoKO3UKZAJCzWygTAHJ2C2UCQM5uoSwbgG92GDy/3UCdAJCyG6gTAFJ2A3XpAHyzA+F57e0RgBcj4Xnt7RGAv+1QeD57c74TAAFI2JvznQD8YwfD89hb84MA/GSHw/ntjfmVAPxkx8P57Y35lQCMHRDntbflJQF4xQ6Jc9q78pIAvGKHxPnsTXmdALxhB8V57C15mwD8xg6L49sb8nsC8I4dGMe1t+N9AvABOzSOZ2/GxwjAB+3gOI69FR8nABfY4fF4eyMuIwAX2gHyOHsbLicAn7BD5P72JnyOAHzSDpL72VvweQLwBTtMbm9vwNcIwBftQLmdfXu+TgCuZMfK9exbcz0CcEU7XL5u35jrEoAb2BFzuX1TbkMAbmhHzfv2DbktAbixHThv27fj9gTgTnbs/LBvxf0IwAPsB1C178L9CcAD7QdRsG/AYwnAAexH8oz2b+YYBOBg9sM5s/3bOB4BOLj9qI5sfzvHJwAnsh/cEexv5FwE4OT2g7yl/b85PwGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAMAGAsP8Ds5yIbfXGGMkAAAAASUVORK5CYII="
}
$vision = Invoke-Api -Method POST -Path "/api/diet/vision" -Token $token -Body @{
  image = $probeImage
  mediaType = "image/png"
  mealType = "午餐"
  recordDate = $today
}
Assert-Value ($vision.available -is [bool]) "识图接口返回 available 布尔标记"
Assert-Value (-not [string]::IsNullOrWhiteSpace($vision.message)) "识图接口返回可读提示"
Assert-Value ($null -ne $vision.unmatched) "识图接口返回未匹配食物列表"
Assert-Value ($vision.mealType -eq "午餐") "识图接口回显请求餐次"
$visionItems = @($vision.items)
$visionRecords = @($vision.records)
$visionMatched = @($visionItems | Where-Object { $_.matched })
Assert-Value ($visionRecords.Count -eq $visionMatched.Count) "写入条数与命中食物库的项数一致"
$visionState = ""
if (-not $vision.available) {
  Assert-Value ($visionRecords.Count -eq 0) "识图不可用时不写入任何饮食记录"
  $visionState = "available=false，未写入记录（服务端提示：$($vision.message)）"
} elseif ($visionRecords.Count -eq 0) {
  Assert-Value ($visionMatched.Count -eq 0) "未写库时没有命中食物库的食物"
  $visionState = "模型可用：识别到 $($visionItems.Count) 项，命中食物库 0 项，未写库"
} else {
  $written = $visionRecords[0]
  $afterVision = Invoke-Api -Method GET -Path "/api/diet/records?start=$today&end=$today" -Token $token
  Assert-Value ((@($afterVision | Where-Object { $_.id -eq $written.id })).Count -eq 1) "识图写入的记录出现在当日饮食记录中"
  Invoke-Api -Method DELETE -Path "/api/diet/records/$($written.id)" -Token $token | Out-Null
  $afterUndo = Invoke-Api -Method GET -Path "/api/diet/records?start=$today&end=$today" -Token $token
  Assert-Value ((@($afterUndo | Where-Object { $_.id -eq $written.id })).Count -eq 0) "撤销后识图记录不再出现在列表中"
  $visionState = "模型可用：识别到 $($visionItems.Count) 项，写入 $($visionRecords.Count) 条并撤销"
}
Write-Host "     识图结果：$visionState"

# 图片容错：base64 内容无法解码成受支持的图片时，服务端在调用视觉模型之前就拦下，
# 返回可读提示且不写入记录，避免把无效内容发给模型后白等一次调用。
$badImage = Invoke-Api -Method POST -Path "/api/diet/vision" -Token $token -Body @{
  image = "这不是base64编码的图片内容"
  mediaType = "image/jpeg"
  mealType = "午餐"
  recordDate = $today
}
Assert-Value (-not $badImage.available) "无效图片返回 available=false"
Assert-Value ($badImage.source -eq "照片无法识别") "无效图片返回可读来源标记（实际 $($badImage.source)）"
Assert-Value ((@($badImage.records)).Count -eq 0) "无效图片不写入任何饮食记录"
Write-Host "     图片容错：$($badImage.message)"

Write-Step "健康看板"
$dashboard = Invoke-Api -Method GET -Path "/api/user/dashboard?days=7" -Token $token
Assert-Value ($null -ne $dashboard.user) "看板返回用户信息"
Assert-Value ((@($dashboard.nutritionTrend)).Count -eq 7) "看板热量趋势按天补齐返回 7 天序列"
Assert-Value ($null -ne (@($dashboard.nutritionTrend)[0].protein)) "看板热量趋势含营养素字段（营养构成饼数据源）"
Assert-Value ($null -ne $dashboard.fitnessTrend) "看板返回训练负荷与恢复序列"
Assert-Value ($null -ne $dashboard.bodyTrend) "看板返回体重与体脂趋势"
Assert-Value ($null -ne $dashboard.trainingAdjustment) "看板返回训练调整建议"
Assert-Value ($null -ne $dashboard.plateau) "看板返回平台期检测"
$dashboard30 = Invoke-Api -Method GET -Path "/api/user/dashboard?days=30" -Token $token
Assert-Value ((@($dashboard30.nutritionTrend)).Count -eq 30) "看板支持 30 天区间切换"

Write-Step "权限断言：普通用户越权与未登录访问"
$forbidden = Get-ApiStatus -Method GET -Path "/api/user/admin/users" -Token $token
Assert-Value ($forbidden -eq 403) "普通用户访问管理员接口返回 403（实际 $forbidden）"
$unauthorizedAdmin = Get-ApiStatus -Method GET -Path "/api/user/admin/users"
Assert-Value ($unauthorizedAdmin -eq 401) "未携带 Token 访问管理员接口返回 401（实际 $unauthorizedAdmin）"
$unauthorizedMe = Get-ApiStatus -Method GET -Path "/api/user/me"
Assert-Value ($unauthorizedMe -eq 401) "未携带 Token 访问 /api/user/me 返回 401（实际 $unauthorizedMe）"

Write-Step "请求参数与请求体容错"
$badDays = Get-ApiStatus -Method GET -Path "/api/user/dashboard?days=abc" -Token $token
Assert-Value ($badDays -eq 400) "非数字参数返回 400（实际 $badDays）"
$badMethod = Get-ApiStatus -Method PUT -Path "/api/user/auth/login" -Body @{}
Assert-Value ($badMethod -eq 405) "不支持的请求方法返回 405（实际 $badMethod）"
$invalidWechat = Get-ApiStatus -Method POST -Path "/api/user/auth/wechat" -Body @{}
Assert-Value ($invalidWechat -eq 400) "微信登录缺少 code 返回 400（实际 $invalidWechat）"
$missingParam = Get-ApiStatus -Method POST -Path "/api/diet/templates/1/apply" -Token $token
Assert-Value ($missingParam -eq 400) "缺少必填参数返回 400（实际 $missingParam）"
$rawStatus = 0
try {
  $rawResponse = Invoke-WebRequest -Method PUT -Uri "$BaseUrl/api/user/me" -Headers @{ Authorization = "Bearer $token" } -ContentType "application/json; charset=utf-8" -Body "{ 不是合法 JSON" -UseBasicParsing -TimeoutSec 30
  $rawStatus = [int]$rawResponse.StatusCode
} catch {
  $status = $_.Exception.Response.StatusCode
  if ($null -eq $status) { throw }
  if ($status -is [int]) { $rawStatus = [int]$status } else { $rawStatus = [int]$status.value__ }
}
Assert-Value ($rawStatus -eq 400) "请求体不是合法 JSON 返回 400（实际 $rawStatus）"
$invalidProfile = Get-ApiStatus -Method PUT -Path "/api/user/me" -Token $token -Body @{
  nickname = "非法档案"
  gender = "机器人"
  age = -1
  height = 1
  weight = -5
  bodyFat = 999
  activityLevel = "超能力"
  fitnessGoal = "随便"
}
Assert-Value ($invalidProfile -eq 400) "非法档案字段返回 400（实际 $invalidProfile）"
$invalidPlan = Get-ApiStatus -Method PUT -Path "/api/fitness/plan" -Token $token -Body @{
  items = @(@{ exerciseId = $exercise.id; durationMinutes = -10; intensityLevel = 99; dayOfWeek = "星期八" })
}
Assert-Value ($invalidPlan -eq 400) "非法健身计划返回 400（实际 $invalidPlan）"
$overlongUsername = Get-ApiStatus -Method POST -Path "/api/user/auth/register" -Body @{
  username = ("a" * 51)
  password = "Smoke@123456"
}
Assert-Value ($overlongUsername -eq 400) "超长用户名返回 400（实际 $overlongUsername）"
Write-Host "     参数容错：非法类型/范围/长度均返回 400"

Write-Step "管理员登录与用户账号查询、启停"
$adminLogin = Invoke-Api -Method POST -Path "/api/user/auth/login" -Body @{ username = $AdminUsername; password = $AdminPassword }
$adminToken = $adminLogin.token
Assert-Value (-not [string]::IsNullOrWhiteSpace($adminToken)) "管理员登录返回 token"
Assert-Value ($adminLogin.user.role -eq "ADMIN") "管理员账号角色为 ADMIN"
$found = Invoke-Api -Method GET -Path "/api/user/admin/users?keyword=$([uri]::EscapeDataString($Username))" -Token $adminToken
Assert-Value ((@($found)).Count -eq 1) "按关键字查询到冒烟测试用户"
Assert-Value (-not (@($found)[0].password)) "用户列表不返回密码字段"
Invoke-Api -Method PUT -Path "/api/user/admin/users/$($registered.id)/status" -Token $adminToken -Body @{ status = 0 } | Out-Null
$disabled = Invoke-Api -Method GET -Path "/api/user/admin/users?keyword=$([uri]::EscapeDataString($Username))" -Token $adminToken
Assert-Value ((@($disabled)[0].status) -eq 0) "停用用户状态已更新为 0"
$disabledLogin = Get-ApiStatus -Method POST -Path "/api/user/auth/login" -Body @{ username = $Username; password = $password }
Assert-Value ($disabledLogin -eq 403) "停用账号登录返回 403（实际 $disabledLogin）"
Invoke-Api -Method PUT -Path "/api/user/admin/users/$($registered.id)/status" -Token $adminToken -Body @{ status = 1 } | Out-Null
$enabled = Invoke-Api -Method GET -Path "/api/user/admin/users?keyword=$([uri]::EscapeDataString($Username))" -Token $adminToken
Assert-Value ((@($enabled)[0].status) -eq 1) "启用用户状态已恢复为 1"

Write-Step "社区发布、审核、评论与删除"
$communityPost = Invoke-Api -Method POST -Path "/api/user/community/posts" -Token $token -Body @{ content = "冒烟测试社区动态：今天完成了训练" }
Assert-Value ($communityPost.status -eq "PENDING") "用户发布动态进入待审核状态"
$userPosts = Invoke-Api -Method GET -Path "/api/user/community/posts" -Token $token
Assert-Value ((@($userPosts | Where-Object { $_.id -eq $communityPost.id })).Count -eq 1) "作者可以查看自己的待审核动态"
$pendingPosts = Invoke-Api -Method GET -Path "/api/user/admin/posts?status=PENDING" -Token $adminToken
Assert-Value ((@($pendingPosts | Where-Object { $_.id -eq $communityPost.id })).Count -eq 1) "管理员待审核列表包含新动态"
Invoke-Api -Method PUT -Path "/api/user/admin/posts/$($communityPost.id)/audit" -Token $adminToken -Body @{ status = "APPROVED"; remark = "冒烟审核通过" } | Out-Null
$approvedPosts = Invoke-Api -Method GET -Path "/api/user/community/posts" -Token $token
$approvedPost = @($approvedPosts | Where-Object { $_.id -eq $communityPost.id })[0]
Assert-Value ($approvedPost.status -eq "APPROVED") "审核通过后动态公开展示"
$reporterUsername = "smoke_rep_" + [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$reporter = Invoke-Api -Method POST -Path "/api/user/auth/register" -Body @{ username = $reporterUsername; password = $password; nickname = "举报测试用户" }
$reporterLogin = Invoke-Api -Method POST -Path "/api/user/auth/login" -Body @{ username = $reporterUsername; password = $password }
$reporterToken = $reporterLogin.token
Invoke-Api -Method POST -Path "/api/user/community/posts/$($communityPost.id)/reports" -Token $reporterToken -Body @{ reason = "冒烟举报测试" } | Out-Null
$openReports = Invoke-Api -Method GET -Path "/api/user/admin/community/reports?status=OPEN" -Token $adminToken
$createdReport = @($openReports | Where-Object { $_.postId -eq $communityPost.id })[0]
Assert-Value ($null -ne $createdReport) "用户举报进入管理员队列"
Invoke-Api -Method PUT -Path "/api/user/admin/community/reports/$($createdReport.id)" -Token $adminToken -Body @{ status = "RESOLVED" } | Out-Null
Invoke-Api -Method DELETE -Path "/api/user/me" -Token $reporterToken | Out-Null
Invoke-Api -Method POST -Path "/api/user/community/posts/$($communityPost.id)/comments" -Token $token -Body @{ content = "冒烟测试评论" } | Out-Null
$commentedPosts = Invoke-Api -Method GET -Path "/api/user/community/posts" -Token $token
$commented = @($commentedPosts | Where-Object { $_.id -eq $communityPost.id })[0]
Assert-Value (@($commented.comments).Count -eq 1) "动态评论以 JSON 数组返回"
Invoke-Api -Method DELETE -Path "/api/user/community/posts/$($communityPost.id)" -Token $token | Out-Null
$afterCommunityDelete = Invoke-Api -Method GET -Path "/api/user/community/posts" -Token $token
Assert-Value ((@($afterCommunityDelete | Where-Object { $_.id -eq $communityPost.id })).Count -eq 0) "动态删除生效"

foreach ($id in @($dietRecordIds)) {
  try { Invoke-Api -Method DELETE -Path "/api/diet/records/$id" -Token $token | Out-Null } catch { Write-Warning "饮食记录 $id 清理失败：$($_.Exception.Message)" }
}
foreach ($id in @($fitnessRecordIds)) {
  try { Invoke-Api -Method DELETE -Path "/api/fitness/records/$id" -Token $token | Out-Null } catch { Write-Warning "运动记录 $id 清理失败：$($_.Exception.Message)" }
}

Write-Step "账号自助注销与令牌失效"
$deletedAccount = Invoke-Api -Method DELETE -Path "/api/user/me" -Token $token
Assert-Value ($null -ne $deletedAccount) "账号注销接口返回删除统计"
$afterDeleteStatus = Get-ApiStatus -Method GET -Path "/api/user/me" -Token $token
Assert-Value ($afterDeleteStatus -eq 401) "注销后的旧令牌立即失效（实际 $afterDeleteStatus）"

Write-Host ""
Write-Host "冒烟测试通过：$Username"
Write-Host "已覆盖：注册、登录、个人档案、饮食字典/记录/克隆/套餐模板/报告、运动字典/计划/方案预览/打卡/摘要/恢复、"
Write-Host "个性化推荐每日方案/恢复三角/知识库/平台期/对话、拍照识图与图片容错、健康看板、越权与未登录断言、"
Write-Host "参数与请求体容错、管理员用户查询与启停、社区发布/审核/举报/评论/删除、账号注销。"
