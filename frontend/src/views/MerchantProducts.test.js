// @vitest-environment jsdom
// 商家商品管理页红灯基线。mock 掉 api 模块；页面须提供 data-testid：
// product-mgmt-item-<id> / product-mgmt-status-<id> / product-mgmt-stock-<id> /
// product-mgmt-save-stock-<id> / product-mgmt-delete-<id> /
// product-category / product-name / product-price / product-stock / product-create-btn / product-message。
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { patch } from '@/api/v2/client'
vi.mock('@/api/v2/client', () => ({
  get: vi.fn(async path => path.includes('/products/')
    ? { enabled: true, version: 2, price: 8.5, pointsPrice: 680 }
    : { deliveryFeeCents: 150 }),
  patch: vi.fn(),
  describeError: error => error.message,
}))

vi.mock('@/api/upload', () => ({ uploadImage: vi.fn() }))
vi.mock('@/api/shop', () => ({
  getMyShop: vi.fn(),
  listMerchantProducts: vi.fn(),
  listCategories: vi.fn(),
  createProduct: vi.fn(),
  changeProductStatus: vi.fn(),
  updateProductStock: vi.fn(),
  updateProduct: vi.fn(),
  updateProductPrice: vi.fn(),
  deleteProduct: vi.fn(),
}))

import { changeProductStatus, createProduct, deleteProduct, getMyShop, listCategories, listMerchantProducts, updateProductPrice, updateProductStock } from '@/api/shop'
import { uploadImage } from '@/api/upload'
import { session } from '@/utils/session'
import { mountView } from '@/test/mountView'
import MerchantProducts from './MerchantProducts.vue'

const PRODUCTS = [
  { id: 40, categoryId: 30, name: '煎饼果子', description: '现做现卖', price: 8.5, stock: 20, status: 'ON_SALE' },
  { id: 44, categoryId: 31, name: '柠檬茶', description: '现泡', price: 6, stock: 10, status: 'OFF_SALE' },
]
const CATEGORIES = [
  { id: 30, shopId: 7, name: '热销', sort: 1 },
  { id: 31, shopId: 7, name: '饮品', sort: 2 },
]

async function mountProducts(list = PRODUCTS) {
  session.save({ token: 'mt-1', role: 'MERCHANT' })
  session.saveShop({ merchantId: 12, shopId: 7, shopName: '北洋餐厅' })
  getMyShop.mockResolvedValue({ id: 7, shopName: '北洋餐厅' })
  listMerchantProducts.mockResolvedValue(list)
  listCategories.mockResolvedValue(CATEGORIES)
  const ctx = await mountView(MerchantProducts, { path: '/merchant/products' })
  await flushPromises()
  return ctx
}

async function setField(wrapper, testid, value) {
  const control = wrapper.get(`[data-testid="${testid}"]`)
  const input = control.element.tagName === 'INPUT' ? control : control.find('input')
  await input.setValue(value)
}

