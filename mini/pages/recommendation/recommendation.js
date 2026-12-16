import { recommendationApi, dietApi } from '../../api/index'
import { formatNumber, today } from '../../utils/format'
import { MEALS } from '../../utils/dict'
import { getUser, toast } from '../../utils/request'
import { buildReplyBlocks } from '../../utils/chat-format'

const CHAT_PROMPTS = [
  { title: '减脂一天怎么吃', text: '我身高175，体重78公斤，想减脂，口味清淡，忌口虾', badge: '减', featured: true },
  { title: '增肌一天怎么吃', text: '我身高180，体重75公斤，想增肌，喜欢鲜香，不吃香菜', badge: '增', featured: true },
  { title: '维持体重，不吃辣', text: '女，身高162，体重55公斤，想维持，不吃辣', badge: '维', featured: false },
  { title: '换一批菜试试', text: '口味改成咸香，其他不变', badge: '换', featured: false }
]

const QUICK_ACTIONS = [
  { label: '减脂方案', text: '我身高175，体重78公斤，想减脂，口味清淡' },
  { label: '增肌方案', text: '我身高180，体重75公斤，想增肌，喜欢鲜香' },
  { label: '补充忌口', text: '再加一条忌口：花生' },
  { label: '改口味', text: '口味改成清淡，其他不变' }
]

// 语音转文字使用微信同声传译插件（需先在小程序后台添加插件并在 app.json 声明）。
// 未添加插件时 requirePlugin 会抛错，这里降级为不显示麦克风按钮，其余功能不受影响。
let speechManager = null
try {
  speechManager = typeof requirePlugin === 'function'
    ? requirePlugin('WechatSI').getRecordRecognitionManager()
    : null
} catch (error) {
  speechManager = null
}

