import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../src/api/http', () => ({
  default: { get: vi.fn(), post: vi.fn() }
}))

import http from '../src/api/http'
import { fetchAiHistory, fetchAiStatus, generateAiAdvice } from '../src/api/ai'

describe('AI 论文助手 API 封装', () => {
  beforeEach(() => vi.clearAllMocks())

  it('状态与历史走学生专属路径，历史默认取最近 8 条', async () => {
    await fetchAiStatus()
    expect(http.get).toHaveBeenCalledWith('/student/ai/status')
    await fetchAiHistory()
    expect(http.get).toHaveBeenCalledWith('/student/ai/history', { params: { limit: 8 } })
    await fetchAiHistory(20)
    expect(http.get).toHaveBeenCalledWith('/student/ai/history', { params: { limit: 20 } })
  })

  it('生成请求使用真实路径，并把单次超时放宽到 65 秒', async () => {
    const payload = {
      mode: 'REVIEW_ADVICE',
      reviewComments: '建议补充与基线的对比实验。',
      excerpt: '',
      goal: ''
    }
    await generateAiAdvice(payload)
    expect(http.post).toHaveBeenCalledWith('/student/ai/advice', payload, { timeout: 65000 })
  })
})
