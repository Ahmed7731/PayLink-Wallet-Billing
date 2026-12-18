"""Phase 2 checks for the fresh, disposable local Compose stack. Uses only Python's stdlib."""
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from decimal import Decimal
import json
from pathlib import Path
import secrets
import subprocess
from threading import Barrier
from time import monotonic, sleep
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from uuid import UUID, uuid4
from zoneinfo import ZoneInfo

BASE = "http://127.0.0.1:8080"
ROOT = Path(__file__).resolve().parents[1]


def call(path, body=None, key=None):
    data = None if body is None else json.dumps(body).encode()
    headers = {"Content-Type": "application/json"}
    if key:
        headers["X-Idempotency-Key"] = key
    with urlopen(Request(BASE + path, data=data, headers=headers), timeout=30) as response:
        return json.load(response, parse_float=Decimal)


def check(condition, message):
    if not condition:
        raise AssertionError(message)


def poll(read, accepts, description, seconds=20):
    deadline = monotonic() + seconds
    while monotonic() < deadline:
        try:
            value = read()
        except HTTPError as error:
            if error.code != 409 or json.load(error).get("error") != "SETTLEMENT_NOT_RECONCILED":
                raise
        else:
            if accepts(value):
                return value
        sleep(0.25)
    raise AssertionError(f"Timed out waiting for {description}")


def notify_rows(payment_id):
    payment_id = UUID(payment_id)
    return subprocess.check_output([
        "docker", "compose", "exec", "-T", "db", "sh", "-c",
        'exec psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1 -At -c "$1"',
        "psql", "SELECT channel || '|' || status || '|' || rendered_message FROM notification "
        f"WHERE payment_id = '{payment_id}' ORDER BY channel"
    ], cwd=ROOT, text=True).splitlines()


def fund(amount):
    suffix = uuid4().hex[:10]
    customer = call("/api/accounts/customers", {
        "name": "Phase Two Smoke", "phone": f"010{secrets.randbelow(10**8):08d}",
        "email": f"smoke-{suffix}@example.com", "password": secrets.token_urlsafe(18)
    })
    call(f"/api/wallets/{customer['walletId']}/top-ups", {
        "amount": str(amount), "source": "CARD", "cardNumber": "4111111111111111"
    }, str(uuid4()))
    return customer


def inquiry(customer, biller, fields, amount=None):
    return call("/api/inquiries", {"accountId": customer["id"],
                                  "billerServiceId": biller["services"][0]["id"],
                                  "inputs": fields, "amount": amount})


def pay(customer, quote, key=None):
    return call("/api/payments", {"accountId": customer["id"],
                                  "inquiryReference": quote["inquiryReference"]}, key or str(uuid4()))


def balance(customer):
    return call(f"/api/wallets/{customer['walletId']}/balance")


def run():
    spec = call("/v3/api-docs")
    methods = {"get", "post", "put", "patch", "delete", "head", "options"}
    count = sum(len(methods.intersection(item)) for path, item in spec["paths"].items()
                if path.startswith("/api/"))
    check(count >= 20, f"Only {count} documented /api operations")
    print(f"OpenAPI: {count} documented /api operations", flush=True)
    billers = {biller["code"]: biller for biller in call("/api/billers")}
    electro = billers["ELECTROCO"]
    aqua = billers["AQUACO"]
    topup = billers["TOPUPNET"]
    for mock in ("electroco", "aquaco", "topupnet"):
        call(f"/mock/{mock}/__control/reset", {})

    # Two real HTTP requests compete for one wallet backed by PostgreSQL.
    customer = fund(Decimal("352.50"))
    quotes = [inquiry(customer, electro, {"meterNumber": "M-1001"}) for _ in range(2)]
    start = Barrier(2, timeout=10)

    def compete(quote):
        key = str(uuid4())
        start.wait()
        return pay(customer, quote, key), quote, key

    with ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(compete, quotes))
    check(sorted(p["status"] for p, _, _ in results) == ["COMPLETED", "REJECTED"],
          f"Unexpected competing results: {results}")
    completed, quote, key = next(row for row in results if row[0]["status"] == "COMPLETED")
    check(pay(customer, quote, key)["id"] == completed["id"], "Replay returned a new payment")
    wallet = balance(customer)
    check(wallet["available"] == 0 and wallet["held"] == 0, "Wrong balance after the two requests and replay")
    poll(lambda: notify_rows(completed["id"]), lambda rows: len(rows) == 2 and
         all("|SENT|" in row for row in rows), "two completed-payment notifications")
    print("ElectroCo v2, payment replay, concurrent wallet and completion notifications: passed", flush=True)

    customer = fund(Decimal("500.00"))
    quote = inquiry(customer, aqua, {"AccountNumber": "W-2001"})
    call("/mock/aquaco/__control/fault", {"mode": "refuse", "target": "pay", "count": 1,
                                          "errorCode": "ERR_AMOUNT_EXCEEDS_BILL"})
    refused = pay(customer, quote)
    check(refused["status"] == "REFUNDED" and refused["failureReason"], "Refusal did not refund the hold")
    wallet = balance(customer)
    check(wallet["available"] == 500 and wallet["held"] == 0, "AquaCo refusal left a hold or lost money")
    poll(lambda: notify_rows(refused["id"]), lambda rows: len(rows) == 2 and
         any(row.startswith("SMS|SENT|") and refused["failureReason"] in row for row in rows),
         "AquaCo failure SMS with its reason")
    print("AquaCo refusal and failure SMS: passed", flush=True)

    customer = fund(Decimal("200.00"))
    quote = inquiry(customer, topup, {"phoneNumber": "01000000001"}, amount=100)
    pending = pay(customer, quote)
    poll(lambda: call(f"/api/payments/{pending['id']}"), lambda p: p["status"] == "COMPLETED",
         "TopUpNet callback to complete the payment")
    print("TopUpNet callback: passed", flush=True)

    report_date = datetime.now(ZoneInfo("Africa/Cairo")).date().isoformat()
    file = call("/api/reconciliation/settlement-files", {"billerId": electro["id"],
                "businessDate": report_date, "fileName": "smoke.csv",
                "content": f"billerReference,amount,status\n{completed['billerReference']},350.00,PAID\n"})
    poll(lambda: call(f"/api/reconciliation/settlement-files/{file['id']}/report"),
         lambda report: report["matchedCount"] == 1, "broker-driven reconciliation")
    print("Settlement report without manual processing: passed", flush=True)


if __name__ == "__main__":
    run()
