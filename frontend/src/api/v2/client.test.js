// @vitest-environment jsdom
// V2 客户端单测：幂等键、错误码翻译、字段错误提取；并确认 V1 实例未被改动。
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/router', () => ({
  default: { currentRoute: { value: { path: '/current' } }, push: vi.fn() },
}))

import { ApiError, http } from '../http'
import { describeError, fieldErrorsOf, httpV2, newIdempotencyKey, post } from './client'
import { session } from '@/utils/session'

function respondWith(status, body) {
  httpV2.defaults.adapter = async (config) => {
    const response = { data: body, status, statusText: 'OK', headers: {}, config }
    if (status >= 200 && status < 300) return response
    const error = new Error(`Request failed with status code ${status}`)
    error.response = response
    error.config = config
    throw error
  }
}

beforeEach(() => {
  session.clear()
  vi.clearAllMocks()
})

afterEach(() => {
  delete httpV2.defaults.adapter
  delete http.defaults.adapter
})

describe('V2 客户端', () => {
  it('使用 /api/v2 前缀，且 V1 客户端仍是 /api/v1', () => {
    expect(httpV2.defaults.baseURL).toBe('/api/v2')
    expect(http.defaults.baseURL).toBe('/api/v1')
  })

  it('写请求自动带 Idempotency-Key，且同一操作可复用同一个键', async () => {
    const seen = []
    httpV2.defaults.adapter = async (config) => {
      seen.push(config.headers['Idempotency-Key'])
      return { data: { code: 0, msg: 'ok', data: { ok: true } }, status: 200, statusText: 'OK', headers: {}, config }
    }

    await post('/wallets/me/recharge', { amount: '100.00' })
    await post('/wallets/me/recharge', { amount: '100.00' }, { idempotencyKey: 'fixed-key-1' })
    await post('/wallets/me/recharge', { amount: '100.00' }, { idempotencyKey: 'fixed-key-1' })

    expect(seen[0]).toMatch(/^[A-Za-z0-9-]{1,128}$/)
    expect(seen[1]).toBe('fixed-key-1')
    expect(seen[2]).toBe('fixed-key-1')
    expect(seen[0]).not.toBe(seen[1])
  })

  it('newIdempotencyKey 生成满足 1–128 位可见 ASCII 的键', () => {
    for (let i = 0; i < 20; i += 1) {
      const key = newIdempotencyKey()
      expect(key.length).toBeGreaterThanOrEqual(1)
      expect(key.length).toBeLessThanOrEqual(128)
      expect(key).toMatch(/^[A-Za-z0-9-]+$/)
    }
  })

  it('把 409 子错误码翻成可读文案', () => {
    const funds = new ApiError('Request failed with status code 409', { code: 'INSUFFICIENT_FUNDS', httpStatus: 409 })
    expect(describeError(funds)).toBe('钱包可用余额不足')

    const expired = new ApiError('Request failed with status code 409', { code: 'QUOTE_EXPIRED', httpStatus: 409 })
    expect(describeError(expired)).toBe('报价已过期，请重新报价')

    const stale = new ApiError('Request failed with status code 409', { code: 'VERSION_CONFLICT', httpStatus: 409 })
    expect(describeError(stale)).toBe('数据已被他人修改，请刷新后重试')
  })

  it('后端给了面向用户的 msg 时优先展示 msg', () => {
    const error = new ApiError('单笔充值不得超过 10000 元', { code: 'VALIDATION_ERROR', httpStatus: 422 })
    expect(describeError(error)).toBe('单笔充值不得超过 10000 元')
  })

  it('404 提示后端未部署该接口，而不是抛英文错误', () => {
    const missing = new ApiError('Request failed with status code 404', { code: 'NETWORK_ERROR', httpStatus: 404 })
    expect(describeError(missing)).toBe('接口不存在，后端可能尚未部署该接口')
  })

  it('字段错误从 error.data.fieldErrors 提取', () => {
    const error = new ApiError('校验失败', {
      code: 'VALIDATION_ERROR',
      httpStatus: 422,
      data: { fieldErrors: { amount: '必须大于 0.01', walletId: '不能为空' } },
    })
    expect(fieldErrorsOf(error)).toEqual({ amount: '必须大于 0.01', walletId: '不能为空' })
    expect(fieldErrorsOf(new ApiError('x', { code: 'X' }))).toEqual({})
  })

  it('业务成功时直接返回解包后的 data', async () => {
    respondWith(200, { code: 0, msg: 'success', data: { walletId: 7, availableAmount: '12.30' }, traceId: 't' })
    const data = await httpV2.get('/wallets/me')
    expect(data).toEqual({ walletId: 7, availableAmount: '12.30' })
  })

  it('业务失败抛 ApiError 且保留 code 与 httpStatus', async () => {
    respondWith(409, { code: 'INSUFFICIENT_FUNDS', msg: '余额不足', data: null, traceId: 't' })
    await expect(httpV2.post('/wallets/me/withdraw', { amount: '999.00' })).rejects.toMatchObject({
      name: 'ApiError',
      code: 'INSUFFICIENT_FUNDS',
      httpStatus: 409,
    })
  })
})
