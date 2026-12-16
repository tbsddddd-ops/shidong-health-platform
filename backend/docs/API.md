# 接口说明

所有业务接口前缀为 `/api`，统一返回 JSON：

```json
{
  "code": 0,
  "message": "操作成功",
  "data": {},
  "timestamp": "2026-09-14 10:00:00"
}
```

除注册、登录外，请求头必须携带：

```http
Authorization: Bearer <JWT>
```

令牌校验在 `JwtInterceptor` 完成：除校验签名与有效期外，还会按令牌中的用户 ID 读取账号。账号已被删除或状态为停用（`status != 1`）时，接口一律返回 `401`（`登录状态已失效，请重新登录` 或 `账号已被停用，请重新登录`），不再进入业务逻辑。因此管理员在 PC 端停用账号后，该账号已签发的令牌立即失效，无需等待令牌过期；小程序端的 401 处理会清除本地会话并跳回登录页。

登录接口对同一“客户端地址 + 用户名”组合实施失败限流：5 分钟内累计 5 次失败后返回 429。该限流为当前单体部署的内存实现，多实例部署时应替换为共享存储。所有 HTTP 响应附带 CSP、`X-Content-Type-Options`、`X-Frame-Options`、`Referrer-Policy` 和权限策略；HTTPS 请求附带 HSTS。

## 调用方说明

小程序用户端（`D:\STUDY\Poject\Capstone\mini`）与 PC 管理端（`frontend/`）共用同一套接口与 JWT，后端不区分调用方：

| 接口范围 | 小程序用户端 | PC 管理端 |
|---|---|---|
| `/api/user/auth/**` | 使用登录、注册、微信登录、邮箱找回 | 仅使用 `login`（管理员登录） |
| `/api/user/me`、`/api/user/dashboard` | 使用 | 不使用 |
| `/api/diet/**`、`/api/fitness/**`、`/api/recommendation/**` | 使用 | 不使用 |
| `/api/user/admin/**` | 不使用 | 使用 |

接口对 PC 端而言「不再使用」但不删除。双端迁移后新增了拍照识图 `POST /api/diet/vision` 和目标运动方案预览 `GET /api/fitness/plan/suggestion`，其余既有契约保持兼容。小程序 `wx.request` 不受浏览器同源策略约束，因此 `WebMvcConfig` 的 CORS 白名单保持原有 PC 开发端口，没有为小程序放宽。

## 错误码

| HTTP 状态 | `code` | 触发场景 |
|---|---|---|
| 400 | 400 | 业务校验失败、`@Valid` 校验失败、参数取值类型不合法（如 `?days=abc`）、缺少必填参数、请求体不是合法 JSON |
| 401 | 401 | 未携带令牌、令牌无效或过期、令牌对应的账号已被删除或停用 |
| 403 | 403 | 普通用户访问 `/api/user/admin/**`；停用账号尝试登录 |
| 404 | 404 | 路径不存在，由 Spring 静态资源兜底返回，响应体是 Spring 默认错误结构而非本文的统一结构 |
| 405 | 405 | 请求方法不属于该接口 |
| 429 | 429 | 登录失败次数过多，5 分钟后重试 |
| 500 | 500 | 未预期的服务端异常，统一返回 `服务器处理失败`，并在后端日志打印异常堆栈 |

除 404 外，错误响应都使用本文开头给出的统一结构，`data` 为 `null`。客户端只需按 `code` 判断，不必解析堆栈或英文异常信息。

