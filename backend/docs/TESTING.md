# 测试与验收说明

> 当前口径（2026-12-16）：后端 28 个测试类、100 项测试；PC 端 5 个文件 14 项；小程序静态校验 + 11 项逻辑测试；接口冒烟 16 步。以下带日期的 5.3～5.8 节是历史阶段快照，不代表当前总数。

## 1. 自动化测试范围

当前仓库包含以下自动化测试：

| 测试类 | 覆盖内容 |
|---|---|
| `DietServiceTest` | 宏量营养素核算、饮食克隆、套餐拆解、训练日/休息日碳水调整及宏量目标闭合 |
| `DietVisionServiceTest` | 识图：模型返回正常 JSON、带代码围栏 JSON、非 JSON 回复、未配置视觉模型时降级、命中食物库后写入；图片预校验：base64 无法解码 / 格式不受支持 / 长度低于阈值时既不调用模型也不写库 |
| `FitnessServiceTest` | MET 运动消耗、连续 3 天疲惫调整、非连续疲惫不触发调整、目标运动方案与疲劳降级 |
| `RecommendationServiceTest` | 协同过滤余弦相似度、冷启动、过敏过滤、营养规则校验、恢复三角分析、14 天平台期检测 |
| `RecommendationComparisonTest` | 纯规则冷启动与“协同过滤 + 营养规则”两条分支的对照验证 |
| `KnowledgeIndexTest` | 知识库切分与知识块编号唯一性、中文二元与拉丁词项分词、检索排序与命中 |
| `NutritionRuleEngineTest` | 菜品层能量密度与膳食纤维判据（脂肪供能比不参与菜品层判定）、按菜品类型映射纤维判据、全天供能比与食物组用量（含烹调油 25~30g）区间校验、多判据降权系数相乘并受下限约束 |
| `RagRecommendationServiceTest` | 索引规模、候选区间判定、关键词检索、未配置大语言模型 API 时的可溯源解释回退 |
| `ConstrainedDishSelectionTest` | 模型仅能选择当前槽位候选、跨槽位/重复/非 JSON 输出回退、离线模型回退 |
| `RecipeLibraryTest` | 菜谱配方按克数解析到食物字典、基名回退匹配、无法解析食材的容错 |
| `FoodProfileLibraryTest` | 936 条微量营养素/过敏原档案加载、知识索引接入、结构化与名称回退过敏匹配 |
| `RecommendationDishPlanTest` | 最终推荐输出复合菜品与每道菜食材克数、全天无重复菜品、全天烹调油区间、全天脂肪供能比超限时的同类型低脂替换、响应不含菜品级脂肪供能比字段 |
| `ProfileExtractorTest` | 对话消息的档案抽取：身高体重目标口味忌口的识别、斤转公斤、全角数字与中文单位归一化、辣味否定表达落到清淡、白名单与范围校验、两次抽取结果的标量覆盖与列表并集 |
| `RecommendationChatServiceTest` | 对话式推荐：档案齐全时输出带食材克数的菜品清单、抽取结果写回档案且不清空未提到的字段、关键字段缺失时只提示补全不生成方案、配方含忌口食材的整道菜被剔除 |
| `JwtInterceptorTest` | 缺失 Token 返回 401、失效 Token 返回 401、令牌指向已删除账号返回 401、令牌指向已停用账号返回 401、普通用户越权返回 403、管理员放行 |
| `UserServiceTest` | 注册固定角色与目标、登录返回 Token 和用户 |
| `CommunityServiceTest` | 动态待审核发布、JSON 评论、归属删除校验、管理员审核与批量昵称视图 |
| `FitnessControllerTest` / `RecommendationControllerTest` | 运动方案接口契约、推荐 `selectionSource`、Bean Validation 400 响应 |
| `DietRecommendationAccuracyTest` / `WorkoutRecommendationAccuracyTest` | 240 例饮食与 120 例运动固定评测、案例准确率和安全硬约束门禁 |
| `CriticalFlowIntegrationTest` | `biye_test` 真实 MySQL 下推荐、运动方案和社区审核全链路，事务回滚 |

PC 管理端 Vitest 共 5 个测试文件 14 项：`router/index.test.js` 校验 admin-only 路由与守卫（`/login` 为唯一公开路由，`/` 重定向到 `/admin/users`，未登录或角色不是 `ADMIN` 一律回登录页），`components/DataTablePanel.test.js` 校验共享表格面板，`utils/format.test.js` 校验格式化工具，`plugins/element.test.js` 校验社区审核页依赖的 Dialog 与 Radio 组件注册。

另有 `frontend/src/utils/responsive.test.js` 校验手机竖屏断点判定与弹窗宽度换算：`isNarrowViewport` 在 700px 与 390px 返回真、701px 与 1440px 返回假；`resolveDialogWidth` 在宽屏保持设计宽度，窄屏输出 `min(设计宽度, 92vw)`，缺省宽度回落到 520px。

小程序用户端（`..\mini`）使用静态校验、11 项 Node 原生逻辑测试和模拟器/真机人工验收，见第 5 节。

## 2. 执行命令

```powershell
# 后端，共 100 项测试；真实集成测试需提供 DB_PASSWORD 环境变量
$env:DB_PASSWORD='<本机密码>'
mvn '-Dskip.frontend=true' test
Remove-Item Env:DB_PASSWORD

# 前端
cd frontend
npm test
npm run build

# 接口冒烟测试（需先启动后端；16 步覆盖小程序依赖的全部接口、管理员、社区举报与账号注销链路）
powershell -File scripts\smoke-test.ps1
```

2026-09-14 本次实现验证结果：

```text
后端：Tests run: 21, Failures: 0, Errors: 0, Skipped: 0
前端：Test Files 1 passed，Tests 2 passed
前端生产构建：vite build 成功，931 modules transformed
可执行 Jar：target/health-fitness-platform-1.0.0.jar
Jar 静态资源：30 个前端构建文件，schema.sql 与 data.sql 均存在
```

2026-09-20 加入检索增强生成链路后的回归结果：

```text
后端：Tests run: 32, Failures: 0, Errors: 0, Skipped: 0
检索链路本机实测：知识块索引 45 条（条款与区间 21 条 + 菜品条目 24 条）
生成层：未配置 LLM_BASE_URL / LLM_API_KEY，explanationSource 返回“本地模板（未配置大语言模型 API）”
```

2026-09-22 改为菜品级输出、脂肪供能比只做全天校验后的回归结果：

