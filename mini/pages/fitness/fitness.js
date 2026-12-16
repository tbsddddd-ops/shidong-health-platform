import { fitnessApi } from '../../api/index'
import { chartOptions, disposeCharts, renderChart } from '../../utils/charts'
import { formatNumber, today, shiftDays } from '../../utils/format'
import { WEEKDAYS, INTENSITY_TEXTS, EMOTION_OPTIONS, LEVEL_OPTIONS, intensityText } from '../../utils/dict'
import { toast } from '../../utils/request'

function emptyPlan() {
  return { exerciseId: null, durationMinutes: '60', intensityLevel: 3, dayOfWeek: '星期一' }
}

function emptyRecord(date) {
  return {
    exerciseId: null,
    durationMinutes: '60',
    intensityLevel: 3,
    rpe: 3,
    muscleSoreness: 2,
    sleepHours: '7',
    emotionTags: [],
    recordDate: date,
    recoveryDay: false,
    remark: ''
  }
}

// WXML 表达式不支持函数调用，情绪标签的选中态需要在 js 里预先算好。
function emotionChipsOf(tags) {
  const selected = tags || []
  return EMOTION_OPTIONS.map(tag => ({ tag, active: selected.indexOf(tag) >= 0 }))
}

// 计划项在接口里没有主键，这里补一个稳定的渲染 key 并预置强度文案。
function planRowsOf(plan) {
  return (plan || []).map((item, index) => Object.assign({}, item, {
    key: `plan-${index}`,
    intensityLabel: intensityText(item.intensityLevel)
  }))
}

function recordRowsOf(records) {
  return (records || []).map(item => Object.assign({}, item, {
    intensityLabel: intensityText(item.intensityLevel),
    caloriesText: formatNumber(item.caloriesBurned),
    emotionTags: Array.isArray(item.emotionTags) ? item.emotionTags : []
  }))
}

