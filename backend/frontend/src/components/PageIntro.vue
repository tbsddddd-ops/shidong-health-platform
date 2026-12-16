<template>
  <section class="page-intro">
    <div class="page-intro-copy">
      <h1 class="page-title">{{ title }}</h1>
      <p class="page-subtitle">{{ description }}</p>
    </div>
    <div v-if="$slots.actions" class="page-intro-actions">
      <slot name="actions"></slot>
    </div>
  </section>
</template>

<script>
export default {
  name: 'PageIntro',
  props: {
    title: { type: String, required: true },
    description: { type: String, required: true }
  }
}
</script>

<style scoped>
.page-intro {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 18px;
  padding: 20px 22px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface);
}
.page-intro::before {
  content: '';
  position: absolute;
  top: 18px;
  bottom: 18px;
  left: 0;
  width: 3px;
  border-radius: 0 99px 99px 0;
  background: var(--black);
}
.page-intro-copy { min-width: 0; }
.page-intro .page-subtitle { margin-bottom: 0; }
.page-intro-actions { flex: 0 1 340px; min-width: 0; display: flex; align-items: center; gap: 12px; }
@media (max-width: 750px) {
  .page-intro, .page-intro-actions { flex-direction: column; align-items: stretch; }
  .page-intro { padding: 17px 17px 17px 19px; }
  .page-intro-actions { flex: 1 1 auto; width: 100%; }
}
</style>
