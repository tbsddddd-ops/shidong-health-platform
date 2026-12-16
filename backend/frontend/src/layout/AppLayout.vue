<template>
  <div class="console-shell">
    <a class="skip-link" href="#main-content">跳转到主要内容</a>

    <aside class="console-rail">
      <div class="brand-lockup">
        <img src="/brand-mark.svg" alt="" width="34" height="34" />
        <div class="brand-copy">
          <strong>食动管理</strong>
          <small>健康饮食管理与健身平台</small>
        </div>
      </div>

      <nav class="rail-nav" aria-label="后台管理导航">
        <span class="rail-kicker">平台管理</span>
        <ul>
          <li>
            <a class="rail-link" :class="{ active: isUsersRoute }" href="#/admin/users" :aria-current="isUsersRoute ? 'page' : null">
              <i class="el-icon-user-solid" aria-hidden="true"></i>
              <span>用户管理</span>
            </a>
          </li>
          <li>
            <a class="rail-link" :class="{ active: isPostsRoute }" href="#/admin/posts" :aria-current="isPostsRoute ? 'page' : null">
              <i class="el-icon-chat-dot-square" aria-hidden="true"></i>
              <span>内容审核</span>
            </a>
          </li>
        </ul>
      </nav>

      <p class="rail-note">本端承载用户账号与社区内容管理，饮食、健身和 AI 菜谱推荐由微信小程序用户端提供。</p>
    </aside>

    <section class="workspace">
      <liquid-glass class="topbar-glass" :radius="18" :bevel-depth="12" :scale="36" :tint="0.55">
        <header class="topbar">
          <div class="top-heading">
            <span class="top-kicker">PC 管理后台</span>
            <h1>{{ pageTitle }}</h1>
          </div>
          <div class="top-status"><i></i><span>数据实时同步</span></div>
          <el-dropdown @command="handleCommand">
            <span class="account">
              <el-avatar :size="34" icon="el-icon-user-solid"></el-avatar>
              <span class="account-copy"><b>{{ user.nickname || user.username }}</b><small>{{ isAdmin ? '管理员' : '普通用户' }}</small></span>
              <i class="el-icon-arrow-down" aria-hidden="true"></i>
            </span>
            <el-dropdown-menu slot="dropdown">
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </el-dropdown>
        </header>
      </liquid-glass>

      <main id="main-content" class="content" tabindex="-1"><router-view /></main>
    </section>
  </div>
</template>

<script>
import LiquidGlass from '@/components/LiquidGlass.vue'

export default {
  name: 'AppLayout',
  components: { LiquidGlass },
  data() {
    return { user: JSON.parse(localStorage.getItem('health_user') || '{}') }
  },
  created() {
    document.body.classList.add('authenticated-ui')
  },
  beforeDestroy() {
    document.body.classList.remove('authenticated-ui')
  },
  computed: {
    isAdmin() { return this.user.role === 'ADMIN' },
    isUsersRoute() { return this.$route.path === '/admin/users' },
    isPostsRoute() { return this.$route.path === '/admin/posts' },
    pageTitle() { return (this.$route.meta && this.$route.meta.title) || '后台管理' }
  },
  methods: {
    handleCommand(command) {
      if (command !== 'logout') return
      localStorage.removeItem('health_token')
      localStorage.removeItem('health_user')
      this.$router.replace('/login')
    }
  }
}
</script>

<style scoped>
.console-shell { display: flex; min-height: 100dvh; background: var(--canvas); }
.console-rail {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  flex-direction: column;
  gap: 26px;
  flex: 0 0 250px;
  width: 250px;
  height: 100dvh;
  padding: 26px 20px;
  border-right: 1px solid var(--line);
  background: var(--surface);
}
.brand-lockup { display: flex; align-items: center; gap: 11px; }
.brand-lockup img { flex: none; width: 34px; height: 34px; }
.brand-copy strong { display: block; color: var(--black); font-family: var(--display); font-size: 18px; font-weight: 780; letter-spacing: -.03em; }
.brand-copy small { display: block; margin-top: 3px; color: var(--muted); font-size: 11px; line-height: 1.4; }
.rail-nav { display: flex; flex-direction: column; gap: 10px; }
.rail-kicker { color: var(--muted-soft); font-size: 11px; font-weight: 800; letter-spacing: .14em; }
.rail-nav ul { display: flex; flex-direction: column; gap: 6px; margin: 0; padding: 0; list-style: none; }
.rail-link {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 46px;
  padding: 0 14px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  color: var(--text);
  font-size: 15px;
  font-weight: 650;
  text-decoration: none;
  transition: background-color .18s ease, color .18s ease, border-color .18s ease;
}
.rail-link:hover { color: var(--black); border-color: var(--line); background: var(--surface-soft); }
.rail-link:focus-visible { outline: 2px solid var(--black); outline-offset: 2px; }
.rail-link.active { color: #ffffff; background: var(--black); border-color: var(--black); }
.rail-note { margin: auto 0 0; padding-top: 16px; border-top: 1px solid var(--line); color: var(--muted-soft); font-size: 12px; line-height: 1.66; }

.workspace { display: flex; flex-direction: column; flex: 1 1 auto; min-width: 0; }
.topbar-glass {
  position: sticky;
  top: 10px;
  z-index: 15;
  margin: 10px clamp(18px, 2.5vw, 36px) 0;
  border-radius: 18px;
}
.topbar {
  display: flex;
  align-items: center;
  gap: 16px;
  min-height: 68px;
  padding: 10px 18px;
  background: transparent;
}
.top-heading { margin-right: auto; min-width: 0; }
.top-kicker { display: block; color: var(--muted); font-size: 11px; font-weight: 800; letter-spacing: .13em; }
.top-heading h1 { margin: 5px 0 0; color: var(--black); font-family: var(--display); font-size: clamp(20px, 1.9vw, 26px); font-weight: 760; line-height: 1.15; letter-spacing: -.035em; }
.top-status {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 32px;
  padding: 0 11px;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  color: var(--muted);
  background: var(--surface-soft);
  font-size: 12px;
  font-weight: 650;
  white-space: nowrap;
}
.top-status i { width: 6px; height: 6px; border-radius: 50%; background: var(--success); }
.account {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 48px;
  padding: 5px 10px 5px 6px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  color: var(--ink);
  cursor: pointer;
  transition: border-color .16s ease, background-color .16s ease;
}
.account:hover { border-color: var(--line); background: var(--surface-soft); }
.account-copy b, .account-copy small { display: block; }
.account-copy b { max-width: 140px; overflow: hidden; color: var(--black); font-size: 14px; text-overflow: ellipsis; white-space: nowrap; }
.account-copy small { margin-top: 2px; color: var(--muted); font-size: 12px; }
.content { width: 100%; max-width: 1440px; margin: 0 auto; padding: 26px clamp(18px, 2.5vw, 40px) 64px; }

@media (max-width: 960px) {
  .console-shell { flex-direction: column; }
  .console-rail {
    position: static;
    flex: none;
    width: 100%;
    height: auto;
    gap: 16px;
    padding: 18px 16px;
    border-right: none;
    border-bottom: 1px solid var(--line);
  }
  .rail-note { margin-top: 4px; }
  .topbar-glass { top: 8px; margin: 8px 12px 0; }
  .topbar { min-height: 64px; padding-inline: 13px; }
  .top-status, .account-copy { display: none; }
  .content { padding: 18px 14px 48px; }
}
</style>
