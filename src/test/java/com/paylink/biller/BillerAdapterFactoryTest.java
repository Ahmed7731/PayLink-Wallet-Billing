package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.StubBillerAdapter;
import com.paylink.common.ApiException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BillerAdapterFactoryTest {

    @Test
    void factoryReturnsAdapterByBillerCode() {
        BillerAdapterFactory factory = new BillerAdapterFactory(Map.of("STUB", new StubBillerAdapter()));
        assertEquals(StubBillerAdapter.class, factory.getAdapter("STUB").getClass());
    }

    @Test
    void unknownBillerCodeIsNotFound() {
        BillerAdapterFactory factory = new BillerAdapterFactory(Map.of());
        ApiException ex = assertThrows(ApiException.class, () -> factory.getAdapter("NOPE"));
        assertEquals(404, ex.status());
        assertEquals("BILLER_NOT_CONFIGURED", ex.code());
    }
}