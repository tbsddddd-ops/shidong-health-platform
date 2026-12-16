import { getToken, getUser } from './utils/request'

App({
  globalData: {
    user: null
  },
  onLaunch() {
    this.globalData.user = getUser()
  },
  // 各 tab 页在 onShow 里调用，会话失效时统一回到登录页。
  ensureSession() {
    if (getToken()) return true
    wx.reLaunch({ url: '/pages/login/login' })
    return false
  }
})
