import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../src/api/http', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn() }
}))

import http from '../src/api/http'
import {
  createAdminProject,
  createAdminUser,
  fetchAdminProjects,
  fetchAdminUsers,
  resetAdminUserPassword,
  setAdminUserStatus,
  updateAdminProject,
  updateAdminUser
} from '../src/api/admin'

describe('管理员 API 调用封装', () => {
  beforeEach(() => vi.clearAllMocks())

  it('账号查询、创建、编辑、启停和重置走真实后端路径', async () => {
    await fetchAdminUsers()
    expect(http.get).toHaveBeenCalledWith('/admin/users')

    const createPayload = { username: 'new_stu', password: '123456', realName: '新学生', role: 'STUDENT' }
    await createAdminUser(createPayload)
    expect(http.post).toHaveBeenCalledWith('/admin/users', createPayload)

    await updateAdminUser(12, { realName: '新姓名' })
    expect(http.put).toHaveBeenCalledWith('/admin/users/12', { realName: '新姓名' })

    await setAdminUserStatus(12, false)
    expect(http.post).toHaveBeenCalledWith('/admin/users/12/status', { enabled: false })

    await resetAdminUserPassword(12, 'newpass')
    expect(http.post).toHaveBeenCalledWith('/admin/users/12/reset-password', { newPassword: 'newpass' })
  })

  it('课题查询、创建和编辑（含改派导师）走 /admin/projects', async () => {
    await fetchAdminProjects()
    expect(http.get).toHaveBeenCalledWith('/admin/projects')

    const payload = { title: '新课题', studentId: 20, advisorId: 30 }
    await createAdminProject(payload)
    expect(http.post).toHaveBeenCalledWith('/admin/projects', payload)

    await updateAdminProject(8, { ...payload, advisorId: 31 })
    expect(http.put).toHaveBeenCalledWith('/admin/projects/8', { ...payload, advisorId: 31 })
  })
})
