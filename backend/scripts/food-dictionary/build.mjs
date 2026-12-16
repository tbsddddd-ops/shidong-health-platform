// 由《中国食物成分表标准版(第6版)》公开 JSON 生成 food_dictionary 种子数据
// 数据来源：https://github.com/Sanotsu/china-food-composition-data
// 流程：node fetch-sources.mjs 下载 -> node build.mjs 生成 -> node export.mjs 导出
import { readFile, writeFile } from 'node:fs/promises';

export const TARGET = 1000;

// 各项目分类的目标占比（合计 1.0，按可用条目自动再分配）
const WEIGHTS = {
  蛋白质: 0.30, 蔬菜: 0.24, 主食: 0.15, 水果: 0.14,
  乳制品: 0.08, 坚果: 0.05, 油脂: 0.02,
};
const MAX_VARIANTS_PER_BASE = 3;

// 成分表分类 -> 项目分类（推荐引擎依赖 主食/蛋白质/乳制品/蔬菜/水果/坚果 六个值）
const GROUP2CAT = {
  '谷类及其制品': '主食', '薯类淀粉及其制品': '主食', '干豆类及其制品': '主食',
  '蔬菜类及其制品': '蔬菜', '菌藻类': '蔬菜',
  '水果类及其制品': '水果',
  '坚果种子类': '坚果',
  '畜肉类及其制品': '蛋白质', '禽肉类及其制品': '蛋白质',
  '蛋类及其制品': '蛋白质', '鱼虾蟹贝类': '蛋白质',
  '乳类及其制品': '乳制品',
  '植物油': '油脂', '动物油脂类': '油脂',
  '其他类': '蛋白质',
};

// 非食材条目（中药材、非食用部位）
const EXCLUDE = new Set([
  // '其他类' 中的中药材与非日常食材
  '牛黄','珍珠','蛤蚧','团螵蛸','阿胶','鸡内金','乌梢蛇','马鹿胎','马鹿胎（粉）','鹿茸','鹿鞭','海马','地龙','蝉蜕',
  '蜂蛹［蜂胚、蜂仔］','蜂蛹（油蜂，干）','蜂蛹（大黄蜂）','蜂胶液','蜂王浆',
  '蛤蟆油','龟甲','刺猬皮','燕窝','裙边（干）','鱼肚（干）','鱼唇（干）',
]);
const NOISE_TOKENS = new Set([
  '代表值','代表値','标一','标二','标三','标四','标准','特等','优标',
  '一级','二级','三级','特级','极品精米','精米','机米','杜长大猪','良杂猪','杜长大','良杂','农户家',
]);
const BRAND_TOKENS = new Set([
  '雀巢','雀巢能恩','伊利','蒙牛','光明','三元','完达山','帕玛拉特','乐百氏','佳丽','花园',
  '西域春','天润','麦趣尔','新南洋','龙丹','卡夫','维维','多力','大磨','安佳','艾美','盖瑞',
  '骑士','爱氏晨曦','多美鲜','可淇','红星','雪花','欧世蒙牛','燕山','特仑苏','金典','莫斯利安',
  '惠氏','美赞臣','贝因美','多美滋','美可高特','飞鹤','纽瑞滋','西域龙','一鸣','益力健','安儿健',
]);

const stripAlias = (n) => n.replace(/［[^］]*］|\[[^\]]*\]/g, '');
// 品牌/型号片段识别：以“牌”结尾、命中品牌词、片段含基础名（品牌常重复品名）、或超长描述性片段
const isBrandish = (p, base) =>
  /牌$/.test(p) || BRAND_TOKENS.has(p) ||
  [...BRAND_TOKENS].some((b) => p.includes(b)) ||     // 片段内嵌品牌名
  (base.length >= 2 && p.includes(base)) ||           // 品牌常重复品名
  p.length >= 6;                                      // 超长描述性片段

