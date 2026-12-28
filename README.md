# 毕业论文（设计）过程管理平台

面向课程答辩的本地可运行系统：让学生、导师和管理员围绕同一份课题数据协作，覆盖“过程材料六步 → 论文稿件版本、审阅与定稿 → 答辩资格、安排与结果”，并留下可复现的测试、截图和交付文档。

> 当前版本：**v2.0 可管理、可验证的课程交付版**（2026-12-28）
> 运行边界：本地启动、本地 H2 演示；**未部署到服务器或云平台**。MySQL 脚本已同步更新，但**未在真实 MySQL 实例验证**。

## 1. 现在能做到什么

| 角色 | 能完成的任务 |
|---|---|
| 学生 | 登录后看到自己的唯一课题与导师；提交/退回后重交需求、原型、测试报告；查看设计评审；提交和重交周报；绑定 GitHub/Gitee 或手工兜底提交数；提交论文版本、查看审阅意见、确认定稿；申请答辩并查看结果 |
| 导师 | 只看自己名下的学生；退回/通过过程材料；进行设计评审；批阅/退回周报；审阅/退回论文稿件；资格审查、录入答辩结果；查看六步进度、论文/答辩状态与待办 |
| 管理员 | 在独立工作台查看、搜索、筛选学生/导师账号；创建学生、导师账号；编辑姓名；启用/停用账号；重置密码；查看、新建、编辑课题及论文元数据；改派导师或学生 |

三个角色的接口均由后端强制隔离：未登录返回 401，跨角色或访问不属于自己的课题返回 403，前端隐藏菜单不是权限边界。

### v2.0 做了什么

- **从“两个种子账号的演示”变成可管理的版本**：新增 `ADMIN`、`/api/admin/**`、8 个管理接口、独立管理员工作台，以及 H2/MySQL 表结构同步。
- **账号操作立即生效**：每次受保护请求都回查用户启用状态、角色和令牌版本。停用账号、重置密码、重新启用都会让旧 JWT 立即失效，重新启用后的旧 Token 也不会“复活”。
- **课题归属有数据约束**：延续“一个学生一个当前课题”模型，服务层校验 + 数据库唯一索引 `uk_project_student` 双兜底；改派导师后，原导师的列表、详情和审核接口立即拒绝访问。
- **状态动作加固**：材料、周报、论文、答辩审核改为带前置状态的条件更新；重复审核、重复录入答辩结果被拒绝；设计评审通过/退回后需重新提交并审核材料才能再次评审；只有最新且已通过、查重率 ≤ 30% 的稿件可以定稿。
- **论文/答辩边界补实**：答辩申请待审核或资格审查通过后论文锁定；答辩被退回后学生可提交新版本并重新申请；资格审查通过前还核对“定稿版本仍有效”，防止旧定稿蒙混过关。
- **前端可测试、可拆包**：拆出公共页头、路由守卫、工作台状态推导、管理员表单校验、管理员 API 与单飞提交锁；Element Plus 按需引入，生产构建无 >500 kB 警告。
- **验证补齐**：最终实跑后端 62 个测试、前端 21 个测试、24 项真实 Chrome 端到端检查和 70 项独立 API 验收脚本；GitHub Actions `verify` 工作流远端 run #2（`f89718f`）实际运行成功。

技术栈保持：**Spring Boot 3.3.5 + MyBatis-Plus 3.5.9 + H2（MySQL 模式）+ Vue 3 + Element Plus + Vite**。

## 2. 快速启动

环境：JDK 21、Maven 3.9+、Node.js 20+（最终验证使用 Node 24）、npm。Python 3 与 `python-pptx`/`Pillow` 仅重新生成交付材料时需要。

### 2.1 启动后端

```powershell
cd backend
mvn -q -DskipTests package
java -jar target/thesis-platform-0.1.0.jar
```

- 默认端口 `8080`，默认文件库 `backend/data/thesisdb`，上传目录 `uploads/`。
- 健康检查：<http://localhost:8080/api/health>，预期 `userCount = 4`、`database = UP`、`phase = v2.0-admin-hardening`。
- 已有 v1.x 开发库启动时会自动补 `enabled`、`token_version` 列与唯一索引；演示管理员会以 `admin / 123456` 补入。
- 也可双击根目录 `start-backend.bat`。项目路径含中文时不要依赖 `mvn spring-boot:run`，使用打包后的 `java -jar` 已验证。
- H2 控制台（仅本地）：<http://localhost:8080/h2-console>，JDBC URL `jdbc:h2:file:./data/thesisdb;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE`，用户名 `sa`，密码留空。

