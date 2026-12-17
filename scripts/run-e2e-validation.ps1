param(
    [string]$BaseUrl = "http://localhost:8080/securewatch-1.0-SNAPSHOT/api",
    [string]$Username = "admin",
    [string]$Query = "FINAL_VALIDATION_20261217"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

# 1. Validation de l'URL et connectivite
if ([string]::IsNullOrWhiteSpace($BaseUrl)) {
    throw "BaseUrl ne peut pas etre vide."
}
$BaseUrl = $BaseUrl.TrimEnd("/")
$parsedUri = $null
if (-not [System.Uri]::TryCreate($BaseUrl, [System.UriKind]::Absolute, [ref]$parsedUri)) {
    throw "URI invalide : $BaseUrl"
}

$wildflyOk = Test-NetConnection -ComputerName $parsedUri.Host -Port $parsedUri.Port -InformationLevel Quiet
$graylogOk = Test-NetConnection -ComputerName "127.0.0.1" -Port 9000 -InformationLevel Quiet
Write-Host "Connectivite -> WildFly ($($parsedUri.Host):$($parsedUri.Port)): $wildflyOk | Tunnel Graylog (127.0.0.1:9000): $graylogOk"
if (-not $wildflyOk) {
    throw "WildFly inaccessible sur $($parsedUri.Host):$($parsedUri.Port)."
}
if (-not $graylogOk) {
    throw "Tunnel Graylog inaccessible sur 127.0.0.1:9000."
}

# 2. Authentification JWT (sans jamais afficher mot de passe ni JWT)
$securePwd = Read-Host "Mot de passe pour '$Username'" -AsSecureString
if ($null -eq $securePwd -or $securePwd.Length -eq 0) {
    throw "Le mot de passe est obligatoire."
}

$bstr = [Runtime.InteropServices.Marshal]::SecureStringToGlobalAllocUnicode($securePwd)
try {
    $loginPayload = @{
        nomUtilisateur = $Username
        motDePasse     = [Runtime.InteropServices.Marshal]::PtrToStringUni($bstr)
    }
    $loginJsonBody = $loginPayload | ConvertTo-Json -Compress
    $loginPayload.motDePasse = $null
    $loginPayload = $null
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeGlobalAllocUnicode($bstr)
}

$loginBytes = [System.Text.Encoding]::UTF8.GetBytes($loginJsonBody)
$loginJsonBody = $null

try {
    $loginResp = Invoke-WebRequest -Uri "$BaseUrl/auth/login" -Method Post `
        -ContentType "application/json; charset=utf-8" -Body $loginBytes -UseBasicParsing
} catch [System.Net.WebException] {
    $httpResp = $_.Exception.Response
    if ($null -ne $httpResp) {
        $statusCode = [int]$httpResp.StatusCode
        $reader = New-Object System.IO.StreamReader($httpResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $errBody = $reader.ReadToEnd()
        $reader.Dispose()
        throw "Echec authentification POST /auth/login (HTTP $statusCode) : $errBody"
    }
    throw "Echec de connexion vers $BaseUrl/auth/login : $($_.Exception.Message)"
} finally {
    if ($null -ne $loginBytes) {
        [Array]::Clear($loginBytes, 0, $loginBytes.Length)
    }
}

Write-Host "POST /auth/login -> HTTP $($loginResp.StatusCode)"
$loginJson = $loginResp.Content | ConvertFrom-Json
if ([string]::IsNullOrWhiteSpace($loginJson.token)) {
    throw "Aucun JWT retourne par /auth/login."
}
$headers = @{ Authorization = "Bearer $($loginJson.token)" }
$loginJson = $null

# Verification du JWT via /auth/me
$meResp = Invoke-WebRequest -Uri "$BaseUrl/auth/me" -Method Get -Headers $headers -UseBasicParsing
$meJson = $meResp.Content | ConvertFrom-Json
Write-Host "GET /auth/me -> HTTP $($meResp.StatusCode) (utilisateur=$($meJson.nomUtilisateur), actif=$($meJson.actif))"

# 3. Verification systeme et regle
$systemesResp = Invoke-WebRequest -Uri "$BaseUrl/systemes" -Method Get -Headers $headers -UseBasicParsing
$systemes = @($systemesResp.Content | ConvertFrom-Json)
Write-Host "GET /systemes -> HTTP $($systemesResp.StatusCode) (count=$($systemes.Count))"

$reglesResp = Invoke-WebRequest -Uri "$BaseUrl/regles" -Method Get -Headers $headers -UseBasicParsing
$regles = @($reglesResp.Content | ConvertFrom-Json)
Write-Host "GET /regles -> HTTP $($reglesResp.StatusCode) (count=$($regles.Count))"

# 4. Verification de l'evenement dans Graylog via SecureWatch
$encodedQuery = [System.Uri]::EscapeDataString($Query)
$logsResp = Invoke-WebRequest -Uri "$BaseUrl/logs/evenements?requete=$encodedQuery" -Method Get -Headers $headers -UseBasicParsing
$logsPage = $logsResp.Content | ConvertFrom-Json
$nbLogs = @($logsPage.messages).Count
Write-Host "GET /logs/evenements?requete=$Query -> HTTP $($logsResp.StatusCode) (messages=$nbLogs, totalResults=$($logsPage.totalResults))"

# 5. Declenchement de l'analyse (passe 1)
$analyse1Resp = Invoke-WebRequest -Uri "$BaseUrl/analyses/lancer" -Method Post -Headers $headers -UseBasicParsing
$analyse1 = $analyse1Resp.Content | ConvertFrom-Json
Write-Host "POST /analyses/lancer (passe 1) -> HTTP $($analyse1Resp.StatusCode) : logs=$($analyse1.logsAnalyses), regles=$($analyse1.reglesDeclenchees), alertes=$($analyse1.alertesGenerees), incidents=$($analyse1.incidentsCrees)"

# 6. Verification alertes et incidents
$alertesResp = Invoke-WebRequest -Uri "$BaseUrl/alertes" -Method Get -Headers $headers -UseBasicParsing
$alertes = @($alertesResp.Content | ConvertFrom-Json)
$incidentsResp = Invoke-WebRequest -Uri "$BaseUrl/incidents" -Method Get -Headers $headers -UseBasicParsing
$incidents = @($incidentsResp.Content | ConvertFrom-Json)
Write-Host "GET /alertes -> HTTP $($alertesResp.StatusCode) (count=$($alertes.Count))"
Write-Host "GET /incidents -> HTTP $($incidentsResp.StatusCode) (count=$($incidents.Count))"

if ($alertes.Count -gt 0) {
    $derniereAlerte = $alertes[0]
    Write-Host "Derniere alerte : id=$($derniereAlerte.id), severite=$($derniereAlerte.severite), systeme=$($derniereAlerte.systemeNom), incidentId=$($derniereAlerte.incidentId)"
}
if ($incidents.Count -gt 0) {
    $dernierIncident = $incidents[0]
    Write-Host "Dernier incident : id=$($dernierIncident.id), ref=$($dernierIncident.reference), statut=$($dernierIncident.statut), priorite=$($dernierIncident.priorite)"
}

# 7. Verification de la deduplication (passe 2)
$analyse2Resp = Invoke-WebRequest -Uri "$BaseUrl/analyses/lancer" -Method Post -Headers $headers -UseBasicParsing
$analyse2 = $analyse2Resp.Content | ConvertFrom-Json
Write-Host "POST /analyses/lancer (passe 2 deduplication) -> HTTP $($analyse2Resp.StatusCode) : logs=$($analyse2.logsAnalyses), regles=$($analyse2.reglesDeclenchees), alertes=$($analyse2.alertesGenerees), incidents=$($analyse2.incidentsCrees)"
