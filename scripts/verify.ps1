# 用途：本地一条命令执行后端测试、前端测试、生产构建与真实浏览器验收。
# 运行：powershell -ExecutionPolicy Bypass -File scripts/verify.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

function Invoke-Checked {
    param([string]$Title, [scriptblock]$Command)
    Write-Host "`n=== $Title ===" -ForegroundColor Cyan
    & $Command
    if ($LASTEXITCODE -ne 0) { throw "$Title failed (exit $LASTEXITCODE)" }
}

Push-Location (Join-Path $root 'backend')
try {
    Invoke-Checked '后端测试：mvn -q test' { mvn -q test }
} finally { Pop-Location }

Push-Location (Join-Path $root 'frontend')
try {
    Invoke-Checked '前端测试：npm test' { npm test }
    Invoke-Checked '前端生产构建：npm run build' { npm run build }
} finally { Pop-Location }

Push-Location $root
try {
    Invoke-Checked '真实浏览器端到端验收（会重新打包 jar 并构建前端）' { node scripts/browser-e2e.mjs }
    Invoke-Checked '项目统计' { python scripts/project-stats.py }
} finally { Pop-Location }
