// 积分（契约：docs/api/api-v2.0.md §5）。积分与数量均为整数，兑换用商城商品积分价。
import { get, patch, post } from './client'

export function getMyPoints() {
  return get('/points/me')
}

export function listEntries({ type, from, to, page, size } = {}) {
  return get('/points/me/entries', { type, from, to, page, size })
}

export function listLots({ page, size } = {}) {
  return get('/points/me/lots', { page, size })
}

export function listMallItems({ page, size } = {}) {
  return get('/points/mall/items', { page, size })
}

export function redeem(body, idempotencyKey) {
  return post('/points/mall/redemptions', body, { idempotencyKey })
}

export function listRedemptions({ page, size } = {}) {
  return get('/points/mall/redemptions', { page, size })
}

// —— 管理端（规则保留历史版本，开关需 expectedVersion；商品 PATCH 同样带版本） ——

export function listPointRules({ kind, channel, page, size } = {}) {
  return get('/admin/point-rules', { kind, channel, page, size })
}

export function createPointRule({
  kind,
  channel,
  enabled = true,
  effectiveFrom,
  effectiveTo = null,
  priority = 0,
  config,
}) {
  return post('/admin/point-rules', { kind, channel, enabled, effectiveFrom, effectiveTo, priority, config })
}

export function updatePointRule(ruleId, { enabled, expectedVersion }) {
  return patch(`/admin/point-rules/${ruleId}`, { enabled, expectedVersion })
}

export function createMallItem({ name, pointsPrice, stock, enabled = true }) {
  return post('/admin/points/mall/items', { name, pointsPrice, stock, enabled })
}

export function updateMallItem(itemId, { name, pointsPrice, stock, enabled, expectedVersion }) {
  return patch(`/admin/points/mall/items/${itemId}`, { name, pointsPrice, stock, enabled, expectedVersion })
}
