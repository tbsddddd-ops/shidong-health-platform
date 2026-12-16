export function formatNumber(value) {
  return Number(value || 0).toFixed(1)
}

// 体脂率是选填项：数据库中 0 表示未填写，界面统一显示「未填写」而不是 0.0%。
export function bodyFatText(value) {
  const num = Number(value)
  return num > 0 ? `${num.toFixed(1)}%` : '未填写'
}

export function formatDateTime(value, fallback) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : (fallback || '--')
}

export function parseJsonList(value) {
  if (Array.isArray(value)) return value
  try {
    return JSON.parse(value || '[]')
  } catch (error) {
    return []
  }
}

export function parseJsonObjects(value) {
  return parseJsonList(value).filter(item => item && typeof item === 'object')
}

export function today() {
  const now = new Date()
  const month = `${now.getMonth() + 1}`.padStart(2, '0')
  const day = `${now.getDate()}`.padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}

export function shiftDays(days) {
  const date = new Date(Date.now() + Number(days || 0) * 86400000)
  const month = `${date.getMonth() + 1}`.padStart(2, '0')
  const day = `${date.getDate()}`.padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}

export function shortDate(value) {
  const text = String(value || '')
  return text.length >= 10 ? text.slice(5) : text
}

export function percent(value, targetValue) {
  if (!Number(targetValue)) return 0
  return Math.min(100, Math.max(0, Math.round(Number(value || 0) / Number(targetValue) * 100)))
}
