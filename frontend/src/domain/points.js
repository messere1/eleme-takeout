// 积分领域规则：明细类型文案、页签配置、批次过期判定与兑换数量约束。

export const POINT_ENTRY_TYPES = [
  ['', '全部类型'],
  ['EARN', '获取'],
  ['SPEND', '消费'],
  ['EXPIRE', '过期'],
  ['RETURN', '退回'],
  ['REVOKE', '扣回'],
  ['OFFSET', '抵扣冲抵'],
]

export const POINT_ENTRY_TEXT = Object.fromEntries(
  POINT_ENTRY_TYPES.filter(([key]) => key),
)

export function pointEntryTypeText(type) {
  return POINT_ENTRY_TEXT[type] || type
}

export const POINTS_TABS = [
  { key: 'entries', label: '积分明细' },
  { key: 'lots', label: '积分批次' },
  { key: 'mall', label: '积分商城' },
  { key: 'redemptions', label: '兑换记录' },
]

export function lotExpired(lot, now = Date.now()) {
  return lot.expiresAt ? new Date(lot.expiresAt).getTime() <= now : false
}

/** 兑换数量：合法正整数，且不超过库存。 */
export function clampRedeemQuantity(item, value) {
  const max = Math.max(1, Number(item?.stock) || 1)
  const raw = Number(value)
  const next = Number.isFinite(raw) && raw >= 1 ? Math.floor(raw) : 1
  return Math.min(max, Math.max(1, next))
}

export function canRedeemItem(item, redeemingId = 0) {
  return Boolean(item?.enabled) && Number(item?.stock) > 0 && !redeemingId
}