```text
后端：Tests run: 39, Failures: 0, Errors: 0, Skipped: 0
检索链路本机实测：条款与区间知识块 21 条，索引总块数＝21 + 食物字典条目数 + 可解析菜谱条目数（本机 55 道菜谱）
菜品级方案：mock 食材下返回 11 道菜（早 2 / 午 3 / 晚 4 / 加餐 2），每道菜含食材克数；全天烹调油合计 30g，落在 25~30g 区间
生成层：未配置 LLM_BASE_URL / LLM_API_KEY，explanationSource 返回“本地模板（未配置大语言模型 API）”
前端：vite build 成功
```

2026-09-22 加入对话式推荐（个性化推荐页面 AI 对话）后的回归结果：

```text
后端：Tests run: 47, Failures: 0, Errors: 0, Skipped: 0
前端：Test Files 6 passed，Tests 12 passed
前端生产构建：vite build 成功，dist 复制进 Jar
对话接口实测（临时用户，验证后已删除）：
  输入“我身高175，体重78公斤，想减脂，口味清淡，忌口虾”后返回 11 道菜（早 2 / 午 3 / 晚 4 / 加餐 2），
  24 项食材克数全部大于 0；配方含虾的“蒜蓉虾仁”整道被剔除；
  全天烹调油 30g 落在 25~30g，全天脂肪供能比 25.9%E 落在 20%~30%E；
  档案写回后 /api/user/me 返回身高 175、体重 78、目标 减脂，消息未提到的性别与活动水平保持原值；
  只说“我最近想减脂，口味清淡”时 missing 返回 height 与 weight，planAvailable 为 false 且不生成方案；
  空消息返回 400；无 Token 与失效 Token 调用 /chat 均返回 401。该轮 32 项接口检查全部通过
生成层：未配置 LLM_BASE_URL / LLM_API_KEY，replySource 返回“本地模板（未配置大语言模型 API）”
页面实测（无头 Chromium，1440×1000）：连续两轮对话各渲染 11 张菜品卡片，控制台无报错；
  对话区高度 520px、内容高度 3810px，可滚动；刷新后四餐方案仍正常渲染
```

2026-09-22 接入大语言模型、对话菜品改为按餐次表格后的回归结果：

```text
后端：Tests run: 47, Failures: 0, Errors: 0, Skipped: 0
前端：Test Files 6 passed，Tests 12 passed
前端生产构建：vite build 成功，dist 复制进 Jar（56 个静态资源）
生成层：设置 LLM_BASE_URL=https://api.deepseek.com、LLM_MODEL=deepseek-chat、LLM_TIMEOUT_MS=20000 后，
  /api/recommendation/chat 的 replySource 与 /api/recommendation/daily 的 knowledge.explanationSource 均返回“大语言模型 API”
本机实测（临时用户，验证后已删除；模型 deepseek-chat）：
  输入“我身高175，体重78公斤，想减脂，口味清淡，忌口虾”时 /chat 用时 4.1~4.5 秒，
    返回 11 道菜（早 2 / 午 3 / 晚 4 / 加餐 2），抽取结果 height 175、weight 78、fitnessGoal 减脂、
    dietaryPreferences[清淡]、allergies[虾]，检索到 3 条知识片段；
    模型回复复述全天约 2038 千卡、蛋白质 24%E、脂肪 25.9%E、碳水 53.5%E 与烹调油 30g，并用【2】【3】标注依据
  输入“我身高178，体重82公斤，想减脂，口味清淡微辣，忌口虾和香菜”时 /chat 用时 6.3~6.5 秒，同样返回 11 道菜
  /daily 用时 1.3~1.6 秒，explanationSource 返回“大语言模型 API”
  运行平台为 JDK 8u31 时，其 cacerts 不含接口站点证书链上的 CA，Java 侧报 PKIX path building failed；
    改用 scripts/llm-truststore.ps1 生成独立信任库并经 -Djavax.net.ssl.trustStore 指定后连通，证书校验保持开启
页面实测（无头 Chromium，1440×1000 与 390×844；登录后进入 /#/recommendation 发起对话）：
  助手气泡按餐次渲染 4 张菜品表格，行数分别为 2 / 3 / 4 / 2（共 11 道菜），
    表列为菜品、热量(千卡)、蛋白/脂肪/碳水(克)、食材用量、推荐依据；
    食材用量按“食材 克数”逐项列出，原菜品卡片计数为 0；
    面板状态标签与每条回复的“回复来源”均显示“大语言模型 API”，控制台无报错；
    390px 下 document.scrollWidth 等于 clientWidth，无页面级横向溢出（表格内部横向滚动）
```

2026-09-22 个性化推荐页改为对话优先版式后的回归结果：

```text
后端：Tests run: 47, Failures: 0, Errors: 0, Skipped: 0
前端：Test Files 6 passed，Tests 12 passed
前端生产构建：vite build 成功，dist 复制进 Jar（56 个静态资源）
本页改动：删除标题区与睡眠-营养-疲劳三角关联面板，日期选择器移入每日营养方案摘要条，
  方案说明与知识依据默认收起为一行折叠条；页面首屏改为助手信息条 + 引导提问卡 + 对话 + 快捷操作行 + 输入区
页面实测（无头 Chromium，1440×1000 与 390×844；登录后进入 /#/recommendation）：
  .page-intro 数量为 0，正文无“三角关联”，.correlation-grid 数量为 0；
  助手信息条为“食动助手 / 在线 · 内容由 AI 生成”，问候语为“Hi，林小满”（取登录用户昵称）；
  引导提问卡 4 张、快捷操作行 4 项，点击提问卡后输入框内容为“我身高175，体重78公斤，想减脂，口味清淡，忌口虾”，用时 6.1~8.7 秒返回 11 道菜（早 2 / 午 3 / 晚 4 / 加餐 2）；
  默认收起时 .knowledge-grid 数量为 0，点击折叠条后为 1，再点一次回到 0；
  用户与助手消息各带 1 个方形头像，回复来源与状态标签均为“大语言模型 API”，控制台无报错；
  390px 下 document.scrollWidth 等于 clientWidth，无页面级横向溢出
接口回归：四大业务域接口检查全部通过（临时用户，验证后连同饮食与运动数据一并删除）
```

同日全链路回归（临时用户，验证后连同饮食与运动数据一并删除）：

