package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.common.ApiException;
import java.util.Map;

public class BillerAdapterFactory {

    private final Map<String, BillerAdapter> adapters;

    public BillerAdapterFactory(Map<String, BillerAdapter> adapters) {
        this.adapters = Map.copyOf(adapters);
    }

    public BillerAdapter getAdapter(String billerCode) {
        BillerAdapter adapter = adapters.get(billerCode);
        if (adapter == null) {
            throw ApiException.notFound("BILLER_NOT_CONFIGURED", "No adapter for biller " + billerCode);
        }
        return adapter;
    }
}