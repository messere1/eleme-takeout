import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { readFile } from 'node:fs/promises'
import { test } from 'node:test'
import { bindPath, routes } from './v2-routes.mjs'
import { registerV2Scenarios } from './v2-scenarios.mjs'

const base = 'http://127.0.0.1:18081'
const roles = ['CUSTOMER', 'MERCHANT', 'RIDER', 'ADMIN']
const fixturePath = process.env.TAKEOUT_TDD_FIXTURE
const fixture = fixturePath ? JSON.parse(await readFile(fixturePath, 'utf8')) : {}
const tokens = new Map()
const filters = process.env.TAKEOUT_TDD_ROUTE_IDS?.split(',') ?? []
const catalogueOnly = process.env.TAKEOUT_TDD_CATALOGUE_ONLY === '1'
if (!catalogueOnly && process.env.TAKEOUT_TDD_DISPOSABLE !== '1') {
  throw new Error('此套件会写入数据，只能在一次性本地数据库执行。请设置 TAKEOUT_TDD_DISPOSABLE=1')
}
assert.ok(filters.every(id => id === 'M06' || routes.some(route => route.id === id)), '存在未知测试路由编号')

async function login(role) {
  if (!tokens.has(role)) tokens.set(role, (async () => {
    const account = fixture.accounts?.[role] ?? await demoAccount(role)
    assert.ok(account.password, '缺少隔离测试账号密码：' + role)
    const res = await fetch(base + '/api/v1/auth/login', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...account, role }), signal: AbortSignal.timeout(8000),
    })
    assert.equal(res.status, 200, 'V1 夹具账号登录失败：' + role)
    const envelope = await res.json()
    assert.equal(envelope.data?.role, role)
    assert.ok(envelope.data.token)
    return 'Bearer ' + envelope.data.token
  })())
  return tokens.get(role)
}

async function demoAccount(role) {
  const password = process.env['TAKEOUT_TDD_' + role + '_PASSWORD']
  if (role === 'ADMIN' || role === 'RIDER') return { account: role.toLowerCase(), password }
  const account = 'tdd-' + randomUUID().slice(0, 12)
  const phone = (role === 'CUSTOMER' ? '136' : '137') + String(Number.parseInt(randomUUID().slice(0, 8), 16) % 100000000).padStart(8, '0')
  const body = role === 'CUSTOMER' ? { username: account, phone, password } :
    { merchantName: account, phone, password, businessScope: '快餐便当', shopAddress: '天津大学演示测试地址' }
  assert.ok(password, '缺少隔离测试账号密码：' + role)
  envelope(await v1('POST', role === 'CUSTOMER' ? '/users' : '/merchants', null, body), 201, 0)
  return { account, password }
}

async function v1(method, path, role, body) {
  const headers = { 'Content-Type': 'application/json' }
  if (role) headers.Authorization = await login(role)
  const response = await fetch(base + '/api/v1' + path, {
    method, headers, body: body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(8000),
  })
  return { status: response.status, content: await response.text(), type: response.headers.get('content-type'), path }
}

export async function request(route, options = {}) {
  const { role = route.roles[0], ids, query, body = route.body, raw, method = route.method,
    auth, key = route.key ? randomUUID() : null, media = 'application/json' } = options
  const headers = {}
  const authorization = auth === undefined ? (role ? await login(role) : null) : auth
  if (authorization) headers.Authorization = authorization
  if (key) headers['Idempotency-Key'] = key
  if (raw !== undefined || body !== undefined) headers['Content-Type'] = media
  const search = query ? '?' + new URLSearchParams(query) : ''
  const path = '/api/v2' + bindPath(route.path, ids) + search
  const response = await fetch(base + path, {
    method, headers, body: raw ?? (body === undefined ? undefined : JSON.stringify(body)),
    redirect: 'manual', signal: AbortSignal.timeout(8000),
  })
  const content = await response.text()
  return { status: response.status, content, type: response.headers.get('content-type'), path }
}