```text
四大业务域 32 项接口检查全部通过：
  用户域 /user/me、/user/dashboard、档案更新
  饮食域 /diet/foods、/diet/records 增删与克隆、/diet/report
  健身域 /fitness/exercises、/fitness/plan 读写、/fitness/records 增改删、/fitness/adjustment、/fitness/summary
  推荐域 /recommendation/daily、/recovery、/plateau、/knowledge、/chat
  管理域 /user/admin/users、用户状态管理；普通用户访问管理员接口 403，无 Token 401
```

2026-09-22 手机竖屏（390×844）适配与推荐页收口后的回归结果：

```text
后端：Tests run: 47, Failures: 0, Errors: 0, Skipped: 0
前端：Test Files 6 passed，Tests 12 passed
前端生产构建：vite build 成功，dist 复制进 Jar（57 个静态资源）
页面实测（无头 Chromium，390×844，isMobile，登录后遍历全部页面）：
  9 个页面 document.scrollWidth 均等于 clientWidth 均等于 390，无页面级横向溢出，控制台无报错
弹窗实测（改前 520px/540px/560px/600px/620px 定宽在 390px 视口下右侧被裁、底部按钮点不到）：
  录入饮食记录 min(520px,92vw)、套餐模板 min(560px,92vw)、运动打卡 min(620px,92vw)、
  添加健身计划 min(500px,92vw)
  四个弹窗实测宽度 359px、left 16px、right 374px，底部按钮边界位于 205~357px 之间，均在视口内；
  弹窗内容宽度 357px 未溢出；宽屏仍使用原设计宽度
表格实测：饮食、健身、管理员用户三页在 390px 下 .el-table__fixed-right 数量为 0（窄屏不固定列），
  管理员用户页不再出现固定列盖住“角色”列，横向滚动由表格内部承担
手机访问：server.address 默认 0.0.0.0，前端 axios baseURL 为相对路径 /api，
  手机与电脑连同一 Wi-Fi 时打开 http://<电脑局域网IP>:8080 即为适配后的竖屏页面
推荐页实测（1440×900 与 390×844）：.meal-grid、.meal-card、.dish-item 数量均为 0，
  摘要条、5 项规则校验、折叠知识面板与对话区保留；
  对话返回 4 张餐次表（2/3/4/2 共 11 道菜），首行示例“蒸马铃薯 主食 · 清淡 227.6 7.3 / 0.6 / 50.0 马铃薯 281.0克”，
  回复来源为“大语言模型 API”，控制台无报错，390px 下 scrollWidth 等于 clientWidth
接口回归：四大业务域接口检查全部通过（临时用户，验证后连同饮食与运动数据一并删除）
```

2026-09-23 用户端迁移微信小程序、PC 端收敛为后台管理后的回归结果：

```text
后端：13 个测试类，Tests run: 47, Failures: 0, Errors: 0, Skipped: 0（本次未改动后端源码）
PC 管理端：Test Files 4 passed，Tests 13 passed
PC 管理端生产构建：vite build 成功，383 modules transformed（迁移前为 931）
可执行 Jar：target/health-fitness-platform-1.0.0.jar，28973094 字节（迁移前 29580064）
Jar 静态资源：只剩管理端产物——index.html、brand-mark.svg、LoginForm、AppLayout、AdminUsers
  与共享 chunk，已无 Dashboard/Diet/Fitness/Recommendation/Profile 与 echarts chunk
接口冒烟（scripts/smoke-test.ps1，12 步）：全部通过
  注册、登录、GET/PUT /api/user/me、/api/diet/foods（普通与模板）、
  /api/diet/records 增改删 + clone + templates/{id}/apply + report、
  /api/fitness/exercises + PUT/GET /plan + 打卡增改删 + summary + adjustment、
  /api/recommendation/daily|recovery|knowledge|plateau|chat、/api/user/dashboard?days=7|30
  权限断言：普通用户访问 /api/user/admin/users 返回 403；无 Token 访问返回 401
  管理员链路：管理员登录、按关键字查询用户、停用后该账号登录返回 403、再恢复启用
生成层：未配置 LLM_BASE_URL / LLM_API_KEY，chat 的 replySource 与 daily 的 explanationSource 均回落本地模板
```

2026-09-24 小程序配色重做（黑白为主 + 翡翠绿唯一辅色）、AI 输入栏按钮修复与体脂率改选填后的回归结果：

```text
小程序静态校验：7 个页面，18 个 .js，9 个 .wxml，10 个 .wxss，校验通过
配色：app.wxss 令牌替换为中性黑白 + 翡翠绿（--accent #0b6b4e，tint #eaf6f0，渐变 #14a06b→#0a5c43）；
  tabBar 未选中 #8a928e、选中 #0c0e0d，tabBar 10 个 PNG 按新色重新生成；
  food-picker.wxss 的硬编码色值全部改为 var(..., 字面量兜底)；
  PC 管理端 global.css 使用同一套值（Element UI 主按钮改辅色渐变），brand-mark.svg 改为方形翡翠绿描边标记
图表：utils/charts.js 系列色从旧深绿多彩改为「辅色深 #0b6b4e / 辅色亮 #14a06b / 辅色浅 #7fd1ae / 墨黑 #0c0e0d」，
  轴与图例保持中性灰；实测 4 个图表实例 getOption().color 与预期一致；
  体重与体脂图在 body_fat 全为 0 时只返回「体重」一个系列（体脂系列与右轴自动隐藏）
AI 输入栏：发送按钮此前用 <button> 且未覆盖组件自带 min-width，78rpx 圆钮被横向撑成椭圆；
  补上 width/min-width/max-width 与 margin/padding/font-size 归零后，发送、相机、麦克风三枚圆钮均为 78rpx
菜品分区：助手气泡内每个餐次改为独立白卡（8rpx 辅色竖条 + 辅色浅底标题栏 + accent-line 行分隔），
  菜名墨黑、热量辅色、推荐依据用辅色发丝线说明条；截图确认餐次之间层级明显
体脂率选填：个人中心留空即不提交 bodyFat 字段（后端零改动，保留原值、不追加体脂历史），
  表单标签标注「选填」，概览与身体数据历史显示「未填写」；看板指标卡同步显示「体脂率 未填写」；
  PC 用户管理列表身体数据列同步显示「未填写」
PC 管理端：Test Files 4 passed，Tests 13 passed；vite build 成功；
  重新打包 Jar 后用无头 Chromium 核对 http://localhost:18080/ 登录页与管理页，控制台无报错
后端：未改动业务代码；mvn -DskipTests package 通过（本轮未重跑 JUnit）
环境：本机 8010~8109 端口被系统保留，8080 无法绑定，后端改用 SERVER_PORT=18080，
  config/env.js 指向 http://192.168.50.119:18080（WLAN 地址变化时需同步修改）
```

