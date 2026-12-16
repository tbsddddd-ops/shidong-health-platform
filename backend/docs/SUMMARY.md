# 三阶段优化总结

> 范围说明：第 2～6 章记录的是用户端迁移到小程序之前、PC 前端独自承载全部用户页面时的三阶段优化结果，属于历史记录。用户端迁移微信小程序、PC 端收敛为后台管理之后的当前形态，见 `docs/PROJECT-STRUCTURE.md` 第 5 节与本文第 8 节。

## 1. 交付范围

- 前端源码变更：40 个文件，其中新增 14、修改 23、删除 3。
- 文档新增：3 个，`docs/PERFORMANCE.md`、`docs/DESIGN.md`、`docs/SUMMARY.md`。
- 连同 44 张截图，相对优化前基线共变更 87 个文件。
- 前后截图：44 张，包含 9 页优化前/后的全页截图，以及对应的 Lighthouse final screenshot。
- 后端 Java、`docs/API.md`、路由 `path/meta` 与路由测试断言未修改。
- `package-lock.json` 自基线提交后未升级依赖版本。

## 2. 阶段 1：响应速度

| 资产 | 优化前 | 优化后 | 验收 |
|---|---:|---:|---:|
| 主 JS | 898.65 KB | 191.59 KB | ≤450 KB，通过 |
| ECharts chunk | 1008.89 KB | 317.84 KB | ≤400 KB，通过 |
| 主 CSS | 239.72 KB | 133.73 KB | 下降 44.2% |
| 全部 JS | 2022.88 KB | 1186.45 KB | 下降 41.4% |
| 全部 CSS | 296.91 KB | 188.59 KB | 下降 36.5% |
| 生产图片 | 2936.26 KB | 572.51 KB | ≤600 KB，通过 |

11 路由 Lighthouse 中位数：

- LCP：713–1704 ms，全部 ≤2.0 s。
- CLS：最高 0.035，全部 ≤0.1。
- TBT：最高 10 ms。
- 交互探针：未观测到达到 16 ms 的 event entry；无真实用户 RUM，不能替代字段 INP。

主要手段：ECharts 按需加载、Element UI 按需注册、图片 WebP/压缩、移除滚动面板 blur 与 hover 位移、合并 resize、保证图片尺寸。

P1.6 结论：9 页没有缺失 key、没有同元素 v-if/v-for、没有滚动监听或连续输入监听，因此没有无依据的列表代码改动。

## 3. 阶段 2：代码冗余

新增共享单元：

| 单元 | 用途 | 测试 |
|---|---|---|
| `src/utils/format.js` | 数字、日期、JSON 列表解析 | 3 项 |
| `src/components/MetricCard.vue` | 指标卡 | 1 项 |
| `src/components/DataTablePanel.vue` | 表格面板 | 1 项 |
| `src/components/FormDialog.vue` | 表单弹窗外壳 | 1 项 |

- 格式逻辑在 Dashboard、Diet、Fitness、Recommendation、Profile、AdminUsers 中复用。
- 删除未引用 `footer-avatars.png`、`footer-herbal.png` 和两个无用 delay 类。
- API 调用仍集中在 `src/api/modules.js`，未改变请求参数、错误行为、路由或 DOM 语义。
- 测试总计：6 个测试文件、12 个测试，全部通过。

## 4. 阶段 3：UI 设计与排版

- 新增 `docs/DESIGN.md`，记录色板、语义变量、字号、间距、栅格、圆角、阴影、交互状态、响应式及 9 页布局规范。
- 认证页保留深色品牌叙事，缩小过度字号与卡片高度，移除无限循环动画。
- Dashboard、Diet、Fitness 统一 hero、指标、图表和辅助信息层级。
- Recommendation、Profile 强化主从关系，减少同权重卡片和装饰性边框。
- AdminUsers 统一浅色 hero、筛选、表格密度和状态表达。
- 1024px 启用紧凑侧栏；1280px 与 1024px 均无横向溢出。
- 补齐 skip link、焦点态、主要表单标签、标题层级、日期/进度/筛选语义和主要颜色对比度。

阶段 3 最终 Lighthouse：

