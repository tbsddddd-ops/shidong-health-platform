// 核验与治理：《中国食物成分表》公开整理数据 -> 项目可用食物字典（curated）
// 输入：raw/composition-fixed.json（完整成分表，61 个分类文件）
// 输出：out/curated.json
// 治理原则：
//   1) 剔除与“健康饮食 + 家常配餐”定位不符的条目：野生蔬菜、脱水干制、深加工与腌熏肉制品、
//      动物内脏肠类、动物油脂、非日常乳制品、淀粉原料、中药材与非食用部位
//   2) 名称规范化：剥离“（代表值）/（一级）/品牌/规格”等噪声限定，剥离后为空则去掉括号
//   3) 营养值口径统一为每 100 克可食部；原文缺失（—）保留 null，不填 0
//   4) 膳食纤维缺失不再直接剔除（成分表对部分常见蔬果未收录纤维），按缺失上报覆盖度
import { readFile, writeFile } from 'node:fs/promises';

// ---------- 分类映射：源文件 -> 项目分类 ----------
const FILE2CAT = {
  'merged_蔬菜类及其制品-嫩茎叶花菜类.json': '蔬菜',
  'merged_蔬菜类及其制品-根菜类.json': '蔬菜',
  'merged_蔬菜类及其制品-水生蔬菜类.json': '蔬菜',
  'merged_蔬菜类及其制品-茄果瓜菜类.json': '蔬菜',
  'merged_蔬菜类及其制品-葱蒜类.json': '蔬菜',
  'merged_蔬菜类及其制品-鲜豆类.json': '蔬菜',
  'merged_菌藻类-菌类.json': '蔬菜',
  'merged_菌藻类-藻类.json': '蔬菜',
  'merged_水果类及其制品-仁果类.json': '水果',
  'merged_水果类及其制品-柑橘类.json': '水果',
  'merged_水果类及其制品-核果类.json': '水果',
  'merged_水果类及其制品-浆果类.json': '水果',
  'merged_水果类及其制品-热带亚热带水果.json': '水果',
  'merged_水果类及其制品-瓜果类.json': '水果',
  'merged_谷类及其制品-其他.json': '主食',
  'merged_谷类及其制品-大麦.json': '主食',
  'merged_谷类及其制品-小米黄米.json': '主食',
  'merged_谷类及其制品-小麦.json': '主食',
  'merged_谷类及其制品-玉米.json': '主食',
  'merged_谷类及其制品-稻米.json': '主食',
  'merged_薯类淀粉及其制品-薯类.json': '主食',
  'merged_干豆类及其制品-大豆.json': '豆制品',
  'merged_干豆类及其制品-绿豆.json': '主食',
  'merged_干豆类及其制品-芸豆.json': '主食',
  'merged_干豆类及其制品-蚕豆.json': '主食',
  'merged_干豆类及其制品-赤豆.json': '主食',
  'merged_干豆类及其制品-其他.json': '豆制品',
  'merged_坚果种子类-树坚果.json': '坚果',
  'merged_坚果种子类-种子.json': '坚果',
  'merged_畜肉类及其制品-牛.json': '蛋白质',
  'merged_畜肉类及其制品-猪.json': '蛋白质',
  'merged_畜肉类及其制品-羊.json': '蛋白质',
  'merged_畜肉类及其制品-其他.json': '蛋白质',
  'merged_禽肉类及其制品-鸡.json': '蛋白质',
  'merged_禽肉类及其制品-鸭.json': '蛋白质',
  'merged_禽肉类及其制品-鹅.json': '蛋白质',
  'merged_禽肉类及其制品-其他.json': '蛋白质',
  'merged_蛋类及其制品-鸡蛋.json': '蛋白质',
  'merged_蛋类及其制品-鸭蛋.json': '蛋白质',
  'merged_蛋类及其制品-鹅蛋.json': '蛋白质',
  'merged_蛋类及其制品-鹌鹑蛋.json': '蛋白质',
  'merged_鱼虾蟹贝类-鱼.json': '蛋白质',
  'merged_鱼虾蟹贝类-虾.json': '蛋白质',
  'merged_鱼虾蟹贝类-蟹.json': '蛋白质',
  'merged_鱼虾蟹贝类-贝.json': '蛋白质',
  'merged_鱼虾蟹贝类-其他.json': '蛋白质',
  'merged_乳类及其制品-液态乳.json': '乳制品',
  'merged_乳类及其制品-酸奶.json': '乳制品',
  'merged_乳类及其制品-奶酪.json': '乳制品',
  'merged_植物油-植物油.json': '油脂',
};

