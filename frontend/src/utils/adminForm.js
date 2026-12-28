export const USERNAME_PATTERN = /^[A-Za-z0-9_.-]{3,50}$/
export const CREATABLE_ROLES = ['STUDENT', 'ADVISOR']

function trimmed(value) {
  return typeof value === 'string' ? value.trim() : ''
}

export function validateUserForm(mode, form) {
  const errors = {}
  if (mode === 'create') {
    const username = trimmed(form.username)
    if (!username) errors.username = '请输入用户名'
    else if (!USERNAME_PATTERN.test(username)) {
      errors.username = '用户名为 3–50 位字母、数字、点、下划线或短横线'
    }
  }
  const realName = trimmed(form.realName)
  if (!realName) errors.realName = '请输入姓名'
  else if (realName.length > 50) errors.realName = '姓名不能超过 50 个字符'

  if (mode === 'create') {
    if (!CREATABLE_ROLES.includes(form.role)) errors.role = '请选择学生或导师角色'
    const password = form.password || ''
    if (!password) errors.password = '请输入初始密码'
    else if (password.length < 6 || password.length > 100) {
      errors.password = '密码长度需为 6–100 位'
    }
  }
  return errors
}

export function validatePasswordReset(form) {
  const errors = {}
  const password = form.newPassword || ''
  if (!password) errors.newPassword = '请输入新密码'
  else if (password.length < 6 || password.length > 100) {
    errors.newPassword = '密码长度需为 6–100 位'
  }
  if (!form.confirmPassword) errors.confirmPassword = '请再次输入新密码'
  else if (form.confirmPassword !== password) errors.confirmPassword = '两次输入的密码不一致'
  return errors
}

export function validateProjectForm(form) {
  const errors = {}
  const title = trimmed(form.title)
  if (!title) errors.title = '请输入课题名称'
  else if (title.length > 200) errors.title = '课题名称不能超过 200 个字符'
  if (!form.studentId) errors.studentId = '请选择学生'
  if (!form.advisorId) errors.advisorId = '请选择导师'

  const limits = {
    major: [100, '专业'],
    researchDirection: [100, '研究方向'],
    topicSource: [50, '课题来源'],
    keywords: [200, '关键词'],
    description: [1000, '课题简介'],
    thesisType: [20, '论文类型']
  }
  for (const [key, [max, label]] of Object.entries(limits)) {
    if (trimmed(form[key]).length > max) errors[key] = `${label}不能超过 ${max} 个字符`
  }
  return errors
}

export function firstError(errors) {
  return Object.values(errors)[0] || ''
}

export function filterAdminUsers(users = [], filters = {}) {
  const keyword = trimmed(filters.keyword).toLowerCase()
  return users.filter((user) => {
    if (filters.role && filters.role !== 'ALL' && user.role !== filters.role) return false
    if (filters.status === 'ENABLED' && !user.enabled) return false
    if (filters.status === 'DISABLED' && user.enabled) return false
    if (keyword) {
      const text = [user.username, user.realName, user.projectTitle, user.advisorName]
        .filter(Boolean).join(' ').toLowerCase()
      if (!text.includes(keyword)) return false
    }
    return true
  })
}

export function filterAdminProjects(projects = [], filters = {}) {
  const keyword = trimmed(filters.keyword).toLowerCase()
  return projects.filter((project) => {
    if (filters.advisorId && String(project.advisor?.id) !== String(filters.advisorId)) return false
    if (keyword) {
      const text = [project.title, project.student?.realName, project.student?.username,
        project.advisor?.realName, project.major, project.researchDirection]
        .filter(Boolean).join(' ').toLowerCase()
      if (!text.includes(keyword)) return false
    }
    return true
  })
}

export function adminSummary(users = [], projects = []) {
  return {
    studentCount: users.filter((user) => user.role === 'STUDENT').length,
    advisorCount: users.filter((user) => user.role === 'ADVISOR').length,
    disabledCount: users.filter((user) => !user.enabled).length,
    projectCount: projects.length
  }
}
