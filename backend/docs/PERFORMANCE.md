# 前端响应速度基线

> 范围说明：本文件是 2026-09-14 至 2026-09-22 期间、PC 前端独自承载全部用户页面时的响应速度基线与优化记录，属历史数据，其中的 Login / Register / Dashboard / Diet / Fitness / Recommendation / Profile 路由与 `BaseChart`、`MetricCard`、`FormDialog`、`PromptAuthBackdrop` 等组件已在用户端迁移小程序时移除。双端迁移后的当前形态与产物规模见 `docs/PROJECT-STRUCTURE.md` 与 `docs/SUMMARY.md` 第 8 节。

## 测量说明

- 测量日期：2026-09-14
- 工作目录：`D:\STUDY\Poject\Capstone\main\frontend`
- 运行环境：Windows；Node.js `v24.20.0`；npm `12.0.2`；Chrome；Lighthouse `13.4.1`
- 后端：本机 Spring Boot `http://127.0.0.1:8080`，MySQL 8.0 正在运行
- 构建命令：`npm.cmd test`、`npm.cmd run build`
- Lighthouse：production `dist`、desktop preset、冷缓存、每路由 3 次取样，表中报告 3 次中位数
- INP 探针：CDP 真实页面逐路由执行安全交互（输入、筛选、打开弹窗后关闭），使用 `PerformanceObserver` 收集 `event`；基线没有高于 16 ms 阈值的事件条目，因此仅能确认合成探针上限 `< 16 ms`，仍以 TBT 作为本阶段可重复的实验室辅助指标
- 截图：`docs/screenshots/before/full-page/` 为全页截图；`docs/screenshots/before/lighthouse/` 为 Lighthouse final screenshot

## 路由基线

### 认证页（3）

| 页面 | LCP (ms) | CLS | TBT (ms) | FCP (ms) | Performance |
|---|---:|---:|---:|---:|---:|
| Login | 1680 | 0.000 | 0 | 1201 | 90 |
| LoginForm | 1699 | 0.000 | 0 | 1261 | 89 |
| Register | 1588 | 0.000 | 0 | 1245 | 91 |

### 业务页（8）

| 页面 | LCP (ms) | CLS | TBT (ms) | FCP (ms) | Performance |
|---|---:|---:|---:|---:|---:|
| Dashboard | 2392 | 0.000 | 52 | 1220 | 84 |
| Diet | 1507 | 0.000 | 19 | 1162 | 92 |
| Fitness | 2390 | 0.000 | 51 | 1163 | 84 |
| Recommendation | 2347 | 0.000 | 44 | 1222 | 84 |
| Profile | 1520 | 0.000 | 34 | 1259 | 91 |
| AdminUsers | 1490 | 0.000 | 3 | 1219 | 92 |

基线中 Dashboard、Fitness、Recommendation 的 LCP 约 `2.35-2.39 s`，其他业务页约 `1.48-1.52 s`。差异与是否加载 `BaseChart` / ECharts 全量包直接对应。

## 构建体积基线

| 资产 | Raw | Gzip |
|---|---:|---:|
| `index-*.js` 主包 | 898.65 KB | 254.44 KB |
| `BaseChart-*.js` ECharts chunk | 1008.89 KB | 337.45 KB |
| `index-*.css` Element UI 全量主题 | 239.72 KB | 37.99 KB |
| 全部 JS | 2022.88 KB | 635.05 KB |
| 全部 CSS | 296.91 KB | 55.24 KB |
| 全部生产图片 | 2936.26 KB | 2844.92 KB |

Lighthouse `unused-javascript` 估计主包可减少 `671.10 KB`，Dashboard 的 ECharts chunk 可减少 `634.66 KB`；`unused-css-rules` 估计 Element UI CSS 可减少约 `232-237 KB`。两者证明当前全量引入存在明确冗余。

## 图片基线

| 文件 | 尺寸 | 大小 |
|---|---:|---:|
| `hero-product.png` | 2140 × 2306 | 2321.40 KB |
| `recommendation.jpg` | 840 × 2519 | 186.60 KB |
| `dashboard.jpg` | 840 × 1570 | 103.10 KB |
| `fitness.jpg` | 840 × 1456 | 89.20 KB |
| `profile.jpg` | 840 × 1399 | 86.50 KB |
| `diet.jpg` | 840 × 905 | 79.00 KB |
| `hero-background.webp` | 1600 × 900 | 21.90 KB |