说明：开发者工具的 mp.screenshot 不抓原生 canvas 图层，看板 5 张图在截图中为空白，因此改用图表实例
参数核对 + ec-canvas.canvasToTempFilePath 导出 PNG 复核（热量趋势轴与虚线、营养素环形三色、双轴图均确认渲染）。

2026-09-23 前端 UI 全面重做（黑白主题 + tabBar 图标 + AI 菜谱推荐 + 拍照识图）后的回归结果：

```text
后端：14 个测试类，Tests run: 52, Failures: 0, Errors: 0, Skipped: 0
  新增 DietVisionServiceTest 5 项：正常 JSON、带代码围栏、非法 JSON、未配置密钥与写入匹配分支
PC 管理端：Test Files 4 passed，Tests 13 passed；vite build 成功
接口冒烟（scripts/smoke-test.ps1，13 步）全部通过，其中第 10 步「拍照识图」：
  available 为布尔、message 非空、unmatched 为数组、mealType 回显「午餐」，写入条数等于命中食物库的项数；
  本机未单独配置 LLM_VISION_MODEL，按回落规则用 LLM_MODEL=deepseek-chat 识图：
  样例图 scripts/smoke-vision-sample.png 被识别为「番茄」，命中食物字典后按 150 克写入 1 条午餐记录
  （备注「AI 识图记录」，22.5 千卡），撤销后当日记录不再包含该条。
  实测输出：模型可用：识别到 1 项，写入 1 条并撤销
小程序静态校验：7 个页面，18 个 .js，9 个 .wxml，10 个 .wxss，校验通过
  tabBar 5 项均声明 iconPath / selectedIconPath，10 个 81×81 PNG 逐个校验存在并目检
小程序运行核对（cli.bat auto + miniprogram-automator 注入 JWT 后逐页截图）：
  看板 / 饮食 / 健身 / AI 菜谱 / 个人中心 / 相机 / 登录 七页均为黑白灰阶，页面控制台无报错；
  仅出现语义色：饮食页「训练日」绿色标签、营养目标条黄色提示、个人中心角色标签；
  AI 菜谱页空态为「Hi，昵称」+ 4 条竖向引导项，底部快捷 chips 4 项，
  输入栏依次为相机圆钮 / 输入框 / 发送按钮（未声明同声传译插件时麦克风按钮按设计隐藏）
PC 管理端运行核对（无头 Chromium，1440×900）：/#/login 白底居中单列，登录后进入 /#/admin/users，
  侧栏选中项黑底白字，表格与表单灰阶，控制台无报错，账号列表 2 条
包体积：主包 1.1 MB（含 10 个 tabBar 图标与 ec-canvas），cli.bat preview 通过
数据库：冒烟与联调产生的 smoke_*、probe_*、ui_* 用户连同其饮食/运动记录一并删除，
  sys_user 只剩 admin 与 tbs 两条真实账号
```

微信开发者工具的 `mp.screenshot` 只返回页面内容区（不含原生导航栏与 tabBar），因此 tabBar 图标改用真实 PNG 在等效尺寸下渲染核对；真机上的 tabBar 与相机取景仍需在真机最终确认。

2026-09-23 修复小程序健康看板弹出「服务器处理失败」后的回归结果：

```text
根因：JwtInterceptor 只校验令牌签名与有效期，不校验账号是否仍然存在或可用。
  联调清理 smoke_* / probe_* / ui_* 测试账号后，模拟器中仍保存着这些账号的旧令牌，
  请求通过拦截器后 userMapper.selectById 返回 null，
  DashboardService 在 user.getBodyMetricHistory() 处抛空指针，被兜底转为 500「服务器处理失败」。
修复：JwtInterceptor 增加账号校验——账号不存在返回 401「登录状态已失效，请重新登录」，
  状态不为 1 返回 401「账号已被停用，请重新登录」，并把 UserContext.set 移到管理员校验之后；
  GlobalExceptionHandler 的 500 兜底改为记录异常堆栈，避免同类问题再次成为排查盲区。
验证（本机 MySQL 8 + 运行中的 Jar）：
  正常用户与 admin：GET /api/user/dashboard?days=7|30 均 200；tbs（id=3）200 且返回 7 天序列
  删除账号后的旧令牌：/api/user/dashboard、/api/user/me、/api/diet/records 一律 401（修复前看板为 500）
  停用账号后的旧令牌：/api/user/dashboard 返回 401「账号已被停用，请重新登录」
  越权回归不变：普通用户访问 /api/user/admin/users 返回 403，缺少令牌返回 401
后端：14 个测试类，Tests run: 57, Failures: 0, Errors: 0, Skipped: 0
  新增 JwtInterceptorTest 2 项：令牌指向已删除账号返回 401、指向已停用账号返回 401
  新增 DietVisionServiceTest 3 项：base64 无法解码、格式不受支持、长度低于阈值，
  三种情况都不调用模型、不写库，返回 available=false 与 source=照片无法识别
客户端错误容错：?days=abc 返回 400「参数 days 取值不合法」、DELETE /api/user/me 返回 405、
  缺少必填 mealType 返回 400「缺少必填参数 mealType」、非法请求体返回 400「请求体不是合法的 JSON」
识图容错：非图片 base64 与截断 PNG 头均返回 source=照片无法识别 且未发起模型调用；正常 PNG 仍识别并写入
接口冒烟（scripts/smoke-test.ps1，14 步）全部通过；识图第 10 步仍为「识别到 1 项，写入 1 条并撤销」，
  并新增图片容错断言；第 13 步为「请求参数与请求体容错」，断言 400/405
数据库：本次验证产生的 probe_ghost_* / probe_ok_* / probe_off_* / smoke_* 用户连同饮食记录一并删除，
  sys_user 仍为 admin 与 tbs 两条真实账号，diet_record 2 条、fitness_record 0 条
```

## 3. 本机 MySQL 8 集成测试

集成测试必须使用 MySQL 8，不使用其他数据库替代。

1. 设置 `DB_HOST`、`DB_PORT`、`DB_NAME`、`DB_USERNAME`、`DB_PASSWORD`。
2. 执行 `mvn clean package`。
3. 运行 `java -jar target/health-fitness-platform-1.0.0.jar`。
4. 检查日志中 schema 与 seed 数据执行成功。
5. 连接数据库，确认创建六张核心表。
6. 按 `docs/DEPLOYMENT.md` 第 5 节的验收流程完成前后端联调与小程序端验收。

