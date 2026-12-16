import { http } from '../utils/request'

export const authApi = {
  login: data => http.post('/api/user/auth/login', data, null, { noAuthRedirect: true }),
  register: data => http.post('/api/user/auth/register', data, null, { noAuthRedirect: true }),
  wechat: data => http.post('/api/user/auth/wechat', data, null, { noAuthRedirect: true }),
  sendResetCode: data => http.post('/api/user/auth/email/code', data, null, { noAuthRedirect: true }),
  resetPassword: data => http.post('/api/user/auth/password/reset', data, null, { noAuthRedirect: true })
}

export const userApi = {
  me: () => http.get('/api/user/me'),
  update: data => http.put('/api/user/me', data),
  sendBindEmailCode: data => http.post('/api/user/me/email/code', data),
  bindEmail: data => http.put('/api/user/me/email', data),
  bindWechat: data => http.post('/api/user/me/wechat', data),
  removeAccount: () => http.remove('/api/user/me'),
  dashboard: days => http.get('/api/user/dashboard', { days })
}

export const dietApi = {
  foods: params => http.get('/api/diet/foods', params),
  report: date => http.get('/api/diet/report', { date }),
  add: data => http.post('/api/diet/records', data),
  update: (id, data) => http.put(`/api/diet/records/${id}`, data),
  remove: id => http.remove(`/api/diet/records/${id}`),
  clone: (id, targetDate) => http.post(`/api/diet/records/${id}/clone`, null, { targetDate }),
  applyTemplate: (id, mealType, date) => http.post(`/api/diet/templates/${id}/apply`, null, { mealType, date }),
  // 拍照识图：图片以 base64 提交，服务端识别并写回饮食记录，超时与对话接口一致。
  vision: data => http.post('/api/diet/vision', data, null, { timeout: VISION_TIMEOUT })
}

export const fitnessApi = {
  exercises: keyword => http.get('/api/fitness/exercises', { keyword }),
  plan: () => http.get('/api/fitness/plan'),
  planSuggestion: () => http.get('/api/fitness/plan/suggestion'),
  savePlan: items => http.put('/api/fitness/plan', { items }),
  records: params => http.get('/api/fitness/records', params),
  add: data => http.post('/api/fitness/records', data),
  update: (id, data) => http.put(`/api/fitness/records/${id}`, data),
  remove: id => http.remove(`/api/fitness/records/${id}`),
  adjustment: () => http.get('/api/fitness/adjustment'),
  summary: params => http.get('/api/fitness/summary', params)
}

// 生成层接入大语言模型时，方案与解释要等模型返回，这两个接口单独放宽超时。
// 服务端模型调用有单次超时与本地规则回退；限制小程序等待时间，避免发送按钮长时间无反馈。
const LLM_TIMEOUT = 30000
const VISION_TIMEOUT = 60000

export const recommendationApi = {
  recovery: days => http.get('/api/recommendation/recovery', { days }),
  chat: payload => http.post('/api/recommendation/chat', payload, null, { timeout: LLM_TIMEOUT })
}

export const communityApi = {
  posts: () => http.get('/api/user/community/posts'),
  create: content => http.post('/api/user/community/posts', { content }),
  comment: (id, content) => http.post(`/api/user/community/posts/${id}/comments`, { content }),
  remove: id => http.remove(`/api/user/community/posts/${id}`),
  report: (id, reason) => http.post(`/api/user/community/posts/${id}/reports`, { reason })
}
