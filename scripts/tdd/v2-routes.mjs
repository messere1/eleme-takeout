const customer = 'CUSTOMER'
const merchant = 'MERCHANT'
const admin = 'ADMIN'
const wallet = [customer, merchant]
const alert = {
  method: 'GET', route: '/api/v1/shops', metric: 'TPS', threshold: 10,
  cooldownSeconds: 60, channels: ['LOG'], enabled: true,
}
const totals = 'orderCount,usedPoints,reversedPoints,platformNet,deliveryNet,frozen'
const pointRule = {
  kind: 'EARN', channel: 'ORDER_COMPLETED', enabled: true, priority: 1,
  effectiveFrom: '2026-12-01T00:00:00Z', effectiveTo: '2027-01-01T00:00:00Z',
  config: { fixedPoints: 5, pointsPerYuan: 2, validDays: 30 },
}
const withdrawal = 'id,status,amount,feeAmount,bonusDeducted,netAmount,ruleVersion,transactionId,createdAt,finishedAt'
const transaction = 'id,type,status,amount,currency,fromWalletId,toWalletId,businessId,relatedTransactionId,createdAt'
const debtFields = 'orderId,originalPrincipal,dueAt,status,outstandingPrincipal,interestDue,totalRepaymentAmount,dailyInterestBps,creditIncrease'
const walletFields = 'walletId,currency,status,principalBalance,refundReserve,availableAmount,withdrawableAmount,frozenAmount,bonusBalance,creditLimit,creditUsed,interestDue,nextDueAt,vip,graceDays,dailyInterestBps,baseCreditLimit,creditReward,availableCredit,overduePrincipal,overdueAmount,unexpiredPrincipal,totalRepaymentAmount,version'
const walletRule = 'version,minRechargeAmount,bonusAmount,withdrawFeeBps,effectiveFrom,createdAt'
const refund = 'refundId,orderId,status,amount,reason,walletRefundedAmount,pointsReturned,pointsRevoked,rewardRecoveredAmount,recoveryCredit,refundTransactionId,createdAt,handledAt'
const rule = 'ruleId,version,kind,channel,enabled,effectiveFrom,effectiveTo,priority,config'
const item = 'itemId,name,pointsPrice,stock,enabled,version,price,deliveryFeeCents'
const redemption = 'id,orderId,itemId,itemName,quantity,usedPoints,status,createdAt,deliveryFeeCents'
const alertRule = 'ruleId,version,method,route,metric,threshold,cooldownSeconds,channels,enabled'
const orderId = '2147483001'
const missing = 'pdd-resource-not-found'
const money = { amount: '10.00', channel: 'SIMULATED' }