### 2.2 启动前端

```powershell
cd frontend
npm ci
npm run dev
```

打开 <http://localhost:5173>。前端 `/api` 代理默认指向 `http://localhost:8080`，可用环境变量 `VITE_PROXY_TARGET` 覆盖（浏览器验收脚本用独立端口时会设置它）。

验证生产构建：

```powershell
cd frontend
npm run build
npm run preview
# http://127.0.0.1:4173
```

CORS 默认只放开 `http://localhost:[*]` 与 `http://127.0.0.1:[*]` 的本机来源（可通过 `CORS_ALLOWED_ORIGIN_PATTERNS` 覆盖），因此开发端口与预览端口都可走真实接口。

## 3. 演示账号

| 账号 | 密码 | 角色 | 说明 |
|---|---|---|---|
| `stu001` | `123456` | 学生 | 张同学，课题：基于 Spring Boot 的图书管理系统 |
| `stu002` | `123456` | 学生 | 李同学，课题：校园二手交易平台 |
| `tea001` | `123456` | 导师 | 王老师，名下 2 名学生 |
| `admin` | `123456` | 管理员 | 系统管理员，用户与课题维护入口 `/admin` |

**以上仅用于本地课程演示**；密码以 BCrypt 哈希存储，响应、日志和仓库不返回/记录密码哈希或明文重置密码。生产环境必须替换演示密码、JWT 密钥与 CORS 白名单。JWT 本地默认有效期 8 小时，请用 `JWT_SECRET` 覆盖开发默认密钥。

## 4. 验证入口与最终结果

### 4.1 一条命令

```powershell
powershell -ExecutionPolicy Bypass -File scripts/verify.ps1
```

依次运行后端测试、前端测试、前端生产构建、真实浏览器验收（脚本自行重新打包 jar 与构建前端、使用独立内存库）和项目统计。浏览器验收需要本机有 Chrome/Edge；其他系统可用 `CHROME_PATH` 指向浏览器可执行文件。

### 4.2 分步命令

```powershell
# 1. 后端 62 个测试（JUnit 5 + MockMvc + H2 内存库）
cd backend; mvn -q test

# 2. 前端 21 个测试（Vitest + Vue Test Utils + jsdom）
cd frontend; npm test

# 3. 前端生产构建（按需引入 Element Plus，路由懒加载）
npm run build

# 4. 真实 Chrome 端到端验收（24 项检查）
cd ..; node scripts/browser-e2e.mjs

# 5. 统一统计（接口数、表数、测试数、源码规模）
python scripts/project-stats.py

# 6. 独立 API 验收脚本（需要先以全新 H2 库在 8080 启动后端；会写入数据）
python scripts/acceptance-e2e.py

# 7. 重新生成答辩 PPTX
python scripts/build_ppt.py
```

浏览器脚本的边界与产物：

- 默认先 `mvn -q -DskipTests package` 与 `npm run build`；设置 `E2E_SKIP_BUILD=1` 可复用已构建产物。
- 启动独立后端（内存 H2，随机库名）和 Vite **preview** 生产预览，不读写演示库；端口默认 `18080/14173`，可用 `E2E_BACKEND_PORT/E2E_FRONTEND_PORT` 覆盖。
- 使用真实 Chrome：管理员建导师/学生账号与课题 → 学生登录提交需求 → 导师退回并写评语 → 学生看到原因并重交 → 导师通过 → 学生看到已通过；再验证管理员改派导师、停用账号（旧 Token 401、登录页提示停用）与重新启用后可登录。
- 新截图写入 `docs/screenshots/v2-*.png`，逐项结果写入 `backend/target/browser-e2e-report.json`（构建产物，不入库）。
- 直接运行 `browser-e2e.mjs` 会更新 `docs/screenshots/v2-*.png`；`scripts/verify.ps1` 为了不污染已提交证据，默认把验证截图写到 `backend/target/browser-e2e-screenshots/`（可用 `E2E_SCREENSHOT_DIR` 覆盖）。

