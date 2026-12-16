import { shallowMount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import DataTablePanel from './DataTablePanel.vue'

const tableStub = {
  props: ['data', 'stripe', 'emptyText'],
  template: '<div class="table-stub"><slot /></div>'
}

describe('DataTablePanel', () => {
  it('keeps the panel and table contract', () => {
    const wrapper = shallowMount(DataTablePanel, {
      propsData: {
        title: '账号列表',
        caption: '共 2 个账号',
        data: [{ id: 1 }, { id: 2 }],
        stripe: true,
        emptyText: '未找到用户'
      },
      directives: { loading: () => {} },
      stubs: { 'el-table': tableStub },
      slots: { default: '<span class="slot-content">columns</span>' }
    })

    expect(wrapper.classes()).toContain('panel')
    expect(wrapper.find('.panel-title').text()).toBe('账号列表')
    expect(wrapper.find('.panel-caption').text()).toBe('共 2 个账号')
    expect(wrapper.find('.slot-content').exists()).toBe(true)
    expect(wrapper.findComponent(tableStub).props('stripe')).toBe(true)
    expect(wrapper.findComponent(tableStub).props('emptyText')).toBe('未找到用户')
  })
})
