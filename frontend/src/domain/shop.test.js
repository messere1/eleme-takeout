import { describe, expect, it } from 'vitest'
import { foodBg, foodEmoji, foodVisual, productStatusText, shopStatusText } from './shop'

describe('店铺领域规则', () => {
  it('营业状态与商品状态文案', () => {
    expect(shopStatusText('OPEN')).toBe('营业中')
    expect(shopStatusText('TEMP_CLOSED')).toBe('临时打烊')
    expect(shopStatusText('X')).toBe('X')
    expect(productStatusText('ON_SALE')).toBe('在售')
    expect(productStatusText('OFF_SALE')).toBe('已下架')
  })

  it('无图菜品占位视觉按名称稳定生成', () => {
    expect(foodEmoji('煎饼果子')).toBe(foodEmoji('煎饼果子'))
    expect(foodBg('柠檬茶')).toBe(foodBg('柠檬茶'))
    expect(foodVisual('煎饼果子')).toEqual({
      emoji: foodEmoji('煎饼果子'),
      bg: foodBg('煎饼果子'),
    })
    expect(foodEmoji('')).toBeTruthy()
  })
})
