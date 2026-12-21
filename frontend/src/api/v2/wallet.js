// 虚拟钱包接口（契约：docs/api/api-v2.0.md §3）。
// 金额一律按 CNY 字符串传输，比例用整数基点；写接口由 client 自动补 Idempotency-Key。
import { get, post } from './client'

export function getMyWallet() {
  return get('/wallets/me')
}

export function listTransactions({ type, from, to, page, size } = {}) {
  return get('/wallets/me/transactions', { type, from, to, page, size })
}

export function getTransaction(transactionId) {
  return get(`/wallets/me/transactions/${transactionId}`)
}

// 课程环境通道固定 SIMULATED（§3.1）。
export function recharge({ amount, channel = 'SIMULATED' }) {
  return post('/wallets/me/recharges', { amount, channel })
}

export function withdraw({ amount, channel = 'SIMULATED' }) {
  return post('/wallets/me/withdrawals', { amount, channel })
}

export function getWithdrawal(withdrawalId) {
  return get(`/wallets/me/withdrawals/${withdrawalId}`)
}

export function transfer({ recipientWalletId, amount }) {
  return post('/wallets/me/transfers', { recipientWalletId, amount })
}

export function repay({ amount }) {
  return post('/wallets/me/repayments', { amount })
}
