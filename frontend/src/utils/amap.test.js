import { describe, expect, it } from 'vitest'
import { formatDistance, wgs84ToGcj02 } from './amap'

describe('amap 工具函数', () => {
  it('将国内 WGS-84 坐标转换为 GCJ-02 火星坐标', () => {
    const [lng, lat] = wgs84ToGcj02(117.1654, 39.1082)
    expect(lng).toBeGreaterThan(117.1654)
    expect(lng).toBeLessThan(117.18)
    expect(lat).toBeGreaterThan(39.1082)
    expect(lat).toBeLessThan(39.12)
  })

  it('境外坐标保持不变', () => {
    const [lng, lat] = wgs84ToGcj02(-122.4194, 37.7749)
    expect(lng).toBe(-122.4194)
    expect(lat).toBe(37.7749)
  })

  it('按米与公里格式化距离', () => {
    expect(formatDistance(0)).toBe('0m')
    expect(formatDistance(428)).toBe('428m')
    expect(formatDistance(1450)).toBe('1.45km')
    expect(formatDistance(null)).toBe('--')
  })
})
