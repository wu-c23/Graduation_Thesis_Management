export const STUDENT_MATERIAL_TYPES = [
  { type: 'REQUIREMENT', label: '需求文档', rule: 'PDF / DOCX / ZIP，或外部文档链接' },
  { type: 'PROTOTYPE', label: '原型', rule: '图片 / ZIP，或 Axure、Figma、墨刀链接' },
  { type: 'TEST_REPORT', label: '测试报告', rule: 'PDF / DOCX / ZIP，或测试报告链接；可附测试统计' }
]

export const MAX_UPLOAD_BYTES = 20 * 1024 * 1024
export const ALLOWED_EXTENSIONS = ['pdf', 'docx', 'zip', 'png', 'jpg', 'jpeg']
export const THESIS_EXTENSIONS = ['pdf', 'docx', 'zip']

export function latestByType(artifacts = []) {
  const map = {}
  for (const artifact of artifacts) {
    if (!map[artifact.type]) map[artifact.type] = artifact
  }
  return map
}

export function buildMaterialRows(artifacts = [], types = STUDENT_MATERIAL_TYPES) {
  const latest = latestByType(artifacts)
  return types.map((item) => ({ ...item, latest: latest[item.type] || null }))
}

export function hasApprovedCoreMaterials(artifacts = []) {
  const latest = latestByType(artifacts)
  return latest.REQUIREMENT?.status === 'APPROVED' && latest.PROTOTYPE?.status === 'APPROVED'
}

export function defenseLockedState(application) {
  return ['APPROVED', 'COMPLETED'].includes(application?.status)
}

export function isThesisSubmittable(summary, application) {
  if (defenseLockedState(application)) return false
  const status = summary?.status
  if (status === 'IN_REVIEW') return false
  if (status === 'FINALIZED') return application?.status === 'RETURNED'
  return true
}

export function canFinalizeThesis(row, locked = false) {
  return Boolean(
    row
    && row.status === 'APPROVED'
    && !row.finalized
    && row.similarityRate != null
    && row.similarityRate <= 30
    && !locked
  )
}

export function canApplyForDefense(summary, application) {
  return summary?.status === 'FINALIZED'
    && (!application || application.status === 'RETURNED')
}

export function filterAdvisorStudents(students = [], options = {}) {
  const { keyword = '', filterStatus = 'ALL', sortMode = 'DEFAULT' } = options
  const query = keyword.trim().toLowerCase()
  let rows = students.filter((row) => {
    if (query) {
      const text = `${row.studentName} ${row.username} ${row.title}`.toLowerCase()
      if (!text.includes(query)) return false
    }
    if (filterStatus === 'PENDING') return row.pendingCount > 0
    if (filterStatus === 'COMPLETED') return row.completedStepCount === 6
    if (filterStatus === 'IN_PROGRESS') return row.completedStepCount < 6
    return true
  })
  rows = [...rows]
  if (sortMode === 'PROGRESS_DESC') {
    rows.sort((left, right) => right.completedStepCount - left.completedStepCount)
  } else if (sortMode === 'PENDING_DESC') {
    rows.sort((left, right) => right.pendingCount - left.pendingCount)
  }
  return rows
}

export function progressPercent(row) {
  return Math.round((row?.completedStepCount || 0) / 6 * 100)
}

export function artifactSourceLabel(row) {
  if (!row) return '—'
  return row.fileName || row.externalUrl || '—'
}

export function testMetricLabel(row) {
  if (!row) return '—'
  const parts = []
  if (row.testCaseCount !== null && row.testCaseCount !== undefined) {
    parts.push(`用例 ${row.testCaseCount}`)
  }
  if (row.testPassRate !== null && row.testPassRate !== undefined) {
    parts.push(`通过率 ${row.testPassRate}%`)
  }
  if (row.defectCount !== null && row.defectCount !== undefined) {
    parts.push(`缺陷 ${row.defectCount}`)
  }
  return parts.length ? parts.join(' · ') : '未填写测试统计'
}
