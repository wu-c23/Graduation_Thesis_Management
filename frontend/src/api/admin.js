import http from './http'

export function fetchAdminUsers() {
  return http.get('/admin/users')
}

export function createAdminUser(payload) {
  return http.post('/admin/users', payload)
}

export function updateAdminUser(userId, payload) {
  return http.put(`/admin/users/${userId}`, payload)
}

export function setAdminUserStatus(userId, enabled) {
  return http.post(`/admin/users/${userId}/status`, { enabled })
}

export function resetAdminUserPassword(userId, newPassword) {
  return http.post(`/admin/users/${userId}/reset-password`, { newPassword })
}

export function fetchAdminProjects() {
  return http.get('/admin/projects')
}

export function createAdminProject(payload) {
  return http.post('/admin/projects', payload)
}

export function updateAdminProject(projectId, payload) {
  return http.put(`/admin/projects/${projectId}`, payload)
}
