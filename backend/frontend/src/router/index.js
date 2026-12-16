import Vue from 'vue'
import Router from 'vue-router'

Vue.use(Router)

const router = new Router({
  mode: 'hash',
  routes: [
    { path: '/login', component: () => import('@/views/LoginForm.vue') },
    {
      path: '/',
      component: () => import('@/layout/AppLayout.vue'),
      redirect: '/admin/users',
      children: [
        { path: 'admin/users', component: () => import('@/views/AdminUsers.vue'), meta: { title: '用户管理', admin: true } },
        { path: 'admin/posts', component: () => import('@/views/AdminPosts.vue'), meta: { title: '内容审核', admin: true } }
      ]
    },
    { path: '*', redirect: '/admin/users' }
  ]
})

router.beforeEach((to, from, next) => {
  if (to.path === '/login') return next()
  const token = localStorage.getItem('health_token')
  const user = JSON.parse(localStorage.getItem('health_user') || 'null')
  if (!token || !user || user.role !== 'ADMIN') return next('/login')
  next()
})

export default router
