import { getBaseUrl } from '../config/env'

const TOKEN_KEY = 'health_token'
const USER_KEY = 'health_user'
let redirecting = false

export function getToken() {
  return wx.getStorageSync(TOKEN_KEY) || ''
}

export function getUser() {
  return wx.getStorageSync(USER_KEY) || null
}

export function saveSession(token, user) {
  wx.setStorageSync(TOKEN_KEY, token || '')
  wx.setStorageSync(USER_KEY, user || null)
  getApp().globalData.user = user || null
}

export function clearSession() {
  wx.removeStorageSync(TOKEN_KEY)
  wx.removeStorageSync(USER_KEY)
  getApp().globalData.user = null
}

export function toast(message, icon) {
  wx.showToast({ title: String(message || '操作失败'), icon: icon || 'none', duration: 2200 })
}

export function redirectToLogin() {
  if (redirecting) return
  redirecting = true
  clearSession()
  wx.reLaunch({
    url: '/pages/login/login',
    complete() { redirecting = false }
  })
}

function buildQuery(params) {
  if (!params) return ''
  const pairs = []
  Object.keys(params).forEach(key => {
    const value = params[key]
    if (value === undefined || value === null || value === '') return
    pairs.push(`${encodeURIComponent(key)}=${encodeURIComponent(value)}`)
  })
  return pairs.length ? `?${pairs.join('&')}` : ''
}

function connectionHint(error) {
  const detail = String((error && error.errMsg) || '').toLowerCase()
  if (detail.includes('domain') || detail.includes('合法域名')) {
    return '当前服务地址未加入微信合法域名；开发预览请关闭域名校验，真机发布需配置 HTTPS 合法域名'
  }

  const url = getBaseUrl()
  const localAddress = /^https?:\/\/(?:10\.|192\.168\.|172\.(?:1[6-9]|2\d|3[01])\.)/i.test(url)
  if (detail.includes('timeout')) {
    return localAddress
      ? '连接电脑局域网超时；手机请和电脑连接同一 Wi-Fi，5G/蜂窝网络无法访问该地址'
      : '请求超时，请检查网络后重试'
  }
  return localAddress
    ? '后端地址是电脑局域网地址；手机请和电脑连接同一 Wi-Fi。使用 5G/蜂窝网络需配置公网 HTTPS 服务地址'
    : '无法连接后端，请检查服务器地址、服务状态与网络'
}

export function request(options) {
  const config = options || {}
  const token = getToken()
  const header = { 'content-type': 'application/json' }
  if (token) header.Authorization = `Bearer ${token}`

  return new Promise((resolve, reject) => {
    wx.request({
      url: `${getBaseUrl()}${config.url}${buildQuery(config.params)}`,
      method: config.method || 'GET',
      data: config.data,
      timeout: config.timeout || 15000,
      header,
      success(response) {
        const body = response.data || {}
        if (response.statusCode === 401 && !config.noAuthRedirect) {
          toast(body.message || '登录状态已失效')
          redirectToLogin()
          return reject(new Error(body.message || '登录状态已失效'))
        }
        if (response.statusCode === 403) {
          toast(body.message || '无权访问该功能')
          return reject(new Error(body.message || '无权访问该功能'))
        }
        if (body.code === 0) return resolve(body.data)
        const message = body.message || `请求失败（${response.statusCode}）`
        if (config.toast !== false) toast(message)
        reject(new Error(message))
      },
      fail(error) {
        const message = connectionHint(error)
        if (config.toast !== false) toast(message)
        reject(new Error(message))
      }
    })
  })
}

export const http = {
  get: (url, params, extra) => request(Object.assign({ url, params }, extra || {})),
  post: (url, data, params, extra) => request(Object.assign({ url, method: 'POST', data, params }, extra || {})),
  put: (url, data, extra) => request(Object.assign({ url, method: 'PUT', data }, extra || {})),
  remove: (url, extra) => request(Object.assign({ url, method: 'DELETE' }, extra || {}))
}