export function envelope(response, status, code) {
  assert.equal(response.status, status, response.path + ' 应返回 ' + status + ' ' + code)
  assert.match(response.type ?? '', /application\/json/i)
  const result = JSON.parse(response.content)
  assert.equal(result.code, code, response.path)
  assert.equal(typeof result.msg, 'string')
  assert.ok(result.msg.trim())
  assert.equal(typeof result.traceId, 'string')
  assert.ok(result.traceId.trim())
  assert.ok(Object.hasOwn(result, 'data'))
  return result.data
}

export function failure(response, status, code) {
  const data = envelope(response, status, code)
  if (status === 404) {
    assert.notEqual(JSON.parse(response.content).msg, '请求的接口不存在', '需要命中接口后返回资源级 404')
  }
  assert.doesNotMatch(response.content, /SQLException|org\.postgresql|passwordHash|jdbc:|\bat java\./i)
  if (status !== 400 || data === null) assert.equal(data, null)
  else assert.ok(data.fieldErrors && typeof data.fieldErrors === 'object' && !Array.isArray(data.fieldErrors))
}

function success(route, response, options = {}) {
  const data = envelope(response, options.status ?? (route.method === 'POST' && route.id !== 'O03' ? 201 : 200), 0)
  assert.ok(data && typeof data === 'object' && !Array.isArray(data))
  const rows = route.page ? data.items : [data]
  if (route.page) {
    assert.ok(Array.isArray(rows))
    assert.equal(data.page, options.query?.page ?? 1)
    assert.equal(data.size, options.query?.size ?? 20)
    assert.ok(Number.isSafeInteger(data.total) && data.total >= rows.length)
    assert.equal(data.totalPages, Math.ceil(data.total / data.size))
    assert.ok(rows.length <= data.size)
  }
  for (const row of rows) {
    for (const field of route.fields) assert.ok(Object.hasOwn(row, field), route.id + ' 缺少字段 ' + field)
    for (const [field, value] of Object.entries(row)) {
      if (field === 'amount' || field.endsWith('Amount') ||
          ['creditLimit', 'creditUsed', 'bonusBalance', 'interestDue', 'pointsDiscount', 'interestPaid', 'principalPaid', 'bonusDeducted'].includes(field)) {
        assert.equal(typeof value, 'string', field)
        assert.match(value, /^\d+\.\d{2}$/, field)
      }
      if (field === 'orderId') assert.ok(Number.isSafeInteger(value) && value > 0, field)
      if (field.endsWith('At') && value !== null) {
        assert.match(value, /T.*(?:Z|[+-]\d{2}:\d{2})$/, field)
        assert.ok(Number.isFinite(Date.parse(value)), field)
      }
    }
  }
  return data
}