Page({
  goRecommendation() { wx.navigateTo({ url: '/pages/recommendation/recommendation' }) },
  data: {
    weekdays: WEEKDAYS,
    intensityTexts: INTENSITY_TEXTS,
    emotionOptions: EMOTION_OPTIONS,
    levelOptions: LEVEL_OPTIONS,
    loading: false,
    saving: false,
    savingPlan: false,
    suggestionLoading: false,
    suggestionDialog: false,
    planSuggestion: {},
    plan: [],
    records: [],
    exercises: [],
    exerciseNames: [],
    emotionChips: emotionChipsOf([]),
    summary: [],
    adjustment: {},
    latestRecovery: '--',
    planDialog: false,
    planIndex: null,
    planForm: emptyPlan(),
    planExerciseIndex: 0,
    planDayIndex: 0,
    recordDialog: false,
    recordId: null,
    editingExerciseName: '',
    recordForm: emptyRecord(today()),
    recordExerciseIndex: 0,
    customTag: '',
    hasSummary: false,
    chartsVisible: false,
    ecLoad: { lazyLoad: true },
    fabCompact: false
  },
  onShow() {
    if (!getApp().ensureSession()) return
    this.__isVisible = true
    this.setData({ chartsVisible: false }, () => this.load())
  },
  onHide() {
    this.__isVisible = false
    if (this.__fabTimer) clearTimeout(this.__fabTimer)
    this.__fabTimer = null
    if (this.data.fabCompact) this.setData({ fabCompact: false })
    disposeCharts(this)
    this.setData({ chartsVisible: false })
  },
  // 滚动时把 AI 悬浮球缩成小尺寸，避免挡住打卡记录右侧的热量；停下后恢复。
  onPageScroll(event) {
    const compact = Number((event && event.scrollTop) || 0) > 16
    if (compact !== this.data.fabCompact) this.setData({ fabCompact: compact })
    if (this.__fabTimer) clearTimeout(this.__fabTimer)
    this.__fabTimer = null
    if (compact) this.__fabTimer = setTimeout(() => { if (this.data.fabCompact) this.setData({ fabCompact: false }) }, 700)
  },
  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },
  async load() {
    if (this.data.loading) return
    this.setData({ loading: true })
    const params = { start: shiftDays(-6), end: today() }
    try {
      const results = await Promise.all([
        fitnessApi.plan(),
        fitnessApi.records(params),
        fitnessApi.exercises(),
        fitnessApi.adjustment(),
        fitnessApi.summary(params)
      ])
      const summary = results[4] || []
      const recoveryRows = summary.filter(item => Number(item.recoveryScore) > 0)
      this.setData({
        plan: planRowsOf(results[0]),
        records: recordRowsOf(results[1]),
        exercises: results[2] || [],
        exerciseNames: (results[2] || []).map(item => `${item.name} · ${item.type} · 代谢当量 ${item.metValue}`),
        adjustment: results[3] || {},
        summary,
        latestRecovery: recoveryRows.length ? Number(recoveryRows[recoveryRows.length - 1].recoveryScore).toFixed(1) : '--',
        hasSummary: summary.length > 0,
        chartsVisible: !!this.__isVisible
      }, () => {
        if (this.data.hasSummary) renderChart(this, '#summary-chart', chartOptions.fitnessSummary(this.data.summary))
      })
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ loading: false })
    }
  },
  openPlanItem(event) {
    const index = event.currentTarget.dataset.index
    const isEdit = index !== undefined && index !== null && index !== ''
    const planForm = isEdit ? Object.assign({}, this.data.plan[index], { durationMinutes: String(this.data.plan[index].durationMinutes) }) : emptyPlan()
    this.setData({
      planDialog: true,
      planIndex: isEdit ? Number(index) : null,
      planForm,
      planExerciseIndex: Math.max(0, this.data.exercises.findIndex(item => item.id === planForm.exerciseId)),
      planDayIndex: Math.max(0, WEEKDAYS.indexOf(planForm.dayOfWeek))
    })
  },
  closePlanDialog() {
    this.setData({ planDialog: false })
  },
  async openPlanSuggestion() {
    if (this.data.suggestionLoading) return
    this.setData({ suggestionLoading: true })
    try {
      const planSuggestion = await fitnessApi.planSuggestion()
      this.setData({ planSuggestion: planSuggestion || {}, suggestionDialog: true })
    } catch (error) {
      // request 层已提示失败原因。
    } finally {
      this.setData({ suggestionLoading: false })
    }
  },
  closePlanSuggestion() {
    if (this.data.savingPlan) return
    this.setData({ suggestionDialog: false })
  },
  applyPlanSuggestion() {
    const items = (this.data.planSuggestion && this.data.planSuggestion.items) || []
    if (!items.length || this.data.savingPlan) return
    const apply = () => this.setData({ plan: planRowsOf(items), suggestionDialog: false }, () => this.savePlan())
    if (!this.data.plan.length) return apply()
    wx.showModal({
      title: '替换健身计划',
      content: '应用生成方案后将替换当前计划，是否继续？',
      confirmText: '替换',
      success: result => { if (result.confirm) apply() }
    })
  },
  onPlanExerciseChange(event) {
    const index = Number(event.detail.value)
    const exercise = this.data.exercises[index]
    this.setData({ planExerciseIndex: index, 'planForm.exerciseId': exercise ? exercise.id : null, 'planForm.intensityLevel': exercise ? exercise.intensityLevel : 3 })
  },
  onPlanDayChange(event) {
    const index = Number(event.detail.value)
    this.setData({ planDayIndex: index, 'planForm.dayOfWeek': WEEKDAYS[index] })
  },
  onPlanInput(event) {
    const key = event.currentTarget.dataset.key
    this.setData({ [`planForm.${key}`]: event.detail.value })
  },
  pickPlanIntensity(event) {
    this.setData({ 'planForm.intensityLevel': Number(event.currentTarget.dataset.value) })
  },
  applyPlanItem() {
    const form = this.data.planForm
    if (!form.exerciseId) return toast('请选择运动项目')
    const duration = Number(form.durationMinutes)
    if (!duration || duration <= 0) return toast('请输入有效计划时长')
    const exercise = this.data.exercises.find(item => item.id === form.exerciseId)
    const item = {
      exerciseId: form.exerciseId,
      exerciseName: exercise ? exercise.name : '',
      dayOfWeek: form.dayOfWeek,
      durationMinutes: duration,
      intensityLevel: Number(form.intensityLevel),
      intensityLabel: intensityText(form.intensityLevel)
    }
    const plan = this.data.plan.slice()
    if (this.data.planIndex === null) plan.push(item)
    else plan[this.data.planIndex] = item
    this.setData({ plan: planRowsOf(plan), planDialog: false })
  },
  removePlanItem(event) {
    const index = Number(event.currentTarget.dataset.index)
    const plan = this.data.plan.slice()
    plan.splice(index, 1)
    this.setData({ plan: planRowsOf(plan) })
  },
  async savePlan() {
    this.setData({ savingPlan: true })
    try {
      const plan = await fitnessApi.savePlan(this.data.plan)
      this.setData({ plan: planRowsOf(plan) })
      toast('健身计划已保存', 'success')
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ savingPlan: false })
    }
  },
  openRecord() {
    this.setData({
      recordDialog: true,
      recordId: null,
      editingExerciseName: '',
      recordForm: emptyRecord(today()),
      recordExerciseIndex: 0,
      emotionChips: emotionChipsOf([]),
      customTag: ''
    })
  },
  openEditRecord(event) {
    const row = event.currentTarget.dataset.row
    this.setData({
      recordDialog: true,
      recordId: row.id,
      editingExerciseName: row.exerciseName,
      recordForm: {
        durationMinutes: String(Number(row.durationMinutes)),
        intensityLevel: Number(row.intensityLevel),
        rpe: Number(row.rpe),
        muscleSoreness: Number(row.muscleSoreness),
        sleepHours: String(Number(row.sleepHours || 0)),
        emotionTags: Array.isArray(row.emotionTags) ? row.emotionTags : [],
        recordDate: row.recordDate,
        recoveryDay: Number(row.isRecoveryDay) === 1,
        remark: row.remark || ''
      },
      emotionChips: emotionChipsOf(Array.isArray(row.emotionTags) ? row.emotionTags : []),
      customTag: ''
    })
  },
  closeRecordDialog() {
    this.setData({ recordDialog: false })
  },
  onRecordExerciseChange(event) {
    const index = Number(event.detail.value)
    const exercise = this.data.exercises[index]
    this.setData({ recordExerciseIndex: index, 'recordForm.exerciseId': exercise ? exercise.id : null })
  },
  onRecordInput(event) {
    const key = event.currentTarget.dataset.key
    this.setData({ [`recordForm.${key}`]: event.detail.value })
  },
  onRecordDateChange(event) {
    this.setData({ 'recordForm.recordDate': event.detail.value })
  },
  pickLevel(event) {
    const key = event.currentTarget.dataset.key
    this.setData({ [`recordForm.${key}`]: Number(event.currentTarget.dataset.value) })
  },
  toggleEmotion(event) {
    const tag = event.currentTarget.dataset.tag
    const tags = this.data.recordForm.emotionTags.slice()
    const index = tags.indexOf(tag)
    if (index >= 0) tags.splice(index, 1)
    else tags.push(tag)
    this.setData({ 'recordForm.emotionTags': tags, emotionChips: emotionChipsOf(tags) })
  },
  onCustomTagInput(event) {
    this.setData({ customTag: event.detail.value })
  },
  addCustomTag() {
    const tag = String(this.data.customTag || '').trim()
    if (!tag) return
    const tags = this.data.recordForm.emotionTags.slice()
    if (tags.indexOf(tag) < 0) tags.push(tag)
    this.setData({ 'recordForm.emotionTags': tags, emotionChips: emotionChipsOf(tags), customTag: '' })
  },
  onRecoveryDayChange(event) {
    this.setData({ 'recordForm.recoveryDay': event.detail.value })
  },
  async saveRecord() {
    const form = this.data.recordForm
    if (!this.data.recordId && !form.exerciseId) return toast('请选择运动项目')
    const duration = Number(form.durationMinutes)
    if (!duration || duration <= 0) return toast('请输入有效运动时长')
    const payload = {
      durationMinutes: duration,
      intensityLevel: Number(form.intensityLevel),
      rpe: Number(form.rpe),
      muscleSoreness: Number(form.muscleSoreness),
      sleepHours: Number(form.sleepHours || 0),
      emotionTags: form.emotionTags,
      recordDate: form.recordDate,
      recoveryDay: !!form.recoveryDay,
      remark: form.remark
    }
    if (!this.data.recordId) payload.exerciseId = form.exerciseId
    this.setData({ saving: true })
    try {
      if (this.data.recordId) {
        await fitnessApi.update(this.data.recordId, payload)
        toast('运动记录已更新', 'success')
      } else {
        const data = await fitnessApi.add(payload)
        if (data && data.nutritionReminder) {
          wx.showModal({ title: '练后营养补充提醒', content: data.nutritionReminder, showCancel: false, confirmText: '知道了' })
        } else {
          toast('运动打卡成功', 'success')
        }
      }
      this.setData({ recordDialog: false })
      await this.load()
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ saving: false })
    }
  },
  removeRecord(event) {
    const row = event.currentTarget.dataset.row
    wx.showModal({
      title: '删除确认',
      content: `确认删除 ${row.recordDate} 的“${row.exerciseName}”记录？`,
      confirmColor: '#b44942',
      success: async result => {
        if (!result.confirm) return
        try {
          await fitnessApi.remove(row.id)
          toast('已删除', 'success')
          this.load()
        } catch (error) {
          // request 层已提示错误原因。
        }
      }
    })
  }
})