export const routes = [
  ['W01', 'GET', '/wallets/me', wallet, walletFields],
  ['W02', 'GET', '/wallets/me/transactions', wallet, transaction, { page: true, filters: { type: 'UNKNOWN' }, time: true }],
  ['W03', 'GET', '/wallets/me/transactions/{transactionId}', wallet, transaction, { missing: true }],
  ['W04', 'POST', '/wallets/me/recharges', wallet, 'id,status,amount,bonusAmount,creditedAmount,ruleVersion,transactionId,createdAt', { key: true, body: money, invalid: { channel: 'UNKNOWN' } }],
  ['W05', 'POST', '/wallets/me/withdrawals', wallet, withdrawal, { key: true, body: money, invalid: { channel: 'UNKNOWN' } }],
  ['W06', 'GET', '/wallets/me/withdrawals/{withdrawalId}', wallet, withdrawal, { missing: true }],
  ['W08', 'POST', '/wallets/me/repayments', wallet, 'transactionId,interestPaid,principalPaid,creditIncrease,wallet', { key: true, body: { amount: '1.00' } }],
  ['W09', 'GET', '/admin/wallet-rules', [admin], walletRule, { page: true }],
  ['W10', 'POST', '/admin/wallet-rules', [admin], walletRule, { key: true, body: { minRechargeAmount: '1000.00', bonusAmount: '100.00', withdrawFeeBps: 1000, effectiveFrom: '2026-12-01T00:00:00Z' }, invalid: { minRechargeAmount: '0.00', bonusAmount: '-1.00', withdrawFeeBps: 10000, effectiveFrom: 'bad-time' } }],
  ['W11', 'PATCH', '/admin/wallets/{walletId}/credit-policy', [admin], 'vip,creditLimit,creditReward,totalCreditLimit,graceDays,dailyInterestBps,version', { missing: true, body: { vip: true, creditLimit: '100.00', graceDays: 7, dailyInterestBps: 50, expectedVersion: 1 }, invalid: { vip: 'bad', creditLimit: '-1.00', graceDays: 0, dailyInterestBps: 1001, expectedVersion: -1 } }],
  ['W12', 'PATCH', '/admin/wallets/{walletId}/status', [admin], walletFields, { missing: true, body: { status: 'RESTRICTED', reason: 'PDD', expectedVersion: 1 }, invalid: { status: 'UNKNOWN', reason: '', expectedVersion: -1 } }],
  ['W13', 'GET', '/wallets/me/debts', wallet, debtFields, { page: true }],
  ['W14', 'GET', '/wallets/me/debts/{orderId}', wallet, debtFields, { missing: true }],
  ['O01', 'POST', '/orders/{orderId}/checkout-quotes', [customer], 'quoteId,orderId,orderAmount,pointsToUse,pointsDiscount,payableAmount,bonusLimit,ruleVersion,expiresAt', { key: true, missing: true, body: { pointsToUse: 0 }, invalid: { pointsToUse: -1 } }],
  ['O02', 'POST', '/orders/{orderId}/payments', [customer], 'paymentId,orderId,orderStatus,paymentStatus,orderAmount,pointsUsed,pointsDiscount,paidAmount,walletTransactionId,paidAt', { key: true, missing: true, body: { quoteId: missing, method: 'WALLET' }, invalid: { quoteId: '', method: 'UNKNOWN' } }],
  ['O03', 'POST', '/orders/{orderId}/confirm', [customer], 'orderId,status,settlementTransactionId,pointsEventId', { key: true, missing: true }],
  ['O04', 'POST', '/orders/{orderId}/refunds', [customer], refund, { key: true, missing: true, body: { amount: '1.00', reason: '漏放商品' }, invalid: { reason: '', evidenceUrls: ['a', 'b', 'c', 'd'] } }],
  ['O05', 'GET', '/refunds', [customer], refund, { page: true, filters: { orderId: 'bad', status: 'UNKNOWN' } }],
  ['O06', 'GET', '/merchant/refunds', [merchant], refund, { page: true, filters: { orderId: 'bad', status: 'UNKNOWN' } }],
  ['O07', 'GET', '/admin/refunds', [admin], refund, { page: true, filters: { orderId: 'bad', status: 'UNKNOWN' } }],
  ['O08', 'GET', '/refunds/{refundId}', [customer, merchant, admin], refund, { missing: true }],
  ['O09', 'PATCH', '/merchant/refunds/{refundId}', [merchant], refund, { key: true, missing: true, body: { status: 'APPROVED' }, invalid: { status: 'PENDING' } }],
  ['O10', 'PATCH', '/admin/refunds/{refundId}', [admin], refund, { key: true, missing: true, body: { status: 'APPROVED' }, invalid: { status: 'PENDING' } }],
  ['P01', 'GET', '/points/me', [customer], 'availablePoints,pendingOffsetPoints,expiringPoints,nextExpiryAt'],
  ['P02', 'GET', '/points/me/entries', [customer], 'id,type,delta,balanceAfter,businessId,ruleVersion,createdAt', { page: true, filters: { type: 'UNKNOWN' }, time: true }],
  ['P03', 'GET', '/points/me/lots', [customer], 'id,sourceEntryId,grantedPoints,remainingPoints,expiresAt', { page: true }],
  ['P04', 'GET', '/points/mall/items', [customer], item, { page: true }],
  ['P05', 'POST', '/points/mall/redemptions', [customer], redemption, { key: true, missing: true, body: { itemId: 2147483001, quantity: 1, pointsPrice: 1, deliveryFeeCents: 0, recipientName: '顾客', recipientPhone: '13900001234', deliveryAddress: '天津大学测试地址' }, invalid: { itemId: '', quantity: 0 } }],
  ['P06', 'GET', '/points/mall/redemptions', [customer], redemption, { page: true }],
  ['P07', 'GET', '/admin/point-rules', [admin], rule, { page: true, filters: { kind: 'UNKNOWN', channel: 'UNKNOWN' } }],
  ['P08', 'POST', '/admin/point-rules', [admin], rule, { key: true, body: pointRule, invalid: { kind: 'REDEEM', channel: 'UNKNOWN', effectiveTo: '2025-12-01T00:00:00Z', config: { fixedPoints: 1, pointsPerYuan: 1, validDays: 0 } } }],
  ['P09', 'PATCH', '/admin/point-rules/{ruleId}', [admin], rule, { missing: true, body: { enabled: false, expectedVersion: 1 }, invalid: { enabled: 'bad', expectedVersion: -1 } }],
  ['P10', 'GET', '/merchant/points/products', [merchant], item, { page: true }],
  ['P11', 'PATCH', '/merchant/points/products/{id}', [merchant], item, { missing: true, body: { enabled: true, pointsPrice: 100, expectedVersion: 0 }, invalid: { enabled: true, pointsPrice: 0, expectedVersion: -1 } }],
  ['P12', 'GET', '/merchant/points/orders', [merchant], redemption, { page: true }],
  ['P13', 'GET', '/points/mall/items/{id}', [customer], item, { missing: true }],
  ['P14', 'GET', '/points/mall/redemptions/{id}', [customer], redemption, { missing: true }],
  ['P15', 'GET', '/merchant/points/products/{id}', [merchant], item, { missing: true }],
  ['P16', 'GET', '/merchant/points/delivery', [merchant], 'deliveryFeeCents'],
  ['P17', 'PATCH', '/merchant/points/delivery', [merchant], 'deliveryFeeCents', { body: { deliveryFeeCents: 0 }, invalid: { deliveryFeeCents: -1 } }],
  ['P18', 'GET', '/merchant/points/settlements', [merchant], totals],
  ['P19', 'GET', '/admin/points/settlements', [admin], totals],
  ['M07', 'GET', '/admin/api-alert-options', [admin], 'routes,metrics,channels'],
  ['M08', 'GET', '/admin/api-metrics/live', [admin], 'end,tps,requests,clientErrors,serverErrors'],
  ['M01', 'GET', '/admin/api-metrics', [admin], 'method,route,bucketStart,bucketSeconds,requestCount,clientErrorCount,serverErrorCount,avgTps,peakTps', { page: true, time: true, filters: { method: 'UNKNOWN', route: '/missing-route', bucketSeconds: 2 } }],
  ['M02', 'GET', '/admin/api-alert-rules', [admin], alertRule, { page: true }],
  ['M03', 'POST', '/admin/api-alert-rules', [admin], alertRule, { key: true, body: alert, invalid: { method: 'UNKNOWN', route: '/missing-route', metric: 'UNKNOWN', threshold: 0, cooldownSeconds: 86401, channels: [], enabled: 'bad' } }],
  ['M04', 'PATCH', '/admin/api-alert-rules/{ruleId}', [admin], alertRule, { missing: true, body: { ...alert, expectedVersion: 1 }, invalid: { metric: 'UNKNOWN', expectedVersion: -1 } }],
  ['M05', 'GET', '/admin/api-alert-events', [admin], 'eventId,ruleId,method,route,metric,observedValue,threshold,triggeredAt,deliveries', { page: true, time: true, filters: { ruleId: '' } }],
  ['M06', 'GET', '/admin/wallet-alerts', [admin], 'walletId,role,ownerId,issues,principal,debtLimit,deadline,suspended', { page: true }],
].map(([id, method, path, roles, fields, options = {}]) => ({ id, method, path, roles, fields: fields.split(','), ...options }))

export function bindPath(path, ids = {}) {
  return path.replace(/\{(\w+)}/g, (_, name) => encodeURIComponent(ids[name] ?? (name === 'orderId' || name === 'id' ? orderId : missing)))
}
