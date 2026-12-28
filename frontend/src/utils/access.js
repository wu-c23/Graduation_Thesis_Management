import { roleHome } from '../auth/session'

/**
 * 路由守卫的纯函数版本，便于单元测试。
 * 返回 true 表示放行；返回字符串或对象表示重定向。
 */
export function resolveRouteAccess(meta = {}, { token = null, user = null, fullPath = '/' } = {}) {
  if (meta.requiresAuth && (!token || !user?.role)) {
    return { path: '/login', query: { redirect: fullPath } }
  }
  if (meta.role && token && user?.role && user.role !== meta.role) {
    return roleHome(user.role)
  }
  if (meta.guestOnly && token && user?.role) {
    const home = roleHome(user.role)
    if (home !== '/login') return home
  }
  return true
}
