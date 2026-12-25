// @vitest-environment jsdom
import { mount, RouterLinkStub } from '@vue/test-utils'
import { expect, it } from 'vitest'
import AppTabbar from './AppTabbar.vue'
import router from '@/router'

it.each([
  ['CUSTOMER', '/messages', '/orders', 4],
  ['MERCHANT', '/merchant/messages', '/merchant', 5],
  ['RIDER', '/rider/messages', '/rider', 1],
])('%s 隐藏消息入口并重定向旧会话链接', (role, path, target, count) => {
  const wrapper = mount(AppTabbar, {
    props: { role, unread: 8 },
    global: { stubs: { RouterLink: RouterLinkStub } },
  })
  expect(wrapper.findAllComponents(RouterLinkStub)).toHaveLength(count)
  expect(wrapper.text()).not.toContain('消息')
  expect(wrapper.find('.dot-badge').exists()).toBe(false)
  for (const url of [path, path + '/1']) {
    expect(router.resolve(url).matched.at(-1)?.redirect).toBe(target)
  }
})
