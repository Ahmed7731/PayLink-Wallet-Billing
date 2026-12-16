package com.paylink.biller.mock;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shared controllable fault state for the mock billers.
 * Modes: NORMAL, DELAY, TIMEOUT, ERROR, REFUSE.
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

    private final AtomicReference<Mode> mode = new AtomicReference<>(Mode.NORMAL);
    private final AtomicInteger delayMs = new AtomicInteger(0);
    private final AtomicReference<String> errorCode = new AtomicReference<>("ERR_MOCK_FAULT");
    private final AtomicInteger count = new AtomicInteger(1);
    private final AtomicReference<CallbackMode> callbackMode = new AtomicReference<>(CallbackMode.SUCCESS);
    private final AtomicInteger callbackDelayMs = new AtomicInteger(1000);

    public Mode applyToNextRequest() {
        Mode current = mode.get();
        if (current != Mode.NORMAL && count.get() > 0) {
            if (count.decrementAndGet() <= 0) {
                mode.set(Mode.NORMAL);
                delayMs.set(0);
            }
        }
        return current;
    }

    public Mode mode() {
        return mode.get();
    }

    public int delayMs() {
        return delayMs.get();
    }

    public String errorCode() {
        return errorCode.get();
    }

    public CallbackMode callbackMode() {
        return callbackMode.get();
    }

    public int callbackDelayMs() {
        return callbackDelayMs.get();
    }

    public void set(Mode m, int delay, String code, int cnt) {
        mode.set(m);
        delayMs.set(delay);
        errorCode.set(code);
        count.set(cnt);
    }

    public void setCallback(CallbackMode cm, int delay) {
        callbackMode.set(cm);
        callbackDelayMs.set(delay);
    }

    public void reset() {
        set(Mode.NORMAL, 0, "ERR_MOCK_FAULT", 1);
        setCallback(CallbackMode.SUCCESS, 1000);
    }
}