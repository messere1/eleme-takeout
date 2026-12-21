// V2 本地联调桩：严格按 docs/api/api-v2.0.md 的路径、字段与响应包装返回。
// 仅覆盖前端页面用到的读写接口；真实后端就绪后直接删掉这条 proxy 即可。
// 用法：node mock/v2.mjs
import { createServer } from 'node:http'

const PORT = Number(process.env.MOCK_PORT || 8090)
const now = () => new Date().toISOString()
const isoIn = (days) => new Date(Date.now() + days * 86400000).toISOString()
const cents = (value) => Math.round(Number(value) * 100)
const money = (value) => (Math.round(Number(value)) / 100).toFixed(2)

let seq = 1000
const nextId = (prefix) => `${prefix}_${++seq}`
const ok = (data, status = 200) => ({ status, body: { code: 0, msg: 'success', data, traceId: nextId('trace') } })
const fail = (status, code, msg, data = null) => ({ status, body: { code, msg, data, traceId: nextId('trace') } })
const page = (items, p = 1, s = 20) => ({
  items: items.slice((p - 1) * s, p * s),
  page: p,
  size: s,
  total: items.length,
  totalPages: Math.max(1, Math.ceil(items.length / s)),
})

const wallet = {
  walletId: 9001,
  currency: 'CNY',
  status: 'ACTIVE',
  availableAmount: '82.50',
  withdrawableAmount: '70.50',
  frozenAmount: '50.00',
  bonusBalance: '12.00',
  creditLimit: '200.00',
  creditUsed: '0.00',
  interestDue: '0.00',
  nextDueAt: null,
  version: 3,
}

const txn = (type, amount, status = 'SUCCEEDED', extra = {}) => ({
  id: nextId('txn'),
  type,
  status,
  amount,
  currency: 'CNY',
  fromWalletId: 9001,
  toWalletId: null,
  businessId: null,
  relatedTransactionId: null,
  createdAt: now(),
  ...extra,
})

let transactions = [
  txn('RECHARGE', '100.00', 'SUCCEEDED', { businessId: 'rcg_101', fromWalletId: null }),
  txn('BONUS', '12.00', 'SUCCEEDED', { businessId: 'rcg_101', fromWalletId: null }),
  txn('ORDER_PAYMENT', '37.50', 'SUCCEEDED', { businessId: 'order_18', toWalletId: 9002 }),
  txn('TRANSFER', '20.00', 'SUCCEEDED', { toWalletId: 9003 }),
  txn('WITHDRAWAL', '30.00', 'SUCCEEDED', { businessId: 'wd_102' }),
]

let walletRules = [
  { version: 2, minRechargeAmount: '100.00', bonusAmount: '10.00', withdrawFeeBps: 50, effectiveFrom: isoIn(-30), createdAt: isoIn(-30) },
  { version: 1, minRechargeAmount: '50.00', bonusAmount: '5.00', withdrawFeeBps: 100, effectiveFrom: isoIn(-90), createdAt: isoIn(-90) },
]

let pointRules = [
  {
    ruleId: 'pr_earn_1',
    version: 3,
    kind: 'EARN',
    channel: 'ORDER_COMPLETED',
    enabled: true,
    effectiveFrom: isoIn(-60),
    effectiveTo: null,
    priority: 10,
    config: { fixedPoints: 10, pointsPerYuan: 1, validDays: 365 },
  },
  {
    ruleId: 'pr_redeem_1',
    version: 4,
    kind: 'REDEEM',
    channel: 'ORDER_CHECKOUT',
    enabled: true,
    effectiveFrom: isoIn(-60),
    effectiveTo: null,
    priority: 10,
    config: { pointsPerYuan: 100, maxDiscountBps: 2000 },
  },
]

// 积分商城里能换到的东西：红包（券）兑换后进入「红包卡券」，支付时可抵扣。
let mallItems = [
  { itemId: 'item_rp5', name: '5 元无门槛红包', kind: 'COUPON', pointsPrice: 300, stock: 50, enabled: true, version: 1, couponAmount: '5.00', minSpend: '0.00', validDays: 30 },
  { itemId: 'item_rp3', name: '3 元满 20 红包', kind: 'COUPON', pointsPrice: 200, stock: 50, enabled: true, version: 1, couponAmount: '3.00', minSpend: '20.00', validDays: 30 },
  { itemId: 'item_rp8', name: '8 元满 60 红包', kind: 'COUPON', pointsPrice: 500, stock: 10, enabled: true, version: 1, couponAmount: '8.00', minSpend: '60.00', validDays: 14 },
]

let redemptions = [
  { id: 'red_900', itemId: 'item_rp5', itemName: '5 元无门槛红包', quantity: 1, usedPoints: 300, status: 'SUCCEEDED', createdAt: isoIn(-3) },
]

// 用户红包（券）：UNUSED 未使用 / USED 已使用 / EXPIRED 过期（过期由 expiresAt 动态判断）
let coupons = [
  { couponId: 'cp_2001', title: '5 元无门槛红包', amount: '5.00', minSpend: '0.00', status: 'UNUSED', source: 'POINTS', expiresAt: isoIn(21), createdAt: isoIn(-3) },
  { couponId: 'cp_2002', title: '3 元满 20 红包', amount: '3.00', minSpend: '20.00', status: 'UNUSED', source: 'POINTS', expiresAt: isoIn(9), createdAt: isoIn(-1) },
  { couponId: 'cp_2003', title: '2 元红包', amount: '2.00', minSpend: '15.00', status: 'USED', source: 'POINTS', usedOrderId: 19, usedAt: isoIn(-2), expiresAt: isoIn(12), createdAt: isoIn(-6) },
  { couponId: 'cp_2004', title: '8 元满 60 红包', amount: '8.00', minSpend: '60.00', status: 'UNUSED', source: 'POINTS', expiresAt: isoIn(-2), createdAt: isoIn(-26) },
]

const couponStatus = (c) =>
  c.status === 'USED' ? 'USED' : new Date(c.expiresAt).getTime() < Date.now() ? 'EXPIRED' : 'UNUSED'
const couponView = (c) => ({ ...c, status: couponStatus(c) })


const pointsOverview = { availablePoints: 860, pendingOffsetPoints: 0, expiringPoints: 120, nextExpiryAt: isoIn(18) }

