import { describe, expect, it } from 'vitest'
import { demoDishPhoto, demoShopPhoto } from './foodPhotos'

describe('演示照片', () => {
  it('只给北洋餐厅演示数据补店铺图', () => {
    expect(demoShopPhoto({ id: 2001, shopName: '北洋餐厅' })).toBe('/food/hero.jpg')
    expect(demoShopPhoto({ id: 2, shopName: '北洋餐厅' })).toBe('')
    expect(demoShopPhoto({ id: 2001, shopName: '其他店铺' })).toBe('')
  })

  it('只给指定菜品补示意图', () => {
    expect(demoDishPhoto({ name: '牛肉面' }, 2001)).toBe('/food/beef-noodles.jpg')
    expect(demoDishPhoto({ name: '牛肉面' }, 2)).toBe('')
    expect(demoDishPhoto({ name: '新品' }, 2001)).toBe('')
  })
})
