// 店铺领域规则：营业状态文案与菜品占位图（无图时按名称稳定映射 emoji/背景）。

export const SHOP_STATUS_TEXT = {
  OPEN: '营业中',
  CLOSED: '休息中',
  TEMP_CLOSED: '临时打烊',
}

export function shopStatusText(status) {
  return SHOP_STATUS_TEXT[status] || status
}

const FOOD_EMOJI = ['🍜', '🍔', '🧋', '🍕', '🍣', '🥟', '🍗', '🍤', '🍰', '🥡']
const FOOD_BG = ['#fff1e8', '#fff0f0', '#f4f1ff', '#eef8ff', '#fff7ed', '#fdeef7']

export function foodKey(name) {
  let h = 0
  const text = String(name || '')
  for (let i = 0; i < text.length; i += 1) h = (h * 31 + text.charCodeAt(i)) >>> 0
  return h
}

export function foodEmoji(name) {
  return FOOD_EMOJI[foodKey(name) % FOOD_EMOJI.length]
}

export function foodBg(name) {
  return FOOD_BG[foodKey(name) % FOOD_BG.length]
}

/** 菜品/店铺无图时的统一占位视觉。 */
export function foodVisual(name) {
  const key = foodKey(name)
  return {
    emoji: FOOD_EMOJI[key % FOOD_EMOJI.length],
    bg: FOOD_BG[key % FOOD_BG.length],
  }
}

export const PRODUCT_STATUS_TEXT = {
  ON_SALE: '在售',
  OFF_SALE: '已下架',
}

export function productStatusText(status) {
  return PRODUCT_STATUS_TEXT[status] || status
}
