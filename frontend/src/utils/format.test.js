import { describe, expect, it } from 'vitest'
import {
  formatClock,
  formatDateTime,
  formatDuration,
  formatInteger,
  formatMoney,
  maskPhone,
} from './format'

describe('展示格式化工具', () => {
  it('金额统一两位小数，空值按 0', () => {
    expect(formatMoney('12.5')).toBe('12.50')
    expect(formatMoney(undefined)).toBe('0.00')
    expect(formatMoney(null)).toBe('0.00')
  })

  it('整数格式化为字符串', () => {
    expect(formatInteger('660')).toBe('660')
    expect(formatInteger(undefined)).toBe('0')
  })

  it('日期时间截到分钟，空值可用占位符', () => {
    expect(formatDateTime('2026-09-01T12:30:00')).toBe('2026-09-01 12:30')
    expect(formatDateTime(null)).toBe('')
    expect(formatDateTime(null, '—')).toBe('—')
  })

  it('营业时间只取 HH:mm', () => {
    expect(formatClock('08:00:00')).toBe('08:00')
    expect(formatClock(null)).toBe('')
  })

  it('秒数格式化为 mm:ss', () => {
    expect(formatDuration(125)).toBe('02:05')
    expect(formatDuration(-5)).toBe('00:00')
    expect(formatDuration(0)).toBe('00:00')
  })

  it('手机号脱敏', () => {
    expect(maskPhone('13800001111')).toBe('138****1111')
    expect(maskPhone('')).toBe('未绑定手机号')
    expect(maskPhone('123')).toBe('123')
  })
})
