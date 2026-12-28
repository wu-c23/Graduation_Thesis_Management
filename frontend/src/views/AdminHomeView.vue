<template>
  <div class="page-shell admin-shell" v-loading="loading">
    <AppHeader
      title="管理员工作台"
      :subtitle="`${user?.realName || '管理员'} · 账号、课题与导师归属维护`"
      role="ADMIN"
      :user-name="user?.realName || ''"
      @logout="handleLogout"
    />

    <el-alert
      v-if="loadError"
      class="placeholder-banner"
      type="error"
      :closable="false"
      show-icon
      :title="`数据加载失败：${loadError}`"
    >
      <template #default>
        <el-button link type="primary" @click="loadAll">重试</el-button>
      </template>
    </el-alert>
    <el-alert
      v-else
      class="placeholder-banner"
      type="info"
      :closable="false"
      show-icon
      title="账号、课题和归属变更写入数据库后立即生效；停用账号或重置密码会让该账号已有的登录立即失效。"
    />

    <div class="summary-grid">
      <div class="summary-item">
        <span class="summary-label">学生账号</span>
        <strong>{{ summary.studentCount }}</strong>
        <span class="summary-hint">可分配一个当前课题</span>
      </div>
      <div class="summary-item">
        <span class="summary-label">导师账号</span>
        <strong>{{ summary.advisorCount }}</strong>
        <span class="summary-hint">按课题归属查看学生</span>
      </div>
      <div class="summary-item">
        <span class="summary-label">当前课题</span>
        <strong>{{ summary.projectCount }}</strong>
        <span class="summary-hint">一个学生只保留一个课题</span>
      </div>
      <div class="summary-item">
        <span class="summary-label">已停用账号</span>
        <strong>{{ summary.disabledCount }}</strong>
        <span class="summary-hint">旧 Token 已全部失效</span>
      </div>
    </div>

    <el-card class="section-card" shadow="never">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="用户管理" name="users">
          <div class="toolbar">
            <el-input
              v-model="userFilters.keyword"
              clearable
              placeholder="搜索用户名、姓名、课题或导师"
              class="search-input"
              data-testid="user-search"
            />
            <el-select v-model="userFilters.role" class="filter-select" aria-label="按角色筛选">
              <el-option label="全部角色" value="ALL" />
              <el-option label="学生" value="STUDENT" />
              <el-option label="导师" value="ADVISOR" />
              <el-option label="管理员" value="ADMIN" />
            </el-select>
            <el-select v-model="userFilters.status" class="filter-select" aria-label="按状态筛选">
              <el-option label="全部状态" value="ALL" />
              <el-option label="已启用" value="ENABLED" />
              <el-option label="已停用" value="DISABLED" />
            </el-select>
            <el-button type="primary" data-testid="create-user-btn" @click="openCreateUser">
              新建账号
            </el-button>
          </div>

          <el-table :data="filteredUsers" stripe empty-text="没有符合条件的账号">
            <el-table-column label="账号" min-width="150">
              <template #default="{ row }">
                <div class="primary-cell">{{ row.realName }}</div>
                <div class="muted small">{{ row.username }}</div>
              </template>
            </el-table-column>
            <el-table-column label="角色" width="86">
              <template #default="{ row }">
                <el-tag :type="roleTag(row.role)" effect="plain" size="small">
                  {{ roleLabel(row.role) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="关联信息" min-width="210">
              <template #default="{ row }">
                <template v-if="row.role === 'STUDENT'">
                  <template v-if="row.projectTitle">
                    <div>{{ row.projectTitle }}</div>
                    <div class="muted small">导师：{{ row.advisorName || '未分配' }}</div>
                  </template>
                  <span v-else class="muted">尚未分配课题</span>
                </template>
                <template v-else-if="row.role === 'ADVISOR'">
                  名下 {{ row.studentCount ?? 0 }} 个课题
                </template>
                <span v-else class="muted">系统维护账号</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="95">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'danger'" effect="plain" size="small">
                  {{ row.enabled ? '已启用' : '已停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="142">
              <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="215" fixed="right">
              <template #default="{ row }">
                <div class="row-actions">
                  <el-button link type="primary" @click="openEditUser(row)">编辑</el-button>
                  <el-button
                    link
                    :type="row.enabled ? 'danger' : 'success'"
                    :loading="statusBusyId === row.id"
                    :disabled="row.role === 'ADMIN'"
                    @click="toggleUserStatus(row)"
                  >
                    {{ row.enabled ? '停用' : '启用' }}
                  </el-button>
                  <el-button link type="primary" @click="openResetPassword(row)">重置密码</el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="课题管理" name="projects">
          <div class="toolbar">
            <el-input
              v-model="projectFilters.keyword"
              clearable
              placeholder="搜索课题、学生、导师或专业"
              class="search-input"
              data-testid="project-search"
            />
            <el-select
              v-model="projectFilters.advisorId"
              clearable
              placeholder="按导师筛选"
              class="filter-select"
              aria-label="按导师筛选"
            >
              <el-option
                v-for="advisor in advisors"
                :key="advisor.id"
                :label="`${advisor.realName}（${advisor.username}）`"
                :value="String(advisor.id)"
              />
            </el-select>
            <el-button type="primary" data-testid="create-project-btn" @click="openCreateProject">
              新建课题
            </el-button>
          </div>

          <el-table :data="filteredProjects" stripe empty-text="没有符合条件的课题">
            <el-table-column label="课题" min-width="220">
              <template #default="{ row }">
                <div class="primary-cell">{{ row.title }}</div>
                <div class="muted small">
                  {{ row.major || '未填写专业' }} · {{ row.researchDirection || '未填写方向' }}
                </div>
              </template>
            </el-table-column>
            <el-table-column label="学生" min-width="120">
              <template #default="{ row }">
                <div>{{ row.student?.realName || '未知学生' }}</div>
                <div class="muted small">{{ row.student?.username || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="导师" min-width="120">
              <template #default="{ row }">
                <div>{{ row.advisor?.realName || '未知导师' }}</div>
                <div class="muted small">{{ row.advisor?.username || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="来源 / 类型" width="130">
              <template #default="{ row }">
                <div>{{ row.topicSource || '—' }}</div>
                <div class="muted small">{{ row.thesisType || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="142">
              <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="128" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openEditProject(row)">编辑 / 改派</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog
      v-model="userDialog.visible"
      :title="userDialog.mode === 'create' ? '新建账号' : '编辑基本资料'"
      width="520px"
      :close-on-click-modal="false"
      @closed="resetUserForm"
    >
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="用户名" :error="userErrors.username" required>
          <el-input
            v-model="userForm.username"
            :disabled="userDialog.mode === 'edit'"
            placeholder="3–50 位字母、数字、点、下划线或短横线"
            maxlength="50"
            data-testid="user-username"
          />
        </el-form-item>
        <el-form-item label="姓名" :error="userErrors.realName" required>
          <el-input
            v-model="userForm.realName"
            placeholder="请输入真实姓名"
            maxlength="50"
            data-testid="user-realname"
          />
        </el-form-item>
        <el-form-item v-if="userDialog.mode === 'create'" label="角色" :error="userErrors.role" required>
          <el-select v-model="userForm.role" class="full-width" data-testid="user-role">
            <el-option label="学生" value="STUDENT" />
            <el-option label="导师" value="ADVISOR" />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="userDialog.mode === 'create'"
          label="初始密码"
          :error="userErrors.password"
          required
        >
          <el-input
            v-model="userForm.password"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="至少 6 位；仅用于本地课程演示"
            maxlength="100"
            data-testid="user-password"
          />
        </el-form-item>
        <p v-else class="dialog-note">
          账号名与角色不可在此修改，避免已有课题或登录关系被意外破坏；可在这里更正姓名。
        </p>
      </el-form>
      <template #footer>
        <el-button @click="userDialog.visible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="savingUser"
          data-testid="save-user"
          @click="saveUser"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="projectDialog.visible"
      :title="projectDialog.mode === 'create' ? '新建课题' : '编辑课题 / 改派'"
      width="700px"
      :close-on-click-modal="false"
      @closed="resetProjectForm"
    >
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="课题名称" :error="projectErrors.title" required>
          <el-input
            v-model="projectForm.title"
            maxlength="200"
            show-word-limit
            placeholder="请输入课题名称"
            data-testid="project-title"
          />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="学生" :error="projectErrors.studentId" required>
              <el-select
                v-model="projectForm.studentId"
                filterable
                placeholder="选择学生"
                class="full-width"
                data-testid="project-student"
              >
                <el-option
                  v-for="student in students"
                  :key="student.id"
                  :label="studentOptionLabel(student, 'project')"
                  :value="student.id"
                  :disabled="!student.enabled || (Boolean(student.projectId) && student.projectId !== projectDialog.id)"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="导师" :error="projectErrors.advisorId" required>
              <el-select
                v-model="projectForm.advisorId"
                filterable
                placeholder="选择导师"
                class="full-width"
                data-testid="project-advisor"
              >
                <el-option
                  v-for="advisor in advisors"
                  :key="advisor.id"
                  :label="studentOptionLabel(advisor, 'advisor')"
                  :value="advisor.id"
                  :disabled="!advisor.enabled"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="专业" :error="projectErrors.major">
              <el-input v-model="projectForm.major" maxlength="100" data-testid="project-major" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="研究方向" :error="projectErrors.researchDirection">
              <el-input
                v-model="projectForm.researchDirection"
                maxlength="100"
                data-testid="project-direction"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="课题来源" :error="projectErrors.topicSource">
              <el-select
                v-model="projectForm.topicSource"
                filterable
                allow-create
                default-first-option
                clearable
                placeholder="选择或输入"
                class="full-width"
                data-testid="project-source"
              >
                <el-option label="教师科研" value="教师科研" />
                <el-option label="学生自拟" value="学生自拟" />
                <el-option label="企业项目" value="企业项目" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="论文类型" :error="projectErrors.thesisType">
              <el-select
                v-model="projectForm.thesisType"
                filterable
                allow-create
                default-first-option
                clearable
                placeholder="选择或输入"
                class="full-width"
                data-testid="project-type"
              >
                <el-option label="设计" value="设计" />
                <el-option label="论文" value="论文" />
                <el-option label="研究" value="研究" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="关键词" :error="projectErrors.keywords">
          <el-input
            v-model="projectForm.keywords"
            maxlength="200"
            placeholder="使用中文分号或逗号分隔"
            data-testid="project-keywords"
          />
        </el-form-item>
        <el-form-item label="课题简介" :error="projectErrors.description">
          <el-input
            v-model="projectForm.description"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            data-testid="project-description"
          />
        </el-form-item>
        <el-alert
          v-if="projectDialog.mode === 'edit'"
          type="warning"
          :closable="false"
          show-icon
          title="改派导师或学生后，原归属账号会立即失去该课题的查看与审核权限。"
        />
      </el-form>
      <template #footer>
        <el-button @click="projectDialog.visible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="savingProject"
          data-testid="save-project"
          @click="saveProject"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="passwordDialog.visible"
      title="重置密码"
      width="480px"
      :close-on-click-modal="false"
      @closed="resetPasswordForm"
    >
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        class="dialog-alert"
        :title="`为 ${passwordDialog.user?.realName || ''}（${passwordDialog.user?.username || ''}）设置新密码；保存后该账号已有登录会立即失效。`"
      />
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="新密码" :error="passwordErrors.newPassword" required>
          <el-input
            v-model="passwordForm.newPassword"
            type="password"
            show-password
            autocomplete="new-password"
            maxlength="100"
            placeholder="6–100 位，请线下告知账号本人"
            data-testid="reset-password"
          />
        </el-form-item>
        <el-form-item label="确认新密码" :error="passwordErrors.confirmPassword" required>
          <el-input
            v-model="passwordForm.confirmPassword"
            type="password"
            show-password
            autocomplete="new-password"
            maxlength="100"
            placeholder="再次输入新密码"
            data-testid="reset-password-confirm"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordDialog.visible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="resettingPassword"
          data-testid="save-password"
          @click="savePasswordReset"
        >
          确认重置
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppHeader from '../components/AppHeader.vue'
import { clearSession, getStoredUser, roleLabel } from '../auth/session'
import {
  createAdminProject,
  createAdminUser,
  fetchAdminProjects,
  fetchAdminUsers,
  resetAdminUserPassword,
  setAdminUserStatus,
  updateAdminProject,
  updateAdminUser
} from '../api/admin'
import { useSingleFlight } from '../composables/useSingleFlight'
import {
  adminSummary,
  filterAdminProjects,
  filterAdminUsers,
  firstError,
  validatePasswordReset,
  validateProjectForm,
  validateUserForm
} from '../utils/adminForm'
import { formatDateTime } from '../utils/status'

const router = useRouter()
const user = getStoredUser()
const loading = ref(false)
const loadError = ref('')
const activeTab = ref('users')
const users = ref([])
const projects = ref([])

const userFilters = reactive({ keyword: '', role: 'ALL', status: 'ALL' })
const projectFilters = reactive({ keyword: '', advisorId: '' })
const filteredUsers = computed(() => filterAdminUsers(users.value, userFilters))
const filteredProjects = computed(() => filterAdminProjects(projects.value, projectFilters))
const summary = computed(() => adminSummary(users.value, projects.value))
const advisors = computed(() => users.value.filter((item) => item.role === 'ADVISOR'))
const students = computed(() => users.value.filter((item) => item.role === 'STUDENT'))

const statusBusyId = ref(null)

const userDialog = reactive({ visible: false, mode: 'create', id: null })
const userForm = reactive({ username: '', realName: '', role: 'STUDENT', password: '' })
const userErrors = ref({})
const { busy: savingUser, run: runSavingUser } = useSingleFlight()

const projectDialog = reactive({
  visible: false,
  mode: 'create',
  id: null,
  originalAdvisorId: null,
  originalStudentId: null
})
const projectForm = reactive({
  title: '',
  studentId: null,
  advisorId: null,
  major: '',
  researchDirection: '',
  topicSource: '',
  keywords: '',
  description: '',
  thesisType: ''
})
const projectErrors = ref({})
const { busy: savingProject, run: runSavingProject } = useSingleFlight()

const passwordDialog = reactive({ visible: false, user: null })
const passwordForm = reactive({ newPassword: '', confirmPassword: '' })
const passwordErrors = ref({})
const { busy: resettingPassword, run: runResettingPassword } = useSingleFlight()

function roleTag(role) {
  if (role === 'ADMIN') return 'danger'
  if (role === 'ADVISOR') return 'warning'
  return 'success'
}

function studentOptionLabel(item, kind) {
  const base = `${item.realName}（${item.username}）`
  if (!item.enabled) return `${base} · 已停用`
  if (kind === 'project' && item.projectId && item.projectId !== projectDialog.id) {
    return `${base} · 已有课题`
  }
  if (kind === 'advisor') return `${base} · ${item.studentCount ?? 0} 个课题`
  return base
}

async function loadAll() {
  loading.value = true
  loadError.value = ''
  try {
    const [userResponse, projectResponse] = await Promise.all([
      fetchAdminUsers(),
      fetchAdminProjects()
    ])
    users.value = userResponse.data || []
    projects.value = projectResponse.data || []
  } catch (error) {
    loadError.value = error.message || '管理员数据加载失败'
  } finally {
    loading.value = false
  }
}

function openCreateUser() {
  Object.assign(userDialog, { visible: true, mode: 'create', id: null })
  Object.assign(userForm, { username: '', realName: '', role: 'STUDENT', password: '' })
  userErrors.value = {}
}

function openEditUser(row) {
  Object.assign(userDialog, { visible: true, mode: 'edit', id: row.id })
  Object.assign(userForm, {
    username: row.username,
    realName: row.realName,
    role: row.role,
    password: ''
  })
  userErrors.value = {}
}

function resetUserForm() {
  Object.assign(userDialog, { mode: 'create', id: null })
  Object.assign(userForm, { username: '', realName: '', role: 'STUDENT', password: '' })
  userErrors.value = {}
}

async function saveUser() {
  userErrors.value = validateUserForm(userDialog.mode, userForm)
  const message = firstError(userErrors.value)
  if (message) {
    ElMessage.warning(message)
    return
  }
  await runSavingUser(async () => {
    try {
      if (userDialog.mode === 'create') {
        await createAdminUser({
          username: userForm.username.trim(),
          realName: userForm.realName.trim(),
          role: userForm.role,
          password: userForm.password
        })
        ElMessage.success('账号已创建，可使用新账号登录')
      } else {
        await updateAdminUser(userDialog.id, { realName: userForm.realName.trim() })
        ElMessage.success('基本资料已更新')
      }
      userDialog.visible = false
      await loadAll()
    } catch (error) {
      ElMessage.error(error.message || '账号保存失败')
    }
  })
}

async function toggleUserStatus(row) {
  if (statusBusyId.value) return
  const next = !row.enabled
  try {
    await ElMessageBox.confirm(
      next
        ? `确认重新启用“${row.realName}（${row.username}）”？启用后需要使用新密码重新登录。`
        : `确认停用“${row.realName}（${row.username}）”？该账号已签发的 Token 会立即失效，名下的学生与课题数据会保留。`,
      next ? '启用账号' : '停用账号',
      {
        confirmButtonText: next ? '确认启用' : '确认停用',
        cancelButtonText: '取消',
        type: next ? 'info' : 'warning'
      }
    )
  } catch {
    return
  }
  statusBusyId.value = row.id
  try {
    await setAdminUserStatus(row.id, next)
    ElMessage.success(next ? '账号已启用，旧登录仍保持失效' : '账号已停用，已有登录立即失效')
    await loadAll()
  } catch (error) {
    ElMessage.error(error.message || '账号状态更新失败')
  } finally {
    statusBusyId.value = null
  }
}

function openResetPassword(row) {
  passwordDialog.user = row
  passwordDialog.visible = true
  passwordForm.newPassword = ''
  passwordForm.confirmPassword = ''
  passwordErrors.value = {}
}

function resetPasswordForm() {
  passwordDialog.user = null
  passwordForm.newPassword = ''
  passwordForm.confirmPassword = ''
  passwordErrors.value = {}
}

async function savePasswordReset() {
  passwordErrors.value = validatePasswordReset(passwordForm)
  const message = firstError(passwordErrors.value)
  if (message) {
    ElMessage.warning(message)
    return
  }
  const target = passwordDialog.user
  if (!target) return
  await runResettingPassword(async () => {
    try {
      await resetAdminUserPassword(target.id, passwordForm.newPassword)
      ElMessage.success('密码已重置，该账号的旧登录已全部失效')
      passwordDialog.visible = false
      if (target.id === user?.id) {
        clearSession()
        await router.replace('/login')
        return
      }
      await loadAll()
    } catch (error) {
      ElMessage.error(error.message || '密码重置失败')
    }
  })
}

function openCreateProject() {
  Object.assign(projectDialog, {
    visible: true,
    mode: 'create',
    id: null,
    originalAdvisorId: null,
    originalStudentId: null
  })
  Object.assign(projectForm, {
    title: '',
    studentId: null,
    advisorId: null,
    major: '',
    researchDirection: '',
    topicSource: '',
    keywords: '',
    description: '',
    thesisType: ''
  })
  projectErrors.value = {}
}

function openEditProject(row) {
  Object.assign(projectDialog, {
    visible: true,
    mode: 'edit',
    id: row.id,
    originalAdvisorId: row.advisor?.id ?? null,
    originalStudentId: row.student?.id ?? null
  })
  Object.assign(projectForm, {
    title: row.title || '',
    studentId: row.student?.id ?? null,
    advisorId: row.advisor?.id ?? null,
    major: row.major || '',
    researchDirection: row.researchDirection || '',
    topicSource: row.topicSource || '',
    keywords: row.keywords || '',
    description: row.description || '',
    thesisType: row.thesisType || ''
  })
  projectErrors.value = {}
}

function resetProjectForm() {
  Object.assign(projectDialog, {
    mode: 'create',
    id: null,
    originalAdvisorId: null,
    originalStudentId: null
  })
  projectErrors.value = {}
}

async function saveProject() {
  projectErrors.value = validateProjectForm(projectForm)
  const message = firstError(projectErrors.value)
  if (message) {
    ElMessage.warning(message)
    return
  }
  if (projectDialog.mode === 'edit'
      && (projectForm.advisorId !== projectDialog.originalAdvisorId
        || projectForm.studentId !== projectDialog.originalStudentId)) {
    try {
      await ElMessageBox.confirm(
        '确认变更课题归属？保存后原导师或原学生将立即失去该课题的查看与审核权限。',
        '确认改派',
        { confirmButtonText: '确认改派', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
  }
  const payload = {
    title: projectForm.title.trim(),
    studentId: projectForm.studentId,
    advisorId: projectForm.advisorId,
    major: projectForm.major.trim(),
    researchDirection: projectForm.researchDirection.trim(),
    topicSource: projectForm.topicSource.trim(),
    keywords: projectForm.keywords.trim(),
    description: projectForm.description.trim(),
    thesisType: projectForm.thesisType.trim()
  }
  await runSavingProject(async () => {
    try {
      if (projectDialog.mode === 'create') {
        await createAdminProject(payload)
        ElMessage.success('课题已创建并完成归属分配')
      } else {
        await updateAdminProject(projectDialog.id, payload)
        ElMessage.success('课题信息已更新')
      }
      projectDialog.visible = false
      await loadAll()
    } catch (error) {
      ElMessage.error(error.message || '课题保存失败')
    }
  })
}

function handleLogout() {
  clearSession()
  router.replace('/login')
}

onMounted(loadAll)
</script>

<style scoped>
.admin-shell {
  max-width: 1320px;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.summary-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 15px 18px;
  border: 1px solid #e3e9f2;
  border-radius: 8px;
  background: #fff;
}

.summary-label {
  color: #5b6b81;
  font-size: 13px;
}

.summary-item strong {
  color: #173a75;
  font-size: 28px;
  line-height: 1.25;
}

.summary-hint {
  color: #8a97a8;
  font-size: 12px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.search-input {
  width: min(330px, 100%);
}

.filter-select {
  width: 150px;
}

.primary-cell {
  font-weight: 650;
  line-height: 1.5;
}

.small {
  font-size: 12px;
  line-height: 1.6;
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
}

.full-width {
  width: 100%;
}

.dialog-note {
  margin: 4px 0 0;
  color: #6b7a90;
  font-size: 13px;
  line-height: 1.7;
}

.dialog-alert {
  margin-bottom: 16px;
}

:deep(.el-dialog) {
  max-width: 94vw;
}

@media (max-width: 720px) {
  .admin-shell {
    padding: 16px;
  }

  .filter-select {
    width: 100%;
  }
}
</style>
