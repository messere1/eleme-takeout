// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import AdminMonitor from './AdminMonitor.vue'
import * as api from '@/api/v2/monitor'

vi.mock('@/api/v2/monitor', () => ({
  alertOptions: vi.fn(), liveMetrics: vi.fn(), listMetrics: vi.fn(),
  listAlertRules: vi.fn(), listAlertEvents: vi.fn(), createAlertRule: vi.fn(), updateAlertRule: vi.fn(),
}))

const rule = { method: 'GET', route: '/api/v1/shops', enabled: true, channels: ['LOG'],
  ruleId: 'r1', version: 3, threshold: 12, cooldownSeconds: 30, metric: 'TPS' }
let wrapper
async function setup() {
  api.alertOptions.mockResolvedValue({ routes: [rule], channels: ['LOG'] })
  api.liveMetrics.mockResolvedValue({ tps: [1, 3], requests: 4, clientErrors: 1, serverErrors: 0 })
  api.listMetrics.mockResolvedValue({ items: [], totalPages: 0 })
  api.listAlertRules.mockResolvedValue({ items: [rule], totalPages: 1 })
  api.listAlertEvents.mockResolvedValue({ items: [], totalPages: 0 })
  wrapper = mount(AdminMonitor, { global: { stubs: { MallSettlement: true, AdminShell: { template: '<main><slot /></main>' } } } })
  await flushPromises()
}

afterEach(() => {
  wrapper?.unmount()
  vi.useRealTimers()
  vi.clearAllMocks()
})

describe('监控告警', () => {
  it('允许固定路由，按后端能力显示通知通道', async () => {
    await setup()
    expect(wrapper.find('[data-testid="alert-rule-email"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('25.00%')
    api.createAlertRule.mockResolvedValue(rule)
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.createAlertRule).toHaveBeenCalledWith(expect.objectContaining({
      method: 'GET', route: '/api/v1/shops', channels: ['LOG'],
    }), expect.any(String))
  })

  it('修改阈值时携带原版本并更新已有规则', async () => {
    await setup()
    api.updateAlertRule.mockResolvedValue(rule)
    await wrapper.findAll('button').find(b => b.text() === '编辑').trigger('click')
    await wrapper.get('[data-testid="alert-rule-threshold"]').setValue('15')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.updateAlertRule).toHaveBeenCalledWith('r1', expect.objectContaining({ threshold: 15, expectedVersion: 3 }))
    expect(api.createAlertRule).not.toHaveBeenCalled()
  })

  it('刷新实时趋势及事件，离开页面后停止轮询', async () => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] })
    await setup()
    await vi.advanceTimersByTimeAsync(5000)
    expect(api.liveMetrics).toHaveBeenCalledTimes(2)
    expect(api.listAlertEvents).toHaveBeenCalledTimes(2)
    wrapper.unmount()
    wrapper = null
    await vi.advanceTimersByTimeAsync(5000)
    expect(api.liveMetrics).toHaveBeenCalledTimes(2)
  })
})