function sessionTimeText() {
  const now = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${pad(now.getMonth() + 1)}/${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}`
}

Page({
  data: {
    nickname: '健康用户',
    userInitial: '食',
    sessionTime: sessionTimeText(),
    chatPrompts: CHAT_PROMPTS,
    quickActions: QUICK_ACTIONS,
    chatInput: '',
    chatMessages: [],
    chatLoading: false,
    chatSeq: 0,
    scrollInto: '',
    voiceSupported: !!speechManager,
    recording: false,
    voiceBase: '',
    voiceCancelled: false,
    pickerOpen: false,
    pickerMealType: '午餐'
  },
  onLoad() {
    const user = getUser() || {}
    const nickname = user.nickname || user.username || '健康用户'
    this.setData({ nickname, userInitial: nickname.slice(0, 1) })
    this.setupVoice()
  },
  onShow() {
    if (!getApp().ensureSession()) return
  },
  onUnload() {
    if (speechManager && this.data.recording) speechManager.stop()
  },
  /** 注册语音识别回调：识别中间结果与最终结果都写回输入框，发送仍由用户决定。 */
  setupVoice() {
    if (!speechManager) return
    speechManager.onRecognize = res => {
      if (!this.data.recording || this.data.voiceCancelled) return
      this.applyVoiceText((res && res.result) || '')
    }
    speechManager.onStop = res => {
      const cancelled = this.data.voiceCancelled
      this.setData({ recording: false, voiceCancelled: false })
      if (cancelled) {
        this.setData({ chatInput: this.data.voiceBase || '' })
        return
      }
      const text = ((res && res.result) || '').trim()
      if (!text) {
        toast('没有听清，请再说一次')
        return
      }
      this.applyVoiceText(text)
    }
    speechManager.onError = () => {
      this.setData({ recording: false, voiceCancelled: false, chatInput: this.data.voiceBase || '' })
      toast('语音识别失败，可直接输入文字')
    }
  },
  applyVoiceText(text) {
    this.setData({ chatInput: `${this.data.voiceBase || ''}${text}` })
  },
  startVoice() {
    if (!speechManager || this.data.recording) return
    this.setData({ recording: true, voiceCancelled: false, voiceBase: this.data.chatInput || '' })
    speechManager.start({ duration: 60000, lang: 'zh_CN' })
  },
  endVoice() {
    if (!speechManager || !this.data.recording) return
    speechManager.stop()
  },
  cancelVoice() {
    if (!speechManager || !this.data.recording) return
    this.setData({ voiceCancelled: true })
    speechManager.stop()
  },
  onChatInput(event) {
    this.setData({ chatInput: event.detail.value })
  },
  usePrompt(event) {
    if (this.data.chatLoading) return
    this.setData({ chatInput: event.currentTarget.dataset.text })
  },
  async sendChat() {
    const message = String(this.data.chatInput || '').trim()
    if (!message || this.data.chatLoading) return
    this.pushMessage('user', message)
    this.setData({ chatLoading: true })
    try {
      const data = await recommendationApi.chat({ message, applyProfile: true })
      if (String(this.data.chatInput || '').trim() === message) this.setData({ chatInput: '' })
      this.pushMessage('assistant', (data && data.reply) || '已收到你的消息。', this.groupDishes(data && data.recommendations))
    } catch (error) {
      this.pushMessage('assistant', `对话失败：${error && error.message ? error.message : '请稍后重试'}`)
    } finally {
      this.setData({ chatLoading: false })
    }
  },
  /** 相机页拍照后回传临时文件路径与 base64，这里插入图片气泡并调用识图接口。 */
  async receivePhoto(payload) {
    const photo = payload || {}
    const mealType = photo.mealType || '午餐'
    const id = this.pushMessage('user', `拍照记录 · ${mealType}`, null, { image: photo.path || '' })
    this.setData({ chatLoading: true })
    try {
      const data = await dietApi.vision({
        image: photo.base64,
        mediaType: 'image/jpeg',
        mealType,
        recordDate: today()
      })
      this.pushMessage('assistant', '', null, { vision: data, visionMealType: mealType })
    } catch (error) {
      this.pushMessage('assistant', `识图失败：${error && error.message ? error.message : '请稍后重试'}`)
      this.updateMessage(id, { imageUndone: true })
    } finally {
      this.setData({ chatLoading: false })
    }
  },
  pushMessage(role, text, mealGroups, extra) {
    const seq = this.data.chatSeq + 1
    const message = Object.assign({
      id: seq,
      role,
      text: text || '',
      image: '',
      mealGroups: mealGroups || [],
      visionItems: [],
      visionUnmatchedText: '',
      visionNotes: [],
      recordIds: [],
      visionMealType: '',
      manual: false,
      undone: false
    }, extra || {})
    if (message.vision) {
      this.applyVision(message, message.vision)
      delete message.vision
    }
    message.textBlocks = buildReplyBlocks(message.text, message.role)
    const chatMessages = this.data.chatMessages.concat([message])
    this.setData({ chatSeq: seq, chatMessages, scrollInto: `msg-${seq}` })
    return seq
  },
  updateMessage(id, patch) {
    const chatMessages = this.data.chatMessages.map(item => (item.id === id ? Object.assign({}, item, patch) : item))
    this.setData({ chatMessages })
  },
  /** 识图结果展开：食物清单、未入库提示、撤销入口与降级挑菜入口。 */
  applyVision(message, payload) {
    const source = payload || {}
    message.text = source.message || '照片识别完成。'
    message.visionMealType = source.mealType || message.visionMealType
    message.visionItems = (source.items || []).map((item, index) => ({
      key: `vision-${index}`,
      foodName: item.foodName,
      gramsText: formatNumber(item.grams),
      caloriesText: item.calories === null || item.calories === undefined ? '未记录' : formatNumber(item.calories),
      matched: !!item.matched
    }))
    const unmatched = source.unmatched || []
    message.visionUnmatchedText = unmatched.join('、')
    message.recordIds = (source.records || []).map(record => record.id)
    message.manual = !source.available || !message.visionItems.some(item => item.matched)
  },
  async undoVision(event) {
    const id = Number(event.currentTarget.dataset.id)
    const message = this.data.chatMessages.find(item => item.id === id)
    if (!message || !message.recordIds.length) return
    const confirmed = await new Promise(resolve => {
      wx.showModal({
        title: '撤销本次记录',
        content: `将删除本次识图写入「${message.visionMealType || '当天'}」的 ${message.recordIds.length} 条饮食记录。`,
        confirmText: '撤销',
        success: res => resolve(!!res.confirm),
        fail: () => resolve(false)
      })
    })
    if (!confirmed) return
    try {
      for (let index = 0; index < message.recordIds.length; index += 1) {
        await dietApi.remove(message.recordIds[index])
      }
      this.updateMessage(id, { undone: true, recordIds: [] })
      toast('已撤销本次记录', 'success')
    } catch (error) {
      // request 层已提示失败原因。
    }
  },
  openCamera() {
    wx.navigateTo({ url: '/pages/camera/camera' })
  },
  openPicker(event) {
    this.setData({ pickerOpen: true, pickerMealType: (event.currentTarget.dataset.meal) || '午餐' })
  },
  closePicker() {
    this.setData({ pickerOpen: false })
  },
  onPickerSaved() {
    this.setData({ pickerOpen: false })
  },
  /** 助手回复里的菜品按餐次分组，WXML 只做取值与循环。 */
  groupDishes(dishes) {
    const list = dishes || []
    return MEALS.map(mealType => {
      const items = list.filter(item => item.mealType === mealType)
      return {
        mealType,
        caloriesText: formatNumber(items.reduce((sum, item) => sum + Number(item.calories || 0), 0)),
        dishes: items.map((item, index) => ({
          key: `${mealType}-${index}`,
          name: item.dishName || item.foodName || '菜品',
          meta: [item.dishType, item.taste].filter(Boolean).join(' · '),
          caloriesText: formatNumber(item.calories),
          macroText: `蛋白质 ${formatNumber(item.protein)} / 脂肪 ${formatNumber(item.fat)} / 碳水 ${formatNumber(item.carbs)} 克`,
          reason: item.reason || '',
          ingredients: (item.ingredients || []).map((ingredient, ingredientIndex) => ({
            key: `${mealType}-${index}-${ingredientIndex}`,
            text: `${ingredient.foodName} ${formatNumber(ingredient.grams)} 克`
          }))
        }))
      }
    }).filter(group => group.dishes.length > 0)
  }
})