- LCP：713–1704 ms。
- CLS：最高 0.035。
- TBT：最高 10 ms。
- Performance：92–100。

## 5. 验收对照

| 验收项 | 结果 | 状态 |
|---|---|---|
| 主包 JS ≤450 KB | 191.59 KB | 通过 |
| ECharts chunk ≤400 KB | 317.84 KB | 通过 |
| 图片总量 ≤600 KB | 572.51 KB | 通过 |
| LCP ≤2.0 s | 最大 1704 ms | 通过 |
| INP ≤200 ms | 合成交互无 ≥16 ms 条目；TBT ≤10 ms | 实验室通过，无字段数据 |
| 无重复结构 | 格式、指标卡、状态标签、表格面板、表单弹窗已抽离 | 通过 |
| 无未使用依赖 | 运行时依赖均在用，`@vue/test-utils` 已用于组件测试 | 通过 |
| 测试全绿 | 6 文件 / 12 测试 | 通过 |
| 9 页符合 DESIGN.md | 9 页均完成截图与规则核对 | 通过 |
| 无布局抖动 | CLS ≤0.035 | 通过 |

## 6. 遗留问题与未做项

- 项目没有 web-vitals RUM，因此 INP 只有合成交互和 TBT 证据，没有真实用户字段分位数。新增运行时依赖被约束禁止，未为此加入 SDK。
- Element UI 2.15.14 内部生成的 Dropdown、Radio 和 InputNumber 仍有部分 ARIA 语义缺口；修复需要替换第三方组件或侵入其内部 DOM，当前未做破坏性修改。
- 未新增 ChartPanel 外壳。BaseChart 已承担图表生命周期，页面级标题结构差异较大，强行再包一层会增加 DOM 与 scoped style 风险。
- 未增加后端分页、缓存或 API 改造；接口契约与后端源码按要求保持不变。
- Lighthouse 均为本机 desktop 合成测试，不等同于不同网络和真实用户设备上的字段性能。

## 7. 证据位置

- 性能数据：`docs/PERFORMANCE.md`
- 设计规范：`docs/DESIGN.md`
- 优化前截图：`docs/screenshots/before/`
- 优化后截图：`docs/screenshots/after/`
- Lighthouse final screenshot：`docs/screenshots/after/lighthouse/`

## 8. 双端形态迁移（2026-09-23）

按开题报告规定落地「用户端小程序 + PC 端后台管理」的双端形态：

### PC 管理端

- 只保留管理员登录（`LoginForm.vue`）与用户账号管理（`AdminUsers.vue`），以及 `AppLayout`、`DataTablePanel`、`PageIntro`、`utils/format|responsive`、`api/http.js`、`api/modules.js`（裁剪为 `authApi` + `adminApi`）。
- 删除面向用户的落地页与登录注册页、`Dashboard` / `Diet` / `Fitness` / `Recommendation` / `Profile` 五个业务页，以及仅被它们使用的图表、指标卡、表单弹窗与 React / three / GSAP 动效组件。
- 路由收敛为 `admin-only`：`/login` 为唯一公开路由，`/` 重定向到 `/admin/users`，未登录或角色不是 `ADMIN` 一律回登录页。

### 微信小程序用户端

- 新增原生小程序工程 `D:\STUDY\poject\bishe\mini`（AppID `wxba5db1eee0702c7e`），页面按后端业务域分目录：`pages/login`、`pages/dashboard`、`pages/diet`、`pages/fitness`、`pages/recommendation`、`pages/profile`。
- 请求层封装 `wx.request`，统一注入 `Authorization: Bearer <JWT>`、解析 `{code,message,data}`、401 提示并跳登录、403 提示无权访问，LLM 相关接口单独放宽到 60 秒超时。
- 图表使用 `echarts-for-weixin` 的 `ec-canvas`，健康看板渲染 5 张图，其中「睡眠-营养-疲劳三角关联」与三个相关系数由 `/api/recommendation/recovery` 提供。
- 不使用第三方 UI 组件库、不引入 npm、不做分包、不使用微信云开发。

### 后端与接口

