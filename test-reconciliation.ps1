$ErrorActionPreference = "Stop"
$base = "http://localhost:8080"
$db   = "paylink-wallet-billing-db-1"
$script:Failures = 0

function Psql([string]$sql) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $out = ($sql.Trim() + "`n") | & docker exec -i $db psql -U paylink -d paylink -v ON_ERROR_STOP=1 -q -t -A 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prev
    }
    if ($code -ne 0) { throw "psql failed: $sql`n$($out -join ' | ')" }
    return (($out | Out-String).Trim())
}

function Show-Sql([string]$sql) {
    ($sql.Trim() + "`n") | & docker exec -i $db psql -U paylink -d paylink -v ON_ERROR_STOP=1
}

function PostJson([string]$uri, $body, $headers = @{}) {
    return Invoke-RestMethod -Method Post -Uri $uri -ContentType "application/json" `
        -Body ($body | ConvertTo-Json -Depth 10) -Headers $headers
}

function Assert-True([bool]$cond, [string]$msg) {
    if ($cond) {
        Write-Host "    [PASS] $msg" -ForegroundColor Green
    } else {
        Write-Host "    [FAIL] $msg" -ForegroundColor Red
        $script:Failures++
    }
}

function Print-Wallet([string]$walletId, [string]$label) {
    $b = Invoke-RestMethod "$base/api/wallets/$walletId/balance"
    Write-Host ("    {0} => available={1} held={2}" -f $label, $b.available, $b.held) -ForegroundColor Yellow
    return $b
}

function Wait-Reconciled([long]$fileId, [int]$timeoutSeconds = 15) {
    $deadline = (Get-Date).AddSeconds($timeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $r = Invoke-RestMethod "$base/api/reconciliation/settlement-files/$fileId/report"
            return $r
        } catch {
            $code = $null
            try { $code = $_.Exception.Response.StatusCode.value__ } catch {}
            if ($code -eq 409) {
                Start-Sleep -Milliseconds 500
                continue
            }
            throw
        }
    }
    throw "Settlement file $fileId was not reconciled within $timeoutSeconds seconds (check RabbitMQ / listener)"
}

Write-Host "============ RECONCILIATION E2E TEST ============" -ForegroundColor Magenta

# ------------------------------------------------------------------
# 0. Health + dates + ElectroCo service
# ------------------------------------------------------------------
Write-Host "`n[0] Health, Cairo dates, ElectroCo biller/service ids" -ForegroundColor Cyan
$h = Invoke-RestMethod "$base/api/health"
Assert-True ($h.status -eq "UP") "GET /api/health -> UP"

$todayCairo   = Psql "SELECT (CURRENT_TIMESTAMP AT TIME ZONE 'Africa/Cairo')::date;"
$yesterdayCairo = Psql "SELECT ((CURRENT_TIMESTAMP AT TIME ZONE 'Africa/Cairo')::date - 1);"
Write-Host "    todayCairo=$todayCairo  yesterdayCairo=$yesterdayCairo"

$billerId = Psql "SELECT id FROM biller WHERE code='ELECTROCO' LIMIT 1;"
$serviceId = Psql "SELECT bs.id FROM biller_service bs JOIN biller b ON b.id=bs.biller_id WHERE b.code='ELECTROCO' AND bs.service_type='ELECTRICITY' LIMIT 1;"
Assert-True ($billerId -match '^\d+$') "ElectroCo biller exists (id=$billerId)"
Assert-True ($serviceId -match '^\d+$') "ElectroCo Electricity service exists (id=$serviceId)"

# Reset ElectroCo mock
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/reset" | Out-Null

# ------------------------------------------------------------------
# 1. Customer + funded wallet
# ------------------------------------------------------------------
Write-Host "`n[1] Create customer and fund wallet" -ForegroundColor Cyan
$rand = Get-Random -Minimum 10000000 -Maximum 99999999
$cust = PostJson "$base/api/accounts/customers" @{
    name = "Recon Tester"; phone = "010$rand"; email = "recon$rand@example.com"
    password = "S3cret-pass"; shopName = $null
} @{}
$accId = $cust.id
$walId = $cust.walletId
PostJson "$base/api/wallets/$walId/top-ups" @{
    amount = 5000.00; source = "CARD"; cardNumber = "4111111111111111"; agentId = $null
} @{ "X-Actor" = "tester" } | Out-Null
$b0 = Print-Wallet $walId "Initial wallet"
Assert-True ([decimal]$b0.available -eq [decimal]5000.00) "Wallet funded with 5000.00"

function Pay-ElectroCo([string]$key) {
    $inq = PostJson "$base/api/inquiries" @{
        accountId = $accId; billerServiceId = [long]$serviceId
        inputs = @{ meterNumber = "M-1001" }; amount = $null
    } @{ "X-Actor" = "tester" }
    return PostJson "$base/api/payments" @{
        accountId = $accId; agentId = $null; inquiryReference = $inq.inquiryReference
    } @{ "X-Idempotency-Key" = $key; "X-Actor" = "tester" }
}

# ------------------------------------------------------------------
# 2. Create payments
# ------------------------------------------------------------------
Write-Host "`n[2] Create payments (matched, refused/refunded, unknown-paid, unknown-closed, missing-in-settlement)" -ForegroundColor Cyan
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/reset" | Out-Null

# 2.1 Completed -> will be matched in today's file
$pMatched = Pay-ElectroCo ("rec-ok-" + [guid]::NewGuid())
Write-Host "    pMatched: status=$($pMatched.status) ref=$($pMatched.reference) billerRef=$($pMatched.billerReference)"
Assert-True ($pMatched.status -eq "COMPLETED") "pMatched is COMPLETED"

# 2.2 Completed but NOT listed in settlement -> MISSING_IN_SETTLEMENT
$pMissing = Pay-ElectroCo ("rec-missing-" + [guid]::NewGuid())
Write-Host "    pMissing: status=$($pMissing.status) ref=$($pMissing.reference) billerRef=$($pMissing.billerReference)"
Assert-True ($pMissing.status -eq "COMPLETED") "pMissing is COMPLETED"

# 2.3 Refused -> REFUNDED, but listed as PAID in settlement -> Hard Case 7
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/fault" `
    -ContentType "application/json" `
    -Body '{"mode":"refuse","errorCode":"ERR_AMOUNT_EXCEEDS_BILL","count":1,"target":"pay"}' | Out-Null
$pRefused = Pay-ElectroCo ("rec-refused-" + [guid]::NewGuid())
Write-Host "    pRefused: status=$($pRefused.status) ref=$($pRefused.reference) billerRef=$($pRefused.billerReference)"
Assert-True ($pRefused.status -eq "REFUNDED") "pRefused is REFUNDED (Hard Case 7 setup)"

# 2.4 UNKNOWN that will be listed as PAID in today's file -> resolves to COMPLETED
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/reset" | Out-Null
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/fault" `
    -ContentType "application/json" `
    -Body '{"mode":"delay","delayMs":12000,"count":1,"target":"pay"}' | Out-Null
Write-Host "    Creating pUnknownPaid (takes ~10s timeout)..."
$pUnknownPaid = Pay-ElectroCo ("rec-unk-paid-" + [guid]::NewGuid())
Write-Host "    pUnknownPaid: status=$($pUnknownPaid.status) ref=$($pUnknownPaid.reference) billerRef=$($pUnknownPaid.billerReference)"
Assert-True ($pUnknownPaid.status -eq "UNKNOWN") "pUnknownPaid is UNKNOWN"

# 2.5 UNKNOWN backdated to yesterday, absent from yesterday's file -> resolves to REFUNDED
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/reset" | Out-Null
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/fault" `
    -ContentType "application/json" `
    -Body '{"mode":"delay","delayMs":12000,"count":1,"target":"pay"}' | Out-Null
Write-Host "    Creating pUnknownClosed (takes ~10s timeout)..."
$pUnknownClosed = Pay-ElectroCo ("rec-unk-closed-" + [guid]::NewGuid())
Write-Host "    pUnknownClosed: status=$($pUnknownClosed.status) ref=$($pUnknownClosed.reference) billerRef=$($pUnknownClosed.billerReference)"
Assert-True ($pUnknownClosed.status -eq "UNKNOWN") "pUnknownClosed is UNKNOWN"
Invoke-RestMethod -Method Post -Uri "$base/mock/electroco/__control/reset" | Out-Null

# Backdate pUnknownClosed so it belongs to yesterday's Cairo business date
Psql "UPDATE payment SET created_at = created_at - INTERVAL '1 day' WHERE id = '$($pUnknownClosed.id)';" | Out-Null
Write-Host "    Backdated pUnknownClosed created_at by -1 day"

# ------------------------------------------------------------------
# 3. Yesterday's closed file (empty) -> resolves pUnknownClosed to REFUNDED
# ------------------------------------------------------------------
Write-Host "`n[3] Ingest yesterday's closed settlement file (empty) -> UNKNOWN absent resolves to REFUNDED" -ForegroundColor Cyan
$yesterdayFileName = "electroco-$yesterdayCairo.csv"
$yesterdayFile = PostJson "$base/api/reconciliation/settlement-files" @{
    billerId = [long]$billerId
    businessDate = $yesterdayCairo
    fileName = $yesterdayFileName
    content = "billerReference,amount,status"
} @{}
Write-Host "    yesterday fileId=$($yesterdayFile.id) records=$($yesterdayFile.recordCount)"

$yReport = Wait-Reconciled $yesterdayFile.id 15
Write-Host "    yesterday report: total=$($yReport.totalRecords) matched=$($yReport.matchedCount) differences=$($yReport.differences.Count)"

$pClosedAfter = Invoke-RestMethod "$base/api/payments/$($pUnknownClosed.id)"
Write-Host "    pUnknownClosed after reconciliation: status=$($pClosedAfter.status)"
Assert-True ($pClosedAfter.status -eq "REFUNDED") "UNKNOWN absent from closed file -> REFUNDED"

# ------------------------------------------------------------------
# 4. Today's settlement file (matched + hard case 7 + unknown paid + duplicate line + missing ref)
# ------------------------------------------------------------------
Write-Host "`n[4] Ingest today's settlement file via API (broker reconciles it)" -ForegroundColor Cyan

$csv = @(
    "billerReference,amount,status",
    "$($pMatched.billerReference),350.00,PAID",
    "$($pRefused.billerReference),350.00,PAID",
    "$($pUnknownPaid.billerReference),350.00,PAID",
    "$($pUnknownPaid.billerReference),350.00,PAID",
    "MISSING-REF-999,100.00,PAID"
) -join "`n"

$todayFileName = "electroco-$todayCairo.csv"
$todayFile = PostJson "$base/api/reconciliation/settlement-files" @{
    billerId = [long]$billerId
    businessDate = $todayCairo
    fileName = $todayFileName
    content = $csv
} @{}
Write-Host "    today fileId=$($todayFile.id) records=$($todayFile.recordCount)"
Assert-True ($todayFile.recordCount -eq 5) "Settlement file parsed 5 records"

# Wait for RabbitMQ listener to reconcile (do NOT call /process manually; proves broker works)
$report = Wait-Reconciled $todayFile.id 15
Write-Host "`n    Today's ReconciliationReport:" -ForegroundColor Yellow
$report | ConvertTo-Json -Depth 6 | Write-Host

Assert-True ($report.matchedCount -eq 2) "matchedCount = 2 (pMatched + pUnknownPaid resolved)"

$diffTypes = @($report.differences | ForEach-Object { $_.differenceType })
Write-Host ("    differenceTypes: " + ($diffTypes -join ", "))

Assert-True ($diffTypes -contains "SETTLEMENT_CONTRADICTS_FAILED") "Hard Case 7: SETTLEMENT_CONTRADICTS_FAILED flagged"
Assert-True ($diffTypes -contains "DUPLICATE_SETTLEMENT_LINE") "DUPLICATE_SETTLEMENT_LINE flagged"
Assert-True ($diffTypes -contains "MISSING_IN_PAYLINK") "MISSING_IN_PAYLINK flagged"
Assert-True ($diffTypes -contains "MISSING_IN_SETTLEMENT") "MISSING_IN_SETTLEMENT flagged"
Assert-True ($report.differences.Count -eq 4) "Total differences = 4"

# Check payment states after today's file
$pUnknownPaidAfter = Invoke-RestMethod "$base/api/payments/$($pUnknownPaid.id)"
$pRefusedAfter = Invoke-RestMethod "$base/api/payments/$($pRefused.id)"
Write-Host "    pUnknownPaid after:  status=$($pUnknownPaidAfter.status)"
Write-Host "    pRefused after:      status=$($pRefusedAfter.status)"

Assert-True ($pUnknownPaidAfter.status -eq "COMPLETED") "UNKNOWN listed as PAID + same amount -> COMPLETED"
Assert-True ($pRefusedAfter.status -eq "REFUNDED") "Hard Case 7: REFUNDED payment stays REFUNDED (no money moved)"

# ------------------------------------------------------------------
# 5. Duplicate file ingestion -> 409 SETTLEMENT_FILE_ALREADY_RECEIVED
# ------------------------------------------------------------------
Write-Host "`n[5] Duplicate settlement file ingestion -> 409" -ForegroundColor Cyan
$dupOk = $false
$dupCode = $null
$dupBody = ""
try {
    PostJson "$base/api/reconciliation/settlement-files" @{
        billerId = [long]$billerId
        businessDate = $todayCairo
        fileName = $todayFileName
        content = $csv
    } @{} | Out-Null
} catch {
    $dupCode = $_.Exception.Response.StatusCode.value__
    try {
        $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
        $dupBody = $reader.ReadToEnd()
    } catch {}
    if ($dupCode -eq 409 -and $dupBody -like "*SETTLEMENT_FILE_ALREADY_RECEIVED*") {
        $dupOk = $true
    }
}
Write-Host "    HTTP $dupCode : $dupBody"
Assert-True $dupOk "Duplicate (billerId, businessDate, fileName) rejected with 409 SETTLEMENT_FILE_ALREADY_RECEIVED"

# ------------------------------------------------------------------
# 6. Support review of a difference
# ------------------------------------------------------------------
Write-Host "`n[6] Support reviews one OPEN difference" -ForegroundColor Cyan
$openDiffs = Invoke-RestMethod "$base/api/reconciliation/differences?status=OPEN"
$firstDiff = @($openDiffs)[0]
Assert-True ($firstDiff -ne $null) "At least one OPEN difference exists"

$reviewed = PostJson "$base/api/reconciliation/differences/$($firstDiff.id)/review" @{
    decision = "REVIEWED"
    staffUserId = 1
    reason = "Verified with biller statement"
} @{ "X-Actor" = "support1" }
Write-Host "    reviewed difference id=$($reviewed.id) status=$($reviewed.reviewStatus)"
Assert-True ($reviewed.reviewStatus -eq "REVIEWED") "Difference marked REVIEWED"

# ------------------------------------------------------------------
# 7. DB checks
# ------------------------------------------------------------------
Write-Host "`n[7] Database checks" -ForegroundColor Cyan

$file1Reconciled = Psql "SELECT reconciled_at IS NOT NULL FROM settlement_file WHERE id=$($todayFile.id);"
$file2Reconciled = Psql "SELECT reconciled_at IS NOT NULL FROM settlement_file WHERE id=$($yesterdayFile.id);"
Assert-True ($file1Reconciled -eq "t") "Today's settlement_file.reconciled_at is set"
Assert-True ($file2Reconciled -eq "t") "Yesterday's settlement_file.reconciled_at is set"

$auditReconcile = [int](Psql "SELECT COUNT(*) FROM audit_log WHERE action='RECONCILE_SETTLEMENT_FILE' AND entity_type='settlement_file' AND entity_id='$($todayFile.id)';")
Assert-True ($auditReconcile -ge 1) "audit_log has RECONCILE_SETTLEMENT_FILE for today's file"

$auditReview = [int](Psql "SELECT COUNT(*) FROM audit_log WHERE action='RECONCILIATION_DIFFERENCE_REVIEWED' AND entity_id='$($firstDiff.id)';")
Assert-True ($auditReview -ge 1) "audit_log has RECONCILIATION_DIFFERENCE_REVIEWED for reviewed difference"

$diffDbCount = [int](Psql "SELECT COUNT(*) FROM reconciliation_difference WHERE settlement_file_id=$($todayFile.id);")
Assert-True ($diffDbCount -eq 4) "reconciliation_difference table has 4 rows for today's file"

Write-Host "`n    settlement_file:" -ForegroundColor Yellow
Show-Sql "SELECT id, biller_id, business_date, file_name, received_at IS NOT NULL AS has_received, reconciled_at IS NOT NULL AS is_reconciled FROM settlement_file ORDER BY id DESC LIMIT 5;"

Write-Host "`n    reconciliation_difference:" -ForegroundColor Yellow
Show-Sql "SELECT d.id, d.settlement_file_id, d.payment_id, d.difference_type, d.review_status, d.reviewed_by FROM reconciliation_difference d ORDER BY d.id DESC LIMIT 10;"

Write-Host "`n    audit_log (reconciliation):" -ForegroundColor Yellow
Show-Sql "SELECT actor_type, actor_id, action, entity_type, entity_id FROM audit_log WHERE action LIKE 'RECONCIL%' OR action='RECONCILE_SETTLEMENT_FILE' ORDER BY id DESC LIMIT 10;"

Write-Host "`n    RabbitMQ topology check:" -ForegroundColor Yellow
$queues = (& docker compose -f F:\PayLink-Wallet-Billing\docker-compose.yml exec -T broker rabbitmqctl list_queues name 2>$null) -join "`n"
Assert-True ($queues -like "*reconciliation.settlement-file*") "RabbitMQ queue reconciliation.settlement-file exists"
# ------------------------------------------------------------------
# Summary
# ------------------------------------------------------------------
Write-Host "`n================ SUMMARY ================" -ForegroundColor Magenta
if ($script:Failures -eq 0) {
    Write-Host "ALL RECONCILIATION CHECKS PASSED" -ForegroundColor Green
    exit 0
} else {
    Write-Host "$($script:Failures) CHECK(S) FAILED" -ForegroundColor Red
    exit 1
}