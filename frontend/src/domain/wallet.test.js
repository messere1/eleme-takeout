import { describe, expect, it } from 'vitest'
import {
  WALLET_PANEL_CONFIG,
  WALLET_TXN_TEXT,
  isOutflow,
  walletTxnStatusText,
  walletTxnTypeText,
} from './wallet'

describe('钱包领域规则', () => {
  it('流水类型与状态有中文映射，未知值原样返回', () => {
    expect(WALLET_TXN_TEXT.RECHARGE).toBe('充值')
    expect(walletTxnTypeText('RECHARGE')).toBe('充值')
    expect(walletTxnTypeText('NEW_TYPE')).toBe('NEW_TYPE')
    expect(walletTxnStatusText('SUCCEEDED')).toBe('成功')
    expect(walletTxnStatusText('X')).toBe('X')
  })

  it('按出账钱包判断支出方向', () => {
    const wallet = { walletId: 1001 }
    expect(isOutflow({ fromWalletId: 1001 }, wallet)).toBe(true)
    expect(isOutflow({ fromWalletId: 1002 }, wallet)).toBe(false)
    expect(isOutflow({ fromWalletId: 1001 }, null)).toBe(false)
  })

  it('四类资金操作都有标题与结果标题配置', () => {
    expect(Object.keys(WALLET_PANEL_CONFIG)).toEqual(['recharge', 'withdraw', 'transfer', 'repay'])
    expect(WALLET_PANEL_CONFIG.withdraw.resultTitle).toBe('提现受理结果')
  })
})
