// 三方聊天室（顾客 ↔ 商家 / 骑手）。
// 会话按「对端身份」唯一：一个商家（店铺）一个会话、一个骑手一个会话，
// 同一商家/骑手的不同订单不会重复建会话；打开时只把「最近订单」上下文更新到当前订单。
// 消息用 afterId 增量拉取，页面 2s 轮询即可获得“接近实时”的体验。
import { get, post } from './client'

export function listConversations(role) {
  return get('/chat/conversations', { role })
}

export function openConversation({ orderId, peerRole, orderNo, shopId, shopName, riderId } = {}) {
  return post('/chat/conversations', { orderId, peerRole, orderNo, shopId, shopName, riderId })
}

export function getConversation(conversationId) {
  return get(`/chat/conversations/${conversationId}`)
}

export function listMessages(conversationId, { afterId } = {}) {
  return get(`/chat/conversations/${conversationId}/messages`, { afterId })
}

export function sendMessage(conversationId, content, role) {
  return post(`/chat/conversations/${conversationId}/messages`, { content, role })
}

export function markConversationRead(conversationId) {
  return post(`/chat/conversations/${conversationId}/read`, {})
}

export function getUnreadCount(role) {
  return get('/chat/unread-count', { role })
}