### 4.3 最终验证数字（2026-12-28）

| 证据 | 数量 | 结果 |
|---|---|---|
| 后端测试 | 62（原 47 + 新增 15） | 全部通过，0 失败/错误/跳过 |
| 前端单元与组件测试 | 21（6 个测试文件） | 全部通过 |
| 真实浏览器端到端检查 | 24 | 24/24 通过，页面脚本错误 0、5xx 0 |
| 独立 API 验收检查 | 70 | 70/70 通过（见验收记录） |
| 请求映射方法 | 37（学生 13、导师 11、文件下载 2、登录/当前用户 2、健康检查 1、管理员 8） | 由 `project-stats.py` 重新统计 |
| 数据表 | 8 | 由 `schema.sql` 统计 |
| 前端生产构建 | 主入口 JS 230.73 kB（gzip 87.66 kB） | 成功，无 >500 kB 警告 |

完整日期、命令、环境、失败与修复过程见 [`docs/验收记录.md`](docs/验收记录.md)。本表随最终代码冻结后重跑更新，旧版 47/70/28 等历史数字不再是当前结论。

## 5. 关键业务规则

- **六步进度由业务数据推导，不建阶段完成表**：需求、原型、设计评审、周报、代码仓库、测试报告；按连续完成前缀计数，退回或重交会让当前及之后步骤暂不计入。周报至少 1 篇被批阅即完成第 4 步，之后新提交未批阅周报不会让已完成状态回退。
- **退回重交**：材料每次提交追加记录、旧版本保留；待审核不可重复提交；审核结论退回时必须填写评语；设计评审通过后如重新提交并通过需求或原型，才可再次评审，避免重复 PASS。
- **论文**：版本只追加；待审阅不可重复提交；退回应填意见；导师通过且查重率非空并 ≤ 30% 才能由学生确认定稿；只允许最新已通过版本定稿；新版本清除旧定稿标记。
- **答辩**：必须有有效的定稿版本才能申请；待审核/资格通过/已完成期间论文锁定；退回后可提交新论文版本并重新申请，旧意见与安排清空；资格审查、结果录入与论文/答辩状态一致。
- **账号与归属**：一个学生只能有一个当前课题（唯一索引）；停用、重置密码、改派立即影响后续请求；管理员不能停用当前登录管理员；管理员仅创建学生/导师账号，账号名与角色编辑时不可改。

## 6. 已知边界（如实说明）

| 项目 | 当前状态 |
|---|---|
| 线上部署 | **未做**。本系统是本地课程版本，不上线、不买服务器、不配域名 |
| 真实 MySQL | 脚本已同步 `enabled/token_version/唯一索引/管理员种子`，但本机无 MySQL，**未在真实实例验证** |
| GitHub/Gitee 自动同步 | 依赖公开 API 与网络；失败会保留 `FAILED`，可用“手工填写提交数”兜底，已在页面/测试覆盖 |
| 查重率 | 由学生手工填写，未接真实查重服务，不宣称真实性校验 |
| 管理员范围 | 仅学生/导师账号创建、姓名更正、启停、重置密码、课题与归属维护；不包含角色编辑、删除账号、审计日志、批量导入 |
| 生产安全 | JWT 开发密钥、演示账号、本机 CORS 通配端口只适合课程本地环境；未做生产级限流、密钥托管、HTTPS、审计等 |
| 性能/覆盖率 | 未做压力测试、未设覆盖率门槛；以关键路径、越权与状态边界测试为主 |
| CI | `.github/workflows/ci.yml` 三 job（后端、前端、真实浏览器验收）；GitHub Actions `verify` run #2（`f89718f`）已实际 `completed/success`，记录/链接见验收记录，不贴伪造徽章 |
| 可选增强 | 未做站内待办/导出/操作日志/在线预览；优先把管理员、加固、验证与交付收口完成 |

## 7. 项目结构