- 后端零业务改动：小程序直接复用既有 `/api/user`、`/api/diet`、`/api/fitness`、`/api/recommendation` 接口与 JWT 体系，没有新增或变更任何对外接口。
- 对 PC 端不再使用但保留的接口：`/api/user/me`、`/api/user/dashboard`、`/api/user/auth/register`、`/api/diet/**`、`/api/fitness/**`、`/api/recommendation/**`。

### 验证结果

```text
后端：13 个测试类，Tests run: 47, Failures: 0, Errors: 0, Skipped: 0（后端源码未改动）
PC 管理端：Test Files 4 passed，Tests 13 passed；vite build 成功，383 modules transformed（迁移前 931）
可执行 Jar：28973094 字节（迁移前 29580064），Jar 内静态资源只剩管理端产物
接口冒烟：scripts/smoke-test.ps1 共 12 步全部通过，覆盖小程序依赖的全部接口与管理员查询/启停链路
小程序静态校验：app.json 与 6 个页面 JSON 合法、tabBar 路径一致、全部 .js 通过 node --check、WXML/WXSS 配平无异常
```

当前遗留：2026-12-13 已完成小程序模拟器视觉验收，记录见 `docs/TESTING.md` 第 5.3 节；真机取景、拍照识别与不同手机安全区仍需在真机确认。微信开发者工具的服务端口默认关闭，命令行 `cli.bat` 打开项目需先在「设置 → 安全设置」中开启。
## 9. 前端 UI 全面重做（2026-09-23）

按「推翻全部前端 UI 设计」的要求，把小程序 6 个页面与 PC 管理端统一重构为黑白极简版式，并把推荐页改写为单一对话流、新增拍照识图与语音输入。

### 设计令牌

- 小程序在 `app.wxss` 的 `page { --... }` 中声明灰阶令牌，各页 wxss 只用 `var()` 引用；PC 管理端在 `src/styles/global.css` 的 `:root` 中声明同一套值。原深绿 `#0a302a`、青柠 `#d7f36b`、薄荷与暖调状态色全部移除。
- 语义状态色只保留成功 `#1f7a45`、警告 `#b07d12`、危险 `#b3261e`，仅用于标签、提示条与状态点。
- 布局语言统一为「页头（大标题 + 一行说明）→ 小标签 + 1px 描边白卡 → 描边分隔行 → 三态按钮（黑底白字 / 白底描边 / 纯文字）」；取消投影，只保留 `--focus-ring` 焦点光晕。
- 健康看板 5 张 `ec-canvas` 图保留原有彩色系列，坐标轴 `#e5e5e5`、网格 `#f0f0f0`、图例与提示文字 `#737373`。

### tabBar 图标

- 新增 `scripts/gen-tabbar-icons.py`，用 PIL 按 4 倍超采样绘制 10 个 81×81 实心 PNG（看板 / 饮食 / 健身 / AI 菜谱 / 个人中心 各含常态中灰 `#8c8c8c` 与选中态纯黑 `#000000`），输出到 `images/tabbar/`。
- `app.json` 每项补 `iconPath` / `selectedIconPath`，文案第 4 项取 `AI菜谱`（页面标题仍为「AI 菜谱推荐」）。
- 主包含 10 个图标后仍为 1.1 MB，`cli.bat preview` 通过。

### AI 菜谱推荐页

- 整页收敛为一个满高对话流：空态引导区（`Hi，{昵称}` + 4 条竖向引导项）→ 消息流（`MM/DD HH:mm` 时间分隔 + 左右气泡 + 头像）→ 底部快捷 chips → 输入栏（相机圆钮 / 输入框 / 麦克风或发送双状态）。
- 删除「每日营养方案」「按餐次用餐」「方案说明与知识依据」「14 天连续观察」四个区块及其 data 与渲染逻辑；菜品沿用餐次分组，直接渲染在助手气泡内。
- 页面只调用 `POST /api/recommendation/chat`，不再调用 `/daily`、`/plateau`、`/knowledge`（后端保留这三个接口），客户端 `recommendationApi` 删除对应包装；`/recovery` 仍供看板使用。

### 拍照识图与语音