## 用户模块

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/user/auth/register` | 注册普通用户 |
| POST | `/api/user/auth/login` | 登录并返回 `token`、`user` |
| POST | `/api/user/auth/wechat` | 小程序 `wx.login` code 换取微信身份并返回 `token`、`user` |
| POST | `/api/user/auth/email/code` | 向已绑定邮箱发送 `RESET_PASSWORD` 验证码，60 秒内不可重复发送 |
| POST | `/api/user/auth/password/reset` | 使用邮箱、验证码和新密码重置密码；提升 `token_version`，使旧 JWT 立即失效 |
| GET | `/api/user/me` | 获取当前用户健康档案 |
| PUT | `/api/user/me` | 更新健康档案、目标、偏好与忌口 |
| POST | `/api/user/me/email/code` | 已登录用户向待绑定邮箱发送 `BIND_EMAIL` 验证码 |
| PUT | `/api/user/me/email` | 验证码校验通过后绑定或更换邮箱 |
| POST | `/api/user/me/wechat` | 已登录用户名账号使用 `wx.login` code 绑定微信 OpenID；已被其他账号绑定则拒绝 |
| DELETE | `/api/user/me` | 自助注销账号并删除该用户的饮食、训练、动态、AI 用量与验证码记录；管理员不可自助注销 |
| GET | `/api/user/dashboard?days=7` | 健康数据看板聚合数据 |
| GET | `/api/user/community/posts` | 社区动态列表：公开已通过内容与本人动态 |
| POST | `/api/user/community/posts` | 发布社区动态，初始状态为待审核 |
| POST | `/api/user/community/posts/{id}/comments` | 对已通过动态发表评论 |
| DELETE | `/api/user/community/posts/{id}` | 删除本人动态 |
| POST | `/api/user/community/posts/{id}/reports` | 举报已公开动态，同一用户对同一动态只能举报一次 |
| GET | `/api/user/admin/users?keyword=&page=&pageSize=` | 管理员查询用户；传分页参数时返回分页对象 |
| PUT | `/api/user/admin/users/{id}/status` | 管理员启用或停用账号 |
| GET | `/api/user/admin/posts?status=&page=&pageSize=` | 管理员按 `PENDING/APPROVED/REJECTED` 查询动态；传分页参数时返回分页对象 |
| PUT | `/api/user/admin/posts/{id}/audit` | 管理员审核动态并记录备注 |
| GET | `/api/user/admin/community/reports?status=OPEN` | 管理员查看举报队列 |
| PUT | `/api/user/admin/community/reports/{id}` | 管理员将举报标记为 `RESOLVED` 或 `REJECTED` |

`PUT /api/user/me` 请求字段：

```json
{
  "nickname": "健康用户",
  "gender": "男",
  "age": 24,
  "height": 175,
  "weight": 70,
  "bodyFat": 18,
  "activityLevel": "中度活动",
  "fitnessGoal": "增肌",
  "dietaryPreferences": ["中式", "清淡"],
  "allergies": ["虾"]
}
```

固定枚举：健身目标为 `增肌`、`减脂`、`维持`；活动水平为五档；角色为 `USER`、`ADMIN`。档案、健身计划、社区内容和审核请求均在接口层使用 Bean Validation 校验长度、范围与枚举。

管理端列表的兼容规则：不传 `page`/`pageSize` 时仍返回数组（用户最多 200 条、动态最多 100 条）；传任一分页参数时返回 `{records,total,page,pageSize,pages}`。`pageSize` 最大 50，`page` 小于 1 时按 1 处理。PC 管理端当前使用分页对象。

社区动态请求示例：

```json
{
  "content": "今天完成了 30 分钟慢跑，状态不错。"
}
```

动态响应包含 `comments` 数组、`status`、`auditRemark` 和 `canDelete`。评论以 JSON 数组保存在 `community_post.comments`。

## 饮食模块

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/diet/foods?keyword=&templates=false&limit=` | 查询食物或套餐模板；单次最多返回 100 条 |
| GET | `/api/diet/records?start=&end=` | 查询本人饮食记录；单次最多返回 500 条 |
| POST | `/api/diet/records` | 新增饮食记录并自动核算营养 |
| PUT | `/api/diet/records/{id}` | 修改用量、餐次、日期或备注 |
| DELETE | `/api/diet/records/{id}` | 删除本人饮食记录 |
| POST | `/api/diet/records/{id}/clone?targetDate=` | 一键克隆历史记录 |
| POST | `/api/diet/templates/{id}/apply?date=&mealType=` | 套餐模板一键录入 |
| GET | `/api/diet/report?date=` | 每日营养报告与优化建议 |
| POST | `/api/diet/vision` | 拍照识图：识别照片中的食物并直接写入饮食记录 |

新增饮食记录：

```json
{
  "foodId": 6,
  "quantity": 150,
  "mealType": "午餐",
  "recordDate": "2026-09-14",
  "remark": "水煮"
}
```

餐次固定为 `早餐`、`午餐`、`晚餐`、`加餐`。训练日碳水目标在当日计算值基础上上调 10%，休息日下调 10%。

### 拍照识图 `/api/diet/vision`

请求体：

