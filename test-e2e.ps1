param(
    [switch]$WaitRetry
)

$ErrorActionPreference = "Stop"
$base = "http://localhost:8080"
$db   = "paylink-wallet-billing-db-1"

# ------------------------------------------------------------------
# Helpers
# ------------------------------------------------------------------

function Psql([string]$sql) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $out = ($sql.Trim() + "`n") | & docker exec -i $db psql -U paylink -d paylink -v ON_ERROR_STOP=1 -q -t -A 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prev
    }
    if ($code -ne 0) {
        throw "psql failed ($code) for: $sql`nOutput: $($out -join ' | ')"
    }
    return (($out | Out-String).Trim())
}

function Show-Sql([string]$sql) {
    ($sql.Trim() + "`n") | & docker exec -i $db psql -U paylink -d paylink -v ON_ERROR_STOP=1
}

function Timed {
    param([string]$Label, [scriptblock]$Block)
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    try {
        $out = & $Block
        $sw.Stop()
        Write-Host ("    [OK]   {0,-58} {1,6} ms" -f $Label, $sw.ElapsedMilliseconds) -ForegroundColor Green
        return $out
    } catch {
        $sw.Stop()
        $status = $null
        $body = ""
        try {
            $status = $_.Exception.Response.StatusCode.value__
            $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
            $body = $reader.ReadToEnd()
        } catch {}
        Write-Host ("    [FAIL] {0,-58} {1,6} ms -> HTTP {2}: {3}" -f $Label, $sw.ElapsedMilliseconds, $status, $body) -ForegroundColor Red
        throw
    }
}

function PostJson([string]$uri, $body, $headers = @{}) {
    return Invoke-RestMethod -Method Post -Uri $uri -ContentType "application/json" `
        -Body ($body | ConvertTo-Json -Depth 10) -Headers $headers
}

function Reset-Mock([string]$mock) {
    Invoke-RestMethod -Method Post -Uri "$base/mock/$mock/__control/reset" | Out-Null
}

function Set-MockFault([string]$mock, $payload) {
    Invoke-RestMethod -Method Post -Uri "$base/mock/$mock/__control/fault" `
        -ContentType "application/json" -Body ($payload | ConvertTo-Json) | Out-Null
}

function Ensure-BillerService {
    param(
        [string]$Code, [string]$Name, [string]$Protocol,
        [string]$SvcName, [string]$SvcType,
        [string]$FieldName, [string]$FieldLabel,
        [string]$Strategy, [decimal]$FixedFee = 0, [decimal]$PercentRate = 0, [decimal]$MinFee = 0
    )

    $billerId = Psql "SELECT id FROM biller WHERE code='$Code' LIMIT 1;"
    if (-not $billerId) {
        $billerId = Psql "INSERT INTO biller (code,name,protocol_type,active) VALUES ('$Code','$Name','$Protocol',true) RETURNING id;"
        Write-Host "    Created biller $Code id=$billerId"
    }

    $svcId = Psql "SELECT bs.id FROM biller_service bs WHERE bs.biller_id=$billerId AND bs.service_type='$SvcType' LIMIT 1;"
    if (-not $svcId) {
        $svcId = Psql "INSERT INTO biller_service (biller_id,name,service_type,min_amount,max_amount,active) VALUES ($billerId,'$SvcName','$SvcType',5.00,10000.00,true) RETURNING id;"
        Write-Host "    Created service $SvcName id=$svcId"
    }

    Psql "INSERT INTO biller_service_field (biller_service_id,field_name,label,format,required) VALUES ($svcId,'$FieldName','$FieldLabel','.*',true) ON CONFLICT (biller_service_id, field_name) DO NOTHING;" | Out-Null

    $ruleCount = [int](Psql "SELECT COUNT(*) FROM fee_rule WHERE biller_service_id=$svcId;")
    if ($ruleCount -eq 0) {
        if ($Strategy -eq "FIXED") {
            Psql "INSERT INTO fee_rule (biller_service_id,strategy_type,fixed_fee) VALUES ($svcId,'FIXED',$FixedFee) ON CONFLICT (biller_service_id) DO NOTHING;" | Out-Null
        } else {
            Psql "INSERT INTO fee_rule (biller_service_id,strategy_type,percent_rate,min_fee) VALUES ($svcId,'PERCENTAGE',$PercentRate,$MinFee) ON CONFLICT (biller_service_id) DO NOTHING;" | Out-Null
        }
    }
    return [long]$svcId
}