实测状态：已完成（2026-09-14）。

```text
MySQL：8.0.37
隔离实例：已完成数据库动态建库、五表初始化与全流程测试
本机实际库：MySQL80 的 biye 数据库
核心表：diet_record、exercise_dictionary、fitness_record、food_dictionary、sys_user，共 5 张
初始化数据：食物字典 27 条、运动字典 12 条、管理员 1 个
清理状态：冒烟测试产生的用户、饮食与健身数据已清理，不影响正式使用
接口联调：静态页面、注册登录、JWT 缺失/失效、普通用户越权、管理员访问、饮食模板、饮食克隆、健身计划、个性化推荐、恢复三角分析、平台期接口、健康看板均通过
```

## 4. 基础性能测试

使用 `scripts/performance-smoke.ps1` 测试高频接口：

```powershell
$env:BASE_URL='http://localhost:8080'
$env:ACCESS_TOKEN='登录后获得的JWT'
.\scripts\performance-smoke.ps1 -Requests 30
```

脚本覆盖：

- 健康看板：`GET /api/user/dashboard?days=7`
- 饮食报告：`GET /api/diet/report?date=当天`
- 健身摘要：`GET /api/fitness/summary?start=&end=`
- 个性化推荐：`GET /api/recommendation/daily?date=当天`

记录平均响应时间、最小值和最大值。正常负载验收建议以实际试点用户和测试机为准；当前报告未规定量化毫秒阈值，因此不得在文档中虚构性能结论。

本机 MySQL80 `biye` 数据库上的 30 次顺序请求实测结果：

| 接口 | 请求数 | 平均毫秒 | 最小毫秒 | 最大毫秒 |
|---|---:|---:|---:|---:|
| 健康看板 | 30 | 7.95 | 6.29 | 18.04 |
| 饮食报告 | 30 | 6.01 | 4.94 | 8.83 |
| 健身摘要 | 30 | 4.23 | 3.27 | 9.18 |
| 个性化推荐 | 30 | 17.11 | 14.14 | 23.21 |

以上数据为本次本机验证记录，不代表生产环境容量承诺。

## 5. 小程序用户端静态校验与人工验收

### 5.1 静态校验

小程序端由 `scripts\validate.ps1` 做结构静态校验，由 `scripts\test.ps1` 运行 Node 原生逻辑测试。静态校验覆盖根配置与全部 JSON 合法性、每个页面 `.js/.json/.wxml/.wxss` 是否齐全、`pages` 与 tabBar 路径一致、tabBar 图标文件存在、tabBar 不含登录页与相机页、自定义组件路径、JS 语法、相对 import、WXML 闭合与大括号配平、WXSS 括号配平、WXML 表达式不含函数调用、`wx:key` 不使用下标、绑定处理函数存在；逻辑测试共 11 项，覆盖助手 Markdown 分段、字典枚举、数字/体脂/JSON/百分比/日期格式化。

2026-12-15 C 方案校验结果：

```text
小程序静态校验：8 个页面，23 个 .js，10 个 .wxml，11 个 .wxss
校验通过，无问题。

逻辑测试：11 passed，0 failed。tabBar 为总览 / 饮食 / 运动 / 社区 / 我的五项，C 方案常态与选中态图标均存在；登录页和相机页不在 tabBar 内。
```

### 5.2 人工验收清单（模拟器已完成项与外部硬件待验项分开）

- [x] 登录与注册：注册后登录成功；Token 失效（401）时提示并跳回登录页
- [x] tabBar：5 项为总览、饮食、运动、社区、我的；C 方案图标与文字存在，JSON 路径一致
- [x] 健康看板：7/14/30 天切换；AI 摄影主卡与悬浮入口；身体状态卡；5 张图的深色轴、网格和系列配置已登记
- [x] 健康看板：恢复反馈提醒、连续疲惫调整提示与 14 天平台期状态
- [x] 饮食管理：日期切换与目标/摄入对比；按餐次列表；新增、编辑、删除；一键克隆；套餐模板一键录入；营养报告与优化建议、练后补充提示
- [x] 健身管理：健身计划按星期增删改；运动打卡（时长/强度/RPE/酸痛/睡眠/情绪标签/恢复日）；本周恢复反馈；训练负荷与恢复趋势图
- [x] AI 菜谱推荐：空态引导区、快捷 chips、时间分隔、气泡、餐次分组菜品卡、长对话滚动和目标运动方案预览
- [x] 拍照页 UI：自定义导航、胶囊避让、四角辅助框、餐次预选、快门和帮助浮层
- [ ] 真机拍照识别：真实取景、生成本地缩略图、模型识别结果气泡和“撤销本次记录”
- [x] 拍照识图降级：未配置视觉模型时弹出“从食物库选择”浮层，搜索食物 + 填克数 + 确认后写入
- [ ] 语音输入：插件可用时按住说话、松手把识别文本填进输入框且不自动发送；插件不可用时麦克风按钮自动隐藏
- [x] 个人中心：健康档案各字段保存生效；退出登录清空本地会话
- [ ] 真机：把 `DEFAULT_BASE_URL` 换成电脑局域网地址后可直连；不同机型下页面适配正常、无页面级横向溢出

> 微信开发者工具的服务端口需在「设置 → 安全设置」中打开，`cli.bat open --project` 才能生效；未打开时只能用图形界面手动导入项目。本次交付采用图形界面导入 + 人工验收，命令行自动化预览未启用。

### 5.3 2026-12-13 模拟器视觉验收

环境：微信开发者工具 Stable v2.01.2510290，基础库 3.17.3；分别检查 390×844 与 320×568 两档模拟屏宽。后端使用 `scripts\start.ps1` 在本机 8080 端口启动，模拟器仅通过本地存储把请求地址临时覆盖为 `http://127.0.0.1:8080`，未修改 `config/env.js` 的局域网默认值。

