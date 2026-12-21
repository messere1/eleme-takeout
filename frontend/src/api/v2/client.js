// API V2 客户端（契约：docs/api/api-v2.0.md）。
// 与 V1 共用统一包装与错误处理；额外提供两件 V2 特有的能力：
//   1) 写接口 Idempotency-Key：同一次用户操作的重试必须复用同一个键（契约 §1）。
//   2) 错误码 -> 可读文案：页面不必各自 if/else 一遍 409 子错误码。
import { ApiError, createHttpClient } from '../http'

export const httpV2 = createHttpClient({ baseURL: `${import.meta.env.BASE_URL}api/v2` })

export const IDEMPOTENCY_HEADER = 'Idempotency-Key'

/** 生成 1–128 位可见 ASCII 的幂等键；优先用 crypto.randomUUID。 */
export function newIdempotencyKey() {
  const cryptoObj = typeof globalThis !== 'undefined' ? globalThis.crypto : undefined
  if (cryptoObj?.randomUUID) return cryptoObj.randomUUID()
  const rand = () => Math.random().toString(36).slice(2, 10)
  return `v2-${Date.now().toString(36)}-${rand()}${rand()}`
}

function writeHeaders(idempotencyKey) {
  return { [IDEMPOTENCY_HEADER]: idempotencyKey || newIdempotencyKey() }
}

export function get(path, params) {
  return httpV2.get(path, { params })
}

export function post(path, body, { idempotencyKey } = {}) {
  return httpV2.post(path, body ?? {}, { headers: writeHeaders(idempotencyKey) })
}

export function patch(path, body, { idempotencyKey } = {}) {
  return httpV2.patch(path, body ?? {}, { headers: writeHeaders(idempotencyKey) })
}

// 契约 §7.3：部分业务错误允许带 data.fieldErrors，表单可直接按字段展示。
export function fieldErrorsOf(error) {
  const errors = error?.data?.fieldErrors
  if (!errors || typeof errors !== 'object') return {}
  return errors
}

const CODE_TEXT = {
  VALIDATION_ERROR: '提交内容不合法',
  AUTH_REQUIRED: '请先登录',
  AUTH_INVALID: '登录状态无效，请重新登录',
  AUTH_EXPIRED: '登录已过期，请重新登录',
  FORBIDDEN: '无权访问该资源',
  RESOURCE_NOT_FOUND: '资源不存在',
  METHOD_NOT_ALLOWED: '请求方法不允许',
  BUSINESS_CONFLICT: '当前状态不允许该操作',
  IDEMPOTENCY_CONFLICT: '重复请求参数不一致，请重新发起',
  REQUEST_IN_PROGRESS: '该请求正在处理中，请稍候',
  INSUFFICIENT_FUNDS: '钱包可用余额不足',
  WALLET_RESTRICTED: '钱包已被限制，暂不可操作',
  INSUFFICIENT_POINTS: '积分不足',
  QUOTE_EXPIRED: '报价已过期，请重新报价',
  VERSION_CONFLICT: '数据已被他人修改，请刷新后重试',
  UNSUPPORTED_MEDIA_TYPE: '请求格式不支持',
  INTERNAL_ERROR: '服务开小差了，请稍后重试',
  SERVICE_UNAVAILABLE: '统计服务暂不可用，请稍后重试',
  NETWORK_ERROR: '网络异常，请稍后重试',
}

/**
 * 把 ApiError 翻成一句可以直接渲染的中文；后端给了 msg 时以 msg 为准
 * （契约要求 msg 面向用户），没有可识别错误码时才退回兜底文案。
 */
export function describeError(error) {
  if (!error) return '操作失败'
  const code = error.code || ''
  const mapped = CODE_TEXT[code]
  const backendMsg = typeof error.message === 'string' ? error.message.trim() : ''
  const looksLikeTech =
    !backendMsg
    || /^Request failed with status code \d{3}$/.test(backendMsg)
    || backendMsg.startsWith('请求失败（HTTP')
    || backendMsg === '网络异常，请稍后重试'

  if (mapped) {
    // 后端 msg 面向用户（契约 §2）：能读到人话就以它为准。
    if (!looksLikeTech) return backendMsg
    // 只有拿不到人话（axios 原生报错）时才把 404 判成「接口未部署」，
    // 真实业务 404 会带着后端的 msg 走上面的分支。
    if (error.httpStatus === 404) return '接口不存在，后端可能尚未部署该接口'
    return mapped
  }
  return looksLikeTech ? code || '操作失败' : backendMsg
}

/** 409 类冲突可由页面区分处理（重新报价 / 刷新版本 / 提示处理中）。 */
export function isConflict(error) {
  return error?.httpStatus === 409 || error?.code === 'BUSINESS_CONFLICT'
}

export { ApiError }