- 新增相机页 `pages/camera`（自定义导航、全屏取景、四角辅助框、餐次 chips 按当前时间预选、白色圆形快门；无相册、无 AR、仅后置摄像头），拍照后压缩并把 base64 回传推荐页。
- 新增 `POST /api/diet/vision`：把图片以 `content:[{type:text},{type:image_url,...}]` 交给多模态模型，要求只返回 `[{foodName, grams}]`；识别出的食物名按启用中的食物字典精确匹配、去括号重试、模糊匹配，命中项复用 `DietService.add` 写入对应餐次（备注「AI 识图记录」），返回 `{available, model, source, mealType, recordDate, items, unmatched, records, message}`。图片只在本次请求内使用，服务端不落库，五张核心表结构未变。
- 识图结果在对话流里以「带缩略图的用户气泡 + 识别结果助手气泡」呈现，并附「撤销本次记录」；不可用或全部未匹配时弹出 `components/food-picker` 半屏浮层，走与手工录入相同的饮食记录接口。
- 语音使用微信「同声传译」插件：按住说话、松手把识别文本填进输入框且不自动发送。`app.json` 未声明插件时 `requirePlugin` 抛错被捕获，`voiceSupported=false` 自动隐藏麦克风按钮。
- 后端新增可选配置 `LLM_VISION_MODEL`（留空回落 `LLM_MODEL`）与 `LLM_VISION_TIMEOUT_MS`（默认 30000），复用既有 `LLM_BASE_URL` / `LLM_API_KEY`。

### PC 管理端

- `global.css` 变量整体替换为灰阶，Element UI 主色改黑底白字；`LoginForm.vue` 改为白底居中单列（去掉深色渐变、光晕与装饰层）；`AppLayout.vue` 改为白底侧栏 + 黑色选中项；`public/brand-mark.svg` 改为黑色描边。

### 验证结果

```text
后端：14 个测试类，Tests run: 52, Failures: 0, Errors: 0, Skipped: 0（含新增 DietVisionServiceTest 5 项）
PC 管理端：Test Files 4 passed，Tests 13 passed；vite build 成功，产物仍由 pom.xml 打入 Jar
接口冒烟（scripts/smoke-test.ps1，13 步）：全部通过
  新增第 10 步「拍照识图」：断言 available 为布尔、message 可读、unmatched 存在、mealType 回显，
  写入条数等于命中食物库的项数；样例图被识别为「番茄」后按 150 克写入午餐记录并撤销
  （实测输出：模型可用：识别到 1 项，写入 1 条并撤销）；未配置可用模型时断言不写入任何记录
小程序静态校验：7 个页面，18 个 .js，9 个 .wxml，10 个 .wxss，校验通过
  tabBar 检查已反转为「必须配置图标且文件存在」，10 个 PNG 逐个校验并目检
小程序运行：用 cli.bat auto 开启自动化后用 miniprogram-automator 逐页核对
  看板 / 饮食 / 健身 / AI 菜谱 / 个人中心 / 相机 / 登录 七页黑白一致性通过，控制台无报错
```

遗留：微信开发者工具的 `mp.screenshot` 只返回页面内容区，原生导航栏与 tabBar 不在截图内，因此 tabBar 图标改用真实 PNG 在等效尺寸下渲染核对，真机上的 tabBar 与相机取景仍需在真机最终确认。

## 10. 配色细化与交互修复（2026-09-24）

按「重新搭配整个小程序颜色」「按钮太大」「体脂率改选填」「菜品推荐分区明显」四条反馈，在上一节灰阶基底上引入唯一辅色，并修掉三个具体缺陷。

### 配色令牌