| 页面 / 场景 | 检查内容 | 结果 |
|---|---|---|
| 登录 / 注册 | 品牌区、分段切换、输入框、主按钮、辅助说明；窄屏注册态完整可达 | 通过 |
| 健康看板 | 指标卡、快捷入口、趋势切换、空态、ECharts 数据态、相关性卡片、平台期卡片 | 通过 |
| 饮食管理 | 每日概览、目标对比、营养进度、建议、空记录态、录入浮层及底部操作 | 通过 |
| 运动管理 | 本周恢复、计划空态、打卡记录、趋势图、运动打卡浮层全部字段与底部操作 | 通过 |
| AI 助手 | 空态引导、快捷 chips、输入栏、长回复气泡、餐次分组和菜品卡 | 通过 |
| 个人中心 | 档案概览、输入字段、性别 / 活动水平 / 目标 / 偏好 / 忌口、历史记录、保存与退出按钮 | 通过 |
| 拍照页 | 自定义导航、胶囊避让、四角辅助框、餐次预选、快门、帮助浮层 | 通过 |

本轮修复：

- 注册态内容高于视口时不再沿用垂直居中，品牌区与底部说明不会再被挤出屏幕。
- 个人中心的微信原生 `button` 不再强制撑满整行，性别、活动水平、健身目标、口味和忌口选项恢复自动宽度与多列换行。
- 拍照页按右上角胶囊实际位置动态预留右边距，帮助按钮不再被遮挡。
- 运动打卡浮层恢复自定义标签的横向输入与添加按钮布局；浮层打开期间隐藏背景 ECharts 原生画布，避免画布盖住表单。

截图证据保存在开发工作目录，不随公开作品集发布；2026-12-16 V3 方案最终截图见 [V3 方案验收截图](../../showcase/screenshots/v3-plog/)，C 方案截图保留为历史阶段记录。

模拟器限制：相机预览仍显示开发者工具的纯色占位画面，真实取景、拍照识别和不同手机的安全区仍需在真机完成最终确认。切换模拟机型后原生 canvas 可能短暂保留旧位置，重新切换一次 tab 会恢复正常。

### 5.4 2026-12-14 需求整改回归（历史阶段）

> 本节保留整改中段证据；当前最终口径与测试数见 5.5。

本轮按 `REQUIREMENTS-AUDIT.md` 的 Critical/Required 顺序完成：

- 恢复 `community_post` 六表、用户发布/评论 API、小程序社区页和管理员内容审核页。
- 将 936 条微量营养素与结构过敏原档案接入 RAG 索引和忌口过滤。
- 修正训练日/休息日宏量目标，使蛋白质、脂肪、碳水对应热量与总目标闭合。
- 缺失食物组按 0g 校验；植物蛋白不再误计入动物性食物。
- 健身记录 `emotionTags` 统一返回数组，修复小程序标签丢失。
- 平台期改为 14 天跨度并要求每日快照；恢复相关系数只使用成对有效数据。
- 无相似邻居时不再标记为协同过滤；输入接口增加长度、范围和枚举校验。
- 无效图片先于模型可用性判断，未配置模型时也能准确返回“照片无法识别”。

回归结果：

```text
后端：68 passed, 0 failed, 0 errors, 0 skipped
PC 管理端：5 files, 14 passed；Vite build 成功（400 modules transformed）
小程序：8 页面，19 JS，10 WXML，11 WXSS，静态校验通过
接口冒烟：15/15 通过，含社区发布/审核/评论/删除与非法请求 400 校验
```

补充视觉验收：

- PC 管理端在 1440×1000 与 390×844 下检查“内容审核”筛选、空态、已通过/待审核切换和审核弹窗；补齐 Element UI `Dialog`、`RadioGroup`、`RadioButton`、`Radio` 注册后，弹窗遮罩、关闭按钮和页面滚动锁定正常，浏览器控制台无报错。
- 小程序在 390×753 模拟器检查“我的”社区入口、社区动态、审核通过状态、评论半屏、评论提交和加载失败重试；辅助文字不低于 24rpx，待审核动态的评论按钮禁用，失败状态提供可点击重试。
- 社区与 PC 审核历史截图保存在开发工作目录，不随公开作品集发布。
- 真机相机取景、不同机型安全区和微信审核环境仍需硬件验收；本轮未将模拟器结果等同于真机结论。

### 5.5 2026-12-14 99% 需求闭环与双推荐准确率

本轮新增：

- 受限大模型选菜：模型只能在规则筛出的槽位候选中选菜，非法、漏选、重复、超时或模型未配置时全量回退；新增 `selectionSource` 标识。
- 目标运动方案：按增肌/减脂/维持、五档活动水平、恢复评分和连续疲惫生成预览，用户确认后复用现有计划保存接口。
- 固定匿名评测集：饮食 240 例、运动 120 例；36 例逐例复核表位于 `deliverables/evaluation/GOLD-REVIEW-36.xlsx`。
- 混合测试：MockMvc 接口测试 + `CriticalFlowIntegrationTest` 连接独立 `biye_test` 数据库，事务回滚不残留测试数据。
- 性能门禁：健康看板、饮食报告、健身摘要、目标运动方案、个性化推荐均计算 P95，错误率必须为 0 且 P95≤2000ms。

执行完整后端测试前需提供数据库环境变量，密码不得写入仓库：

```powershell
$env:DB_PASSWORD='<本机密码>'
mvn '-Dskip.frontend=true' test
Remove-Item Env:DB_PASSWORD
```

最终结果：

```text
后端：93 passed, 0 failed, 0 errors, 0 skipped
PC 管理端：5 files, 14 passed；Vite build 成功（420 modules transformed）
小程序：8 页面，23 JS，10 WXML，11 WXSS，静态校验通过；11 项逻辑测试通过
接口冒烟：15/15 通过，含目标运动方案、受限模型回退和社区全链路
性能：全部接口错误率 0，P95 最高 23.44ms（目标运动方案 6.75ms）
```

准确率门禁：

| 指标 | 饮食推荐 | 运动方案 |
|---|---:|---:|
| 正确案例 | 240/240 | 120/120 |
| 案例准确率 | 100% | 100% |
| 安全硬约束错误 | 0 | 0 |
| P@5 | 60.00% | 70.00% |
| R@5 | 75.00% | 94.00% |
| F1@5 | 66.67% | 78.21% |
| NDCG@5 | 78.77% | 93.67% |

主门禁是完整方案案例准确率；P@5/R@5/F1@5/NDCG@5 作为排序辅助指标如实记录。该结果来自固定离线评测集，不声明为线上真实用户准确率。

交付与视觉证据：

