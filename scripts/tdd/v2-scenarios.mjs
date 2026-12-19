import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { test } from 'node:test'
import { routes } from './v2-routes.mjs'

const routeById = new Map(routes.map(route => [route.id, route]))
const byId = id => {
  assert.ok(routeById.has(id), '未知接口编号 ' + id)
  return routeById.get(id)
}
const cents = value => {
  assert.match(value, /^\d+\.\d{2}$/)
  return BigInt(value.replace('.', ''))
}

// 每条场景维护预期结果。环境只提供触发条件、身份和待观察资源。
const conflicts = [
  ['W01-NO-WALLET', 'W01', 404, 'RESOURCE_NOT_FOUND'],
  ['W02-NO-WALLET', 'W02', 404, 'RESOURCE_NOT_FOUND'],
  ['W03-FOREIGN', 'W03', 403, 'FORBIDDEN'],
  ['W04-NO-WALLET', 'W04', 404, 'RESOURCE_NOT_FOUND'],
  ['W04-RESTRICTED', 'W04', 409, 'WALLET_RESTRICTED'],
  ['W04-UNAVAILABLE', 'W04', 503, 'SERVICE_UNAVAILABLE'],
  ['W05-NO-WALLET', 'W05', 404, 'RESOURCE_NOT_FOUND'],
  ['W05-RESTRICTED', 'W05', 409, 'WALLET_RESTRICTED'],
  ['W05-INSUFFICIENT', 'W05', 409, 'INSUFFICIENT_FUNDS'],
  ['W05-NET-ZERO', 'W05', 409, 'BUSINESS_CONFLICT'],
  ['W05-UNAVAILABLE', 'W05', 503, 'SERVICE_UNAVAILABLE'],
  ['W06-FOREIGN', 'W06', 403, 'FORBIDDEN'],
  ['W07-SELF', 'W07', 400, 'VALIDATION_ERROR'],
  ['W07-RESTRICTED-FROM', 'W07', 409, 'WALLET_RESTRICTED'],
  ['W07-RESTRICTED-TO', 'W07', 409, 'WALLET_RESTRICTED'],
  ['W07-INSUFFICIENT', 'W07', 409, 'INSUFFICIENT_FUNDS'],
  ['W08-NO-WALLET', 'W08', 404, 'RESOURCE_NOT_FOUND'],
  ['W08-NO-DEBT', 'W08', 409, 'BUSINESS_CONFLICT'],
  ['W08-OVERPAY', 'W08', 409, 'BUSINESS_CONFLICT'],
  ['W08-INSUFFICIENT', 'W08', 409, 'INSUFFICIENT_FUNDS'],
  ['W10-DUPLICATE-EFFECTIVE-TIME', 'W10', 409, 'BUSINESS_CONFLICT'],
  ['W11-STALE', 'W11', 409, 'VERSION_CONFLICT'],
  ['W11-LIMIT-BELOW-DEBT', 'W11', 409, 'BUSINESS_CONFLICT'],
  ['W12-STALE', 'W12', 409, 'VERSION_CONFLICT'],
  ['O01-FOREIGN', 'O01', 403, 'FORBIDDEN'],
  ['O01-OVER-LIMIT', 'O01', 400, 'VALIDATION_ERROR'],
  ['O01-ROUNDS-TO-ZERO', 'O01', 400, 'VALIDATION_ERROR'],
  ['O01-PAID', 'O01', 409, 'BUSINESS_CONFLICT'],
  ['O01-DEADLINE', 'O01', 409, 'BUSINESS_CONFLICT'],
  ['O01-CANCELLED', 'O01', 409, 'BUSINESS_CONFLICT'],
  ['O01-LEGACY', 'O01', 409, 'BUSINESS_CONFLICT'],
  ['O01-POINTS', 'O01', 409, 'INSUFFICIENT_POINTS'],
  ['O01-NO-REDEEM-RULE', 'O01', 503, 'SERVICE_UNAVAILABLE'],
  ['O02-FOREIGN', 'O02', 403, 'FORBIDDEN'],
  ['O02-QUOTE-MISSING', 'O02', 404, 'RESOURCE_NOT_FOUND'],
  ['O02-WALLET-MISSING', 'O02', 404, 'RESOURCE_NOT_FOUND'],
  ['O02-QUOTE-EXPIRED', 'O02', 409, 'QUOTE_EXPIRED'],
  ['O02-QUOTE-WRONG-ORDER', 'O02', 409, 'QUOTE_EXPIRED'],
  ['O02-PAID-DIFFERENT-KEY', 'O02', 409, 'BUSINESS_CONFLICT'],
  ['O02-CANCELLED', 'O02', 409, 'BUSINESS_CONFLICT'],
  ['O02-RESTRICTED', 'O02', 409, 'WALLET_RESTRICTED'],
  ['O02-POINTS-EXPIRED', 'O02', 409, 'INSUFFICIENT_POINTS'],
  ['O02-POINTS-SPENT', 'O02', 409, 'INSUFFICIENT_POINTS'],
  ['O02-NON-VIP-FUNDS', 'O02', 409, 'INSUFFICIENT_FUNDS'],
  ['O02-VIP-LIMIT', 'O02', 409, 'INSUFFICIENT_FUNDS'],
  ['O03-FOREIGN', 'O03', 403, 'FORBIDDEN'],
  ['O03-NOT-DELIVERED', 'O03', 409, 'BUSINESS_CONFLICT'],
  ['O03-COMPLETED', 'O03', 409, 'BUSINESS_CONFLICT'],
  ['O03-LEGACY', 'O03', 409, 'BUSINESS_CONFLICT'],
  ['O03-LEDGER-MISSING', 'O03', 500, 'INTERNAL_ERROR'],
  ['O03-FROZEN-MISMATCH', 'O03', 500, 'INTERNAL_ERROR'],
  ['O04-FOREIGN', 'O04', 403, 'FORBIDDEN'],
  ['O04-UNPAID', 'O04', 409, 'BUSINESS_CONFLICT'],
  ['O04-LEGACY', 'O04', 409, 'BUSINESS_CONFLICT'],
  ['O04-OVER-LIMIT', 'O04', 409, 'BUSINESS_CONFLICT'],
  ['O08-FOREIGN-CUSTOMER', 'O08', 403, 'FORBIDDEN'],
  ['O08-FOREIGN-MERCHANT', 'O08', 403, 'FORBIDDEN'],
  ['O09-FOREIGN', 'O09', 403, 'FORBIDDEN'],
  ['O09-FINAL', 'O09', 409, 'BUSINESS_CONFLICT'],
  ['O09-NO-FUNDS', 'O09', 409, 'INSUFFICIENT_FUNDS'],
  ['O09-LEDGER-MISMATCH', 'O09', 500, 'INTERNAL_ERROR'],
  ['O10-FINAL', 'O10', 409, 'BUSINESS_CONFLICT'],
  ['O10-NO-FUNDS', 'O10', 409, 'INSUFFICIENT_FUNDS'],
  ['O10-LEDGER-MISMATCH', 'O10', 500, 'INTERNAL_ERROR'],
  ['P05-OVERFLOW', 'P05', 400, 'VALIDATION_ERROR'],
  ['P05-DISABLED', 'P05', 409, 'BUSINESS_CONFLICT'],
  ['P05-STOCK', 'P05', 409, 'BUSINESS_CONFLICT'],
  ['P05-INSUFFICIENT', 'P05', 409, 'INSUFFICIENT_POINTS'],
  ['P09-STALE', 'P09', 409, 'VERSION_CONFLICT'],
  ['P11-STALE', 'P11', 409, 'VERSION_CONFLICT'],
  ['M01-UNAVAILABLE', 'M01', 503, 'SERVICE_UNAVAILABLE'],
  ['M03-EMAIL-UNCONFIGURED', 'M03', 400, 'VALIDATION_ERROR'],
  ['M03-DUPLICATE', 'M03', 409, 'BUSINESS_CONFLICT'],
  ['M04-EMAIL-UNCONFIGURED', 'M04', 400, 'VALIDATION_ERROR'],
  ['M04-DUPLICATE', 'M04', 409, 'BUSINESS_CONFLICT'],
  ['M04-STALE', 'M04', 409, 'VERSION_CONFLICT'],
  ['M05-UNAVAILABLE', 'M05', 503, 'SERVICE_UNAVAILABLE'],
]

