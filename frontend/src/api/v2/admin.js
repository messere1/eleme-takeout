// 管理员端：钱包规则、授信、状态的写操作（契约：docs/api/api-v2.0.md §3.1）。
import { get, patch, post } from './client'

export function listWalletRules({ page, size } = {}) {
  return get('/admin/wallet-rules', { page, size })
}

export function createWalletRule({ minRechargeAmount, bonusAmount, withdrawFeeBps, effectiveFrom }) {
  return post('/admin/wallet-rules', { minRechargeAmount, bonusAmount, withdrawFeeBps, effectiveFrom })
}

// 授信策略：额度/宽限期/日利率基点，带 expectedVersion 做乐观并发。
export function updateCreditPolicy(walletId, { vip, creditLimit, graceDays, dailyInterestBps, expectedVersion }) {
  return patch(`/admin/wallets/${walletId}/credit-policy`, {
    vip,
    creditLimit,
    graceDays,
    dailyInterestBps,
    expectedVersion,
  })
}

// 状态切换（ACTIVE/RESTRICTED）会写审计，必须带版本号。
export function updateWalletStatus(walletId, { status, reason, expectedVersion }) {
  return patch(`/admin/wallets/${walletId}/status`, { status, reason, expectedVersion })
}