- 36 例逐例复核表：[GOLD-REVIEW-36.xlsx](../deliverables/evaluation/GOLD-REVIEW-36.xlsx)。
- Excel 已由 Microsoft Excel 完整重算并导出 4 页横向 PDF；2 个统计公式无错误，饮食 24/24、运动 12/12 均为“符合”并附逐例理由，摘要公式为 36/36。未发现裁切或残留分页。该复核是固定数据逐例核对，不等同于真实用户问卷。
- 稳定 PDF 证据：[GOLD-REVIEW-36-视觉复核.pdf](../deliverables/evaluation/GOLD-REVIEW-36-视觉复核.pdf)。开题报告视觉复核保存在外部论文目录，不随代码仓库发布。
- 目标运动方案模拟器历史验收截图保存在开发工作目录，不随公开作品集发布。
- 新版开题报告 Word 已完成 OOXML 结构审计，并由 Microsoft Word 导出 11 页 PDF 逐页复核，未发现文字裁切、表格越界或末页缺失。
- 真实用户在线体验与线上准确率列为后续工作，本阶段不采集或编造真实用户数据。

### 5.6 2026-12-14 外部条件验收

- 真实模型：使用本机 DeepSeek 凭据和最终 Jar 运行 `scripts/llm-acceptance.ps1`，结果为 `replySource=大语言模型 API`、`selectionSource=LLM_LIMITED`、`vision=大语言模型视觉识别`，识别 1 项并自动撤销记录；测试用户已清理。
- 管理员密码：已轮换既有 `admin` 密码，使用 BCrypt 更新数据库，并用新密码登录 8080 服务验证；明文仅存在当前用户的 DPAPI 加密文件 `work/credentials/admin-credential.clixml`，不进 Git。
- 微信公众平台：已提交“用户生成内容场景声明”，后台状态为“已声明”（用户资料、文本、人工审核把关）；“用户隐私保护指引”后台显示“已更新”。对照草稿见 `WECHAT-PRIVACY-GUIDE.md`。
- 真机预览：`work/device-preview-20261214/preview-qr.png` 已生成，AppID 为 `wxba5db1eee0702c7e`，预览包 1.2 MB；真机摄像头取景和隐私授权仍需手机扫描后确认。
- 远端 CI：`mini/.github/workflows/ci.yml` 已准备；主仓库没有 remote，当前无法替用户创建或推送 GitHub 仓库。

### 5.7 2026-12-15 C 方案模拟器视觉验收

环境：微信开发者工具 Stable v2.01.2510290，基础库 3.17.3，iPhone 15 Pro Max 模拟器；后端本机 8080，专用验收账号写入 1 条饮食记录、1 条训练记录和完整健康档案。C 方案截图作为历史证据保留在开发工作目录，不随公开仓库发布。

自动化实际截图并检查：登录、总览首屏与中部、饮食首屏与记录区、运动首屏与记录区、社区、我的、AI 助手空态、AI 实际回复（2 条消息）、食物选择面板、拍照页、相机帮助浮层。`miniprogram-automator` 返回的总览 `__charts` 键为 `#calorie-chart`、`#macro-chart`、`#load-chart`、`#body-chart`、`#recovery-chart`，运动页为 `#summary-chart`，6 个实例均已创建；模拟器 WebView 截图不包含原生 canvas 像素，因此图表颜色以配置检查与实例状态为证，未把空白截图画布误判为图表缺失。

本轮修复：

- 首页 AI 悬浮按钮移至 WebView 底部安全区上方，不再压住 7/14/30 天周期切换；页面底部增加滚动余量。
- 运动页只保留“记录一次训练”为荧光绿主按钮，“生成目标方案”“保存计划”降为深色次按钮，恢复单主操作层级。
- AI 回复实测包含多段文字与列表换行，保持 26rpx、1.68 行高和块间距，不挤成密集文本墙；用户气泡内的标题、引用和加粗统一改回深色前景，保证荧光绿底上的对比度。
- 食物选择搜索框、列表、底部操作栏与相机帮助卡均已按 C 方案改为深色面，登录账号明文与测试数据不写入仓库配置。

限制：相机预览在开发者工具中为纯色占位；真机取景、拍照授权、微信一键登录、邮箱验证码和真实支付外条件仍需后续外部环境验证。

### 5.8 2026-12-15 公共上线能力回归

- 后端：28 个测试类，94 项测试，0 failures，0 errors，1 skipped；新增 `AiQuotaServiceTest` 与 `AccountAuthServiceTest`，覆盖 AI 成本记录、每日额度阻断和微信新用户建档/发 token。
- PC 管理端：Vitest 5 个文件 14 项全部通过，`vite build` 成功；内容审核页新增用户举报队列与处理按钮。
- 小程序：8 个页面、23 个 `.js`、10 个 `.wxml`、11 个 `.wxss` 静态校验通过，11 项逻辑测试全部通过；预览包 1.7 MB（1,796,868 字节）。
- 新版后端 jar 已在本机 MySQL 旧库上启动并完成幂等增量迁移；实测账号密码登录、`/api/user/me` 新字段映射、社区列表正常，配置缺失时微信登录明确返回 503，不伪报登录成功。
- 实测创建一次性测试账号后调用 `DELETE /api/user/me` 成功，再次登录返回 401，确认账号与个人数据删除链路有效。
- 新增未配置外部服务时的降级/错误口径：微信 AppSecret 未配置返回 503；SMTP 未配置或发送失败返回 503；社区关闭开关返回 503；社区开启且内容安全必填时，无微信身份或检测失败会阻止发布/评论。

外部待验：真实微信 AppSecret 的 `jscode2session` 与 `msgSecCheck`、腾讯企业邮 SMTP 实发、腾讯云 COS 备份恢复、公网 HTTPS 证书/备案和真机授权。部署模板与操作顺序见 `docs/DEPLOY-TENCENT-LIGHTHOUSE.md`。

### 5.9 2026-12-16 全项目整改回归

- 后端全量测试：28 个测试类、98 项，0 failures，0 errors，1 skipped；真实 MySQL 集成测试在设置 `DB_PASSWORD` 时执行。
- PC 管理端：5 个测试文件、14 项通过，Vite 生产构建成功。
- 小程序：8 个页面、23 个 `.js`、10 个 `.wxml`、11 个 `.wxss` 静态校验通过，11 项逻辑测试全部通过。
- 接口冒烟脚本已移除错误的 `DELETE /api/user/me → 405` 断言，改为验证不支持的方法、微信登录参数校验、社区举报处理、账号自助注销与注销后的 401；完整执行仍需管理员密码和运行中的后端。
- 最终 Jar 已在本机 8080 启动并实际执行 16 步接口冒烟：**16/16 通过**，测试账号在最后一步自助注销，验证旧令牌立即失效。
- 安全回归：密码重置提升 `token_version` 并使旧 JWT 失效；微信绑定接口拒绝已属于其他账号的 OpenID；AI 月度预算通过 `ai_budget_month` 原子预占与结算。
- 文档回归：README、用户手册、项目结构、隐私指引、摘要、部署与腾讯云清单统一到 V3 食动 Plog 和公共上线能力；带日期旧记录保留为历史快照。

