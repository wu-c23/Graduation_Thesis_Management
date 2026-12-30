import http from './http'

export function fetchAiStatus() {
  return http.get('/student/ai/status')
}

export function generateAiAdvice(payload) {
  // 真实大模型生成可能超过普通接口 5 秒超时；仅此请求放宽到 65 秒。
  return http.post('/student/ai/advice', payload, { timeout: 65000 })
}

export function fetchAiHistory(limit = 8) {
  return http.get('/student/ai/history', { params: { limit } })
}
