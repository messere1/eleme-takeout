import { describe, expect, it } from 'vitest'
import { validateNewProduct, validateProductPrice, validateProductStock } from './product'

describe('商品领域规则', () => {
  it('新建商品逐项校验', () => {
    const valid = { categoryId: '3', name: '煎饼果子', price: '8.50', stock: '10' }
    expect(validateNewProduct(valid)).toBe('')
    expect(validateNewProduct({ ...valid, categoryId: '' })).toBe('请选择分类')
    expect(validateNewProduct({ ...valid, name: ' ' })).toBe('请输入商品名称')
    expect(validateNewProduct({ ...valid, price: '8.999' })).toContain('价格需为')
    expect(validateNewProduct({ ...valid, stock: '-1' })).toBe('库存需为非负整数')
  })

  it('价格与库存单独校验', () => {
    expect(validateProductPrice('0')).toContain('价格需为')
    expect(validateProductPrice('12.30')).toBe('')
    expect(validateProductStock('0')).toBe('')
    expect(validateProductStock('1.5')).toBe('库存需为非负整数')
  })
})
