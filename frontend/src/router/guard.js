// 路由访问控制：登录态、顾客专属区与各角色工作区的访问策略集中在此，
// 路由表只声明页面，导航守卫只做调用（关注点分离，便于独立测试）。
import { session } from '@/utils/session'

const CUSTOMER_ONLY_PATHS = new Set([
  '/cart',
  '/orders',
  '/profile',
  '/profile/edit',
  '/wallet',
  '/points',
  '/refunds',
  '/coupons',
])

// 角色 -> 工作区前缀（新增角色只需登记一条规则）。
const ROLE_WORKSPACES = [
  { role: 'MERCHANT', prefix: '/merchant' },
  { role: 'ADMIN', prefix: '/admin' },
  { role: 'RIDER', prefix: '/rider' },
]

function isCustomerArea(path) {
  return CUSTOMER_ONLY_PATHS.has(path)
    || path.startsWith('/orders/')
    || path === '/messages'
    || path.startsWith('/messages/')
}

/**
 * 解析一次导航应去往哪里：返回 true 表示放行，否则返回重定向目标。
 */
export function resolveNavigation(to) {
  const auth = session.load()
  const role = auth?.role || ''
  const path = to.path

  if (isCustomerArea(path)) {
    if (!auth) return { path: '/login' }
    if (role !== 'CUSTOMER') return { path: '/' }
  }

  for (const workspace of ROLE_WORKSPACES) {
    if (path.startsWith(workspace.prefix) && role !== workspace.role) {
      return { path: '/login' }
    }
  }

  // 已登录的非顾客角色访问其他区域时，回到自己的工作区。
  const ownWorkspace = ROLE_WORKSPACES.find((workspace) => workspace.role === role)
  if (ownWorkspace && !path.startsWith(ownWorkspace.prefix) && path !== '/login') {
    return { path: ownWorkspace.prefix }
  }
  return true
}
