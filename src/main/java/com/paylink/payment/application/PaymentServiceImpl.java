package com.paylink.payment.application;

import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.AccountType;
import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.EntryType;
import com.paylink.accounts.api.HoldView;
import com.paylink.accounts.api.InsufficientFundsException;
import com.paylink.accounts.api.WalletService;
import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fees.api.CommissionCredit;
import com.paylink.fees.api.FeeQuote;
import com.paylink.fees.api.FeeService;
import com.paylink.fraud.api.FraudCheckService;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;
import com.paylink.payment.api.BillerAnswer;
import com.paylink.payment.api.BillerCallbackCommand;
import com.paylink.payment.api.BillerGateway;
import com.paylink.payment.api.BillerOutcome;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryAnswer;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentTransitionView;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.api.RefundRequestView;
import com.paylink.payment.api.RefundStatus;
import com.paylink.payment.domain.BillInquiry;
import com.paylink.payment.domain.IdempotencyRecord;
import com.paylink.payment.domain.Payment;
import com.paylink.payment.domain.PaymentTransition;
import com.paylink.payment.domain.RefundRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The payment flow of section 2.2 of the brief (FR-8 to FR-14, FR-17, FR-27).
 *
 * One payment, step by step:
 * <ol>
 *   <li>the inquiry is read and the bill is asked again at the biller, so a changed bill is refused (FR-9)</li>
 *   <li>the fee is quoted again from the current rules</li>
 *   <li>the payment row is saved as Initiated, together with its idempotency key (FR-10)</li>
 *   <li>the fraud checks and the hold run in one locked step (FR-12, FR-18)</li>
 *   <li>the payment becomes SentToBiller and only then is the biller called, outside any database transaction</li>
 *   <li>the answer is applied: Completed, Failed and then Refunded, or Unknown with the money still held</li>
 * </ol>
 *
 * It has no Spring code, so the whole flow can be tested on in-memory storage.
 */
public class PaymentServiceImpl implements PaymentService {

    /** The actor written in the ledger and the audit log for the money of a payment. */
    public static final String ACTOR = "payment-service";

    private static final int MAX_KEY_LENGTH = 100;

    private final PaymentStore store;
    private final BillerCatalogService catalog;
    private final FeeService fees;
    private final WalletService wallets;
    private final AccountService accounts;
    private final FraudCheckService fraud;
    private final BillerGateway billers;
    private final PaymentEventPublisher events;
    private final AuditRecorder audit;
    private final ConfigProvider config;
    private final Clock clock;

    public PaymentServiceImpl(PaymentStore store, BillerCatalogService catalog, FeeService fees, WalletService wallets,
                              AccountService accounts, FraudCheckService fraud, BillerGateway billers,
                              PaymentEventPublisher events, AuditRecorder audit, ConfigProvider config,
                              Clock clock) {
        this.store = store;
        this.catalog = catalog;
        this.fees = fees;
        this.wallets = wallets;
        this.accounts = accounts;
        this.fraud = fraud;
        this.billers = billers;
        this.events = events;
        this.audit = audit;
        this.config = config;
        this.clock = clock;
    }

    @Override
    public InquiryView inquire(InquiryCommand command) {
        if (command.accountId() == null) {
            throw ApiException.badRequest("ACCOUNT_REQUIRED", "The account is required");
        }
        accounts.getAccount(command.accountId());
        BillerServiceView service = catalog.requireActiveService(command.billerServiceId());
        String inputValues = catalog.validateInputs(service.id(), command.inputs());
        Money requested = command.amount() == null ? Money.ZERO : command.amount();
        if (requested.isNegative()) {
            throw ApiException.badRequest("INVALID_AMOUNT", "The amount cannot be negative");
        }
        InquiryAnswer answer = billers.inquire(service, inputValues, requested);
        if (!answer.found()) {
            throw ApiException.unprocessable("BILLER_INQUIRY_FAILED",
                    answer.reason() == null ? "The biller could not find this bill" : answer.reason());
        }
        Money bill = answer.billAmount();
        requireInsideRange(service, bill);
        FeeQuote quote = fees.quote(service.billerId(), service.id(), service.serviceType(), bill);
        Instant now = clock.instant();
        Instant expiresAt = now.plus(Duration.ofMinutes(config.getInt("inquiry.validity_minutes")));
        BillInquiry inquiry = store.insertInquiry(new BillInquiry(0, newInquiryReference(), command.accountId(),
                service.id(), inputValues, bill, quote.feeAmount(), quote.totalAmount(), now, expiresAt));
        audit.record("API", actor(command.actor()), "CREATE_INQUIRY", "bill_inquiry", String.valueOf(inquiry.id()),
                "Inquiry of " + bill + " at " + service.billerCode() + " " + service.name());
        return toView(inquiry);
    }