- 小程序 `app.wxss` 与 PC `src/styles/global.css` 继续共用同一套值：中性灰阶（`--black #0c0e0d`、`--ink #1a1d1b`、`--text #3c4340`、`--muted #78817d`、`--line #e6ebe8`、`--canvas #f2f5f3`）承担约 90% 界面，翡翠绿作为唯一辅色（`--accent #0b6b4e`、`--accent-strong #0a5c43`、`--accent-bright #14a06b`、`--accent-light #7fd1ae`、`--accent-tint #eaf6f0`、`--accent-line #cfe6dc`、`--accent-grad`）。
- 约束：辅色只出现在主按钮、进度条、分区竖条、选中态与图表系列；渐变只用于主按钮、品牌标记与头像。正文与辅助文字继续走灰阶，辅色文字一律取 `--accent-strong`（对白底对比度约 7:1）。
- tabBar 未选中 `#8a928e`、选中 `#0c0e0d`，`scripts/gen-tabbar-icons.py` 重跑生成 10 个 PNG；`app.json` 页面底色改 `#f2f5f3`。
- 健康看板 5 张图放弃上一节的彩色系列，改为「辅色深浅三档 + 墨黑」：热量趋势 `[accent, muted]`、营养素构成 `[accent, accent-light, ink]`、训练负荷与恢复 `[accent, ink]`、体重与体脂 `[accent, accent-bright]`、睡眠-营养-疲劳三角关联 `[accent, ink, accent-bright]`；柱状图用 `echarts.graphic.LinearGradient` 做辅色渐变。
- PC 管理端同步同一套值：`global.css` 变量与 Element UI 主按钮、开关、头像、标签改辅色渐变或辅色，`brand-mark.svg` 改为翡翠绿描边。

### 发送按钮尺寸

- 现象：AI 菜谱推荐页输入栏的发送按钮宽度异常，被拉成横条。
- 根因：`button` 标签自带 `min-width`、内边距与行高，而 `.round-btn` 只约束了 `width`。
- 修复：`.round-btn` 逐项压掉 `min-width` / `max-width` / `margin` / `padding` / `line-height` 并加 `box-sizing: border-box`，锁定 78rpx 圆形，与左侧相机圆钮同尺寸；保留墨黑圆底 + 白箭头（`.round-send`），长按录音态切辅色实心。

### 菜品分区

- AI 菜谱推荐页助手气泡内的按餐次菜品改为独立卡片：`overflow:hidden` + 描边圆角，标题栏左侧 8rpx 辅色竖条配 `--accent-tint` 浅底，餐次标题取 `--accent-strong`，菜品之间用 `--accent-line` 发丝线分隔，菜名加粗、热量取辅色、推荐依据改为辅色发丝线说明条。
- 本次只调整 AI 对话气泡内的菜品，饮食管理页未改动。

### 体脂率选填

- `pages/profile/profile.js` 的 `form.bodyFat` 默认空串，载入时仅当 `>0` 才回填；`save()` 只在非空时校验 `0 < 值 ≤ 80` 并写入 `payload.bodyFat`，留空则不传该字段，后端 `UserService.updateProfile` 的 `if (request.getBodyFat() != null)` 分支保留原值，无需改后端。
- 新增 `utils/format.js` 的 `bodyFatText(value)`（`>0` 显示 `x.x%`，否则「未填写」），个人中心概览与身体历史、看板指标卡统一改用；标签改为「体脂率（%）· 选填」，占位提示「不清楚可留空，不填不影响推荐」。PC 管理端 `utils/format.js` 加等价的 `bodyFatLabel`，用户列表体脂列显示「未填写」。
- 看板 `bodyTrend` 增加 `hasBodyFat` 判断：体脂全为 0 时只画体重单轴，不再出现贴底的体脂线。

### 验证结果

```text
后端：业务代码零改动；mvn -DskipTests package 构建通过，Jar 已更新
PC 管理端：vitest 4 文件 13 用例通过；vite build 通过；无头浏览器打开 18080 的登录页与用户管理页无控制台报错，体脂列显示「未填写」
小程序静态校验：7 个页面、18 个 .js、9 个 .wxml、10 个 .wxss，全部通过
小程序运行：automator 逐页截图核对（AI 空态、AI 菜品气泡、看板、个人中心、饮食、健身、登录）
  图表用 ec-canvas.canvasToTempFilePath 导出 PNG 复核：环形图三色 #0b6b4e / #7fd1ae / #0c0e0d
  与 4 个实例 getOption().color 均符合预期；发送圆钮与相机圆钮实拍等宽
```

### 环境说明

- 本机 `netsh interface ipv4 show excludedportrange protocol=tcp` 显示 8010–8109 为系统保留端口段，非管理员进程无法绑定 8080，因此联调后端改用 `SERVER_PORT=18080` 启动；小程序 `config/env.js` 的 `DEFAULT_BASE_URL` 同步为 `http://192.168.50.119:18080`。

