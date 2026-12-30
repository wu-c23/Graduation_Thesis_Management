// 用途：在真实 Chrome 中走通管理员建号建课 → 学生提交 → 导师退回 → 学生重交 → 导师通过
//       以及管理员改派导师、停用账号、旧 Token 失效。截图保存到 docs/screenshots/v2-*。
// 运行：node scripts/browser-e2e.mjs
// 默认会先构建后端 jar 与前端 dist；设置 E2E_SKIP_BUILD=1 可跳过构建。
import assert from 'node:assert/strict'
import { spawn, spawnSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createRequire } from 'node:module'

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const BACKEND = path.join(ROOT, 'backend')
const FRONTEND = path.join(ROOT, 'frontend')
// 默认写最终证据目录；verify.ps1 会指定到 backend/target，避免日常验证改动已提交截图。
const SCREENSHOTS = process.env.E2E_SCREENSHOT_DIR
  ? path.resolve(process.env.E2E_SCREENSHOT_DIR)
  : path.join(ROOT, 'docs', 'screenshots')
const BACKEND_PORT = Number(process.env.E2E_BACKEND_PORT || 18080)
const FRONTEND_PORT = Number(process.env.E2E_FRONTEND_PORT || 14173)
const APP_URL = `http://127.0.0.1:${FRONTEND_PORT}`
const BACKEND_URL = `http://127.0.0.1:${BACKEND_PORT}`
const STAMP = Date.now()
const UPLOAD_DIR = path.join(BACKEND, 'target', `browser-e2e-uploads-${STAMP}`)
const LOG_DIR = path.join(BACKEND, 'target', 'browser-e2e-logs')
const JAVA = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'java.exe' : 'java') : 'java'
const VITE_BIN = path.join(FRONTEND, 'node_modules', 'vite', 'bin', 'vite.js')
const JAR = path.join(BACKEND, 'target', 'thesis-platform-0.1.0.jar')
const requireFromFrontend = createRequire(path.join(FRONTEND, 'package.json'))
const { chromium } = requireFromFrontend('playwright-core')

fs.mkdirSync(SCREENSHOTS, { recursive: true })
fs.mkdirSync(LOG_DIR, { recursive: true })

const checks = []
const runtimeErrors = []
const browserLog = []
let backendProcess
let frontendProcess
let browser

function check(name, condition, detail = '') {
  checks.push({ name, ok: Boolean(condition), detail })
  console.log(`${condition ? 'PASS' : 'FAIL'} ${name}${detail ? `  [${detail}]` : ''}`)
  assert.ok(condition, `${name}${detail ? `: ${detail}` : ''}`)
}

function runSync(command, args, cwd) {
  const result = spawnSync(command, args, {
    cwd,
    stdio: 'inherit',
    shell: process.platform === 'win32' && /\.cmd$/i.test(command),
    env: process.env
  })
  if (result.status !== 0) throw new Error(`${command} ${args.join(' ')} exited with ${result.status}`)
}

function chromePath() {
  const candidates = [
    process.env.CHROME_PATH,
    'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
    'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
    'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
    '/usr/bin/google-chrome',
    '/usr/bin/chromium',
    '/usr/bin/chromium-browser'
  ].filter(Boolean)
  const found = candidates.find((candidate) => fs.existsSync(candidate))
  if (!found) throw new Error('未找到 Chrome/Edge；请通过 CHROME_PATH 指定浏览器可执行文件')
  return found
}

async function waitForHttp(url, timeoutMs, processRef, label) {
  const deadline = Date.now() + timeoutMs
  let lastError
  while (Date.now() < deadline) {
    if (processRef?.exitCode != null) {
      throw new Error(`${label} 提前退出，exit=${processRef.exitCode}，请查看 ${LOG_DIR} 下的日志`)
    }
    try {
      const response = await fetch(url)
      if (response.ok) return
      lastError = new Error(`HTTP ${response.status}`)
    } catch (error) {
      lastError = error
    }
    await new Promise((resolve) => setTimeout(resolve, 500))
  }
  throw new Error(`${label} 在 ${timeoutMs}ms 内未就绪：${url} (${lastError?.message || ''})`)
}

function stopProcess(processRef) {
  if (processRef && processRef.exitCode == null) {
    try { processRef.kill() } catch { /* 已退出 */ }
  }
}