    @Override
    public InquiryView getInquiry(String inquiryReference) {
        return toView(store.findInquiryByReference(inquiryReference).orElseThrow(
                () -> ApiException.notFound("INQUIRY_NOT_FOUND", "Inquiry " + inquiryReference + " does not exist")));
    }

    @Override
    public PaymentView pay(InitiatePaymentCommand command) {
        String key = command.idempotencyKey();
        if (key == null || key.isBlank()) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_REQUIRED",
                    "Send an idempotency key, so a repeated request does not pay twice");
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_TOO_LONG",
                    "The idempotency key can have at most " + MAX_KEY_LENGTH + " characters");
        }
        AccountView account = accounts.getAccount(command.accountId());
        if (account.walletId() == null) {
            throw ApiException.conflict("ACCOUNT_HAS_NO_WALLET", "The account " + account.id() + " has no wallet");
        }
        if (command.agentId() != null) {
            requireAgent(command.agentId());
        }
        BillInquiry inquiry = store.findInquiryByReference(command.inquiryReference()).orElseThrow(
                () -> ApiException.notFound("INQUIRY_NOT_FOUND",
                        "Inquiry " + command.inquiryReference() + " does not exist"));
        if (!inquiry.accountId().equals(account.id())) {
            throw ApiException.conflict("INQUIRY_NOT_YOURS", "This inquiry belongs to another account");
        }
        BillerServiceView service = catalog.requireActiveService(inquiry.billerServiceId());
        Instant now = clock.instant();
        if (now.isAfter(inquiry.expiresAt())) {
            throw ApiException.conflict("INQUIRY_EXPIRED", "The inquiry expired, run the inquiry again");
        }
        requireSameQuoteAtBiller(service, inquiry);
        FeeQuote quote = fees.quote(service.billerId(), service.id(), service.serviceType(), inquiry.billAmount());
        if (!quote.feeAmount().equals(inquiry.feeAmount())) {
            throw ApiException.conflict("QUOTE_CHANGED", "The service fee changed, run the inquiry again");
        }
        String fingerprint = fingerprint(account.id(), service.id(), inquiry, command.agentId());
        Optional<IdempotencyRecord> seen = store.findIdempotency(account.id(), key);
        if (seen.isPresent()) {
            return replay(seen.get(), fingerprint);
        }
        Payment payment = new Payment(UUID.randomUUID(), newPaymentReference(), account.id(), command.agentId(),
                service.id(), inquiry.id(), null, inquiry.billAmount(), quote.feeAmount(), quote.totalAmount(),
                PaymentStatus.INITIATED, null, now, now);
        if (!claim(payment, key, fingerprint)) {
            IdempotencyRecord winner = store.findIdempotency(account.id(), key).orElseThrow(
                    () -> ApiException.conflict("IDEMPOTENCY_CONFLICT",
                            "This idempotency key was used at the same moment by another request"));
            return replay(winner, fingerprint);
        }
        return toView(run(payment, service, account, inquiry));
    }

    @Override
    public PaymentView getPayment(UUID paymentId) {
        return toView(requirePayment(paymentId));
    }

    @Override
    public PaymentView getPaymentByReference(String reference) {
        return toView(store.findPaymentByReference(reference).orElseThrow(
                () -> ApiException.notFound("PAYMENT_NOT_FOUND", "Payment " + reference + " does not exist")));
    }

    @Override
    public List<PaymentView> listPaymentsOfAccount(UUID accountId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("INVALID_PAGE", "page must be 0 or more and size between 1 and 100");
        }
        return store.listPaymentsOfAccount(accountId, page, size).stream().map(PaymentServiceImpl::toView).toList();
    }

    @Override
    public List<PaymentTransitionView> history(UUID paymentId) {
        requirePayment(paymentId);
        return store.transitionsOf(paymentId).stream()
                .map(t -> new PaymentTransitionView(t.id(), t.paymentId(), t.fromStatus(), t.toStatus(), t.reason(),
                        t.createdAt()))
                .toList();
    }

    @Override
    public PaymentView queryStatus(UUID paymentId, String actor) {
        Payment payment = requirePayment(paymentId);
        if (payment.status() != PaymentStatus.UNKNOWN) {
            throw ApiException.conflict("PAYMENT_NOT_UNKNOWN",
                    "Only a payment in UNKNOWN is queried again, this one is " + payment.status());
        }
        BillerServiceView service = catalog.getService(payment.billerServiceId());
        String billerReference = payment.billerReference() == null ? payment.reference() : payment.billerReference();
        BillerAnswer answer = billers.query(service, billerReference);
        audit.record("API", actor(actor), "STATUS_QUERY", "payment", payment.id().toString(),
                "Status query with the reference " + billerReference);
        return toView(apply(payment, service, answer));
    }

    @Override
    public PaymentView applyCallback(BillerCallbackCommand command) {
        if (command.billerReference() == null || command.billerReference().isBlank()) {
            throw ApiException.badRequest("CALLBACK_REFERENCE_REQUIRED", "The biller reference is required");
        }
        BillerOutcome outcome = parseOutcome(command.outcome());
        Payment payment = store.findPaymentByBillerReference(command.billerReference()).orElseThrow(
                () -> ApiException.notFound("CALLBACK_NOT_MATCHED",
                        "No payment has the biller reference " + command.billerReference()));
        if (payment.status() != PaymentStatus.SENT_TO_BILLER && payment.status() != PaymentStatus.UNKNOWN) {
            audit.record("BILLER", "biller-callback", "CALLBACK_IGNORED", "payment", payment.id().toString(),
                    "A callback for a payment in " + payment.status() + " changes nothing");
            return toView(payment);
        }
        BillerServiceView service = catalog.getService(payment.billerServiceId());
        BillerAnswer answer = new BillerAnswer(outcome, command.billerReference(),
                command.reason() == null ? "The biller refused the payment" : command.reason());
        audit.record("BILLER", "biller-callback", "CALLBACK_" + outcome, "payment", payment.id().toString(),
                "Callback " + command.eventId() + " of the biller");
        return toView(apply(payment, service, answer));
    }

    @Override
    public RefundRequestView requestRefund(UUID paymentId, UUID requestedBy, String reason) {
        Payment payment = requirePayment(paymentId);
        if (requestedBy == null) {
            throw ApiException.badRequest("REQUESTER_REQUIRED", "Say which account asks for the refund");
        }
        accounts.getAccount(requestedBy);
        if (payment.status() != PaymentStatus.COMPLETED) {
            throw ApiException.conflict("REFUND_NOT_ALLOWED",
                    "Only a completed payment can be refunded, this one is " + payment.status());
        }
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("REASON_REQUIRED", "Say why the customer wants the money back");
        }
        if (store.findOpenRefundOf(paymentId).isPresent()) {
            throw ApiException.conflict("REFUND_ALREADY_REQUESTED",
                    "A refund request for this payment is already waiting for a decision");
        }
        Instant now = clock.instant();
        RefundRequest request = store.insertRefundRequest(new RefundRequest(0, paymentId, requestedBy,
                RefundStatus.PENDING, reason.trim(), null, now, null));
        audit.record("API", requestedBy.toString(), "REQUEST_REFUND", "refund_request", String.valueOf(request.id()),
                reason.trim());
        return toView(request);
    }

    @Override
    public RefundRequestView decideRefund(long requestId, boolean approve, Long staffUserId, String decisionReason,
                                          String actor) {
        RefundRequest request = store.findRefundRequest(requestId).orElseThrow(
                () -> ApiException.notFound("REFUND_NOT_FOUND", "Refund request " + requestId + " does not exist"));
        if (request.status() != RefundStatus.PENDING) {
            throw ApiException.conflict("REFUND_ALREADY_DECIDED",
                    "This refund request is already " + request.status());
        }
        Payment payment = requirePayment(request.paymentId());
        AccountView account = accounts.getAccount(payment.accountId());
        Instant now = clock.instant();
        String why = decisionReason == null || decisionReason.isBlank()
                ? (approve ? "Refund approved" : "Refund declined") : decisionReason.trim();
        RefundRequest decided = store.inTransaction(() -> {
            RefundRequest saved = store.updateRefundRequest(new RefundRequest(request.id(), request.paymentId(),
                    request.requestedBy(), approve ? RefundStatus.APPROVED : RefundStatus.DECLINED, request.reason(),
                    why, request.requestedAt(), now));
            if (approve) {
                wallets.credit(account.walletId(), payment.totalAmount(), EntryType.REFUND, payment.id(),
                        "Refund of payment " + payment.reference(), actor(actor));
            }
            audit.record("STAFF", actor(actor), approve ? "APPROVE_REFUND" : "DECLINE_REFUND", "refund_request",
                    String.valueOf(requestId), why);
            return saved;
        });
        return toView(decided);
    }

    @Override
    public List<RefundRequestView> listRefundRequests(RefundStatus status) {
        return store.listRefundRequests(status).stream().map(PaymentServiceImpl::toView).toList();
    }

    /** Saves the payment and its key in one transaction. False when another request already used the key. */
    private boolean claim(Payment payment, String key, String fingerprint) {
        try {
            return store.inTransaction(() -> {
                Payment saved = store.insertPayment(payment);
                store.insertTransition(new PaymentTransition(0, saved.id(), null, PaymentStatus.INITIATED,
                        "Payment created for " + payment.totalAmount(), payment.createdAt()));
                if (!store.insertIdempotencyIfAbsent(new IdempotencyRecord(0, payment.accountId(), saved.id(), key,
                        fingerprint))) {
                    throw new KeyTaken();
                }
                return true;
            });
        } catch (KeyTaken e) {
            return false;
        }
    }

    /** A repeated request returns the payment of the first one, without moving money (FR-10). */
    private PaymentView replay(IdempotencyRecord record, String fingerprint) {
        if (!record.requestFingerprint().equals(fingerprint)) {
            throw ApiException.conflict("IDEMPOTENCY_KEY_CONFLICT",
                    "This idempotency key was already used for a different payment");
        }
        Payment existing = store.findPayment(record.paymentId()).orElseThrow(
                () -> ApiException.notFound("PAYMENT_NOT_FOUND",
                        "The payment of this idempotency key no longer exists"));
        return toView(existing);
    }

    /** Checks the fraud rules and holds the money in one locked step (FR-12, FR-18). */
    private Payment run(Payment payment, BillerServiceView service, AccountView account, BillInquiry inquiry) {
        Reason reason = new Reason();
        UUID walletId = account.walletId();
        HoldView hold = wallets.runLocked(walletId, () -> {
            FraudResult fraudResult = fraud.check(new FraudContext(account.id(), payment.billAmount(), payment.id()));
            if (!fraudResult.passed()) {
                reason.set(fraudResult.reason());
                return null;
            }
            Money available = wallets.getBalance(walletId).available();
            if (available.isLessThan(payment.totalAmount())) {
                reason.set("Insufficient funds: the wallet does not cover " + payment.totalAmount());
                return null;
            }
            try {
                return wallets.reserve(walletId, payment.id(), payment.totalAmount(), ACTOR);
            } catch (InsufficientFundsException e) {
                reason.set("Insufficient funds: the wallet does not cover " + payment.totalAmount());
                return null;
            }
        });
        if (hold == null) {
            Payment rejected = transition(payment, PaymentStatus.REJECTED, reason.get());
            audit.record("PAYMENT", ACTOR, "REJECT_PAYMENT", "payment", payment.id().toString(), reason.get());
            return rejected;
        }
        transition(payment, PaymentStatus.FUNDS_HELD, "Funds held: " + payment.totalAmount());
        Payment sent = transition(payment, PaymentStatus.SENT_TO_BILLER,
                "Sent to " + service.billerCode() + " " + service.name());
        BillerAnswer answer;
        try {
            answer = billers.pay(service, sent.reference(), inquiry.inputValues(), sent.billAmount());
        } catch (RuntimeException e) {
            answer = new BillerAnswer(BillerOutcome.UNKNOWN, sent.reference(),
                    "The biller did not answer in time");
        }
        return apply(sent, service, answer);
    }

    private Payment apply(Payment payment, BillerServiceView service, BillerAnswer answer) {
        Payment current = saveBillerReference(payment, answer.billerReference());
        switch (answer.outcome()) {
            case CONFIRMED:
                return complete(current, service);
            case REFUSED:
                return fail(current, answer.reason());
            case UNKNOWN:
                return markUnknown(current);
            default:
                throw new IllegalStateException("Unknown biller outcome " + answer.outcome());
        }
    }

    /** The biller confirmed: the hold is captured, the fee and the commission are credited, the event is sent. */
    private Payment complete(Payment payment, BillerServiceView service) {
        Payment completed = store.inTransaction(() -> {
            Payment current = transition(payment, PaymentStatus.COMPLETED, "The biller confirmed the payment");
            wallets.capture(current.id(), ACTOR);
            CommissionCredit commission = fees.recordCommission(current.id(), current.agentId(),
                    current.feeAmount(), ACTOR);
            Money income = current.feeAmount().subtract(commission.amount());
            if (income.isPositive()) {
                wallets.credit(WalletService.FEE_INCOME_WALLET_ID, income, EntryType.FEE_INCOME, current.id(),
                        "Service fee", ACTOR);
            }
            if (commission.newRecord() && commission.amount().isPositive() && current.agentId() != null) {
                AccountView agent = accounts.getAccount(current.agentId());
                wallets.credit(agent.walletId(), commission.amount(), EntryType.COMMISSION, current.id(),
                        "Agent commission", ACTOR);
            }
            audit.record("PAYMENT", ACTOR, "COMPLETE_PAYMENT", "payment", current.id().toString(),
                    "The biller confirmed the payment");
            return current;
        });
        events.completed(completed, service.billerCode());
        return completed;
    }

    /** The biller refused: Failed, the whole hold is released, then Refunded (FR-12, hard case 3). */
    private Payment fail(Payment payment, String reason) {
        String why = reason == null || reason.isBlank() ? "The biller refused the payment" : reason;
        Payment failed = transition(payment, PaymentStatus.FAILED, why);
        events.failed(failed, why);
        Payment refunded = store.inTransaction(() -> {
            wallets.release(failed.id(), ACTOR, why);
            return transition(failed, PaymentStatus.REFUNDED, "The hold was released after the refusal");
        });
        events.refunded(refunded);
        return refunded;
    }

    /** Saves the reference of the biller once, so a callback or a status query can use it (decision D-08). */
    private Payment saveBillerReference(Payment payment, String billerReference) {
        if (billerReference == null || billerReference.isBlank()
                || billerReference.equals(payment.billerReference())) {
            return payment;
        }
        return store.updatePayment(payment.withBillerReference(billerReference, clock.instant()));
    }

    /** The biller said nothing: the money stays held until a callback or a status query says what happened. */
    private Payment markUnknown(Payment payment) {
        if (payment.status() == PaymentStatus.UNKNOWN) {
            return payment;
        }
        Payment unknown = transition(payment, PaymentStatus.UNKNOWN,
                "The biller did not answer within " + config.getInt("biller.timeout_seconds") + " seconds");
        events.unknown(unknown);
        return unknown;
    }

    /**
     * Changes the state of the payment. The row is read with a lock first, so a callback and a status query cannot
     * both move the same payment.
     */
    private Payment transition(Payment payment, PaymentStatus target, String reason) {
        return store.inTransaction(() -> {
            Payment current = store.lockPayment(payment.id()).orElseThrow(
                    () -> ApiException.notFound("PAYMENT_NOT_FOUND", "Payment " + payment.id() + " does not exist"));
            Payment next = current.transitionTo(target, reason, clock.instant());
            Payment saved = store.updatePayment(next);
            store.insertTransition(new PaymentTransition(0, saved.id(), current.status(), target, reason,
                    clock.instant()));
            return saved;
        });
    }

    /** The bill at the biller must still be the bill the customer saw (FR-9 scenario 3). */
    private void requireSameQuoteAtBiller(BillerServiceView service, BillInquiry inquiry) {
        InquiryAnswer fresh = billers.inquire(service, inquiry.inputValues(), requestedAmount(service, inquiry));
        if (!fresh.found() || !fresh.billAmount().equals(inquiry.billAmount())) {
            throw ApiException.conflict("QUOTE_CHANGED", "The bill changed, run the inquiry again");
        }
    }

    /**
     * The amount the biller needs to answer. A mobile top-up has no bill at the biller: the customer chooses the
     * amount (decision A-16). Every other service is asked for its own bill, so a changed bill is seen.
     */
    private static Money requestedAmount(BillerServiceView service, BillInquiry inquiry) {
        return service.serviceType() == ServiceType.MOBILE ? inquiry.billAmount() : Money.ZERO;
    }

    private void requireInsideRange(BillerServiceView service, Money bill) {
        if (bill == null || !bill.isPositive()) {
            throw ApiException.unprocessable("INVALID_BILL_AMOUNT", "The biller returned no amount");
        }
        if (bill.isLessThan(service.minAmount()) || bill.isGreaterThan(service.maxAmount())) {
            throw ApiException.unprocessable("AMOUNT_OUT_OF_RANGE",
                    "The bill of " + bill + " is outside " + service.minAmount() + " to " + service.maxAmount());
        }
    }

    private void requireAgent(UUID agentId) {
        AccountView agent = accounts.getAccount(agentId);
        if (agent.type() != AccountType.AGENT) {
            throw ApiException.badRequest("NOT_AN_AGENT", "The account " + agentId + " is not an agent");
        }
    }

    private Payment requirePayment(UUID paymentId) {
        return store.findPayment(paymentId).orElseThrow(
                () -> ApiException.notFound("PAYMENT_NOT_FOUND", "Payment " + paymentId + " does not exist"));
    }

    private static BillerOutcome parseOutcome(String outcome) {
        if (outcome == null) {
            throw ApiException.badRequest("INVALID_OUTCOME", "The outcome must be CONFIRMED or REFUSED");
        }
        String value = outcome.trim().toUpperCase();
        if (value.equals("CONFIRMED") || value.equals("SUCCESS")) {
            return BillerOutcome.CONFIRMED;
        }
        if (value.equals("REFUSED") || value.equals("FAILED")) {
            return BillerOutcome.REFUSED;
        }
        throw ApiException.badRequest("INVALID_OUTCOME", "The outcome must be CONFIRMED or REFUSED");
    }

    /**
     * A short hash of the details of the request. Two requests with the same key but another amount or another
     * service are refused instead of returning the first payment (decision D-08).
     */
    private static String fingerprint(UUID accountId, long billerServiceId, BillInquiry inquiry, UUID agentId) {
        String text = accountId + "|" + billerServiceId + "|" + inquiry.inquiryReference() + "|"
                + inquiry.billAmount() + "|" + inquiry.feeAmount() + "|" + agentId;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** The reference the customer sees, for example PL-5F0C9D2E. It is unique by the database constraint. */
    private static String newPaymentReference() {
        return "PL-" + shortId();
    }

    private static String newInquiryReference() {
        return "INQ-" + shortId();
    }

    private static String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }

    private static String actor(String actor) {
        return actor == null || actor.isBlank() ? "api" : actor;
    }

    private static PaymentView toView(Payment p) {
        return new PaymentView(p.id(), p.reference(), p.accountId(), p.agentId(), p.billerServiceId(), p.inquiryId(),
                p.billerReference(), p.billAmount(), p.feeAmount(), p.totalAmount(), p.status(), p.failureReason(),
                p.createdAt(), p.updatedAt());
    }

    private static InquiryView toView(BillInquiry i) {
        return new InquiryView(i.id(), i.inquiryReference(), i.accountId(), i.billerServiceId(), i.inputValues(),
                i.billAmount(), i.feeAmount(), i.totalAmount(), i.createdAt(), i.expiresAt());
    }

    private static RefundRequestView toView(RefundRequest r) {
        return new RefundRequestView(r.id(), r.paymentId(), r.requestedBy(), r.status(), r.reason(),
                r.decisionReason(), r.requestedAt(), r.decidedAt());
    }

    /** Thrown inside the transaction of {@link #claim} so the payment row of the losing request is rolled back. */
    private static final class KeyTaken extends RuntimeException {

        private static final long serialVersionUID = 1L;
    }

    /** A one-element holder for the reason a payment was rejected, filled inside the locked wallet step. */
    private static final class Reason {

        private String value = "The payment was rejected";

        void set(String reason) {
            if (reason != null && !reason.isBlank()) {
                value = reason;
            }
        }

        String get() {
            return value;
        }
    }
}