function stripNoise(n) {
  const base = stripAlias(n).split(/[（(]/)[0].trim();
  return n.replace(/[（(]([^）)]*)[）)]/g, (m, inner) => {
    const parts = inner.split(/[，,、；;]/).map((s) => s.trim()).filter(Boolean)
      .filter((p) => !NOISE_TOKENS.has(p) && !isBrandish(p, base));
    return parts.length ? `（${parts.join('，')}）` : '';
  }).replace(/[（(]\s*[)）]/g, '');
}
const cleanName = (n) => stripNoise(stripAlias(String(n))).replace(/\s+/g, '').trim();
const baseName = (n) => n.split(/[（(]/)[0].trim();

function toNum(v) {
  if (v === undefined || v === null) return null;
  const s = String(v).trim().replace(/[*#△※]+$/g, '').trim();
  if (s === '' || s === '—' || s === '－' || s === 'un' || s === '...' || s === '…') return null;
  if (s === 'Tr' || s === '(0)' || s === '(Tr)') return 0;
  const x = Number(s);
  return Number.isFinite(x) ? x : null;
}

// 西式关键词：命中即判为西式；未命中的按分类回到 中式 / 通用
const WESTERN = /奶酪|干酪|芝士|黄油|奶油|酸奶|优格|乳清|全麦|黑麦|燕麦|麦片|吐司|面包|贝果|意面|通心粉|通心面|沙拉|可可|咖啡|披萨|汉堡|三明治|马苏里拉|橄榄油|苏打饼干|罗勒|迷迭香|百里香|咖喱|黑胡椒|西兰花|花椰菜|芦笋|抱子甘蓝|羽衣甘蓝|生菜|牛油果|蓝莓|树莓|蔓越莓|黑莓|三文鱼|金枪鱼|鳕鱼|鲈鱼|巴沙鱼|罗非鱼|牛排|火鸡|培根|香肠|火腿|开心果|腰果|杏仁|榛子|碧根果|夏威夷果|南瓜子|葵花子/;
const NEUTRAL_CATS = new Set(['蔬菜', '水果', '坚果', '油脂']);
function cuisineOf(name, category) {
  if (WESTERN.test(name)) return '西式';
  if (category === '乳制品') return '西式';
  if (NEUTRAL_CATS.has(category)) return '通用';
  return '中式';
}
function tasteOf(name) {
  if (/糖|蜜|甜|冰淇淋|果酱|炼乳|可乐|蛋糕|布丁|枣|柿/.test(name)) return '甜';
  if (/柠檬|山楂|酸|醋|梅|酸奶|优格|番茄|柚子|橙|橘|猕猴桃|菠萝|芒果/.test(name)) return '酸甜';
  if (/虾|蟹|贝|鱼|蛤|螺|牡蛎|鱿|海参|鲍|紫菜|海带/.test(name)) return '鲜香';
  if (/腌|腊|酱|咸|火腿|培根|香肠|卤|熏|豆腐乳/.test(name)) return '咸香';
  if (/油|炸|炒|烤|坚果|花生|核桃|芝麻|瓜子|杏仁|腰果|榛子|松子/.test(name)) return '香';
  return '清淡';
}
function goalsOf(calories, protein, fat) {
  const goals = [];
  if (protein >= 12 && fat <= 20) goals.push('增肌');
  if (fat <= 5 && (calories <= 120 || (protein * 4) / calories >= 0.30)) goals.push('减脂');
  goals.push('维持');
  return goals;
}

// ---------- 载入与规范化 ----------
const raw = JSON.parse(await readFile(new URL('./raw/composition-fixed.json', import.meta.url), 'utf8'));
const rows = [];
for (const f of raw) {
  if (!Array.isArray(f.data)) continue;
  const group = f.file.replace(/^merged_|\.json$/g, '').split('-')[0];
  const category = GROUP2CAT[group];
  if (!category) continue;
  for (const r of f.data) {
    if (EXCLUDE.has(String(r.foodName))) continue;
    const name = cleanName(r.foodName);
    if (!name || name.length > 40) continue;
    const calories = toNum(r.energyKCal), protein = toNum(r.protein);
    const fat = toNum(r.fat), carbs = toNum(r.CHO), fiber = toNum(r.dietaryFiber);
    if (calories === null || protein === null || fat === null || carbs === null || calories <= 0) continue;
    if (![calories, protein, fat, carbs].every((v) => v >= 0 && v < 1000)) continue;
    rows.push({
      name, base: baseName(name), category,
      cuisine: cuisineOf(name, category), taste: tasteOf(name),
      calories, protein, fat, carbs, fiber: fiber ?? 0,
      goals: goalsOf(calories, protein, fat),
      sourceName: r.foodName, foodCode: r.foodCode, edible: toNum(r.edible), sourceFile: f.file,
    });
  }
}

// ---------- 去重 ----------
const rank = (r) => [/[（(]/.test(r.name) ? 1 : 0, r.base === r.name ? 0 : 1, -r.fiber, r.name.length];
const byName = new Map();
for (const r of rows) {
  const k = `${r.category}|${r.name}`;
  const cur = byName.get(k);
  if (!cur) { byName.set(k, r); continue; }
  const a = rank(r), b = rank(cur);
  for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) { if (a[i] < b[i]) byName.set(k, r); break; }
}
const variantUsed = new Map(), seen = new Set(), deduped = [];
for (const r of [...byName.values()].sort((x, y) => { const a = rank(x), b = rank(y); for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) return a[i] - b[i]; return 0; })) {
  if (seen.has(r.name)) continue;
  const vk = `${r.category}|${r.base}`, used = variantUsed.get(vk) ?? 0;
  if (used >= MAX_VARIANTS_PER_BASE && r.name !== r.base) continue;
  variantUsed.set(vk, used + 1); seen.add(r.name); deduped.push(r);
}

// ---------- 按占比分配配额，池子不够的类别把缺口让给其他类别 ----------
const pool = new Map();
for (const r of deduped) { if (!pool.has(r.category)) pool.set(r.category, []); pool.get(r.category).push(r); }
const quota = new Map();
const weightSum = Object.values(WEIGHTS).reduce((a, b) => a + b, 0);
for (const [cat, w] of Object.entries(WEIGHTS)) quota.set(cat, Math.round((w / weightSum) * TARGET));
let deficit = 0;
for (const [cat, q] of quota) { const n = (pool.get(cat) ?? []).length; if (n < q) { deficit += q - n; quota.set(cat, n); } }
while (deficit > 0) {
  const grow = [...quota.entries()].filter(([c, q]) => q < (pool.get(c) ?? []).length).sort((a, b) => ((pool.get(b[0]).length - b[1]) - (pool.get(a[0]).length - a[1])))[0];
  if (!grow) break;
  quota.set(grow[0], grow[1] + 1); deficit--;
}
const picked = [];
for (const [cat, q] of quota) picked.push(...(pool.get(cat) ?? []).slice(0, q));
console.log('池子:', [...pool.entries()].map(([c, v]) => `${c}=${v.length}`).join('  '));
console.log('配额:', [...quota.entries()].map(([c, v]) => `${c}=${v}`).join('  '));
console.log('实际:', picked.length);
picked.sort((a, b) => a.category.localeCompare(b.category, 'zh') || a.name.localeCompare(b.name, 'zh'));

// ---------- 报告 ----------
const dist = {}; for (const r of picked) dist[r.category] = (dist[r.category] ?? 0) + 1;
console.log('分类分布:', Object.entries(dist).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k}=${v}`).join('  '));
let bad = 0, sum = 0;
for (const r of picked) {
  const calc = r.protein * 4 + r.fat * 9 + Math.max(0, r.carbs - r.fiber) * 4 + r.fiber * 2;
  const rel = Math.abs(calc - r.calories) / r.calories; sum += rel; if (rel > 0.2) bad++;
}
console.log(`能量口径核对：平均相对偏差 ${(sum / picked.length * 100).toFixed(2)}%，超 20% 的条目 ${bad} 条`);
for (const k of ['cuisine', 'taste']) { const d = {}; for (const r of picked) d[r[k]] = (d[r[k]] ?? 0) + 1; console.log(`${k}:`, Object.entries(d).sort((a, b) => b[1] - a[1]).map(([x, y]) => `${x}=${y}`).join('  ')); }
console.log('name 最长 =', Math.max(...picked.map((r) => r.name.length)));

await writeFile(new URL('./out/seed.json', import.meta.url), JSON.stringify(picked, null, 2), 'utf8');
console.log('已写出 out/seed.json');