```text
Graduation_Thesis_Management/
├─ backend/                         Spring Boot 3 + MyBatis-Plus
│  ├─ src/main/java/com/example/thesis/
│  │  ├─ auth/                      JWT、拦截器（回查启停/角色/令牌版本）、当前用户
│  │  ├─ controller/                Auth/Health/Student/Advisor/Admin/File
│  │  ├─ dto/                       API 视图与请求校验（含 Admin DTO）
│  │  ├─ entity/ mapper/            User/Project/Artifact/DesignReview/WeeklyReport/
│  │  │                              RepoBinding/ThesisDraft/DefenseApplication
│  │  ├─ service/                   进度、材料、评审、周报、仓库、论文、答辩、AdminService
│  │  └─ config/ common/            CORS、拦截器注册、BCrypt、统一响应与异常
│  ├─ src/main/resources/           application.yml、schema.sql、data.sql
│  └─ src/test/java/                6 个测试类：原 47 + AdminAndSecurityTest 15 = 62
├─ frontend/
│  ├─ src/views/                    Login/StudentWorkbench/AdvisorHome/AdminHome
│  ├─ src/components/AppHeader.vue  三角色共用页头
│  ├─ src/composables/useSingleFlight.js  防重复提交锁
│  ├─ src/api/                      http.js、files.js、admin.js
│  ├─ src/utils/                    access/adminForm/workbench/status
│  ├─ tests/                        6 个 Vitest 测试文件（21 个测试）
│  └─ vite.config.js                按需 Element Plus、开发/预览代理、Vitest 配置
├─ scripts/
│  ├─ verify.ps1                    本地一条命令验证入口
│  ├─ browser-e2e.mjs               Playwright Core + 本机 Chrome：24 项真实浏览器验收
│  ├─ acceptance-e2e.py             独立 70 项 API 验收（需新库）
│  ├─ screenshot.mjs                v1.1 数据截图脚本（历史保留）
│  ├─ build_ppt.py                  由最终数据/截图生成答辩 PPTX（含备注）
│  └─ project-stats.py              统一统计接口/表/测试/源码规模
├─ docs/                            需求、设计、手册、运行、测试报告、课程报告、
│                                   演示脚本、答辩 PPT/Markdown、验收记录、截图
├─ db/                              MySQL 8 建表/种子脚本（未实测，见已知边界）
├─ .github/workflows/ci.yml         CI：后端 + 前端 + 浏览器验收
├─ uploads/                         本地上传目录（内容不入库）
├─ README.md / 开发进度.md / plan.md
```

## 8. 交付材料入口

| 材料 | 说明 |
|---|---|
| [`docs/验收记录.md`](docs/验收记录.md) | **最终事实来源**：日期、环境、基线、每轮命令/数量/结果、修复与未验证项 |
| [`docs/01-需求规格说明书.md`](docs/01-需求规格说明书.md) | v2.0 需求范围、三角色与验收标准 |
| [`docs/02-概要设计.md`](docs/02-概要设计.md) | v2.0 架构、ER/表约束、37 个接口分组、状态机与权限 |
| [`docs/运行说明.md`](docs/运行说明.md) | 启动、测试、预览、数据重置、故障与上线前检查 |
| [`docs/用户手册.md`](docs/用户手册.md) | 管理员 / 学生 / 导师操作路径与常见问题 |
| [`docs/测试报告.md`](docs/测试报告.md) | 最终测试环境、分层结果、缺陷与未执行项 |
| [`docs/课程实践报告.md`](docs/课程实践报告.md) | 课程实践过程、取舍、工程证据与不足 |
| [`docs/演示脚本.md`](docs/演示脚本.md) | 现场演示顺序、口径、备用方案与追问 |
| [`docs/答辩PPT.md`](docs/答辩PPT.md) / [`docs/答辩PPT.pptx`](docs/答辩PPT.pptx) | 15 页主稿、逐页讲稿与可编辑 PPTX（备注已写入；结构：背景目标→用户需求→架构选型→迭代交付→模块→技术亮点→工程质量→过程资产→总结展望） |
| [`开发进度.md`](开发进度.md) | 累计进度与 v2.0 变更说明 |

历史文档 `实验报告1.md … 实验报告6.md`、`论文主题增强说明.md` 及旧截图属于过程记录；当前事实以本 README、验收记录与代码/最终实跑为准。原计划中“功能冻结/砍掉管理员”等 v1 口径已被本轮的授权变更取代，详见需求规格与开发进度。
