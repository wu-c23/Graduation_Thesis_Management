<template>
  <section class="ai-assistant">
    <header class="ai-head">
      <div>
        <h3>AI 论文助手</h3>
        <p>把开题、中期、预答辩和答辩老师的建议带进来，生成按优先级排序的修改计划、逐条回复草稿与改稿提纲。</p>
      </div>
      <el-tag :type="status.liveModel ? 'success' : 'warning'" effect="dark" round>
        {{ status.liveModel ? '大模型已连接' : '本地演示模式' }}
      </el-tag>
    </header>

    <el-alert
      v-if="status.loading"
      type="info"
      :closable="false"
      show-icon
      title="正在读取 AI 助手模式…"
    />
    <el-alert
      v-else
      :type="status.liveModel ? 'success' : 'warning'"
      :closable="false"
      show-icon
      class="ai-status"
      :title="status.liveModel ? `已连接 ${status.model}，可基于你的输入生成针对性建议` : '本地演示模式：规则模板整理，不调用外部大模型'"
      :description="status.notice"
    />

    <div class="ai-context">
      <span class="context-label">当前课题</span>
      <strong>{{ project?.title || '未加载课题' }}</strong>
      <span class="context-meta">{{ projectInfo?.major || '专业待完善' }} · {{ projectInfo?.researchDirection || '研究方向待完善' }}</span>
      <span v-if="drafts.length" class="context-chip">已有论文稿 {{ drafts.length }} 版 · 最新 {{ drafts[0].status || '—' }}</span>
      <span v-else class="context-chip">开题 / 前期阶段 · 暂无论文稿</span>
    </div>

    <el-form label-position="top" class="ai-form" @submit.prevent>
      <el-form-item label="使用场景">
        <el-radio-group v-model="form.mode">
          <el-radio-button v-for="item in AI_MODE_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </el-radio-button>
        </el-radio-group>
        <span class="mode-hint">
          {{ form.mode === AI_MODE_REVIEW ? '先回应评审意见，再给出改写提纲与逐条回复。' : '针对论文摘要或正文片段，给出结构化的改写建议。' }}
        </span>
      </el-form-item>

      <el-form-item :label="form.mode === AI_MODE_REVIEW ? '评审 / 答辩建议（必填）' : '评审 / 答辩建议（可选）'">
        <el-input
          v-model="form.reviewComments"
          type="textarea"
          :rows="5"
          :maxlength="AI_MAX_REVIEW_CHARS"
          show-word-limit
          resize="vertical"
          data-testid="ai-review-comments"
          placeholder="把开题、中期、预答辩、答辩老师的意见粘贴到这里；多条建议可以换行，或直接用编号分开。"
        />
        <div class="field-tools">
          <span>AI 会自动结合当前课题、最新论文评语与答辩记录；你可在此继续补充评审意见。</span>
          <div>
            <el-button link type="primary" :disabled="!feedbackSeed" @click="fillLatestFeedback">带入最新评审记录</el-button>
          </div>
        </div>
        <p v-if="errors.reviewComments" class="field-error">{{ errors.reviewComments }}</p>
      </el-form-item>

      <el-form-item :label="form.mode === AI_MODE_POLISH ? '需要润色的论文片段（必填）' : '需要一并改写的原文 / 摘要片段（可选）'">
        <el-input
          v-model="form.excerpt"
          type="textarea"
          :rows="5"
          :maxlength="AI_MAX_EXCERPT_CHARS"
          show-word-limit
          resize="vertical"
          data-testid="ai-excerpt"
          placeholder="粘贴摘要、引言或某一个章节的原文。AI 会尽量保留你的事实、数字和引用，不会代为编造实验。"
        />
        <div class="field-tools">
          <span>不确定选哪段材料？可先带入课题简介，再按需要删改。</span>
          <div>
            <el-button link type="primary" :disabled="!projectIntro" @click="fillProjectIntro">带入课题简介</el-button>
          </div>
        </div>
        <p v-if="errors.excerpt" class="field-error">{{ errors.excerpt }}</p>
      </el-form-item>

      <el-form-item label="本次补充目标（可选）">
        <el-input
          v-model="form.goal"
          :maxlength="AI_MAX_GOAL_CHARS"
          show-word-limit
          data-testid="ai-goal"
          placeholder="例如：优先回应“创新点不聚焦”的意见；语言更学术；希望给出逐条回复草稿。"
        />
        <p v-if="errors.goal" class="field-error">{{ errors.goal }}</p>
      </el-form-item>

      <div class="generate-row">
        <el-button
          type="primary"
          size="large"
          :loading="generating"
          data-testid="ai-generate"
          @click="generate"
        >
          {{ generating ? '正在生成…' : '生成 AI 改进建议' }}
        </el-button>
        <p>
          使用边界：AI 建议只作为学习与修改参考，不能替代本人研究、实验数据、文献引用与最终写作；
          请勿粘贴未授权的个人敏感信息或涉密内容。生成记录仅你本人可在本课题内查看。
        </p>
      </div>
    </el-form>

    <template v-if="result">
      <el-divider content-position="left">本次建议</el-divider>
      <article class="ai-result" data-testid="ai-result">
        <div class="result-heading">
          <div>
            <h4>{{ result.modeLabel || 'AI 改进建议' }}</h4>
            <span>{{ formatDateTime(result.createdAt) }} · {{ result.model }}</span>
          </div>
          <el-tag :type="isDemoResult ? 'warning' : 'success'" effect="plain">
            {{ isDemoResult ? '本地演示模式 · 规则模板' : '大模型生成 · 请核验事实' }}
          </el-tag>
        </div>
        <el-alert
          :type="isDemoResult ? 'warning' : 'info'"
          :closable="false"
          show-icon
          :title="isDemoResult ? '这不是大模型的润色稿' : '这是大模型生成的修改建议'"
          :description="result.notice"
          class="result-notice"
        />

        <h5>总体判断</h5>
        <p class="summary-text">{{ result.summary }}</p>

        <h5>优先级改进清单</h5>
        <el-table :data="result.priorities" border class="priority-table">
          <el-table-column label="优先级" width="84">
            <template #default="{ row }">
              <el-tag :type="priorityTag(row.level)" effect="dark" size="small">{{ row.level }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="issue" label="要解决的问题" min-width="205" />
          <el-table-column prop="suggestion" label="具体修改建议" min-width="335" />
          <el-table-column prop="location" label="对应位置" width="138" />
        </el-table>

        <h5>建议改写 / 补充提纲</h5>
        <pre class="revision-box">{{ result.suggestedRevision }}</pre>
        <div class="copy-row">
          <el-button size="small" @click="copyRevision">复制建议文本</el-button>
          <span>{{ isDemoResult ? '当前为规则化提纲；配置大模型后可获得针对原文的润色改写稿。' : '请核对后由本人修改，保留真实数据、引用和个人表述。' }}</span>
        </div>

        <template v-if="result.reviewResponse?.length">
          <h5>逐条回复评审意见（草稿）</h5>
          <ol class="response-list">
            <li v-for="(item, index) in result.reviewResponse" :key="'response-' + index">{{ item }}</li>
          </ol>
        </template>

        <h5>本人核对清单</h5>
        <ol class="checklist">
          <li v-for="(item, index) in result.checklist" :key="'check-' + index">{{ item }}</li>
        </ol>
      </article>
    </template>

    <el-divider content-position="left">本课题的 AI 建议记录</el-divider>
    <div v-if="historyLoading" class="history-loading">正在读取历史记录…</div>
    <div v-else-if="history.length" class="history-list" data-testid="ai-history">
      <button
        v-for="item in history"
        :key="item.id"
        type="button"
        class="history-item"
        :class="{ active: result?.id === item.id }"
        data-testid="ai-history-item"
        @click="viewHistory(item)"
      >
        <span class="history-time">{{ formatDateTime(item.createdAt) }}</span>
        <el-tag size="small" effect="plain">{{ item.modeLabel }}</el-tag>
        <el-tag size="small" :type="item.provider === 'local-demo' ? 'warning' : 'success'" effect="plain">
          {{ item.provider === 'local-demo' ? '演示记录' : '大模型记录' }}
        </el-tag>
        <span class="history-summary">{{ item.summary }}</span>
      </button>
    </div>
    <el-empty v-else description="还没有历史记录。生成一次改进建议后会保存在这里。" :image-size="56" />
    <p class="ai-footnote">
      当前引擎：{{ status.provider || '—' }} / {{ status.model || '—' }}。
      配置环境变量 AI_API_KEY、AI_BASE_URL、AI_MODEL 后，后端会自动切换到兼容 OpenAI Chat Completions 的真实大模型；
      未配置时保持明示的本地规则演示模式。AI 上下文只来自你本人的当前课题与本次输入。
    </p>
  </section>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchAiHistory, fetchAiStatus, generateAiAdvice } from '../api/ai'
