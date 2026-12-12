// 商品评价与商家回复（前端扩展能力，路径与后端 V2 契约风格一致）。
// 顾客：按店铺看评价、按订单查/交评价；商家：看本店评价并进行回复。
import { get, post, httpV2 } from './client'

export function getShopReviews(shopId, { page, size, score } = {}) {
  return get(`/shops/${shopId}/reviews`, { page, size, score })
}

export function getReviewTags() {
  return get('/reviews/tags')
}

export function getOrderReview(orderId) {
  // 没评过是正常状态，404 返回 null，页面据此决定展示「去评价」还是「查看评价」。
  return get(`/orders/${orderId}/review`).catch((error) => {
    if (error?.httpStatus === 404) return null
    throw error
  })
}

export function submitReview(orderId, { score, content, tags, anonymous, images } = {}) {
  return post(`/orders/${orderId}/review`, { score, content, tags, anonymous, images })
}

/**
 * 批量查询订单的评价状态：{ [orderId]: { reviewed, reviewId, completedAt } }。
 * 订单列表据此在「已完成」订单上直接给出「评价 / 已评价」入口。
 */
export function listReviewStatus(orderIds) {
  return get('/orders/review-status', { orderIds: (orderIds || []).join(',') })
}

/**
 * 评价图片上传：multipart，返回 { url }。
 * 不复用 V1 图片上传接口，因为其 targetType 枚举没有「评价图片」这一档。
 */
export function uploadReviewImage(file) {
  const form = new FormData()
  form.append('file', file)
  return httpV2.post('/reviews/images', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 30000,
  })
}

export function listMerchantReviews({ shopId, page, size, pending, score } = {}) {
  return get('/merchant/reviews', { shopId, page, size, pending, score })
}

export function replyReview(reviewId, content) {
  return post(`/merchant/reviews/${reviewId}/reply`, { content })
}
