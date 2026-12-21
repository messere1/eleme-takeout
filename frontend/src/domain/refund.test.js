import { describe, expect, it } from 'vitest'
import { parseEvidenceUrls, validateRefundInput, refundStatusText } from './refund'

describe('退款领域规则', () => {
  it('解析多行凭证 URL 并忽略空行', () => {
    expect(parseEvidenceUrls(' /a.png \n\n /b.png ')).toEqual(['/a.png', '/b.png'])
    expect(parseEvidenceUrls('')).toEqual([])
  })

  it('校验金额、原因和凭证数量', () => {
    const base = { amount: '8.50', reason: '少送', evidenceUrls: [] }
    expect(validateRefundInput(base)).toBe('')
    expect(validateRefundInput({ ...base, amount: '1.234' })).toContain('金额需为')
    expect(validateRefundInput({ ...base, reason: ' ' })).toBe('请填写退款原因')
    expect(validateRefundInput({ ...base, evidenceUrls: ['1', '2', '3', '4'] }, { evidenceLabel: '凭证' }))
      .toBe('凭证最多 3 个图片 URL')
  })

  it('需要订单 ID 时校验正整数', () => {
    expect(validateRefundInput({ orderId: '0', amount: '8.50', reason: '少送' }, { requireOrderId: true }))
      .toBe('请填写订单 ID（正整数）')
    expect(validateRefundInput({ orderId: '12', amount: '8.50', reason: '少送' }, { requireOrderId: true }))
      .toBe('')
  })

  it('退款状态文案', () => {
    expect(refundStatusText('APPROVED')).toBe('已通过')
    expect(refundStatusText('X')).toBe('X')
  })
})