// 整文件剔除
const EXCLUDE_FILES = new Set([
  'merged_蔬菜类及其制品-野生蔬菜类.json',   // 野生野菜，非市面日常蔬菜
  'merged_蔬菜类及其制品-薯芋类.json',       // 与“薯类淀粉及其制品-薯类”重复口径，取后者
  'merged_薯类淀粉及其制品-淀粉类.json',     // 淀粉原料，非直接食材
  'merged_动物油脂类-动物油脂.json',         // 动物油脂
  'merged_乳类及其制品-奶粉.json',           // 奶粉，非日常液态乳
  'merged_乳类及其制品-奶油.json',           // 奶油
  'merged_乳类及其制品-其他.json',           // 酥油/奶皮子/奶豆腐等非日常乳制品
  'merged_其他类-其他.json',                 // 中药材与非食用部位
  'merged_畜肉类及其制品-马.json',
  'merged_畜肉类及其制品-驴.json',
  'merged_禽肉类及其制品-火鸡.json',
]);

// 名称整条剔除（在名称规范化之后判定）
const EXCLUDE_NAME = /脱水|（干）|（水发）|（罐装）|（冻）|罐头|腊|熏|卤|扒|肉松|肉干|肉脯|午餐肉|鱼丸|虾丸|虾酱|鱼子酱|鱼籽|叉烧|人乳|配方奶粉|配方羊奶粉|初乳|奶片|奶疙瘩|奶豆腐|奶皮子|曲拉|奶渣|酸酪蛋|酥油|炼乳|黄油|奶油|板油|全粉|胚粉|粉$|淀粉|团粉|素虾|素什锦/;
// 仅对肉蛋水产生效的加工品剔除（避免误伤“鸡蛋黄粉”之外的正常条目）
const EXCLUDE_PROTEIN_NAME = /肠|火腿|培根|酱牛|酱鸭|酱排|酱肘|酱汁|酱肉|烤鸡|炸鸡|肉丸|丸$|鱼罐头|油浸|油煎|红烧|松花蛋|咸蛋|茶叶蛋/;

// 括号内噪声限定词：影响名称唯一性与可用性，剥离而非剔除
const NOISE_TOKENS = new Set([
  '代表值', '均值', '平均', '标一', '标二', '标三', '标四', '标准', '特等', '优标', '极品',
  '一级', '二级', '三级', '特级', '精米', '机米', '杜长大猪', '良杂猪', '杜长大', '良杂',
  '农户家', '鲜', '生', '熟', '散装', '袋装', '瓶装', '易拉罐', '罐装',
]);
const BRAND_RE = /雀巢|伊利|蒙牛|光明|三元|完达山|帕玛拉特|乐百氏|佳丽|花园|西域春|天润|麦趣尔|新南洋|龙丹|卡夫|维维|多力|大磨|安佳|艾美|盖瑞|骑士|爱氏晨曦|多美鲜|可淇|红星|雪花|欧世蒙牛|燕山|特仑苏|金典|莫斯利安|惠氏|美赞臣|贝因美|多美滋|美可高特|飞鹤|纽瑞滋|西域龙|一鸣|益力健|安儿健|现代牧场|一鸣/;