let pointsEntries = [
  { id: 'pe_1', type: 'EARN', delta: 350, balanceAfter: 860, businessId: 'order_21', ruleVersion: 3, createdAt: isoIn(-1) },
  { id: 'pe_2', type: 'SPEND', delta: -200, balanceAfter: 510, businessId: 'item_coffee', ruleVersion: 1, createdAt: isoIn(-3) },
  { id: 'pe_3', type: 'EARN', delta: 120, balanceAfter: 710, businessId: 'order_18', ruleVersion: 2, createdAt: isoIn(-8) },
]

let lots = [
  { id: 'lot_1', sourceEntryId: 'pe_1', grantedPoints: 350, remainingPoints: 350, expiresAt: isoIn(18) },
  { id: 'lot_2', sourceEntryId: 'pe_3', grantedPoints: 120, remainingPoints: 120, expiresAt: isoIn(120) },
]

let refunds = [
  {
    refundId: 'rf_501',
    orderId: 18,
    status: 'PENDING',
    amount: '8.50',
    reason: '少送一份薯条',
    walletRefundedAmount: '0.00',
    pointsReturned: 0,
    refundTransactionId: null,
    createdAt: isoIn(-0.2),
    handledAt: null,
  },
  {
    refundId: 'rf_502',
    orderId: 21,
    status: 'APPROVED',
    amount: '6.00',
    reason: '超时未送达',
    walletRefundedAmount: '6.00',
    pointsReturned: 60,
    refundTransactionId: 'txn_rf502',
    createdAt: isoIn(-2),
    handledAt: isoIn(-1.5),
  },
]

let alertRules = [
  { ruleId: 'ar_1', version: 2, method: 'POST', route: '/api/v2/orders/{orderId}/payments', metric: 'TPS', threshold: 50, cooldownSeconds: 300, channels: ['LOG', 'EMAIL'], enabled: true },
  { ruleId: 'ar_2', version: 1, method: 'GET', route: '/api/v2/wallets/me', metric: 'TPS', threshold: 100, cooldownSeconds: 600, channels: ['LOG'], enabled: false },
]

const metricRows = () => {
  const rows = []
  const routes = [
    ['POST', '/api/v2/orders/{orderId}/payments', 12, 46, 2],
    ['GET', '/api/v2/wallets/me', 80, 3, 0],
    ['POST', '/api/v2/points/mall/redemptions', 6, 1, 0],
  ]
  for (let i = 5; i >= 0; i -= 1) {
    const start = new Date(Date.now() - i * 60000)
    start.setSeconds(0, 0)
    for (const [method, route, base, cErr, sErr] of routes) {
      const count = base + i * 2
      rows.push({
        method,
        route,
        bucketStart: start.toISOString(),
        bucketSeconds: 60,
        requestCount: count,
        clientErrorCount: cErr,
        serverErrorCount: sErr,
        avgTps: count / 60,
        peakTps: Math.round((count / 60) * 2.4 * 100) / 100,
      })
    }
  }
  return rows
}

const alertEvents = [
  {
    eventId: 'ae_301',
    ruleId: 'ar_1',
    method: 'POST',
    route: '/api/v2/orders/{orderId}/payments',
    metric: 'TPS',
    observedValue: 63,
    threshold: 50,
    triggeredAt: isoIn(-0.1),
    deliveries: [
      { channel: 'LOG', status: 'SENT', attempts: 1, lastAttemptAt: isoIn(-0.1) },
      { channel: 'EMAIL', status: 'FAILED', attempts: 2, lastAttemptAt: isoIn(-0.08) },
    ],
  },
]

// —— 评价（商品评价 / 商家回复）——
let reviews = [
  {
    reviewId: 'rv_202', orderId: 23, shopId: 17, userId: 9001, userName: 'demo',
    score: 4, tags: ['配送快'], content: '整体不错，就是薯条有点软。',
    anonymous: false, createdAt: isoIn(-6), reply: null,
    images: ['/api/v2/uploads/seed-fries.svg'],
  },
  {
    reviewId: 'rv_204', orderId: 18, shopId: 17, userId: 9003, userName: '匿名用户',
    score: 3, tags: ['等太久'], content: '等了快一个小时，味道还行。',
    anonymous: true, createdAt: isoIn(-20),
    reply: { content: '非常抱歉，高峰期运力紧张，已为你补偿 5 元券。', createdAt: isoIn(-19) },
  },
  {
    reviewId: 'rv_205', orderId: 5, shopId: 1, userId: 9004, userName: '阿哲',
    score: 4, tags: ['味道赞'], content: '麻婆豆腐够味，米饭给得足。',
    anonymous: false, createdAt: isoIn(-8), reply: null,
  },
]

const REVIEW_TAGS = ['味道赞', '分量足', '配送快', '包装好', '性价比高', '等太久', '有点咸']

function reviewSummary(shopId) {
  const list = reviews.filter((r) => r.shopId === shopId)
  const counts = { 5: 0, 4: 0, 3: 0, 2: 0, 1: 0 }
  list.forEach((r) => { counts[r.score] += 1 })
  const avg = list.length ? list.reduce((sum, r) => sum + r.score, 0) / list.length : 0
  return {
    total: list.length,
    avgScore: Number(avg.toFixed(1)),
    counts,
    repliedCount: list.filter((r) => r.reply).length,
    tags: REVIEW_TAGS,
  }
}

// —— 三方聊天室：顾客 ↔ 商家 / 骑手；merchant 侧只看 peerRole=MERCHANT，rider 侧只看 RIDER ——
let conversations = [
  {
    id: 'cv_1', orderId: 20, orderNo: 'ORDER1789468479670E70909CF', shopId: 17, shopName: '肯德基',
    peerRole: 'MERCHANT', peerName: '肯德基', online: true, unread: 2,
    lastMessage: '餐品已开始制作，预计 25 分钟送达', lastAt: isoIn(-0.02),
  },
  {
    id: 'cv_2', orderId: 20, orderNo: 'ORDER1789468479670E70909CF', shopId: 17, shopName: '肯德基',
    peerRole: 'RIDER', peerName: '骑手 王师傅', riderId: 'rider_1', online: true, unread: 1,
    lastMessage: '我到楼下了，方便下来取一下吗？', lastAt: isoIn(-0.05),
  },
]

