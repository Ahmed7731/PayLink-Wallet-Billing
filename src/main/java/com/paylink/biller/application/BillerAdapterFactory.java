package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.common.ApiException;
import java.util.HashMap;
import java.util.Map;

public class BillerAdapterFactory {

    private final Map<String, BillerAdapter> adapters;

    public BillerAdapterFactory(Map<String, BillerAdapter> adapters) {
        Map<String, BillerAdapter> normalized = new HashMap<>();
        adapters.forEach((code, adapter) -> normalized.put(code.trim().toUpperCase(), adapter));
        this.adapters = Map.copyOf(normalized);
    }

    public BillerAdapter getAdapter(String billerCode) {
        if (billerCode == null || billerCode.isBlank()) {
            throw ApiException.notFound("BILLER_NOT_CONFIGURED", "No adapter for biller " + billerCode);
        }
        BillerAdapter adapter = adapters.get(billerCode.trim().toUpperCase());
        if (adapter == null) {
            throw ApiException.notFound("BILLER_NOT_CONFIGURED", "No adapter for biller " + billerCode);
        }
        return adapter;
    }
}