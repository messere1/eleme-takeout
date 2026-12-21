// 商品管理领域规则：名称/价格/库存校验（MerchantProducts 页共用）。
import { isPositiveMoney } from '@/utils/money'

export function validateProductName(name) {
  return String(name || '').trim() ? '' : '请输入商品名称'
}

export function validateProductPrice(price) {
  return isPositiveMoney(price) ? '' : '价格需为 0.01～99999999.99 且最多两位小数'
}

export function validateProductStock(stock) {
  const value = Number(stock)
  return Number.isInteger(value) && value >= 0 ? '' : '库存需为非负整数'
}

/** 新建商品表单校验：通过返回空串，否则返回首个不满足原因。 */
export function validateNewProduct({ categoryId, name, price, stock }) {
  if (!categoryId) return '请选择分类'
  return validateProductName(name) || validateProductPrice(price) || validateProductStock(stock)
}
