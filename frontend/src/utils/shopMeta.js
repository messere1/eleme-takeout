// 美团/饿了么风格的门店展示增强信息（基于 shopId / 菜品 ID 稳定派生，
// 仅作前端视觉展示辅助：评分、月售、预计配送时长、起送/配送费、满减活动标签；
// 不篡改后端返回的任何核心业务字段）。

const SHOP_PROFILES = {
  2001: { rating: 4.9, monthlySales: 3680, deliveryMins: 22, distanceKm: 0.4, minOrder: 12, deliveryFee: 0, perCapita: 18, badge: '校园人气榜第1', promos: ['满20减4', '满35减8', '免配送费'], deliveryTag: '准时宝' },
  2002: { rating: 4.8, monthlySales: 2450, deliveryMins: 28, distanceKm: 0.9, minOrder: 20, deliveryFee: 1.5, perCapita: 29, badge: '口碑好店', promos: ['满30减6', '满50减12', '领5元神券'], deliveryTag: '蜂鸟快送' },
  2003: { rating: 4.9, monthlySales: 4120, deliveryMins: 20, distanceKm: 0.6, minOrder: 15, deliveryFee: 0, perCapita: 19, badge: '饮品热销榜', promos: ['第二杯半价', '满25减5', '免配送费'], deliveryTag: '准时宝' },
  2004: { rating: 4.7, monthlySales: 1890, deliveryMins: 26, distanceKm: 1.1, minOrder: 20, deliveryFee: 2, perCapita: 34, badge: '品牌连锁', promos: ['满35减7', '满60减15'], deliveryTag: '美团专送' },
  2005: { rating: 4.8, monthlySales: 1520, deliveryMins: 32, distanceKm: 1.4, minOrder: 25, deliveryFee: 2, perCapita: 42, badge: '高分日料', promos: ['满45减8', '赠味增汤'], deliveryTag: '准时宝' },
  2006: { rating: 4.8, monthlySales: 2960, deliveryMins: 35, distanceKm: 1.3, minOrder: 28, deliveryFee: 2.5, perCapita: 48, badge: '夜宵人气王', promos: ['满50减10', '满99减25'], deliveryTag: '夜宵专送' },
  2007: { rating: 4.9, monthlySales: 1640, deliveryMins: 25, distanceKm: 0.8, minOrder: 20, deliveryFee: 0, perCapita: 31, badge: '甜品好评榜', promos: ['满38减6', '免配送费'], deliveryTag: '准时宝' },
  2008: { rating: 4.8, monthlySales: 1380, deliveryMins: 24, distanceKm: 0.7, minOrder: 18, deliveryFee: 0, perCapita: 27, badge: '轻食优选', promos: ['满30减5', '低卡认证', '免配送费'], deliveryTag: '准时宝' },
  2009: { rating: 4.9, monthlySales: 3180, deliveryMins: 18, distanceKm: 0.5, minOrder: 10, deliveryFee: 0, perCapita: 14, badge: '津味老字号', promos: ['满15减3', '免配送费'], deliveryTag: '校园极速达' },
  2010: { rating: 4.7, monthlySales: 2130, deliveryMins: 29, distanceKm: 1.2, minOrder: 22, deliveryFee: 1.5, perCapita: 35, badge: '炸鸡回头榜', promos: ['满40减8', '满70减16'], deliveryTag: '蜂鸟快送' },
  2011: { rating: 4.8, monthlySales: 2740, deliveryMins: 25, distanceKm: 0.8, minOrder: 16, deliveryFee: 1, perCapita: 25, badge: '现炒下饭王', promos: ['满28减5', '赠米饭'], deliveryTag: '准时宝' },
  2012: { rating: 4.7, monthlySales: 1290, deliveryMins: 31, distanceKm: 1.5, minOrder: 25, deliveryFee: 2, perCapita: 44, badge: '手工窑烤', promos: ['满50减10', '满88减20'], deliveryTag: '美团专送' },
}

const FALLBACK_PROMOS = [
  ['满25减4', '满45减9'],
  ['满30减5', '免配送费'],
  ['满20减3', '支持积分抵现'],
  ['满35减7', '领5元神券'],
]

export function getShopMeta(shop) {
  const id = Number(shop?.id) || 0
  if (SHOP_PROFILES[id]) return SHOP_PROFILES[id]

  const seed = Math.abs((id * 2654435761) >>> 0) || 17
  const rating = Number((4.5 + ((seed % 5) * 0.1)).toFixed(1))
  const monthlySales = 320 + (seed % 18) * 140
  const deliveryMins = 20 + (seed % 18)
  const distanceKm = Number((0.4 + ((seed % 19) * 0.1)).toFixed(1))
  const minOrder = [12, 15, 18, 20, 25][seed % 5]
  const deliveryFee = [0, 0, 1, 1.5, 2][seed % 5]
  const perCapita = 16 + (seed % 26)
  const promos = FALLBACK_PROMOS[seed % FALLBACK_PROMOS.length]
  const badge = rating >= 4.8 ? '口碑好店' : monthlySales >= 1200 ? '校园热销' : ''
  return {
    rating,
    monthlySales,
    deliveryMins,
    distanceKm,
    minOrder,
    deliveryFee,
    perCapita,
    badge,
    promos,
    deliveryTag: deliveryFee === 0 ? '准时宝' : '极速达',
  }
}

export function formatSales(count) {
  const n = Number(count) || 0
  if (n >= 1000) return `${Math.floor(n / 100) * 100}+`
  return `${n}`
}

export function getDishMeta(product, index = 0) {
  const id = Number(product?.id) || index + 1
  const seed = Math.abs((id * 1103515245 + 12345) >>> 0)
  const monthlySales = 80 + (seed % 42) * 20
  const likeRate = 92 + (seed % 8)
  const badge = index === 0 ? '门店招牌' : index === 1 ? '人气热卖' : (seed % 4 === 0 ? '回头客推荐' : '')
  return { monthlySales, likeRate, badge }
}
