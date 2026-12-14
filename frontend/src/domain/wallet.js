// 钱包领域规则：流水类型/状态文案、资金操作配置（策略表）、流入流出判定。

export const WALLET_TRANSACTION_TYPES = [
  ['', '全部类型'],
  ['RECHARGE', '充值'],
  ['BONUS', '充值返利'],
  ['WITHDRAWAL', '提现'],
  ['WITHDRAWAL_REVERSAL', '提现退回'],
  ['TRANSFER', '转账'],
  ['ORDER_PAYMENT', '订单支付'],
  ['SETTLEMENT_RELEASE', '结算解冻'],
  ['REFUND', '退款'],
  ['REPAYMENT', '还款'],
  ['INTEREST', '利息'],
]

export const WALLET_TXN_TEXT = Object.fromEntries(
  WALLET_TRANSACTION_TYPES.filter(([key]) => key),
)

export const WALLET_TXN_STATUS_TEXT = {
  PENDING: '处理中',
  SUCCEEDED: '成功',
  FAILED: '失败',
}

export function walletTxnStatusText(status) {
  return WALLET_TXN_STATUS_TEXT[status] || status
}

export function walletTxnTypeText(type) {
  return WALLET_TXN_TEXT[type] || type
}

/** 本钱包是转出方即视为支出。 */
export function isOutflow(txn, wallet) {
  return Boolean(wallet && txn.fromWalletId === wallet.walletId)
}

// 四类资金操作的面板配置：标题、结果标题、提交策略。
// submit 由使用方注入（依赖倒置，领域层不直接依赖 API）。
export const WALLET_PANEL_CONFIG = {
  recharge: { title: '充值', resultTitle: '充值结果' },
  withdraw: { title: '提现', resultTitle: '提现受理结果' },
  transfer: { title: '转账', resultTitle: '转账结果' },
  repay: { title: '还款', resultTitle: '还款结果' },
}
