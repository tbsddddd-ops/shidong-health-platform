// 导出：MySQL 种子 SQL + 菜品营养知识库档案 + CSV
// 输入：out/curated.json（经 curate.mjs 治理后的食物字典）
import { readFile, writeFile } from 'node:fs/promises';

const s = JSON.parse(await readFile(new URL('./out/curated.json', import.meta.url), 'utf8'));
const root = new URL('../../', import.meta.url);
const q = (v) => `'${String(v).replace(/\\/g, '\\\\').replace(/'/g, "''")}'`;
const num = (v) => Number(v).toFixed(2);
const UNIT = '100克';

// 过敏原标签：由成分表原始分类文件推导，不依赖数据库字段
const ALLERGEN_BY_FILE = [
  [/鱼虾蟹贝类-鱼/, '鱼类'],
  [/鱼虾蟹贝类-(虾|蟹|贝|其他)/, '甲壳与贝类'],
  [/乳类及其制品/, '乳制品'],
  [/蛋类及其制品/, '蛋类'],
  [/坚果种子类-树坚果/, '坚果'],
  [/坚果种子类-种子/, '种子类'],
  [/干豆类及其制品-大豆/, '大豆'],
  [/谷类及其制品-(小麦|大麦)/, '小麦麸质'],
];
const allergensOf = (r) => ALLERGEN_BY_FILE.filter(([re]) => re.test(r.sourceFile)).map(([, tag]) => tag);

// ---------- 食物字典种子 SQL ----------
const lines = [
  `-- 食物字典种子数据：${s.length} 条；由 scripts/food-dictionary 生成，请勿手工编辑`,
  '-- 生成链路：fetch-sources.mjs -> build.mjs -> curate.mjs -> export.mjs',
  '-- 数据来源：《中国食物成分表标准版(第6版)》"能量和食物一般营养成分"公开整理数据',
  '--   https://github.com/Sanotsu/china-food-composition-data',
  '-- 治理规则：剔除野生蔬菜、脱水干制、深加工与腌熏肉制品、动物内脏肠类、动物油脂、',
  '--   非日常乳制品（人乳/配方奶粉/奶粉/奶油/炼乳等）、淀粉原料与中药材；详见 docs/FOOD-DICTIONARY.md',
  '-- 营养值口径：每 100 克可食部；膳食纤维缺失的植物性食材已剔除，不做 0 填充',
  '-- 依赖 name 唯一约束做幂等写入；不覆盖套餐模板的 is_template / template_items',
  'INSERT INTO food_dictionary (name, category, cuisine, taste, calories, protein, fat, carbs, fiber, unit, suitable_goals, is_template, template_items, status) VALUES',
];
const values = s.map((r) => `(${q(r.name)},${q(r.category)},${q(r.cuisine)},${q(r.taste)},${num(r.calories)},${num(r.protein)},${num(r.fat)},${num(r.carbs)},${num(r.fiber)},${q(UNIT)},${q(JSON.stringify(r.goals))},0,NULL,1)`);
lines.push(values.join(',\n'));
lines.push('ON DUPLICATE KEY UPDATE');
lines.push('  category=VALUES(category), cuisine=VALUES(cuisine), taste=VALUES(taste),');
lines.push('  calories=VALUES(calories), protein=VALUES(protein), fat=VALUES(fat),');
lines.push('  carbs=VALUES(carbs), fiber=VALUES(fiber), unit=VALUES(unit),');
lines.push('  suitable_goals=VALUES(suitable_goals), status=VALUES(status);');
const sqlPath = new URL('src/main/resources/db/food-dictionary-seed.sql', root);
await writeFile(sqlPath, lines.join('\n') + '\n', 'utf8');

// ---------- 菜品营养知识库档案（微量营养素 + 过敏原） ----------
const fmt = (v) => (v === null || v === undefined ? '' : Number(v).toString());
const profile = [
  '# 菜品营养知识库档案：微量营养素与过敏原（应用内构建，供 RAG 检索与规则引擎使用）',
  '# 由 scripts/food-dictionary/export.mjs 生成，请勿手工编辑',
  '# 数据来源：同 food-dictionary-seed.sql（《中国食物成分表标准版(第6版)》公开整理数据）',
  '# 单位：钙/铁/锌/维生素C 为 mg，维生素A 为 μgRAE，钠为 mg，均为每 100 克可食部',
  '# 空值表示原始成分表未收录该营养素，规则引擎按“未收录”处理，不按 0 计算',
  '# 字段：food 食物名；source 出处；calcium 钙；iron 铁；zinc 锌；vitaminA 维生素A；',
  '#       vitaminC 维生素C；sodium 钠；allergens 过敏原标签（| 分隔）',
];
for (const r of s) {
  const m = r.micro ?? {};
  profile.push('===');
  profile.push(`type: food-profile`);
  profile.push(`food: ${r.name}`);
  profile.push(`source: 《中国食物成分表标准版(第6版)》每100克可食部`);
  profile.push(`calcium: ${fmt(m.calcium)}`);
  profile.push(`iron: ${fmt(m.iron)}`);
  profile.push(`zinc: ${fmt(m.zinc)}`);
  profile.push(`vitaminA: ${fmt(m.vitaminA)}`);
  profile.push(`vitaminC: ${fmt(m.vitaminC)}`);
  profile.push(`sodium: ${fmt(r.sodium)}`);
  profile.push(`allergens: ${allergensOf(r).join('|')}`);
}
const profilePath = new URL('src/main/resources/knowledge/food_profile.txt', root);
await writeFile(profilePath, profile.join('\n') + '\n', 'utf8');

// ---------- CSV（供人工复核） ----------
const csvCell = (v) => { const t = String(v ?? ''); return /[",\n]/.test(t) ? `"${t.replace(/"/g, '""')}"` : t; };
const header = ['name', 'category', 'cuisine', 'taste', 'calories', 'protein', 'fat', 'carbs', 'fiber', 'unit', 'suitable_goals', 'calcium', 'iron', 'zinc', 'vitaminA', 'vitaminC', 'allergens', 'source_name', 'source_code', 'edible_percent'];
const csv = [header.join(',')];
for (const r of s) {
  const m = r.micro ?? {};
  csv.push([r.name, r.category, r.cuisine, r.taste, num(r.calories), num(r.protein), num(r.fat), num(r.carbs), num(r.fiber), UNIT, r.goals.join('/'), m.calcium ?? '', m.iron ?? '', m.zinc ?? '', m.vitaminA ?? '', m.vitaminC ?? '', allergensOf(r).join('|'), r.sourceName, r.foodCode, r.edible ?? ''].map(csvCell).join(','));
}
await writeFile(new URL('./out/food-dictionary.csv', import.meta.url), '\uFEFF' + csv.join('\r\n') + '\r\n', 'utf8');

console.log('种子 SQL 条数：', s.length);
console.log('菜品营养知识库档案条数：', s.length);
console.log('SQL ->', 'src/main/resources/db/food-dictionary-seed.sql');
console.log('档案 ->', 'src/main/resources/knowledge/food_profile.txt');
