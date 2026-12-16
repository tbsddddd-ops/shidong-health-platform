export function formatNumber(value) {
  return Number(value || 0).toFixed(1)
}

export function formatDateTime(value, fallback = '--') {
  return value ? String(value).replace('T', ' ').slice(0, 16) : fallback
}

// 体脂率是选填项：数据库中 0 表示未填写，列表与小程序统一显示「未填写」。
export function bodyFatLabel(value) {
  const num = Number(value)
  return num > 0 ? `${num.toFixed(1)}%` : '未填写'
}

export function parseJsonList(value) {
  if (Array.isArray(value)) return value
  try {
    return JSON.parse(value || '[]')
  } catch (e) {
    return []
  }
}

export function parseJsonObjects(value) {
  return parseJsonList(value).filter(item => item && typeof item === 'object')
}
