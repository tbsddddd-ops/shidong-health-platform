// 移动端竖屏适配：统一断点与弹窗宽度换算，避免各页面各自硬编码。
export const MOBILE_BREAKPOINT = 700

export function isNarrowViewport(width) {
  return Number(width) <= MOBILE_BREAKPOINT
}

// 窄屏把固定像素宽度压到视口比例内，宽屏保持原有设计宽度。
export function resolveDialogWidth(width, narrow, ratio = 0.92) {
  const parsed = Number.parseInt(width, 10)
  const base = Number.isFinite(parsed) && parsed > 0 ? parsed : 520
  return narrow ? `min(${base}px, ${Math.round(ratio * 100)}vw)` : `${base}px`
}

export const mobileAdaptive = {
  data() {
    return { isNarrowScreen: false }
  },
  created() {
    this.syncViewport()
    this.__viewportHandler = () => this.syncViewport()
    window.addEventListener('resize', this.__viewportHandler)
    window.addEventListener('orientationchange', this.__viewportHandler)
  },
  beforeDestroy() {
    window.removeEventListener('resize', this.__viewportHandler)
    window.removeEventListener('orientationchange', this.__viewportHandler)
  },
  methods: {
    syncViewport() {
      this.isNarrowScreen = isNarrowViewport(window.innerWidth)
    },
    dialogWidth(width, ratio) {
      return resolveDialogWidth(width, this.isNarrowScreen, ratio)
    }
  }
}
