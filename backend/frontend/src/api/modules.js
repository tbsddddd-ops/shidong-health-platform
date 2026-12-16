import http from './http'

export const authApi = {
  login: data => http.post('/user/auth/login', data)
}

export const adminApi = {
  users: (keyword, page, pageSize) => http.get('/user/admin/users', { params: { keyword, page, pageSize } }),
  setStatus: (id, status) => http.put(`/user/admin/users/${id}/status`, { status }),
  posts: (status, page, pageSize) => http.get('/user/admin/posts', { params: { status, page, pageSize } }),
  audit: (id, status, remark) => http.put(`/user/admin/posts/${id}/audit`, { status, remark }),
  reports: status => http.get('/user/admin/community/reports', { params: { status } }),
  handleReport: (id, status) => http.put(`/user/admin/community/reports/${id}`, { status })
}
