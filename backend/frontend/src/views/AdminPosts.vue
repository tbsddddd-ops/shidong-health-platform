<template>
  <div class="admin-posts-page">
    <page-intro title="内容审核" description="审核社区动态并记录审核意见，未通过的动态不会公开展示。">
      <template #actions>
        <el-radio-group v-model="status" aria-label="审核状态" size="small" @change="search">
          <el-radio-button label="">全部</el-radio-button>
          <el-radio-button label="PENDING">待审核</el-radio-button>
          <el-radio-button label="APPROVED">已通过</el-radio-button>
          <el-radio-button label="REJECTED">未通过</el-radio-button>
        </el-radio-group>
      </template>
    </page-intro>

    <data-table-panel title="社区动态" :caption="'共 ' + total + ' 条'" :data="posts" :loading="loading" stripe empty-text="当前筛选条件下暂无动态">
      <el-table-column prop="id" label="编号" width="72" />
      <el-table-column label="发布用户" min-width="130">
        <template slot-scope="scope"><b>{{ scope.row.nickname }}</b><div class="sub-text">用户编号：{{ scope.row.userId }}</div></template>
      </el-table-column>
      <el-table-column prop="content" label="动态内容" min-width="300" show-overflow-tooltip />
      <el-table-column label="评论数" width="80"><template slot-scope="scope">{{ (scope.row.comments || []).length }}</template></el-table-column>
      <el-table-column label="状态" width="96">
        <template slot-scope="scope"><el-tag size="mini" :type="statusType(scope.row.status)">{{ statusText(scope.row.status) }}</el-tag></template>
      </el-table-column>
      <el-table-column prop="auditRemark" label="审核备注" min-width="140" show-overflow-tooltip />
      <el-table-column label="提交时间" width="160"><template slot-scope="scope">{{ formatTime(scope.row.createdAt) }}</template></el-table-column>
      <el-table-column label="操作" width="105" fixed="right">
        <template slot-scope="scope"><el-button type="text" :disabled="scope.row.status !== 'PENDING'" @click="openAudit(scope.row)">审核</el-button></template>
      </el-table-column>
    </data-table-panel>
    <div v-if="total > 0" class="pager">
      <span>第 {{ page }} / {{ pages || 1 }} 页</span>
      <el-pagination :current-page="page" :page-size="pageSize" :total="total" layout="prev, pager, next" background @current-change="changePage" />
    </div>

    <data-table-panel title="用户举报" caption="社区举报队列" :data="reports" :loading="loading" stripe empty-text="暂无待处理举报">
      <el-table-column prop="id" label="编号" width="72" />
      <el-table-column prop="postId" label="动态编号" width="92" />
      <el-table-column prop="reason" label="举报原因" min-width="220" show-overflow-tooltip />
      <el-table-column prop="status" label="状态" width="100" />
      <el-table-column label="处理" width="150">
        <template slot-scope="scope"><el-button v-if="scope.row.status === 'OPEN'" type="text" @click="handleReport(scope.row, 'RESOLVED')">已处理</el-button><el-button v-if="scope.row.status === 'OPEN'" type="text" @click="handleReport(scope.row, 'REJECTED')">驳回</el-button></template>
      </el-table-column>
    </data-table-panel>

    <el-dialog title="动态内容审核" :visible.sync="auditDialog" width="min(540px, 92vw)">
      <div class="audit-preview"><b>{{ auditForm.nickname }}</b><p>{{ auditForm.content }}</p></div>
      <el-form label-position="top">
        <el-form-item label="审核结果">
          <el-radio-group v-model="auditForm.status"><el-radio label="APPROVED">通过</el-radio><el-radio label="REJECTED">拒绝</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="审核备注"><el-input v-model="auditForm.remark" type="textarea" :rows="3" maxlength="255" show-word-limit placeholder="拒绝时建议填写原因" /></el-form-item>
      </el-form>
      <span slot="footer"><el-button @click="auditDialog=false">取消</el-button><el-button type="primary" :loading="saving" @click="submitAudit">提交审核</el-button></span>
    </el-dialog>
  </div>
</template>

<script>
import { adminApi } from '@/api/modules'
import DataTablePanel from '@/components/DataTablePanel.vue'
import { formatDateTime } from '@/utils/format'

export default {
  name: 'AdminPostsView',
  components: { DataTablePanel },
  data() {
    return {
      loading: false,
      saving: false,
      status: 'PENDING',
      posts: [],
      reports: [],
      page: 1,
      pageSize: 20,
      total: 0,
      pages: 0,
      auditDialog: false,
      auditForm: { id: null, nickname: '', content: '', status: 'APPROVED', remark: '' }
    }
  },
  created() { this.load() },
  methods: {
    search() { this.page = 1; this.load() },
    async load() {
      this.loading = true
      try {
        const [result, reports] = await Promise.all([
          adminApi.posts(this.status || undefined, this.page, this.pageSize),
          adminApi.reports('OPEN')
        ])
        this.posts = result.records || []
        this.reports = Array.isArray(reports) ? reports : []
        this.total = Number(result.total || 0)
        this.page = Number(result.page || 1)
        this.pages = Number(result.pages || 0)
      } finally { this.loading = false }
    },
    async handleReport(row, status) {
      await adminApi.handleReport(row.id, status)
      this.$message.success('举报状态已更新')
      await this.load()
    },
    changePage(next) { this.page = next; this.load() },
    openAudit(row) {
      this.auditForm = { id: row.id, nickname: row.nickname, content: row.content, status: 'APPROVED', remark: '' }
      this.auditDialog = true
    },
    async submitAudit() {
      this.saving = true
      try {
        await adminApi.audit(this.auditForm.id, this.auditForm.status, this.auditForm.remark)
        this.$message.success('审核完成')
        this.auditDialog = false
        await this.load()
      } finally { this.saving = false }
    },
    statusText(value) {
      return value === 'APPROVED' ? '已通过' : value === 'REJECTED' ? '未通过' : '待审核'
    },
    statusType(value) {
      return value === 'APPROVED' ? 'success' : value === 'REJECTED' ? 'danger' : 'warning'
    },
    formatTime: formatDateTime
  }
}
</script>

<style scoped>
.sub-text { margin-top: 3px; color: var(--muted); font-size: 12px; }
.pager { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-top: 14px; color: var(--muted); font-size: 13px; }
.audit-preview { margin-bottom: 16px; padding: 14px; border: 1px solid var(--line); border-radius: 12px; background: var(--surface-soft); }
.audit-preview p { margin: 8px 0 0; line-height: 1.7; white-space: pre-wrap; }
</style>