## 11. 会话令牌校验与错误响应修复（2026-09-23）

### 现象

小程序健康看板四个指标卡全为 `0.0`，中部弹出 `服务器处理失败`。

### 根因

`JwtInterceptor` 只校验令牌的签名与有效期，不校验令牌对应的账号是否仍然存在或可用。清理联调产生的 `smoke_*` / `probe_*` / `ui_*` 测试账号后，模拟器本地存储里仍是这些账号的旧令牌：请求通过拦截器进入 `DashboardService.overview`，`userMapper.selectById(userId)` 返回 `null`，随后 `user.getBodyMetricHistory()` 抛空指针，被 `GlobalExceptionHandler` 的兜底分支转成 `500 服务器处理失败`。该兜底分支当时不记录日志，所以日志里看不到堆栈。

### 修复

- `JwtInterceptor` 在解析令牌之后按用户 ID 读取账号：账号不存在返回 `401 登录状态已失效，请重新登录`，`status != 1` 返回 `401 账号已被停用，请重新登录`，都不再进入业务逻辑。`UserContext.set` 移到管理员校验之后，只有确定放行时才写入线程上下文。
- `GlobalExceptionHandler` 的 `Exception` 兜底分支改为用 `LOGGER.error("未处理的服务器异常", exception)` 记录堆栈，同类问题不再成为排查盲区。

### 验证结果

```text
后端：14 个测试类，Tests run: 57, Failures: 0, Errors: 0, Skipped: 0
  新增 JwtInterceptorTest 2 项：令牌指向已删除账号返回 401、指向已停用账号返回 401
  新增 DietVisionServiceTest 3 项：base64 无法解码、格式不受支持、长度低于阈值，均不调用模型也不写库
正常用户与 admin：GET /api/user/dashboard?days=7|30 均 200；tbs（id=3）200 且返回 7 天序列
删除账号后的旧令牌：/api/user/dashboard、/api/user/me、/api/diet/records 一律 401（修复前看板返回 500）
停用账号后的旧令牌：/api/user/dashboard 返回 401「账号已被停用，请重新登录」
越权回归不变：普通用户访问 /api/user/admin/users 返回 403，缺少令牌返回 401
客户端错误回归：?days=abc → 400、DELETE /api/user/me → 405、缺 mealType → 400、非法请求体 → 400
识图容错回归：非图片 base64 与截断 PNG 均返回 source=照片无法识别，日志中无模型调用记录；正常 PNG 仍识别并写入
接口冒烟（scripts/smoke-test.ps1，14 步）全部通过
```

影响：管理员在 PC 端停用账号后，该账号已签发的令牌立即失效，不必等令牌本身过期；小程序端收到 401 会清空本地会话并跳回登录页。

### 顺带修复：客户端错误不再伪装成 500

`GlobalExceptionHandler` 原先只有业务异常与参数校验两个处理器，其余异常全部落到 `Exception` 兜底并返回 `500 服务器处理失败`，于是一些明显的客户端错误也被报成「服务器故障」。本次补齐四类：

- `MethodArgumentTypeMismatchException` → `400 参数 xxx 取值不合法`（例如 `?days=abc`）。
- `MissingServletRequestParameterException` → `400 缺少必填参数 xxx`（例如套餐录入漏掉 `mealType`）。
- `HttpMessageNotReadableException` → `400 请求体不是合法的 JSON`（请求体为空时同样命中）。
- `HttpRequestMethodNotSupportedException` → `405 该接口不支持当前请求方法`（例如对 `/api/user/me` 发起 DELETE）。

未知路径仍由 Spring 的静态资源兜底返回 `404`，本次未改动。

### 顺带修复：识图先校验图片再调用模型

多模态模型对无法解码的图片会返回 `400 unsupported image`。此前这条链路要发起一次外部调用才失败，小程序端拿到的是「视觉识别服务暂时不可用，请稍后重试」，与真正原因（照片本身有问题）不符。`DietVisionService` 现在在调用模型之前先校验 base64：解码失败、解码后不足 128 字节、头部字节不是 jpeg / png / gif / webp，都会直接返回 `available=false`、`source=照片无法识别` 与对应提示，不再发起外部调用，小程序端因此会立刻提示重新拍摄并给出「从食物库手动挑选」的降级入口。

