// 校验并导出菜谱库：scripts/food-dictionary/recipes.mjs -> src/main/resources/knowledge/recipe_library.txt
// 校验内容：
//   1) 每个食材名必须能解析到食物字典中的具体条目（精确匹配优先，其次基名匹配）
//   2) 菜品名不得与食物字典中的食材重名（避免检索与展示歧义）
//   3) 同一菜品类型下的菜品名唯一
// 营养值：按基准配方（1 份）由食材营养实时合计，供人工复核；Java 侧运行时会重新计算
import { readFile, writeFile } from 'node:fs/promises';
import { RECIPES } from './recipes.mjs';

const foods = JSON.parse(await readFile(new URL('./out/curated.json', import.meta.url), 'utf8'));
const exact = new Map();
const byBase = new Map();
for (const f of foods) {
  if (!exact.has(f.name)) exact.set(f.name, f);
  const list = byBase.get(f.base) ?? [];
  // 基名解析优先选择无括号、纤维数据完整的条目
  list.push(f);
  byBase.set(f.base, list.sort((a, b) => (a.name.length - b.name.length) || ((b.fiberKnown ? 1 : 0) - (a.fiberKnown ? 1 : 0))));
}
const resolve = (n) => exact.get(n) ?? (byBase.get(n) ?? [])[0] ?? null;

const foodNames = new Set(foods.map((f) => f.name));
const errors = [];
const seenRecipe = new Set();
for (const r of RECIPES) {
  if (foodNames.has(r.name)) errors.push(`菜品名与食材重名：${r.name}`);
  if (seenRecipe.has(r.name)) errors.push(`菜品名重复：${r.name}`);
  seenRecipe.add(r.name);
  if (!r.ingredients?.length) errors.push(`菜品无配方：${r.name}`);
  for (const [ing] of r.ingredients ?? []) {
    if (!resolve(ing)) errors.push(`食材无法解析：${r.name} -> ${ing}`);
  }
}
if (errors.length) {
  console.error('菜谱校验失败：');
  for (const e of errors) console.error('  - ' + e);
  process.exit(1);
}

const DISH_TYPES = ['主食', '荤菜', '素菜', '汤', '加餐'];
const r2 = (v) => Number(v.toFixed(2));
const lines = [
  '# 菜谱库（菜品营养知识库的菜品部分）：推荐链路最终输出的复合菜品',
  '# 由 scripts/food-dictionary/export-recipes.mjs 生成，请勿手工编辑；配方源文件 scripts/food-dictionary/recipes.mjs',
  '# 每道菜给出基准配方（1 份）的食材与克数；营养值由 Java 侧按 food_dictionary 实时计算并在响应中返回',
  '# 食材名解析规则：精确匹配食物字典名称，未命中则按基名匹配（如 牛肉 -> 牛肉（后腿））',
  '# 字段：dishtype 菜品类型；cuisine 菜系；taste 口味；meal 适用餐次（| 分隔）；ingredient 食材:克数（可多条）',
];
const stat = {};
for (const r of RECIPES) {
  const items = r.ingredients.map(([ing, g]) => {
    const f = resolve(ing);
    return { ing, f, g };
  });
  const sum = items.reduce((a, it) => {
    const k = it.g / 100;
    return { calories: a.calories + it.f.calories * k, protein: a.protein + it.f.protein * k, fat: a.fat + it.f.fat * k, carbs: a.carbs + it.f.carbs * k, fiber: a.fiber + it.f.fiber * k };
  }, { calories: 0, protein: 0, fat: 0, carbs: 0, fiber: 0 });
  stat[r.dishType] = (stat[r.dishType] ?? 0) + 1;
  lines.push('===');
  lines.push('type: recipe');
  lines.push(`code: RECIPE-${r.name}`);
  lines.push(`name: ${r.name}`);
  lines.push(`dishType: ${r.dishType}`);
  lines.push(`cuisine: ${r.cuisine}`);
  lines.push(`taste: ${r.taste}`);
  lines.push(`meal: ${r.mealSlots.join('|')}`);
  lines.push(`source: 本项目菜谱库（食材营养口径同《中国食物成分表标准版(第6版)》）`);
  for (const it of items) lines.push(`ingredient: ${it.f.name}:${it.g}`);
  lines.push(`baseCalories: ${r2(sum.calories)}`);
  lines.push(`baseProtein: ${r2(sum.protein)}`);
  lines.push(`baseFat: ${r2(sum.fat)}`);
  lines.push(`baseCarbs: ${r2(sum.carbs)}`);
  lines.push(`baseFiber: ${r2(sum.fiber)}`);
}
const out = new URL('../../src/main/resources/knowledge/recipe_library.txt', import.meta.url);
await writeFile(out, lines.join('\n') + '\n', 'utf8');
console.log('菜品总数：', RECIPES.length, JSON.stringify(stat));
console.log('菜品类型覆盖：', DISH_TYPES.map((t) => `${t}=${stat[t] ?? 0}`).join('  '));
console.log('->  src/main/resources/knowledge/recipe_library.txt');
const sample = RECIPES.find((r) => r.name === '西红柿炒蛋');
console.log('示例（西红柿炒蛋）配方：', JSON.stringify(sample.ingredients));
