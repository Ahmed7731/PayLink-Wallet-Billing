package com.paylink.billercatalog.infrastructure.memory;

import com.paylink.billercatalog.application.CatalogStore;
import com.paylink.billercatalog.domain.Biller;
import com.paylink.billercatalog.domain.BillerService;
import com.paylink.billercatalog.domain.ServiceField;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Keeps the catalog in memory. For unit tests: it is not a Spring bean.
 */
public class InMemoryCatalogStore implements CatalogStore {

    private final Map<Long, Biller> billers = new ConcurrentHashMap<>();
    private final Map<Long, BillerService> services = new ConcurrentHashMap<>();
    private final Map<Long, List<ServiceField>> fields = new ConcurrentHashMap<>();
    private final AtomicLong billerIds = new AtomicLong(1);
    private final AtomicLong serviceIds = new AtomicLong(1);
    private final ReentrantLock lock = new ReentrantLock();

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<Biller> findBiller(long billerId) {
        return Optional.ofNullable(billers.get(billerId));
    }

    @Override
    public Optional<Biller> findBillerByCode(String code) {
        return billers.values().stream().filter(b -> b.code().equals(code)).findFirst();
    }

    @Override
    public List<Biller> listBillers(boolean activeOnly) {
        return billers.values().stream().filter(b -> !activeOnly || b.active())
                .sorted((a, b) -> a.code().compareTo(b.code())).toList();
    }

    @Override
    public Biller insertBiller(Biller biller) {
        Biller saved = new Biller(billerIds.getAndIncrement(), biller.code(), biller.name(), biller.protocolType(),
                biller.active());
        billers.put(saved.id(), saved);
        return saved;
    }

    @Override
    public Biller updateBiller(Biller biller) {
        billers.put(biller.id(), biller);
        return biller;
    }

    @Override
    public Optional<BillerService> findService(long billerServiceId) {
        return Optional.ofNullable(services.get(billerServiceId));
    }

    @Override
    public List<BillerService> listServices(Long billerId, boolean activeOnly) {
        return services.values().stream()
                .filter(s -> billerId == null || s.billerId() == billerId)
                .filter(s -> !activeOnly || s.active())
                .sorted((a, b) -> Long.compare(a.id(), b.id())).toList();
    }

    @Override
    public BillerService insertService(BillerService service) {
        BillerService saved = new BillerService(serviceIds.getAndIncrement(), service.billerId(), service.name(),
                service.serviceType(), service.minAmount(), service.maxAmount(), service.active());
        services.put(saved.id(), saved);
        return saved;
    }

    @Override
    public BillerService updateService(BillerService service) {
        services.put(service.id(), service);
        return service;
    }

    @Override
    public List<ServiceField> fieldsOf(long billerServiceId) {
        return List.copyOf(fields.getOrDefault(billerServiceId, List.of()));
    }

    @Override
    public void replaceFields(long billerServiceId, List<ServiceField> newFields) {
        fields.put(billerServiceId, new ArrayList<>(newFields));
    }
}