const stripAlias = (n) => n.replace(/［[^］]*］|\[[^\]]*\]/g, '');
function normalizeName(raw) {
  const alive = stripAlias(String(raw)).replace(/\s+/g, '').trim();
  const cleaned = alive.replace(/[（(]([^）)]*)[）)]/g, (m, inner) => {
    const parts = inner.split(/[，,、；;／/]/).map((s) => s.trim()).filter(Boolean)
      .filter((p) => !NOISE_TOKENS.has(p) && !BRAND_RE.test(p) && !/牌$/.test(p) && !/^\d+(\.\d+)?$/.test(p) && p.length < 8);
    return parts.length ? `（${parts.join('，')}）` : '';
  }).replace(/[（(]\s*[)）]/g, '');
  return cleaned.trim();
}
const baseName = (n) => n.split(/[（(]/)[0].trim();

function toNum(v) {
  if (v === undefined || v === null) return null;
  const s = String(v).trim().replace(/[*#△※]+$/g, '').trim();
  if (s === '' || s === '—' || s === '－' || s === 'un' || s === '...' || s === '…') return null;
  if (s === 'Tr' || s === '(0)' || s === '(Tr)') return 0;
  const x = Number(s);
  return Number.isFinite(x) ? x : null;
}

const WESTERN = /奶酪|干酪|芝士|酸奶|优格|全麦|黑麦|燕麦|麦片|吐司|面包|意面|通心粉|沙拉|披萨|三明治|橄榄油|西兰花|花椰菜|菜花|芦笋|抱子甘蓝|羽衣甘蓝|生菜|菊苣|牛油果|蓝莓|树莓|蔓越莓|黑莓|牛排|开心果|腰果|杏仁|榛子|夏威夷果|南瓜子|葵花子|巴沙鱼|龙利鱼|藜麦|通心面/;
const NEUTRAL_CATS = new Set(['蔬菜', '水果', '坚果', '油脂']);
const cuisineOf = (n, c) => (WESTERN.test(n) ? '西式' : c === '乳制品' ? '西式' : NEUTRAL_CATS.has(c) ? '通用' : '中式');
function tasteOf(n) {
  if (/糖|蜜|甜|果酱|甘蔗|糕|哈密瓜|西瓜|香瓜|甜瓜|葡萄|枣|柿|荔枝|龙眼|香蕉|芒果|菠萝|榴莲|桃|梨|苹果|樱桃|草莓|蓝莓|无花果|桂圆/.test(n)) return '甜';
  if (/酸|醋|柠檬|山楂|乌梅|青梅|杨梅|柚|橙|柑|桔|橘|番茄|西红柿|酸奶|猕猴桃|百香果/.test(n)) return '酸甜';
  if (/辣|椒|芥|蒜|葱|姜|咖哩|胡椒|韭菜|洋葱|蒜薹|蒜苗/.test(n)) return '辛香';
  if (/虾|蟹|贝|鱼|蛤|蛎|蚝|蘑菇|香菇|口蘑|海带|紫菜|笋|蛏|鲍|螺|鲜/.test(n)) return '鲜香';
  if (/盐|咸|酱|腐乳|腌|榨菜|雪里蕻|香干|臭干/.test(n)) return '咸香';
  if (/油|炸|炒|烤|坚果|花生|核桃|芝麻|瓜子|杏仁|腰果|榛子|松子/.test(n)) return '香';
  return '清淡';
}
function goalsOf(calories, protein, fat) {
  const goals = [];
  if (protein >= 12 && fat <= 20) goals.push('增肌');
  if (fat <= 5 && (calories <= 120 || (protein * 4) / calories >= 0.3)) goals.push('减脂');
  goals.push('维持');
  return goals;
}

// ---------- 载入与规范化 ----------
const raw = JSON.parse(await readFile(new URL('./raw/composition-fixed.json', import.meta.url), 'utf8'));
const rows = [];
const skipped = { file: 0, name: 0, incomplete: 0, energy: 0, noCat: 0 };
const fiberUnknown = [];
for (const f of raw) {
  if (!Array.isArray(f.data) || !f.data.length) continue;
  if (EXCLUDE_FILES.has(f.file)) { skipped.file += f.data.length; continue; }
  const category = FILE2CAT[f.file];
  if (!category) { skipped.noCat += f.data.length; continue; }
  for (const r of f.data) {
    const name = normalizeName(r.foodName);
    if (!name || name.length > 30) { skipped.name++; continue; }
    if (EXCLUDE_NAME.test(name) || EXCLUDE_NAME.test(String(r.foodName))) { skipped.name++; continue; }
    if (category === '蛋白质' && EXCLUDE_PROTEIN_NAME.test(name)) { skipped.name++; continue; }
    const calories = toNum(r.energyKCal), protein = toNum(r.protein), fat = toNum(r.fat);
    const carbs = toNum(r.CHO), fiber = toNum(r.dietaryFiber);
    if (calories === null || protein === null || fat === null || carbs === null || calories <= 0) { skipped.incomplete++; continue; }
    if (![calories, protein, fat, carbs].every((v) => v >= 0 && v < 1000)) { skipped.energy++; continue; }
    // 能量口径核对：仅当绝对偏差与相对偏差同时超限才判定为异常数据
    const calc = protein * 4 + fat * 9 + Math.max(0, carbs - (fiber ?? 0)) * 4 + (fiber ?? 0) * 2;
    if (fiber !== null && Math.abs(calc - calories) > 40 && Math.abs(calc - calories) / calories > 0.5) { skipped.energy++; continue; }
    if (fiber === null) fiberUnknown.push(name);
    rows.push({
      name, base: baseName(name), category,
      cuisine: cuisineOf(name, category), taste: tasteOf(name),
      calories, protein, fat, carbs, fiber: fiber ?? 0, fiberKnown: fiber !== null,
      goals: goalsOf(calories, protein, fat),
      micro: { calcium: toNum(r.Ca), iron: toNum(r.Fe), zinc: toNum(r.Zn), vitaminA: toNum(r.vitaminA), vitaminC: toNum(r.vitaminC), sodium: toNum(r.Na) },
      sourceName: r.foodName, foodCode: r.foodCode, edible: toNum(r.edible), sourceFile: f.file,
    });
  }
}

// ---------- 去重：同名优先保留信息更全者；同基名最多保留 3 个变体 ----------
const MAX_VARIANTS = 3;
const rank = (r) => [
  /[（(]/.test(r.name) ? 1 : 0,
  r.base === r.name ? 0 : 1,
  r.fiberKnown ? 0 : 1,
  -r.fiber,
  r.name.length,
];
const byName = new Map();
for (const r of rows) {
  const cur = byName.get(r.name);
  if (!cur) { byName.set(r.name, r); continue; }
  const a = rank(r), b = rank(cur);
  for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) { if (a[i] < b[i]) byName.set(r.name, r); break; }
}
const variantUsed = new Map(), seen = new Set(), out = [];
for (const r of [...byName.values()].sort((x, y) => { const a = rank(x), b = rank(y); for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) return a[i] - b[i]; return 0; })) {
  if (seen.has(r.name)) continue;
  const vk = `${r.category}|${r.base}`, used = variantUsed.get(vk) ?? 0;
  if (used >= MAX_VARIANTS && r.name !== r.base) continue;
  variantUsed.set(vk, used + 1); seen.add(r.name); out.push(r);
}
out.sort((a, b) => a.category.localeCompare(b.category, 'zh') || a.name.localeCompare(b.name, 'zh'));

// ---------- 报告 ----------
const dist = {}; for (const r of out) dist[r.category] = (dist[r.category] ?? 0) + 1;
const noFiber = out.filter((r) => !r.fiberKnown).length;
const noMicro = out.filter((r) => ['calcium', 'iron', 'zinc', 'vitaminA', 'vitaminC'].some((k) => r.micro[k] === null)).length;
console.log('跳过：', JSON.stringify(skipped));
console.log('保留总数：', out.length);
console.log('分类分布：', Object.entries(dist).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k}=${v}`).join('  '));
console.log(`膳食纤维未收录：${noFiber} 条；微量营养素仍有缺失：${noMicro} 条`);
for (const probe of ['番茄', '苹果', '黄瓜', '鸡蛋', '豆腐', '菠菜', '胡萝卜', '牛奶', '蓝莓', '西兰花', '猪里脊', '鸡胸脯肉', '牛肉', '带鱼']) {
  console.log(`  ${probe}: ${out.some((r) => r.name === probe) ? '有' : '无'}`);
}
await writeFile(new URL('./out/curated.json', import.meta.url), JSON.stringify(out, null, 2), 'utf8');
console.log('已写出 out/curated.json');
