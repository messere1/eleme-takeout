// 退款领域规则：金额/原因/凭证的统一校验，OrderDetail 与 Refunds 页共用。
import { isPositiveMoney } from '@/utils/money'

export const REFUND_EVIDENCE_MAX = 3

/** 多行 URL 文本 -> 去空后的 URL 数组。 */
export function parseEvidenceUrls(text) {
  return String(text || '')
    .split('\n')
    .map((url) => url.trim())
    .filter(Boolean)
}

/**
 * 退款申请校验：通过返回空串，否则返回首个不满足原因。
 * @param {object} input
 * @param {boolean} [options.requireOrderId] 是否校验订单 ID 为正整数
 * @param {string} [options.evidenceLabel] 凭证在提示中的叫法（默认「退款证据」）
 */
export function validateRefundInput(
  { orderId, amount, reason, evidenceUrls = [] },
  { requireOrderId = false, evidenceLabel = '退款证据' } = {},
) {
  if (requireOrderId && !/^[1-9]\d*$/.test(String(orderId ?? '').trim())) {
    return '请填写订单 ID（正整数）'
  }
  if (!isPositiveMoney(amount)) return '金额需为 0.01～99999999.99 且最多两位小数'
  if (!String(reason ?? '').trim()) return '请填写退款原因'
  if (evidenceUrls.length > REFUND_EVIDENCE_MAX) {
    return `${evidenceLabel}最多 ${REFUND_EVIDENCE_MAX} 个图片 URL`
  }
  return ''
}

export const REFUND_STATUS_TEXT = {
  PENDING: '处理中',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  FAILED: '结算失败',
}

export function refundStatusText(status) {
  return REFUND_STATUS_TEXT[status] || status
}
