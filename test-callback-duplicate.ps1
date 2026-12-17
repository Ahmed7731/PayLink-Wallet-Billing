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
    if ($code -ne 0) {
        throw "psql failed ($code) for: $sql`nOutput: $($out -join ' | ')"
    }
    return (($out | Out-String).Trim())
}

function Show-Sql([string]$sql) {
    ($sql.Trim() + "`n") | & docker exec -i $db psql -U paylink -d paylink -v ON_ERROR_STOP=1
}

function PostJson([string]$uri, $body, $headers = @{}) {
    return Invoke-RestMethod -Method Post -Uri $uri -ContentType "application/json" `
        -Body ($body | ConvertTo-Json -Depth 10) -Headers $headers
}

function Assert-True([bool]$condition, [string]$message) {
    if ($condition) {
        Write-Host "    [PASS] $message" -ForegroundColor Green
    } else {
        Write-Host "    [FAIL] $message" -ForegroundColor Red
        $script:Failures++
    }
}

function Print-Wallet([string]$walletId, [string]$label) {
    $b = Invoke-RestMethod "$base/api/wallets/$walletId/balance"
    Write-Host ("    {0} => available={1}  held={2}" -f $label, $b.available, $b.held) -ForegroundColor Yellow
    return $b
}

function Ledger-CountForPayment([string]$paymentId) {
    return [int](Psql "SELECT COUNT(*) FROM ledger_entry WHERE payment_id='$paymentId';")
}

Write-Host "======== TOPUPNET CALLBACK DUPLICATE TEST ========" -ForegroundColor Magenta

# ------------------------------------------------------------
# 0. Health
# ------------------------------------------------------------
Write-Host "`n[0] Health" -ForegroundColor Cyan
$h = Invoke-RestMethod "$base/api/health"
Assert-True ($h.status -eq "UP") "GET /api/health -> UP"

# ------------------------------------------------------------
# 1. Ensure TopUpNet/Mobile service + phoneNumber field
# ------------------------------------------------------------
Write-Host "`n[1] TopUpNet/Mobile service and phoneNumber field" -ForegroundColor Cyan
$topupSvcId = Psql "SELECT bs.id FROM biller_service bs JOIN biller b ON b.id=bs.biller_id WHERE b.code='TOPUPNET' AND bs.service_type='MOBILE' LIMIT 1;"
Assert-True ($topupSvcId -and $topupSvcId -match '^\d+$') "TopUpNet/MOBILE service exists (id=$topupSvcId)"

$phoneFieldCount = [int](Psql "SELECT COUNT(*) FROM biller_service_field WHERE biller_service_id=$topupSvcId AND field_name='phoneNumber';")
Assert-True ($phoneFieldCount -ge 1) "biller_service_field has phoneNumber for TopUpNet/MOBILE"

if (-not $topupSvcId -or $phoneFieldCount -lt 1) {
    throw "TopUpNet/MOBILE service or phoneNumber field missing. Check V8 migration was applied."
}

# ------------------------------------------------------------
# 2. Customer + funded wallet
# ------------------------------------------------------------
Write-Host "`n[2] Create customer and fund wallet" -ForegroundColor Cyan
$rand = Get-Random -Minimum 10000000 -Maximum 99999999
$cust = PostJson "$base/api/accounts/customers" @{
    name = "Callback Tester"; phone = "010$rand"; email = "cb$rand@example.com"
    password = "S3cret-pass"; shopName = $null
} @{}
$accId = $cust.id
$walId = $cust.walletId
PostJson "$base/api/wallets/$walId/top-ups" @{
    amount = 1000.00; source = "CARD"; cardNumber = "4111111111111111"; agentId = $null
} @{ "X-Actor" = "tester" } | Out-Null
$b0 = Print-Wallet $walId "Initial wallet"
Assert-True ([decimal]$b0.available -eq [decimal]1000.00 -and [decimal]$b0.held -eq [decimal]0.00) "Wallet funded 1000.00, held 0.00"

# ------------------------------------------------------------
# 3. Manual flow: mock callback = none -> payment UNKNOWN
# ------------------------------------------------------------
Write-Host "`n[3] Manual callback flow (mock callback = none)" -ForegroundColor Cyan
Invoke-RestMethod -Method Post -Uri "$base/mock/topupnet/__control/reset" | Out-Null
PostJson "$base/mock/topupnet/__control/fault" @{
    mode = "normal"; callback = "none"; callbackDelayMs = 0; count = 1
} @{} | Out-Null

$inq = PostJson "$base/api/inquiries" @{
    accountId = $accId; billerServiceId = [long]$topupSvcId
    inputs = @{ phoneNumber = "01000000001" }; amount = 100.00
} @{ "X-Actor" = "tester" }
Assert-True ([decimal]$inq.billAmount -eq [decimal]100.00) "Inquiry bill 100.00"
Assert-True ([decimal]$inq.feeAmount -eq [decimal]1.50) "Inquiry fee 1.50"
Assert-True ([decimal]$inq.totalAmount -eq [decimal]101.50) "Inquiry total 101.50"
$idemKey = "cb-dup-" + [guid]::NewGuid()
$pay = PostJson "$base/api/payments" @{
    accountId = $accId; agentId = $null; inquiryReference = $inq.inquiryReference
} @{ "X-Idempotency-Key" = $idemKey; "X-Actor" = "tester" }

$payId = $pay.id
$payRef = $pay.reference
$billerRef = $pay.billerReference
Write-Host "    paymentId=$payId reference=$payRef billerReference=$billerRef status=$($pay.status)"
Assert-True ($pay.status -eq "UNKNOWN") "Payment is UNKNOWN after accepted top-up (no callback yet)"
Assert-True ($billerRef -like "TU-*") "TopUpNet billerReference starts with TU-"

$bBefore = Print-Wallet $walId "Before manual callback"
Assert-True ([decimal]$bBefore.available -eq [decimal]898.50 -and [decimal]$bBefore.held -eq [decimal]101.50) "Wallet after accepted: available 898.50, held 101.50"

$ledgerBefore = Ledger-CountForPayment $payId
Assert-True ($ledgerBefore -eq 2) "Ledger entries before callback = 2 (HOLD pair)"

# ------------------------------------------------------------
# 4. Valid callback #1 -> APPLIED, COMPLETED
# ------------------------------------------------------------
Write-Host "`n[4] Valid callback #1 -> APPLIED" -ForegroundColor Cyan
$eventId = "EVT-DUP-TEST-" + [guid]::NewGuid().ToString("N")
$cbBody = @{
    eventId = $eventId
    topupReference = $billerRef
    paymentReference = $payRef
    status = "success"
}
$r1 = PostJson "$base/api/billers/topupnet/callback" $cbBody @{ "X-Mock-Secret" = "dev-secret" }
$r1 | ConvertTo-Json -Compress | Write-Host
Assert-True ($r1.ok -eq $true) "Callback #1 ok=true"
Assert-True ($r1.status -eq "APPLIED") "Callback #1 status=APPLIED"

$payAfter1 = Invoke-RestMethod "$base/api/payments/$payId"
Assert-True ($payAfter1.status -eq "COMPLETED") "Payment becomes COMPLETED after callback #1"

$bAfter1 = Print-Wallet $walId "After callback #1"
Assert-True ([decimal]$bAfter1.available -eq [decimal]898.50 -and [decimal]$bAfter1.held -eq [decimal]0.00) "Wallet after callback #1: available 898.50, held 0.00"

$ledgerAfter1 = Ledger-CountForPayment $payId
Assert-True ($ledgerAfter1 -eq 4) "Ledger entries after callback #1 = 4 (HOLDx2, CHARGE, FEE_INCOME)"

$eventCount1 = [int](Psql "SELECT COUNT(*) FROM biller_callback_event WHERE event_id='$eventId';")
Assert-True ($eventCount1 -eq 1) "biller_callback_event has exactly 1 row for eventId"

# ------------------------------------------------------------
# 5. Duplicate callback #2 -> IGNORED_DUPLICATE + logged
# ------------------------------------------------------------
Write-Host "`n[5] Duplicate callback #2 with same eventId -> IGNORED_DUPLICATE" -ForegroundColor Cyan
$r2 = PostJson "$base/api/billers/topupnet/callback" $cbBody @{ "X-Mock-Secret" = "dev-secret" }
$r2 | ConvertTo-Json -Compress | Write-Host
Assert-True ($r2.ok -eq $true) "Callback #2 ok=true"
Assert-True ($r2.status -eq "IGNORED_DUPLICATE") "Callback #2 status=IGNORED_DUPLICATE"

$payAfter2 = Invoke-RestMethod "$base/api/payments/$payId"
Assert-True ($payAfter2.status -eq "COMPLETED") "Payment still COMPLETED after duplicate"

$bAfter2 = Print-Wallet $walId "After duplicate callback"
Assert-True ([decimal]$bAfter2.available -eq [decimal]$bAfter1.available -and [decimal]$bAfter2.held -eq [decimal]$bAfter1.held) "Wallet unchanged after duplicate"

$ledgerAfter2 = Ledger-CountForPayment $payId
Assert-True ($ledgerAfter2 -eq $ledgerAfter1) "Ledger entries unchanged after duplicate ($ledgerAfter2 = $ledgerAfter1)"

$eventCount2 = [int](Psql "SELECT COUNT(*) FROM biller_callback_event WHERE event_id='$eventId';")
Assert-True ($eventCount2 -eq 1) "biller_callback_event still has 1 row for eventId (no duplicate row)"

$auditCount = [int](Psql "SELECT COUNT(*) FROM audit_log WHERE action='CALLBACK_IGNORED_DUPLICATE' AND entity_id='$eventId';")
Assert-True ($auditCount -ge 1) "audit_log contains CALLBACK_IGNORED_DUPLICATE for eventId"

Write-Host "`n    audit_log rows for this duplicate:" -ForegroundColor Yellow
Show-Sql "SELECT actor_type, actor_id, action, entity_type, entity_id, reason FROM audit_log WHERE action='CALLBACK_IGNORED_DUPLICATE' AND entity_id='$eventId' ORDER BY id DESC LIMIT 3;"

# ------------------------------------------------------------
# 6. Mock-driven duplicate callback mode end-to-end
# ------------------------------------------------------------
Write-Host "`n[6] Mock-driven duplicate callback mode end-to-end" -ForegroundColor Cyan
Invoke-RestMethod -Method Post -Uri "$base/mock/topupnet/__control/reset" | Out-Null
PostJson "$base/mock/topupnet/__control/fault" @{
    mode = "normal"; callback = "duplicate"; callbackDelayMs = 300; count = 1
} @{} | Out-Null

$inq2 = PostJson "$base/api/inquiries" @{
    accountId = $accId; billerServiceId = [long]$topupSvcId
    inputs = @{ phoneNumber = "01000000002" }; amount = 100.00
} @{ "X-Actor" = "tester" }

$idemKey2 = "cb-dup-mock-" + [guid]::NewGuid()
$pay2 = PostJson "$base/api/payments" @{
    accountId = $accId; agentId = $null; inquiryReference = $inq2.inquiryReference
} @{ "X-Idempotency-Key" = $idemKey2; "X-Actor" = "tester" }

Write-Host "    waiting 2.5s for mock duplicate callbacks..."
Start-Sleep -Milliseconds 2500

$pay2After = Invoke-RestMethod "$base/api/payments/$($pay2.id)"
Write-Host "    mock duplicate payment status=$($pay2After.status) billerRef=$($pay2After.billerReference)"
Assert-True ($pay2After.status -eq "COMPLETED") "Mock duplicate mode: payment COMPLETED"

$autoEventCount = [int](Psql "SELECT COUNT(*) FROM biller_callback_event WHERE biller_reference='$($pay2After.billerReference)';")
Assert-True ($autoEventCount -eq 1) "Mock duplicate mode: exactly 1 biller_callback_event row for biller reference"

$autoAuditCount = [int](Psql "SELECT COUNT(*) FROM audit_log WHERE action='CALLBACK_IGNORED_DUPLICATE' AND reason LIKE '%$($pay2After.billerReference)%';")
Assert-True ($autoAuditCount -ge 1) "Mock duplicate mode: CALLBACK_IGNORED_DUPLICATE logged for biller reference"

$bAfterMockDup = Print-Wallet $walId "After mock duplicate test"
Assert-True ([decimal]$bAfterMockDup.held -eq [decimal]0.00) "Wallet held 0.00 after mock duplicate test"

# ------------------------------------------------------------
# 7. Bad secret -> 409
# ------------------------------------------------------------
Write-Host "`n[7] Bad X-Mock-Secret -> 409" -ForegroundColor Cyan
$badSecretOk = $false
try {
    PostJson "$base/api/billers/topupnet/callback" $cbBody @{ "X-Mock-Secret" = "wrong-secret" } | Out-Null
} catch {
    $code = $_.Exception.Response.StatusCode.value__
    if ($code -eq 409) { $badSecretOk = $true }
}
Assert-True $badSecretOk "Bad X-Mock-Secret returned HTTP 409"

# ------------------------------------------------------------
# Summary
# ------------------------------------------------------------
Write-Host "`n================ SUMMARY ================" -ForegroundColor Magenta
if ($script:Failures -eq 0) {
    Write-Host "ALL CHECKS PASSED" -ForegroundColor Green
    exit 0
} else {
    Write-Host "$($script:Failures) CHECK(S) FAILED" -ForegroundColor Red
    exit 1
}