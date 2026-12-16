import { dietApi } from '../../api/index'
import { today } from '../../utils/format'
import { toast } from '../../utils/request'

/**
 * 识图不可用或识别结果未入库时的降级录入面板：
 * 从食物库搜索并填写克数，写入结果与手工录入同源（营养值由服务端按字典核算）。
 */
Component({
  properties: {
    visible: { type: Boolean, value: false },
    mealType: { type: String, value: '午餐' }
  },
  data: {
    keyword: '',
    foods: [],
    searching: false,
    selected: null,
    grams: '',
    saving: false
  },
  observers: {
    visible(value) {
      if (!value) return
      this.setData({ keyword: '', foods: [], selected: null, grams: '', saving: false })
      this.search()
    }
  },
  methods: {
    onKeyword(event) {
      this.setData({ keyword: event.detail.value })
    },
    onGrams(event) {
      this.setData({ grams: event.detail.value })
    },
    async search() {
      if (this.data.searching) return
      this.setData({ searching: true })
      try {
        const keyword = String(this.data.keyword || '').trim()
        const foods = await dietApi.foods({ keyword: keyword || undefined, templates: false, limit: 20 })
        this.setData({
          foods: (foods || []).map(food => ({
            id: food.id,
            name: food.name,
            category: food.category || '未分类',
            energyText: `${Number(food.calories || 0).toFixed(0)} 千卡/100${food.unit || '克'}`
          }))
        })
      } catch (error) {
        // request 层已提示失败原因。
      } finally {
        this.setData({ searching: false })
      }
    },
    pick(event) {
      const id = Number(event.currentTarget.dataset.id)
      const food = this.data.foods.find(item => item.id === id)
      if (!food) return
      this.setData({ selected: food, grams: this.data.grams || '100' })
    },
    close() {
      this.triggerEvent('close')
    },
    async save() {
      const food = this.data.selected
      const grams = Number(this.data.grams)
      if (!food) return toast('请先选择食物')
      if (!grams || grams <= 0) return toast('请输入大于 0 的克数')
      if (this.data.saving) return
      this.setData({ saving: true })
      try {
        const record = await dietApi.add({
          foodId: food.id,
          quantity: grams,
          mealType: this.data.mealType,
          recordDate: today(),
          remark: '手动挑选补录'
        })
        toast('已写入饮食记录', 'success')
        this.triggerEvent('saved', { record, mealType: this.data.mealType })
      } catch (error) {
        // request 层已提示失败原因。
      } finally {
        this.setData({ saving: false })
      }
    }
  }
})
