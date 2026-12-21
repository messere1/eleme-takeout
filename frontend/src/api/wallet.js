import { http } from '@/api/http'
import { session } from '@/utils/session'

const baseURL = `${import.meta.env.BASE_URL}api/v2`
const pending = new Map()
let currentToken

export function readWallet(url = '/wallets/me', params) {
  return http.get(url, { baseURL, params })
}

// 网络超时后重试同一笔请求时复用原键，防止重复扣款。
export async function writeWallet(url, data, method = 'post') {
  const token = session.load()?.token
  if (currentToken !== token) {
    pending.clear()
    currentToken = token
  }
  const request = JSON.stringify([method, url, data])
  const key = pending.get(request) || Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-')
  pending.set(request, key)
  const clear = () => {
    if (pending.get(request) === key) pending.delete(request)
  }
  try {
    const result = await http.request({ baseURL, method, url, data, headers: { 'Idempotency-Key': key } })
    clear()
    return result
  } catch (err) {
    if (err.httpStatus && err.httpStatus < 500 && err.code !== 'REQUEST_IN_PROGRESS') clear()
    throw err
  }
}