export function registerV2Scenarios({ fixture, request, failure, success, envelope, v1 }) {
  const send = async (id, options = {}) => {
    const route = byId(id)
    return success(route, await request(route, options), options)
  }

  test('W-FLOW 转账双方余额、流水、同键重放与拒绝回滚', async () => {
    const body = { amount: '10.00', channel: 'SIMULATED' }
    const recharge = await send('W04', { body })
    assert.equal(recharge.status, 'SUCCEEDED')
    assert.equal(recharge.amount, '10.00')
    const customerBefore = await send('W01')
    const merchantBefore = await send('W01', { role: 'MERCHANT' })
    const transfer = { recipientWalletId: merchantBefore.walletId, amount: '1.00' }
    const options = { body: transfer, key: randomUUID() }
    const transaction = await send('W07', options)
    assert.equal(transaction.type, 'TRANSFER')
    assert.equal(transaction.fromWalletId, customerBefore.walletId)
    assert.equal(transaction.toWalletId, merchantBefore.walletId)
    assert.equal(transaction.amount, '1.00')
    assert.deepEqual(await send('W07', options), transaction)
    failure(await request(byId('W07'), { ...options, body: { ...transfer, amount: '2.00' } }), 409, 'IDEMPOTENCY_CONFLICT')
    const customerAfter = await send('W01')
    const merchantAfter = await send('W01', { role: 'MERCHANT' })
    assert.equal(cents(customerBefore.availableAmount) - cents(customerAfter.availableAmount), 100n)
    assert.equal(cents(merchantAfter.availableAmount) - cents(merchantBefore.availableAmount), 100n)
    for (const role of ['CUSTOMER', 'MERCHANT']) {
      const opts = { role, ids: { transactionId: transaction.id } }
      const stored = await send('W03', opts)
      assert.equal(stored.id, transaction.id)
      assert.equal(stored.amount, '1.00')
      const history = await send('W02', { role, query: { type: 'TRANSFER' } })
      assert.equal(history.items.filter(row => row.id === transaction.id).length, 1)
    }
  })

  test('W-FLOW 管理员发布规则、限制钱包、调整授信和提现到账', async () => {
    const wallet = await send('W01')
    const ids = { walletId: wallet.walletId }
    const policy = await send('W11', { ids, body: { ...byId('W11').body, expectedVersion: wallet.version } })
    const restrict = { ids, body: { status: 'RESTRICTED', reason: '测试', expectedVersion: policy.version } }
    const restricted = await send('W12', restrict)
    failure(await request(byId('W12'), restrict), 409, 'VERSION_CONFLICT')
    failure(await request(byId('W04')), 409, 'WALLET_RESTRICTED')
    await send('W12', { ids, body: { status: 'ACTIVE', reason: '恢复', expectedVersion: restricted.version } })
    const rule = { ...byId('W10').body, effectiveFrom: new Date(Date.now() - 1000).toISOString(), withdrawFeeBps: 100 }
    const published = await send('W10', { body: rule })
    failure(await request(byId('W10'), { body: rule }), 409, 'BUSINESS_CONFLICT')
    const deposit = await send('W04', { body: { amount: '1000.00', channel: 'SIMULATED' } })
    assert.equal(deposit.ruleVersion, published.version)
    assert.equal(deposit.bonusAmount, '100.00')
    const result = await send('W05', { body: { amount: '10.00', channel: 'SIMULATED' } })
    assert.equal(result.status, 'PENDING')
    assert.equal(result.feeAmount, '0.10')
    const query = { ids: { withdrawalId: result.id } }
    failure(await request(byId('W06'), { ...query, role: 'MERCHANT' }), 403, 'FORBIDDEN')
    let final = result
    for (let i = 0; i < 40 && final.status === 'PENDING'; i++) {
      await new Promise(resolve => setTimeout(resolve, 250))
      final = await send('W06', query)
    }
    assert.equal(final.status, 'SUCCEEDED')
    assert.equal((await send('W01')).frozenAmount, wallet.frozenAmount)
  })

  test('P-FLOW 商城管理、零积分查询与兑换失败不扣库存', async () => {
    const body = { name: 'TDD ' + randomUUID(), pointsPrice: 2147483647, stock: 1, enabled: true }
    const created = await send('P10', { body })
    const before = await send('P01')
    assert.ok(before.availablePoints < body.pointsPrice, '此场景要求积分低于商品兑换价')
    failure(await request(byId('P05'), { body: { itemId: created.itemId, quantity: 1 } }), 409, 'INSUFFICIENT_POINTS')
    assert.deepEqual(await send('P01'), before)
    const disabled = await send('P11', {
      ids: { itemId: created.itemId },
      body: { ...body, enabled: false, expectedVersion: created.version },
    })
    assert.equal(disabled.stock, 1)
    assert.equal(disabled.enabled, false)
    failure(await request(byId('P05'), { body: { itemId: created.itemId, quantity: 1 } }), 409, 'BUSINESS_CONFLICT')
    assert.equal((await send('P06')).items.some(row => row.itemId === created.itemId), false)
  })

  test('O-FLOW 钱包下单、冻结、配送、确认解冻和全额退款', async () => {
    await send('W04', { body: { amount: '30.00', channel: 'SIMULATED' } })
    const shop = envelope(await v1('GET', '/merchant/shop', 'MERCHANT'), 200, 0)
    const write = async (method, path, role, body) => envelope(await v1(method, path, role, body), 200, 0)
    await write('PATCH', '/shops/' + shop.id + '/status', 'MERCHANT', { status: 'OPEN' })
    await write('PATCH', '/shops/' + shop.id + '/business-hours', 'MERCHANT',
      { openingTime: '00:00:00', closingTime: '23:59:59.999999' })
    const category = await write('POST', '/shops/' + shop.id + '/categories', 'MERCHANT',
      { name: 'TDD-' + randomUUID().slice(0, 8), sort: 800 })
    const product = await write('POST', '/shops/' + shop.id + '/products', 'MERCHANT',
      { name: 'TDD-结算商品', categoryId: category.id, price: 18.50, stock: 2 })
    await write('PATCH', '/products/' + product.id + '/status', 'MERCHANT', { status: 'ON_SALE' })
    await write('POST', '/cart/items', 'CUSTOMER', { productId: product.id, quantity: 1 })
    const order = await write('POST', '/orders', 'CUSTOMER', {
      shopId: shop.id, recipientName: 'TDD 顾客', recipientPhone: '02285356000', deliveryAddress: '天津大学北洋园校区测试地址',
    })
    assert.equal(order.settlementMode, 'WALLET')
    const ids = { orderId: order.id }
    failure(await v1('POST', '/orders/' + order.id + '/pay', 'CUSTOMER'), 409, 'BUSINESS_CONFLICT')
    const quote = await send('O01', { ids, body: { pointsToUse: 0 } })
    assert.equal(quote.payableAmount, '18.50')
    const merchant = { role: 'MERCHANT' }
    const before = await send('W01', merchant)
    const payment = await send('O02', { ids, body: { quoteId: quote.quoteId, method: 'WALLET' } })
    assert.equal(payment.paymentStatus, 'PAID')
    assert.equal(payment.orderStatus, 'CREATED')
    assert.equal(payment.paidAmount, '18.50')
    const frozen = await send('W01', merchant)
    assert.equal(cents(frozen.frozenAmount) - cents(before.frozenAmount), 1850n)
    assert.equal(frozen.availableAmount, before.availableAmount)
    await write('POST', '/orders/' + order.id + '/accept', 'MERCHANT')
    await write('POST', '/rider/orders/' + order.id + '/claim', 'RIDER')
    await write('POST', '/rider/orders/' + order.id + '/deliver', 'RIDER')
    const completed = await send('O03', { ids })
    assert.equal(completed.status, 'COMPLETED')
    const settled = await send('W01', merchant)
    assert.equal(settled.frozenAmount, before.frozenAmount)
    assert.equal(cents(settled.availableAmount) - cents(before.availableAmount), 1850n)
    const refund = await send('O04', { ids, body: { amount: '18.50', reason: 'TDD 全额退款' } })
    assert.equal(refund.status, 'PENDING')
    const decided = await send('O09', { ids: { refundId: refund.refundId } })
    assert.equal(decided.status, 'APPROVED')
    assert.equal(decided.walletRefundedAmount, '18.50')
    assert.equal((await send('W01', merchant)).availableAmount, before.availableAmount)
  })

  test('M-FLOW 告警规则重复新增、停用与过期版本', async () => {
    const body = { method: 'GET', route: '/api/v1/business-categories', metric: 'TPS',
      threshold: 10, cooldownSeconds: 30, channels: ['LOG'], enabled: true }
    const created = await send('M03', { body })
    assert.equal(created.enabled, true)
    failure(await request(byId('M03'), { body }), 409, 'BUSINESS_CONFLICT')
    const ids = { ruleId: created.ruleId }
    const update = { ...body, enabled: false, expectedVersion: created.version }
    const disabled = await send('M04', { ids, body: update })
    assert.equal(disabled.enabled, false)
    assert.notEqual(disabled.version, created.version)
    failure(await request(byId('M04'), { ids, body: { ...update, enabled: true } }), 409, 'VERSION_CONFLICT')
  })

  async function read(probe) {
    const route = byId(probe.route)
    const data = await success(route, await request(route, probe.options), probe.options)
    return Object.fromEntries(probe.fields.map(field => {
      assert.ok(Object.hasOwn(data, field), '状态探针缺少字段 ' + field)
      return [field, data[field]]
    }))
  }

  for (const [name, id, status, code] of conflicts) {
    const setup = fixture.failures?.[name]
    test(name, { skip: !setup && '需要隔离环境中的业务状态夹具' }, async () => {
      if (byId(id).method !== 'GET' && status !== 503 && !setup.unobservable) {
        assert.ok(setup.probes?.length, '写操作拒绝后须验证账本、业务对象或列表未变')
      }
      const probes = setup.probes ?? []
      const before = await Promise.all(probes.map(read))
      failure(await request(byId(id), setup.options), status, code)
      assert.deepEqual(await Promise.all(probes.map(read)), before)
    })
  }

  for (const route of routes.filter(route => route.key)) {
    const setup = fixture.idempotency?.[route.id]
    test(route.id + ' 同键重放、异请求冲突、状态只更新一次', { skip: !setup && '需要独立幂等测试资源' }, async () => {
      const key = randomUUID()
      assert.ok(setup.probes?.length, '需要可观测状态')
      const options = { ...setup.options, key }
      const first = success(route, await request(route, options), options)
      const committed = await Promise.all(setup.probes.map(read))
      assert.deepEqual(success(route, await request(route, options), options), first)
      if (setup.differentBody !== undefined) {
        failure(await request(route, { ...options, body: setup.differentBody }), 409, 'IDEMPOTENCY_CONFLICT')
      }
      assert.deepEqual(await Promise.all(setup.probes.map(read)), committed)
    })
    const inProgress = fixture.inProgress?.[route.id]
    test(route.id + ' 首笔仍在处理', { skip: !inProgress && '需要固定处理中幂等记录' }, async () => {
      assert.ok(inProgress.key)
      failure(await request(route, inProgress), 409, 'REQUEST_IN_PROGRESS')
    })
  }

  const races = [
    ['O02-RACE-PAY', 'O02', 'BUSINESS_CONFLICT'],
    ['O10-RACE-APPROVE', 'O10', 'BUSINESS_CONFLICT'],
    ['P05-RACE-STOCK', 'P05', 'BUSINESS_CONFLICT'],
    ['W07-RACE-BALANCE', 'W07', 'INSUFFICIENT_FUNDS'],
  ]
  for (const [name, id, code] of races) {
    const setup = fixture.races?.[name]
    test(name + ' 并发请求只有一个成功', { skip: !setup && '需要只能支持一笔的资源夹具' }, async () => {
      const route = byId(id)
      assert.ok(setup.requests?.length >= 2)
      assert.ok(setup.after?.length, '需提供并发结束后的余额、库存或状态期望')
      const results = await Promise.all(setup.requests.map(options => request(route, options)))
      const winners = results.filter(result => result.status >= 200 && result.status < 300)
      assert.equal(winners.length, 1)
      for (const result of results) {
        if (result === winners[0]) success(route, result)
        else failure(result, 409, code)
      }
      for (const probe of setup.after) assert.deepEqual(await read(probe), probe.expected)
    })
  }

  const paymentTimeout = fixture.paymentTimeout
  test('O02-RACE-TIMEOUT 支付与自动取消只能提交一个结果', {
    skip: !paymentTimeout && '需要可控支付截止和后台取消触发点',
  }, async () => {
    const route = byId('O02')
    const result = await request(route, paymentTimeout.options)
    const winner = result.status < 300 ? 'payment' : 'timeout'
    if (winner === 'payment') {
      const data = success(route, result)
      assert.equal(data.paymentStatus, 'PAID')
    } else {
      failure(result, 409, 'BUSINESS_CONFLICT')
    }
    const { orderId } = paymentTimeout.options.ids
    const order = envelope(await v1('GET', '/orders/' + orderId, 'CUSTOMER'), 200, 0)
    assert.deepEqual([order.status, order.paymentStatus], winner === 'payment' ? ['CREATED', 'PAID'] : ['CANCELLED', 'UNPAID'])
    const probes = paymentTimeout[winner]
    assert.ok(probes?.length, '需要核对资金和积分状态')
    for (const probe of probes) assert.deepEqual(await read(probe), probe.expected)
  })

  const compat = [
    ['V1-WALLET-PAY', 'POST', '/orders/{orderId}/pay', 'CUSTOMER'],
    ['V1-WALLET-CONFIRM', 'POST', '/orders/{orderId}/confirm', 'CUSTOMER'],
    ['V1-WALLET-REFUND', 'POST', '/orders/{orderId}/refunds', 'CUSTOMER'],
    ['V1-WALLET-MERCHANT-APPROVE', 'PATCH', '/merchant/refunds/{refundId}', 'MERCHANT'],
    ['V1-WALLET-ADMIN-APPROVE', 'PATCH', '/admin/refunds/{refundId}', 'ADMIN'],
    ['V1-WALLET-STATUS', 'PATCH', '/admin/orders/{orderId}/status', 'ADMIN'],
    ['V1-WALLET-CUSTOMER-DELETE', 'DELETE', '/users/me', 'CUSTOMER'],
    ['V1-WALLET-MERCHANT-DELETE', 'DELETE', '/merchants/me', 'MERCHANT'],
  ]
  for (const [name, method, path, role] of compat) {
    const setup = fixture.compat?.[name]
    test(name, { skip: !setup && '需要 V2 钱包订单或钱包账户夹具' }, async () => {
      const bound = path.replace(/\{(\w+)}/g, (_, id) => {
        assert.ok(setup.ids?.[id], '缺少路径参数 ' + id)
        return encodeURIComponent(setup.ids[id])
      })
      assert.ok(setup.probes?.length)
      const before = await Promise.all(setup.probes.map(read))
      failure(await v1(method, bound, role, setup.body), 409, 'BUSINESS_CONFLICT')
      assert.deepEqual(await Promise.all(setup.probes.map(read)), before)
    })
  }

  const invariants = [
    ['W-RECHARGE-THRESHOLD', ['W04'], ['W01', 'W02']],
    ['W-RECHARGE-RULE-SNAPSHOT', ['W04'], ['W01', 'W02']],
    ['W-WITHDRAW-UNSPENT-BONUS', ['W05'], ['W01', 'W02', 'W06']],
    ['W-WITHDRAW-SPENT-BONUS', ['W05'], ['W01', 'W02', 'W06']],
    ['W-WITHDRAW-ROUNDING-TAIL', ['W05'], ['W01', 'W02', 'W06']],
    ['W-WITHDRAW-FAILED-REVERSAL', [], ['W01', 'W02', 'W06']],
    ['W-TRANSFER-BOTH-SIDES', ['W07'], ['W01', 'W02']],
    ['W-REPAY-INTEREST-FIRST', ['W08'], ['W01', 'W02']],
    ['W-GRACE-NO-INTEREST', [], ['W01', 'W02']],
    ['W-OVERDUE-INTEREST-ONCE', [], ['W01', 'W02']],
    ['O-PAY-FREEZE', ['O02'], ['W01', 'W02']],
    ['O-PAY-WITH-CREDIT', ['O02'], ['W01', 'W02']],
    ['O-CONFIRM-RELEASE', ['O03'], ['W01', 'W02']],
    ['O-REFUND-BEFORE-RELEASE', ['O09'], ['W01', 'O08']],
    ['O-REFUND-AFTER-RELEASE', ['O10'], ['W01', 'O08']],
    ['O-REFUND-POINTS-RETURN', ['O10'], ['P01', 'P02', 'O08']],
    ['O-REFUND-EXPIRED-POINTS', ['O10'], ['P01', 'P02', 'O08']],
    ['O-REFUND-REWARD-RECOVERY', ['O10'], ['P01', 'P02', 'O08']],
    ['O-REFUND-LINKED-CREDIT', ['O10'], ['P01', 'O08']],
    ['O-REFUND-REJECT-NO-MOVEMENT', ['O09'], ['W01', 'O08']],
    ['P-EARN-ORDER', [], ['P01', 'P02', 'P03']],
    ['P-EARN-REVIEW', [], ['P01', 'P02', 'P03']],
    ['P-EARN-CAMPAIGN', [], ['P01', 'P02', 'P03']],
    ['P-EARN-RULE-PRIORITY', [], ['P01', 'P02', 'P03']],
    ['P-EXPIRY', [], ['P01', 'P02', 'P03']],
    ['P-EARLIEST-EXPIRY-FIRST', ['P05'], ['P01', 'P03', 'P04']],
    ['P-EVENT-DEDUP', [], ['P01', 'P02']],
    ['P-EVENT-OUT-OF-ORDER', [], ['P01', 'P02']],
    ['P-EVENT-NO-RULE', [], ['P01', 'P02']],
    ['P-EVENT-ROLLBACK-RETRY', [], ['P01', 'P02']],
    ['P-EVENT-INVALID', [], ['P01', 'P02']],
    ['M-ROUTE-AGGREGATION', [], ['M01']],
    ['M-ZERO-BUCKET', [], ['M01']],
    ['M-THRESHOLD-EQUAL', [], ['M01', 'M05']],
    ['M-THRESHOLD-EXCEEDED', [], ['M01', 'M05']],
    ['M-COOLDOWN', [], ['M05']],
    ['M-EMAIL-FAILURE', [], ['M05']],
  ]
  for (const [name, actionIds, probeIds] of invariants) {
    const setup = fixture.invariants?.[name]
    test(name, { skip: !setup && '需要可控数据、时钟或外部依赖夹具' }, async () => {
      assert.deepEqual(setup.actions?.map(action => action.route) ?? [], actionIds)
      assert.ok(probeIds.every(id => setup.after?.some(probe => probe.route === id)), '缺少该场景的状态断言')
      for (const probe of setup.before ?? []) assert.deepEqual(await read(probe), probe.expected)
      for (const action of setup.actions ?? []) {
        const route = byId(action.route)
        const data = success(route, await request(route, action.options), action.options)
        for (const [field, expected] of Object.entries(action.expected ?? {})) assert.deepEqual(data[field], expected)
      }
      for (const probe of setup.after) {
        assert.ok(probe.fields.length && Object.keys(probe.expected).length, '状态期望不能为空')
        assert.deepEqual(await read(probe), probe.expected)
      }
    })
  }
}
