export const foodPhoto = (name) => `${import.meta.env.BASE_URL}food/${name}.jpg`

export function demoShopPhoto(shop) {
  return Number(shop?.id) === 2001 && shop.shopName === '北洋餐厅' ? foodPhoto('hero') : ''
}

export function demoDishPhoto(product, shopId) {
  if (Number(shopId) !== 2001) return ''
  const photo = dishPhotos.get(product.name)
  return photo ? foodPhoto(photo) : ''
}

const dishPhotos = new Map([
  ['煎饼果子', 'street-pancake'],
  ['鸡蛋灌饼', 'egg-crepe'],
  ['牛肉面', 'beef-noodles'],
])

export function categoryPhoto(name) {
  if (/奶茶|甜品/.test(name)) return foodPhoto('milk-tea')
  if (/小吃|烧烤/.test(name)) return foodPhoto('street-food')
  if (/汉堡|披萨|西式/.test(name)) return foodPhoto('burger')
  if (/轻食/.test(name)) return foodPhoto('salad')
  if (/日韩/.test(name)) return foodPhoto('sushi')
  if (/快餐|菜系/.test(name)) return foodPhoto('beef-noodles')
  return ''
}