Lighthouse 对登录页 `hero-product.png` 估计可节省 `2116.90 KB`；登录表单的轮播图可节省 `145.50 KB`。工具已确认 `ffmpeg` 包含 `libwebp` 和 `libwebp_anim`，支持 `yuva420p`，可在保留透明通道的前提下转换 hero 图。

## P1.0 初步热点

| 位置 | 问题 | 影响 | 初步证据 |
|---|---|---|---|
| `frontend/src/components/BaseChart.vue:6` | `import * as echarts from 'echarts'` 引入全部 ECharts | Dashboard/Fitness/Recommendation LCP、脚本求值、包体积 | chunk 1008.89 KB；Dashboard 中 ECharts `bootup-time` 约 504 ms；3 个图表页 LCP 约 2.35-2.39 s |
| `frontend/src/main.js:2-4` | 全量注册 Element UI 并引入完整 theme-chalk | 所有页面主包、CSS、主线程启动 | 主包 898.65 KB、CSS 239.72 KB；未使用 JS/CSS 分别约 671 KB / 237 KB |
| `frontend/src/views/Login.vue:63` | 2140×2306 PNG 实际显示约 1080×1164 | 登录 LCP、网络字节 | PNG 2321.40 KB；Lighthouse 估计可节省 2116.90 KB |
| `frontend/src/components/PromptAuthBackdrop.vue:4` + 认证页 imports | 6 张轮播 JPG 以普通 `<img>` 同时加载 | LoginForm/Register 网络瀑布、图片总量 | LoginForm 首屏请求全部 6 张，合计约 608 KB |
| `frontend/src/styles/global.css:62,65,96` | `.panel` 大面积 `backdrop-filter` 和卡片 hover transform | 绘制/合成、滚动与交互稳定性 | 所有业务页复用，卡片数量多 |
| `frontend/src/layout/AppLayout.vue:160` 与各页面 hero 动画 | 首屏内容从透明和位移状态执行 0.7-1.0 s 入场动画 | LCP render delay | Dashboard LCP breakdown 的 element render delay 约 639 ms；Fitness 约 465 ms |
| `frontend/src/components/BaseChart.vue:24,35` | 每个图表实例独立监听 `window.resize` 且无合并 | 窗口缩放重排 | Dashboard 同时挂载 4 个图表 |


## 阶段 1 最终结果

测量日期：2026-09-15。仍使用 production dist、desktop Lighthouse、冷缓存、每路由 3 次取中位数；业务页通过预置管理员 localStorage 访问。

### 改动批次

- P1.1 `dfe9415`：ECharts 核心及图表模块按需加载，resize 用 requestAnimationFrame 合并。
- P1.2 `afe7879`：Element UI 公共组件与业务组件拆分为按需注册，修正服务组件的安装方式。
- P1.3 `daa2dc2`：5 张轮播 JPG 压缩。
- P1.4 `3e1ba19`：hero PNG 转 WebP，recommendation 压缩，补图片显式尺寸；认证页静态预览例外回归。
- P1.5a `73ce626`：移除 panel 的 backdrop-filter、卡片/按钮 hover 位移和全局首屏入场动画。
- P1.5b `04256d6`：移除认证页轮播、卡片和控件的 blur 滤镜，缩短卡片延迟入场。
- P1.6：扫描 9 页后未发现缺失 key、同元素 v-if/v-for、滚动监听或连续输入监听；无代码改动。

### 构建体积对比

| 资产 | 优化前 Raw | 优化后 Raw | 优化后 Gzip |
|---|---:|---:|---:|
| index JS | 898.65 KB | 191.34 KB | 64.25 KB |
| BaseChart JS | 1008.89 KB | 317.84 KB | 108.62 KB |
| index CSS | 239.72 KB | 130.39 KB | 21.00 KB |
| 全部 JS | 2022.88 KB | 1183.73 KB | 374.07 KB |
| 全部 CSS | 296.91 KB | 186.83 KB | 37.94 KB |
| 全部生产图片 | 2936.26 KB | 572.51 KB | 514.35 KB |

主包、ECharts chunk 和图片总量均达到验收预算。图片归档位于 `docs/screenshots/after/full-page/` 与 `docs/screenshots/after/lighthouse/`。

### 路由指标对比