test('TDD-DOC 契约目录逐条对应接口文档', async () => {
  const doc = await readFile(new URL('../../docs/v2.0/api-v2.0.md', import.meta.url), 'utf8')
  const rows = [...doc.matchAll(/^\| (?:\*\*K\*\* )?`((?:GET|POST|PATCH) \/[^`]+)` \|[^\n]*$/gm)]
  const catalogue = [...new Set(rows.map(row => row[1]).filter(path => !path.endsWith('/apistat')))]
  assert.deepEqual(routes.map(route => route.method + ' ' + route.path).sort(), catalogue.sort())
  assert.equal(new Set(routes.map(route => route.id)).size, routes.length)
})

for (const route of routes.filter(route => !catalogueOnly && (!filters.length || filters.includes(route.id)))) {
  const label = route.id + ' ' + route.method + ' ' + route.path
  const fail = (name, expectedStatus, code, options) =>
    test(label + ' / ' + name, async () => failure(await request(route, options), expectedStatus, code))
  const invalid = (name, options) => fail(name, 400, 'VALIDATION_ERROR', options)

  fail('缺少令牌', 401, 'AUTH_REQUIRED', { auth: null })
  fail('无效令牌', 401, 'AUTH_INVALID', { auth: 'Bearer invalid-token' })
  test(label + ' / 令牌过期', { skip: !fixture.expiredAuthorization && '需要已过期的本地签发令牌' }, async () => {
    failure(await request(route, { auth: fixture.expiredAuthorization }), 401, 'AUTH_EXPIRED')
  })
  fail('已知路径的方法不支持', 405, 'METHOD_NOT_ALLOWED', { method: 'PUT' })
  for (const role of roles.filter(role => !route.roles.includes(role))) {
    fail(role + ' 无权限', 403, 'FORBIDDEN', { role })
  }
  if (route.page) {
    for (const query of [{ page: 0 }, { page: 'x' }, { size: 0 }, { size: 101 }]) {
      invalid('分页非法 ' + JSON.stringify(query), { query })
    }
    test(label + ' / 最大合法页大小', async () => {
      const options = { query: { page: 1, size: 100 } }
      success(route, await request(route, options), options)
    })
  }
  if (route.time) {
    invalid('时间倒置', { query: { from: '2026-12-02T00:00:00Z', to: '2026-12-01T00:00:00Z' } })
    invalid('时间格式非法', { query: { from: 'invalid' } })
  }
  if (route.id === 'M01') {
    invalid('跨度超过 24 小时', { query: { from: '2026-12-07T00:00:00Z', to: '2026-12-08T00:00:01Z' } })
  }
  for (const [name, value] of Object.entries(route.filters ?? {})) {
    invalid('筛选非法 ' + name, { query: { [name]: value } })
  }
  if (route.body) {
    invalid('JSON 格式错误', { raw: '{' })
    fail('媒体类型不支持', 415, 'UNSUPPORTED_MEDIA_TYPE', { media: 'text/plain' })
    for (const name of Object.keys(route.body).filter(field => field !== 'evidenceUrls')) {
      const body = { ...route.body }
      delete body[name]
      invalid('缺少 ' + name, { body })
    }
    for (const [name, value] of Object.entries(route.invalid ?? {})) {
      invalid('字段非法 ' + name, { body: { ...route.body, [name]: value } })
    }
    if (Object.hasOwn(route.body, 'amount')) {
      for (const amount of ['0.00', '-0.01', '1.001', '1e2', '100000000.00', 10]) {
        invalid('金额非法 ' + JSON.stringify(amount), { body: { ...route.body, amount } })
      }
    }
  }
  if (route.key) {
    invalid('缺少幂等键', { key: null })
    invalid('幂等键超长', { key: 'a'.repeat(129) })
  }
  if (route.missing) fail('资源不存在', 404, 'RESOURCE_NOT_FOUND', {})
  if (route.path.includes('{orderId}')) {
    invalid('订单编号非法', { ids: { orderId: 'bad' } })
  }

  for (const role of route.roles) {
    const needsFixture = !route.page && (route.method !== 'GET' || route.path.includes('{'))
    test(label + ' / ' + role + ' 成功响应', { skip: needsFixture && !fixture.success?.[route.id] ? '需要该接口的成功数据夹具' : false }, async () => {
      const options = { role, ...fixture.success?.[route.id] }
      success(route, await request(route, options), options)
    })
  }
}

if (!catalogueOnly && !filters.length) registerV2Scenarios({ fixture, request, failure, success, envelope, v1 })

if (!catalogueOnly && (!filters.length || filters.includes('M06'))) {
  const dashboard = 'http://127.0.0.1:8888/apistat'
  test('M06 看板返回 UTF-8 HTML 及 TPS 内容', { skip: Boolean(fixture.dashboardUnavailable) }, async () => {
    const response = await fetch(dashboard, { signal: AbortSignal.timeout(5000) })
    assert.equal(response.status, 200)
    assert.match(response.headers.get('content-type') ?? '', /text\/html.*utf-8/i)
    assert.match(await response.text(), /TPS/i)
  })
  test('M06 看板拒绝 POST', async () => {
    const response = await fetch(dashboard, { method: 'POST', signal: AbortSignal.timeout(5000) })
    assert.equal(response.status, 405)
  })
  test('M06 采样服务不可用时返回 HTML 错误', { skip: !fixture.dashboardUnavailable && '需要看板采样故障夹具' }, async () => {
    const response = await fetch(dashboard, { signal: AbortSignal.timeout(5000) })
    assert.equal(response.status, 503)
    assert.match(response.headers.get('content-type') ?? '', /text\/html/i)
  })
}
