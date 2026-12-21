import { mount, flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import { readWallet, writeWallet } from '@/api/wallet'
import Wallet from './Wallet.vue'

vi.mock('@/api/wallet', () => ({ readWallet: vi.fn(), writeWallet: vi.fn() }))

it('重新进入钱包时仅阻止重复提现，上一笔结束后自动恢复', async () => {
  vi.useFakeTimers()
  let pendingWithdrawalId = 'w1'
  readWallet.mockImplementation(async url => {
    if (!url) return { pendingWithdrawalId }
    if (url === '/wallets/me/withdrawals/w1') return { status: 'FAILED' }
    return { items: [] }
  })
  const wrapper = mount(Wallet, { global: { stubs: { WalletRefundList: true } } })
  try {
    await flushPromises()
    const button = wrapper.get('button.primary')
    expect(button.element.disabled).toBe(false)
    await wrapper.get('select').setValue('withdrawals')
    expect(button.element.disabled).toBe(true)
    await wrapper.get('form').trigger('submit')
    expect(writeWallet).not.toHaveBeenCalled()
    pendingWithdrawalId = null
    await vi.advanceTimersByTimeAsync(3000)
    await flushPromises()
    expect(button.element.disabled).toBe(false)
    expect(wrapper.text()).toContain('提现失败')
  } finally {
    wrapper.unmount()
    vi.useRealTimers()
  }
})

it('按订单查看透支，快捷还款只预填金额，确认后显示提额', async () => {
  const debt = { orderId: 12, status: 'CURRENT', originalPrincipal: '100.00' }
  readWallet.mockImplementation(async url => {
    if (!url) return { vip: true, graceDays: 30, totalRepaymentAmount: '110.00', overdueAmount: '10.00' }
    if (url.endsWith('/12')) return debt
    return { items: url.endsWith('/debts') ? [debt] : [] }
  })
  writeWallet.mockResolvedValue({ principalPaid: '109.00', interestPaid: '1.00', creditIncrease: '5.00' })
  const wrapper = mount(Wallet, { global: { stubs: { WalletRefundList: true } } })
  await flushPromises()
  const click = async label => {
    await wrapper.findAll('button').find(b => b.text().includes(label)).trigger('click')
    await flushPromises()
  }
  expect(wrapper.text()).toContain('免息 30 天')
  await click('透支明细')
  await click('订单 #12')
  expect(wrapper.text()).toContain('原透支 ¥100.00')
  for (const [label, value] of [['偿还逾期', '10.00'], ['自定义还款', ''], ['全部结清', '110.00']]) {
    await click(label)
    expect(wrapper.get('input').element.value).toBe(value)
  }
  expect(writeWallet).not.toHaveBeenCalled()
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(writeWallet).toHaveBeenCalledWith('/wallets/me/repayments', { amount: '110.00' })
  expect(wrapper.text()).toContain('额度增加 ¥5.00')
  wrapper.unmount()
})

it('商家退款产生负本金时显示欠款及补足方式', async () => {
  readWallet.mockImplementation(async url => url ? { items: [] }
    : { principalBalance: '-40.00', withdrawableAmount: '0.00', availableAmount: '0.00' })
  const wrapper = mount(Wallet, { global: { stubs: { WalletRefundList: true } } })
  await flushPromises()
  expect(wrapper.get('[role="alert"]').text()).toContain('本金余额 ¥-40.00')
  expect(wrapper.text()).toContain('可提现 ¥0.00')
  wrapper.unmount()
})

it('显示本轮赠金累计提现门槛，取消确认不提交', async () => {
  readWallet.mockImplementation(async url => url ? { items: [] } : {
    bonusPolicy: { withdrawn: '149.99', threshold: '150.00', remaining: '100.00', consumed: false }
  })
  const wrapper = mount(Wallet, { global: { stubs: { WalletRefundList: true } } })
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  writeWallet.mockClear()
  try {
    await flushPromises()
    await wrapper.get('select').setValue('withdrawals')
    await wrapper.get('input').setValue('0.01')
    expect(wrapper.text()).toContain('本次提现将收回赠金 ¥100.00')
    await wrapper.get('form').trigger('submit')
    expect(confirm).toHaveBeenCalledOnce()
    expect(writeWallet).not.toHaveBeenCalled()
  } finally {
    wrapper.unmount()
    confirm.mockRestore()
  }
})

it('超限商家能看到补足金额和新单暂停状态', async () => {
  readWallet.mockImplementation(async url => url ? { items: [] } : {
    merchantRisk: { deadline: '2026-12-10', nextCycleAt: '2027-01-01', suspended: true, debtLimit: '800.00', excess: '20.00' }
  })
  const wrapper = mount(Wallet, { global: { stubs: { WalletRefundList: true } } })
  await flushPromises()
  expect(wrapper.text()).toContain('已超限 ¥20.00')
  expect(wrapper.text()).toContain('已暂停接新单')
  wrapper.unmount()
})
