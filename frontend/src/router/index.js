import { createRouter, createWebHistory } from 'vue-router'
import { resolveRouteAccess } from '../utils/access'
import { getStoredUser, getToken } from '../auth/session'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/login' },
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
      meta: { title: '登录', guestOnly: true }
    },
    {
      path: '/student',
      name: 'student',
      component: () => import('../views/StudentWorkbenchView.vue'),
      meta: { title: '学生工作台', requiresAuth: true, role: 'STUDENT' }
    },
    {
      path: '/advisor',
      name: 'advisor',
      component: () => import('../views/AdvisorHomeView.vue'),
      meta: { title: '导师工作台', requiresAuth: true, role: 'ADVISOR' }
    },
    {
      path: '/admin',
      name: 'admin',
      component: () => import('../views/AdminHomeView.vue'),
      meta: { title: '管理员工作台', requiresAuth: true, role: 'ADMIN' }
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/login'
    }
  ]
})

router.beforeEach((to) => resolveRouteAccess(to.meta, {
  token: getToken(),
  user: getStoredUser(),
  fullPath: to.fullPath
}))

router.afterEach((to) => {
  document.title = `${to.meta.title || '首页'} · 毕业论文过程管理平台`
})

export default router
