# Runs the backend tests, including integration tests, against throwaway PostgreSQL and MongoDB
# servers created from your local installations. Your own databases are not touched.
$ErrorActionPreference = 'Stop'
$pgBin = 'C:\Program Files\PostgreSQL\18\bin'
$mongod = 'C:\Program Files\MongoDB\Server\8.3\bin\mongod.exe'
$work = Join-Path $env:TEMP "healthvision-it-$PID"
New-Item -ItemType Directory -Force "$work\mongo" | Out-Null

& "$pgBin\initdb.exe" -D "$work\pg" -U postgres --auth=trust -E UTF8 | Out-Null
# No -Wait on Start-Process: PowerShell would also wait for the server itself.
$start = Start-Process "$pgBin\pg_ctl.exe" -PassThru -WindowStyle Hidden -ArgumentList "start -w -D `"$work\pg`" -l `"$work\pg.log`" -o `"-p 55433 -c listen_addresses=127.0.0.1`""
$start.WaitForExit()
$mongo = Start-Process $mongod -PassThru -WindowStyle Hidden -RedirectStandardOutput "$work\mongo.log" `
    -ArgumentList "--dbpath `"$work\mongo`" --port 57018 --bind_ip 127.0.0.1"
try {
    $env:HV_IT_POSTGRES_URL = 'jdbc:postgresql://127.0.0.1:55433/postgres'
    $env:HV_IT_POSTGRES_USER = 'postgres'
    $env:HV_IT_MONGO_URI = 'mongodb://127.0.0.1:57018/healthvision_it'
    Push-Location "$PSScriptRoot\..\backend"
    $ErrorActionPreference = 'Continue'
    & .\gradlew.bat build --rerun-tasks --no-daemon --console=plain
    $code = $LASTEXITCODE
    Pop-Location
}
finally {
    Remove-Item Env:HV_IT_POSTGRES_URL, Env:HV_IT_POSTGRES_USER, Env:HV_IT_MONGO_URI -ErrorAction SilentlyContinue
    Stop-Process -Id $mongo.Id -ErrorAction SilentlyContinue
    & "$pgBin\pg_ctl.exe" stop -D "$work\pg" -m fast | Out-Null
}
Write-Host "Temporary database files are in $work"
exit $code