async function screenshot(page, name, fullPage = true) {
  // 等 Element Plus 的瞬态消息提示自然消失，避免证据截图被浮层遮挡。
  await page.waitForTimeout(3300)
  await page.screenshot({
    path: path.join(SCREENSHOTS, name),
    fullPage,
    animations: 'disabled'
  })
  console.log(`screenshot ${name}`)
}

async function clearAndGotoLogin(page) {
  await page.goto(`${APP_URL}/login`, { waitUntil: 'domcontentloaded' })
  await page.evaluate(() => localStorage.clear())
  await page.reload({ waitUntil: 'networkidle' })
  await page.getByPlaceholder('请输入学号 / 工号').waitFor({ state: 'visible' })
}

async function loginViaUi(page, username, password, expectedPath) {
  await clearAndGotoLogin(page)
  await page.getByPlaceholder('请输入学号 / 工号').fill(username)
  await page.getByPlaceholder('请输入密码').fill(password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.waitForFunction(
    (expected) => window.location.pathname === expected,
    expectedPath,
    { timeout: 15000 }
  )
  await page.locator('.page-header h1').waitFor({ state: 'visible', timeout: 15000 })
}

async function logoutViaUi(page) {
  await page.getByRole('button', { name: '退出登录', exact: true }).click()
  await page.waitForURL((url) => url.pathname === '/login', { timeout: 10000 })
}

function visibleDialog(page) {
  return page.locator('.el-dialog:visible')
}

async function selectOption(page, testId, optionText) {
  await page.locator(`[data-testid="${testId}"]`).click()
  const option = page.locator('.el-select-dropdown__item:visible').filter({ hasText: optionText }).first()
  await option.waitFor({ state: 'visible', timeout: 8000 })
  await option.click()
}

async function createAccount(page, { username, realName, role, password }) {
  await page.locator('[data-testid="create-user-btn"]').click()
  const dialog = visibleDialog(page)
  await dialog.getByText('新建账号', { exact: true }).waitFor({ state: 'visible' })
  await dialog.locator('[data-testid="user-username"]').fill(username)
  await dialog.locator('[data-testid="user-realname"]').fill(realName)
  if (role === 'ADVISOR') {
    await selectOption(page, 'user-role', '导师')
  }
  await dialog.locator('[data-testid="user-password"]').fill(password)
  await dialog.locator('[data-testid="save-user"]').click()
  await dialog.waitFor({ state: 'hidden', timeout: 15000 })
  await page.locator('.el-table__row').filter({ hasText: username }).first()
    .waitFor({ state: 'visible', timeout: 15000 })
  check(`管理员在页面创建账号 ${username}`, true)
}

async function openUsersTab(page) {
  await page.locator('.el-tabs__item').filter({ hasText: '用户管理' }).click()
  await page.locator('[data-testid="create-user-btn"]').waitFor({ state: 'visible' })
}

async function openProjectsTab(page) {
  await page.locator('.el-tabs__item').filter({ hasText: '课题管理' }).click()
  await page.locator('[data-testid="create-project-btn"]').waitFor({ state: 'visible' })
}

async function submitMaterial(page, fileName) {
  const row = page.locator('.el-tab-pane:visible .el-table').first()
    .locator('.el-table__row').filter({ hasText: '需求文档' }).first()
  await row.getByRole('button', { name: /提交材料|重新提交/ }).click()
  const dialog = visibleDialog(page)
  await dialog.getByText(/提交需求文档/).waitFor({ state: 'visible' })
  await dialog.locator('input[type="file"]').setInputFiles({
    name: fileName,
    mimeType: 'application/pdf',
    buffer: Buffer.from(`browser e2e ${fileName}`)
  })
  await dialog.getByText(fileName, { exact: false }).waitFor({ state: 'visible' })
  await dialog.getByRole('button', { name: '提交', exact: true }).click()
  await dialog.waitFor({ state: 'hidden', timeout: 20000 })
}

async function openAdvisorDetail(page, projectTitle) {
  const row = page.locator('.el-table__row').filter({ hasText: projectTitle }).first()
  await row.waitFor({ state: 'visible', timeout: 15000 })
  await row.getByRole('button', { name: '查看详情' }).click()
  const drawer = page.locator('.el-drawer:visible')
  await drawer.getByText(projectTitle, { exact: false }).first().waitFor({ state: 'visible', timeout: 15000 })
  return drawer
}

async function openArtifactReview(page, drawer, fileName, resultLabel) {
  const row = drawer.locator('.el-table__row').filter({ hasText: fileName }).first()
  await row.waitFor({ state: 'visible', timeout: 15000 })
  await row.getByRole('button', { name: resultLabel, exact: true }).click()
  const dialog = visibleDialog(page)
  await dialog.getByText(resultLabel === '退回' ? '退回材料' : '通过材料', { exact: true })
    .waitFor({ state: 'visible' })
  return { row, dialog }
}

async function main() {
  if (!process.env.E2E_SKIP_BUILD) {
    console.log('构建后端可执行 jar ...')
    runSync(process.platform === 'win32' ? 'mvn.cmd' : 'mvn', ['-q', '-DskipTests', 'package'], BACKEND)
    console.log('构建前端生产包 ...')
    runSync(process.execPath, [VITE_BIN, 'build'], FRONTEND)
  }
  if (!fs.existsSync(JAR)) throw new Error(`缺少 ${JAR}，请先执行 mvn -DskipTests package`)

  const backendLog = fs.openSync(path.join(LOG_DIR, `backend-${STAMP}.log`), 'a')
  const frontendLog = fs.openSync(path.join(LOG_DIR, `frontend-${STAMP}.log`), 'a')
  const databaseUrl = `jdbc:h2:mem:thesis_e2e_${STAMP};MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1`
  backendProcess = spawn(JAVA, [
    '-jar', JAR,
    `--server.port=${BACKEND_PORT}`,
    `--spring.datasource.url=${databaseUrl}`,
    `--app.upload.dir=${UPLOAD_DIR.replace(/\\/g, '/')}`,
    '--spring.h2.console.enabled=false'
  ], { cwd: BACKEND, stdio: ['ignore', backendLog, backendLog], windowsHide: true })
  frontendProcess = spawn(process.execPath, [
    VITE_BIN, 'preview', '--host', '127.0.0.1', '--port', String(FRONTEND_PORT), '--strictPort'
  ], {
    cwd: FRONTEND,
    stdio: ['ignore', frontendLog, frontendLog],
    env: { ...process.env, VITE_PROXY_TARGET: BACKEND_URL },
    windowsHide: true
  })

  await waitForHttp(`${BACKEND_URL}/api/health`, 90000, backendProcess, '后端')
  await waitForHttp(`${APP_URL}/login`, 60000, frontendProcess, '前端预览')
  const health = await (await fetch(`${BACKEND_URL}/api/health`)).json()
  check('独立内存数据库后端健康检查通过', health.data.status === 'UP' && health.data.userCount === 4,
    `userCount=${health.data.userCount}, phase=${health.data.phase}`)

  browser = await chromium.launch({
    executablePath: chromePath(),
    headless: true,
    args: ['--no-sandbox', '--disable-gpu']
  })
  const context = await browser.newContext({
    viewport: { width: 1440, height: 1000 },
    deviceScaleFactor: 1,
    locale: 'zh-CN'
  })
  const page = await context.newPage()
  page.on('pageerror', (error) => runtimeErrors.push(`pageerror: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().startsWith('Failed to load resource')) {
      runtimeErrors.push(`console: ${message.text()}`)
    }
  })
  page.on('response', async (response) => {
    if (response.status() >= 500) browserLog.push(`HTTP ${response.status()} ${response.url()}`)
    if (response.url().includes('/api/')) {
      console.log(`API ${response.status()} ${response.request().method()} ${new URL(response.url()).pathname}`)
      if (!response.ok() && new URL(response.url()).pathname === '/api/auth/login') {
        console.log('LOGIN ERROR BODY', await response.text().catch(() => ''))
      }
    }
  })

  await page.goto(`${APP_URL}/login`, { waitUntil: 'networkidle' })
  await page.getByText('admin / 123456', { exact: true }).waitFor({ state: 'visible' })
  await screenshot(page, 'v2-login-three-roles.png')
  check('登录页展示学生、导师和管理员三类演示账号', true)

  // 1. 管理员在界面创建两名导师、一名学生、一个课题
  await loginViaUi(page, 'admin', '123456', '/admin')
  await page.locator('.page-header h1').getByText('管理员工作台').waitFor()
  const adminHeading = await page.locator('.page-header h1').textContent()
  check('管理员登录进入独立管理员工作台', adminHeading.includes('管理员工作台'))
  await page.locator('.el-tab-pane:visible .el-table__row').filter({ hasText: 'stu001' }).first()
    .waitFor({ state: 'visible', timeout: 15000 })
  const initialUserRows = await page.locator('.el-tab-pane:visible .el-table__row').count()
  check('管理员能看到种子账号列表', initialUserRows === 4, `rows=${initialUserRows}`)

  await createAccount(page, {
    username: 'e2e_tea', realName: '端到端导师甲', role: 'ADVISOR', password: 'E2ePass#1'
  })
  await createAccount(page, {
    username: 'e2e_stu', realName: '端到端学生', role: 'STUDENT', password: 'E2ePass#1'
  })
  await screenshot(page, 'v2-admin-users.png')

  await openProjectsTab(page)
  await page.locator('[data-testid="create-project-btn"]').click()
  const projectDialog = visibleDialog(page)
  await projectDialog.getByText('新建课题', { exact: true }).waitFor({ state: 'visible' })
  await projectDialog.locator('[data-testid="project-title"]').fill('端到端验证课题')
  await selectOption(page, 'project-student', 'e2e_stu')
  await selectOption(page, 'project-advisor', 'e2e_tea')
  await projectDialog.locator('[data-testid="project-major"]').fill('软件工程')
  await projectDialog.locator('[data-testid="project-direction"]').fill('软件质量与验证')
  await projectDialog.locator('[data-testid="project-keywords"]').fill('过程管理；退回重交；权限')
  await projectDialog.locator('[data-testid="project-description"]')
    .fill('浏览器端到端验证：管理员建号建课题、导师退回、学生重交、导师通过。')
  await screenshot(page, 'v2-admin-project-dialog.png', false)
  await projectDialog.locator('[data-testid="save-project"]').click()
  await projectDialog.waitFor({ state: 'hidden', timeout: 15000 })
  const projectRow = page.locator('.el-tab-pane:visible .el-table__row').filter({ hasText: '端到端验证课题' }).first()
  await projectRow.waitFor({ state: 'visible', timeout: 15000 })
  const projectRowText = await projectRow.textContent()
  check('管理员界面建课题并分配学生与导师',
    projectRowText.includes('端到端学生') && projectRowText.includes('端到端导师甲'))
  await screenshot(page, 'v2-admin-projects.png')

  // 2. 学生登录看到课题，提交需求材料
  await logoutViaUi(page)
  await loginViaUi(page, 'e2e_stu', 'E2ePass#1', '/student')
  await page.getByText('端到端验证课题', { exact: false }).first().waitFor({ state: 'visible' })
  const studentPageText = await page.locator('body').innerText()
  check('新学生登录后看到管理员分配的课题与导师',
    studentPageText.includes('端到端验证课题') && studentPageText.includes('端到端导师甲'))
  const studentToken = await page.evaluate(() => localStorage.getItem('thesis.token'))
  check('学生登录获得有效 JWT', Boolean(studentToken))
  await submitMaterial(page, '端到端需求-v1.pdf')
  let materialRow = page.locator('.el-tab-pane:visible .el-table').first()
    .locator('.el-table__row').filter({ hasText: '需求文档' }).first()
  await materialRow.getByText('待审核', { exact: true }).waitFor({ state: 'visible', timeout: 15000 })
  check('学生提交需求材料后页面显示待审核', true)
  await screenshot(page, 'v2-student-submitted.png')

  // 3. 导师在详情抽屉退回，学生看到退回原因
  await logoutViaUi(page)
  await loginViaUi(page, 'e2e_tea', 'E2ePass#1', '/advisor')
  let drawer = await openAdvisorDetail(page, '端到端验证课题')
  let review = await openArtifactReview(page, drawer, '端到端需求-v1.pdf', '退回')
  await review.dialog.locator('textarea').fill('请补充异常流程与数据字典。')
  await review.dialog.getByRole('button', { name: '确认退回', exact: true }).click()
  await review.dialog.waitFor({ state: 'hidden', timeout: 15000 })
  await drawer.getByText('请补充异常流程与数据字典。', { exact: false }).first()
    .waitFor({ state: 'visible', timeout: 15000 })
  await drawer.locator('.el-divider__text').filter({ hasText: '材料审核' }).scrollIntoViewIfNeeded()
  check('导师在页面退回材料并填写原因', true)
  await screenshot(page, 'v2-advisor-returned.png', false)

  await logoutViaUi(page).catch(async () => {
    // 抽屉打开时页头可能被遮挡，直接关闭抽屉再退出。
    await page.keyboard.press('Escape')
    await logoutViaUi(page)
  })
  await loginViaUi(page, 'e2e_stu', 'E2ePass#1', '/student')
  await page.getByText('请补充异常流程与数据字典。', { exact: false }).first()
    .waitFor({ state: 'visible', timeout: 15000 })
  materialRow = page.locator('.el-tab-pane:visible .el-table').first()
    .locator('.el-table__row').filter({ hasText: '需求文档' }).first()
  const returnedRowText = await materialRow.textContent()
  check('学生端页面显示已退回及导师评语',
    returnedRowText.includes('已退回') && returnedRowText.includes('请补充异常流程与数据字典。'))
  await screenshot(page, 'v2-student-returned.png')

  // 4. 学生重交新版本，导师通过，学生在页面看到通过结果
  await submitMaterial(page, '端到端需求-v2.pdf')
  await materialRow.getByText('待审核', { exact: true }).waitFor({ state: 'visible', timeout: 15000 })
  const historyText = await page.locator('.el-tab-pane:visible').innerText()
  check('重交后历史记录保留旧版本与新版本',
    historyText.includes('端到端需求-v1.pdf') && historyText.includes('端到端需求-v2.pdf'))

  await logoutViaUi(page)
  await loginViaUi(page, 'e2e_tea', 'E2ePass#1', '/advisor')
  drawer = await openAdvisorDetail(page, '端到端验证课题')
  review = await openArtifactReview(page, drawer, '端到端需求-v2.pdf', '通过')
  await review.dialog.locator('textarea').fill('需求已补充完整，通过。')
  await review.dialog.getByRole('button', { name: '确认通过', exact: true }).click()
  await review.dialog.waitFor({ state: 'hidden', timeout: 15000 })
  await drawer.getByText('需求已补充完整，通过。', { exact: false }).first()
    .waitFor({ state: 'visible', timeout: 15000 })
  check('导师在页面通过重交材料并写入审核意见', true)
  await screenshot(page, 'v2-advisor-approved.png', false)
  await page.keyboard.press('Escape')

  await logoutViaUi(page)
  await loginViaUi(page, 'e2e_stu', 'E2ePass#1', '/student')
  materialRow = page.locator('.el-tab-pane:visible .el-table').first()
    .locator('.el-table__row').filter({ hasText: '需求文档' }).first()
  await materialRow.getByText('已通过', { exact: true }).waitFor({ state: 'visible', timeout: 15000 })
  const approvedPageText = await page.locator('body').innerText()
  check('学生页面显示最新材料已通过且反馈可见',
    approvedPageText.includes('需求已补充完整，通过。') && approvedPageText.includes('已通过'))
  await screenshot(page, 'v2-student-approved.png')

  // 4.5 AI 论文助手：用本轮新建的普通学生和通用评审建议，真实点击演示模式生成与历史回看
  await page.locator('.el-tabs__item').filter({ hasText: 'AI 论文助手' }).click()
  await page.locator('[data-testid="ai-generate"]').waitFor({ state: 'visible', timeout: 15000 })
  await page.getByText('本地演示模式：规则模板整理', { exact: false }).first()
    .waitFor({ state: 'visible', timeout: 15000 })
  const aiInitialText = await page.locator('body').innerText()
  check('学生端AI论文助手入口与本地演示提示可见',
    aiInitialText.includes('AI 论文助手') && aiInitialText.includes('本地演示模式：规则模板整理')
      && aiInitialText.includes('端到端验证课题'))
  const reviewInput = [
    '1. 研究目标需要进一步聚焦，明确核心问题。',
    '2. 对比实验与基线评价不充分，需要补充指标。',
    '3. 文献综述要说明已有工作与本文贡献的边界。'
  ].join('\n')
  const excerptInput = '本课题围绕毕业设计过程管理系统展开，重点研究需求分析、过程留痕与测试验证方法。'
  await page.locator('[data-testid="ai-review-comments"]').fill(reviewInput)
  await page.locator('[data-testid="ai-excerpt"]').fill(excerptInput)
  const filledExcerpt = await page.locator('[data-testid="ai-excerpt"]').inputValue()
  const filledFeedback = await page.locator('[data-testid="ai-review-comments"]').inputValue()
  check('学生可直接输入评审建议与论文片段',
    filledExcerpt === excerptInput && filledFeedback.includes('研究目标') && filledFeedback.includes('文献综述'))
  await page.locator('[data-testid="ai-generate"]').click()
  await page.locator('[data-testid="ai-result"]').waitFor({ state: 'visible', timeout: 20000 })
  const aiResultText = await page.locator('[data-testid="ai-result"]').innerText()
  const priorityRows = await page.locator('[data-testid="ai-result"] .priority-table .el-table__row').count()
  check('AI生成结构化改进方案并明示本地演示模式',
    aiResultText.includes('这不是大模型的润色稿') && aiResultText.includes('总体判断')
      && aiResultText.includes('优先级改进清单') && aiResultText.includes('逐条回复评审意见')
      && aiResultText.includes('本人核对清单') && priorityRows >= 3,
    `priorities=${priorityRows}`)
  await page.locator('[data-testid="ai-history-item"]').first().waitFor({ state: 'visible', timeout: 15000 })
  const historyCount = await page.locator('[data-testid="ai-history-item"]').count()
  check('AI生成后出现可回看的历史记录', historyCount >= 1, `history=${historyCount}`)
  await screenshot(page, 'v2-ai-assistant.png')
  await page.reload({ waitUntil: 'networkidle' })
  await page.locator('.el-tabs__item').filter({ hasText: 'AI 论文助手' }).click()
  await page.locator('[data-testid="ai-history-item"]').first().waitFor({ state: 'visible', timeout: 15000 })
  check('刷新页面后AI历史仍保存在当前账号', true)

  // 5. 管理员创建第二位导师并改派，原导师立即看不到该学生
  await logoutViaUi(page)
  await loginViaUi(page, 'admin', '123456', '/admin')
  await createAccount(page, {
    username: 'e2e_tea2', realName: '端到端导师乙', role: 'ADVISOR', password: 'E2ePass#1'
  })
  await openProjectsTab(page)
  const rowForReassign = page.locator('.el-tab-pane:visible .el-table__row')
    .filter({ hasText: '端到端验证课题' }).first()
  await rowForReassign.getByRole('button', { name: '编辑 / 改派' }).click()
  const editDialog = visibleDialog(page)
  await editDialog.getByText('编辑课题 / 改派', { exact: true }).waitFor({ state: 'visible' })
  await selectOption(page, 'project-advisor', 'e2e_tea2')
  await editDialog.locator('[data-testid="save-project"]').click()
  const confirmReassign = page.locator('.el-message-box:visible')
  await confirmReassign.getByRole('button', { name: '确认改派', exact: true }).click()
  await editDialog.waitFor({ state: 'hidden', timeout: 15000 })
  await page.locator('.el-tab-pane:visible .el-table__row').filter({
    hasText: '端到端验证课题'
  }).filter({ hasText: '端到端导师乙' }).first().waitFor({ state: 'visible', timeout: 15000 })
  check('管理员在页面把课题改派给第二位导师', true)
  await screenshot(page, 'v2-admin-reassigned.png')

  await logoutViaUi(page)
  await loginViaUi(page, 'e2e_tea', 'E2ePass#1', '/advisor')
  await page.getByText('名下暂无学生', { exact: true }).waitFor({ state: 'visible', timeout: 15000 })
  const oldAdvisorText = await page.locator('body').innerText()
  check('改派后原导师页面不再出现该学生与课题',
    !oldAdvisorText.includes('端到端验证课题') && !oldAdvisorText.includes('端到端学生'))

  await logoutViaUi(page)
  await loginViaUi(page, 'e2e_tea2', 'E2ePass#1', '/advisor')
  const newAdvisorRow = page.locator('.el-table__row').filter({ hasText: '端到端验证课题' }).first()
  await newAdvisorRow.waitFor({ state: 'visible', timeout: 15000 })
  check('改派后新导师页面能看到该学生与课题', true)

  // 6. 管理员停用学生，旧 Token 立即 401，页面登录提示停用；重新启用后可再次登录
  await logoutViaUi(page)
  await loginViaUi(page, 'admin', '123456', '/admin')
  await openUsersTab(page)
  let studentRow = page.locator('.el-tab-pane:visible .el-table__row').filter({ hasText: 'e2e_stu' }).first()
  await studentRow.getByRole('button', { name: '停用', exact: true }).click()
  const confirmDisable = page.locator('.el-message-box:visible')
  await confirmDisable.getByRole('button', { name: '确认停用', exact: true }).click()
  await studentRow.getByText('已停用', { exact: true }).waitFor({ state: 'visible', timeout: 15000 })
  const oldTokenResponse = await context.request.get(`${APP_URL}/api/auth/me`, {
    headers: { Authorization: `Bearer ${studentToken}` }
  })
  check('停用后旧 Token 调用受保护接口返回 401', oldTokenResponse.status() === 401,
    `status=${oldTokenResponse.status()}`)
  await screenshot(page, 'v2-admin-disabled.png')

  await logoutViaUi(page)
  await clearAndGotoLogin(page)
  await page.getByPlaceholder('请输入学号 / 工号').fill('e2e_stu')
  await page.getByPlaceholder('请输入密码').fill('E2ePass#1')
  const disabledMessage = page.locator('.el-message').filter({ hasText: '账号已停用，请联系管理员' })
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await disabledMessage.first().waitFor({ state: 'visible', timeout: 10000 })
  check('停用账号在登录页得到明确提示且不能进入工作台',
    new URL(page.url()).pathname === '/login')

  await loginViaUi(page, 'admin', '123456', '/admin')
  await openUsersTab(page)
  studentRow = page.locator('.el-tab-pane:visible .el-table__row').filter({ hasText: 'e2e_stu' }).first()
  await studentRow.getByRole('button', { name: '启用', exact: true }).click()
  const confirmEnable = page.locator('.el-message-box:visible')
  await confirmEnable.getByRole('button', { name: '确认启用', exact: true }).click()
  await studentRow.getByText('已启用', { exact: true }).waitFor({ state: 'visible', timeout: 15000 })
  await logoutViaUi(page)
  await loginViaUi(page, 'e2e_stu', 'E2ePass#1', '/student')
  await page.getByText('端到端验证课题', { exact: false }).first().waitFor({ state: 'visible' })
  check('重新启用后学生可用原密码重新登录并看到课题', true)

  check('真实浏览器运行期间没有未捕获的脚本错误', runtimeErrors.length === 0,
    runtimeErrors.slice(0, 3).join(' | '))
  check('真实浏览器运行期间没有服务端 5xx 响应', browserLog.length === 0,
    browserLog.slice(0, 3).join(' | '))
}

try {
  await main()
  console.log(`\n${checks.filter((item) => item.ok).length}/${checks.length} browser checks passed`)
  fs.writeFileSync(path.join(BACKEND, 'target', 'browser-e2e-report.json'), JSON.stringify({
    executedAt: new Date().toISOString(),
    baseUrl: APP_URL,
    checks,
    runtimeErrors,
    serverErrors: browserLog
  }, null, 2))
} catch (error) {
  console.error('\nBROWSER E2E FAILED:', error)
  try {
    if (browser && browser.contexts().length) {
      const debugPage = browser.contexts()[0].pages()[0]
      if (debugPage) {
        console.error('DEBUG URL:', debugPage.url())
        console.error('DEBUG TEXT:', (await debugPage.locator('body').innerText()).slice(0, 1200))
        await debugPage.screenshot({ path: path.join(BACKEND, 'target', 'browser-e2e-debug.png') })
      }
    }
  } catch { /* 调试信息不影响退出码 */ }
  fs.writeFileSync(path.join(BACKEND, 'target', 'browser-e2e-report.json'), JSON.stringify({
    executedAt: new Date().toISOString(),
    baseUrl: APP_URL,
    passed: checks.length,
    checks,
    runtimeErrors,
    serverErrors: browserLog,
    error: String(error?.stack || error)
  }, null, 2))
  process.exitCode = 1
} finally {
  if (browser) await browser.close().catch(() => {})
  stopProcess(frontendProcess)
  stopProcess(backendProcess)
  await new Promise((resolve) => setTimeout(resolve, 400))
}
