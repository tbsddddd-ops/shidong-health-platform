import { dietApi } from '../../api/index'
import { formatNumber, today, percent } from '../../utils/format'
import { MEALS } from '../../utils/dict'
import { toast } from '../../utils/request'

function emptyRecord(date) {
  return { foodId: null, quantity: '100', mealType: '早餐', recordDate: date, remark: '' }
}

Page({
  goRecommendation() { wx.navigateTo({ url: '/pages/recommendation/recommendation' }) },
  data: {
    meals: MEALS,
    date: today(),
    loading: false,
    saving: false,
    report: {},
    records: [],
    mealGroups: [],
    macroRows: [],
    totalCaloriesText: '0.0',
    targetCaloriesText: '0.0',
    recordDialog: false,
    editingId: null,
    editingName: '',
    selectedFood: null,
    foods: [],
    foodKeyword: '',
    foodSearching: false,
    recordForm: emptyRecord(today()),
    templateDialog: false,
    templates: [],
    templateNames: [],
    templateIndex: 0,
    templateMealType: '午餐',
    templateDate: today(),
    cloneDialog: false,
    cloneSource: {},
    cloneDate: today(),
    fabCompact: false
  },
  onShow() {
    if (!getApp().ensureSession()) return
    this.loadReport()
  },
  onPullDownRefresh() {
    this.loadReport().then(() => wx.stopPullDownRefresh())
  },
  // 滚动时把 AI 悬浮球缩成小尺寸，避免挡住记录右侧的热量与操作按钮；停下后恢复。
  onPageScroll(event) {
    const compact = Number((event && event.scrollTop) || 0) > 16
    if (compact !== this.data.fabCompact) this.setData({ fabCompact: compact })
    if (this.__fabTimer) clearTimeout(this.__fabTimer)
    this.__fabTimer = null
    if (compact) this.__fabTimer = setTimeout(() => { if (this.data.fabCompact) this.setData({ fabCompact: false }) }, 700)
  },
  onHide() {
    if (this.__fabTimer) clearTimeout(this.__fabTimer)
    this.__fabTimer = null
    if (this.data.fabCompact) this.setData({ fabCompact: false })
  },
  onDateChange(event) {
    this.setData({ date: event.detail.value })
    this.loadReport()
  },
  async loadReport() {
    this.setData({ loading: true })
    try {
      const report = (await dietApi.report(this.data.date)) || {}
      // WXML 不支持函数调用，展示用文本在这里预先算好。
      const records = (report.records || []).map(row => Object.assign({}, row, {
        quantityText: formatNumber(row.quantity),
        caloriesText: formatNumber(row.calories),
        proteinText: formatNumber(row.protein),
        fatText: formatNumber(row.fat),
        carbsText: formatNumber(row.carbs)
      }))
      const mealGroups = MEALS.map(mealType => ({
        mealType,
        records: records.filter(row => row.mealType === mealType)
      })).filter(group => group.records.length)
      this.setData({
        report,
        records,
        mealGroups,
        totalCaloriesText: formatNumber((report.total || {}).calories),
        targetCaloriesText: formatNumber((report.target || {}).calories),
        macroRows: this.buildMacroRows(report.total || {}, report.target || {})
      })
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ loading: false })
    }
  },
  buildMacroRows(total, target) {
    const rows = [
      { key: 'protein', label: '蛋白质', value: Number(total.protein || 0), target: Number(target.protein || 0) },
      { key: 'fat', label: '脂肪', value: Number(total.fat || 0), target: Number(target.fat || 0) },
      { key: 'carbs', label: '碳水化合物', value: Number(total.carbs || 0), target: Number(target.carbs || 0) }
    ]
    return rows.map(row => {
      const ratio = row.target ? row.value / row.target : 0
      const warn = row.key === 'protein' ? ratio < 0.8 : ratio > 1.1
      return {
        key: row.key,
        label: row.label,
        text: `${formatNumber(row.value)} / ${formatNumber(row.target)} 克`,
        percent: percent(row.value, row.target),
        warn
      }
    })
  },
  openAdd() {
    this.setData({
      recordDialog: true,
      editingId: null,
      editingName: '',
      selectedFood: null,
      foods: [],
      foodKeyword: '',
      recordForm: emptyRecord(this.data.date)
    })
    this.searchFoods('')
  },
  openEdit(event) {
    const row = event.currentTarget.dataset.row
    this.setData({
      recordDialog: true,
      editingId: row.id,
      editingName: row.foodName,
      recordForm: {
        quantity: String(Number(row.quantity)),
        mealType: row.mealType,
        recordDate: row.recordDate,
        remark: row.remark || ''
      }
    })
  },
  closeDialog() {
    if (this.data.saving) return
    this.setData({ recordDialog: false, templateDialog: false, cloneDialog: false })
  },
  onRecordInput(event) {
    const key = event.currentTarget.dataset.key
    this.setData({ [`recordForm.${key}`]: event.detail.value })
  },
  onSearchInput(event) {
    const keyword = event.detail.value
    this.setData({ foodKeyword: keyword })
    if (this.foodSearchTimer) clearTimeout(this.foodSearchTimer)
    this.foodSearchTimer = setTimeout(() => this.searchFoods(keyword), 250)
  },
  async searchFoods(keyword) {
    this.setData({ foodSearching: true })
    try {
      const foods = await dietApi.foods({ templates: false, keyword: (keyword || '').trim(), limit: 30 })
      this.setData({ foods: foods || [] })
    } catch (error) {
      this.setData({ foods: [] })
    } finally {
      this.setData({ foodSearching: false })
    }
  },
  pickFood(event) {
    const food = event.currentTarget.dataset.food
    this.setData({ selectedFood: food, 'recordForm.foodId': food.id })
  },
  pickMeal(event) {
    this.setData({ 'recordForm.mealType': event.currentTarget.dataset.meal })
  },
  onRecordDateChange(event) {
    this.setData({ 'recordForm.recordDate': event.detail.value })
  },
  async saveRecord() {
    const form = this.data.recordForm
    const quantity = Number(form.quantity)
    if (!this.data.editingId && !form.foodId) return toast('请选择食物')
    if (!quantity || quantity <= 0) return toast('请输入有效食用量')
    this.setData({ saving: true })
    try {
      const payload = {
        quantity,
        mealType: form.mealType,
        recordDate: form.recordDate,
        remark: form.remark
      }
      if (this.data.editingId) await dietApi.update(this.data.editingId, payload)
      else await dietApi.add(Object.assign({ foodId: form.foodId }, payload))
      toast('饮食记录已保存', 'success')
      this.setData({ recordDialog: false, date: form.recordDate })
      await this.loadReport()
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
      content: `确认删除“${row.foodName}”这条饮食记录？`,
      confirmColor: '#b44942',
      success: async result => {
        if (!result.confirm) return
        try {
          await dietApi.remove(row.id)
          toast('已删除', 'success')
          this.loadReport()
        } catch (error) {
          // request 层已提示错误原因。
        }
      }
    })
  },
  openClone(event) {
    this.setData({ cloneDialog: true, cloneSource: event.currentTarget.dataset.row, cloneDate: this.data.date })
  },
  onCloneDateChange(event) {
    this.setData({ cloneDate: event.detail.value })
  },
  async confirmClone() {
    if (!this.data.cloneDate) return toast('请选择目标日期')
    this.setData({ saving: true })
    try {
      await dietApi.clone(this.data.cloneSource.id, this.data.cloneDate)
      toast('已克隆饮食记录', 'success')
      this.setData({ cloneDialog: false })
      await this.loadReport()
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ saving: false })
    }
  },
  async openTemplate() {
    this.setData({ saving: true })
    try {
      const templates = (await dietApi.foods({ templates: true })) || []
      this.setData({
        templates,
        templateNames: templates.map(item => `${item.name} · ${item.calories} 千卡`),
        templateIndex: 0,
        templateMealType: '午餐',
        templateDate: this.data.date,
        templateDialog: true
      })
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ saving: false })
    }
  },
  onTemplateChange(event) {
    this.setData({ templateIndex: Number(event.detail.value) })
  },
  onTemplateMealChange(event) {
    this.setData({ templateMealType: event.currentTarget.dataset.meal })
  },
  onTemplateDateChange(event) {
    this.setData({ templateDate: event.detail.value })
  },
  async applyTemplate() {
    const template = this.data.templates[this.data.templateIndex]
    if (!template) return toast('请选择套餐模板')
    this.setData({ saving: true })
    try {
      await dietApi.applyTemplate(template.id, this.data.templateMealType, this.data.templateDate)
      toast('套餐已录入', 'success')
      this.setData({ templateDialog: false, date: this.data.templateDate })
      await this.loadReport()
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ saving: false })
    }
  }
})
