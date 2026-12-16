import { communityApi } from '../../api/index'
import { formatDateTime } from '../../utils/format'
import { toast } from '../../utils/request'

function statusText(status) {
  if (status === 'APPROVED') return '已通过'
  if (status === 'REJECTED') return '未通过'
  return '待审核'
}

function statusClass(status) {
  if (status === 'APPROVED') return 'tag-success'
  if (status === 'REJECTED') return 'tag-warn'
  return 'tag-accent'
}

function postView(post) {
  return Object.assign({}, post, {
    statusText: statusText(post.status),
    statusClass: statusClass(post.status),
    createdAtText: formatDateTime(post.createdAt, ''),
    avatarText: String(post.nickname || '用').slice(0, 1),
    comments: (post.comments || []).map(comment => Object.assign({}, comment, {
      createdAtText: formatDateTime(comment.createdAt, ''),
      avatarText: String(comment.nickname || '用').slice(0, 1)
    }))
  })
}

Page({
  goRecommendation() { wx.navigateTo({ url: '/pages/recommendation/recommendation' }) },
  data: {
    loading: false,
    loadError: '',
    saving: false,
    content: '',
    posts: [],
    commentDialog: false,
    selectedPost: null,
    commentContent: '',
    fabCompact: false
  },
  onShow() {
    if (!getApp().ensureSession()) return
    this.load()
  },
  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },
  onHide() {
    if (this.__fabTimer) clearTimeout(this.__fabTimer)
    this.__fabTimer = null
    if (this.data.fabCompact) this.setData({ fabCompact: false })
  },
  // 滚动时把 AI 悬浮球缩成小尺寸，避免挡住动态卡片的操作区；停下后恢复。
  onPageScroll(event) {
    const compact = Number((event && event.scrollTop) || 0) > 16
    if (compact !== this.data.fabCompact) this.setData({ fabCompact: compact })
    if (this.__fabTimer) clearTimeout(this.__fabTimer)
    this.__fabTimer = null
    if (compact) this.__fabTimer = setTimeout(() => { if (this.data.fabCompact) this.setData({ fabCompact: false }) }, 700)
  },
  async load() {
    this.setData({ loading: true, loadError: '' })
    try {
      const posts = await communityApi.posts()
      this.setData({ posts: (posts || []).map(postView) })
    } catch (error) {
      this.setData({ loadError: (error && error.message) || '社区动态加载失败' })
    } finally {
      this.setData({ loading: false })
    }
  },
  onContentInput(event) {
    this.setData({ content: event.detail.value })
  },
  async publish() {
    const content = String(this.data.content || '').trim()
    if (!content) return toast('请输入动态内容')
    if (content.length > 1000) return toast('动态内容不能超过1000字')
    this.setData({ saving: true })
    try {
      await communityApi.create(content)
      this.setData({ content: '' })
      toast('已提交审核', 'success')
      await this.load()
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ saving: false })
    }
  },
  openComments(event) {
    const post = event.currentTarget.dataset.post
    if (!post || post.status !== 'APPROVED') return toast('动态通过审核后才能评论')
    this.setData({ commentDialog: true, selectedPost: post, commentContent: '' })
  },
  closeComments() {
    if (this.data.saving) return
    this.setData({ commentDialog: false, selectedPost: null, commentContent: '' })
  },
  onCommentInput(event) {
    this.setData({ commentContent: event.detail.value })
  },
  async submitComment() {
    const content = String(this.data.commentContent || '').trim()
    if (!content) return toast('请输入评论')
    this.setData({ saving: true })
    try {
      await communityApi.comment(this.data.selectedPost.id, content)
      toast('评论成功', 'success')
      await this.load()
      const selected = this.data.posts.find(item => item.id === this.data.selectedPost.id)
      this.setData({ selectedPost: selected || this.data.selectedPost, commentContent: '' })
    } catch (error) {
      // request 层已提示错误原因。
    } finally {
      this.setData({ saving: false })
    }
  },
  removePost(event) {
    const post = event.currentTarget.dataset.post
    wx.showModal({
      title: '删除动态',
      content: '确认删除这条动态？删除后不可恢复。',
      confirmColor: '#d93632',
      success: async result => {
        if (!result.confirm) return
        try {
          await communityApi.remove(post.id)
          toast('已删除', 'success')
          this.load()
        } catch (error) {
          // request 层已提示错误原因。
        }
      }
    })
  },
  reportPost(event) {
    const post = event.currentTarget.dataset.post
    wx.showModal({
      title: '举报动态',
      editable: true,
      placeholderText: '请填写举报原因',
      confirmText: '提交举报',
      confirmColor: '#FFB466',
      success: async result => {
        if (!result.confirm) return
        const reason = String(result.content || '').trim()
        if (!reason) return toast('请填写举报原因')
        try {
          await communityApi.report(post.id, reason)
          toast('举报已提交', 'success')
        } catch (error) {
          // request 层已提示错误原因。
        }
      }
    })
  }
})