## 13. 2026-12-14 对照开题报告整改

按 `REQUIREMENTS-AUDIT.md` 的优先级完成社区六表、结构化过敏原、微量营养素索引、宏量目标闭合、健身标签契约、输入校验、平台期、恢复相关性和图片校验顺序整改。详细结果与保留项见 `REMEDIATION-2026-12-14.md`。

回归结果：后端 68 项测试、PC 端 13 项测试、PC 生产构建、小程序 8 页静态校验和 15 步接口冒烟全部通过。

## 14. 2026-12-14 99% 需求闭环与双推荐评测

完成目标运动方案预览、受限大模型选菜排序、360 例固定匿名评测、MockMvc 与真实 MySQL 混合集成测试、P95 性能门禁及 36 例 Excel 逐例复核表。

最终结果：后端 84 项测试、PC 端 5 个文件 14 项测试、小程序静态校验、15 步接口冒烟和完整 Jar 打包通过；饮食 240/240、运动 120/120 案例正确，安全硬约束错误均为 0；全部性能接口错误率 0，P95 最高 52.64ms。开题报告原子需求复评为 40/40，即 100%。详细指标见 `ALGORITHM_EXPERIMENT.md` 第 9 节，Excel 抽查表见 `deliverables/evaluation/GOLD-REVIEW-36.xlsx`。

## 15. 2026-12-14 工程加固与交付收口

- 36 例 Excel 逐例复核已完成：饮食 24/24、运动 12/12 均符合，统计公式 36/36；该复核不等同于真实用户问卷。
- 真实用户在线实验、线上准确率与更大规模标注统一列为后续工作，不填写推测值。
- JWT 默认密钥和管理员固定密码已从源码移除；首次管理员密码改用环境变量，登录增加单实例失败限流，Web 响应增加安全头，数据库 SSL 可配置。
- PC 管理端用户与社区审核接入真实分页接口和分页 UI；食物、饮食记录、健身记录和运动字典查询增加服务端上限。
- 小程序新增 11 项 Node 原生逻辑测试；新增全项目本地 CI 脚本与仓库内 GitHub Actions 工作流。
- 新增 MySQL 备份脚本和真实模型验收脚本；生产依赖升级 Axios 与 `source-map-js`，生产审计无 high/critical。
- 答辩 PPT、逐页讲稿、大纲、Word 讲稿和 QA 报告已同步到 2026-12-14 口径，旧版归档保留。
- 详细记录见 `HARDENING-2026-12-14.md` 与 `TESTING.md`。

## 16. 2026-12-15 C 方案视觉落地

- 小程序从旧浅色方案整体切换到用户选定的 **C · 专业运动实验室**：页面 `#0B1012`、卡片 `#11191D`、荧光绿 `#C7F464` 主操作，电光蓝/暖橙图表辅助色。
- Tabbar 调整为总览 / 饮食 / 运动 / 社区 / 我的；首页增加 AI 摄影主卡与悬浮入口，AI 回复支持 Markdown 分级排版。
- 微信开发者工具完成登录、总览、饮食、运动、社区、AI 实际回复、我的、拍照、食物选择面板和相机帮助浮层验收；截图见 `work/device-preview-20261214/c-theme/`。
- 静态校验通过：8 个页面、23 个 JS、10 个 WXML、11 个 WXSS；小程序逻辑测试 11 项；预览包约 1.7 MB。

## 17. 2026-12-16 公共上线能力与作品集收口

- 新增微信一键登录、既有账号绑定微信、邮箱验证码找回/绑定、账号自助注销和旧令牌版本失效。
- AI 调用接入每用户每日 10 次与全局月度 100 元保护，使用数据库原子预算预占，超额或失败回退本地规则。
- 社区增加功能开关、微信文本内容安全检测、举报和管理员处理队列；核心版上线可先关闭社区。
- 新增腾讯云轻量服务器 Nginx/systemd/环境变量/备份模板与安全导出脚本。
- 修正接口冒烟中的旧 405 断言，并覆盖账号注销和举报；当前验证数量见 `TESTING.md` 第 5.8、5.9 节。
