import { describe, expect, it } from 'vitest'
import {
  AI_MODE_POLISH,
  AI_MODE_REVIEW,
  collectLatestFeedback,
  priorityTag,
  validateAiForm
} from '../src/utils/aiAssistant'

describe('AI 论文助手表单校验', () => {
  it('按评审建议改进必须提供评审意见，且三种输入都有长度边界', () => {
    expect(validateAiForm({ mode: AI_MODE_REVIEW, reviewComments: '  ' }).valid).toBe(false)
    expect(validateAiForm({ mode: AI_MODE_REVIEW, reviewComments: '  ' }).errors.reviewComments)
      .toContain('请先粘贴评审/答辩建议')
    expect(validateAiForm({
      mode: AI_MODE_REVIEW,
      reviewComments: '建议补充与基线的对比实验。',
      excerpt: '',
      goal: '语言更学术'
    }).valid).toBe(true)
    expect(validateAiForm({ mode: AI_MODE_REVIEW, reviewComments: '建'.repeat(6001) }).errors.reviewComments)
      .toContain('不能超过 6000 字')
    expect(validateAiForm({ mode: AI_MODE_POLISH, excerpt: '本课题研究图书管理系统的设计与实现。' }).valid).toBe(true)
    expect(validateAiForm({ mode: AI_MODE_POLISH, excerpt: '太短' }).errors.excerpt)
      .toContain('至少 10 个字')
    expect(validateAiForm({ mode: 'AUTO_DO_HOMEWORK', reviewComments: '任意' }).errors.mode).toBeTruthy()
    expect(validateAiForm({
      mode: AI_MODE_REVIEW,
      reviewComments: '有效意见',
      goal: '目'.repeat(301)
    }).errors.goal).toContain('不能超过 300 字')
  })
})

describe('AI 上下文与展示辅助', () => {
  it('按论文审阅、答辩资格审查、答辩结果、设计评审整理当前记录', () => {
    const seed = collectLatestFeedback({
      drafts: [{ advisorComment: '研究目标需要进一步聚焦。' }],
      defenseApplication: {
        advisorComment: '建议补充实验设计。',
        resultComment: '同意通过，但需补充基线对比。'
      },
      designReviews: [{ comment: '需求分析证据不足。' }]
    })
    expect(seed).toContain('【论文审阅】研究目标需要进一步聚焦。')
    expect(seed).toContain('【答辩资格审查】建议补充实验设计。')
    expect(seed).toContain('【答辩结果评语】同意通过，但需补充基线对比。')
    expect(seed).toContain('【设计评审】需求分析证据不足。')
    expect(seed.split('\n')).toHaveLength(4)
  })

  it('空白评语不入上下文，重复标签可去重，缺省输入返回空字符串', () => {
    expect(collectLatestFeedback()).toBe('')
    expect(collectLatestFeedback({
      drafts: [{ advisorComment: '  ' }],
      defenseApplication: { advisorComment: '建议补充实验。' },
      designReviews: [{ comment: '建议补充实验。' }]
    }).split('\n')).toHaveLength(1)
    expect(collectLatestFeedback({
      drafts: [{ advisorComment: '同一条评语' }],
      defenseApplication: { advisorComment: '同一条评语' }
    }).split('\n')).toHaveLength(1)
  })

  it('优先级映射到可读标签', () => {
    expect(priorityTag('高')).toBe('danger')
    expect(priorityTag('中')).toBe('warning')
    expect(priorityTag('低')).toBe('info')
    expect(priorityTag('未知')).toBe('warning')
  })
})
