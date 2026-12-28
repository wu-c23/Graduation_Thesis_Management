# One-command local verification: backend tests, frontend tests/build, real Chrome E2E, stats.
# Run: powershell -ExecutionPolicy Bypass -File scripts/verify.ps1
# Keep this wrapper ASCII-only so Windows PowerShell 5.1 reads it identically to PowerShell 7.
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

function Invoke-Checked {
    param([string]$Title, [scriptblock]$Command)
    Write-Host "`n=== $Title ===" -ForegroundColor Cyan
    & $Command
    if ($LASTEXITCODE -ne 0) { throw "$Title failed (exit $LASTEXITCODE)" }
}

Push-Location (Join-Path $root 'backend')
try {
    Invoke-Checked 'Backend tests: mvn -q test' { mvn -q test }
} finally { Pop-Location }

Push-Location (Join-Path $root 'frontend')
try {
    Invoke-Checked 'Frontend tests: npm test' { npm test }
    Invoke-Checked 'Frontend production build: npm run build' { npm run build }
} finally { Pop-Location }

Push-Location $root
try {
    # Routine verification writes screenshots under backend/target so tracked evidence is not modified.
    # Run node scripts/browser-e2e.mjs directly when intentionally refreshing docs/screenshots.
    $env:E2E_SCREENSHOT_DIR = [System.IO.Path]::GetFullPath((Join-Path $root 'backend\target\browser-e2e-screenshots'))
    $env:E2E_SKIP_BUILD = $null
    Invoke-Checked 'Real Chrome E2E (rebuilds jar and frontend)' { node scripts/browser-e2e.mjs }
    Invoke-Checked 'Project stats' { python scripts/project-stats.py }
} finally { Pop-Location }
