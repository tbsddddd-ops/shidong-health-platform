<template>
  <div class="admin-users-page">
    <page-intro title="用户管理" description="查看平台用户健康档案，并根据账号状态启用或停用账号。">
      <template #actions>
        <div class="search-box">
          <gooey-input v-model="keyword" trigger-label="搜索" placeholder="搜索用户名或昵称" :disabled="loading" @search="search" />
        </div>
      </template>
    </page-intro>

    <data-table-panel title="账号列表" :caption="'共 ' + total + ' 个账号'" :data="users" :loading="loading" stripe empty-text="未找到用户">
        <el-table-column label="用户" min-width="160"><template slot-scope="scope"><div class="user-cell"><span>{{ (scope.row.nickname || scope.row.username).slice(0,1) }}</span><div><b>{{ scope.row.nickname }}</b><small>{{ scope.row.username }}</small></div></div></template></el-table-column>
        <el-table-column prop="role" label="角色" width="100"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.role === 'ADMIN' ? 'warning' : 'info'">{{ scope.row.role === 'ADMIN' ? '管理员' : '普通用户' }}</el-tag></template></el-table-column>
        <el-table-column prop="gender" label="性别" width="75" />
        <el-table-column prop="age" label="年龄" width="70" />
        <el-table-column label="身体数据" min-width="180"><template slot-scope="scope">{{ scope.row.height || 0 }} 厘米 · {{ scope.row.weight || 0 }} 千克 · {{ bodyFatLabel(scope.row.bodyFat) }}</template></el-table-column>
        <el-table-column prop="fitnessGoal" label="健身目标" width="95" />
        <el-table-column label="注册时间" width="160"><template slot-scope="scope">{{ formatTime(scope.row.createdAt) }}</template></el-table-column>
        <el-table-column label="账号状态" width="125"><template slot-scope="scope"><el-switch v-model="scope.row.status" :aria-label="'切换 ' + (scope.row.nickname || scope.row.username) + ' 的账号状态'" :active-value="1" :inactive-value="0" :disabled="scope.row.id === 1" active-text="启用" inactive-text="停用" @change="changeStatus(scope.row)" /></template></el-table-column>
    </data-table-panel>
    <div v-if="total > 0" class="pager">
      <span>第 {{ page }} / {{ pages || 1 }} 页</span>
      <el-pagination :current-page="page" :page-size="pageSize" :total="total" layout="prev, pager, next" background @current-change="changePage" />
    </div>
  </div>
</template>

<script>
import { adminApi } from '@/api/modules'
import DataTablePanel from '@/components/DataTablePanel.vue'
import GooeyInput from '@/components/GooeyInput.vue'
import { formatDateTime, bodyFatLabel } from '@/utils/format'

export default {
  name: 'AdminUsersView',
  components: { DataTablePanel, GooeyInput },
  data() { return { loading: false, keyword: '', users: [], page: 1, pageSize: 20, total: 0, pages: 0 } },
  created() { this.load() },
  methods: {
    search() { this.page = 1; this.load() },
    async load() {
      this.loading = true
      try {
        const result = await adminApi.users(this.keyword.trim() || undefined, this.page, this.pageSize)
        this.users = result.records || []
        this.total = Number(result.total || 0)
        this.page = Number(result.page || 1)
        this.pages = Number(result.pages || 0)
      } finally { this.loading = false }
    },
    changePage(next) { this.page = next; this.load() },
    async changeStatus(row) {
      const target = row.status
      try {
        await adminApi.setStatus(row.id, target)
        this.$message.success(target === 1 ? '账号已启用' : '账号已停用')
      } catch (e) {
        row.status = target === 1 ? 0 : 1
      }
    },
    formatTime: formatDateTime,
    bodyFatLabel
  }
}
</script>

<style scoped>
.search-box { width: 100%; min-width: 0; }
.panel-heading { margin-bottom: 14px; }
.panel-caption { color: var(--muted); font-size: 13px; }
.pager { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-top: 14px; color: var(--muted); font-size: 13px; }
.user-cell { display: flex; align-items: center; gap: 10px; }
.user-cell > span { display: grid; place-items: center; width: 34px; height: 34px; border-radius: var(--radius-sm); color: #ffffff; background-color: var(--accent); background-image: var(--accent-grad); font-weight: 800; }
.user-cell b, .user-cell small { display: block; }
.user-cell b { color: var(--black); }
.user-cell small { color: var(--muted); margin-top: 2px; font-size: 12px; }
</style>
