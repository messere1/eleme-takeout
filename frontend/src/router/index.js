import { createRouter, createWebHistory } from 'vue-router'
import Home from '@/views/Home.vue'
import Login from '@/views/Login.vue'
import Register from '@/views/Register.vue'
import Shop from '@/views/Shop.vue'
import Cart from '@/views/Cart.vue'
import Orders from '@/views/Orders.vue'
import OrderDetail from '@/views/OrderDetail.vue'
import Profile from '@/views/Profile.vue'
import ProfileHome from '@/views/ProfileHome.vue'
import Coupons from '@/views/Coupons.vue'
import MerchantConsole from '@/views/MerchantConsole.vue'
import MerchantProducts from '@/views/MerchantProducts.vue'
import MerchantOrders from '@/views/MerchantOrders.vue'
import MerchantProfile from '@/views/MerchantProfile.vue'
import Admin from '@/views/Admin.vue'
import Rider from '@/views/Rider.vue'
import Pay from '@/views/Pay.vue'
import Search from '@/views/Search.vue'
import Wallet from '@/views/Wallet.vue'
import Points from '@/views/Points.vue'
import Checkout from '@/views/Checkout.vue'
import Refunds from '@/views/Refunds.vue'
import MerchantRefunds from '@/views/MerchantRefunds.vue'
import AdminWallet from '@/views/AdminWallet.vue'
import AdminPoints from '@/views/AdminPoints.vue'
import AdminRefunds from '@/views/AdminRefunds.vue'
import AdminMonitor from '@/views/AdminMonitor.vue'
import OrderReview from '@/views/OrderReview.vue'
import ShopReviews from '@/views/ShopReviews.vue'
import MerchantReviews from '@/views/MerchantReviews.vue'
import Messages from '@/views/Messages.vue'
import ChatRoom from '@/views/ChatRoom.vue'
import { session } from '@/utils/session'

const routes = [
  { path: '/', name: 'home', component: Home },
  { path: '/login', name: 'login', component: Login },
  { path: '/register', name: 'register', component: Register },
  { path: '/shops/:id', name: 'shop', component: Shop },
  { path: '/shops/:id/reviews', name: 'shop-reviews', component: ShopReviews },
  { path: '/cart', name: 'cart', component: Cart },
  { path: '/orders', name: 'orders', component: Orders },
  { path: '/orders/:id', name: 'order-detail', component: OrderDetail },
  { path: '/orders/:id/review', name: 'order-review', component: OrderReview },
  { path: '/messages', name: 'messages', component: Messages },
  { path: '/messages/:id', name: 'chat', component: ChatRoom },
  { path: '/profile', name: 'profile', component: ProfileHome },
  { path: '/profile/edit', name: 'profile-edit', component: Profile },
  { path: '/coupons', name: 'coupons', component: Coupons },
  { path: '/merchant', name: 'merchant-console', component: MerchantConsole },
  { path: '/merchant/products', name: 'merchant-products', component: MerchantProducts },
  { path: '/merchant/orders', name: 'merchant-orders', component: MerchantOrders },
  { path: '/merchant/reviews', name: 'merchant-reviews', component: MerchantReviews },
  { path: '/merchant/messages', name: 'merchant-messages', component: Messages },
  { path: '/merchant/messages/:id', name: 'merchant-chat', component: ChatRoom },
  { path: '/merchant/refunds', name: 'merchant-refunds', component: MerchantRefunds },
  { path: '/merchant/profile', name: 'merchant-profile', component: MerchantProfile },
  { path: '/search', name: 'search', component: Search },
  { path: '/orders/:id/pay', name: 'pay', component: Pay },
  { path: '/orders/:id/checkout', name: 'checkout', component: Checkout },
  { path: '/wallet', name: 'wallet', component: Wallet },
  { path: '/points', name: 'points', component: Points },
  { path: '/refunds', name: 'refunds', component: Refunds },
  { path: '/admin', name: 'admin', component: Admin },
  { path: '/admin/users', name: 'admin-users', component: Admin, props: { initialTab: 'users' } },
  { path: '/admin/merchants', name: 'admin-merchants', component: Admin, props: { initialTab: 'merchants' } },
  { path: '/admin/wallet', name: 'admin-wallet', component: AdminWallet },
  { path: '/admin/points', name: 'admin-points', component: AdminPoints },
  { path: '/admin/refunds', name: 'admin-refunds', component: AdminRefunds },
  { path: '/admin/monitor', name: 'admin-monitor', component: AdminMonitor },
  { path: '/rider', name: 'rider', component: Rider },
  { path: '/rider/messages', name: 'rider-messages', component: Messages },
  { path: '/rider/messages/:id', name: 'rider-chat', component: ChatRoom },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

const CUSTOMER_ONLY = new Set(['/cart', '/orders', '/profile', '/profile/edit', '/wallet', '/points', '/refunds', '/coupons'])
router.beforeEach((to) => {
  const auth = session.load()
  const role = auth?.role || ''
  if (
    CUSTOMER_ONLY.has(to.path)
    || to.path.startsWith('/orders/')
    || to.path === '/messages'
    || to.path.startsWith('/messages/')
  ) {
    if (!auth) return { path: '/login' }
    if (role !== 'CUSTOMER') return { path: '/' }
  }
  if (to.path.startsWith('/merchant')) {
    if (role !== 'MERCHANT') return { path: '/login' }
  }
  if (to.path.startsWith('/admin')) {
    if (role !== 'ADMIN') return { path: '/login' }
  }
  if (to.path.startsWith('/rider')) {
    if (role !== 'RIDER') return { path: '/login' }
  }
  if (role === 'MERCHANT' && !to.path.startsWith('/merchant') && to.path !== '/login') return { path: '/merchant' }
  if (role === 'ADMIN' && !to.path.startsWith('/admin') && to.path !== '/login') return { path: '/admin' }
  if (role === 'RIDER' && !to.path.startsWith('/rider') && to.path !== '/login') return { path: '/rider' }
  return true
})

export default router
