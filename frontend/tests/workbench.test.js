import { describe, expect, it } from 'vitest'
import {
  buildMaterialRows,
  canApplyForDefense,
  canFinalizeThesis,
  defenseLockedState,
  filterAdvisorStudents,
  hasApprovedCoreMaterials,
  isThesisSubmittable,
  progressPercent,
  testMetricLabel
} from '../src/utils/workbench'
import { thesisStatusMeta } from '../src/utils/status'

describe('学生工作台状态展示与操作边界', () => {
  const artifacts = [
    { id: 3, type: 'REQUIREMENT', status: 'APPROVED' },
    { id: 2, type: 'REQUIREMENT', status: 'RETURNED' },
    { id: 4, type: 'PROTOTYPE', status: 'APPROVED' }
  ]

  it('材料行只取每个类型的最新提交，并据此判断评审前置', () => {
    const rows = buildMaterialRows(artifacts)
    expect(rows.map((row) => row.type)).toEqual(['REQUIREMENT', 'PROTOTYPE', 'TEST_REPORT'])
    expect(rows[0].latest.id).toBe(3)
    expect(rows[2].latest).toBeNull()
    expect(hasApprovedCoreMaterials(artifacts)).toBe(true)
    expect(hasApprovedCoreMaterials([
      { id: 5, type: 'REQUIREMENT', status: 'SUBMITTED' },
      { id: 4, type: 'PROTOTYPE', status: 'APPROVED' }
    ])).toBe(false)
  })

  it('待审阅、待定稿、已退回可再次提交，定稿后仅退回答辩时可提交修订版', () => {
    expect(isThesisSubmittable({ status: 'NOT_STARTED' }, null)).toBe(true)
    expect(isThesisSubmittable({ status: 'IN_REVIEW' }, null)).toBe(false)
    expect(isThesisSubmittable({ status: 'APPROVED' }, null)).toBe(true)
    expect(isThesisSubmittable({ status: 'RETURNED' }, null)).toBe(true)
    expect(isThesisSubmittable({ status: 'FINALIZED' }, null)).toBe(false)
    expect(isThesisSubmittable({ status: 'FINALIZED' }, { status: 'RETURNED' })).toBe(true)
    expect(isThesisSubmittable({ status: 'FINALIZED' }, { status: 'APPROVED' })).toBe(false)
    expect(isThesisSubmittable({ status: 'FINALIZED' }, { status: 'COMPLETED' })).toBe(false)
  })

  it('只有最新已通过、查重率不高于 30% 且未锁定的稿件显示确认定稿', () => {
    const approved = { status: 'APPROVED', finalized: false, similarityRate: 30 }
    expect(canFinalizeThesis(approved)).toBe(true)
    expect(canFinalizeThesis({ ...approved, similarityRate: 31 })).toBe(false)
    expect(canFinalizeThesis({ ...approved, similarityRate: null })).toBe(false)
    expect(canFinalizeThesis({ ...approved, finalized: true })).toBe(false)
    expect(canFinalizeThesis({ ...approved, status: 'SUBMITTED' })).toBe(false)
    expect(canFinalizeThesis(approved, true)).toBe(false)
    expect(canFinalizeThesis(null)).toBe(false)
  })

  it('答辩锁定与申请资格按业务状态推导', () => {
    expect(defenseLockedState({ status: 'SUBMITTED' })).toBe(false)
    expect(defenseLockedState({ status: 'APPROVED' })).toBe(true)
    expect(canApplyForDefense({ status: 'FINALIZED' }, null)).toBe(true)
    expect(canApplyForDefense({ status: 'FINALIZED' }, { status: 'RETURNED' })).toBe(true)
    expect(canApplyForDefense({ status: 'FINALIZED' }, { status: 'SUBMITTED' })).toBe(false)
    expect(canApplyForDefense({ status: 'APPROVED' }, null)).toBe(false)
    expect(thesisStatusMeta('FINALIZED')).toEqual({ label: '已定稿', tag: 'success' })
    expect(thesisStatusMeta('RETURNED')).toEqual({ label: '已退回', tag: 'danger' })
  })
})

describe('导师总览纯函数', () => {
  const students = [
    { studentName: '张同学', username: 'stu001', title: '图书管理', completedStepCount: 5, pendingCount: 1 },
    { studentName: '李同学', username: 'stu002', title: '二手交易', completedStepCount: 2, pendingCount: 3 },
    { studentName: '王同学', username: 'stu003', title: '图书推荐', completedStepCount: 6, pendingCount: 0 }
  ]

  it('关键词、待办、完成状态筛选后可按进度或待办排序', () => {
    expect(filterAdvisorStudents(students, { keyword: '图书' }).map((row) => row.username))
      .toEqual(['stu001', 'stu003'])
    expect(filterAdvisorStudents(students, { filterStatus: 'PENDING' })).toHaveLength(2)
    expect(filterAdvisorStudents(students, { filterStatus: 'COMPLETED' })[0].username).toBe('stu003')
    expect(filterAdvisorStudents(students, { sortMode: 'PROGRESS_DESC' })[0].username).toBe('stu003')
    expect(filterAdvisorStudents(students, { sortMode: 'PENDING_DESC' })[0].username).toBe('stu002')
  })

  it('进度百分比、测试统计与空值展示保持一致', () => {
    expect(progressPercent({ completedStepCount: 3 })).toBe(50)
    expect(progressPercent(null)).toBe(0)
    expect(testMetricLabel({ testCaseCount: 50, testPassRate: 98, defectCount: 2 }))
      .toBe('用例 50 · 通过率 98% · 缺陷 2')
    expect(testMetricLabel({})).toBe('未填写测试统计')
    expect(testMetricLabel(null)).toBe('—')
  })
})
