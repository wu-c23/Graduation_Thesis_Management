import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import AppHeader from '../src/components/AppHeader.vue'

describe('工作台公共页头', () => {
  it('展示标题、副标题、角色标签和姓名，并可退出', async () => {
    const TagStub = { props: ['type'], template: '<span class="tag-stub"><slot /></span>' }
    const ButtonStub = {
      emits: ['click'],
      template: '<button type="button" @click="$emit(\'click\')"><slot /></button>'
    }
    const wrapper = mount(AppHeader, {
      props: {
        title: '管理员工作台',
        subtitle: '系统管理员 · 账号与课题维护',
        role: 'ADMIN',
        userName: '系统管理员'
      },
      global: { stubs: { ElTag: TagStub, ElButton: ButtonStub } }
    })
    expect(wrapper.find('h1').text()).toBe('管理员工作台')
    expect(wrapper.text()).toContain('系统管理员 · 账号与课题维护')
    expect(wrapper.text()).toContain('管理员')
    expect(wrapper.text()).toContain('退出登录')
    await wrapper.find('button').trigger('click')
    expect(wrapper.emitted('logout')).toHaveLength(1)
  })
})