function New-CustomerWithWallet([string]$name, [decimal]$topupAmount) {
    $rand = Get-Random -Minimum 10000000 -Maximum 99999999
    $phone = "010$rand"
    $cust = Timed "POST /api/accounts/customers ($name)" {
        PostJson "$base/api/accounts/customers" @{
            name = $name; phone = $phone; email = "$($name.Replace(' ','.').ToLower())@example.com"
            password = "S3cret-pass"; shopName = $null
        } @{}
    }
    $walletId = $cust.walletId
    Timed "POST /api/wallets/{id}/top-ups ($topupAmount EGP CARD)" {
        PostJson "$base/api/wallets/$walletId/top-ups" @{
            amount = $topupAmount; source = "CARD"; cardNumber = "4111111111111111"; agentId = $null
        } @{ "X-Actor" = "sara" }
    } | Out-Null
    return $cust
}

function Print-Wallet([string]$walletId, [string]$label) {
    $b = Invoke-RestMethod "$base/api/wallets/$walletId/balance"
    Write-Host ("    {0} => available={1}  held={2}" -f $label, $b.available, $b.held) -ForegroundColor Yellow
}

function Print-Payment([string]$paymentId, [string]$label) {
    $p = Invoke-RestMethod "$base/api/payments/$paymentId"
    Write-Host ("    {0} => status={1}  reference={2}  billerRef={3}" -f $label, $p.status, $p.reference, $p.billerReference) -ForegroundColor Yellow
    return $p
}

Write-Host "==================== PAYLINK E2E ====================" -ForegroundColor Magenta

# STEP 1
Write-Host "`n[STEP 1] Health, reset mocks, ensure 3 services in DB" -ForegroundColor Cyan
$h = Timed "GET /api/health" { Invoke-RestMethod "$base/api/health" }
Write-Host "    health=$($h.status)"

foreach ($m in "electroco","aquaco","topupnet") { Reset-Mock $m }

$electroSvcId = Ensure-BillerService "ELECTROCO" "ElectroCo" "REST_JSON" "Electricity" "ELECTRICITY" `
    "meterNumber" "Meter number" "FIXED" -FixedFee 2.50
$aqualSvcId   = Ensure-BillerService "AQUACO"    "AquaCo"    "SOAP_XML"  "Water"       "WATER"       `
    "AccountNumber" "Account number" "FIXED" -FixedFee 2.50
$topupSvcId   = Ensure-BillerService "TOPUPNET"  "TopUpNet"  "REST_JSON" "Mobile"      "MOBILE"      `
    "phoneNumber" "Phone number" "PERCENTAGE" -PercentRate 0.0150 -MinFee 1.00

Write-Host "    serviceIds: Electro=$electroSvcId  Aqua=$aqualSvcId  TopUp=$topupSvcId"

# STEP 2
Write-Host "`n[STEP 2] Create 3 customers with funded wallets" -ForegroundColor Cyan
$custA = New-CustomerWithWallet "Sara Electro" 2000.00
$custB = New-CustomerWithWallet "Mona Aqua"    1000.00
$custC = New-CustomerWithWallet "Ali TopUp"    1000.00

$accA = $custA.id; $walA = $custA.walletId
$accB = $custB.id; $walB = $custB.walletId
$accC = $custC.id; $walC = $custC.walletId
Print-Wallet $walA "Customer A (ElectroCo)"
Print-Wallet $walB "Customer B (AquaCo)"
Print-Wallet $walC "Customer C (TopUpNet)"

# STEP 3 ElectroCo
Write-Host "`n[STEP 3] ElectroCo (JSON, fast)" -ForegroundColor Cyan
Reset-Mock "electroco"

