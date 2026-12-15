package com.paylink.accounts.web;

import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.VerificationRequestView;
import com.paylink.accounts.api.VerificationStatus;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin side of verification: list the requests and approve or reject them (FR-2).
 */
@RestController
@RequestMapping("/api/verification-requests")
public class VerificationController {

    /** Body of approve and reject. The staff user id is optional. */
    public record DecisionRequest(Long staffUserId) {
    }

    private final AccountService accounts;

    public VerificationController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public List<VerificationRequestView> list(
            @RequestParam(value = "status", required = false) VerificationStatus status) {
        return accounts.listVerificationRequests(status);
    }

    @PostMapping("/{requestId}/approve")
    public VerificationRequestView approve(@PathVariable("requestId") long requestId,
                                           @RequestBody(required = false) DecisionRequest request,
                                           @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return accounts.approveVerification(requestId, request == null ? null : request.staffUserId(), actor);
    }

    @PostMapping("/{requestId}/reject")
    public VerificationRequestView reject(@PathVariable("requestId") long requestId,
                                          @RequestBody(required = false) DecisionRequest request,
                                          @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        return accounts.rejectVerification(requestId, request == null ? null : request.staffUserId(), actor);
    }
}
