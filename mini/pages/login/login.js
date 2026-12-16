import { authApi } from '../../api/index'
import { getToken, getUser, saveSession, toast } from '../../utils/request'
import { getBaseUrl } from '../../config/env'

const EMPTY_FORM = { username: '', password: '', confirm: '' }

function isLocalBaseUrl() {
  return /^https?:\/\/(?:localhost|127\.0\.0\.1|10\.|192\.168\.|172\.(?:1[6-9]|2\d|3[01])\.)/i.test(getBaseUrl())
}

Page({
  data: {
    mode: 'login',
    loading: false,
    isLocalPreview: false,
    forgotMode: false,
    resetEmail: '',
    resetCode: '',
    resetPasswordValue: '',
    emailSending: false,
    form: Object.assign({}, EMPTY_FORM)
  },
  onLoad() {
    this.setData({ isLocalPreview: isLocalBaseUrl() })
    const token = getToken()
    if (!token) return
    const user = getUser()
    if (user && user.role === 'ADMIN') {
      toast('管理员请使用 PC 管理后台')
      return
    }
    wx.switchTab({ url: '/pages/dashboard/dashboard' })
  },
  switchMode(event) {
    const mode = event.currentTarget.dataset.mode
    if (mode === this.data.mode) return
    this.setData({ mode, form: Object.assign({}, EMPTY_FORM) })
  },
  openForgot() {
    this.setData({ forgotMode: true, resetEmail: '', resetCode: '', resetPasswordValue: '' })
  },
  closeForgot() {
    if (this.data.emailSending || this.data.loading) return
    this.setData({ forgotMode: false })
  },
  onResetInput(event) {
    this.setData({ [event.currentTarget.dataset.key]: event.detail.value })
  },
  async sendResetCode() {
    const email = String(this.data.resetEmail || '').trim()
    if (!email) return toast('请输入绑定邮箱')
    if (this.data.emailSending) return
    this.setData({ emailSending: true })
    try {
      await authApi.sendResetCode({ email, purpose: 'RESET_PASSWORD' })
      toast('验证码已发送', 'success')
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ emailSending: false })
    }
  },
  async resetPassword() {
    const email = String(this.data.resetEmail || '').trim()
    const code = String(this.data.resetCode || '').trim()
    const newPassword = String(this.data.resetPasswordValue || '')
    if (!email || !code) return toast('请填写邮箱和验证码')
    if (newPassword.length < 6) return toast('新密码至少 6 个字符')
    if (this.data.loading) return
    this.setData({ loading: true })
    try {
      await authApi.resetPassword({ email, code, newPassword })
      toast('密码已重置，请重新登录', 'success')
      this.setData({ forgotMode: false, form: Object.assign({}, EMPTY_FORM, { username: '' }) })
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ loading: false })
    }
  },
  async wechatLogin() {
    if (this.data.loading) return
    this.setData({ loading: true })
    try {
      const loginResult = await new Promise((resolve, reject) => {
        wx.login({ success: resolve, fail: reject })
      })
      if (!loginResult || !loginResult.code) throw new Error('未获取到微信登录凭证')
      const data = await authApi.wechat({ code: loginResult.code })
      const user = (data && data.user) || {}
      if (user.role === 'ADMIN') return toast('管理员请使用 PC 管理后台')
      saveSession(data.token, user)
      toast('登录成功', 'success')
      wx.switchTab({ url: '/pages/dashboard/dashboard' })
    } catch (error) {
      if (!error || !error.message) toast('微信登录失败，请重试')
    } finally {
      this.setData({ loading: false })
    }
  },
  onInput(event) {
    const key = event.currentTarget.dataset.key
    this.setData({ [`form.${key}`]: event.detail.value })
  },
  async submit() {
    if (this.data.loading) return
    const form = this.data.form
    const username = String(form.username || '').trim()
    const password = String(form.password || '')
    if (!username || !password) return toast('请输入用户名和密码')

    if (this.data.mode === 'register') {
      if (username.length < 3) return toast('用户名至少 3 个字符')
      if (password.length < 6) return toast('密码至少 6 个字符')
      if (password !== form.confirm) return toast('两次输入的密码不一致')
    }

    this.setData({ loading: true })
    try {
      if (this.data.mode === 'register') {
        await authApi.register({ username, password })
        toast('注册成功，请登录', 'success')
        this.setData({ mode: 'login', form: Object.assign({}, EMPTY_FORM, { username }) })
        return
      }
      const data = await authApi.login({ username, password })
      const user = (data && data.user) || {}
      if (user.role === 'ADMIN') return toast('管理员请使用 PC 管理后台')
      saveSession(data.token, user)
      toast('登录成功', 'success')
      wx.switchTab({ url: '/pages/dashboard/dashboard' })
    } catch (error) {
      // request 层已提示错误原因，这里只负责结束加载状态。
    } finally {
      this.setData({ loading: false })
    }
  }
})