Write-Host "`n  3.1 Normal ElectroCo payment" -ForegroundColor Cyan
$inqE1 = Timed "POST /api/inquiries (ElectroCo M-1001)" {
    PostJson "$base/api/inquiries" @{
        accountId = $accA; billerServiceId = $electroSvcId
        inputs = @{ meterNumber = "M-1001" }; amount = $null
    } @{ "X-Actor" = "sara" }
}
$keyE1 = "electro-normal-" + [guid]::NewGuid()
$payE1 = Timed "POST /api/payments (ElectroCo normal)" {
    PostJson "$base/api/payments" @{
        accountId = $accA; agentId = $null; inquiryReference = $inqE1.inquiryReference
    } @{ "X-Idempotency-Key" = $keyE1; "X-Actor" = "sara" }
}
Print-Payment $payE1.id "ElectroCo normal" | Out-Null

Write-Host "`n  3.2 Idempotency replay" -ForegroundColor Cyan
$payE1Again = Timed "POST /api/payments (same key replay)" {
    PostJson "$base/api/payments" @{
        accountId = $accA; agentId = $null; inquiryReference = $inqE1.inquiryReference
    } @{ "X-Idempotency-Key" = $keyE1; "X-Actor" = "sara" }
}
if ($payE1Again.id -ne $payE1.id) { throw "Idempotency replay returned a different payment id" }
Write-Host "    Replay returned same payment id=$($payE1Again.id)" -ForegroundColor Green

Write-Host "`n  3.3 Hard Case 2: 12s delay on /pay -> timeout -> UNKNOWN" -ForegroundColor Cyan
$inqE2 = Timed "POST /api/inquiries (ElectroCo M-1001 timeout)" {
    PostJson "$base/api/inquiries" @{
        accountId = $accA; billerServiceId = $electroSvcId
        inputs = @{ meterNumber = "M-1001" }; amount = $null
    } @{ "X-Actor" = "sara" }
}
Set-MockFault "electroco" @{ mode = "delay"; delayMs = 12000; count = 1; target = "pay" }
$keyE2 = "electro-timeout-" + [guid]::NewGuid()
$unknownE = Timed "POST /api/payments (ElectroCo delay -> timeout)" {
    PostJson "$base/api/payments" @{
        accountId = $accA; agentId = $null; inquiryReference = $inqE2.inquiryReference
    } @{ "X-Idempotency-Key" = $keyE2; "X-Actor" = "sara" }
}
Print-Payment $unknownE.id "ElectroCo timeout" | Out-Null
Print-Wallet $walA "After timeout (hold retained)"

$trE = Invoke-RestMethod "$base/api/payments/$($unknownE.id)/transitions"
Write-Host ("    transitions: " + (($trE | ForEach-Object { $_.toStatus }) -join " -> ")) -ForegroundColor Yellow

Write-Host "`n  3.4 Resolve UNKNOWN via manual status query" -ForegroundColor Cyan
Reset-Mock "electroco"
$resolvedE = Timed "POST /api/payments/{id}/status-queries" {
    Invoke-RestMethod -Method Post -Uri "$base/api/payments/$($unknownE.id)/status-queries" `
        -Headers @{ "X-Actor" = "support1" }
}
Print-Payment $resolvedE.id "After status query" | Out-Null
Print-Wallet $walA "After status query"

if ($WaitRetry) {
    Write-Host "`n  3.5 [WaitRetry] Scheduled 1-min retry test (~65s)" -ForegroundColor Cyan
    Reset-Mock "electroco"
    $inqE3 = Timed "POST /api/inquiries (ElectroCo for scheduled retry)" {
        PostJson "$base/api/inquiries" @{
            accountId = $accA; billerServiceId = $electroSvcId
            inputs = @{ meterNumber = "M-1001" }; amount = $null
        } @{ "X-Actor" = "sara" }
    }
    Set-MockFault "electroco" @{ mode = "delay"; delayMs = 12000; count = 1; target = "pay" }
    $keyE3 = "electro-retry-" + [guid]::NewGuid()
    $unknownE3 = Timed "POST /api/payments (ElectroCo timeout for retry)" {
        PostJson "$base/api/payments" @{
            accountId = $accA; agentId = $null; inquiryReference = $inqE3.inquiryReference
        } @{ "X-Idempotency-Key" = $keyE3; "X-Actor" = "sara" }
    }
    Write-Host "    Waiting 65s for +1min StatusQueryRetry..." -ForegroundColor DarkYellow
    Start-Sleep -Seconds 65
    Print-Payment $unknownE3.id "After +1min retry" | Out-Null
    Show-Sql "SELECT payment_id, attempt_number, scheduled_at, executed_at, result FROM status_query_retry WHERE payment_id='$($unknownE3.id)' ORDER BY attempt_number;"
}

