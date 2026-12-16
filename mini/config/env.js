// 开发与演示阶段：微信开发者工具需勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」。
// 正式版本默认请求已启用 HTTPS 的食动 API；本地联调可在开发者工具执行
// wx.setStorageSync('health_base_url', 'http://127.0.0.1:8080') 临时覆盖。
const DEFAULT_BASE_URL = 'https://api.shidongfit.online'

export const BASE_URL = DEFAULT_BASE_URL

// 允许在开发者工具的控制台里用 wx.setStorageSync('health_base_url', '...') 临时覆盖，便于真机联调。
export function getBaseUrl() {
  const override = wx.getStorageSync('health_base_url')
  return (override || DEFAULT_BASE_URL).replace(/\/+$/, '')
}
