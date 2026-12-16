// 开发与演示阶段：微信开发者工具需勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」。
// 仓库默认连接本机模拟器；真机预览时在控制台用 health_base_url 临时设置为电脑局域网地址，
// 正式发布时改为已备案的 HTTPS 域名。
// 端口说明：后端默认 8080。Windows 每次重启会重新分配 TCP 保留段
// （netsh interface ipv4 show excludedportrange protocol=tcp 可查），8080 若落入保留段就无法绑定，
// 此时用 SERVER_PORT 换端口启动，并把这里和防火墙放行规则一起改。
const DEFAULT_BASE_URL = 'http://127.0.0.1:8080'

export const BASE_URL = DEFAULT_BASE_URL

// 允许在开发者工具的控制台里用 wx.setStorageSync('health_base_url', '...') 临时覆盖，便于真机联调。
export function getBaseUrl() {
  const override = wx.getStorageSync('health_base_url')
  return (override || DEFAULT_BASE_URL).replace(/\/+$/, '')
}