import { formatDateTime } from '../utils/status'
import {
  AI_MAX_EXCERPT_CHARS,
  AI_MAX_GOAL_CHARS,
  AI_MAX_REVIEW_CHARS,
  AI_MODE_OPTIONS,
  AI_MODE_POLISH,
  AI_MODE_REVIEW,
  collectLatestFeedback,
  priorityTag,
  validateAiForm
} from '../utils/aiAssistant'

const props = defineProps({
  project: { type: Object, default: null },
  drafts: { type: Array, default: () => [] },
  defenseApplication: { type: Object, default: null },
  designReviews: { type: Array, default: () => [] }
})

const status = reactive({
  loading: true,
  liveModel: false,
  mode: 'DEMO',
  provider: '',
  model: '',
  notice: '',
  reviewModeLabel: '按评审建议改进',
  polishModeLabel: '论文片段润色'
})
const form = reactive({
  mode: AI_MODE_REVIEW,
  reviewComments: '',
  excerpt: '',
  goal: ''
})
const errors = reactive({ reviewComments: '', excerpt: '', goal: '' })
const result = ref(null)
const history = ref([])
const historyLoading = ref(true)
const generating = ref(false)

const projectInfo = computed(() => props.project?.projectInfo || null)
const projectIntro = computed(() => String(projectInfo.value?.description || props.project?.title || '').trim())
const feedbackSeed = computed(() => collectLatestFeedback({
  drafts: props.drafts,
  defenseApplication: props.defenseApplication,
  designReviews: props.designReviews
}))
const isDemoResult = computed(() => result.value?.provider === 'local-demo')

