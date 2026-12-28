import { describe, expect, it } from 'vitest'
import {
  adminSummary,
  filterAdminProjects,
  filterAdminUsers,
  firstError,
  validatePasswordReset,
  validateProjectForm,
  validateUserForm
} from '../src/utils/adminForm'

describe('管理员表单校验', () => {
  it('新建账号需要合法用户名、姓名、学生/导师角色与 6–100 位密码', () => {
    const errors = validateUserForm('create', {
      username: 'bad name', realName: '', role: 'ADMIN', password: '12345'
    })
    expect(errors.username).toContain('3–50 位')
    expect(errors.realName).toBe('请输入姓名')
    expect(errors.role).toBe('请选择学生或导师角色')
    expect(errors.password).toBe('密码长度需为 6–100 位')
    expect(firstError(errors)).toBeTruthy()

    expect(validateUserForm('create', {
      username: 'stu_2026.1', realName: '测试学生', role: 'STUDENT', password: '123456'
    })).toEqual({})
  })

  it('编辑资料只校验姓名，不要求重新输入用户名和密码', () => {
    expect(validateUserForm('edit', { username: '', realName: '新姓名', role: 'ADMIN' })).toEqual({})
    expect(validateUserForm('edit', { realName: '   ' }).realName).toBe('请输入姓名')
    expect(validateUserForm('edit', { realName: '名'.repeat(51) }).realName).toContain('50')
  })

  it('重置密码校验长度与两次输入一致', () => {
    expect(validatePasswordReset({ newPassword: '123', confirmPassword: '123' }).newPassword)
      .toBe('密码长度需为 6–100 位')
    expect(validatePasswordReset({ newPassword: '123456', confirmPassword: '654321' })
      .confirmPassword).toBe('两次输入的密码不一致')
    expect(validatePasswordReset({ newPassword: '123456', confirmPassword: '123456' })).toEqual({})
  })

  it('课题必须选择学生和导师，并限制元数据长度', () => {
    const errors = validateProjectForm({
      title: ' ', studentId: null, advisorId: null, major: '专'.repeat(101)
    })
    expect(errors.title).toBe('请输入课题名称')
    expect(errors.studentId).toBe('请选择学生')
    expect(errors.advisorId).toBe('请选择导师')
    expect(errors.major).toBe('专业不能超过 100 个字符')

    expect(validateProjectForm({
      title: '有效课题', studentId: 101, advisorId: 102,
      major: '软件工程', researchDirection: '验证', topicSource: '教师科研',
      keywords: '课程；验证', description: '简介', thesisType: '设计'
    })).toEqual({})
  })
})

describe('管理员列表筛选与汇总', () => {
  const users = [
    { id: 1, role: 'STUDENT', username: 'stu001', realName: '张同学', enabled: true, projectTitle: '图书管理', advisorName: '王老师' },
    { id: 2, role: 'ADVISOR', username: 'tea001', realName: '王老师', enabled: true, studentCount: 2 },
    { id: 3, role: 'STUDENT', username: 'stu002', realName: '李同学', enabled: false, projectTitle: '二手交易', advisorName: '赵老师' }
  ]
  const projects = [
    { id: 10, title: '图书管理', major: '软件工程', student: { realName: '张同学', username: 'stu001' }, advisor: { id: 2, realName: '王老师' } },
    { id: 11, title: '二手交易', major: '计算机', student: { realName: '李同学', username: 'stu002' }, advisor: { id: 4, realName: '赵老师' } }
  ]

  it('用户可按关键词、角色与启停状态筛选', () => {
    expect(filterAdminUsers(users, { keyword: '图', role: 'ALL', status: 'ALL' }))
      .toHaveLength(1)
    expect(filterAdminUsers(users, { role: 'ADVISOR' })[0].username).toBe('tea001')
    expect(filterAdminUsers(users, { status: 'DISABLED' })[0].username).toBe('stu002')
    expect(filterAdminUsers(users, { status: 'ENABLED' })).toHaveLength(2)
  })

  it('课题可按关键词和导师筛选，汇总只统计真实数组', () => {
    expect(filterAdminProjects(projects, { keyword: '软件工程' })[0].id).toBe(10)
    expect(filterAdminProjects(projects, { advisorId: '4' })[0].id).toBe(11)
    expect(adminSummary(users, projects)).toEqual({
      studentCount: 2,
      advisorCount: 1,
      disabledCount: 1,
      projectCount: 2
    })
  })
})
