import { afterEach, expect, it, vi } from 'vitest'
import { http } from './http'
import { writeWallet } from './wallet'
import { session } from '@/utils/session'

afterEach(() => {
  vi.restoreAllMocks()
  session.clear()
})

it('超时重试保留同一幂等键，成功后再发起同金额业务使用新键', async () => {
  const request = vi.spyOn(http, 'request').mockRejectedValueOnce(new Error('timeout')).mockResolvedValue({})
  const charge = () => writeWallet('/wallets/me/recharges', { amount: '10.00', channel: 'SIMULATED' })
  await expect(charge()).rejects.toThrow('timeout')
  await charge()
  await charge()
  const keys = request.mock.calls.map(([config]) => config.headers['Idempotency-Key'])
  expect(keys[0]).toBeTruthy()
  expect(keys[0]).toBe(keys[1])
  expect(keys[2]).not.toBe(keys[1])
  expect(request.mock.calls[0][0].baseURL).toBe('/api/v2')
})
