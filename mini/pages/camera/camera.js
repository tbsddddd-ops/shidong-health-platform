import { MEALS } from '../../utils/dict'
import { toast } from '../../utils/request'

const HELP_TEXT = '把餐盘放平、让食物填满辅助框，光线充足时识别更准。画面里有多种食物时可以一次拍下，识别结果会直接写入所选餐次的饮食记录。'

function guessMealType() {
  const hour = new Date().getHours()
  if (hour < 10) return '早餐'
  if (hour < 15) return '午餐'
  if (hour < 20) return '晚餐'
  return '加餐'
}

function compressImage(src) {
  return new Promise((resolve, reject) => {
    wx.compressImage({
      src,
      quality: 60,
      compressedWidth: 1080,
      success: res => resolve(res.tempFilePath || src),
      fail: () => reject(new Error('照片压缩失败'))
    })
  })
}

function readBase64(filePath) {
  return new Promise((resolve, reject) => {
    wx.getFileSystemManager().readFile({
      filePath,
      encoding: 'base64',
      success: res => resolve(res.data),
      fail: () => reject(new Error('读取照片失败'))
    })
  })
}

Page({
  data: {
    meals: MEALS,
    mealType: '午餐',
    helpText: HELP_TEXT,
    helpOpen: false,
    processing: false,
    statusBarHeight: 20,
    menuRightGap: 14,
    cameraError: ''
  },
  onLoad() {
    const info = wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync()
    const menu = wx.getMenuButtonBoundingClientRect ? wx.getMenuButtonBoundingClientRect() : null
    this.setData({
      mealType: guessMealType(),
      statusBarHeight: (info && info.statusBarHeight) || 20,
      menuRightGap: menu && menu.left
        ? Math.max(14, ((info && info.windowWidth) || 375) - menu.left + 8)
        : 14
    })
  },
  pickMeal(event) {
    this.setData({ mealType: event.currentTarget.dataset.meal })
  },
  toggleHelp() {
    this.setData({ helpOpen: !this.data.helpOpen })
  },
  goBack() {
    wx.navigateBack()
  },
  onCameraError() {
    this.setData({ cameraError: '无法打开摄像头：请在微信「设置 → 授权管理」中允许使用摄像头后重进本页。' })
  },
  /** 拍照后压缩为 base64，回传给对话页发起识图；照片本身不落库。 */
  async takePhoto() {
    if (this.data.processing) return
    this.setData({ processing: true })
    try {
      const path = await new Promise((resolve, reject) => {
        wx.createCameraContext().takePhoto({
          quality: 'high',
          success: res => resolve(res.tempImagePath),
          fail: () => reject(new Error('拍照失败，请重试'))
        })
      })
      const compressed = await compressImage(path)
      const base64 = await readBase64(compressed)
      const pages = getCurrentPages()
      const chat = pages[pages.length - 2]
      if (chat && typeof chat.receivePhoto === 'function') {
        chat.receivePhoto({ path: compressed, base64, mealType: this.data.mealType })
      }
      wx.navigateBack()
    } catch (error) {
      toast(error && error.message ? error.message : '拍照失败，请重试')
    } finally {
      this.setData({ processing: false })
    }
  }
})
