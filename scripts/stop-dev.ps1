<#  Stops the Spring Boot API and Angular dev server started by start-dev.ps1 (MongoDB keeps running).  #>
foreach ($port in 8081, 4200) {
  Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue | ForEach-Object {
    try { Stop-Process -Id $_.OwningProcess -Force -ErrorAction Stop; Write-Host "Stopped process $($_.OwningProcess) on port $port" } catch { }
  }
}
