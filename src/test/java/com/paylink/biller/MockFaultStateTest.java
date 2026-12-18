package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.biller.mock.MockFaultState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MockFaultStateTest {

    private MockFaultState state;

    @BeforeEach
    void setUp() {
        state = new MockFaultState();
    }

    @Test
    void normalStateReturnsNoFault() {
        MockFaultState.AppliedFault fault = state.applyToRequest("pay");
        assertEquals(MockFaultState.Mode.NORMAL, fault.mode());
        assertEquals(0, fault.delayMs());
        assertEquals("ERR_MOCK_FAULT", fault.errorCode());
    }

    @Test
    void nonMatchingTargetDoesNotConsumeFault() {
        state.set(MockFaultState.Mode.ERROR, 0, "ERR_X", 2, "inquiry");

        MockFaultState.AppliedFault payFault = state.applyToRequest("pay");
        assertEquals(MockFaultState.Mode.NORMAL, payFault.mode());

        MockFaultState.AppliedFault inquiryFault = state.applyToRequest("inquiry");
        assertEquals(MockFaultState.Mode.ERROR, inquiryFault.mode());
        assertEquals("ERR_X", inquiryFault.errorCode());
        assertEquals(1, state.count());
    }

    @Test
    void matchingTargetDecrementsAndResetsWhenCountReachesZero() {
        state.set(MockFaultState.Mode.DELAY, 50, "ERR_D", 2, "pay");

        MockFaultState.AppliedFault first = state.applyToRequest("pay");
        assertEquals(MockFaultState.Mode.DELAY, first.mode());
        assertEquals(50, first.delayMs());
        assertEquals(1, state.count());

        MockFaultState.AppliedFault second = state.applyToRequest("pay");
        assertEquals(MockFaultState.Mode.DELAY, second.mode());
        assertEquals(MockFaultState.Mode.NORMAL, state.mode());
        assertEquals(0, state.delayMs());
        assertEquals("both", state.target());

        assertEquals(MockFaultState.Mode.NORMAL, state.applyToRequest("pay").mode());
    }

    @Test
    void setWithBlankTargetFallsBackToBothAndLowerCases() {
        state.set(MockFaultState.Mode.ERROR, 10, "ERR", 1, " ");
        assertEquals("both", state.target());
        assertEquals(MockFaultState.Mode.ERROR, state.mode());
        assertEquals(10, state.delayMs());
        assertEquals("ERR", state.errorCode());

        state.set(MockFaultState.Mode.REFUSE, 0, "ERR_R", 1, "PAY");
        assertEquals("pay", state.target());
    }

    @Test
    void callbackFieldsAndResetWork() {
        state.setCallback(MockFaultState.CallbackMode.FAILED, 250);
        assertEquals(MockFaultState.CallbackMode.FAILED, state.callbackMode());
        assertEquals(250, state.callbackDelayMs());

        state.set(MockFaultState.Mode.TIMEOUT, 0, "ERR_T", 3, "status");
        state.setCallback(MockFaultState.CallbackMode.DUPLICATE, 500);
        state.reset();

        assertEquals(MockFaultState.Mode.NORMAL, state.mode());
        assertEquals(0, state.delayMs());
        assertEquals("ERR_MOCK_FAULT", state.errorCode());
        assertEquals(1, state.count());
        assertEquals("both", state.target());
        assertEquals(MockFaultState.CallbackMode.SUCCESS, state.callbackMode());
        assertEquals(1000, state.callbackDelayMs());
    }
}