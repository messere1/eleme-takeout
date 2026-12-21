// 收货信息领域规则：校验与下单载荷构造（Cart 与 Shop 点单页共用）。
import { isValidRecipientPhone, normalizeRecipientPhone } from '@/utils/recipientPhone'

/** 收货人/电话/地址校验；通过返回空串，否则返回首个不满足原因。 */
export function validateDelivery({ recipient, contact, address }) {
  if (!String(recipient || '').trim()) return '请填写收货人'
  if (!isValidRecipientPhone(contact)) return '联系电话需为 7~15 位数字（可含 +、空格、连字符）'
  if (String(address || '').trim().length < 5) return '收货地址至少 5 个字符'
  return ''
}

/** 构造与后端 order/delivery 契约一致的收货信息载荷。 */
export function buildDeliveryPayload({ shopId, recipient, contact, address, saveToProfile = false }) {
  return {
    shopId,
    recipientName: String(recipient || '').trim(),
    recipientPhone: normalizeRecipientPhone(contact),
    deliveryAddress: String(address || '').trim(),
    saveToProfile,
  }
}
