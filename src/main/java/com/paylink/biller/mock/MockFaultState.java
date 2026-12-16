package com.paylink.biller.mock;

import java.util.Locale;

/**
 * Shared controllable fault state for the mock billers.
 * Modes: NORMAL, DELAY, TIMEOUT, ERROR, REFUSE.
 * Target selects which mock endpoint consumes the fault: "both", "inquiry", "pay" or "status".
 * Callback modes for TopUpNet: SUCCESS, FAILED, NONE, DUPLICATE.
 */
public class MockFaultState {

    public enum Mode {
        NORMAL,
        DELAY,
        TIMEOUT,
        ERROR,
        REFUSE
    }

    public enum CallbackMode {
        SUCCESS,
        FAILED,
        NONE,
        DUPLICATE
    }

    /** Immutable snapshot of the fault applied to one matching request. */
    public record AppliedFault(Mode mode, int delayMs, String errorCode) {
    }

    private static final AppliedFault NO_FAULT = new AppliedFault(Mode.NORMAL, 0, "ERR_MOCK_FAULT");

    private Mode mode = Mode.NORMAL;
    private int delayMs = 0;
    private String errorCode = "ERR_MOCK_FAULT";
    private int count = 1;
    private String target = "both";
    private CallbackMode callbackMode = CallbackMode.SUCCESS;
    private int callbackDelayMs = 1000;

    /**
     * Returns the fault for the given endpoint ("inquiry", "pay" or "status"), or NO_FAULT when the configured
     * target does not match or no fault is active. Only a matching request consumes one count.
     */
    public synchronized AppliedFault applyToRequest(String endpoint) {
        boolean matches = "both".equals(target) || endpoint.equals(target);
        if (!matches || mode == Mode.NORMAL || count <= 0) {
            return NO_FAULT;
        }
        AppliedFault snapshot = new AppliedFault(mode, delayMs, errorCode);
        count--;
        if (count <= 0) {
            mode = Mode.NORMAL;
            delayMs = 0;
            target = "both";
        }
        return snapshot;
    }

    public synchronized Mode mode() {
        return mode;
    }

    public synchronized int delayMs() {
        return delayMs;
    }

    public synchronized String errorCode() {
        return errorCode;
    }

    public synchronized int count() {
        return count;
    }

    public synchronized String target() {
        return target;
    }

    public synchronized CallbackMode callbackMode() {
        return callbackMode;
    }

    public synchronized int callbackDelayMs() {
        return callbackDelayMs;
    }

    public synchronized void set(Mode m, int delay, String code, int cnt, String t) {
        this.mode = m;
        this.delayMs = delay;
        this.errorCode = code;
        this.count = cnt;
        this.target = t == null || t.isBlank() ? "both" : t.toLowerCase(Locale.ROOT);
    }

    public synchronized void setCallback(CallbackMode cm, int delay) {
        this.callbackMode = cm;
        this.callbackDelayMs = delay;
    }

    public synchronized void reset() {
        this.mode = Mode.NORMAL;
        this.delayMs = 0;
        this.errorCode = "ERR_MOCK_FAULT";
        this.count = 1;
        this.target = "both";
        this.callbackMode = CallbackMode.SUCCESS;
        this.callbackDelayMs = 1000;
    }
}