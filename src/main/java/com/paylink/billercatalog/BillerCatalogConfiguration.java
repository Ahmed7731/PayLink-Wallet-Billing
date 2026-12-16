package com.paylink.billercatalog;

import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.billercatalog.application.BillerCatalogServiceImpl;
import com.paylink.billercatalog.application.CatalogStore;
import com.paylink.common.audit.AuditRecorder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Connects the plain Java service of the biller catalog to its storage.
 */
@Configuration
public class BillerCatalogConfiguration {

    @Bean
    public BillerCatalogService billerCatalogService(CatalogStore store, AuditRecorder audit) {
        return new BillerCatalogServiceImpl(store, audit);
    }
}
