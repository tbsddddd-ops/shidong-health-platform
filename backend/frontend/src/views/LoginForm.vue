<template>
  <div class="admin-login">
    <main class="login-shell">
      <header class="login-brand">
        <img src="/brand-mark.svg" alt="" width="34" height="34" />
        <div class="login-brand-copy">
          <strong>食动管理</strong>
          <small>健康饮食管理与健身平台 · PC 管理后台</small>
        </div>
      </header>

      <section class="login-card">
        <span class="section-kicker">管理员登录</span>
        <h1 class="login-title">进入管理后台</h1>
        <p class="login-note">本后台面向管理员，只承载用户账号管理；饮食记录、健身打卡与 AI 菜谱推荐在微信小程序用户端完成。</p>

        <el-form class="login-form" label-position="top" :model="form" @submit.native.prevent="submit">
          <el-form-item class="login-field" label="用户名">
            <el-input v-model="form.username" aria-label="用户名" prefix-icon="el-icon-user" placeholder="请输入管理员用户名" />
          </el-form-item>
          <el-form-item class="login-field" label="密码">
            <el-input v-model="form.password" aria-label="密码" prefix-icon="el-icon-lock" show-password placeholder="请输入密码" @keyup.enter.native="submit" />
          </el-form-item>
          <el-button class="login-submit" type="primary" :style="magneticStyle" :loading="loading" @mousemove.native="moveLoginButton" @mouseleave.native="resetLoginButton" @click="submit">登录管理后台</el-button>
        </el-form>

        <p class="login-foot">用户端请使用微信小程序登录。</p>
      </section>
    </main>
  </div>
</template>

<script>
import { authApi } from '@/api/modules'

export default {
  name: 'AdminLoginView',
  data() {
    return {
      loading: false,
      form: { username: '', password: '' },
      magneticOffset: { x: 0, y: 0 }
    }
  },
  created() {
    const token = localStorage.getItem('health_token')
    const user = JSON.parse(localStorage.getItem('health_user') || 'null')
    if (token && user && user.role === 'ADMIN') this.$router.replace('/admin/users')
  },
  computed: {
    magneticStyle() {
      return { transform: `translate3d(${this.magneticOffset.x}px, ${this.magneticOffset.y}px, 0)` }
    }
  },
  methods: {
    moveLoginButton(event) {
      const bounds = event.currentTarget.getBoundingClientRect()
      const x = (event.clientX - bounds.left - bounds.width / 2) * 0.12
      const y = (event.clientY - bounds.top - bounds.height / 2) * 0.12
      this.magneticOffset = { x: Math.max(-6, Math.min(6, x)), y: Math.max(-6, Math.min(6, y)) }
    },
    resetLoginButton() {
      this.magneticOffset = { x: 0, y: 0 }
    },
    async submit() {
      if (!this.form.username || !this.form.password) return this.$message.warning('请输入用户名和密码')
      this.loading = true
      try {
        const data = await authApi.login(this.form)
        if (!data.user || data.user.role !== 'ADMIN') {
          localStorage.removeItem('health_token')
          localStorage.removeItem('health_user')
          return this.$message.error('仅管理员账号可登录 PC 管理后台，用户端请使用微信小程序')
        }
        localStorage.setItem('health_token', data.token)
        localStorage.setItem('health_user', JSON.stringify(data.user))
        this.$message.success('登录成功')
        this.$router.replace('/admin/users')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.admin-login { min-height: 100dvh; padding: 0 24px; background: var(--canvas); }
.login-shell { width: min(520px, 100%); margin: 0 auto; padding: 64px 0 80px; }
.login-brand { display: flex; align-items: center; gap: 12px; margin-bottom: 34px; }
.login-brand img { flex: none; width: 34px; height: 34px; }
.login-brand-copy strong { display: block; color: var(--black); font-family: var(--display); font-size: 19px; font-weight: 800; letter-spacing: -.03em; }
.login-brand-copy small { display: block; margin-top: 3px; color: var(--muted); font-size: 12px; }
.login-card { padding: 34px 32px 30px; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--surface); }
.login-card .section-kicker { color: var(--accent-strong); }
.login-title { margin: 10px 0 10px; color: var(--black); font-family: var(--display); font-size: 30px; font-weight: 780; line-height: 1.15; letter-spacing: -.04em; }
.login-note { margin: 0 0 26px; color: var(--muted); font-size: 14px; line-height: 1.75; }
.login-form { display: flex; flex-direction: column; gap: 12px; }
.login-card :deep(.login-field) { margin-bottom: 0; }
.login-form :deep(.el-form-item__label) { padding: 0 0 8px; color: var(--ink); font-size: 14px; font-weight: 700; line-height: 1.3; }
.login-card :deep(.el-input__inner) { height: 50px; padding-left: 40px; border: 1px solid var(--line); border-radius: var(--radius-sm); color: var(--ink); background: var(--surface); font-size: 14px; }
.login-card :deep(.el-input__inner:hover) { border-color: var(--line-strong); }
.login-card :deep(.el-input__inner:focus) { border-color: var(--black); box-shadow: var(--focus-ring); }
.login-card :deep(.el-input__prefix) { left: 13px; color: var(--muted-soft); font-size: 17px; }
.login-card .login-submit { width: 100%; height: 50px; margin-top: 10px; border-radius: var(--radius-sm); font-size: 15px; font-weight: 700; transition: transform 280ms cubic-bezier(.22, 1, .36, 1); }
.login-foot { margin: 22px 0 0; color: var(--muted-soft); font-size: 12px; text-align: center; }

@media (max-width: 700px) {
  .login-shell { padding: 32px 0 48px; }
  .login-card { padding: 26px 22px 24px; }
  .login-title { font-size: 26px; }
  .login-card :deep(.el-input__inner) { height: 52px; font-size: 16px; }
}
@media (prefers-reduced-motion: reduce) { .login-card .login-submit { transition-duration: 1ms; } }
</style>
