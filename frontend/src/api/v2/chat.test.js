// @vitest-environment jsdom
// 聊天 API 单测：会话参数、消息增量拉取、发送与已读的幂等写请求。
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/router', () => ({
  default: { currentRoute: { value: { path: '/current' } }, push: vi.fn() },
}))

import { http } from '../http'
import { httpV2 } from './client'
import {
  getConversation,
  getUnreadCount,
  listConversations,
  listMessages,
  markConversationRead,
  openConversation,
  sendMessage,
} from './chat'

beforeEach(() => {
  vi.clearAllMocks()
})

afterEach(() => {
  delete httpV2.defaults.adapter
  delete http.defaults.adapter
})

function capture(body = {}) {
  const box = { config: null }
  httpV2.defaults.adapter = async (config) => {
    box.config = config
    return { data: body, status: 200, headers: {}, config }
  }
  return box
}

describe('聊天 API', () => {
  it('按角色列会话', async () => {
    const box = capture({ items: [] })
    await listConversations('CUSTOMER')
    expect(box.config.url).toBe('/chat/conversations')
    expect(box.config.params).toEqual({ role: 'CUSTOMER' })
  })

  it('打开会话带订单与对端角色', async () => {
    const box = capture({ id: 'c1' })
    await openConversation({ orderId: 21, peerRole: 'MERCHANT', shopId: 17, orderNo: 'O21' })
    expect(box.config.method).toBe('post')
    expect(box.config.url).toBe('/chat/conversations')
    expect(JSON.parse(box.config.data)).toMatchObject({ orderId: 21, peerRole: 'MERCHANT', shopId: 17 })

    // 骑手会话必须带 riderId：会话按骑手身份复用，而不是按订单新建。
    await openConversation({ orderId: 23, peerRole: 'RIDER', riderId: 'rider_1', shopId: 17 })
    expect(JSON.parse(box.config.data)).toMatchObject({ orderId: 23, peerRole: 'RIDER', riderId: 'rider_1' })
  })

  it('增量拉取消息使用 afterId 参数', async () => {
    const box = capture({ items: [] })
    await listMessages('c1', { afterId: 7 })
    expect(box.config.url).toBe('/chat/conversations/c1/messages')
    expect(box.config.params).toEqual({ afterId: 7 })
  })

  it('发送消息、已读上报均走 POST 且幂等', async () => {
    const box = capture({ id: 'm1' })
    await sendMessage('c1', '到楼下了吗', 'CUSTOMER')
    expect(box.config.url).toBe('/chat/conversations/c1/messages')
    expect(JSON.parse(box.config.data)).toEqual({ content: '到楼下了吗', role: 'CUSTOMER' })
    expect(box.config.headers['Idempotency-Key']).toBeTruthy()

    await markConversationRead('c1')
    expect(box.config.url).toBe('/chat/conversations/c1/read')
    expect(box.config.method).toBe('post')
  })

  it('会话详情与未读数', async () => {
    const box = capture({ id: 'c1' })
    await getConversation('c1')
    expect(box.config.url).toBe('/chat/conversations/c1')

    await getUnreadCount('MERCHANT')
    expect(box.config.url).toBe('/chat/unread-count')
    expect(box.config.params).toEqual({ role: 'MERCHANT' })
  })
})
