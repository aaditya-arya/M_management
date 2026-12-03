param([switch]$SkipInstall)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
if (-not (Test-Path -LiteralPath '.venv/Scripts/python.exe')) { python -m venv .venv }
if (-not $SkipInstall) {
    & '.venv/Scripts/python.exe' -m pip install -r backend/requirements.lock.txt
    if ($LASTEXITCODE -ne 0) { throw 'Backend dependency installation failed' }
    npm ci
    if ($LASTEXITCODE -ne 0) { throw 'Web dependency installation failed' }
}
$pythonPath = Join-Path $projectRoot '.venv/Scripts/python.exe'
$backendProcess = Start-Process -FilePath $pythonPath -ArgumentList '-m','uvicorn','backend.app.main:app','--host','127.0.0.1','--port','8010' -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru
try { npm run dev } finally { if (-not $backendProcess.HasExited) { Stop-Process -Id $backendProcess.Id } }
