import { describe, expect, it } from 'vitest'
import Vue from 'vue'
import './element'

describe('Element UI plugin', () => {
  it('registers the components used by the community audit page', () => {
    expect(Vue.options.components.ElDialog).toBeTruthy()
    expect(Vue.options.components.ElRadioGroup).toBeTruthy()
    expect(Vue.options.components.ElRadioButton).toBeTruthy()
    expect(Vue.options.components.ElRadio).toBeTruthy()
    expect(Vue.options.components.ElPagination).toBeTruthy()
  })
})
