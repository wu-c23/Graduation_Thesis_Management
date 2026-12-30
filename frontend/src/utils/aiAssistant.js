export const AI_MODE_REVIEW = 'REVIEW_ADVICE'
export const AI_MODE_POLISH = 'EXCERPT_POLISH'
export const AI_MAX_REVIEW_CHARS = 6000
export const AI_MAX_EXCERPT_CHARS = 6000
export const AI_MAX_GOAL_CHARS = 300
export const AI_MODE_OPTIONS = [
  { value: AI_MODE_REVIEW, label: '按评审建议改进' },
  { value: AI_MODE_POLISH, label: '论文片段润色' }
]

export function validateAiForm(form = {}) {
  const mode = form.mode
  const comments = String(form.reviewComments || '').trim()
  const excerpt = String(form.excerpt || '').trim()
  const goal = String(form.goal || '').trim()
  const errors = {}
  if (![AI_MODE_REVIEW, AI_MODE_POLISH].includes(mode)) {
    return { valid: false, errors: { mode: '请选择 AI 使用场景' }, message: '请选择 AI 使用场景' }
  }
  if (comments.length > AI_MAX_REVIEW_CHARS) errors.reviewComments = `评审建议不能超过 ${AI_MAX_REVIEW_CHARS} 字`
  if (excerpt.length > AI_MAX_EXCERPT_CHARS) errors.excerpt = `论文片段不能超过 ${AI_MAX_EXCERPT_CHARS} 字`
  if (goal.length > AI_MAX_GOAL_CHARS) errors.goal = `补充目标不能超过 ${AI_MAX_GOAL_CHARS} 字`
  if (mode === AI_MODE_REVIEW && !comments) errors.reviewComments = '请先粘贴评审/答辩建议，再生成改进方案'
  if (mode === AI_MODE_POLISH && excerpt.length < 10) errors.excerpt = '请提供需要润色的论文片段（至少 10 个字）'
  const message = Object.values(errors)[0] || ''
  return { valid: Object.keys(errors).length === 0, errors, message }
}

/**
 * 把当前课题已有记录里的真实评语整理成可编辑的评审批次，供学生粘贴更多答辩建议。
 * 不读取其它学生，不包含任何非本人的私人数据。
 */
export function collectLatestFeedback({ drafts = [], defenseApplication = null, designReviews = [] } = {}) {
  const lines = []
  const seen = new Set()
  const add = (label, text) => {
    const value = String(text || '').trim()
    if (value && !seen.has(value)) {
      seen.add(value)
      lines.push(`【${label}】${value}`)
    }
  }
  add('论文审阅', drafts?.[0]?.advisorComment)
  add('答辩资格审查', defenseApplication?.advisorComment)
  add('答辩结果评语', defenseApplication?.resultComment)
  add('设计评审', designReviews?.[0]?.comment)
  return lines.join('\n')
}

export function priorityTag(level) {
  if (level === '高') return 'danger'
  if (level === '低') return 'info'
  return 'warning'
}