```json
{
  "image": "<base64，不带 data URL 前缀>",
  "mediaType": "image/jpeg",
  "mealType": "午餐",
  "recordDate": "2026-09-23"
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `image` | 是 | 图片 base64 内容，空值返回 400；超过 9,000,000 字符（约 6.5MB 原图）返回 400 |
| `mediaType` | 否 | 图片 MIME 类型，缺省按 `image/jpeg` 处理 |
| `mealType` | 否 | 写入餐次，取值为四个固定餐次之一；非空但不是合法餐次时返回 400。缺省按当前时间推断 |
| `recordDate` | 否 | 写入日期，缺省为当天 |

服务端把图片以 `content:[{type:"text"},{type:"image_url",...}]` 的形式发给多模态模型，要求只返回 JSON 数组 `[{foodName, grams}]`；解析出的食物名先按启用中的食物字典做精确匹配，再去括号重试，最后模糊匹配。命中项复用 `DietService.add` 写入对应餐次（备注标注“AI 识图记录”），热量与三大营养素仍由本地食物字典核算，与手工录入同源。最多处理 12 项。

调用模型之前会先校验图片本身：base64 无法解码、解码后不足 128 字节、或头部字节不是 jpeg / png / gif / webp 时，直接返回 `available=false`、`source=照片无法识别` 与「请重新拍摄」的提示，不发起外部调用也不写库，客户端据此提示重拍并展示「从食物库手动挑选」的降级入口。`mediaType` 只用于告知模型，服务端不会因为声明类型与实际图片类型不一致而拒绝请求。

响应 `data` 字段：

| 字段 | 说明 |
|---|---|
| `available` | 是否真正完成了模型调用；未配置视觉模型、图片未通过校验、调用失败或解析失败均为 `false`，且**不写入任何记录** |
| `model` | 本次使用的视觉模型名（`LLM_VISION_MODEL`，留空时回落 `LLM_MODEL`） |
| `source` | `大语言模型视觉识别`、`未配置视觉识别模型` 或 `照片无法识别` |
| `mealType` / `recordDate` | 本次写入使用的餐次与日期 |
| `items` | 识别到的食物，每项含 `foodName`、`matched`、`foodId`、`unit`、`grams`、`recordId`、`calories`、`protein`、`fat`、`carbs`、`note` |
| `unmatched` | 未在食物库中找到的食物名，可由客户端引导用户手动补录 |
| `records` | 已写入的 `DietRecord` 列表，客户端可直接用于展示与撤销（撤销即 `DELETE /api/diet/records/{id}`） |
| `message` | 可直接展示给用户的中文提示 |

图片只在本次请求内使用，服务端不落库；系统使用用户、食物、饮食、运动、健身、社区六张核心表。

## 健身模块

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/fitness/exercises?keyword=` | 查询运动字典；单次最多返回 200 条 |
| GET | `/api/fitness/plan` | 获取健身计划 |
| GET | `/api/fitness/plan/suggestion` | 按健身目标、活动水平和恢复状态生成每周方案预览 |
| PUT | `/api/fitness/plan` | 保存健身计划 |
| GET | `/api/fitness/records?start=&end=` | 查询健身记录；单次最多返回 500 条 |
| POST | `/api/fitness/records` | 运动打卡并自动核算消耗 |
| PUT | `/api/fitness/records/{id}` | 修改打卡反馈 |
| DELETE | `/api/fitness/records/{id}` | 删除本人运动记录 |
| GET | `/api/fitness/adjustment` | 查询连续疲惫调整建议 |
| GET | `/api/fitness/summary?start=&end=` | 查询训练负荷和恢复评分 |

运动打卡：

```json
{
  "exerciseId": 2,
  "durationMinutes": 30,
  "intensityLevel": 3,
  "rpe": 4,
  "muscleSoreness": 2,
  "sleepHours": 7.5,
  "emotionTags": ["工作疲惫"],
  "recordDate": "2026-09-14",
  "recoveryDay": false,
  "remark": "慢跑"
}
```

RPE、肌肉酸痛和运动强度范围为 1～5；连续 3 天标记 `疲惫` 或 `工作疲惫` 时，调整建议为强度下调 1 级并增加 1 个主动恢复日。

运动记录接口的 `emotionTags` 始终返回字符串数组；写入时同样接受字符串数组。

`GET /api/fitness/plan/suggestion` 返回 `fitnessGoal`、`activityLevel`、`strategy`、`trainingDays`、`recoveryDays`、`adjusted`、`items` 和 `safetyNotes` 字段。`items` 中每项包含运动编号、名称、类型、星期、时长、强度与推荐理由；该接口只生成预览，用户确认后调用 `PUT /api/fitness/plan` 保存，避免自动覆盖手工计划。