### 5.10 2026-12-16 V3 食动 Plog 动态审查与修复

- 环境：微信开发者工具 Stable v2.01.2510290，基础库 3.17.3，iPhone 15 Pro Max 模拟器；本机 8080 后端 + 专用验收账号（3 天饮食/运动/身体历史与社区待审/通过动态）。
- 代码审查发现并修复：饮食记录操作三按钮超出屏幕；原生 `button` 默认宽度使登录验证码、个人页自定义添加按钮等偏宽；注册/找回态表单与登录 Hero 文案重叠；`ec-canvas` 的 `WxCanvas` 缺少 `removeEventListener` 导致图表 `dispose` 报错；饮食/社区 FAB 在滚动缩小后切页返回可能停留在缩小态。
- 动态验收结果：8 个页面、登录/注册/找回、5 个 tab 页、AI 助手、相机页、社区有帖/错误态全部通过；所有页面 `button.btn` 与操作区几何检查无横向溢出，控制台 0 error；5 张看板图与运动摘要图导出非空，横轴日期升序，图例居中，无纵轴名冲突；tab 切回后 FAB 状态和图表重新渲染正常。
- 静态/逻辑门禁：小程序 `scripts/validate.ps1` 通过、11 项逻辑测试通过；后端全量 `mvn -Dskip.frontend=true test` 100/100 通过；PC 端 5 个测试文件 14 项通过、Vite 生产构建成功。
- 证据：模拟器截图与图表导出见 `main/work/v3-ui-acceptance-20261216/`，公开仓库副本为 `showcase/screenshots/v3-plog/`。

## 6. 最终验收清单

- [x] 注册、登录、JWT 失效与权限拦截
- [x] 个人信息、健康目标、偏好与忌口保存
- [x] 饮食录入与热量、蛋白质、脂肪、碳水自动核算
- [x] 每日营养分析报告与饮食优化建议
- [x] 训练日碳水上调、休息日碳水下调和练后补充提醒
- [x] 套餐模板一键录入和历史记录一键克隆
- [x] 健身计划制定、运动打卡与运动消耗自动核算
- [x] RPE、肌肉酸痛、睡眠和情绪标签记录
- [x] 连续 3 天疲惫后的强度下调与主动恢复日建议
- [x] 按增肌/减脂/维持生成每周运动方案预览，并确认后写入现有计划
- [x] 协同过滤结合营养规则的推荐与冷启动
- [x] 菜品营养知识库切分、向量化与内存检索索引
- [x] 菜品级输出：每道菜给出食材克数，按餐次热量份额求解用量，全天 11 道菜不重复
- [x] 菜品层能量密度与膳食纤维降权，以及全天脂肪供能比超限时的同类型低脂菜品替换
- [x] 全天供能比与膳食指南食物组用量（含烹调油 25~30g）的区间校验报告
- [x] 检索片段与校验结果注入提示后的可溯源解释，未配置大模型时回退本地模板
- [x] 大模型仅在安全候选中选菜排序，越界/非法输出由规则引擎整单回退
- [x] 饮食 240 例、运动 120 例固定匿名评测，两个领域案例准确率均为 100%，安全硬约束错误为 0
- [x] MockMvc 接口测试、`SpringBootTest` 真实 MySQL 关键链路与 P95≤2000ms 性能门禁通过
- [x] 连续 14 天体重或体脂无明显变化时的平台期建议
- [x] 小程序健康看板用 `ec-canvas` 展示热量、营养素、体重与体脂、训练负荷与恢复评分、睡眠-营养-疲劳三角关联
- [x] 双端形态落地：用户端功能全部在小程序，PC 端承载管理员登录、用户管理和社区内容审核（含 admin-only 路由与守卫回归）
- [x] PC 管理端移除 React / three / GSAP / echarts 依赖后构建通过，产物小于迁移前
- [x] 主题按端分化：小程序采用 C「专业运动实验室」深色主题，PC 管理端保留中性灰阶 + 翡翠绿；两端共用业务接口但不强行共用视觉令牌
- [x] 看板 5 张图改为深色网格与坐标、荧光绿主系列、电光蓝/暖橙辅助系列；体重与体脂图在无体脂数据时隐藏体脂系列
- [x] AI 助手气泡按餐次分区（深色卡片 + 辅色竖条 + 次级标题栏），长回复保留 Markdown 分段、标题、加粗、列表与代码块样式，不再挤成文本墙
- [x] 体脂率改为选填：留空不提交该字段并显示「未填写」，个人中心、健康看板与 PC 用户列表三处一致
- [x] AI 输入栏发送按钮与相机、麦克风圆钮尺寸一致（78rpx），不再被微信 button 组件自带样式撑成椭圆
- [x] 小程序 tabBar 改为总览 / 饮食 / 运动 / 社区 / 我的五项 V3 实心图标 + 文字（10 个 PNG），预览包约 1.5 MB
- [x] 「个性化推荐」收敛为「AI 菜谱推荐」单一对话流，菜品直接渲染在助手气泡内
- [x] 新增拍照识图 `POST /api/diet/vision`：识别即写入并支持撤销，未配置视觉模型时降级不写库
- [x] 社区动态发布、JSON 评论、管理员审核和小程序社区入口
- [x] 六张核心表在新库脚本中一致落地
- [x] 微量营养素/结构过敏原档案接入知识索引和忌口过滤
- [x] `scripts/smoke-test.ps1` 16 步接口冒烟全部通过，覆盖小程序依赖的全部接口、拍照识图、输入校验、社区举报/审核、管理员链路及账号注销
- [x] 微信一键登录、既有账号绑定微信、邮箱验证码找回/绑定、密码重置旧令牌失效和账号自助注销
- [x] AI 每日 10 次与月度 100 元原子预算保护，超额或失败自动回退本地规则
- [x] 社区功能开关、微信文本内容安全、用户举报与管理员处理队列
- [x] 可执行 Jar 部署，静态前端由 Spring Boot 提供
- [x] 部署说明、接口说明和用户操作手册