function clearErrors() {
  errors.reviewComments = ''
  errors.excerpt = ''
  errors.goal = ''
}

async function loadStatus() {
  try {
    const response = await fetchAiStatus()
    Object.assign(status, response.data, { loading: false })
  } catch (error) {
    status.loading = false
    status.notice = error.message || '读取 AI 模式失败'
  }
}

async function loadHistory() {
  historyLoading.value = true
  try {
    const response = await fetchAiHistory(8)
    history.value = response.data || []
  } catch (error) {
    history.value = []
    ElMessage.error(error.message || '读取 AI 建议记录失败')
  } finally {
    historyLoading.value = false
  }
}

function fillLatestFeedback() {
  if (!feedbackSeed.value) {
    ElMessage.warning('当前记录里还没有可带入的导师评语，请直接粘贴评审或答辩建议')
    return
  }
  form.mode = AI_MODE_REVIEW
  form.reviewComments = feedbackSeed.value
  errors.reviewComments = ''
}

function fillProjectIntro() {
  form.excerpt = projectIntro.value
  errors.excerpt = ''
}

function viewHistory(item) {
  result.value = item
}

async function copyRevision() {
  const text = result.value?.suggestedRevision || ''
  if (!text) return
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text)
    } else {
      throw new Error('clipboard unavailable')
    }
    ElMessage.success('已复制建议文本')
  } catch {
    ElMessage.warning('浏览器未允许剪贴板访问，请手动选择文本复制')
  }
}

async function generate() {
  clearErrors()
  const validation = validateAiForm(form)
  if (!validation.valid) {
    Object.assign(errors, validation.errors)
    ElMessage.warning(validation.message)
    return
  }
  generating.value = true
  try {
    const response = await generateAiAdvice({
      mode: form.mode,
      reviewComments: form.reviewComments,
      excerpt: form.excerpt,
      goal: form.goal
    })
    result.value = response.data
    await loadHistory()
  } catch (error) {
    ElMessage.error(error.message || 'AI 建议生成失败，请稍后重试')
  } finally {
    generating.value = false
  }
}

onMounted(async () => {
  await Promise.allSettled([loadStatus(), loadHistory()])
  if (!form.reviewComments && feedbackSeed.value) {
    form.reviewComments = feedbackSeed.value
  }
})
</script>

