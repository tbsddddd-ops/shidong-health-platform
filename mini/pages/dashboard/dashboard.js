import { userApi, recommendationApi } from '../../api/index'
import { chartOptions, disposeCharts, renderChart } from '../../utils/charts'
import { formatNumber, bodyFatText } from '../../utils/format'

const DAY_OPTIONS = [7, 14, 30]

function round(value, digits) {
  const factor = Math.pow(10, digits || 0)
  return Math.round(Number(value || 0) * factor) / factor
}

Page({
  data: {
    dayOptions: DAY_OPTIONS,
    days: 7,
    loading: false,
    dateText: '',
    avatarText: '食',
    user: {},
    nutritionTrend: [],
    fitnessTrend: [],
    bodyTrend: [],
    adjustment: {},
    plateau: {},
    recovery: {},
    metrics: { weight: '0.0', bodyFat: '0.0', averageCalories: 0, totalBurned: 0, averageRecovery: '0.0' },
    correlations: [],
    plateauText: '',
    hasNutrition: false,
    hasFitness: false,
    hasBody: false,
    hasRecovery: false,
    chartsVisible: false,
    ecCalorie: { lazyLoad: true },
    ecMacro: { lazyLoad: true },
    ecLoad: { lazyLoad: true },
    ecBody: { lazyLoad: true },
    ecRecovery: { lazyLoad: true },
    // 首屏右下角悬浮球会压住 Bento 的「发 Plog」，下滑超过阈值后再淡入。
    fabVisible: false
  },
  onShow() {
    if (!getApp().ensureSession()) return
    this.__isVisible = true
    this.setData({ chartsVisible: false, dateText: this.buildDateText() }, () => this.load())
  },
  buildDateText() {
    const now = new Date()
    const weekdays = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
    return (now.getMonth() + 1) + '月' + now.getDate() + '日 · ' + weekdays[now.getDay()]
  },
  onHide() {
    this.__isVisible = false
    disposeCharts(this)
    this.setData({ chartsVisible: false })
  },
  onPageScroll(event) {
    const visible = Number((event && event.scrollTop) || 0) > 80
    if (visible !== this.data.fabVisible) this.setData({ fabVisible: visible })
  },
  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },
  switchDays(event) {
    const days = Number(event.currentTarget.dataset.days)
    if (days === this.data.days) return
    this.setData({ days })
    this.load()
  },
  async load() {
    if (this.data.loading) return
    this.setData({ loading: true })
    try {
      const days = this.data.days
      const results = await Promise.all([
        userApi.dashboard(days),
        recommendationApi.recovery(days).catch(() => ({}))
      ])
      this.applyDashboard(results[0] || {}, results[1] || {})
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ loading: false })
    }
  },
  applyDashboard(data, recovery) {
    const nutritionTrend = data.nutritionTrend || []
    const fitnessTrend = data.fitnessTrend || []
    const bodyTrend = (data.bodyTrend || []).filter(item => item && item.date)
    const user = data.user || {}
    const adjustment = data.trainingAdjustment || {}
    const plateau = data.plateau || {}

    const calorieTotal = nutritionTrend.reduce((sum, item) => sum + Number(item.calories || 0), 0)
    const averageCalories = nutritionTrend.length ? Math.round(calorieTotal / nutritionTrend.length) : 0
    const totalBurned = Math.round(fitnessTrend.reduce((sum, item) => sum + Number(item.caloriesBurned || 0), 0))
    const recoveryValues = fitnessTrend.map(item => Number(item.recoveryScore)).filter(value => value > 0)
    const averageRecovery = recoveryValues.length
      ? (recoveryValues.reduce((sum, value) => sum + value, 0) / recoveryValues.length).toFixed(1)
      : '0.0'

    const correlations = recovery.correlations || {}
    const correlationRows = [
      { key: 'sleepAndFatigue', label: '睡眠与疲劳', value: this.correlationText(correlations.sleepAndFatigue) },
      { key: 'nutritionAndFatigue', label: '营养与疲劳', value: this.correlationText(correlations.nutritionAndFatigue) },
      { key: 'sleepAndNutrition', label: '睡眠与营养', value: this.correlationText(correlations.sleepAndNutrition) }
    ]

    const latest = nutritionTrend.slice().reverse().find(item => Number(item.calories) > 0) || {}
    const hasNutrition = nutritionTrend.some(item =>
      Number(item.calories || 0) > 0 || Number(item.protein || 0) > 0 ||
      Number(item.fat || 0) > 0 || Number(item.carbs || 0) > 0
    )
    const hasRecovery = (recovery.dates || []).length > 0

    const displayName = String(user.nickname || user.username || '健康用户').trim() || '健康用户'
    const avatarText = /[\u4e00-\u9fa5]/.test(displayName) ? displayName.slice(-1) : displayName.slice(0, 1).toUpperCase()
    this.setData({
      user,
      avatarText,
      nutritionTrend,
      fitnessTrend,
      bodyTrend,
      adjustment,
      plateau,
      recovery,
      correlations: correlationRows,
      metrics: {
        weight: formatNumber(user.weight),
        bodyFat: formatNumber(user.bodyFat),
        bodyFatText: bodyFatText(user.bodyFat),
        averageCalories,
        totalBurned,
        averageRecovery
      },
      plateauText: (plateau.suggestions || []).length
        ? plateau.suggestions.join(' ')
        : '继续按计划记录体重、体脂、饮食和训练数据。',
      hasNutrition,
      hasFitness: fitnessTrend.length > 0,
      hasBody: bodyTrend.length > 0,
      hasRecovery,
      chartsVisible: !!this.__isVisible
    }, () => this.renderCharts(latest))
  },
  correlationText(value) {
    return value === null || value === undefined ? '数据不足' : round(value, 2).toFixed(2)
  },
  renderCharts(latest) {
    const data = this.data
    if (data.hasNutrition) {
      renderChart(this, '#calorie-chart', chartOptions.calorieTrend(data.nutritionTrend))
      renderChart(this, '#macro-chart', chartOptions.macroPie(latest))
    }
    if (data.hasFitness) {
      renderChart(this, '#load-chart', chartOptions.trainingLoad(data.fitnessTrend))
    }
    if (data.hasBody) {
      renderChart(this, '#body-chart', chartOptions.bodyTrend(data.bodyTrend))
    }
    if (data.hasRecovery) {
      renderChart(this, '#recovery-chart', chartOptions.recovery(data.recovery))
    }
  },
  goDiet() { wx.switchTab({ url: '/pages/diet/diet' }) },
  goFitness() { wx.switchTab({ url: '/pages/fitness/fitness' }) },
  goCommunity() { wx.switchTab({ url: '/pages/community/community' }) },
  goCamera() { wx.navigateTo({ url: '/pages/camera/camera' }) },
  goRecommendation() { wx.navigateTo({ url: '/pages/recommendation/recommendation' }) }
})
