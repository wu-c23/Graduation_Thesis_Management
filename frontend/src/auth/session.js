const TOKEN_KEY = 'thesis.token'
const USER_KEY = 'thesis.user'

export function saveSession(token, user) {
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY)
}

export function getStoredUser() {
  const raw = localStorage.getItem(USER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    clearSession()
    return null
  }
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

export function roleHome(role) {
  if (role === 'ADVISOR') return '/advisor'
  if (role === 'STUDENT') return '/student'
  if (role === 'ADMIN') return '/admin'
  return '/login'
}

export function roleLabel(role) {
  if (role === 'ADVISOR') return '导师'
  if (role === 'STUDENT') return '学生'
  if (role === 'ADMIN') return '管理员'
  return '未知角色'
}