<style scoped>
.ai-assistant {
  --ai-ink: #14243d;
  --ai-muted: #606e7e;
  --ai-line: #e4dccf;
  --ai-accent: #cc5a32;
  --ai-teal: #0d726b;
  padding: 4px 2px 10px;
  color: var(--ai-ink);
}
.ai-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 18px; margin-bottom: 12px; }
.ai-head h3 { margin: 0 0 6px; font-size: 22px; color: #14243d; }
.ai-head p { margin: 0; color: #606e7e; line-height: 1.65; font-size: 13px; }
.ai-status { margin-bottom: 12px; }
.ai-context { padding: 11px 14px; margin-bottom: 14px; background: #f0f4f4; border-radius: 4px; display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px 12px; }
.context-label { font-size: 11px; color: #0d726b; border: 1px solid #9ac6c1; border-radius: 10px; padding: 1px 8px; background: #fff; }
.context-meta { font-size: 12px; color: #606e7e; }
.context-chip { font-size: 12px; color: #345a75; background: #e2edf5; border-radius: 3px; padding: 2px 8px; margin-left: auto; }
.ai-form :deep(.el-form-item__label) { font-weight: 600; color: #263b54; }
.ai-form :deep(.el-textarea__inner) { line-height: 1.7; font-size: 13px; }
.mode-hint { margin-left: 12px; color: #7b8793; font-size: 12px; }
.field-tools { width: 100%; display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; margin-top: 5px; color: #7b8793; font-size: 12px; line-height: 1.55; }
.field-tools > div { flex-shrink: 0; }
.field-error { margin: 4px 0 0; width: 100%; color: #c24132; font-size: 12px; line-height: 1.4; }
.generate-row { display: flex; align-items: center; gap: 16px; margin-top: 5px; }
.generate-row p { margin: 0; font-size: 12px; color: #737e8a; line-height: 1.7; }
.ai-result { border: 1px solid var(--ai-line); border-top: 3px solid var(--ai-teal); border-radius: 4px; padding: 18px 20px; background: #fffdf9; }
.result-heading { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.result-heading h4 { margin: 0 0 5px; font-size: 19px; }
.result-heading span { color: #7b8793; font-size: 12px; }
.result-notice { margin: 12px 0 4px; }
.ai-result h5 { margin: 19px 0 8px; font-size: 15px; color: #263b54; }
.summary-text { margin: 0; padding: 10px 12px; background: #f4f0e8; color: #263b54; line-height: 1.75; border-radius: 3px; }
.priority-table { width: 100%; }
.priority-table :deep(.cell) { line-height: 1.65; font-size: 12.5px; }
.revision-box { margin: 0; padding: 13px 15px; white-space: pre-wrap; word-break: break-word; background: #f5f8f8; border: 1px solid #d5e4e1; border-radius: 3px; color: #263b54; font-family: inherit; font-size: 13px; line-height: 1.75; }
.copy-row { display: flex; align-items: center; gap: 12px; margin-top: 7px; color: #7b8793; font-size: 12px; }
.response-list, .checklist { margin: 0; padding-left: 23px; color: #2f4054; font-size: 13px; line-height: 1.85; }
.response-list li, .checklist li { margin-bottom: 5px; padding-left: 2px; }
.history-list { display: flex; flex-direction: column; gap: 7px; }
.history-item { display: flex; align-items: center; gap: 8px; width: 100%; padding: 9px 11px; border: 1px solid var(--ai-line); border-radius: 3px; background: #fffdf9; text-align: left; cursor: pointer; color: #263b54; font: inherit; }
.history-item:hover, .history-item.active { border-color: #9ac6c1; background: #f0f8f7; }
.history-time { font-size: 12px; color: #7b8793; flex-shrink: 0; }
.history-summary { flex: 1; min-width: 0; font-size: 12.5px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.history-loading { padding: 10px; color: #7b8793; }
.ai-footnote { margin: 14px 0 0; color: #8b939d; font-size: 11.5px; line-height: 1.7; }
@media (max-width: 760px) {
  .ai-head, .generate-row { align-items: stretch; flex-direction: column; }
  .mode-hint { display: block; margin: 7px 0 0; }
  .field-tools { flex-direction: column; }
  .context-chip { margin-left: 0; }
  .history-item { flex-wrap: wrap; }
  .history-summary { flex-basis: 100%; white-space: normal; }
}
</style>
