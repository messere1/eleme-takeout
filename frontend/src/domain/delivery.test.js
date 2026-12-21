import { describe, expect, it } from 'vitest'
import { buildDeliveryPayload, validateDelivery } from './delivery'

const VALID = {
  recipient: '张同学',
  contact: '138 0000-1111',
  address: '天津大学北洋园校区',
}

describe('收货信息领域规则', () => {
  it('合法收货信息通过校验', () => {
    expect(validateDelivery(VALID)).toBe('')
  })

  it('逐项提示不满足的原因', () => {
    expect(validateDelivery({ ...VALID, recipient: '  ' })).toBe('请填写收货人')
    expect(validateDelivery({ ...VALID, contact: '123' })).toContain('7~15 位数字')
    expect(validateDelivery({ ...VALID, address: '短址' })).toBe('收货地址至少 5 个字符')
  })

  it('构造载荷时去除首尾空格并规范化电话', () => {
    const payload = buildDeliveryPayload({ ...VALID, shopId: 7, saveToProfile: true })
    expect(payload).toEqual({
      shopId: 7,
      recipientName: '张同学',
      recipientPhone: '13800001111',
      deliveryAddress: '天津大学北洋园校区',
      saveToProfile: true,
    })
  })
})