# STEP 4 AquaCo
Write-Host "`n[STEP 4] AquaCo (XML, ~2s inquiry, ~3s pay)" -ForegroundColor Cyan
Reset-Mock "aquaco"

Write-Host "`n  4.1 Normal AquaCo payment" -ForegroundColor Cyan
$inqA1 = Timed "POST /api/inquiries (AquaCo XML W-2001, ~2s)" {
    PostJson "$base/api/inquiries" @{
        accountId = $accB; billerServiceId = $aqualSvcId
        inputs = @{ AccountNumber = "W-2001" }; amount = $null
    } @{ "X-Actor" = "mona" }
}
$keyA1 = "aqua-normal-" + [guid]::NewGuid()
$payA1 = Timed "POST /api/payments (AquaCo XML ~5s)" {
    PostJson "$base/api/payments" @{
        accountId = $accB; agentId = $null; inquiryReference = $inqA1.inquiryReference
    } @{ "X-Idempotency-Key" = $keyA1; "X-Actor" = "mona" }
}
Print-Payment $payA1.id "AquaCo normal" | Out-Null
Print-Wallet $walB "After AquaCo normal"

Write-Host "`n  4.2 Hard Case 3: AquaCo refusal on pay -> FAILED -> REFUNDED" -ForegroundColor Cyan
Reset-Mock "aquaco"
$inqA2 = Timed "POST /api/inquiries (AquaCo XML)" {
    PostJson "$base/api/inquiries" @{
        accountId = $accB; billerServiceId = $aqualSvcId
        inputs = @{ AccountNumber = "W-2001" }; amount = $null
    } @{ "X-Actor" = "mona" }
}
Set-MockFault "aquaco" @{ mode = "refuse"; errorCode = "ERR_AMOUNT_EXCEEDS_BILL"; count = 1; target = "pay" }
$keyA2 = "aqua-refuse-" + [guid]::NewGuid()
$refusedA = Timed "POST /api/payments (AquaCo refusal ~5s)" {
    PostJson "$base/api/payments" @{
        accountId = $accB; agentId = $null; inquiryReference = $inqA2.inquiryReference
    } @{ "X-Idempotency-Key" = $keyA2; "X-Actor" = "mona" }
}
Print-Payment $refusedA.id "AquaCo refusal" | Out-Null
Print-Wallet $walB "After AquaCo refusal (hold released)"
$trA = Invoke-RestMethod "$base/api/payments/$($refusedA.id)/transitions"
Write-Host ("    transitions: " + (($trA | ForEach-Object { $_.toStatus }) -join " -> ")) -ForegroundColor Yellow

# STEP 5 TopUpNet
Write-Host "`n[STEP 5] TopUpNet (async JSON + callbacks)" -ForegroundColor Cyan
Reset-Mock "topupnet"

Write-Host "`n  5.1 Normal TopUpNet async callback" -ForegroundColor Cyan
$inqT1 = Timed "POST /api/inquiries (TopUpNet 100.00)" {
    PostJson "$base/api/inquiries" @{
        accountId = $accC; billerServiceId = $topupSvcId
        inputs = @{ phoneNumber = "01000000001" }; amount = 100.00
    } @{ "X-Actor" = "ali" }
}
$keyT1 = "topup-normal-" + [guid]::NewGuid()
$payT1 = Timed "POST /api/payments (TopUpNet accepted -> UNKNOWN)" {
    PostJson "$base/api/payments" @{
        accountId = $accC; agentId = $null; inquiryReference = $inqT1.inquiryReference
    } @{ "X-Idempotency-Key" = $keyT1; "X-Actor" = "ali" }
}
Print-Payment $payT1.id "TopUpNet immediately after pay" | Out-Null
Start-Sleep -Seconds 2
Print-Payment $payT1.id "TopUpNet after callback" | Out-Null
Print-Wallet $walC "After callback"

