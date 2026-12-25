// 商品评价接口（顾客按店铺看评价、按订单查/提交评价）。
import { get, post, httpV2 } from './client'

export const mockReviews = import.meta.env.DEV && import.meta.env.VITE_USE_V2_MOCK === 'true'

function toReview(row) {
  if (!row || row.rating == null) return row
  return { ...row, reviewId: row.id, score: row.rating, anonymous: true }
}

export async function getShopReviews(shopId, { page, size, score } = {}) {
  const data = await get(`/shops/${shopId}/reviews`, { page, size, score })
  return {
    ...data,
    items: (data.items || []).map(toReview),
    summary: data.summary ?? { total: data.total, avgScore: Number(data.averageRating ?? 0) },
  }
}

export function getReviewTags() {
  return get('/reviews/tags')
}

export function getOrderReview(orderId) {
  // 没评过是正常状态，404 返回 null，页面据此决定展示「去评价」还是「查看评价」。
  return get(`/orders/${orderId}/review`).then(toReview).catch((error) => {
    if (error?.httpStatus === 404) return null
    throw error
  })
}

export function submitReview(orderId, { score, content, tags, anonymous, images } = {}) {
  const body = mockReviews ? { score, content, tags, anonymous, images } : { rating: score, content }
  return post(`/orders/${orderId}/review`, body).then(toReview)
}

/**
 * 评价图片上传（仅 dev mock 启用）：multipart，返回 { url }。
 */
export function uploadReviewImage(file) {
  const form = new FormData()
  form.append('file', file)
  return httpV2.post('/reviews/images', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 30000,
  })
}
