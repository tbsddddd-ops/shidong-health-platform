<template>
  <section class="panel" v-loading="loading">
    <div v-if="title" class="panel-heading">
      <div>
        <h2 class="panel-title">{{ title }}</h2>
        <span v-if="caption" class="panel-caption">{{ caption }}</span>
      </div>
      <slot name="actions" />
    </div>
    <el-table :data="data" :stripe="stripe" :empty-text="emptyText">
      <slot />
    </el-table>
  </section>
</template>

<script>
export default {
  name: 'DataTablePanel',
  props: {
    title: { type: String, default: '' },
    caption: { type: String, default: '' },
    data: { type: Array, default: () => [] },
    loading: { type: Boolean, default: false },
    stripe: { type: Boolean, default: false },
    emptyText: { type: String, default: '' }
  }
}
</script>

<style scoped>
.panel-heading { margin-bottom: 14px; }
.panel-caption { color: var(--muted); font-size: 12px; }
</style>
