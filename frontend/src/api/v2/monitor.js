// API 统计与告警（契约：docs/api/api-v2.0.md §6）。看板 HTML 由服务端 8888 端口单独提供。
import { get, patch, post } from './client'

export function alertOptions() {
  return get('/admin/api-alert-options')
}

export function liveMetrics() {
  return get('/admin/api-metrics/live')
}

export function listMetrics({ from, to, method, route, bucketSeconds, page, size } = {}) {
  return get('/admin/api-metrics', { from, to, method, route, bucketSeconds, page, size })
}

export function listAlertRules({ page, size } = {}) {
  return get('/admin/api-alert-rules', { page, size })
}

export function createAlertRule({ method, route, metric = 'TPS', threshold, cooldownSeconds, channels, enabled = true }, idempotencyKey) {
  return post('/admin/api-alert-rules', { method, route, metric, threshold, cooldownSeconds, channels, enabled }, { idempotencyKey })
}

export function updateAlertRule(ruleId, payload) {
  return patch(`/admin/api-alert-rules/${ruleId}`, payload)
}

export function listAlertEvents({ ruleId, from, to, page, size } = {}) {
  return get('/admin/api-alert-events', { ruleId, from, to, page, size })
}
