// 门店首页的展示配置与筛选/排序规则（策略表驱动，新增排序只需登记比较器）。

export const HOT_KEYWORDS = ['麻辣香锅', '港式烧腊', '生椰拿铁', '油泼扯面', '十三香小龙虾', '鲜果奶茶', '潮汕牛肉丸', '煎饼果子']

export const SEARCH_HOT = [
  { word: '麻辣香锅', hot: true },
  { word: '生椰拿铁', hot: true },
  { word: '港式烧腊', hot: true },
  { word: '十三香小龙虾', hot: true },
  { word: '油泼扯面', hot: false },
  { word: '鲜果奶茶', hot: false },
  { word: '潮汕牛肉丸', hot: false },
  { word: '煎饼果子', hot: false },
]

export const PROMO_TILES = [
  { title: '我的订单', sub: '实时追踪配送与售后进度', badge: '追踪', to: '/orders', tone: 'orange', icon: 'orders' },
  { title: '积分商城', sub: '36款热销美食积分兑', badge: '好礼', to: '/points', tone: 'gold', icon: 'points' },
  { title: 'VIP 钱包', sub: '充赠免息授信快捷付', badge: '尊享', to: '/wallet', tone: 'blue', icon: 'wallet' },
  { title: '夜宵龙虾', sub: '十三香小龙虾炭烤直达', badge: '热销', query: '龙虾', tone: 'purple', icon: 'night' },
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