let chatMessages = {
  cv_1: [
    { id: 'msg_1', senderRole: 'CUSTOMER', senderName: '我', content: '你好，鸡腿堡不要辣，谢谢', createdAt: isoIn(-0.08) },
    { id: 'msg_2', senderRole: 'MERCHANT', senderName: '肯德基', content: '好的，已备注不加辣', createdAt: isoIn(-0.07) },
    { id: 'msg_3', senderRole: 'MERCHANT', senderName: '肯德基', content: '餐品已开始制作，预计 25 分钟送达', createdAt: isoIn(-0.02) },
  ],
  cv_2: [
    { id: 'msg_4', senderRole: 'CUSTOMER', senderName: '我', content: '师傅，麻烦放门口就好', createdAt: isoIn(-0.1) },
    { id: 'msg_5', senderRole: 'RIDER', senderName: '骑手 王师傅', content: '我到楼下了，方便下来取一下吗？', createdAt: isoIn(-0.05) },
  ],
}

const SHOP_NAMES = { 1: '川味小厨', 2: 'MCDo', 3: '汉堡工坊', 17: '肯德基' }

const AUTO_REPLIES = {
  MERCHANT: ['好的，马上为您处理～', '餐品已在制作中，请稍等', '收到，已经备注给后厨了', '实在抱歉，这就帮您催一下'],
  RIDER: ['收到，马上到', '好的，放门口了，注意查收', '还有 5 分钟左右到', '餐已取到，正在赶路'],
}

function pushChatMessage(conv, senderRole, content) {
  const msg = {
    id: nextId('msg'),
    senderRole,
    senderName: senderRole === 'CUSTOMER' ? '我' : conv.peerName,
    content,
    createdAt: now(),
  }
  chatMessages[conv.id] = [...(chatMessages[conv.id] || []), msg]
  conv.lastMessage = content
  conv.lastAt = msg.createdAt
  return msg
}

function parseAmount(value) {
  if (!/^(0|[1-9]\d*)(\.\d{1,2})?$/.test(String(value))) return null
  const c = cents(value)
  if (c < 1 || c > 9999999999) return null
  return c
}

// —— 评价图片（内存存储，重启清空）——
const uploads = new Map()

function makeSvg(label, bg, fg) {
  return Buffer.from(
    `<svg xmlns="http://www.w3.org/2000/svg" width="300" height="300">` +
      `<rect width="300" height="300" rx="24" fill="${bg}"/>` +
      `<text x="150" y="165" font-size="42" font-family="sans-serif" fill="${fg}" text-anchor="middle">${label}</text>` +
    `</svg>`,
    'utf8',
  )
}

uploads.set('seed-fries.svg', { mime: 'image/svg+xml', data: makeSvg('薯条实拍', '#ffdfae', '#a35b00') })

function parseMultipart(rawBuffer, contentType) {
  const match = /boundary=(?:"([^"]+)"|([^;]+))/i.exec(contentType || '')
  if (!match) return []
  const boundary = `--${(match[1] || match[2]).trim()}`
  const text = rawBuffer.toString('latin1')
  const files = []
  for (const part of text.split(boundary)) {
    const split = part.indexOf('\r\n\r\n')
    if (split < 0) continue
    const head = part.slice(0, split)
    const body = part.slice(split + 4).replace(/\r\n$/, '')
    const field = /name="([^"]+)"/i.exec(head)
    const mime = /content-type:\s*([^\r\n]+)/i.exec(head)
    if (!field || !mime) continue
    files.push({ field: field[1], mime: mime[1].trim().toLowerCase(), data: Buffer.from(body, 'latin1') })
  }
  return files
}

function route(pathname) {
  return pathname.replace(/^\/api\/v2/, '')
}

