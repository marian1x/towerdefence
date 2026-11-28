# Builds and deploys the relay + Kotlin game server to the Raspberry Pi, then checks both services.
# Usage (from the project root):  .\tools\deploy-pi.ps1 [-PiHost pi5@192.168.50.101]
param([string]$PiHost = "pi5@192.168.50.101")
$ErrorActionPreference = "Stop"

.\gradlew.bat :gameserver:test :gameserver:installDist --console=plain -q
if ($LASTEXITCODE -ne 0) { throw "Game server build failed" }

$stage = Join-Path $env:TEMP "aos-deploy"
Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory $stage | Out-Null
Copy-Item server\*.mjs, server\*.sh, server\*.service $stage
Copy-Item gameserver\build\install\ages-of-siege-game (Join-Path $stage "ages-of-siege-game") -Recurse

ssh -o BatchMode=yes $PiHost "rm -rf ~/ages-of-siege-server && mkdir -p ~/ages-of-siege-server"
scp -q -r "$stage\*" "${PiHost}:ages-of-siege-server/"
# Windows checkouts may have CRLF line endings; the Pi needs LF.
cmd /c "ssh -o BatchMode=yes $PiHost `"cd ~/ages-of-siege-server && sed -i 's/\r$//' *.sh *.service *.mjs ages-of-siege-game/bin/ages-of-siege-game && node --test --test-timeout=10000 relay.test.mjs 2>&1 | tail -3 && sudo sh install-pi.sh && sudo sh install-game-pi.sh`""
if ($LASTEXITCODE -ne 0) { throw "Install on the Pi failed" }
Write-Host "Deployed."
