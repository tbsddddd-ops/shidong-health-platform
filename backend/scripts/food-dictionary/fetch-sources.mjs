// 下载原始数据：《中国食物成分表标准版(第6版)》"能量和食物一般营养成分"
// 来源仓库：https://github.com/Sanotsu/china-food-composition-data （公开，双模型交叉识别 + 人工复核的 JSON）
// 用法：node fetch-sources.mjs   —— 结果写入 raw/composition-fixed.json
import { writeFile, mkdir } from 'node:fs/promises';

const REPO = 'Sanotsu/china-food-composition-data';
const BRANCH = 'main';
// '_fixed' 为仓库中已应用人工修正后的版本
const DATA_DIR = 'json_data_v3_20260825_qwen38max_kimi_k3_fixed';
const OUT = new URL('./raw/', import.meta.url);

const HEADERS = { 'User-Agent': 'biyesheji-food-dictionary-build' };

// raw.githubusercontent 偶发 ECONNRESET，带退避重试
async function getJson(url, attempts = 4) {
  let lastError;
  for (let i = 1; i <= attempts; i++) {
    try {
      const res = await fetch(url, { headers: HEADERS });
      if (!res.ok) throw new Error(`HTTP ${res.status} ${url}`);
      return await res.json();
    } catch (error) {
      lastError = error;
      if (i < attempts) await new Promise((r) => setTimeout(r, 600 * i));
    }
  }
  throw lastError;
}

await mkdir(OUT, { recursive: true });

const tree = await getJson(`https://api.github.com/repos/${REPO}/git/trees/${BRANCH}?recursive=1`);
const files = tree.tree.filter(
  (n) => n.type === 'blob' && n.path.startsWith(DATA_DIR + '/') && n.path.endsWith('.json'),
);

const merged = [];
for (const f of files) {
  const url = `https://raw.githubusercontent.com/${REPO}/${BRANCH}/${f.path.split('/').map(encodeURIComponent).join('/')}`;
  const data = await getJson(url);
  // 仅保留食物行数组，跳过仓库自身的 apply_log 等元数据文件
  if (Array.isArray(data)) merged.push({ file: f.path.split('/').pop(), data });
  else console.log('skip (非食物行):', f.path.split('/').pop());
}

if (merged.length !== files.length) {
  throw new Error(`抓取不完整：${merged.length}/${files.length} 个文件，未写出结果（可重跑）`);
}
await writeFile(new URL('composition-fixed.json', OUT), JSON.stringify(merged), 'utf8');
const rows = merged.reduce((a, m) => a + m.data.length, 0);
console.log(`下载完成：${merged.length} 个分类文件，${rows} 条食物记录 -> raw/composition-fixed.json`);