const server = createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  const path = route(url.pathname)
  const method = req.method
  let body = {}
  const chunks = []
  if (method === 'POST' || method === 'PATCH' || method === 'PUT') {
    for await (const chunk of req) chunks.push(chunk)
  }
  const rawBody = Buffer.concat(chunks)
  const isMultipart = String(req.headers['content-type'] || '').includes('multipart/form-data')
  if (rawBody.length && !isMultipart) {
    const raw = rawBody.toString('utf8')
    if (raw.trim()) {
      try {
        body = JSON.parse(raw)
      } catch {
        const r = fail(400, 'VALIDATION_ERROR', '请求体不是合法 JSON')
        res.writeHead(r.status, { 'content-type': 'application/json' })
        res.end(JSON.stringify(r.body))
        return
      }
    }
  }

  const send = (result) => {
    res.writeHead(result.status, {
      'content-type': 'application/json; charset=utf-8',
      'access-control-allow-origin': '*',
    })
    res.end(JSON.stringify(result.body))
  }

  try {
    // —— 钱包 ——
    if (method === 'GET' && path === '/wallets/me') return send(ok(wallet))

    if (method === 'GET' && path === '/wallets/me/transactions') {
      const type = url.searchParams.get('type')
      const list = type ? transactions.filter((t) => t.type === type) : transactions
      return send(ok(page(list, Number(url.searchParams.get('page') || 1), Number(url.searchParams.get('size') || 20))))
    }

    if (method === 'GET' && path.startsWith('/wallets/me/transactions/')) {
      const id = path.split('/').pop()
      const item = transactions.find((t) => t.id === id)
      return item ? send(ok(item)) : send(fail(404, 'RESOURCE_NOT_FOUND', '流水不存在'))
    }

    if (method === 'POST' && path === '/wallets/me/recharges') {
      const amount = parseAmount(body.amount)
      if (!amount) return send(fail(400, 'VALIDATION_ERROR', '金额不合法', { fieldErrors: { amount: '金额最多保留两位小数' } }))
      if (wallet.status === 'RESTRICTED') return send(fail(409, 'WALLET_RESTRICTED', '钱包已受限'))
      const rule = walletRules[0]
      const bonus = amount >= cents(rule.minRechargeAmount) ? cents(rule.bonusAmount) : 0
      const id = nextId('rcg')
      wallet.availableAmount = money(cents(wallet.availableAmount) + amount + bonus)
      wallet.bonusBalance = money(cents(wallet.bonusBalance) + bonus)
      transactions.unshift(txn('RECHARGE', money(amount), 'SUCCEEDED', { businessId: id, fromWalletId: null }))
      return send(ok({ id, status: 'SUCCEEDED', amount: money(amount), bonusAmount: money(bonus), creditedAmount: money(amount + bonus), ruleVersion: rule.version, transactionId: transactions[0].id, createdAt: now() }, 201))
    }

    if (method === 'POST' && path === '/wallets/me/withdrawals') {
      const amount = parseAmount(body.amount)
      if (!amount) return send(fail(400, 'VALIDATION_ERROR', '金额不合法'))
      if (wallet.status === 'RESTRICTED') return send(fail(409, 'WALLET_RESTRICTED', '钱包已受限'))
      if (amount > cents(wallet.withdrawableAmount)) return send(fail(409, 'INSUFFICIENT_FUNDS', '可提现本金不足'))
      const fee = Math.round((amount * 50) / 10000)
      const net = amount - fee
      if (net <= 0) return send(fail(409, 'BUSINESS_CONFLICT', '扣除费用后净额不为正'))
      const id = nextId('wd')
      wallet.withdrawableAmount = money(cents(wallet.withdrawableAmount) - amount)
      wallet.frozenAmount = money(cents(wallet.frozenAmount) + net)
      return send(ok({ id, status: 'PENDING', amount: money(amount), feeAmount: money(fee), bonusDeducted: '0.00', netAmount: money(net), ruleVersion: walletRules[0].version, transactionId: nextId('txn'), createdAt: now(), finishedAt: null }, 201))
    }

    if (method === 'GET' && path.startsWith('/wallets/me/withdrawals/')) {
      return send(ok({ id: path.split('/').pop(), status: 'PENDING', amount: '100.00', feeAmount: '0.50', bonusDeducted: '0.00', netAmount: '99.50', ruleVersion: 2, transactionId: 'txn_mock', createdAt: now(), finishedAt: null }))
    }

    if (method === 'POST' && path === '/wallets/me/transfers') {
      const amount = parseAmount(body.amount)
      if (!amount) return send(fail(400, 'VALIDATION_ERROR', '金额不合法'))
      if (!/^[1-9]\d*$/.test(String(body.recipientWalletId))) return send(fail(400, 'VALIDATION_ERROR', '收款钱包不合法'))
      if (Number(body.recipientWalletId) === wallet.walletId) return send(fail(400, 'VALIDATION_ERROR', '不能转给自己'))
      if (amount > cents(wallet.withdrawableAmount)) return send(fail(409, 'INSUFFICIENT_FUNDS', '可转本金不足'))
      wallet.availableAmount = money(cents(wallet.availableAmount) - amount)
      wallet.withdrawableAmount = money(cents(wallet.withdrawableAmount) - amount)
      const item = txn('TRANSFER', money(amount), 'SUCCEEDED', { toWalletId: Number(body.recipientWalletId) })
      transactions.unshift(item)
      return send(ok(item, 201))
    }

    if (method === 'POST' && path === '/wallets/me/repayments') {
      const amount = parseAmount(body.amount)
      if (!amount) return send(fail(400, 'VALIDATION_ERROR', '金额不合法'))
      if (cents(wallet.creditUsed) + cents(wallet.interestDue) === 0) return send(fail(409, 'BUSINESS_CONFLICT', '当前无债务'))
      const interestPaid = Math.min(amount, cents(wallet.interestDue))
      const principalPaid = Math.min(amount - interestPaid, cents(wallet.creditUsed))
      wallet.interestDue = money(cents(wallet.interestDue) - interestPaid)
      wallet.creditUsed = money(cents(wallet.creditUsed) - principalPaid)
      return send(ok({ transactionId: nextId('txn'), interestPaid: money(interestPaid), principalPaid: money(principalPaid), wallet }, 201))
    }

    // —— 管理员 · 钱包 ——
    if (method === 'GET' && path === '/admin/wallet-rules') return send(ok(page(walletRules)))

    if (method === 'POST' && path === '/admin/wallet-rules') {
      if (parseAmount(body.minRechargeAmount) === null) return send(fail(400, 'VALIDATION_ERROR', '门槛金额不合法'))
      if (parseAmount(body.bonusAmount) === null) return send(fail(400, 'VALIDATION_ERROR', '奖励金额不合法'))
      const fee = Number(body.withdrawFeeBps)
      if (!Number.isInteger(fee) || fee < 0 || fee > 9999) return send(fail(400, 'VALIDATION_ERROR', '费率需为 0–9999 基点'))
      if (walletRules.some((r) => r.effectiveFrom === body.effectiveFrom)) return send(fail(409, 'BUSINESS_CONFLICT', '该生效时间已存在'))
      const rule = {
        version: Math.max(...walletRules.map((r) => r.version)) + 1,
        minRechargeAmount: money(cents(body.minRechargeAmount)),
        bonusAmount: money(cents(body.bonusAmount)),
        withdrawFeeBps: fee,
        effectiveFrom: body.effectiveFrom,
        createdAt: now(),
      }
      walletRules.unshift(rule)
      return send(ok(rule, 201))
    }

    if (method === 'PATCH' && /^\/admin\/wallets\/\d+\/credit-policy$/.test(path)) {
      if (body.expectedVersion !== wallet.version) return send(fail(409, 'VERSION_CONFLICT', '版本已过期'))
      wallet.creditLimit = money(cents(body.creditLimit))
      wallet.version += 1
      return send(ok({ vip: Boolean(body.vip), creditLimit: wallet.creditLimit, graceDays: Number(body.graceDays), dailyInterestBps: Number(body.dailyInterestBps), version: wallet.version }))
    }

    if (method === 'PATCH' && /^\/admin\/wallets\/\d+\/status$/.test(path)) {
      if (body.expectedVersion !== wallet.version) return send(fail(409, 'VERSION_CONFLICT', '版本已过期'))
      if (!['ACTIVE', 'RESTRICTED'].includes(body.status)) return send(fail(400, 'VALIDATION_ERROR', '状态不合法'))
      wallet.status = body.status
      wallet.version += 1
      return send(ok(wallet))
    }

    // —— 结算 / 退款 ——
    if (method === 'POST' && /^\/orders\/\d+\/checkout-quotes$/.test(path)) {
      const points = Number(body.pointsToUse || 0)
      if (!Number.isInteger(points) || points < 0) return send(fail(400, 'VALIDATION_ERROR', '积分需为非负整数'))
      if (points > pointsOverview.availablePoints) return send(fail(409, 'INSUFFICIENT_POINTS', '可用积分不足'))
      const orderId = Number(path.split('/')[2])
      const orderAmount = '18.50'
      const discount = Math.min(points / 100, cents(orderAmount) / 100 * 0.2)
      const payable = (cents(orderAmount) - Math.round(discount * 100)) / 100
      return send(ok({ quoteId: nextId('qt'), orderId, orderAmount, pointsToUse: points, pointsDiscount: money(Math.round(discount * 100)), payableAmount: money(cents(payable)), ruleVersion: 4, expiresAt: new Date(Date.now() + 300000).toISOString() }, 201))
    }

    if (method === 'POST' && /^\/orders\/\d+\/payments$/.test(path)) {
      if (body.method !== 'WALLET') return send(fail(400, 'VALIDATION_ERROR', '仅支持 WALLET'))
      const orderId = Number(path.split('/')[2])
      if (!body.quoteId) return send(fail(404, 'RESOURCE_NOT_FOUND', '报价不存在'))
      return send(ok({ paymentId: nextId('pay'), orderId, orderStatus: 'CREATED', paymentStatus: 'PAID', orderAmount: '18.50', pointsUsed: 100, pointsDiscount: '1.00', paidAmount: '17.50', walletTransactionId: nextId('txn'), paidAt: now() }, 201))
    }

    if (method === 'POST' && /^\/orders\/\d+\/confirm$/.test(path)) {
      const orderId = Number(path.split('/')[2])
      return send(ok({ orderId, status: 'COMPLETED', settlementTransactionId: nextId('txn'), pointsEventId: nextId('evt') }, 201))
    }

    if (method === 'POST' && /^\/orders\/\d+\/refunds$/.test(path)) {
      const orderId = Number(path.split('/')[2])
      const amount = parseAmount(body.amount)
      if (!amount) return send(fail(400, 'VALIDATION_ERROR', '金额不合法'))
      if (!String(body.reason || '').trim()) return send(fail(400, 'VALIDATION_ERROR', '原因必填'))
      const refund = {
        refundId: nextId('rf'),
        orderId,
        status: 'PENDING',
        amount: money(amount),
        reason: String(body.reason),
        walletRefundedAmount: '0.00',
        pointsReturned: 0,
        refundTransactionId: null,
        createdAt: now(),
        handledAt: null,
      }
      refunds.unshift(refund)
      return send(ok(refund, 201))
    }

    const refundList = (scope) => {
      const status = url.searchParams.get('status')
      const orderId = url.searchParams.get('orderId')
      let list = refunds
      if (scope === 'merchant') list = list.filter((r) => [18, 21, 22].includes(r.orderId))
      if (scope === 'admin') list = refunds
      if (status) list = list.filter((r) => r.status === status)
      if (orderId) list = list.filter((r) => String(r.orderId) === orderId)
      return send(ok(page(list, Number(url.searchParams.get('page') || 1), Number(url.searchParams.get('size') || 20))))
    }

    if (method === 'GET' && path === '/refunds') return refundList('customer')
    if (method === 'GET' && path === '/merchant/refunds') return refundList('merchant')
    if (method === 'GET' && path === '/admin/refunds') return refundList('admin')

    if (method === 'GET' && path.startsWith('/refunds/')) {
      const item = refunds.find((r) => r.refundId === path.split('/').pop())
      return item ? send(ok(item)) : send(fail(404, 'RESOURCE_NOT_FOUND', '退款不存在'))
    }

    const decide = () => {
      const refund = refunds.find((r) => r.refundId === path.split('/').pop())
      if (!refund) return send(fail(404, 'RESOURCE_NOT_FOUND', '退款不存在'))
      if (refund.status !== 'PENDING') return send(fail(409, 'BUSINESS_CONFLICT', '该退款已处理'))
      if (!['APPROVED', 'REJECTED'].includes(body.status)) return send(fail(400, 'VALIDATION_ERROR', '决策需为 APPROVED/REJECTED'))
      refund.status = body.status
      refund.handledAt = now()
      if (body.status === 'APPROVED') {
        refund.walletRefundedAmount = refund.amount
        refund.pointsReturned = Math.round(cents(refund.amount) / 10)
        refund.refundTransactionId = nextId('txn')
        transactions.unshift(txn('REFUND', refund.amount, 'SUCCEEDED', { businessId: refund.refundId, fromWalletId: null }))
      }
      return send(ok(refund))
    }

    if (method === 'PATCH' && path.startsWith('/merchant/refunds/')) return decide('/merchant/refunds/')
    if (method === 'PATCH' && path.startsWith('/admin/refunds/')) return decide('/admin/refunds/')

    // —— 积分 ——
    if (method === 'GET' && path === '/points/me') return send(ok(pointsOverview))
    if (method === 'GET' && path === '/points/me/entries') {
      const type = url.searchParams.get('type')
      const list = type ? pointsEntries.filter((e) => e.type === type) : pointsEntries
      return send(ok(page(list, Number(url.searchParams.get('page') || 1), Number(url.searchParams.get('size') || 20))))
    }
    if (method === 'GET' && path === '/points/me/lots') return send(ok(page(lots)))
    // —— 红包卡券 ——
    if (method === 'GET' && path === '/coupons') {
      const status = url.searchParams.get('status')
      let list = coupons.map(couponView)
      if (status) list = list.filter((c) => c.status === status)
      // 未使用按到期时间升序，已用/过期按时间倒序
      list.sort((a, b) => (a.status === 'UNUSED' ? String(a.expiresAt).localeCompare(String(b.expiresAt)) : String(b.createdAt).localeCompare(String(a.createdAt))))
      return send(ok(page(list, Number(url.searchParams.get('page') || 1), Number(url.searchParams.get('size') || 20))))
    }

    if (method === 'POST' && /^\/coupons\/[^/]+\/use$/.test(path)) {
      const couponId = decodeURIComponent(path.split('/')[2])
      const coupon = coupons.find((c) => c.couponId === couponId)
      if (!coupon) return send(fail(404, 'RESOURCE_NOT_FOUND', '红包不存在'))
      if (couponStatus(coupon) === 'USED') return send(fail(409, 'BUSINESS_CONFLICT', '红包已使用'))
      if (couponStatus(coupon) === 'EXPIRED') return send(fail(409, 'BUSINESS_CONFLICT', '红包已过期'))
      if (body.orderId == null) return send(fail(400, 'VALIDATION_ERROR', '缺少订单号'))
      coupon.status = 'USED'
      coupon.usedOrderId = Number(body.orderId)
      coupon.usedAt = now()
      return send(ok(couponView(coupon)))
    }

    if (method === 'GET' && path === '/points/mall/items') return send(ok(page(mallItems.filter((i) => i.enabled))))
    if (method === 'GET' && path === '/points/mall/redemptions') return send(ok(page(redemptions)))

    if (method === 'POST' && path === '/points/mall/redemptions') {
      const item = mallItems.find((i) => i.itemId === body.itemId)
      if (!item) return send(fail(404, 'RESOURCE_NOT_FOUND', '商品不存在'))
      const qty = Number(body.quantity)
      if (!Number.isInteger(qty) || qty < 1) return send(fail(400, 'VALIDATION_ERROR', '数量需为正整数'))
      if (!item.enabled || item.stock < qty) return send(fail(409, 'BUSINESS_CONFLICT', '商品已下架或库存不足'))
      const cost = item.pointsPrice * qty
      if (cost > pointsOverview.availablePoints) return send(fail(409, 'INSUFFICIENT_POINTS', '积分不足'))
      item.stock -= qty
      item.version += 1
      pointsOverview.availablePoints -= cost
      const record = { id: nextId('red'), itemId: item.itemId, itemName: item.name, quantity: qty, usedPoints: cost, status: 'SUCCEEDED', createdAt: now() }
      redemptions.unshift(record)
      pointsEntries.unshift({ id: nextId('pe'), type: 'SPEND', delta: -cost, balanceAfter: pointsOverview.availablePoints, businessId: item.itemId, ruleVersion: 1, createdAt: now() })
      // 红包类商品兑换成功后直接发券
      if (item.kind === 'COUPON') {
        const coupon = {
          couponId: nextId('cp'),
          title: item.name,
          amount: item.couponAmount,
          minSpend: item.minSpend,
          status: 'UNUSED',
          source: 'POINTS',
          expiresAt: new Date(Date.now() + Number(item.validDays || 30) * 86400000).toISOString(),
          createdAt: now(),
        }
        coupons.unshift(coupon)
        record.coupon = couponView(coupon)
      }
      return send(ok(record, 201))
    }

    // —— 管理员 · 积分 ——
    if (method === 'GET' && path === '/admin/point-rules') {
      const kind = url.searchParams.get('kind')
      const channel = url.searchParams.get('channel')
      let list = pointRules
      if (kind) list = list.filter((r) => r.kind === kind)
      if (channel) list = list.filter((r) => r.channel === channel)
      return send(ok(page(list)))
    }

    if (method === 'POST' && path === '/admin/point-rules') {
      const { kind, channel, config } = body
      const allowed = { EARN: ['ORDER_COMPLETED', 'REVIEW_PUBLISHED', 'CAMPAIGN_COMPLETED'], REDEEM: ['ORDER_CHECKOUT'] }
      if (!allowed[kind] || !allowed[kind].includes(channel)) return send(fail(400, 'VALIDATION_ERROR', '类型与渠道不匹配'))
      if (!config || typeof config !== 'object') return send(fail(400, 'VALIDATION_ERROR', '缺少配置'))
      const rule = {
        ruleId: nextId('pr'),
        version: 1,
        kind,
        channel,
        enabled: body.enabled !== false,
        effectiveFrom: body.effectiveFrom,
        effectiveTo: body.effectiveTo ?? null,
        priority: Number(body.priority || 0),
        config,
      }
      pointRules.unshift(rule)
      return send(ok(rule, 201))
    }

    if (method === 'PATCH' && /^\/admin\/point-rules\//.test(path)) {
      const rule = pointRules.find((r) => r.ruleId === path.split('/').pop())
      if (!rule) return send(fail(404, 'RESOURCE_NOT_FOUND', '规则不存在'))
      if (body.expectedVersion !== rule.version) return send(fail(409, 'VERSION_CONFLICT', '版本已过期'))
      rule.enabled = Boolean(body.enabled)
      rule.version += 1
      return send(ok(rule))
    }

    if (method === 'POST' && path === '/admin/points/mall/items') {
      if (!String(body.name || '').trim() || String(body.name).length > 80) return send(fail(400, 'VALIDATION_ERROR', '名称需为 1–80 字符'))
      const price = Number(body.pointsPrice)
      const stock = Number(body.stock)
      if (!Number.isInteger(price) || price < 1) return send(fail(400, 'VALIDATION_ERROR', '积分单价需为正整数'))
      if (!Number.isInteger(stock) || stock < 0) return send(fail(400, 'VALIDATION_ERROR', '库存需为非负整数'))
      const item = { itemId: nextId('item'), name: String(body.name).trim(), pointsPrice: price, stock, enabled: body.enabled !== false, version: 1 }
      mallItems.push(item)
      return send(ok(item, 201))
    }

    if (method === 'PATCH' && /^\/admin\/points\/mall\/items\//.test(path)) {
      const item = mallItems.find((i) => i.itemId === path.split('/').pop())
      if (!item) return send(fail(404, 'RESOURCE_NOT_FOUND', '商品不存在'))
      if (body.expectedVersion !== item.version) return send(fail(409, 'VERSION_CONFLICT', '版本已过期'))
      item.name = body.name ?? item.name
      item.pointsPrice = body.pointsPrice ?? item.pointsPrice
      item.stock = body.stock ?? item.stock
      item.enabled = body.enabled ?? item.enabled
      item.version += 1
      return send(ok(item))
    }

    // —— 管理员 · 监控 ——
    if (method === 'GET' && path === '/admin/api-metrics') {
      const methodFilter = url.searchParams.get('method')
      const routeFilter = url.searchParams.get('route')
      let list = metricRows()
      if (methodFilter) list = list.filter((r) => r.method === methodFilter)
      if (routeFilter) list = list.filter((r) => r.route === routeFilter)
      return send(ok(page(list, Number(url.searchParams.get('page') || 1), Number(url.searchParams.get('size') || 20))))
    }

    if (method === 'GET' && path === '/admin/api-alert-rules') return send(ok(page(alertRules)))

    if (method === 'POST' && path === '/admin/api-alert-rules') {
      const threshold = Number(body.threshold)
      const cooldown = Number(body.cooldownSeconds)
      if (!body.route || !body.method) return send(fail(400, 'VALIDATION_ERROR', '方法与路由必填'))
      if (!Number.isInteger(threshold) || threshold < 1) return send(fail(400, 'VALIDATION_ERROR', '阈值需为正整数'))
      if (!Number.isInteger(cooldown) || cooldown < 1 || cooldown > 86400) return send(fail(400, 'VALIDATION_ERROR', '冷却需为 1–86400 秒'))
      const channels = body.channels || []
      if (!channels.length) return send(fail(400, 'VALIDATION_ERROR', '至少一个通道'))
      if (alertRules.some((r) => r.enabled && r.method === body.method && r.route === body.route && r.metric === 'TPS')) {
        return send(fail(409, 'BUSINESS_CONFLICT', '相同方法、路由与指标已有启用规则'))
      }
      const rule = { ruleId: nextId('ar'), version: 1, method: body.method, route: body.route, metric: 'TPS', threshold, cooldownSeconds: cooldown, channels, enabled: body.enabled !== false }
      alertRules.unshift(rule)
      return send(ok(rule, 201))
    }

    if (method === 'PATCH' && /^\/admin\/api-alert-rules\//.test(path)) {
      const rule = alertRules.find((r) => r.ruleId === path.split('/').pop())
      if (!rule) return send(fail(404, 'RESOURCE_NOT_FOUND', '规则不存在'))
      if (body.expectedVersion !== rule.version) return send(fail(409, 'VERSION_CONFLICT', '版本已过期'))
      Object.assign(rule, {
        method: body.method ?? rule.method,
        route: body.route ?? rule.route,
        threshold: Number(body.threshold ?? rule.threshold),
        cooldownSeconds: Number(body.cooldownSeconds ?? rule.cooldownSeconds),
        channels: body.channels ?? rule.channels,
        enabled: body.enabled ?? rule.enabled,
        version: rule.version + 1,
      })
      return send(ok(rule))
    }

    if (method === 'GET' && path === '/admin/api-alert-events') {
      const ruleId = url.searchParams.get('ruleId')
      const list = ruleId ? alertEvents.filter((e) => e.ruleId === ruleId) : alertEvents
      return send(ok(page(list)))
    }

    // —— 评价图片 ——
    if (method === 'POST' && path === '/reviews/images') {
      const files = parseMultipart(rawBody, req.headers['content-type'])
      const file = files[0]
      if (!file) return send(fail(400, 'VALIDATION_ERROR', '未收到图片文件', { fieldErrors: { file: '请选择一张图片' } }))
      if (file.data.length > 5 * 1024 * 1024) return send(fail(400, 'FILE_TOO_LARGE', '图片不能超过 5MB'))
      if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.mime)) {
        return send(fail(400, 'UNSUPPORTED_IMAGE_TYPE', '仅支持 JPG / PNG / WebP'))
      }
      const ext = file.mime.split('/')[1].replace('jpeg', 'jpg')
      const name = `up_${Date.now()}_${Math.random().toString(36).slice(2, 8)}.${ext}`
      uploads.set(name, { mime: file.mime, data: file.data })
      return send(ok({ url: `/api/v2/uploads/${name}` }, 201))
    }

    if (method === 'GET' && path.startsWith('/uploads/')) {
      const name = decodeURIComponent(path.slice('/uploads/'.length))
      const file = uploads.get(name)
      if (!file) {
        res.writeHead(404, { 'access-control-allow-origin': '*' })
        res.end()
        return
      }
      res.writeHead(200, {
        'content-type': file.mime,
        'cache-control': 'public, max-age=3600',
        'access-control-allow-origin': '*',
      })
      res.end(file.data)
      return
    }

    if (method === 'GET' && path === '/orders/review-status') {
      const ids = String(url.searchParams.get('orderIds') || '')
        .split(',')
        .map((v) => Number(v.trim()))
        .filter((v) => Number.isInteger(v) && v > 0)
      const map = {}
      const syntheticCompletedAt = new Date(Date.now() - 2 * 86400000).toISOString()
      ids.forEach((id) => {
        const review = reviews.find((r) => r.orderId === id)
        map[id] = review
          ? { reviewed: true, reviewId: review.reviewId, completedAt: null }
          : { reviewed: false, reviewId: null, completedAt: syntheticCompletedAt }
      })
      return send(ok(map))
    }

    // —— 评价（顾客侧）——
    const shopReviews = path.match(/^\/shops\/(\d+)\/reviews$/)
    if (method === 'GET' && shopReviews) {
      const shopId = Number(shopReviews[1])
      const p = Number(url.searchParams.get('page') || 1)
      const s = Number(url.searchParams.get('size') || 10)
      const score = Number(url.searchParams.get('score') || 0)
      const all = reviews
        .filter((r) => r.shopId === shopId && (!score || r.score === score))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      return send(ok({ summary: reviewSummary(shopId), ...page(all, p, s) }))
    }

    if (method === 'GET' && path === '/reviews/tags') {
      return send(ok(REVIEW_TAGS))
    }

    const orderReviewPath = path.match(/^\/orders\/(\d+)\/review$/)
    if (orderReviewPath) {
      const orderId = Number(orderReviewPath[1])
      if (method === 'GET') {
        return send(ok(reviews.find((r) => r.orderId === orderId) || null))
      }
      if (method === 'POST') {
        const score = Number(body.score)
        const content = String(body.content || '').trim()
        if (!Number.isInteger(score) || score < 1 || score > 5) {
          return send(fail(400, 'VALIDATION_ERROR', '评分需为 1–5 星'))
        }
        if (content.length < 5 || content.length > 500) {
          return send(fail(400, 'VALIDATION_ERROR', '评价内容需 5–500 字'))
        }
        if (reviews.some((r) => r.orderId === orderId)) {
          return send(fail(409, 'BUSINESS_CONFLICT', '该订单已评价'))
        }
        const review = {
          reviewId: nextId('rv'),
          orderId,
          shopId: Number(body.shopId) || 17,
          userId: 9001,
          userName: body.anonymous ? '匿名用户' : 'demo',
          score,
          tags: Array.isArray(body.tags) ? body.tags.slice(0, 5) : [],
          content,
          anonymous: !!body.anonymous,
          images: Array.isArray(body.images) ? body.images.slice(0, 3) : [],
          createdAt: now(),
          reply: null,
        }
        reviews.unshift(review)
        return send(ok(review, 201))
      }
    }

    // —— 评价（商家侧）——
    if (method === 'GET' && path === '/merchant/reviews') {
      const shopId = Number(url.searchParams.get('shopId') || 17)
      const p = Number(url.searchParams.get('page') || 1)
      const s = Number(url.searchParams.get('size') || 10)
      const pending = url.searchParams.get('pending') === 'true'
      const score = Number(url.searchParams.get('score') || 0)
      const all = reviews
        .filter((r) => r.shopId === shopId && (!pending || !r.reply) && (!score || r.score === score))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      return send(ok({ summary: reviewSummary(shopId), ...page(all, p, s) }))
    }

    const replyPath = path.match(/^\/merchant\/reviews\/([^/]+)\/reply$/)
    if (method === 'POST' && replyPath) {
      const review = reviews.find((r) => r.reviewId === replyPath[1])
      if (!review) return send(fail(404, 'RESOURCE_NOT_FOUND', '评价不存在'))
      const content = String(body.content || '').trim()
      if (!content || content.length > 200) {
        return send(fail(400, 'VALIDATION_ERROR', '回复需为 1–200 字'))
      }
      review.reply = { content, createdAt: now() }
      return send(ok(review))
    }

    // —— 聊天室 ——
    if (method === 'GET' && path === '/chat/conversations') {
      const role = url.searchParams.get('role') || 'CUSTOMER'
      const list = conversations
        .filter((c) => (role === 'MERCHANT' ? c.peerRole === 'MERCHANT' : role === 'RIDER' ? c.peerRole === 'RIDER' : true))
        .sort((a, b) => b.lastAt.localeCompare(a.lastAt))
      return send(ok(page(list)))
    }

    if (method === 'POST' && path === '/chat/conversations') {
      const orderId = Number(body.orderId)
      const peerRole = body.peerRole === 'RIDER' ? 'RIDER' : 'MERCHANT'
      const shopId = Number(body.shopId) || 17
      const riderId = body.riderId || 'rider_1'
      if (!Number.isInteger(orderId) || orderId < 1) {
        return send(fail(400, 'VALIDATION_ERROR', 'orderId 不合法'))
      }
      // 会话身份 = 对端身份（商家看店铺、骑手看骑手），与订单无关；
      // 同一商家/骑手的多个订单复用同一个会话，只是把「最近订单」更新一下。
      const peerKey = (c) =>
        c.peerRole === 'RIDER' ? `RIDER:${c.riderId || 'rider_1'}` : `MERCHANT:${c.shopId}`
      const wanted = peerRole === 'RIDER' ? `RIDER:${riderId}` : `MERCHANT:${shopId}`
      let conv = conversations.find((c) => peerKey(c) === wanted)
      let created = false

      if (!conv) {
        created = true
        conv = {
          id: nextId('cv'),
          orderId,
          orderNo: body.orderNo || `ORDER${orderId}`,
          shopId,
          shopName: body.shopName || SHOP_NAMES[shopId] || '商家',
          peerRole,
          peerName: peerRole === 'RIDER' ? (body.peerName || '骑手 王师傅') : (body.shopName || SHOP_NAMES[shopId] || '商家'),
          riderId: peerRole === 'RIDER' ? riderId : undefined,
          online: true,
          unread: 0,
          lastMessage: '会话已创建，发条消息试试',
          lastAt: now(),
        }
        conversations.unshift(conv)
        chatMessages[conv.id] = [{
          id: nextId('msg'),
          senderRole: peerRole,
          senderName: conv.peerName,
          content: '您好，请问有什么可以帮您？',
          createdAt: now(),
        }]
      } else {
        // 复用：只更新最近订单上下文，历史消息保留（跨订单是同一段对话）
        conv.orderId = orderId
        conv.orderNo = body.orderNo || conv.orderNo
        conv.shopId = shopId
        if (peerRole === 'RIDER') conv.riderId = riderId
      }
      return send(ok({ ...conv, reused: !created }), created ? 201 : 200)
    }

    const chatDetail = path.match(/^\/chat\/conversations\/([^/]+)$/)
    if (method === 'GET' && chatDetail) {
      const conv = conversations.find((c) => c.id === chatDetail[1])
      return conv ? send(ok(conv)) : send(fail(404, 'RESOURCE_NOT_FOUND', '会话不存在'))
    }

    const chatMessagesPath = path.match(/^\/chat\/conversations\/([^/]+)\/messages$/)
    if (chatMessagesPath) {
      const conv = conversations.find((c) => c.id === chatMessagesPath[1])
      if (!conv) return send(fail(404, 'RESOURCE_NOT_FOUND', '会话不存在'))
      if (method === 'GET') {
        const afterId = url.searchParams.get('afterId')
        const all = chatMessages[conv.id] || []
        if (!afterId) return send(ok(page(all, 1, 200)))
        const idx = all.findIndex((m) => m.id === afterId)
        return send(ok(page(idx >= 0 ? all.slice(idx + 1) : all, 1, 200)))
      }
      if (method === 'POST') {
        const content = String(body.content || '').trim()
        if (!content || content.length > 500) {
          return send(fail(400, 'VALIDATION_ERROR', '消息需为 1–500 字'))
        }
        const senderRole = body.role === 'MERCHANT' || body.role === 'RIDER' ? body.role : 'CUSTOMER'
        const msg = pushChatMessage(conv, senderRole, content)
        conv.unread = 0
        // 顾客发消息后，商家/骑手 1.8s 自动回一条，演示“对方正在回复”的实时感。
        if (senderRole === 'CUSTOMER') {
          setTimeout(() => {
            const pool = AUTO_REPLIES[conv.peerRole]
            pushChatMessage(conv, conv.peerRole, pool[Math.floor(Math.random() * pool.length)])
            conv.unread += 1
          }, 1800)
        }
        return send(ok(msg), 201)
      }
    }

    const readPath = path.match(/^\/chat\/conversations\/([^/]+)\/read$/)
    if (method === 'POST' && readPath) {
      const conv = conversations.find((c) => c.id === readPath[1])
      if (!conv) return send(fail(404, 'RESOURCE_NOT_FOUND', '会话不存在'))
      conv.unread = 0
      return send(ok({ unread: 0 }))
    }

    if (method === 'GET' && path === '/chat/unread-count') {
      const role = url.searchParams.get('role') || 'CUSTOMER'
      const list = conversations.filter((c) => (role === 'MERCHANT' ? c.peerRole === 'MERCHANT' : role === 'RIDER' ? c.peerRole === 'RIDER' : true))
      return send(ok({ total: list.reduce((sum, c) => sum + c.unread, 0) }))
    }

    return send(fail(404, 'RESOURCE_NOT_FOUND', `mock 未实现：${method} ${path}`))
  } catch (error) {
    return send(fail(500, 'INTERNAL_ERROR', error.message))
  }
})

server.listen(PORT, () => {
  console.log(`V2 mock listening on http://127.0.0.1:${PORT}`)
})
