# Starts the four application processes, each in its own window.
# PostgreSQL and MongoDB must already be running (they are Windows services).
# A part whose port is already in use is left alone.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent

if (-not (Test-Path (Join-Path $root '.env'))) { throw 'Create .env first (see README.md).' }

function Start-Part($name, $port, $folder, $command) {
    if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) {
        Write-Host "$name is already running (port $port)."
        return
    }
    Start-Process powershell -WorkingDirectory (Join-Path $root $folder) -ArgumentList '-NoExit', '-Command', $command
    Write-Host "Starting $name (port $port)..."
}

Start-Part 'Backend' 8080 'backend' '.\gradlew.bat bootRun'
Start-Part 'AI assistant' 8001 'ai-services\assistant' '.\.venv\Scripts\python.exe -m app'
Start-Part 'Monitoring' 8002 'ai-services\monitoring' '.\.venv\Scripts\python.exe -m app'
Start-Part 'Frontend' 5173 'frontend' 'npm run dev -- --strictPort'

Write-Host 'Open http://localhost:5173 once the backend window says "Started".'
