// 门店与菜品的辅助展示信息（基于 ID 稳定派生评分、月售、预计配送时长、起送/配送费与满减活动）。

const SHOP_PROFILES = {
  2001: { rating: 4.9, monthlySales: 3680, deliveryMins: 22, distanceKm: 0.4, minOrder: 12, deliveryFee: 0, perCapita: 18, badge: '校园人气', promos: ['满20减4', '满35减8', '免配送费'], deliveryTag: '准时达' },
  2002: { rating: 4.8, monthlySales: 2450, deliveryMins: 28, distanceKm: 0.9, minOrder: 20, deliveryFee: 1.5, perCapita: 29, badge: '口碑好店', promos: ['满30减6', '满50减12'], deliveryTag: '平台专送' },
  2003: { rating: 4.9, monthlySales: 4120, deliveryMins: 20, distanceKm: 0.6, minOrder: 15, deliveryFee: 0, perCapita: 19, badge: '热销饮品', promos: ['第二杯半价', '满25减5', '免配送费'], deliveryTag: '准时达' },
  2004: { rating: 4.7, monthlySales: 1890, deliveryMins: 26, distanceKm: 1.1, minOrder: 20, deliveryFee: 2, perCapita: 34, badge: '品牌连锁', promos: ['满35减7', '满60减15'], deliveryTag: '平台专送' },
  2005: { rating: 4.8, monthlySales: 1520, deliveryMins: 32, distanceKm: 1.4, minOrder: 25, deliveryFee: 2, perCapita: 42, badge: '高分日料', promos: ['满45减8', '赠味增汤'], deliveryTag: '准时达' },
  2006: { rating: 4.8, monthlySales: 2960, deliveryMins: 35, distanceKm: 1.3, minOrder: 28, deliveryFee: 2.5, perCapita: 48, badge: '夜宵推荐', promos: ['满50减10', '满99减25'], deliveryTag: '夜宵专送' },
  2007: { rating: 4.9, monthlySales: 1640, deliveryMins: 25, distanceKm: 0.8, minOrder: 20, deliveryFee: 0, perCapita: 31, badge: '烘焙好评', promos: ['满38减6', '免配送费'], deliveryTag: '准时达' },
  2008: { rating: 4.8, monthlySales: 1380, deliveryMins: 24, distanceKm: 0.7, minOrder: 18, deliveryFee: 0, perCapita: 27, badge: '轻食优选', promos: ['满30减5', '免配送费'], deliveryTag: '准时达' },
  2009: { rating: 4.9, monthlySales: 3180, deliveryMins: 18, distanceKm: 0.5, minOrder: 10, deliveryFee: 0, perCapita: 14, badge: '津味老店', promos: ['满15减3', '免配送费'], deliveryTag: '准时达' },
  2010: { rating: 4.7, monthlySales: 2130, deliveryMins: 29, distanceKm: 1.2, minOrder: 22, deliveryFee: 1.5, perCapita: 35, badge: '人气炸鸡', promos: ['满40减8', '满70减16'], deliveryTag: '平台专送' },
  2011: { rating: 4.8, monthlySales: 2740, deliveryMins: 25, distanceKm: 0.8, minOrder: 16, deliveryFee: 1, perCapita: 25, badge: '现炒热卖', promos: ['满28减5', '赠米饭'], deliveryTag: '准时达' },
  2012: { rating: 4.7, monthlySales: 1290, deliveryMins: 31, distanceKm: 1.5, minOrder: 25, deliveryFee: 2, perCapita: 44, badge: '手工现烤', promos: ['满50减10', '满88减20'], deliveryTag: '平台专送' },
  2013: { rating: 4.9, monthlySales: 2860, deliveryMins: 24, distanceKm: 0.6, minOrder: 20, deliveryFee: 1, perCapita: 32, badge: '港式明炉', promos: ['满38减7', '支持积分兑'], deliveryTag: '准时达' },
  2014: { rating: 4.9, monthlySales: 3420, deliveryMins: 19, distanceKm: 0.5, minOrder: 15, deliveryFee: 0, perCapita: 21, badge: '手工现扯', promos: ['满25减5', '免配送费'], deliveryTag: '准时达' },
  2015: { rating: 4.8, monthlySales: 2390, deliveryMins: 27, distanceKm: 0.7, minOrder: 22, deliveryFee: 1.5, perCapita: 30, badge: '牛油现煮', promos: ['满32减6', '赠红糖冰粉'], deliveryTag: '平台专送' },
  2016: { rating: 4.9, monthlySales: 3910, deliveryMins: 16, distanceKm: 0.3, minOrder: 15, deliveryFee: 0, perCapita: 24, badge: '精品手冲', promos: ['免配送费', '满30减5'], deliveryTag: '极速达' },
  2017: { rating: 4.9, monthlySales: 1980, deliveryMins: 28, distanceKm: 0.9, minOrder: 25, deliveryFee: 1.5, perCapita: 35, badge: '现切鲜牛', promos: ['满30减5', '满60减12'], deliveryTag: '准时达' },
  2018: { rating: 4.8, monthlySales: 2640, deliveryMins: 33, distanceKm: 0.8, minOrder: 38, deliveryFee: 2, perCapita: 62, badge: '夜宵榜首', promos: ['满88减18', '满150减35'], deliveryTag: '夜宵专送' },
  2019: { rating: 4.9, monthlySales: 3820, deliveryMins: 14, distanceKm: 0.1, minOrder: 12, deliveryFee: 0, perCapita: 20, badge: '北洋园人气', promos: ['满20减4', '免配送费'], deliveryTag: '极速达' },
  2020: { rating: 4.9, monthlySales: 3290, deliveryMins: 16, distanceKm: 0.2, minOrder: 14, deliveryFee: 0, perCapita: 17, badge: '鲜果手作', promos: ['第二杯半价', '免配送费'], deliveryTag: '极速达' },
  2021: { rating: 4.8, monthlySales: 2950, deliveryMins: 18, distanceKm: 0.2, minOrder: 18, deliveryFee: 1, perCapita: 26, badge: '骨汤热卖', promos: ['满25减5', '满40减9'], deliveryTag: '准时达' },
  2022: { rating: 4.9, monthlySales: 3410, deliveryMins: 17, distanceKm: 0.3, minOrder: 15, deliveryFee: 0, perCapita: 22, badge: '西门必吃', promos: ['满22减4', '赠煎蛋'], deliveryTag: '极速达' },
  2023: { rating: 4.8, monthlySales: 1860, deliveryMins: 22, distanceKm: 0.3, minOrder: 22, deliveryFee: 1.5, perCapita: 36, badge: '高分日料', promos: ['满35减7', '支持积分兑'], deliveryTag: '准时达' },
  2024: { rating: 4.9, monthlySales: 2740, deliveryMins: 16, distanceKm: 0.2, minOrder: 12, deliveryFee: 0, perCapita: 19, badge: '津南老味', promos: ['满20减3', '免配送费'], deliveryTag: '准时达' },
  2025: { rating: 4.9, monthlySales: 2580, deliveryMins: 15, distanceKm: 0.2, minOrder: 16, deliveryFee: 0, perCapita: 28, badge: '郑图严选', promos: ['免配送费', '满30减6'], deliveryTag: '极速达' },
  2026: { rating: 4.8, monthlySales: 3120, deliveryMins: 21, distanceKm: 0.3, minOrder: 20, deliveryFee: 1.5, perCapita: 34, badge: '海教园夜宵', promos: ['满40减8', '满75减16'], deliveryTag: '夜宵专送' },
}

const FALLBACK_PROMOS = [
  ['满25减4', '满45减9'],
  ['满30减5', '免配送费'],
  ['满20减3', '支持积分抵现'],
  ['满35减7', '门店满减'],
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
  const badge = rating >= 4.8 ? '口碑好店' : monthlySales >= 1200 ? '人气门店' : ''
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
    deliveryTag: deliveryFee === 0 ? '准时达' : '平台专送',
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
  const badge = index === 0 ? '招牌' : index === 1 ? '热销' : (seed % 4 === 0 ? '推荐' : '')
  return { monthlySales, likeRate, badge }
}
