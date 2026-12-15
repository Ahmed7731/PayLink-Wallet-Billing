package com.paylink.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.common.ApiException;
import org.junit.jupiter.api.function.Executable;

/**
 * Small helper: checks that a call fails with a given HTTP status and error code.
 */
public final class ApiAssert {

    private ApiAssert() {
    }

    public static ApiException assertApiError(int status, String code, Executable call) {
        ApiException error = assertThrows(ApiException.class, call);
        assertEquals(code, error.code());
        assertEquals(status, error.status());
        return error;
    }
}