| 页面 | 优化前 LCP (ms) | 优化后 LCP (ms) | 优化后 CLS | 优化后 TBT (ms) | Performance |
|---|---:|---:|---:|---:|---:|
| Login | 1680 | 787 | 0.000 | 0 | 99 |
| LoginForm | 1699 | 1052 | 0.000 | 0 | 98 |
| Register | 1588 | 933 | 0.000 | 0 | 99 |
| Dashboard | 2392 | 1639 | 0.000 | 0 | 93 |
| Diet | 1507 | 1139 | 0.001 | 1 | 97 |
| Fitness | 2390 | 1704 | 0.002 | 4 | 92 |
| Recommendation | 2347 | 1642 | 0.000 | 0 | 93 |
| Profile | 1520 | 1110 | 0.001 | 7 | 98 |
| AdminUsers | 1490 | 1090 | 0.000 | 0 | 98 |

最终 11 路由 LCP 均不高于 1704 ms，TBT 均不高于 7 ms，CLS 均不高于 0.002。交互探针未采集到达到 16 ms 的 event entry，Exception 为 0；该结果只界定实验室合成交互上限，不等同于真实用户数据 INP。

### 阶段限制

- 当前项目没有接入 web-vitals RUM，无法提供真实用户字段数据；INP 使用 CDP 安全交互探针与 TBT 联合验证。
- Lighthouse 的业务页测量使用本机 production 静态服务和 `/api` 代理，核心 Web Vitals 仍受本机后端与 MySQL 响应影响。
- P1.5 的 blur/transform 移除属于 GPU 绘制与滚动稳定性治理；Lighthouse 的 LCP 中位数变化在运行噪声范围内，未据此声称额外 LCP 收益。


## 阶段 2 最终结果

测量日期：2026-09-15。每个重构批次均执行 `npm.cmd test`、`npm.cmd run build` 和 9 路由稳定截图回归。

### 重构批次

- P2.1 `1637bf6`：新增 `utils/format.js` 与单测，Dashboard、Diet、Fitness 复用格式化逻辑。
- P2.2 `5228b04`：Recommendation、Profile、AdminUsers 复用格式化与 JSON 解析逻辑。
- P2.3 `2312f0f`：新增 `MetricCard` 及组件测试；Dashboard 使用指标卡。
- P2.4 `611c45d`：新增 `DataTablePanel` 及测试；AdminUsers 使用表格面板。
- P2.5 `ec31fb8`：新增 `FormDialog` 及测试；Diet、Fitness 的 5 个弹窗复用外壳。
- P2.6 `d6ce492`：删除未引用 `footer-avatars.png`、`footer-herbal.png` 和两个未使用 delay 类。

### 阶段 2 构建体积

| 资产 | Raw | Gzip |
|---|---:|---:|
| index JS | 191.59 KB | 64.42 KB |
| BaseChart JS | 317.84 KB | 108.61 KB |
| index CSS | 130.33 KB | 20.98 KB |
| 全部 JS | 1185.63 KB | 375.65 KB |
| 全部 CSS | 186.88 KB | 38.04 KB |
| 全部生产图片 | 572.51 KB | 514.35 KB |

新增共享组件均只增加少量独立 chunk，主包与 ECharts 预算仍满足验收线。

### 阶段 2 回归

- Vitest：6 个测试文件、12 个测试全部通过。
- 11 路由截图：每批均完成稳定态比较；P2.6 与 P2.5 的结构页面 SSIM 均为 1.00，认证轮播图的像素差异来自 5.2 秒轮播相位，不是布局变化。
- Lighthouse 复核：11 路由 LCP 均为 1.05-1.70 s，TBT 不高于 11 ms，CLS 不高于 0.002，未出现阶段 2 回归。
- 路由 path/meta、API 契约、后端 Java 代码未改动。

## 阶段 3 最终结果

测量日期：2026-09-15。P3.0 使用 1280×800 与 1024×768 两组稳定截图审计；后续每批均执行 test、build 和 11 路由截图回归。

### 设计与可访问性批次

