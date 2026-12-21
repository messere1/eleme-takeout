// 门店首页的展示配置与筛选/排序规则（策略表驱动，新增排序只需登记比较器）。

export const HOT_KEYWORDS = ['麻辣香锅', '鲜果奶茶', '安格斯牛堡', '豚骨拉面', '炭烤羊肉串', '煎饼果子', '轻食沙拉']

export const SEARCH_HOT = [
  { word: '麻辣香锅', hot: true },
  { word: '鲜果奶茶', hot: true },
  { word: '煎饼果子', hot: true },
  { word: '汉堡', hot: false },
  { word: '拉面', hot: false },
  { word: '烧烤', hot: false },
  { word: '甜品', hot: false },
  { word: '轻食', hot: false },
]

export const PROMO_TILES = [
  { title: '红包卡券', sub: '满减红包下单立减', badge: '领券', to: '/coupons', tone: 'orange' },
  { title: '积分商城', sub: '积分兑换无门槛券', badge: '积分', to: '/points', tone: 'gold' },
  { title: '我的钱包', sub: '余额充值快捷付款', badge: '余额', to: '/wallet', tone: 'blue' },
  { title: '夜宵烧烤', sub: '炭火烤串热乎送达', badge: '夜宵', query: '烧烤', tone: 'purple' },
]

export const CATEGORY_META = {
  快餐便当: ['🍜', '快餐便当'],
  奶茶饮品: ['🧋', '奶茶果茶'],
  小吃炸物: ['🍗', '小吃炸物'],
  汉堡披萨: ['🍔', '汉堡披萨'],
  日韩料理: ['🍣', '日韩料理'],
  烧烤夜宵: ['🍢', '烧烤夜宵'],
  甜品烘焙: ['🍰', '甜品烘焙'],
  健康轻食: ['🥗', '健康轻食'],
  中式快餐: ['🍚', '中式快餐'],
  西式简餐: ['🍝', '西式简餐'],
  奶茶甜品: ['🍮', '奶茶甜品'],
  地方菜系: ['🥘', '地方菜系'],
}

export const SORT_OPTIONS = [
  { key: 'default', label: '综合排序' },
  { key: 'sales', label: '销量最高' },
  { key: 'rating', label: '评分最高' },
  { key: 'speed', label: '配送最快' },
  { key: 'minOrder', label: '起送最低' },
]

export const QUICK_FILTERS = [
  { key: 'openOnly', label: '营业中' },
  { key: 'freeDelivery', label: '免配送费' },
  { key: 'highRated', label: '4.8分以上' },
]

// 排序策略表：key -> 比较器；default 返回 null 表示保持原顺序。
export const SHOP_SORTERS = {
  default: null,
  sales: (a, b) => b.meta.monthlySales - a.meta.monthlySales,
  rating: (a, b) => b.meta.rating - a.meta.rating,
  speed: (a, b) => a.meta.deliveryMins - b.meta.deliveryMins,
  minOrder: (a, b) => a.meta.minOrder - b.meta.minOrder,
}

/** 按快捷键筛选店铺（开关之间为「与」关系）。 */
export function filterShops(list, { openOnly = false, freeDelivery = false, highRated = false } = {}) {
  return list.filter((shop) => {
    if (openOnly && shop.status !== 'OPEN') return false
    if (freeDelivery && shop.meta.deliveryFee !== 0) return false
    if (highRated && shop.meta.rating < 4.8) return false
    return true
  })
}

/** 按排序键排序，不修改入参。 */
export function sortShops(list, sortKey = 'default') {
  const comparator = SHOP_SORTERS[sortKey]
  return comparator ? [...list].sort(comparator) : list
}

/** 品类展示信息（emoji + 短标签）。 */
export function decorateCategory(category) {
  const meta = CATEGORY_META[category.name] || ['🍽️', category.name.slice(0, 4)]
  return { ...category, emoji: meta[0], displayName: meta[1] }
}

export function hasActiveShopFilters({ activeCategoryId, openOnly, freeDelivery, highRated, sortKey }) {
  return Boolean(activeCategoryId || openOnly || freeDelivery || highRated || sortKey !== 'default')
}