## 推荐模块

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/recommendation/daily?date=` | 生成每日个性化饮食方案 |
| GET | `/api/recommendation/recovery?days=7` | 睡眠-营养-疲劳三角关联分析 |
| GET | `/api/recommendation/plateau` | 执行 14 天平台期检测 |
| GET | `/api/recommendation/knowledge?keyword=&top=5` | 检索菜品营养知识库，返回知识块编号、类型、标题、出处、相似度与文本 |
| POST | `/api/recommendation/chat` | 对话式推荐：从一条自然语言消息抽取身高、体重、口味与忌口，写回个人档案后返回菜品方案 |

每日方案按早餐、午餐、晚餐、加餐返回；`method` 标识协同过滤结合营养规则或冷启动方式；`ruleChecks` 固定返回热量、蛋白质、脂肪、多样性和忌口过滤五项结果，由菜品级方案计算。

`dishes` 仍是本接口的完整方案数据。小程序「AI 菜谱推荐」页已收敛为一个对话流，只调用 `POST /api/recommendation/chat`，不再直接调用本接口；对话接口的 `plan` 字段与 `/daily` 结构完全一致，菜品在助手气泡内按餐次渲染。

最终推荐以复合菜品输出，放在 `dishes` 字段，key 仍为 `早餐`、`午餐`、`晚餐`、`加餐`，值为菜品数组。以下为该字段的结构示例（营养数值随食材克数变化，此处仅示意字段与类型）：

```json
{
  "dishes": {
    "早餐": [
      {
        "dishName": "西红柿炒蛋",
        "dishType": "荤菜",
        "cuisine": "中式",
        "taste": "酸甜",
        "mealType": "早餐",
        "score": 0.63,
        "penalty": 1.0,
        "reason": "偏好匹配中式；食材组合匹配减脂；历史行为热度较高",
        "ingredients": [
          { "foodName": "番茄", "grams": 300 },
          { "foodName": "鸡蛋", "grams": 150 }
        ],
        "calories": 120.30,
        "protein": 22.10,
        "fat": 10.20,
        "carbs": 5.85,
        "fiber": 3.60
      }
    ]
  }
}
```

菜品字段：

| 字段 | 说明 |
|---|---|
| `dishName` / `dishType` / `cuisine` / `taste` | 菜名、菜品类型（主食、荤菜、素菜、汤、加餐）、菜系、口味 |
| `mealType` | 该菜品被安排到的餐次 |
| `score` | 菜品综合得分（协同过滤、口味、健身目标、热度加权） |
| `penalty` | 菜品层规则降权系数，1.0 表示未降权 |
| `reason` | 推荐依据原文 |
| `ingredients` | 本份量每种食材的名称与克数 |
| `calories` / `protein` / `fat` / `carbs` / `fiber` | 按 `ingredients` 克数用食物字典实时重算的本份量营养合计 |

`meals` 语义收窄为食材级回退：仅当菜谱库无法组配出任何菜品时，才按原有 `RecommendationItem` 结构填充，字段名与元素类型不变；此时 `dishes` 的各餐次为空数组。响应中不含菜品级脂肪供能比字段，脂肪供能比只在 `rangeChecks.energyRatio` 按全天校验。

`knowledge` 字段描述检索增强生成链路：

| 字段 | 说明 |
|---|---|
| `pipeline` | 链路名称：协同过滤候选生成 + 知识库检索增强 + 营养规则校验 |
| `indexSize` | 本次内存索引包含的知识块数量 |
| `retrieved` | 检索到的知识片段，含 `id`、`type`、`title`、`source`、`score`、`text` |
| `rangeChecks.energyRatio` | 全天蛋白质、脂肪、碳水化合物供能比及其推荐区间与出处 |
| `rangeChecks.foodGroup` | 全天谷类、蔬菜、水果、动物性食物、奶类、大豆坚果、烹调油用量及其推荐区间 |
| `rangeChecks.tips` | 区间校验的可执行建议 |
| `candidateAdjustments` | 被降权或替换的候选，含规则编码、实测值、方向、降权系数与原因 |
| `selectionSource` | `LLM_LIMITED` 表示模型仅在安全候选中完成选菜排序，`RULE_FALLBACK` 表示规则回退 |
| `explanation` | 方案说明，每条结论用【编号】标注检索到的知识片段 |
| `explanationSource` | `大语言模型 API` 或 `本地模板（未配置大语言模型 API）` |

### 对话式推荐 `/api/recommendation/chat`

请求体只接收一条用户消息与可选日期，档案字段全部由服务端抽取，不接受客户端直接提交结构化档案：

```json
{
  "message": "我身高175，体重78公斤，想减脂，口味清淡，忌口虾",
  "date": "2026-09-22",
  "applyProfile": true
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `message` | 是 | 用户消息原文，空消息返回 400；超过 500 字按前 500 字处理 |
| `date` | 否 | 目标日期，缺省为当天 |
| `applyProfile` | 否 | 是否把抽取到的档案写回个人档案，缺省为 `true` |

响应 `data` 字段：

| 字段 | 说明 |
|---|---|
| `reply` | 回复正文，引用知识片段时用【编号】标注 |
| `replySource` | `大语言模型 API` 或 `本地模板（未配置大语言模型 API）` |
| `extracted` | 本条消息新抽取到的字段，可能为空对象 |
| `collected` | 合并个人档案后的完整字段，含 `height`、`weight`、`fitnessGoal`、`dietaryPreferences`、`allergies` 等 |
| `missing` | 仍需补齐的关键字段：`height`、`weight`、`fitnessGoal` |
| `requiredFields` | 关键字段清单，固定为上述三项 |
| `profileApplied` | 是否成功把抽取结果写回个人档案 |
| `planAvailable` | `missing` 为空时调用推荐链路并置为 `true`，否则为 `false` 且 `plan` 为 `null` |
| `recommendations` | 扁平化的菜品清单，每项含 `mealType`、`dishName`、`dishType`、`taste`、`calories`、`protein`、`fat`、`carbs`、`fiber`、`score`、`penalty`、`reason` 与 `ingredients[{foodName, grams}]` |
| `highlights` | 从规则校验结果中提取的方案要点：`calories`、`targetCalories`、`energyRatio`、`foodGroup` |
| `knowledge` | 检索到的知识片段（最多 3 条），含 `id`、`title`、`source`、`text` |
| `plan` | 与 `/daily` 完全一致的完整方案；未生成时为 `null` |

抽取结果只使用白名单取值：目标为增肌/减脂/维持，活动水平为久坐至极高活动五档，口味为中式/西式/清淡/咸香/鲜香/酸甜/甜/辛香，忌口为食物字典中的 14 类过敏原；身高 100~250cm、体重 20~300kg、年龄 10~100 岁，超出范围的值直接丢弃。未配置大语言模型时，档案抽取与回复均改用本地规则与本地模板，功能保持可用。

推荐接口与拍照识图共用同一套生成层配置：地址与密钥只从环境变量 `LLM_BASE_URL`、`LLM_API_KEY` 读取；文本模型与超时取 `LLM_MODEL`、`LLM_TIMEOUT_MS`，识图另有 `LLM_VISION_MODEL`（留空回落 `LLM_MODEL`）与 `LLM_VISION_TIMEOUT_MS`（默认 30000）。这些值不写入源码或配置默认值；配置步骤与旧版 JDK 的信任库补充方式见 `docs/DEPLOYMENT.md` 的 4.1 节。配置生效后 `replySource` 与 `explanationSource` 返回 `大语言模型 API`，调用失败或超时则回落为本地模板，接口仍然可用；识图要求模型能接受图片输入，并用 `scripts/llm-acceptance.ps1` 单独验收，模型不支持图片时接口返回 `available=false`。

公共部署默认启用 AI 配额保护：每用户每日最多 10 个模型请求，全局自然月估算费用上限 100 元；只有真正发起模型调用才写入 `ai_usage`，同一对话请求内的多次模型调用合并为一行。请求开始前通过 `ai_budget_month` 原子预占 `AI_RESERVATION_YUAN`（默认 0.05 元），结束时按实际估算结算并释放未用预占，避免并发请求同时绕过月度上限。单个对话请求的收支 token 由模型返回的 `usage` 字段记录，缺失时按字符长度估算，费用单价通过 `AI_INPUT_COST_PER_MILLION`、`AI_OUTPUT_COST_PER_MILLION` 配置。达到每日或月度上限后，模型层返回空结果，由既有规则链路与本地模板继续回答，接口仍返回成功；达到 80% 时应用日志输出 `AI 月度费用估算` 告警。费用为估算值，云厂商实际账单以腾讯云/模型服务商后台为准。
