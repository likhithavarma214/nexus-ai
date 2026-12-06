$ErrorActionPreference = 'Stop'
$api = 'http://localhost:8081'
$ui = 'http://localhost:4200'
function Test-Endpoint([string]$Name,[string]$Url,[hashtable]$Headers=@{}) {
  try { $response=Invoke-WebRequest -Uri $Url -Method Get -Headers $Headers -UseBasicParsing -TimeoutSec 8; if($response.StatusCode -ge 200 -and $response.StatusCode -lt 300){Write-Host "PASS  $Name ($($response.StatusCode))" -ForegroundColor Green;return $response};throw "Unexpected HTTP status $($response.StatusCode)" } catch {Write-Host "FAIL  $Name - $($_.Exception.Message)" -ForegroundColor Red;throw}
}
Write-Host 'Nexus AI local smoke test' -ForegroundColor Cyan
$health=Test-Endpoint 'Spring Boot health' "$api/actuator/health";$healthText=if($health.Content -is [byte[]]){[Text.Encoding]::UTF8.GetString($health.Content)}else{[string]$health.Content};if(($healthText|ConvertFrom-Json).status -ne 'UP'){throw 'Spring Boot health did not report UP'}
$login=Invoke-RestMethod -Uri "$api/api/v1/auth/login" -Method Post -ContentType 'application/json' -Body (@{email='admin@nexus.ai';password='Nexus@12345'}|ConvertTo-Json);$headers=@{Authorization="Bearer $($login.token)"};Write-Host 'PASS  Demo login' -ForegroundColor Green
$overview=Test-Endpoint 'Overview API' "$api/api/v1/dashboard/overview" $headers;$body=$overview.Content|ConvertFrom-Json
$required=@('totalDocuments','indexedDocuments','processingDocuments','reviewDocuments','totalWorkflows','activeWorkflows','pendingApprovals','aiQueriesThisMonth','storageBytesUsed','storageQuotaBytes','recentDocuments','recentActivities','documentActivity');foreach($property in $required){if($null -eq $body.PSObject.Properties[$property]){throw "Overview API is missing '$property'"}};Write-Host 'PASS  Overview response contract' -ForegroundColor Green
Test-Endpoint 'Documents API' "$api/api/v1/documents" $headers|Out-Null;Test-Endpoint 'Workflows API' "$api/api/v1/workflows" $headers|Out-Null;Test-Endpoint 'Search API' "$api/api/v1/search?q=contract" $headers|Out-Null
$routes=@('login','register','overview','documents','assistant','knowledge-search','compare','extraction','workflows','agents','integrations','administration');foreach($route in $routes){Test-Endpoint "Angular route /$route" "$ui/$route"|Out-Null}
Write-Host 'All smoke tests passed.' -ForegroundColor Green
