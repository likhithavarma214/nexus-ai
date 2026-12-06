<#
  Starts the whole Nexus AI stack for local development:
    MongoDB (Docker)  ->  Spring Boot API (:8081)  ->  Angular dev server (:4200)
  Usage:  powershell -ExecutionPolicy Bypass -File scripts\start-dev.ps1
  Logs:   backend.log / frontend.log in the project root.   Stop: scripts\stop-dev.ps1
#>
param([switch]$NoFrontend)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

function Find-Jdk21 {
  if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe") -and ((& "$env:JAVA_HOME\bin\java.exe" -version 2>&1 | Out-String) -match 'version "21')) { return $env:JAVA_HOME }
  foreach ($base in 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Java', 'C:\Program Files\Microsoft', 'C:\Program Files\Amazon Corretto') {
    if (Test-Path $base) {
      $hit = Get-ChildItem $base -Directory | Where-Object { $_.Name -match '(jdk|java)-?21' } | Sort-Object Name -Descending | Select-Object -First 1
      if ($hit) { return $hit.FullName }
    }
  }
  throw 'JDK 21 not found. Install Temurin 21 or set JAVA_HOME to it (the build targets Java 21).'
}
function Find-Maven {
  $cmd = Get-Command mvn -ErrorAction SilentlyContinue
  if ($cmd) { return Split-Path -Parent $cmd.Source }
  $hit = Get-ChildItem 'C:\Tools' -Directory -ErrorAction SilentlyContinue | Where-Object Name -like 'apache-maven*' | Select-Object -First 1
  if ($hit) { return "$($hit.FullName)\bin" }
  throw 'Maven not found. Install Maven 3.9+ and add it to PATH.'
}
function Test-Port($port) { [bool](Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) }

Write-Host 'Nexus AI - starting local stack' -ForegroundColor Cyan

# 1. MongoDB
if (-not (Test-Port 27017)) {
  Write-Host ' - starting MongoDB (docker compose)...'
  Push-Location $root; docker compose up -d mongo | Out-Null; Pop-Location
  Start-Sleep 4
} else { Write-Host ' - MongoDB already running on 27017' }

# 2. Backend
if (-not (Test-Port 8081)) {
  $jdk = Find-Jdk21; $mvn = Find-Maven
  Write-Host " - starting API with JDK $jdk"
  $cmd = "set `"JAVA_HOME=$jdk`" && set `"PATH=$jdk\bin;$mvn;%PATH%`" && set PORT=8081 && cd /d `"$root\backend`" && mvn -B -q spring-boot:run > `"$root\backend.log`" 2>&1"
  Start-Process cmd.exe -ArgumentList '/c', $cmd -WindowStyle Hidden
} else { Write-Host ' - API already running on 8081' }

# 3. Frontend
if (-not $NoFrontend) {
  if (-not (Test-Path "$root\frontend\node_modules")) { Write-Host ' - installing frontend packages...'; Push-Location "$root\frontend"; npm install | Out-Null; Pop-Location }
  if (-not (Test-Port 4200)) {
    Write-Host ' - starting Angular dev server'
    Start-Process cmd.exe -ArgumentList '/c', "cd /d `"$root\frontend`" && npm start > `"$root\frontend.log`" 2>&1" -WindowStyle Hidden
  } else { Write-Host ' - Angular already running on 4200' }
}

Write-Host ' - waiting for the API (first start can take ~60s)...'
for ($i = 0; $i -lt 60; $i++) {
  Start-Sleep 3
  try { Invoke-WebRequest http://localhost:8081/actuator/health -UseBasicParsing -TimeoutSec 2 | Out-Null; $up = $true; break } catch { $up = $false }
}
if (-not $up) { Write-Host 'API did not come up. See backend.log' -ForegroundColor Red; exit 1 }
Write-Host "`nReady:" -ForegroundColor Green
Write-Host '  App    http://localhost:4200   (admin@nexus.ai / Nexus@12345)'
Write-Host '  API    http://localhost:8081/api/v1'
