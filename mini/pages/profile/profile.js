import { userApi } from '../../api/index'
import { clearSession, toast } from '../../utils/request'
import { formatNumber, bodyFatText, parseJsonList, parseJsonObjects } from '../../utils/format'
import { ACTIVITY_LEVELS, PREFERENCE_OPTIONS, ALLERGY_OPTIONS, FITNESS_GOALS, GENDERS } from '../../utils/dict'

function chipsOf(options, selected) {
  const picked = selected || []
  return options.map(value => ({ value, active: picked.indexOf(value) >= 0 }))
}


Page({
  data: {
    loading: false,
    saving: false,
    avatarText: '用',
    form: {
      username: '', nickname: '', gender: '未设置', age: '0', height: '0', weight: '0', bodyFat: '',
      activityLevel: '轻度活动', fitnessGoal: '维持', role: 'USER'
    },
    selectedPreferences: [],
    selectedAllergies: [],
    preferenceChips: chipsOf(PREFERENCE_OPTIONS, []),
    allergyChips: chipsOf(ALLERGY_OPTIONS, []),
    activityLevels: ACTIVITY_LEVELS,
    fitnessGoals: FITNESS_GOALS,
    genders: GENDERS,
    customPreference: '',
    customAllergy: '',
    summary: { weightText: '0.0', bodyFatText: '0.0' },
    bodyHistory: [],
    email: '',
    wechatBound: false,
    emailDialog: false,
    emailInput: '',
    emailCode: '',
    emailSending: false
  },
  onShow() {
    if (!getApp().ensureSession()) return
    this.load()
  },
  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },
  async load() {
    this.setData({ loading: true })
    try {
      const user = (await userApi.me()) || {}
      const preferences = parseJsonList(user.dietaryPreferences)
      const allergies = parseJsonList(user.allergies)
      const nickname = user.nickname || user.username || '用户'
      const bodyFatValue = Number(user.bodyFat || 0)
      this.setData({
        form: {
          username: user.username || '',
          nickname: user.nickname || '',
          gender: user.gender || '未设置',
          age: String(user.age === null || user.age === undefined ? 0 : user.age),
          height: String(user.height === null || user.height === undefined ? 0 : user.height),
          weight: String(user.weight === null || user.weight === undefined ? 0 : user.weight),
          bodyFat: bodyFatValue > 0 ? String(bodyFatValue) : '',
          activityLevel: user.activityLevel || '轻度活动',
          fitnessGoal: user.fitnessGoal || '维持',
          role: user.role || 'USER'
        },
        avatarText: nickname.slice(0, 1),
        selectedPreferences: preferences,
        selectedAllergies: allergies,
        preferenceChips: chipsOf(PREFERENCE_OPTIONS, preferences),
        allergyChips: chipsOf(ALLERGY_OPTIONS, allergies),
        summary: {
          weightText: formatNumber(user.weight),
          bodyFatText: bodyFatText(user.bodyFat)
        },
        email: user.email || '',
        wechatBound: !!user.wechatBound,
        bodyHistory: parseJsonObjects(user.bodyMetricHistory).slice().reverse().map(item => Object.assign({}, item, {
          key: String(item.date || ''),
          weightText: formatNumber(item.weight),
          bodyFatText: bodyFatText(item.bodyFat)
        }))
      })
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ loading: false })
    }
  },
  onInput(event) {
    const key = event.currentTarget.dataset.key
    this.setData({ [`form.${key}`]: event.detail.value })
  },
  pickOption(event) {
    const key = event.currentTarget.dataset.key
    this.setData({ [`form.${key}`]: event.currentTarget.dataset.value })
  },
  togglePreference(event) {
    const value = event.currentTarget.dataset.value
    const selected = this.data.selectedPreferences.slice()
    const index = selected.indexOf(value)
    if (index >= 0) selected.splice(index, 1)
    else selected.push(value)
    this.setData({ selectedPreferences: selected, preferenceChips: chipsOf(PREFERENCE_OPTIONS, selected) })
  },
  toggleAllergy(event) {
    const value = event.currentTarget.dataset.value
    const selected = this.data.selectedAllergies.slice()
    const index = selected.indexOf(value)
    if (index >= 0) selected.splice(index, 1)
    else selected.push(value)
    this.setData({ selectedAllergies: selected, allergyChips: chipsOf(ALLERGY_OPTIONS, selected) })
  },
  onCustomPreferenceInput(event) {
    this.setData({ customPreference: event.detail.value })
  },
  onCustomAllergyInput(event) {
    this.setData({ customAllergy: event.detail.value })
  },
  addCustomPreference() {
    const value = String(this.data.customPreference || '').trim()
    if (!value) return toast('请输入自定义偏好')
    const selected = this.data.selectedPreferences.slice()
    if (selected.indexOf(value) < 0) selected.push(value)
    this.setData({ selectedPreferences: selected, preferenceChips: chipsOf(PREFERENCE_OPTIONS, selected), customPreference: '' })
  },
  addCustomAllergy() {
    const value = String(this.data.customAllergy || '').trim()
    if (!value) return toast('请输入自定义忌口')
    const selected = this.data.selectedAllergies.slice()
    if (selected.indexOf(value) < 0) selected.push(value)
    this.setData({ selectedAllergies: selected, allergyChips: chipsOf(ALLERGY_OPTIONS, selected), customAllergy: '' })
  },
  async save() {
    const form = this.data.form
    if (!String(form.nickname || '').trim()) return toast('请输入昵称')
    const bodyFatRaw = String(form.bodyFat === null || form.bodyFat === undefined ? '' : form.bodyFat).trim()
    const payload = {
      nickname: String(form.nickname).trim(),
      gender: form.gender,
      age: Number(form.age || 0),
      height: Number(form.height || 0),
      weight: Number(form.weight || 0),
      activityLevel: form.activityLevel,
      fitnessGoal: form.fitnessGoal,
      dietaryPreferences: this.data.selectedPreferences,
      allergies: this.data.selectedAllergies
    }
    // 体脂率选填：留空则不提交该字段，后端保留原值、也不追加体脂历史。
    if (bodyFatRaw) {
      const bodyFat = Number(bodyFatRaw)
      if (!isFinite(bodyFat) || bodyFat <= 0 || bodyFat > 80) return toast('体脂率请填写 0~80 之间的数字，或留空不填')
      payload.bodyFat = bodyFat
    }
    this.setData({ saving: true })
    try {
      const user = await userApi.update(payload)
      if (user) {
        wx.setStorageSync('health_user', user)
        getApp().globalData.user = user
      }
      toast('健康档案已保存', 'success')
      await this.load()
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ saving: false })
    }
  },
  openEmailDialog() {
    this.setData({ emailDialog: true, emailInput: this.data.email || '', emailCode: '' })
  },
  closeEmailDialog() {
    if (this.data.emailSending) return
    this.setData({ emailDialog: false })
  },
  onEmailInput(event) { this.setData({ emailInput: event.detail.value }) },
  onEmailCodeInput(event) { this.setData({ emailCode: event.detail.value }) },
  async sendEmailCode() {
    const email = String(this.data.emailInput || '').trim()
    if (!email) return toast('请输入邮箱')
    if (this.data.emailSending) return
    this.setData({ emailSending: true })
    try {
      await userApi.sendBindEmailCode({ email, purpose: 'BIND_EMAIL' })
      toast('验证码已发送', 'success')
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ emailSending: false })
    }
  },
  async bindEmail() {
    const email = String(this.data.emailInput || '').trim()
    const code = String(this.data.emailCode || '').trim()
    if (!email || !code) return toast('请填写邮箱和验证码')
    if (this.data.emailSending) return
    this.setData({ emailSending: true })
    try {
      await userApi.bindEmail({ email, code })
      toast('邮箱已绑定', 'success')
      this.setData({ emailDialog: false })
      await this.load()
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ emailSending: false })
    }
  },
  async bindWechat() {
    if (this.data.emailSending || this.data.wechatBound) return
    this.setData({ emailSending: true })
    try {
      const loginResult = await new Promise((resolve, reject) => {
        wx.login({ success: resolve, fail: reject })
      })
      if (!loginResult || !loginResult.code) throw new Error('未获取到微信登录凭证')
      await userApi.bindWechat({ code: loginResult.code })
      toast('微信已绑定', 'success')
      await this.load()
    } catch (error) {
      if (!error || !error.message) toast('微信绑定失败，请重试')
    } finally {
      this.setData({ emailSending: false })
    }
  },
  deleteAccount() {
    wx.showModal({
      title: '注销账号',
      content: '将永久删除健康档案、饮食记录、训练记录、动态和 AI 使用记录，且不可恢复。确认继续？',
      confirmText: '永久注销',
      confirmColor: '#FF7066',
      success: async result => {
        if (!result.confirm) return
        try {
          await userApi.removeAccount()
          clearSession()
          toast('账号已注销')
          wx.reLaunch({ url: '/pages/login/login' })
        } catch (error) {
          // request 层已提示错误原因。
        }
      }
    })
  },
  logout() {
    wx.showModal({
      title: '退出登录',
      content: '确认退出当前账号？',
      success: result => {
        if (!result.confirm) return
        clearSession()
        wx.reLaunch({ url: '/pages/login/login' })
      }
    })
  }
})