describe('商家商品管理', () => {
  beforeEach(() => {
    session.clear()
    vi.clearAllMocks()
    getMyShop.mockResolvedValue({ id: 7, shopName: '北洋餐厅' })
  })

  it('直接登录后即使没有本地店铺缓存也能按本人店铺加载商品', async () => {
    session.save({ token: 'mt-1', role: 'MERCHANT' })
    listMerchantProducts.mockResolvedValue(PRODUCTS)
    listCategories.mockResolvedValue(CATEGORIES)

    const { wrapper } = await mountView(MerchantProducts, { path: '/merchant/products' })
    await flushPromises()

    expect(getMyShop).toHaveBeenCalledTimes(1)
    expect(listCategories).toHaveBeenCalledWith(7)
    expect(wrapper.find('[data-testid="product-mgmt-item-40"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('还没有店铺')
  })

  it('本地店铺缓存过期时优先使用服务端的本人店铺', async () => {
    session.save({ token: 'mt-1', role: 'MERCHANT' })
    session.saveShop({ merchantId: 99, shopId: 99, shopName: '旧店铺' })
    listMerchantProducts.mockResolvedValue(PRODUCTS)
    listCategories.mockResolvedValue(CATEGORIES)

    await mountView(MerchantProducts, { path: '/merchant/products' })
    await flushPromises()

    expect(listCategories).toHaveBeenCalledWith(7)
  })

  // 拿不到「我的店铺」时不能只丢一行错误，要给出去注册/登录的可操作提示（NFR-006）。
  it('接口拿不到本人店铺时提示去注册而不是静默失败', async () => {
    session.save({ token: 'mt-1', role: 'MERCHANT' })
    getMyShop.mockRejectedValue(new Error('未绑定店铺'))

    const { wrapper } = await mountView(MerchantProducts, { path: '/merchant/products' })
    await flushPromises()

    expect(wrapper.get('.console-missing').text()).toContain('还没有店铺')
  })

  // 菜品图上传走后端 POST /images，并把返回的 url 作为预览
  it('上传菜品图调用接口并更新预览', async () => {
    uploadImage.mockResolvedValue({ url: '/uploads/dish-40.png' })
    const { wrapper } = await mountProducts()

    const input = wrapper.get('[data-testid="product-img-40"]')
    Object.defineProperty(input.element, 'files', {
      value: [new File(['x'], 'dish.png', { type: 'image/png' })],
    })
    await input.trigger('change')
    await flushPromises()

    expect(uploadImage).toHaveBeenCalledWith(expect.any(File), 'PRODUCT_IMAGE', 40)
    expect(wrapper.get('[data-testid="product-img-40-preview"]').attributes('src'))
      .toBe('/uploads/dish-40.png')
  })

  // 以前 imgSrc 只在上传时赋值，刷新后已保存的菜品图不显示。
  it('刷新后回填已保存的菜品图', async () => {
    const { wrapper } = await mountProducts([
      { ...PRODUCTS[0], imageUrl: '/uploads/saved-40.png' },
    ])

    expect(wrapper.get('[data-testid="product-img-40-preview"]').attributes('src'))
      .toBe('/uploads/saved-40.png')
  })

  // FR-010 / EX-029：价格不接受指数形式、三位小数，也不得先舍入再接受。
  it('改价时拒绝三位小数与指数形式，不发请求', async () => {
    const { wrapper } = await mountProducts()

    for (const bad of ['1.234', '1e-7', '0', '-1']) {
      await wrapper.get('[data-testid="product-mgmt-price-40"]').setValue(bad)
      await wrapper.get('[data-testid="product-mgmt-save-price-40"]').trigger('click')
      await flushPromises()
      expect(updateProductPrice).not.toHaveBeenCalled()
      expect(wrapper.text()).toContain('0.01～99999999.99')
    }
  })

  it.each([true, false])('商城商品同步改价，自动调整 %s', async auto => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(auto)
    try {
      const { wrapper } = await mountProducts([{ ...PRODUCTS[0], price: 8.5 }])
      updateProductPrice.mockRejectedValueOnce({ code: 'MALL_PRICE_REQUIRED' })
      patch.mockResolvedValueOnce({ enabled: true, price: 5, pointsPrice: auto ? 400 : 300 })
      await setField(wrapper, 'product-mgmt-price-40', '5')
      await wrapper.get('[data-testid="product-mgmt-save-price-40"]').trigger('click')
      await flushPromises()
      expect(confirm).toHaveBeenCalledOnce()
      if (!auto) {
        expect(patch).not.toHaveBeenCalled()
        const editor = wrapper.get('.points-config')
        expect(editor.text()).toContain('最多 500 积分')
        await editor.get('input').setValue('300')
        await editor.findAll('button').find(b => b.text() === '保存并上架').trigger('click')
        await flushPromises()
      }
      expect(patch).toHaveBeenCalledWith('/merchant/points/products/40', {
        enabled: true, expectedVersion: 2, newPriceCents: 500, proportional: auto,
        ...(auto ? {} : { pointsPrice: 300 }),
      })
      expect(wrapper.get('.mgmt-price').text()).toContain('5.00')
    } finally {
      confirm.mockRestore()
    }
  })

  it('店铺配送费从元转为整数分提交', async () => {
    const { wrapper } = await mountProducts()
    patch.mockResolvedValueOnce({ deliveryFeeCents: 235 })
    await wrapper.get('.settlement input').setValue('2.35')
    await wrapper.get('.settlement form').trigger('submit')
    await flushPromises()
    expect(patch).toHaveBeenCalledWith('/merchant/points/delivery', { deliveryFeeCents: 235 })
  })

  it('改价接受两位小数以内金额', async () => {
    updateProductPrice.mockResolvedValue({ id: 40, price: 9.5 })
    const { wrapper } = await mountProducts()

    await wrapper.get('[data-testid="product-mgmt-price-40"]').setValue('9.50')
    await wrapper.get('[data-testid="product-mgmt-save-price-40"]').trigger('click')
    await flushPromises()

    expect(updateProductPrice).toHaveBeenCalledWith(40, 9.5)
  })

  it('列出在售与下架的全部商品', async () => {
    const { wrapper } = await mountProducts()
    expect(listMerchantProducts).toHaveBeenCalledTimes(1)
    const onSale = wrapper.get('[data-testid="product-mgmt-item-40"]')
    expect(onSale.text()).toContain('煎饼果子')
    expect(onSale.text()).toContain('在售')
    expect(wrapper.get('[data-testid="product-mgmt-item-44"]').text()).toContain('已下架')
  })

  it('切换商品上下架调用 changeProductStatus 并更新状态', async () => {
    changeProductStatus.mockResolvedValue({ ...PRODUCTS[0], status: 'OFF_SALE' })
    const { wrapper } = await mountProducts()
    await wrapper.get('[data-testid="product-mgmt-status-40"]').trigger('click')
    await flushPromises()
    expect(changeProductStatus).toHaveBeenCalledWith(40, 'OFF_SALE')
    expect(wrapper.get('[data-testid="product-mgmt-item-40"]').text()).toContain('已下架')
  })

  it('修改库存调用 updateProductStock', async () => {
    updateProductStock.mockResolvedValue({ ...PRODUCTS[0], stock: 30 })
    const { wrapper } = await mountProducts()
    await setField(wrapper, 'product-mgmt-stock-40', '30')
    await wrapper.get('[data-testid="product-mgmt-save-stock-40"]').trigger('click')
    await flushPromises()
    expect(updateProductStock).toHaveBeenCalledWith(40, 30)
    expect(wrapper.get('[data-testid="product-mgmt-item-40"]').text()).toContain('30')
  })

  it('删除商品调用 deleteProduct 并移除该行', async () => {
    deleteProduct.mockResolvedValue(null)
    const { wrapper } = await mountProducts()
    await wrapper.get('[data-testid="product-mgmt-delete-44"]').trigger('click')
    await flushPromises()
    expect(deleteProduct).toHaveBeenCalledWith(44)
    expect(wrapper.find('[data-testid="product-mgmt-item-44"]').exists()).toBe(false)
  })

  it('新增商品调用 createProduct 并追加展示', async () => {
    createProduct.mockResolvedValue({ id: 45, categoryId: 30, name: '豆浆', price: 3.5, stock: 10, status: 'OFF_SALE' })
    const { wrapper } = await mountProducts()
    await wrapper.get('[data-testid="product-category"]').setValue('30')
    await setField(wrapper, 'product-name', '豆浆')
    await setField(wrapper, 'product-price', '3.5')
    await setField(wrapper, 'product-stock', '10')
    await wrapper.get('[data-testid="product-create-btn"]').trigger('click')
    await flushPromises()
    expect(createProduct).toHaveBeenCalledWith(7, {
      categoryId: 30,
      name: '豆浆',
      description: '',
      price: 3.5,
      stock: 10,
    })
    expect(wrapper.get('[data-testid="product-mgmt-item-45"]').text()).toContain('豆浆')
  })

  it('商品初始加载失败时展示用户可读错误状态', async () => {
    session.save({ token: 'mt-1', role: 'MERCHANT' })
    session.saveShop({ merchantId: 12, shopId: 7, shopName: '北洋餐厅' })
    listCategories.mockRejectedValue(new Error('服务器异常'))
    listMerchantProducts.mockResolvedValue([])

    const { wrapper } = await mountView(MerchantProducts, { path: '/merchant/products' })
    await flushPromises()

    expect(wrapper.get('[data-testid="product-message"]').text()).toContain('服务器异常')
  })

  it('创建商品请求未完成时禁用创建按钮', async () => {
    createProduct.mockReturnValue(new Promise(() => {}))
    const { wrapper } = await mountProducts()
    await wrapper.get('[data-testid="product-category"]').setValue('30')
    await setField(wrapper, 'product-name', '豆浆')
    await setField(wrapper, 'product-price', '3.5')
    await setField(wrapper, 'product-stock', '10')

    await wrapper.get('[data-testid="product-create-btn"]').trigger('click')
    await wrapper.vm.$nextTick()

    expect(wrapper.get('[data-testid="product-create-btn"]').element.disabled).toBe(true)
    expect(createProduct).toHaveBeenCalledTimes(1)
  })
})