- P3.1 `bad80d8`：建立 `docs/DESIGN.md`，统一色板语义、字号、间距、圆角、阴影、焦点和容器规则；1024px 启用紧凑侧栏。
- P3.2 `aee623a`：精炼 Login、LoginForm、Register、PromptAuthBackdrop；缩小过大字号与卡片高度，移除无限循环动画。
- P3.3 `fd271e5`：精炼 Dashboard、Diet、Fitness；统一 hero 高度、标题尺度与辅助文字。
- P3.4 `7290a35`：精炼 Recommendation、Profile；规则条改为分段列表，减少重复卡片感。
- P3.5 `9eff705`：精炼 AdminUsers；统一浅色 hero、筛选和表格信息层级。
- P3.6a `8ed3fb7`：补 focus ring、placeholder 对比度、危险色和主要输入标签。
- P3.6b `21a0c66`：补日期/进度/筛选语义，规范 Diet/Fitness 标题层级。
- P3.6c `4a952be`：修正 Dashboard/Recommendation/Profile/AdminUsers 标题与表单语义。
- P3.6d `5054b2f`：提高标签、空态、计数和说明文字对比度。
- P3.6e `1b7a9c0`：修正 Element 单选选中态、输入计数与 append 按钮对比度。

### 阶段 3 性能回归

| 页面 | 阶段 2 LCP (ms) | 阶段 3 LCP (ms) | 阶段 3 CLS | 阶段 3 TBT (ms) | Performance |
|---|---:|---:|---:|---:|---:|
| Login | 787 | 713 | 0.000 | 0 | 100 |
| LoginForm | 1053 | 1052 | 0.000 | 0 | 98 |
| Register | 934 | 933 | 0.000 | 0 | 99 |
| Dashboard | 1644 | 1643 | 0.000 | 0 | 92 |
| Diet | 1144 | 1149 | 0.002 | 7 | 97 |
| Fitness | 1703 | 1704 | 0.002 | 3 | 92 |
| Recommendation | 1643 | 1644 | 0.035 | 0 | 93 |
| Profile | 1155 | 1154 | 0.001 | 10 | 97 |
| AdminUsers | 1094 | 1100 | 0.000 | 0 | 98 |

阶段 3 后 9 路由 LCP 为 713–1704 ms，TBT ≤10 ms，CLS ≤0.035，均满足验收预算。

### 阶段 3 构建体积

| 资产 | Raw | Gzip |
|---|---:|---:|
| index JS | 191.59 KB | 64.41 KB |
| BaseChart JS | 317.84 KB | 108.61 KB |
| index CSS | 133.73 KB | 21.74 KB |
| 全部 JS | 1186.45 KB | 375.89 KB |
| 全部 CSS | 188.59 KB | 38.26 KB |
| 全部生产图片 | 572.51 KB | 514.35 KB |

### 可访问性复核

- Login、LoginForm、Register：Lighthouse Accessibility `100`。
- Dashboard `90`、Diet `90`、Fitness `95`、Recommendation `90`、AdminUsers `87`、Profile `82`。
- 已修复：标题顺序、日期/进度/筛选语义、表单 accessible name（可覆盖处）、焦点可见性、正文与控件对比度、skip link、图像尺寸和 alt。
- 残余项：Element UI 2.15.14 内部生成的 Dropdown `aria-controls`、Radio `aria-checked` 缺失，以及 InputNumber 增减按钮无可访问名称；这些位于第三方组件 DOM 内部，当前未通过修改模板消除，未在阶段 3 中做破坏性替换。

### 设计证据

- 设计规范：`docs/DESIGN.md`
- 优化前截图：`docs/screenshots/before/full-page/`
- 优化后截图：`docs/screenshots/after/full-page/`
- Lighthouse 优化后截图：`docs/screenshots/after/lighthouse/`

## 2026-12-14 后端最终性能门禁

测量对象为最终可执行 Jar，真实 MySQL 8，临时正常用户，预热后每接口 20 次请求。门禁要求错误率为 0 且 P95 不超过 2000ms。

| 接口 | 平均 (ms) | 最小 (ms) | 最大 (ms) | P95 (ms) | 失败数 |
|---|---:|---:|---:|---:|---:|
| 健康看板 | 9.45 | 7.99 | 11.33 | 10.59 | 0 |
| 饮食报告 | 5.84 | 5.10 | 6.90 | 6.85 | 0 |
| 健身摘要 | 3.60 | 3.09 | 4.29 | 4.03 | 0 |
| 目标运动方案 | 6.04 | 5.39 | 6.84 | 6.75 | 0 |
| 个性化推荐 | 17.99 | 13.90 | 24.31 | 23.44 | 0 |

全部接口通过 P95≤2000ms 与错误率 0 门禁。外部大语言模型调用不计入该核心算法门禁，模型不可用时推荐使用本地模板与 `RULE_FALLBACK`。
