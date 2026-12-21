// @vitest-environment jsdom
// 评价 API 单测：路径、参数、写请求幂等键、404 静默返回 null。
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/router', () => ({
  default: { currentRoute: { value: { path: '/current' } }, push: vi.fn() },
}))

import { http } from '../http'
import { httpV2 } from './client'
import {
  getOrderReview,
  getReviewTags,
  getShopReviews,
  listMerchantReviews,
  listReviewStatus,
  replyReview,
  submitReview,
  uploadReviewImage,
} from './reviews'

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
  vi.clearAllMocks()
})

afterEach(() => {
  delete httpV2.defaults.adapter
  delete http.defaults.adapter
})

describe('评价 API', () => {
  it('按店铺分页拉取评价', async () => {
    let captured
    httpV2.defaults.adapter = async (config) => {
      captured = config
      return { data: { items: [], summary: { total: 0, avgScore: 0 } }, status: 200, headers: {}, config }
    }
    await getShopReviews(17, { page: 2, size: 5, score: 4 })
    expect(captured.method).toBe('get')
    expect(captured.url).toBe('/shops/17/reviews')
    expect(captured.params).toEqual({ page: 2, size: 5, score: 4 })
  })

  it('提交评价走 POST 并带幂等键', async () => {
    let captured
    httpV2.defaults.adapter = async (config) => {
      captured = config
      return { data: { reviewId: 1 }, status: 201, headers: {}, config }
    }
    await submitReview(21, { score: 5, content: '很好吃，配送也快', tags: ['味道好'], anonymous: false })
    expect(captured.method).toBe('post')
    expect(captured.url).toBe('/orders/21/review')
    expect(JSON.parse(captured.data)).toEqual({ rating: 5, content: '很好吃，配送也快' })
    expect(captured.headers['Idempotency-Key']).toBeTruthy()
  })

  it('真实接口的订单与店铺评价显示正确星级和编号', async () => {
    const row = { id: 8, rating: 3, content: '不错' }
    respondWith(200, { code: 0, data: row })
    expect(await getOrderReview(21)).toMatchObject({ reviewId: 8, score: 3 })
    respondWith(200, { code: 0, data: { items: [row], total: 1, averageRating: 3 } })
    expect(await getShopReviews(17)).toMatchObject({
      items: [{ reviewId: 8, score: 3, anonymous: true }], summary: { total: 1, avgScore: 3 },
    })
  })

  it('订单没有评价时返回 null 而不是抛错', async () => {
    respondWith(404, { code: 'REVIEW_NOT_FOUND', message: '还没有评价' })
    await expect(getOrderReview(21)).resolves.toBeNull()
  })

  it('商家回复与列表参数', async () => {
    let captured
    httpV2.defaults.adapter = async (config) => {
      captured = config
      return { data: { reviewId: 9 }, status: 200, headers: {}, config }
    }
    await replyReview(9, '感谢您的支持')
    expect(captured.url).toBe('/merchant/reviews/9/reply')
    expect(JSON.parse(captured.data)).toEqual({ content: '感谢您的支持' })

    await listMerchantReviews({ shopId: 17, page: 1, size: 10, pending: true })
    expect(captured.url).toBe('/merchant/reviews')
    expect(captured.params).toEqual({ shopId: 17, page: 1, size: 10, pending: true })

    await getReviewTags()
    expect(captured.url).toBe('/reviews/tags')
  })

  it('批量查询订单评价状态时按逗号拼接 orderIds', async () => {
    let captured
    httpV2.defaults.adapter = async (config) => {
      captured = config
      return { data: { 21: { reviewed: true } }, status: 200, headers: {}, config }
    }
    const result = await listReviewStatus([21, 23])
    expect(captured.url).toBe('/orders/review-status')
    expect(captured.params).toEqual({ orderIds: '21,23' })
    expect(result[21].reviewed).toBe(true)
  })

  it('评价图片用 multipart 上传并返回 url', async () => {
    let captured
    httpV2.defaults.adapter = async (config) => {
      captured = config
      return { data: { url: '/api/v2/uploads/a.jpg' }, status: 201, headers: {}, config }
    }
    const file = new File(['x'], 'a.jpg', { type: 'image/jpeg' })
    const res = await uploadReviewImage(file)
    expect(captured.url).toBe('/reviews/images')
    expect(captured.method).toBe('post')
    expect(captured.data).toBeInstanceOf(FormData)
    expect(captured.data.get('file')).toBe(file)
    expect(res.url).toBe('/api/v2/uploads/a.jpg')
  })
})
