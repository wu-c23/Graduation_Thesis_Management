<template>
  <div class="page-shell" v-loading="loading">
    <header class="page-header">
      <div>
        <h1>导师工作台</h1>
        <p class="subtitle">
          {{ user?.realName || '导师' }} · 名下学生进度与待处理事项
        </p>
      </div>
      <div class="header-actions">
        <el-tag type="warning" effect="plain">{{ roleLabel(user?.role || 'ADVISOR') }}</el-tag>
        <span class="user-name">{{ user?.realName || '' }}</span>
        <el-button @click="handleLogout">退出登录</el-button>
      </div>
    </header>

    <el-alert
      v-if="loadError"
      class="placeholder-banner"
      type="error"
      :closable="false"
      show-icon
      :title="loadError"
    />
    <el-alert
      v-else
      class="placeholder-banner"
      type="info"
      :closable="false"
      show-icon
      title="导师总览实时汇总进度矩阵、论文审阅与答辩待办；材料、周报、论文、答辩与仓库信息均来自真实业务数据。"
    />

    <el-row :gutter="16" class="stats-row">
      <el-col :xs="24" :sm="12" :lg="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">名下学生</div>
          <div class="stat-value">{{ summary?.studentCount ?? 0 }}</div>
          <div class="stat-hint">
            {{ summary?.completedStudentCount ?? 0 }} 人已完成六步
          </div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">待审核材料</div>
          <div class="stat-value">{{ summary?.pendingArtifactCount ?? 0 }}</div>
          <div class="stat-hint">含需求、原型与测试报告</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">待批阅周报</div>
          <div class="stat-value">{{ summary?.pendingWeeklyReportCount ?? 0 }}</div>
          <div class="stat-hint">{{ summary?.pendingStudentCount ?? 0 }} 名学生有待办</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">待审论文</div>
          <div class="stat-value">{{ summary?.pendingThesisCount ?? 0 }}</div>
          <div class="stat-hint">{{ summary?.thesisFinalizedCount ?? 0 }} 人论文已定稿</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">待审答辩</div>
          <div class="stat-value">{{ summary?.pendingDefenseCount ?? 0 }}</div>
          <div class="stat-hint">{{ summary?.defenseCompletedCount ?? 0 }} 人已完成答辩</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">平均完成率</div>
          <div class="stat-value">{{ summary?.averageCompletionRate ?? 0 }}%</div>
          <el-progress
            :percentage="summary?.averageCompletionRate ?? 0"
            :stroke-width="6"
            :show-text="false"
          />
        </el-card>
      </el-col>
    </el-row>

    <el-card class="section-card" shadow="never">
      <template #header>
        <div class="overview-header">
          <span class="card-title">学生进度总览</span>
          <div class="overview-tools">
            <el-input
              v-model="keyword"
              clearable
              placeholder="搜索学生或课题"
              class="search-input"
            />
            <el-select v-model="filterStatus" class="filter-select">
              <el-option label="全部学生" value="ALL" />
              <el-option label="有待办" value="PENDING" />
              <el-option label="进行中" value="IN_PROGRESS" />
              <el-option label="已完成六步" value="COMPLETED" />
            </el-select>
            <el-select v-model="sortMode" class="filter-select">
              <el-option label="默认顺序" value="DEFAULT" />
              <el-option label="进度从高到低" value="PROGRESS_DESC" />
              <el-option label="待办从多到少" value="PENDING_DESC" />
            </el-select>
          </div>
        </div>
      </template>

      <el-table :data="filteredStudents" stripe>
        <el-table-column prop="studentName" label="学生" width="96" />
        <el-table-column prop="username" label="学号" width="104" />
        <el-table-column prop="title" label="课题" min-width="180" show-overflow-tooltip />
        <el-table-column label="六步进度" width="158">
          <template #default="{ row }">
            <div class="step-dots">
              <span
                v-for="step in row.steps"
                :key="step.key"
                class="step-dot"
                :class="stepStatusMeta(step.status).tag"
                :title="`${step.title}：${stepStatusMeta(step.status).label}`"
              />
            </div>
            <el-progress
              :percentage="progressPercent(row)"
              :stroke-width="6"
              :show-text="false"
              class="row-progress"
            />
            <span class="small muted">{{ row.completedStepCount }} / 6 步</span>
          </template>
        </el-table-column>
        <el-table-column prop="currentStage" label="当前阶段" width="126">
          <template #default="{ row }">
            <el-tag :type="stageTagType(row.currentStepStatus)" effect="plain">
              {{ row.currentStage }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="论文" width="104">
          <template #default="{ row }">
            <el-tag :type="thesisStatusMeta(row.thesisStatus).tag" effect="plain" size="small">
              {{ row.thesisStatusLabel || thesisStatusMeta(row.thesisStatus).label }}
            </el-tag>
            <div v-if="row.latestThesisVersion" class="small muted">
              第 {{ row.latestThesisVersion }} 版
            </div>
          </template>
        </el-table-column>
        <el-table-column label="答辩" width="118">
          <template #default="{ row }">
            <el-tag :type="defenseStatusMeta(row.defenseStatus).tag" effect="plain" size="small">
              {{ row.defenseStatusLabel || defenseStatusMeta(row.defenseStatus).label }}
            </el-tag>
            <div v-if="row.defenseScore != null" class="small muted">
              {{ row.defenseScore }} 分
            </div>
          </template>
        </el-table-column>
        <el-table-column label="待处理" width="84">
          <template #default="{ row }">
            <el-badge v-if="row.pendingCount > 0" :value="row.pendingCount" type="warning" />
            <span v-else class="muted">0</span>
          </template>
        </el-table-column>
        <el-table-column label="最近动态" width="140">
          <template #default="{ row }">
            <span class="small">{{ formatDateTime(row.lastActiveAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button size="small" @click="openDetail(row)">查看详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty
        v-if="!loading && filteredStudents.length === 0 && !loadError"
        :description="students.length === 0 ? '名下暂无学生' : '没有符合筛选条件的学生'"
      />
      <p class="tab-note">
        进度矩阵按六步顺序展示，并同步显示论文与答辩状态；“最近动态”取材料、周报、设计评审、
        仓库同步、论文审阅与答辩节点中的最新时间。导师只能查看自己名下的学生。
      </p>
    </el-card>

    <el-drawer v-model="drawerVisible" title="学生进度详情" size="760px">
      <div v-if="detailLoading" class="detail-loading" v-loading="true">
        正在加载学生详情…
      </div>
      <template v-else-if="detail">
        <div class="detail-head">
          <h3>{{ detail.student.realName }} · {{ detail.title }}</h3>
          <p class="muted">
            导师：{{ detail.advisor.realName }} · 已通过 {{ detail.completedStepCount }} / 6 步
          </p>
        </div>
        <el-steps direction="vertical" :active="detail.completedStepCount" finish-status="success">
          <el-step
            v-for="step in detail.steps"
            :key="step.key"
            :title="step.title"
            :description="step.description"
          />
        </el-steps>

        <el-divider content-position="left">材料审核</el-divider>
        <el-table :data="detail.artifacts" size="small" stripe>
          <el-table-column prop="typeLabel" label="类型" width="86" />
          <el-table-column label="提交内容" min-width="150">
            <template #default="{ row }">
              <a
                v-if="row.externalUrl"
                class="link-text"
                :href="row.externalUrl"
                target="_blank"
                rel="noopener noreferrer"
                :title="row.externalUrl"
              >{{ row.externalUrl }}</a>
              <span v-else>{{ row.fileName || '—' }}</span>
              <div class="muted small">{{ formatDateTime(row.submittedAt) }}</div>
              <div v-if="row.type === 'TEST_REPORT'" class="metric-line">
                {{ testMetricLabel(row) }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="审核结果" width="140">
            <template #default="{ row }">
              <el-tag :type="artifactStatusMeta(row.status).tag" effect="plain" size="small">
                {{ artifactStatusMeta(row.status).label }}
              </el-tag>
              <div v-if="row.score != null" class="small">{{ row.score }} 分</div>
              <div v-if="row.feedback" class="feedback-text">{{ row.feedback }}</div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button
                  v-if="row.downloadable"
                  link
                  type="primary"
                  @click="handleDownload(row)"
                >下载</el-button>
                <template v-if="row.status === 'SUBMITTED'">
                  <el-button link type="success" @click="openArtifactReview(row, 'APPROVED')">
                    通过
                  </el-button>
                  <el-button link type="danger" @click="openArtifactReview(row, 'RETURNED')">
                    退回
                  </el-button>
                </template>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <el-empty
          v-if="!detail.artifacts?.length"
          description="学生尚未提交材料"
          :image-size="68"
        />

        <el-divider content-position="left">设计评审</el-divider>
        <el-alert
          v-if="!materialsApproved"
          type="info"
          :closable="false"
          show-icon
          title="需求文档与原型的最新版本均审核通过后，才能提交设计评审。"
          class="design-alert"
        />
        <el-form v-else :model="designForm" label-position="top" class="design-form">
          <el-row :gutter="16">
            <el-col :xs="24" :sm="10">
              <el-form-item label="评分（0–100）">
                <el-input-number
                  v-model="designForm.score"
                  :min="0"
                  :max="100"
                  :step="1"
                  class="score-input"
                />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="14">
              <el-form-item label="评审结论">
                <el-radio-group v-model="designForm.result">
                  <el-radio-button value="PASS">通过</el-radio-button>
                  <el-radio-button value="RETURN">退回</el-radio-button>
                </el-radio-group>
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="评审意见">
            <el-input
              v-model="designForm.comment"
              type="textarea"
              :rows="2"
              maxlength="1000"
              show-word-limit
              placeholder="填写设计评审意见（可选）"
            />
          </el-form-item>
          <el-button type="primary" :loading="designSubmitting" @click="submitDesignReview">
            提交设计评审
          </el-button>
        </el-form>

        <el-table :data="detail.designReviews" size="small" stripe class="review-table">
          <el-table-column label="轮次" width="70">
            <template #default="{ row }">第 {{ row.roundNo }} 轮</template>
          </el-table-column>
          <el-table-column label="结论" width="86">
            <template #default="{ row }">
              <el-tag :type="designResultMeta(row.result).tag" effect="plain" size="small">
                {{ designResultMeta(row.result).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="评分" width="66">
            <template #default="{ row }">{{ row.score }} 分</template>
          </el-table-column>
          <el-table-column prop="comment" label="评语" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ row.comment || '—' }}</template>
          </el-table-column>
          <el-table-column label="评审时间" width="145">
            <template #default="{ row }">{{ formatDateTime(row.reviewedAt) }}</template>
          </el-table-column>
        </el-table>
        <el-empty
          v-if="!detail.designReviews?.length"
          description="暂无设计评审记录"
          :image-size="68"
        />

        <el-divider content-position="left">周报批阅</el-divider>
        <el-table :data="detail.weeklyReports" size="small" stripe>
          <el-table-column label="周次" width="70">
            <template #default="{ row }">第 {{ row.weekNo }} 周</template>
          </el-table-column>
          <el-table-column prop="content" label="本周进展" min-width="180" show-overflow-tooltip />
          <el-table-column label="状态" width="86">
            <template #default="{ row }">
              <el-tag :type="weeklyStatusMeta(row.status).tag" effect="plain" size="small">
                {{ weeklyStatusMeta(row.status).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="批阅意见" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ row.comment || '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="118">
            <template #default="{ row }">
              <div v-if="row.status === 'SUBMITTED'" class="row-actions">
                <el-button link type="success" @click="openWeeklyReview(row, 'REVIEWED')">
                  批阅
                </el-button>
                <el-button link type="danger" @click="openWeeklyReview(row, 'RETURNED')">
                  退回
                </el-button>
              </div>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
        <el-empty
          v-if="!detail.weeklyReports?.length"
          description="学生尚未提交周报"
          :image-size="68"
        />

        <el-divider content-position="left">代码仓库</el-divider>
        <el-descriptions
          v-if="detail.repoBinding"
          :column="2"
          border
          size="small"
          class="repo-info"
        >
          <el-descriptions-item label="仓库地址">
            <a
              class="link-text"
              :href="detail.repoBinding.repoUrl"
              target="_blank"
              rel="noopener noreferrer"
            >{{ detail.repoBinding.repoUrl }}</a>
          </el-descriptions-item>
          <el-descriptions-item label="平台">
            {{ detail.repoBinding.repoHost === 'GITEE' ? 'Gitee' : 'GitHub' }}
          </el-descriptions-item>
          <el-descriptions-item label="提交数">
            {{ detail.repoBinding.commitCount ?? 0 }}
          </el-descriptions-item>
          <el-descriptions-item label="同步状态">
            <el-tag :type="repoStatusMeta(detail.repoBinding.syncStatus).tag" effect="plain" size="small">
              {{ repoStatusMeta(detail.repoBinding.syncStatus).label }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="最近提交">
            {{ formatDateTime(detail.repoBinding.latestCommitAt) }}
          </el-descriptions-item>
          <el-descriptions-item label="最近同步">
            {{ formatDateTime(detail.repoBinding.lastSyncAt) }}
          </el-descriptions-item>
        </el-descriptions>
        <el-empty
          v-else
          description="学生尚未绑定代码仓库"
          :image-size="68"
        />

        <el-divider content-position="left">论文稿件</el-divider>
        <el-table :data="detail.thesisDrafts || []" size="small" stripe empty-text="学生尚未提交论文稿件">
          <el-table-column label="版本" width="68">
            <template #default="{ row }">第 {{ row.versionNo }} 版</template>
          </el-table-column>
          <el-table-column prop="title" label="论文题目" min-width="150" show-overflow-tooltip />
          <el-table-column label="文件" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.fileName }}
              <div v-if="row.note" class="muted small">{{ row.note }}</div>
            </template>
          </el-table-column>
          <el-table-column label="查重率" width="76">
            <template #default="{ row }">
              {{ row.similarityRate == null ? '—' : row.similarityRate + '%' }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="104">
            <template #default="{ row }">
              <el-tag :type="thesisStatusMeta(row.status).tag" effect="plain" size="small">
                {{ thesisStatusMeta(row.status).label }}
              </el-tag>
              <el-tag v-if="row.finalized" type="success" effect="dark" size="small" class="final-tag">
                定稿
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="审阅意见" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">{{ row.advisorComment || '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="118">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button link type="primary" @click="handleThesisDownload(row)">下载</el-button>
                <template v-if="row.status === 'SUBMITTED'">
                  <el-button link type="success" @click="openThesisReview(row, 'APPROVED')">
                    通过
                  </el-button>
                  <el-button link type="danger" @click="openThesisReview(row, 'RETURNED')">
                    退回
                  </el-button>
                </template>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <el-divider content-position="left">答辩申请</el-divider>
        <template v-if="detail.defenseApplication">
          <el-descriptions :column="2" border size="small" class="repo-info">
            <el-descriptions-item label="状态">
              <el-tag
                :type="defenseStatusMeta(detail.defenseApplication.status).tag"
                effect="plain"
                size="small"
              >
                {{ defenseStatusMeta(detail.defenseApplication.status).label }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="定稿版本">
              {{ detail.defenseApplication.thesisVersionNo
                ? `第 ${detail.defenseApplication.thesisVersionNo} 版` : '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="申请说明" :span="2">
              {{ detail.defenseApplication.applicationNote || '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="审核意见" :span="2">
              {{ detail.defenseApplication.advisorComment || '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="答辩时间">
              {{ formatDateTime(detail.defenseApplication.defenseDate) }}
            </el-descriptions-item>
            <el-descriptions-item label="答辩地点">
              {{ detail.defenseApplication.location || '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="答辩委员会">
              {{ detail.defenseApplication.committee || '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="答辩成绩">
              {{ detail.defenseApplication.score == null
                ? '—' : detail.defenseApplication.score + ' 分' }}
            </el-descriptions-item>
            <el-descriptions-item label="答辩结果">
              <el-tag
                v-if="detail.defenseApplication.result"
                :type="defenseResultMeta(detail.defenseApplication.result).tag"
                effect="plain"
                size="small"
              >
                {{ defenseResultMeta(detail.defenseApplication.result).label }}
              </el-tag>
              <span v-else>—</span>
            </el-descriptions-item>
            <el-descriptions-item label="答辩评语">
              {{ detail.defenseApplication.resultComment || '—' }}
            </el-descriptions-item>
          </el-descriptions>
          <div class="row-actions defense-actions">
            <template v-if="detail.defenseApplication.status === 'SUBMITTED'">
              <el-button
                type="success"
                size="small"
                @click="openDefenseReview('APPROVED')"
              >通过资格审查</el-button>
              <el-button
                type="danger"
                size="small"
                @click="openDefenseReview('RETURNED')"
              >退回申请</el-button>
            </template>
            <el-button
              v-if="detail.defenseApplication.status === 'APPROVED'"
              type="primary"
              size="small"
              @click="openDefenseResult"
            >录入答辩结果</el-button>
          </div>
        </template>
        <el-empty
          v-else
          description="学生尚未申请答辩"
          :image-size="68"
        />
      </template>
      <el-empty v-else description="暂无详情" />
    </el-drawer>

    <el-dialog
      v-model="artifactDialog.visible"
      :title="artifactDialog.result === 'RETURNED' ? '退回材料' : '通过材料'"
      width="460px"
      @closed="resetArtifactForm"
    >
      <el-descriptions :column="1" size="small" border>
        <el-descriptions-item label="材料类型">
          {{ artifactDialog.row?.typeLabel || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="提交内容">
          {{ artifactSourceLabel(artifactDialog.row) }}
        </el-descriptions-item>
      </el-descriptions>

      <el-form label-position="top" class="review-form">
        <el-form-item label="评分（可选，0–100）">
          <el-input-number
            v-model="artifactForm.score"
            :min="0"
            :max="100"
            :step="1"
            class="score-input"
          />
        </el-form-item>
        <el-form-item
          :label="artifactDialog.result === 'RETURNED' ? '退回评语（必填）' : '评语（可选）'"
          :required="artifactDialog.result === 'RETURNED'"
        >
          <el-input
            v-model="artifactForm.feedback"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            :placeholder="artifactDialog.result === 'RETURNED' ? '请说明需要修改的内容' : '可填写审核意见'"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="artifactDialog.visible = false">取消</el-button>
        <el-button
          :type="artifactDialog.result === 'RETURNED' ? 'danger' : 'success'"
          :loading="artifactSubmitting"
          @click="submitArtifactReview"
        >
          确认{{ artifactDialog.result === 'RETURNED' ? '退回' : '通过' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="weeklyDialog.visible"
      :title="weeklyDialog.status === 'RETURNED' ? '退回周报' : '批阅周报'"
      width="480px"
      @closed="resetWeeklyReview"
    >
      <el-descriptions :column="1" size="small" border>
        <el-descriptions-item label="周次">
          第 {{ weeklyDialog.row?.weekNo }} 周
        </el-descriptions-item>
        <el-descriptions-item label="本周进展">
          {{ weeklyDialog.row?.content || '—' }}
        </el-descriptions-item>
      </el-descriptions>

      <el-form label-position="top" class="review-form">
        <el-form-item
          :label="weeklyDialog.status === 'RETURNED' ? '退回意见（必填）' : '批阅意见（可选）'"
          :required="weeklyDialog.status === 'RETURNED'"
        >
          <el-input
            v-model="weeklyForm.comment"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            :placeholder="weeklyDialog.status === 'RETURNED' ? '请说明需要补充的内容' : '可填写本周反馈'"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="weeklyDialog.visible = false">取消</el-button>
        <el-button
          :type="weeklyDialog.status === 'RETURNED' ? 'danger' : 'success'"
          :loading="weeklySubmitting"
          @click="submitWeeklyReview"
        >
          确认{{ weeklyDialog.status === 'RETURNED' ? '退回' : '批阅' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="thesisReviewDialog.visible"
      :title="thesisReviewDialog.status === 'RETURNED' ? '退回论文稿件' : '通过论文稿件'"
      width="500px"
      @closed="resetThesisReview"
    >
      <el-descriptions :column="1" size="small" border>
        <el-descriptions-item label="版本">
          第 {{ thesisReviewDialog.row?.versionNo }} 版
        </el-descriptions-item>
        <el-descriptions-item label="论文题目">
          {{ thesisReviewDialog.row?.title || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="查重率">
          {{ thesisReviewDialog.row?.similarityRate == null
            ? '未填写' : thesisReviewDialog.row.similarityRate + '%' }}
        </el-descriptions-item>
        <el-descriptions-item label="版本说明">
          {{ thesisReviewDialog.row?.note || '—' }}
        </el-descriptions-item>
      </el-descriptions>

      <el-form label-position="top" class="review-form">
        <el-form-item label="评分（可选，0–100）">
          <el-input-number
            v-model="thesisReviewForm.score"
            :min="0"
            :max="100"
            :step="1"
            class="score-input"
          />
        </el-form-item>
        <el-form-item
          :label="thesisReviewDialog.status === 'RETURNED' ? '退回意见（必填）' : '审阅意见（可选）'"
          :required="thesisReviewDialog.status === 'RETURNED'"
        >
          <el-input
            v-model="thesisReviewForm.comment"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            :placeholder="thesisReviewDialog.status === 'RETURNED'
              ? '请说明需要修改的章节或内容' : '可填写论文审阅意见'"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="thesisReviewDialog.visible = false">取消</el-button>
        <el-button
          :type="thesisReviewDialog.status === 'RETURNED' ? 'danger' : 'success'"
          :loading="thesisReviewSubmitting"
          @click="submitThesisReview"
        >
          确认{{ thesisReviewDialog.status === 'RETURNED' ? '退回' : '通过' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="defenseReviewDialog.visible"
      :title="defenseReviewDialog.status === 'RETURNED' ? '退回答辩申请' : '通过答辩资格审查'"
      width="460px"
      @closed="resetDefenseReview"
    >
      <el-form label-position="top">
        <el-form-item
          :label="defenseReviewDialog.status === 'RETURNED' ? '退回意见（必填）' : '审核意见（可选）'"
          :required="defenseReviewDialog.status === 'RETURNED'"
        >
          <el-input
            v-model="defenseReviewForm.comment"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            :placeholder="defenseReviewDialog.status === 'RETURNED'
              ? '请说明退回原因' : '可填写资格审查意见'"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="defenseReviewDialog.visible = false">取消</el-button>
        <el-button
          :type="defenseReviewDialog.status === 'RETURNED' ? 'danger' : 'success'"
          :loading="defenseReviewSubmitting"
          @click="submitDefenseReview"
        >
          确认{{ defenseReviewDialog.status === 'RETURNED' ? '退回' : '通过' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="defenseResultDialog.visible"
      title="录入答辩结果"
      width="560px"
      @closed="resetDefenseResult"
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="答辩时间" required>
              <el-date-picker
                v-model="defenseResultForm.defenseDate"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss"
                placeholder="选择答辩时间"
                class="full-width"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="答辩地点" required>
              <el-input v-model="defenseResultForm.location" maxlength="100" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="答辩委员会" required>
          <el-input
            v-model="defenseResultForm.committee"
            maxlength="200"
            placeholder="例如：王老师（组长）、李老师、张老师"
          />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="答辩成绩（0–100）" required>
              <el-input-number
                v-model="defenseResultForm.score"
                :min="0"
                :max="100"
                class="full-width"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="答辩结果" required>
              <el-radio-group v-model="defenseResultForm.result">
                <el-radio-button value="PASS">通过</el-radio-button>
                <el-radio-button value="FAIL">未通过</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="答辩评语">
          <el-input
            v-model="defenseResultForm.comment"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="可填写答辩委员会综合评语"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="defenseResultDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="defenseResultSubmitting" @click="submitDefenseResult">
          保存答辩结果
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api/http'
import { downloadArtifact, downloadThesisDraft } from '../api/files'
import { clearSession, getStoredUser, roleLabel } from '../auth/session'
import {
  artifactStatusMeta,
  defenseResultMeta,
  defenseStatusMeta,
  designResultMeta,
  formatDateTime,
  repoStatusMeta,
  stepStatusMeta,
  thesisStatusMeta,
  weeklyStatusMeta
} from '../utils/status'

const router = useRouter()
const user = getStoredUser()
const summary = ref(null)
const loading = ref(false)
const loadError = ref('')

const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const currentProjectId = ref(null)

const artifactDialog = reactive({ visible: false, row: null, result: 'APPROVED' })
const artifactForm = reactive({ score: 90, feedback: '' })
const artifactSubmitting = ref(false)

const designForm = reactive({ score: 90, result: 'PASS', comment: '' })
const designSubmitting = ref(false)

const weeklyDialog = reactive({ visible: false, row: null, status: 'REVIEWED' })
const weeklyForm = reactive({ comment: '' })
const weeklySubmitting = ref(false)

const thesisReviewDialog = reactive({ visible: false, row: null, status: 'APPROVED' })
const thesisReviewForm = reactive({ score: 90, comment: '' })
const thesisReviewSubmitting = ref(false)

const defenseReviewDialog = reactive({ visible: false, status: 'APPROVED' })
const defenseReviewForm = reactive({ comment: '' })
const defenseReviewSubmitting = ref(false)

const defenseResultDialog = reactive({ visible: false })
const defenseResultForm = reactive({
  defenseDate: null,
  location: '',
  committee: '',
  score: 90,
  result: 'PASS',
  comment: ''
})
const defenseResultSubmitting = ref(false)

const students = computed(() => summary.value?.students || [])
const keyword = ref('')
const filterStatus = ref('ALL')
const sortMode = ref('DEFAULT')

const filteredStudents = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  let rows = students.value.filter((row) => {
    if (query) {
      const text = `${row.studentName} ${row.username} ${row.title}`.toLowerCase()
      if (!text.includes(query)) return false
    }
    if (filterStatus.value === 'PENDING') return row.pendingCount > 0
    if (filterStatus.value === 'COMPLETED') return row.completedStepCount === 6
    if (filterStatus.value === 'IN_PROGRESS') return row.completedStepCount < 6
    return true
  })
  rows = [...rows]
  if (sortMode.value === 'PROGRESS_DESC') {
    rows.sort((left, right) => right.completedStepCount - left.completedStepCount)
  } else if (sortMode.value === 'PENDING_DESC') {
    rows.sort((left, right) => right.pendingCount - left.pendingCount)
  }
  return rows
})

const materialsApproved = computed(() => {
  const artifacts = detail.value?.artifacts || []
  const latestOf = (type) => artifacts.find((artifact) => artifact.type === type)
  return latestOf('REQUIREMENT')?.status === 'APPROVED'
    && latestOf('PROTOTYPE')?.status === 'APPROVED'
})

function stageTagType(status) {
  return stepStatusMeta(status).tag
}

function progressPercent(row) {
  return Math.round((row.completedStepCount || 0) / 6 * 100)
}

function artifactSourceLabel(row) {
  if (!row) return '—'
  return row.fileName || row.externalUrl || '—'
}

function testMetricLabel(row) {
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

async function loadStudents() {
  loading.value = true
  loadError.value = ''
  try {
    const response = await http.get('/advisor/students')
    summary.value = response.data
  } catch (error) {
    loadError.value = error.message || '学生列表加载失败'
  } finally {
    loading.value = false
  }
}

async function openDetail(row) {
  currentProjectId.value = row.projectId
  drawerVisible.value = true
  detail.value = null
  detailLoading.value = true
  try {
    const response = await http.get(`/advisor/students/${row.projectId}`)
    detail.value = response.data
  } catch (error) {
    ElMessage.error(error.message || '学生详情加载失败')
    drawerVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function refreshDetail() {
  if (!currentProjectId.value) return
  detailLoading.value = true
  try {
    const response = await http.get(`/advisor/students/${currentProjectId.value}`)
    detail.value = response.data
  } catch (error) {
    ElMessage.error(error.message || '学生详情刷新失败')
  } finally {
    detailLoading.value = false
  }
}

function openArtifactReview(row, result) {
  artifactDialog.row = row
  artifactDialog.result = result
  artifactForm.score = 90
  artifactForm.feedback = ''
  artifactDialog.visible = true
}

function resetArtifactForm() {
  artifactDialog.row = null
  artifactForm.score = 90
  artifactForm.feedback = ''
  artifactSubmitting.value = false
}

async function submitArtifactReview() {
  const row = artifactDialog.row
  if (!row) return
  const feedback = artifactForm.feedback.trim()
  if (artifactDialog.result === 'RETURNED' && !feedback) {
    ElMessage.warning('退回时必须填写评语')
    return
  }

  artifactSubmitting.value = true
  try {
    const body = { status: artifactDialog.result, feedback }
    if (artifactForm.score !== null && artifactForm.score !== undefined) {
      body.score = artifactForm.score
    }
    await http.post(`/advisor/artifacts/${row.id}/review`, body)
    ElMessage.success(artifactDialog.result === 'RETURNED' ? '材料已退回' : '材料已通过')
    artifactDialog.visible = false
    await Promise.all([refreshDetail(), loadStudents()])
  } catch (error) {
    ElMessage.error(error.message || '材料审核失败')
  } finally {
    artifactSubmitting.value = false
  }
}

async function submitDesignReview() {
  if (!currentProjectId.value) return
  if (designForm.score === null || designForm.score === undefined) {
    ElMessage.warning('请填写设计评审评分')
    return
  }

  designSubmitting.value = true
  try {
    await http.post(`/advisor/projects/${currentProjectId.value}/design-review`, {
      score: designForm.score,
      result: designForm.result,
      comment: designForm.comment.trim()
    })
    ElMessage.success(designForm.result === 'PASS' ? '设计评审已通过' : '设计评审已退回')
    designForm.comment = ''
    await Promise.all([refreshDetail(), loadStudents()])
  } catch (error) {
    ElMessage.error(error.message || '设计评审提交失败')
  } finally {
    designSubmitting.value = false
  }
}

function openWeeklyReview(row, status) {
  weeklyDialog.row = row
  weeklyDialog.status = status
  weeklyForm.comment = ''
  weeklyDialog.visible = true
}

function resetWeeklyReview() {
  weeklyDialog.row = null
  weeklyDialog.status = 'REVIEWED'
  weeklyForm.comment = ''
  weeklySubmitting.value = false
}

async function submitWeeklyReview() {
  const row = weeklyDialog.row
  if (!row) return
  const comment = weeklyForm.comment.trim()
  if (weeklyDialog.status === 'RETURNED' && !comment) {
    ElMessage.warning('退回周报时必须填写批阅意见')
    return
  }

  weeklySubmitting.value = true
  try {
    await http.post(`/advisor/weekly-reports/${row.id}/review`, {
      status: weeklyDialog.status,
      comment
    })
    ElMessage.success(weeklyDialog.status === 'RETURNED' ? '周报已退回' : '周报已批阅')
    weeklyDialog.visible = false
    await Promise.all([refreshDetail(), loadStudents()])
  } catch (error) {
    ElMessage.error(error.message || '周报批阅失败')
  } finally {
    weeklySubmitting.value = false
  }
}

function openThesisReview(row, status) {
  thesisReviewDialog.row = row
  thesisReviewDialog.status = status
  thesisReviewForm.score = row.score ?? 90
  thesisReviewForm.comment = ''
  thesisReviewDialog.visible = true
}

function resetThesisReview() {
  thesisReviewDialog.row = null
  thesisReviewDialog.status = 'APPROVED'
  thesisReviewForm.score = 90
  thesisReviewForm.comment = ''
  thesisReviewSubmitting.value = false
}

async function submitThesisReview() {
  const row = thesisReviewDialog.row
  if (!row) return
  const comment = thesisReviewForm.comment.trim()
  if (thesisReviewDialog.status === 'RETURNED' && !comment) {
    ElMessage.warning('退回论文稿件时必须填写审阅意见')
    return
  }

  thesisReviewSubmitting.value = true
  try {
    const body = { status: thesisReviewDialog.status, comment }
    if (thesisReviewForm.score !== null && thesisReviewForm.score !== undefined) {
      body.score = thesisReviewForm.score
    }
    await http.post(`/advisor/thesis-drafts/${row.id}/review`, body)
    ElMessage.success(thesisReviewDialog.status === 'RETURNED' ? '论文稿件已退回' : '论文稿件已通过')
    thesisReviewDialog.visible = false
    await Promise.all([refreshDetail(), loadStudents()])
  } catch (error) {
    ElMessage.error(error.message || '论文审阅失败')
  } finally {
    thesisReviewSubmitting.value = false
  }
}

async function handleThesisDownload(row) {
  try {
    await downloadThesisDraft(row.id, row.fileName)
  } catch (error) {
    ElMessage.error(error.message || '论文稿件下载失败')
  }
}

function openDefenseReview(status) {
  defenseReviewDialog.status = status
  defenseReviewForm.comment = ''
  defenseReviewDialog.visible = true
}

function resetDefenseReview() {
  defenseReviewDialog.status = 'APPROVED'
  defenseReviewForm.comment = ''
  defenseReviewSubmitting.value = false
}

async function submitDefenseReview() {
  const application = detail.value?.defenseApplication
  if (!application) return
  const comment = defenseReviewForm.comment.trim()
  if (defenseReviewDialog.status === 'RETURNED' && !comment) {
    ElMessage.warning('退回答辩申请时必须填写审核意见')
    return
  }

  defenseReviewSubmitting.value = true
  try {
    await http.post(`/advisor/defense-applications/${application.id}/review`, {
      status: defenseReviewDialog.status,
      comment
    })
    ElMessage.success(
      defenseReviewDialog.status === 'RETURNED' ? '答辩申请已退回' : '答辩资格审查已通过'
    )
    defenseReviewDialog.visible = false
    await Promise.all([refreshDetail(), loadStudents()])
  } catch (error) {
    ElMessage.error(error.message || '答辩申请审核失败')
  } finally {
    defenseReviewSubmitting.value = false
  }
}

function openDefenseResult() {
  defenseResultForm.defenseDate = null
  defenseResultForm.location = ''
  defenseResultForm.committee = ''
  defenseResultForm.score = 90
  defenseResultForm.result = 'PASS'
  defenseResultForm.comment = ''
  defenseResultDialog.visible = true
}

function resetDefenseResult() {
  defenseResultForm.defenseDate = null
  defenseResultForm.location = ''
  defenseResultForm.committee = ''
  defenseResultForm.score = 90
  defenseResultForm.result = 'PASS'
  defenseResultForm.comment = ''
  defenseResultSubmitting.value = false
}

async function submitDefenseResult() {
  const application = detail.value?.defenseApplication
  if (!application) return
  if (!defenseResultForm.defenseDate) {
    ElMessage.warning('请选择答辩时间')
    return
  }
  if (!defenseResultForm.location.trim()) {
    ElMessage.warning('请填写答辩地点')
    return
  }
  if (!defenseResultForm.committee.trim()) {
    ElMessage.warning('请填写答辩委员会')
    return
  }
  if (defenseResultForm.score === null || defenseResultForm.score === undefined) {
    ElMessage.warning('请填写答辩成绩')
    return
  }

  defenseResultSubmitting.value = true
  try {
    await http.post(`/advisor/defense-applications/${application.id}/result`, {
      defenseDate: defenseResultForm.defenseDate,
      location: defenseResultForm.location.trim(),
      committee: defenseResultForm.committee.trim(),
      score: defenseResultForm.score,
      result: defenseResultForm.result,
      comment: defenseResultForm.comment.trim()
    })
    ElMessage.success('答辩结果已录入')
    defenseResultDialog.visible = false
    await Promise.all([refreshDetail(), loadStudents()])
  } catch (error) {
    ElMessage.error(error.message || '答辩结果录入失败')
  } finally {
    defenseResultSubmitting.value = false
  }
}

async function handleDownload(row) {
  try {
    await downloadArtifact(row.id, row.fileName)
  } catch (error) {
    ElMessage.error(error.message || '文件下载失败')
  }
}

function handleLogout() {
  clearSession()
  router.replace('/login')
}

onMounted(loadStudents)
</script>

<style scoped>
.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.user-name {
  color: #42526a;
  font-size: 13px;
}

.stats-row {
  margin-bottom: 18px;
}

.stat-card {
  border-radius: 10px;
}

.stat-label {
  color: #6b7a90;
  font-size: 13px;
}

.stat-value {
  margin: 8px 0 4px;
  font-size: 30px;
  font-weight: 700;
  color: #1f2d3d;
}

.stat-card :deep(.el-progress) {
  margin-top: 6px;
}

.stat-hint {
  color: #9aa6b6;
  font-size: 12px;
}

.card-title {
  font-weight: 650;
}

.overview-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.overview-tools {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.search-input {
  width: 210px;
}

.filter-select {
  width: 150px;
}

.step-dots {
  display: flex;
  gap: 5px;
  margin-bottom: 6px;
}

.step-dot {
  width: 11px;
  height: 11px;
  background: #dcdfe6;
  border-radius: 50%;
}

.step-dot.success {
  background: #67c23a;
}

.step-dot.warning {
  background: #e6a23c;
}

.step-dot.danger {
  background: #f56c6c;
}

.step-dot.info {
  background: #c0c4cc;
}

.row-progress {
  width: 118px;
  margin-bottom: 3px;
}

.tab-note {
  margin: 14px 0 0;
  color: #8a97a8;
  font-size: 12px;
}

.detail-loading {
  min-height: 180px;
}

.detail-head h3 {
  margin: 0 0 6px;
  font-size: 18px;
}

.detail-head p {
  margin: 0 0 22px;
  font-size: 13px;
}

.link-text {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
}

.small {
  font-size: 12px;
}

.feedback-text {
  margin-top: 2px;
  color: #8a5a00;
  font-size: 12px;
  line-height: 1.4;
}

.metric-line {
  margin-top: 2px;
  color: #5b6b81;
  font-size: 12px;
}

.repo-info {
  margin-top: 4px;
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
}

.design-alert {
  margin-bottom: 14px;
}

.design-form {
  padding: 14px 16px 4px;
  margin-bottom: 12px;
  background: #f7f9fc;
  border-radius: 8px;
}

.score-input {
  width: 140px;
}

.review-table {
  margin-top: 12px;
}

.review-form {
  margin-top: 16px;
}

.final-tag {
  margin-left: 4px;
}

.defense-actions {
  margin-top: 12px;
}

.full-width {
  width: 100%;
}
</style>
