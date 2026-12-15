// 契约：docs/api/api-contract-v1.md §2/§9 —— 成功 code===0；错误码为字符串；
// 校验失败 data.fieldErrors；401 AUTH_INVALID/AUTH_EXPIRED 需清理登录态并跳登录。
//
// V2 契约（docs/api/api-v2.0.md §1）沿用同一外层包装，只是前缀换成 /api/v2，
// 因此这里抽出一份客户端工厂，V1/V2 各自持有独立 axios 实例（baseURL 不同），
// 拦截器语义完全一致，避免两套错误处理漂移。
import axios from 'axios'
import { session } from '@/utils/session'

// 登录/注册等公开接口自身的错误要在页面上展示，不应触发全局跳登录。
const PUBLIC_PATHS = ['/auth/login', '/users', '/merchants', '/riders']

// 登录/注册等公开请求不携带令牌（避免残留的过期 token 在公开接口上触发 401）。
const PUBLIC_POST = { '/auth/login': 1, '/users': 1, '/merchants': 1 }

// 统一业务错误体：页面只读 message/code/data.fieldErrors。
export class ApiError extends Error {
  constructor(message, { code, httpStatus, data, traceId } = {}) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.httpStatus = httpStatus
    this.data = data
    this.traceId = traceId
  }
}

function isPublicRequest(url = '') {
  return PUBLIC_PATHS.some((path) => url.includes(path))
}

async function handleUnauthorized() {
  session.clear()
  const { default: router } = await import('@/router')
  if (router.currentRoute.value.path !== '/login') {
    router.push('/login')
  }
}

const uploadFields = new Set(['url', 'imageUrl', 'avatarUrl', 'coverImageUrl', 'shopImage'])

function resolveUploads(data) {
  if (import.meta.env.BASE_URL === '/' || data === null || typeof data !== 'object') return data
  if (Array.isArray(data)) return data.map(resolveUploads)
  return Object.fromEntries(Object.entries(data).map(([key, value]) => [
    key,
    uploadFields.has(key) && typeof value === 'string' && (value.startsWith('/uploads/') || value.startsWith('/food/'))
      ? import.meta.env.BASE_URL + value.slice(1)
      : resolveUploads(value),
  ]))
}

/**
 * 创建一组与后端统一包装对齐的 axios 客户端。
 * @param {{ baseURL: string, timeout?: number }} options
 */
export function createHttpClient({ baseURL, timeout = 10000 }) {
  const client = axios.create({ baseURL, timeout })

  client.interceptors.request.use((config) => {
    const auth = session.load()
    const url = (config.url || '').split('?')[0]
    const method = (config.method || 'get').toLowerCase()
    const isPublic = method === 'post' && PUBLIC_POST[url]
    if (auth?.token && !isPublic) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${auth.token}`
    }
    return config
  })

  client.interceptors.response.use(
    (response) => {
      const body = response.data
      // 非统一包装的响应（如普通文件/无结构体）原样透传
      if (!body || typeof body !== 'object' || !('code' in body)) {
        return body
      }
      if (body.code === 0) {
        return resolveUploads(body.data)
      }
      throw new ApiError(body.msg || '请求失败', {
        code: body.code,
        httpStatus: response.status,
        data: body.data,
        traceId: body.traceId,
      })
    },
    async (error) => {
      const body = error.response?.data
      const status = error.response?.status
      const url = error.config?.url || ''

      // 后端统一包装的错误（含 Spring 校验失败、业务冲突、401/403）
      if (body && typeof body === 'object' && body.code) {
        const apiError = new ApiError(body.msg || '请求失败', {
          code: body.code,
          httpStatus: status,
          data: body.data,
          traceId: body.traceId,
        })
        // 仅当“带了 token 却仍 401/过期”时才清登录态并跳登录；
        // 未登录浏览公开页遇到 401 不跳转，只抛错给页面自行兜底。
        const sentToken = Boolean(error.config?.headers?.Authorization)
        if (
          status === 401 &&
          (body.code === 'AUTH_INVALID' || body.code === 'AUTH_EXPIRED') &&
          sentToken &&
          !isPublicRequest(url)
        ) {
          await handleUnauthorized()
        }
        throw apiError
      }

      // 非统一包装：网络错误 / 后端 500 默认错误体
      const fallbackMsg = body?.message || (status ? `请求失败（HTTP ${status}）` : '网络异常，请稍后重试')
      throw new ApiError(fallbackMsg, { code: 'NETWORK_ERROR', httpStatus: status, data: body })
    },
  )

  return client
}

export const http = createHttpClient({ baseURL: `${import.meta.env.BASE_URL}api/v1` })

export default http
