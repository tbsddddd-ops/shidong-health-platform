import axios from 'axios'
import Message from 'element-ui/lib/message'

const http = axios.create({ baseURL: '/api', timeout: 15000 })

http.interceptors.request.use(config => {
  const token = localStorage.getItem('health_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  response => {
    const body = response.data
    if (body && body.code === 0) return body.data
    const message = body && body.message ? body.message : '请求失败'
    Message.error(message)
    return Promise.reject(new Error(message))
  },
  error => {
    const status = error.response && error.response.status
    const message = error.response && error.response.data && error.response.data.message
      ? error.response.data.message : '网络请求失败'
    if (status === 401) {
      localStorage.removeItem('health_token')
      localStorage.removeItem('health_user')
      if (location.hash !== '#/login') location.hash = '#/login'
    }
    Message.error(message)
    return Promise.reject(error)
  }
)

export default http

