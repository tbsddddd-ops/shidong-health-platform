<template>
  <div class="gooey-input" :class="{ 'is-expanded': expanded, 'is-disabled': disabled }">
    <svg class="gooey-input__defs" aria-hidden="true" focusable="false">
      <filter :id="filterId" x="-50%" y="-50%" width="200%" height="200%">
        <feGaussianBlur in="SourceGraphic" :stdDeviation="gooeyBlur" result="blur" />
        <feColorMatrix in="blur" type="matrix" values="1 0 0 0 0  0 1 0 0 0  0 0 1 0 0  0 0 0 20 -10" result="goo" />
        <feComposite in="SourceGraphic" in2="goo" operator="atop" />
      </filter>
    </svg>

    <div class="gooey-input__filter-wrap" :style="{ filter: 'url(#' + filterId + ')' }">
      <div class="gooey-input__row" :style="rowStyle">
        <button v-if="!expanded" class="gooey-input__trigger" type="button" :disabled="disabled" :aria-label="placeholder" @click="expand">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="11" cy="11" r="8" /><path d="m21 21-4.3-4.3" /></svg>
          <span>{{ triggerLabel }}</span>
        </button>
        <div v-else class="gooey-input__surface">
          <input
            ref="input"
            type="search"
            :value="value"
            :placeholder="placeholder"
            :disabled="disabled"
            aria-label="搜索用户名或昵称"
            autocomplete="off"
            @input="$emit('input', $event.target.value)"
            @blur="handleBlur"
            @keyup.enter.prevent="search"
          />
          <button class="gooey-input__submit" type="button" aria-label="搜索" :disabled="disabled" @mousedown.prevent @click="search">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="11" cy="11" r="8" /><path d="m21 21-4.3-4.3" /></svg>
          </button>
        </div>
      </div>

      <span class="gooey-input__bubble" :class="{ 'is-visible': expanded }" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="8" /><path d="m21 21-4.3-4.3" /></svg>
      </span>
    </div>
  </div>
</template>

<script>
export default {
  name: 'GooeyInput',
  props: {
    value: { type: String, default: '' },
    placeholder: { type: String, default: '搜索…' },
    triggerLabel: { type: String, default: '搜索' },
    collapsedWidth: { type: Number, default: 115 },
    expandedWidth: { type: Number, default: 200 },
    expandedOffset: { type: Number, default: 50 },
    gooeyBlur: { type: Number, default: 5 },
    disabled: { type: Boolean, default: false }
  },
  data() { return { expanded: false } },
  computed: {
    filterId() { return `gooey-filter-${this._uid}` },
    rowStyle() {
      return {
        width: `${this.expanded ? this.expandedWidth : this.collapsedWidth}px`,
        marginLeft: `${this.expanded ? this.expandedOffset : 0}px`
      }
    }
  },
  watch: {
    expanded(value) {
      this.$emit('open-change', value)
      if (value) this.$nextTick(() => this.$refs.input && this.$refs.input.focus())
      else this.$emit('input', '')
    }
  },
  methods: {
    expand() {
      if (this.disabled) return
      this.expanded = true
    },
    handleBlur() {
      if (!this.value) this.expanded = false
    },
    search() {
      this.$emit('search', this.value.trim())
    }
  }
}
</script>

<style scoped>
.gooey-input { position: relative; display: flex; align-items: center; justify-content: flex-end; width: 100%; min-height: 48px; }
.gooey-input__defs { position: absolute; width: 0; height: 0; overflow: hidden; }
.gooey-input__filter-wrap { position: relative; display: flex; align-items: center; justify-content: center; height: 40px; }
.gooey-input__row { position: relative; z-index: 1; height: 40px; transition: width 400ms cubic-bezier(.34, 1.56, .64, 1), margin-left 400ms cubic-bezier(.34, 1.56, .64, 1); }
.gooey-input__trigger, .gooey-input__surface, .gooey-input__bubble { color: #fff; background: #1c1c1e; box-shadow: 0 1px 3px rgba(0,0,0,.14), 0 0 0 1px rgba(255,255,255,.16); }
.gooey-input__trigger { display: flex; align-items: center; justify-content: center; gap: 9px; width: 100%; height: 40px; padding: 0 15px; overflow: hidden; border: 0; border-radius: 999px; font: inherit; font-size: 13px; font-weight: 600; white-space: nowrap; cursor: pointer; }
.gooey-input__trigger span { min-width: 0; overflow: hidden; text-overflow: ellipsis; }
.gooey-input__trigger svg, .gooey-input__submit svg, .gooey-input__bubble svg { flex: none; width: 16px; height: 16px; }
.gooey-input__surface { display: flex; align-items: center; width: 100%; height: 40px; padding: 0 6px 0 15px; border-radius: 999px; }
.gooey-input__surface input { flex: 1; min-width: 0; height: 100%; padding: 0; border: 0; outline: 0; color: #fff; background: transparent; font: inherit; font-size: 13px; }
.gooey-input__surface input::placeholder { color: rgba(255,255,255,.55); }
.gooey-input__submit { display: grid; flex: none; place-items: center; width: 30px; height: 30px; padding: 0; border: 0; border-radius: 50%; color: #fff; background: rgba(255,255,255,.15); cursor: pointer; }
.gooey-input__bubble { position: absolute; top: 0; left: 0; z-index: 0; display: grid; place-items: center; width: 40px; height: 40px; border-radius: 50%; opacity: 0; transform: scale(0); transition: opacity 400ms cubic-bezier(.34, 1.56, .64, 1), transform 400ms cubic-bezier(.34, 1.56, .64, 1); }
.gooey-input__bubble.is-visible { opacity: 1; transform: scale(1); }
.gooey-input__trigger:focus-visible, .gooey-input__submit:focus-visible { outline: 2px solid rgba(255,255,255,.78); outline-offset: 3px; }
.gooey-input__surface:focus-within { box-shadow: 0 1px 3px rgba(0,0,0,.14), 0 0 0 1px rgba(255,255,255,.42); }
.gooey-input__surface input:focus-visible { outline: none; }
.is-disabled { opacity: .5; }
@media (prefers-reduced-motion: reduce) { .gooey-input__row, .gooey-input__bubble { transition-duration: 1ms; } }
</style>
