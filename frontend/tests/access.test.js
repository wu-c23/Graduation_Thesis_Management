import { describe, expect, it } from 'vitest'
import { resolveRouteAccess } from '../src/utils/access'

describe('角色路由守卫', () => {
  it('未登录访问受保护页面时回到登录页并保留目标地址', () => {
    expect(resolveRouteAccess(
      { requiresAuth: true, role: 'STUDENT' },
      { token: null, user: null, fullPath: '/student' }
    )).toEqual({ path: '/login', query: { redirect: '/student' } })
  })

  it('有 Token 但没有用户信息时同样不进入工作台', () => {
    expect(resolveRouteAccess(
      { requiresAuth: true, role: 'ADMIN' },
      { token: 'token', user: null, fullPath: '/admin' }
    ).path).toBe('/login')
  })

  it('学生、导师、管理员只能进入自己的首页', () => {
    expect(resolveRouteAccess(
      { requiresAuth: true, role: 'ADMIN' },
      { token: 't', user: { role: 'STUDENT' }, fullPath: '/admin' }
    )).toBe('/student')
    expect(resolveRouteAccess(
      { requiresAuth: true, role: 'STUDENT' },
      { token: 't', user: { role: 'ADVISOR' }, fullPath: '/student' }
    )).toBe('/advisor')
    expect(resolveRouteAccess(
      { requiresAuth: true, role: 'ADMIN' },
      { token: 't', user: { role: 'ADMIN' }, fullPath: '/admin' }
    )).toBe(true)
    expect(resolveRouteAccess(
      { requiresAuth: true, role: 'ADVISOR' },
      { token: 't', user: { role: 'ADMIN' }, fullPath: '/advisor' }
    )).toBe('/admin')
  })

  it('已登录用户访问登录页会跳到对应首页，未知角色留在登录页', () => {
    expect(resolveRouteAccess(
      { guestOnly: true },
      { token: 't', user: { role: 'ADMIN' }, fullPath: '/login' }
    )).toBe('/admin')
    expect(resolveRouteAccess(
      { guestOnly: true },
      { token: 't', user: { role: 'UNKNOWN' }, fullPath: '/login' }
    )).toBe(true)
    expect(resolveRouteAccess({ guestOnly: true }, { fullPath: '/login' })).toBe(true)
  })
})