Write-Host "`n  5.2 Hard Case 6: duplicate callback ignored" -ForegroundColor Cyan
Reset-Mock "topupnet"
Set-MockFault "topupnet" @{ mode = "normal"; callback = "duplicate"; callbackDelayMs = 500; count = 1 }
$inqT2 = Timed "POST /api/inquiries (TopUpNet 100.00 duplicate)" {
    PostJson "$base/api/inquiries" @{
        accountId = $accC; billerServiceId = $topupSvcId
        inputs = @{ phoneNumber = "01000000002" }; amount = 100.00
    } @{ "X-Actor" = "ali" }
}
$keyT2 = "topup-dup-" + [guid]::NewGuid()
$payT2 = Timed "POST /api/payments (TopUpNet duplicate callbacks)" {
    PostJson "$base/api/payments" @{
        accountId = $accC; agentId = $null; inquiryReference = $inqT2.inquiryReference
    } @{ "X-Idempotency-Key" = $keyT2; "X-Actor" = "ali" }
}
Start-Sleep -Seconds 3
Print-Payment $payT2.id "TopUpNet after duplicate callbacks" | Out-Null
Print-Wallet $walC "After duplicate callback test"

Write-Host "`n  5.3 Failed callback -> FAILED -> REFUNDED" -ForegroundColor Cyan
Reset-Mock "topupnet"
Set-MockFault "topupnet" @{ mode = "normal"; callback = "failed"; callbackDelayMs = 500; count = 1 }
$inqT3 = Timed "POST /api/inquiries (TopUpNet 100.00 failed callback)" {
    PostJson "$base/api/inquiries" @{
        accountId = $accC; billerServiceId = $topupSvcId
        inputs = @{ phoneNumber = "01000000003" }; amount = 100.00
    } @{ "X-Actor" = "ali" }
}
$keyT3 = "topup-fail-" + [guid]::NewGuid()
$payT3 = Timed "POST /api/payments (TopUpNet failed callback)" {
    PostJson "$base/api/payments" @{
        accountId = $accC; agentId = $null; inquiryReference = $inqT3.inquiryReference
    } @{ "X-Idempotency-Key" = $keyT3; "X-Actor" = "ali" }
}
Start-Sleep -Seconds 2
Print-Payment $payT3.id "TopUpNet after failed callback" | Out-Null
Print-Wallet $walC "After failed callback (hold released)"

Write-Host "`n  5.4 Callback with bad X-Mock-Secret -> expected 409" -ForegroundColor Cyan
try {
    Invoke-RestMethod -Method Post -Uri "$base/api/billers/topupnet/callback" `
        -ContentType "application/json" `
        -Headers @{ "X-Mock-Secret" = "wrong-secret" } `
        -Body '{"eventId":"EVT-BAD-1","topupReference":"TU-0000","paymentReference":"PL-0000","status":"success"}' | Out-Null
    Write-Host "    [FAIL] Expected 409 but succeeded" -ForegroundColor Red
} catch {
    $code = $_.Exception.Response.StatusCode.value__
    if ($code -eq 409) { Write-Host "    [OK]   Got 409 INVALID_CALLBACK_SECRET" -ForegroundColor Green }
    else { Write-Host "    [FAIL] Got HTTP $code instead of 409" -ForegroundColor Red }
}

# STEP 6 Final verification
Write-Host "`n[STEP 6] Final verification" -ForegroundColor Cyan
Print-Wallet $walA "Final A (ElectroCo)"
Print-Wallet $walB "Final B (AquaCo)"
Print-Wallet $walC "Final C (TopUpNet)"

Write-Host "`n  Payments:" -ForegroundColor Yellow
Show-Sql "SELECT reference, status, bill_amount, fee_amount, total_amount, biller_reference FROM payment ORDER BY created_at DESC LIMIT 12;"

Write-Host "`n  biller_callback_event:" -ForegroundColor Yellow
Show-Sql "SELECT event_id, biller_reference, outcome, status, payment_id FROM biller_callback_event ORDER BY id DESC LIMIT 12;"

Write-Host "`n  status_query_retry:" -ForegroundColor Yellow
Show-Sql "SELECT payment_id, attempt_number, scheduled_at, executed_at, result FROM status_query_retry ORDER BY id DESC LIMIT 12;"

Write-Host "`n  Last 20 ledger entries:" -ForegroundColor Yellow
Show-Sql "SELECT entry_type, bucket, amount, payment_id, reason FROM ledger_entry ORDER BY id DESC LIMIT 20;"

Write-Host "`n==================== E2E COMPLETE ====================" -ForegroundColor Magenta